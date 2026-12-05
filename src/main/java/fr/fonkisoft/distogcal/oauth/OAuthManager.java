package fr.fonkisoft.distogcal.oauth;

import java.awt.Desktop;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.api.client.auth.oauth2.TokenResponse;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.auth.oauth2.GoogleRefreshTokenRequest;
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.MemoryDataStoreFactory;
import com.google.api.services.calendar.CalendarScopes;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import fr.fonkisoft.distogcal.config.Config.Authent;
import fr.fonkisoft.distogcal.config.ConfigManager;

/**
 * Manages Google OAuth 2.0 flow with a local HTTP callback server.
 * The flow:
 * 1. Start: opens browser for Google auth, starts local HTTP server
 * 2. Callback: receives authorization code from Google
 * 3. Exchange: exchanges code for access/refresh tokens
 */
public class OAuthManager {

    private static final List<String> CALENDAR_SCOPES = Collections.singletonList(
            CalendarScopes.CALENDAR);
    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    private final HttpTransport transport;
    private final MemoryDataStoreFactory dataStoreFactory;
    private final ExecutorService executor;

    private GoogleAuthorizationCodeFlow flow;
    private LocalServerReceiver receiver;

    public OAuthManager() {
        try {
            this.transport = new NetHttpTransport();
        } catch (Exception e) {
            throw new RuntimeException("Failed to create HTTP transport", e);
        }
        this.dataStoreFactory = new MemoryDataStoreFactory();
        this.executor = Executors.newSingleThreadExecutor();
    }

    /**
     * Initialize the authorization flow with the provided credentials.
     */
    private void initFlow() throws IOException {
        GoogleClientSecrets clientSecrets = new GoogleClientSecrets();
        GoogleClientSecrets.Details details = new GoogleClientSecrets.Details();
        details.setClientId(ConfigManager.get().getAuthent().getClientId());
        details.setClientSecret(ConfigManager.get().getAuthent().getClientSecret());
        clientSecrets.setWeb(details);

        flow = new GoogleAuthorizationCodeFlow.Builder(
                transport, JSON_FACTORY, clientSecrets, CALENDAR_SCOPES)
                .setAccessType("offline")
                .setDataStoreFactory(dataStoreFactory)
                .build();
    }

    /**
     * Start the OAuth flow: opens browser for auth, returns the authorization code.
     */
    private String startAuth() throws IOException, InterruptedException, ExecutionException {
        receiver = new LocalServerReceiver();
        receiver.start();
        String redirectUri = receiver.getRedirectUri();

        String authorizationUrl = flow.newAuthorizationUrl()
                .setRedirectUri(redirectUri)
                .build();

        Desktop.getDesktop().browse(URI.create(authorizationUrl));

        // Wait for the authorization code
        CompletableFuture<String> future = new CompletableFuture<>();
        receiver.setCallbackHandler(code -> future.complete(code));

        return future.get();
    }

    /**
     * Exchange the authorization code for tokens.
     */
    private GoogleTokenResponse exchangeCode(String code) throws IOException {
        String redirectUri = receiver.getRedirectUri();
        return flow.newTokenRequest(code).setRedirectUri(redirectUri).execute();
    }

    /**
     * Refresh the access token using the refresh token.
     * @throws GeneralSecurityException 
     */
    public void refreshToken() throws IOException {
        Authent auth = ConfigManager.get().getAuthent();
        TokenResponse response = new GoogleRefreshTokenRequest(
                    transport,
                    JSON_FACTORY,
                    auth.getClientId(),
                    auth.getClientSecret(),
                    auth.getRefreshToken()
                )
                .execute();
        
        auth.setAccessTokenExpiration(Instant.now().plusSeconds(response.getExpiresInSeconds()).toEpochMilli());
        auth.setAccessToken(response.getAccessToken());
        auth.setRefreshToken(response.getRefreshToken());
        ConfigManager.save();
    }

    /**
     * Clean up resources.
     */
    public void revoke() {
        if (receiver != null) {
            receiver.stop();
        }
        executor.shutdown();
    }

    /**
     * Local HTTP server that listens for the OAuth callback.
     */
    private static class LocalServerReceiver {
        private HttpServer server;
        private String redirectUri;
        private java.util.function.Consumer<String> callbackHandler;

        public int start() throws IOException {
            for (int p = 8080; p < 9000; p++) {
                try {
                    server = HttpServer.create(
                            new InetSocketAddress(p), 0);
                    redirectUri = "http://localhost:" + p + "/oauth2callback";
                    server.createContext("/oauth2callback", this::handleCallback);
                    server.start();
                    return p;
                } catch (IOException e) {
                    if (server != null) server.stop(0);
                }
            }
            throw new IOException("Could not find available port for OAuth callback");
        }

        private void handleCallback(HttpExchange exchange) {
            try {
                URI uri = exchange.getRequestURI();
                String query = uri.getQuery();
                if (query != null && callbackHandler != null) {
                    // Parse the authorization code from query string
                    String code = parseQueryParam(query, "code");
                    if (code != null) {
                        callbackHandler.accept(code);
                    }
                }
                // Send a response to the browser
                String response = "<html><body style=\"background:#333;color:#ddd;\"><div style=\"text-align:center;\"><h1>Authentication successful!</h1><p>You can close this window.</p></div></body></html>";
                exchange.sendResponseHeaders(200, response.getBytes().length);
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
            } catch (IOException e) {
                // Ignore
            }
        }

        private String parseQueryParam(String query, String key) {
            String[] pairs = query.split("&");
            for (String pair : pairs) {
                String[] parts = pair.split("=");
                if (parts.length >= 2 && key.equals(parts[0])) {
                    try {
                        return java.net.URLDecoder.decode(parts[1], "UTF-8");
                    } catch (Exception e) {
                        return parts[1];
                    }
                }
            }
            return null;
        }

        public String getRedirectUri() {
            return redirectUri;
        }

        public void setCallbackHandler(java.util.function.Consumer<String> handler) {
            this.callbackHandler = handler;
        }

        public void stop() {
            if (server != null) server.stop(0);
        }
    }
    
    /**
     * Perform the OAuth authentication flow and set up the app.
     */
    public void performAuth() {
        try {
            Authent authent = ConfigManager.get().getAuthent();
            
            // Initialize the OAuth flow
            initFlow();
    
            // Start auth - opens browser
            String code = startAuth();
    
            // Exchange code for tokens
            GoogleTokenResponse tokenResponse = exchangeCode(code);
            authent.setAccessToken(tokenResponse.getAccessToken());
            authent.setRefreshToken(tokenResponse.getRefreshToken());
            ConfigManager.save();
        }
        catch (IOException | InterruptedException | ExecutionException e) {
            throw new RuntimeException("Authentification error", e);
        }
    }
}
