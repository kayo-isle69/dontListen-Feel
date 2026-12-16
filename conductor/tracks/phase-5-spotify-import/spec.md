# Phase 5 Spec — Zero-Login Spotify Playlist Import & Batch Download

## Goal
Allow users to import public Spotify playlists (via URL with zero login/API key) and private playlists or Liked Songs (via Exportify/standard CSV files), automatically match each track against YouTube Music with manual single-track re-matching, save as a native playlist, and trigger one-tap **Download All** using our unified download/cache pipeline.

## Functional Requirements
1. **Spotify URL & CSV Parser (`SpotifyPlaylistParser`)**:
   - Extracts playlist ID from `open.spotify.com/playlist/{id}` or `spotify:playlist:{id}`.
   - Fetches `https://open.spotify.com/embed/playlist/{id}` and parses `__NEXT_DATA__` playlist name and `trackList` (`title`, `artist`, `durationMs`).
   - Parses RFC-4180 CSV files (Exportify / TuneMyMusic / Soundiiz headers) handling quoted commas and escaped quotes.
2. **Track Matcher (`TrackMatcher`)**:
   - Scores YouTube Music search candidates by normalized title similarity, artist overlap, and duration proximity (±5s/±15s bonus, >45s mismatch penalty).
   - Preserves top alternative candidates for instant manual re-matching.
3. **Import Orchestrator (`SpotifyPlaylistImporter`)**:
   - Runs matching with live progress updates (`matched / total`).
   - Persists confirmed matches into a native Room playlist (`sourceTag = "Spotify Import"`).
4. **UI Integration**:
   - `SpotifyImportSheet` launched from `LibraryScreen`: URL input, SAF CSV picker (`OpenDocument`), live match progress, manual per-track re-match picker, **Save Playlist**, and **Save & Download All**.
   - `PlaylistDetailSheet` in `LibraryScreen` with **Play All** and **Download All**.
5. **Unit Tests**:
   - `SpotifyPlaylistParserTest` and `TrackMatcherTest`.
