# Phase 1 Plan — Android Project Scaffold, Material You Shell & GitHub Actions CI

- [x] **Task 1.1:** Configure root Gradle Kotlin DSL (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/`) and `app/build.gradle.kts` + `proguard-rules.pro`
- [x] **Task 1.2:** Create `AndroidManifest.xml`, launcher icons, strings/themes resources, `DontListenApp` + `AppContainer`
- [x] **Task 1.3:** Implement DataStore `UserPreferencesRepository` and Room `AppDatabase` base schema (`TrackEntity`, `TrackDao`)
- [x] **Task 1.4:** Implement Material You / Material 3 Expressive theme (`Theme.kt`, `Color.kt`, `Type.kt`) and Compose navigation shell (Home, Search, Library, Settings, MiniPlayer, NowPlayingSheet)
- [x] **Task 1.5:** Add JVM unit tests for `UserPreferences` defaults/clamping and `TrackEntity` domain invariants
- [x] **Task 1.6:** Add `.github/workflows/android-ci.yml` and run pre-commit review (CodeRabbit CLI attempted — blocked by `TRPCWebSocketClosedError`; manual audit completed)
