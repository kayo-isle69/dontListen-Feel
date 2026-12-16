# Phase 1 Spec — Android Project Scaffold, Material You Shell & GitHub Actions CI

## Goal
Create a clean, compile-ready, single-module Android project (`com.dontlistenufeel.app`, `minSdk 26`, `targetSdk 35`, `GPL-3.0`) with Material 3 / Material You Dynamic Color theming (Light & Dark), a working multi-tab Compose navigation shell (Home, Search, Library, Settings + MiniPlayer & expandable Now Playing sheet), Room + DataStore persistence foundation, manual `AppContainer` DI, and an automated GitHub Actions CI workflow that builds debug APKs and runs JVM unit tests.

## Functional Requirements
1. **Gradle Kotlin DSL Project**:
   - Version catalog (`gradle/libs.versions.toml`) with verified compatible AGP, Kotlin, KSP, Compose BOM, Navigation Compose, Media3, Room, DataStore, Coil 3, OkHttp, Kotlinx Serialization, and NewPipeExtractor (plus `desugar_jdk_libs_nio` core library desugaring for `minSdk 26`).
   - Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`) configured for CI.
   - ProGuard/R8 rules including NewPipeExtractor Rhino keep rules.
2. **Android Manifest & Permissions**:
   - `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` (API 33+), `READ_MEDIA_AUDIO` (API 33+), `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`).
   - Adaptive launcher icon + clean Material 3 XML base theme + edge-to-edge activity support.
3. **Material You / Material 3 Expressive Theme**:
   - Automatic `dynamicDarkColorScheme` / `dynamicLightColorScheme` on Android 12+ (`API 31+`) with curated expressive tonal fallback palettes on Android 8–11.
   - User-selectable theme mode (`SYSTEM`, `LIGHT`, `DARK`) and optional AMOLED pure-black dark surface toggle persisted in DataStore.
4. **Navigation Shell & Player Chrome**:
   - Bottom navigation across **Home**, **Search**, **Library**, and **Settings**.
   - Persistent docked **MiniPlayer** bar above bottom navigation + expandable **Now Playing** full-screen sheet (ready to wire to Media3 in Phase 3).
   - Interactive **Settings** screen already wired to real DataStore preferences (Theme mode, AMOLED black, Temp cache size cap 500 MB–2 GB, Clear temp cache on exit, Include local music in offline shuffle, Exclude short clips <30s).
5. **Persistence Foundation**:
   - `AppDatabase` (Room) initialized cleanly in `AppContainer` with `TrackEntity` foundation + `UserPreferencesRepository` (DataStore) with JVM unit tests verifying settings validation & defaults.
6. **GitHub Actions CI**:
   - `.github/workflows/android-ci.yml` running on `ubuntu-latest` with JDK 21: caches Gradle, runs `./gradlew testDebugUnitTest assembleDebug`, and uploads the debug APK artifact (plus tagged release APK job).
