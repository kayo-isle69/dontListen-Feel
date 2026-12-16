# Product Definition — don't listen u Feel

## Vision
**don't listen u Feel** is a 100% open-source (GPL-3.0), client-side Android music streaming and local audio player built around one core promise: **the music never stops when your signal does**.

Every song you play is simultaneously cached in full in the background as temporary storage. If your internet drops, playback flows seamlessly into an offline shuffle of your recently heard temp-cached and saved songs. If you decide to keep a track you just listened to, tapping **Download** promotes it instantly from temp storage into your permanent `Music/DontListenUFeel/` folder with zero re-downloading.

## Target Users
- Android listeners who want an ad-free, open-source, account-free music streaming + offline + local audio player in one unified app.
- Commuters and mobile listeners who frequently drop in and out of connectivity and want recently played songs to remain instantly playable offline.
- Users migrating playlists from Spotify who want to stream or batch-download them directly on-device.

## Core Pillars & v1 Scope

### 1. 100% Client-Side Streaming (Zero Backend)
- Direct YouTube Music **InnerTube** API integration for music-focused search, Home discovery feeds, and Smart Radio / related tracks.
- **NewPipeExtractor** fallback for resilient audio stream resolution when stream URLs need extraction fallback.
- No proprietary backend, no required accounts, no API keys required from end users.

### 2. Signature Feature: Play + Eager LRU Temp Cache + Instant Save
- Playing any online track past a short skip threshold (~3 seconds) triggers a background full-track download into a persistent **LRU temp cache**.
- User-configurable temp cache cap (default `500 MB`, adjustable up to `2 GB`, plus an optional **"Clear temp cache on exit"** toggle and one-tap clear button).
- Tapping **Download** on a song already cached in temp promotes the file **instantly (zero re-download)** into public `Music/DontListenUFeel/` via Android `MediaStore`, preserving standard audio format (`.m4a`/`.opus`) with embedded title, artist, album, and cover art tags.
- Downloading uncached songs or whole playlists reuses the exact same unified download/caching pipeline.

### 3. Seamless Offline Flow
- When internet disconnects mid-session, the currently playing song finishes uninterrupted from temp cache.
- When the next queued track is unavailable offline, the player smoothly transitions into **Offline Shuffle** across temp-cached and permanently downloaded tracks (with a Settings toggle to include local phone music), accompanied by a subtle non-intrusive *"Offline · Playing cached vibe"* pill.

### 4. Unified Local Phone Music
- Scans all device audio via Android `MediaStore` (`MP3`, `M4A`, `FLAC`, `OGG`, `WAV`, etc.) into the exact same unified `Track` model used for streamed and downloaded tracks.
- Users can mix local phone files, downloads, temp-cached songs, and online tracks in the same queues and playlists.
- Library provides source filter pills (**All / Downloaded / On Device / Temp Cache / Playlists**).
- Automatically deduplicates tracks stored in `Music/DontListenUFeel/` so downloads never appear twice.
- Automatically filters out short clips (`< 30s`) and common voice-note/notification folders by default, with folder include/exclude controls in Settings.

### 5. Zero-Login Spotify Playlist Import
- Paste any **public Spotify playlist URL** (parsed client-side via public embed/web endpoints — no Spotify login or API key needed).
- Import **CSV / Exportify** files so users can also bring in private playlists and Liked Songs with zero OAuth/API quota risk.
- Auto-matches tracks against YouTube Music (title + artist + duration scoring, preferring official audio tracks), supports manual single-track re-matching, saves as a native playlist, and offers one-tap **Download All**.

### 6. Complete v1 Daily-Driver Features
- **Home Discovery Feed:** Quick Picks, Recently Played, Offline Vibe card, and Smart Radio auto-queue.
- **Synced Live Lyrics:** Fetched from the free open-source **LRCLIB** API and cached alongside tracks for offline viewing.
- **Full Queue Editing:** Play Next, Add to Queue, drag-to-reorder, repeat modes, and shuffle.
- **Audio Controls:** Sleep timer, playback speed controls, and built-in/Android system Equalizer & bass boost.
- **Local JSON Backup & Restore:** Export and restore playlists, listening history, and user preferences locally.

## Out of Scope for v1
- Cloud account sync or hosted servers.
- Spotify OAuth sign-in (covered cleanly via public URL + CSV/Exportify in v1).
- iOS or Desktop builds (Android-first for v1).
