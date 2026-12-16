# Phase 4 Spec — Instant Promote-to-Download & Unified Local Phone Music

## Goal
Implement instant zero-network promotion from temp cache into public `Music/DontListenUFeel/` via Android `MediaStore`, unify direct track/playlist downloads onto the same stream/temp pipeline, and integrate Android `MediaStore` local phone music scanning with automatic deduplication and smart clutter filtering.

## Functional Requirements
1. **Instant Promote-to-Download (`DownloadManager`)**:
   - Promoting a track already in temp cache copies it straight to `Music/DontListenUFeel/<Artist> - <Title>.<ext>` via `MediaStore` (`IS_MUSIC = 1`, `TITLE`, `ARTIST`, `ALBUM`, `MIME_TYPE`, `RELATIVE_PATH`) with zero network calls, marks `isDownloaded = true` + `downloadedUri`, and deletes the temp copy so it no longer consumes temp-cache budget.
   - Downloading an uncached track or batch playlist resolves the stream, caches via `TempCacheManager`, and promotes through the exact same `MediaStore` writer.
   - Exposes `StateFlow<DownloadStatus>` + one-shot feedback events for Snackbar display.
2. **Unified Local Phone Music Scanner (`LocalAudioFilter` + `LocalMusicScanner`)**:
   - Queries `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI` across Android 8–15 (`READ_MEDIA_AUDIO` on API 33+, `READ_EXTERNAL_STORAGE` on API 26–32).
   - Auto-deduplicates files inside `Music/DontListenUFeel` and any URI already tracked as `downloadedUri`.
   - Filters out short clips (`< minLocalDurationSec`) when enabled, plus default noise folders (`WhatsApp Audio`, `WhatsApp Voice Notes`, `Notifications`, `Alarms`, `Ringtones`, `Call`, `Recordings`) and user-excluded folders persisted in DataStore.
   - Syncs additions and prunes removed local files in Room (`TrackSource.LOCAL_DEVICE`).
3. **UI Wiring**:
   - Runtime audio permission request + "Scan Phone Music" button in Library & Settings.
   - Live Download / Instant Save icon buttons in `NowPlayingSheet`, `LibraryScreen`, `SearchScreen`, and `HomeScreen` with Snackbar confirmation.
   - Folder filter management in Settings.
4. **Unit Tests**:
   - `DownloadFilenameSanitizerTest` & `LocalAudioFilterTest`.
