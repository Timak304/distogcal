package fr.fonkisoft.distogcal.oauth;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.auth.oauth2.CredentialRefreshListener;
import com.google.api.client.auth.oauth2.TokenErrorResponse;
import com.google.api.client.auth.oauth2.TokenResponse;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.java6.auth.oauth2.VerificationCodeReceiver;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.calendar.CalendarScopes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import fr.fonkisoft.distogcal.config.Config.Authent;
import fr.fonkisoft.distogcal.config.ConfigManager;

/**
 * Manages the Google OAuth 2.0 credential.
 * <p>
 * A single {@link Credential} is shared with the Calendar service: it refreshes the access token
 * by itself (before expiration, and on HTTP 401) and keeps the refresh token. Each token change
 * is persisted into the JSON config through a {@link CredentialRefreshListener}.
 * <p>
 * A full interactive authentication (browser + local callback server) only happens when there is
 * no stored refresh token, or when Google rejects it (see {@link #reauthenticate()}).
 */
public class OAuthManager {

    private static final List<String> CALENDAR_SCOPES = Collections.singletonList(CalendarScopes.CALENDAR);
    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();
    private static final String USER_ID = "user";

    private final HttpTransport transport = new NetHttpTransport();

    private GoogleAuthorizationCodeFlow flow;
    private Credential credential;

    /**
     * Get the shared credential: loaded from the config if a refresh token is stored,
     * otherwise obtained through the interactive authentication.
     */
    public synchronized Credential getCredential() throws IOException {
        if (credential == null) {
            String refreshToken = ConfigManager.get().getAuthent().getRefreshToken();
            if (refreshToken == null || refreshToken.isEmpty()) {
                reauthenticate();
            }
            else {
                credential = loadStoredCredential();
            }
        }
        return credential;
    }

    /**
     * Run the interactive authentication and replace the tokens of the shared credential.
     * To call when Google rejects the stored refresh token (revoked, expired, invalid_grant).
     */
    public synchronized Credential reauthenticate() throws IOException {
        Credential fresh = new AuthorizationCodeInstalledApp(flow(), new LocalServerReceiver()) {
            @Override
            protected void onAuthorization(AuthorizationCodeRequestUrl authorizationUrl) throws IOException {
                // Force Google to return a refresh_token even if the app was already authorized
                authorizationUrl.set("prompt", "consent");
                super.onAuthorization(authorizationUrl);
            }
        }.authorize(USER_ID);

        if (credential == null) {
            credential = fresh;
        }
        else {
            // Keep the same instance: the Calendar service already uses it
            credential.setAccessToken(fresh.getAccessToken())
                    .setRefreshToken(fresh.getRefreshToken())
                    .setExpirationTimeMilliseconds(fresh.getExpirationTimeMilliseconds());
        }
        persist(credential);
        return credential;
    }

    private GoogleAuthorizationCodeFlow flow() {
        if (flow == null) {
            Authent auth = ConfigManager.get().getAuthent();
            flow = new GoogleAuthorizationCodeFlow.Builder(
                    transport, JSON_FACTORY, auth.getClientId(), auth.getClientSecret(), CALENDAR_SCOPES)
                    .setAccessType("offline")
                    .addRefreshListener(new PersistListener())
                    .build();
        }
        return flow;
    }

    /** Build the credential from the tokens saved in the config. */
    private Credential loadStoredCredential() throws IOException {
        Authent auth = ConfigManager.get().getAuthent();
        long remainingSeconds = Math.max(0, (auth.getAccessTokenExpiration() - Instant.now().toEpochMilli()) / 1000);
        TokenResponse tokens = new TokenResponse()
                .setAccessToken(auth.getAccessToken())
                .setRefreshToken(auth.getRefreshToken())
                .setExpiresInSeconds(remainingSeconds);
        return flow().createAndStoreCredential(tokens, USER_ID);
    }

    private static void persist(Credential credential) {
        Authent auth = ConfigManager.get().getAuthent();
        auth.setAccessToken(credential.getAccessToken());
        Long expiration = credential.getExpirationTimeMilliseconds();
        auth.setAccessTokenExpiration(expiration != null ? expiration : 0L);
        if (credential.getRefreshToken() != null) {
            auth.setRefreshToken(credential.getRefreshToken());
        }
        ConfigManager.save();
    }

    private static class PersistListener implements CredentialRefreshListener {
        @Override
        public void onTokenResponse(Credential credential, TokenResponse tokenResponse) {
            persist(credential);
        }

        @Override
        public void onTokenErrorResponse(Credential credential, TokenErrorResponse tokenErrorResponse) {
            // Nothing to persist: the caller decides to re-authenticate (see CalendarManager)
        }
    }

    /**
     * Local HTTP server that receives the OAuth callback.
     * Uses the first free port from 8080, with the redirect path /oauth2callback.
     */
    private static class LocalServerReceiver implements VerificationCodeReceiver {
        private static final String CALLBACK_PATH = "/oauth2callback";

        private final CompletableFuture<String> codeFuture = new CompletableFuture<>();
        private HttpServer server;
        private String redirectUri;

        @Override
        public String getRedirectUri() throws IOException {
            for (int port = 8080; port < 9000; port++) {
                try {
                    server = HttpServer.create(new InetSocketAddress(port), 0);
                }
                catch (IOException e) {
                    continue;
                }
                server.createContext(CALLBACK_PATH, this::handleCallback);
                server.start();
                redirectUri = "http://localhost:" + port + CALLBACK_PATH;
                return redirectUri;
            }
            throw new IOException("Could not find available port for OAuth callback");
        }

        @Override
        public String waitForCode() throws IOException {
            try {
                return codeFuture.get();
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for the authorization code", e);
            }
            catch (ExecutionException e) {
                throw new IOException(e.getCause().getMessage(), e.getCause());
            }
        }

        @Override
        public void stop() {
            if (server != null) {
                server.stop(0);
                server = null;
            }
        }

        private void handleCallback(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getRawQuery();
            String code = parseQueryParam(query, "code");
            String error = parseQueryParam(query, "error");

            if (code != null) {
                codeFuture.complete(code);
            }
            else if (error != null) {
                codeFuture.completeExceptionally(new IOException("Authorization refused: " + error));
            }

            String title = code != null ? "Authentication successful!" : "Authentication failed";
            String response = "<html><body style=\"background:#333;color:#ddd;\"><div style=\"text-align:center;\"><h1>"
                    + title + "</h1><p>You can close this window.</p></div></body></html>";
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        }

        private static String parseQueryParam(String query, String key) {
            if (query == null) {
                return null;
            }
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && key.equals(pair.substring(0, eq))) {
                    return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                }
            }
            return null;
        }
    }
}
