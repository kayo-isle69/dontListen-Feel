# Project Tracks & Phased Roadmap — don't listen u Feel

Work is executed **one phase at a time**, with verification, review, and a clean checkpoint commit at the end of every phase.

---

- [x] **Phase 1: Android Project Scaffold, Material You Shell & GitHub Actions CI**
  - Track ID: `phase-1-scaffold-ci`
  - Goal: Complete Gradle Kotlin DSL Android app scaffold (`com.dontlistenufeel.app`, `minSdk 26`, `targetSdk 35`), Material 3 Expressive / Material You Dynamic Color theme (Light & Dark), navigation shell (Home, Search, Library, Settings, MiniPlayer & Now Playing sheet), Room + DataStore foundation, and GitHub Actions CI APK workflow.

- [x] **Phase 2: Unified Track Database, Streaming Source Engine (InnerTube + NewPipeExtractor) & Search**
  - Track ID: `phase-2-streaming-search`
  - Goal: Unified `Track` / `Playlist` / `ListeningHistory` Room schema, 100% client-side YouTube Music InnerTube API client (search, Home Quick Picks, Smart Radio/up-next), NewPipeExtractor fallback stream resolver, wired Search & Home Discovery UI, and JVM unit tests.

- [x] **Phase 3: Media3 Playback Engine, Eager LRU Temp Cache & Seamless Offline Flow**
  - Track ID: `phase-3-audio-temp-cache-offline`
  - Goal: Media3 `MediaSessionService` background player, full queue management (Play Next, Add to Queue, drag-to-reorder, repeat/shuffle), sleep timer, playback speed, Equalizer & bass boost, eager full-track LRU temp cache (~3s trigger, configurable 500 MB–2 GB cap, clear-on-exit toggle), and Seamless Offline Flow auto-shuffle with subtle offline pill.

- [x] **Phase 4: Instant Promote-to-Download (`Music/DontListenUFeel/`) & Unified Local Phone Music**
  - Track ID: `phase-4-downloads-local-music`
  - Goal: Instant zero-network promotion from temp cache to public `Music/DontListenUFeel/` (`.m4a`/`.opus` with embedded metadata + cover art via `MediaStore`), unified download manager for uncached tracks/playlists, Android `MediaStore` local audio scanner with auto-deduplication and smart filtering (<30s clips & voice notes excluded + folder filters), and full Library UI with filter pills.

- [x] **Phase 5: Zero-Login Spotify Playlist Import (Public URL + CSV/Exportify) & Batch Download**
  - Track ID: `phase-5-spotify-import`
  - Goal: Public Spotify playlist URL parser + CSV/Exportify file importer, YouTube Music track matcher (title + artist + duration scoring), import progress & manual single-track re-match UI, native playlist creation, and one-tap Download All.

- [x] **Phase 6: Synced Live Lyrics (LRCLIB), Local JSON Backup/Restore & Release Polish**
  - Track ID: `phase-6-lyrics-backup-polish`
  - Goal: LRCLIB synced lyrics client with local caching and scrolling lyrics view, local JSON backup & restore for playlists/history/settings, README documentation, and final CodeRabbit + Ponytail quality review pass.

- [x] **Phase 7: Download Reliability, Live Progress UI & App Landing Page**
  - Track ID: `phase-7-download-fixes-landing`
  - Link: [conductor/tracks/phase-7-download-fixes-landing/index.md](./tracks/phase-7-download-fixes-landing/index.md)
  - Goal: Fix truncated/corrupt audio downloads via chunked Range fetching + byte/header validation, fix unresponsive playlist downloads, surface live download progress bars across all screens + notifications, publish release APK, and launch the 3-button showcase landing page.

- [x] **Phase 8: Let's Vibe Rebrand, Background & Headset Reliability, Feed Revamp & Cloud Taste Profile**
  - Track ID: `phase-8-lets-vibe`
  - Link: [conductor/tracks/phase-8-lets-vibe/index.md](./tracks/phase-8-lets-vibe/index.md)
  - Goal: Fix background process survival & AirPods/headset controls, add notification/lock-screen media player, upgrade Now Playing, redesign Home/Search ("Let's vibe")/Library, rebrand to Let's Vibe (*"We don't listen, we feel."*), wire Firebase Auth (Google Sign-In) + Neon Postgres via a secure Vercel backend for cloud taste profiles, and add the dotted Update button to the website.
