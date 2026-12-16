# Phase 3 Spec — Media3 Playback Engine, Eager LRU Temp Cache & Seamless Offline Flow

## Goal
Wire real background audio playback via AndroidX Media3 (`MediaSessionService` + `ExoPlayer`), implement our signature **Eager Full-Track LRU Temp Cache** (triggered after ~3s of playback with configurable cap + optional clear-on-exit), implement **Seamless Offline Flow** (connectivity monitoring + automatic transition into Offline Shuffle across temp-cached, downloaded, and optional local phone tracks), and add full queue editing, sleep timer, playback speed, and built-in/system Equalizer & Bass Boost.

## Functional Requirements
1. **Eager Full-Track LRU Temp Cache (`TempCacheManager`)**:
   - Stores completed temp audio files inside `cacheDir/audio_temp/<trackId>.<ext>` using atomic `.part` -> final rename so partial files are never treated as complete.
   - Tracks `isTempCached`, `tempCachePath`, `tempCacheBytes`, and `lastPlayedAt` in Room.
   - Enforces configurable LRU cap (`tempCacheCapBytes`) by evicting least-recently-played temp files (never evicting the currently playing track or permanently downloaded files!).
   - Supports `clearAllTemp()` (manual clear + optional clear-on-exit).
2. **Seamless Offline Flow (`ConnectivityMonitor` + `OfflineFlowSelector`)**:
   - Observes Android `ConnectivityManager` network capability changes (`NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`) as a reactive `StateFlow<Boolean>`.
   - Pure, unit-tested `OfflineFlowSelector` picks the next offline shuffle queue prioritizing recently played temp-cached songs + downloaded songs + optional local device tracks (excluding current track & respecting `includeLocalInOfflineShuffle`).
3. **Media3 Playback Service & Controller (`PlaybackService` + `PlaybackController`)**:
   - `MediaSessionService` declared in `AndroidManifest.xml` with `android:foregroundServiceType="mediaPlayback"` and `MediaSessionService` intent filter.
   - `ExoPlayer` configured with `AudioAttributes` (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`), `handleAudioFocus = true`, `handleAudioBecomingNoisy = true`, and `OkHttpDataSource.Factory`.
   - Resolves playback URI in strict local-first order:
     1. Permanent `downloadedUri` (if exists)
     2. Local phone `localUri` (if `LOCAL_DEVICE`)
     3. Completed `tempCachePath` file (if exists on disk — instant 0ms playback!)
     4. Online `StreamResolver.resolve(videoId)` -> starts streaming immediately AND schedules a 3-second play timer that triggers `TempCacheManager.cacheTrackInBackground(track, stream)`!
   - When offline or stream resolution fails mid-session, seamlessly switches into **Offline Flow** shuffle and surfaces subtle `isOfflineFlowActive` pill state (`"Offline · Playing cached vibe"`).
   - Smart Radio auto-queue when queue ends online (using `MusicRepository.fetchRadioUpNext`).
4. **Queue, Sleep Timer, Playback Speed & Audio Effects**:
   - Full queue actions: `playTracks`, `playNext`, `addToQueue`, `moveQueueItem`, `removeQueueItem`, `toggleShuffle`, `cycleRepeatMode`.
   - Sleep timer countdown (`Off`, `15m`, `30m`, `45m`, `60m`, `End of track`).
   - Playback speed (`0.75x`, `1.0x`, `1.25x`, `1.5x`, `2.0x`) via `exoPlayer.setPlaybackSpeed(...)`.
   - `AudioEffectsController`: Android `Equalizer` + `BassBoost` bound to `exoPlayer.audioSessionId`, plus quick button to open system Android Audio Effect Control Panel if available.
5. **Unit Tests**:
   - `TempCacheEvictionTest`: LRU eviction order, cap enforcement, active-track protection.
   - `OfflineFlowSelectorTest`: filtering temp/downloaded/local, respecting `includeLocalInOfflineShuffle`, excluding current track.
   - `QueueManagerTest`: `playNext`, `addToQueue`, `moveItem`, `removeItem`, repeat/shuffle transitions.
