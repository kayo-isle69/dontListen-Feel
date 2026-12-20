# Specification — Phase 7: Download Reliability, Live Progress UI & App Landing Page

## Problem Statement
Real-device testing uncovered three critical defects across `dontListen-Feel` and `listen`, plus a need for a public showcase landing page:

1. **Playlist Download Unresponsive:** Pressing "Download All" on a playlist gave no visual feedback (hidden snackbar behind `ModalBottomSheet`, no progress UI inside the sheet, Composable-scoped coroutine cancelled on sheet/screen exit, and in `SpotifyImportSheet` blocked behind `showSnackbar`).
2. **Missing Song Download Progress:** Tapping Download on a song in Search, Now Playing, Library, or Playlists displayed no percentage, byte counter, or global progress bar.
3. **Truncated / Corrupt Downloaded Audio:** Downloaded songs played the first half (or less) and then stopped with a media/format error. Root causes:
   - Un-ranged `GET` requests to YouTube `googlevideo.com` adaptive streams suffer severe throttling and mid-stream disconnects.
   - Neither `TempCacheManager` nor `DownloadManager` verified `bytesWritten == expectedContentLength` or container magic headers, promoting half-downloaded files to `Music/DontListenUFeel/`.
   - `audio/webm` streams were saved with `.opus` extension (Android players expect Ogg container for `.opus`, causing "wrong format" errors).
   - Mismatched `User-Agent` between InnerTube stream resolution (`ANDROID_VR`) and HTTP download/ExoPlayer playback.
4. **App Landing Page:** A clean, responsive landing page showcasing `don't listen u Feel` with three primary CTAs: **Download App**, **See Project**, and **Buy Me a Coffee** (`https://ko-fi.com/kayo`), published via GitHub Pages with a direct GitHub Release APK download.

## Functional Requirements
- **Chunked Range Downloads + Integrity Verification:** Download streams in 512 KB HTTP `Range` chunks with matching `User-Agent`, per-chunk retry, strict `bytesWritten == expectedTotal` verification, and audio container magic-byte validation (`ftyp` / EBML / `OggS` / `ID3`/MP3). Save WebM streams with `.webm` extension.
- **Persistent Queue & Playlist Downloads:** Move download execution into `DownloadManager`'s own application-lifetime `CoroutineScope` with `enqueueTrack`, `enqueuePlaylist`, and `cancelAll`, plus one-tap playlist download from Library and live progress inside `PlaylistDetailSheet`.
- **Visible Live Download Progress Everywhere:** Report real-time byte progress from `ChunkedAudioDownloader` through `DownloadManager.progress`, render a global `DownloadProgressBanner` above `MiniPlayerBar`, show per-track determinate progress on `SearchScreen`, `LibraryScreen`, `NowPlayingSheet`, and `PlaylistDetailSheet`, and post an ongoing Android progress notification when permitted.
- **Landing Page & Release APK:** Add `DESIGN.md` (adapted from `awesome-design-md` Suno listening-room palette/typography), build `docs/index.html` with the 3 required CTA buttons, and ensure CI builds & publishes the APK cleanly.

## Acceptance Criteria
- Unit tests verify chunked `Range` download assembly, partial/truncated stream rejection, container magic-byte validation, WebM `.webm` extension, and `DownloadProgressState` calculation.
- GitHub Actions `testDebugUnitTest` and `assembleDebug` pass with zero errors.
- Local CodeRabbit review passes with findings addressed.
- Both `dontListen-Feel` and `listen` changes are pushed to GitHub and APK builds are triggered and verified.
- Landing page is live and all 3 buttons point to valid destinations.
