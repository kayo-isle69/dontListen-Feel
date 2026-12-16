# Phase 6 Spec — Synced Live Lyrics (LRCLIB), Local JSON Backup/Restore & Release Polish

## Goal
Complete v1 with cached synced live lyrics from the open-source LRCLIB API (with tap-to-seek scrolling UI), local JSON backup & restore for playlists/history/preferences via Android SAF, comprehensive JVM unit tests, a clean project `README.md`, and a final full-repo audit.

## Functional Requirements
1. **Synced Live Lyrics (LRCLIB + Offline Cache)**:
   - `LyricsEntity` & `LyricsDao` in Room (`AppDatabase` v3) caching synced LRC and plain lyrics per `trackId` for offline viewing.
   - `LrclibClient` calling `https://lrclib.net/api/get` with `/api/search` fallback + LRC timestamp parser supporting `[mm:ss.xx]` and multi-timestamp lines.
   - `LyricsSheet` modal in `NowPlayingSheet`: auto-scrolling active line highlight synced to `playbackState.positionMs`, tap-to-seek on synced lines, and plain lyrics fallback.
2. **Local JSON Backup & Restore (`BackupManager`)**:
   - Versioned `AppBackupPayload` (`kotlinx.serialization.json`) covering playlists, playlist track order, tracks, listening history, and user preferences.
   - Export via Android SAF `CreateDocument("application/json")` and restore via `OpenDocument` directly from Settings.
3. **Documentation & Final Verification**:
   - `README.md` covering vision, features, architecture, build/CI instructions, and GPL-3.0 license.
   - JVM unit tests (`LrclibParserTest`, `BackupPayloadTest`) and complete static import/Gradle/XML audit across the entire project.
