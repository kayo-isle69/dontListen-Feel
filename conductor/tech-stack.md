# Technology Stack — don't listen u Feel

## Platform & Distribution
- **Target Platform:** Android (`minSdk = 26` / Android 8.0+, `compileSdk = 36`, `targetSdk = 35`)
- **Application ID:** `com.dontlistenufeel.app`
- **License:** GNU General Public License v3.0 (`GPL-3.0`)
- **CI / Build Pipeline:** GitHub Actions (`ubuntu-latest`, JDK 21) building debug/release APKs and executing JVM unit tests automatically on push & release tags.

## Language & Build System
- **Language:** Kotlin (2.x) + Coroutines & Flow
- **Build System:** Gradle Kotlin DSL (`build.gradle.kts`) with Version Catalog (`gradle/libs.versions.toml`)
- **Annotation Processing:** KSP (Kotlin Symbol Processing)
- **Dependency Injection:** Lightweight manual `AppContainer` attached to `Application` (zero KAPT/Hilt boilerplate, fast CI builds)

## UI Layer
- **Framework:** Jetpack Compose + Material 3 (`androidx.compose.material3:material3`, Material You Dynamic Color)
- **Navigation:** Navigation Compose (single-activity architecture with bottom navigation + expandable Now Playing sheet)
- **Image Loading:** Coil 3 (`coil-compose`, `coil-network-okhttp`) with disk/memory caching for offline album art

## Audio, Caching & Storage Engine
- **Playback Engine:** AndroidX Media3 (`media3-exoplayer`, `media3-session`, `media3-datasource-okhttp`, `media3-common`)
- **Background Playback:** `MediaSessionService` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (lock screen, notification, Bluetooth/headset controls)
- **Temp Cache Engine:** Persistent file-backed LRU temp cache manager coordinated with Media3 playback (eager full-track download triggered after ~3s of playback; configurable 500 MB–2 GB cap; optional clear-on-exit)
- **Permanent Downloads:** Written to public `Music/DontListenUFeel/` via Android `MediaStore` (`ContentValues` + `RELATIVE_PATH`) with embedded audio metadata & cover art tags
- **Local Phone Music:** Android `MediaStore.Audio.Media` ContentResolver query (`READ_MEDIA_AUDIO` on API 33+, `READ_EXTERNAL_STORAGE` on API 26–32)
- **Audio Effects:** Android `Equalizer` & `BassBoost` bound to ExoPlayer's `audioSessionId` (plus link to system EQ)

## Persistence
- **Database:** Room (`room-runtime`, `room-ktx`, `room-compiler` via KSP) storing unified `Track`, `Playlist`, `PlaylistTrack`, `ListeningHistory`, `TempCacheEntry`, and `LyricsCache`
- **Preferences:** Jetpack DataStore Preferences (`datastore-preferences`) for theme, temp cache cap, clear-on-exit, offline local-music toggle, excluded local folders, and audio settings
- **Serialization & Backup:** `kotlinx-serialization-json` for API parsing and local JSON backup/restore

## Networking & Music Extraction (100% Client-Side)
- **HTTP Client:** OkHttp 4
- **Primary Music Source:** Direct YouTube Music **InnerTube** REST client (`youtubei/v1/search`, `browse`, `next`, `player`)
- **Fallback Stream Extractor:** **NewPipeExtractor** (via JitPack) for resilient YouTube audio stream resolution
- **Spotify Playlist Importer:** Public Spotify playlist embed/web parser + standard CSV/Exportify parser -> InnerTube track matcher
- **Lyrics Provider:** Public **LRCLIB** REST API (`https://lrclib.net/api/get`)

## Accounts & Cloud Personalization (Phase 8 — Optional Sign-In)
- **Authentication:** Firebase Authentication (Google Sign-In via Android Credential Manager `androidx.credentials` + `googleid`, Firebase project `lets-vibe-app-1c2aa`)
- **Cloud Database:** Neon Serverless Postgres (`lets_vibe` database), keyed by `firebase_uid` + unique `@username`
- **Secure API Backend:** Lightweight Vercel serverless API (`backend/`) using `@neondatabase/serverless` + cryptographic Firebase ID token verification via Google JWKS (`jose`) — zero database credentials ever shipped inside the Android APK

## Testing
- **JVM Unit Tests:** JUnit 4/5, Kotlinx Coroutines Test, OkHttp MockWebServer (verifying parsers, LRU cache eviction/promotion, offline shuffle, Spotify matching, backup JSON round-trip, taste profile scoring, playback mode cycling)
- **Backend Tests:** Node `node:test` unit tests verifying Firebase JWT validation, username normalization, and taste profile aggregation
