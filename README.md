# DistoGCal

Desktop application for Windows that syncs Distorama events to Google Calendar.

## Setup

1. **Create a Google Cloud Project** and enable the Google Calendar API
2. **Create OAuth 2.0 credentials** (Desktop app type)
3. **Add redirect URI**: `http://localhost:8080/oauth2callback` (or any port in 8080-8999)

## Build & Run

```bash
# Build
mvn clean package

# Run with JavaFX
mvn javafx:run

# Or run the JAR (requires JavaFX modules)
mvn javafx:run
```

## Usage

1. Launch the application
2. Enter your Google OAuth credentials
3. Choose a Google Calendar to sync
4. Events from the current month's Distorama are loaded and compared
5. Select events to sync and click "Sync Selected"
6. Auth tokens are saved automatically for future sessions

## Configuration

- **Auth config**: `%APPDATA%\DistoGCal\config.json` (auto-managed)
- **Log file**: `distogcal.log` in the working directory

## Tech Stack

- Java 25
- JavaFX (native)
- Maven (single module)
- Google Calendar API v3
