# Phase 2 Spec — Unified Track Database, Streaming Engine & Search

## Goal
Build the 100% client-side music discovery, search, and audio stream resolution engine using direct YouTube Music **InnerTube** endpoints with automatic **NewPipeExtractor** fallback, expand Room for playlists and listening history, wire Search and Home Discovery UI with Coil 3 album art, and cover all parsers and fallback logic with fast JVM unit tests.

## Functional Requirements
1. **Room Database Expansion**:
   - Add `PlaylistEntity`, `PlaylistTrackCrossRef` (ordered tracks mixing streamed/temp/downloaded/local), and `ListeningHistoryEntity`.
   - Add `PlaylistDao`, `HistoryDao`, and search/play-tracking queries on `TrackDao`.
2. **YouTube Music InnerTube Client (`InnerTubeClient`)**:
   - `searchSongs(query)`: calls `music.youtube.com/youtubei/v1/search` (`WEB_REMIX`) and parses song items (`videoId`, `title`, `artist`, `album`, `durationMs`, `artworkUrl`).
   - `fetchHomeQuickPicks()`: calls `music.youtube.com/youtubei/v1/browse` (`FEmusic_home`) and extracts Quick Picks / song cards.
   - `fetchRadioUpNext(videoId)`: calls `music.youtube.com/youtubei/v1/next` (`RDAMVM{videoId}`) for Smart Radio auto-queue.
   - `resolveAudioStream(videoId)`: calls `youtubei/v1/player` and picks the highest-quality direct audio-only stream (`audio/mp4` or `audio/webm` Opus).
3. **NewPipeExtractor Fallback (`NewPipeFallbackResolver`) & Unified `StreamResolver`**:
   - Custom OkHttp-backed `Downloader` implementing NewPipeExtractor's `Downloader` interface.
   - Lazy `NewPipe.init(...)` + `StreamInfo.getInfo(ServiceList.YouTube, url)` fallback selecting best audio stream.
   - Unified `StreamResolver` with in-memory TTL cache (30 min) and automatic InnerTube -> NewPipe fallback.
4. **Repository & UI Wiring**:
   - `MusicRepository` unifying online search, local DB search, Quick Picks, Smart Radio, stream resolution, playlists, and history.
   - Live `SearchScreen` (YouTube Music online search + Local & Saved search, Coil 3 artwork, loading/error states, quick save-to-playlist).
   - Live `HomeScreen` (Quick Picks section from InnerTube, Recently Played from Room, Offline Vibe card).
   - `PlayerChrome` displays album art via Coil 3 when available.
5. **Unit Tests**:
   - InnerTube JSON parser & `MockWebServer` tests (search, home, radio, player stream selection, duration parsing).
   - `StreamResolver` fallback & TTL cache tests.
