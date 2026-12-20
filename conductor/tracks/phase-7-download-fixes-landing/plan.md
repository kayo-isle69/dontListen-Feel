# Implementation Plan — Phase 7: Download Reliability, Live Progress UI & App Landing Page

## Phase 7.1: Audio Stream Integrity & Chunked Range Downloader
- [x] Task: Add `userAgent` to `ResolvedAudioStream`, fix WebM extension to `.webm`, and align ExoPlayer UA
- [x] Task: Implement `ChunkedAudioDownloader` with 512 KB HTTP Range chunking, retries, exact byte-length verification, container magic-byte validation, cooperative cancellation, and live byte progress callbacks
- [x] Task: Wire `TempCacheManager` and `DownloadManager` to `ChunkedAudioDownloader`, invalidate stale/corrupt temp files, and verify full copy into `MediaStore`
- [x] Task: Add JVM unit tests in `ChunkedAudioDownloaderTest` and update `InnerTubeClientTest`

## Phase 7.2: Responsive Playlist Downloads & Global Progress UI
- [x] Task: Move download execution to `DownloadManager` app-scoped queue (`enqueueTrack`, `enqueuePlaylist`, `cancelAll`) with live `DownloadProgressState`, playlist ID matching, and ongoing Android notification
- [x] Task: Add global `DownloadProgressBanner` above `MiniPlayerBar` and wire determinate progress UI into `SearchScreen`, `LibraryScreen`, `NowPlayingSheet`, and `PlaylistDetailSheet`
- [x] Task: Add direct playlist download button in `LibraryScreen` and fix `SpotifyImportSheet` non-blocking Save & Download

## Phase 7.3: Review, CI APK Release & Showcase Landing Page
- [x] Task: Run CodeRabbit review on `dontListen-Feel` (and companion fixes in `listen`) and resolve all 9 findings (4 in `dontListen-Feel`, 5 in `listen`)
- [x] Task: Add `DESIGN.md` and responsive `docs/index.html` landing page with Download App, See Project, and Buy Me a Coffee (`https://ko-fi.com/kayo`)
- [x] Task: Push to GitHub, trigger & verify APK builds, publish GitHub Release APK, and enable GitHub Pages
