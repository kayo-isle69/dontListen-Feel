# don't listen u Feel

> **Open-source (GPL-3.0), 100% client-side Android music streaming, offline-continuity, and local audio player.**
> *Stream freely. Cached as you listen. Ready offline.*

---

## Key Features

- **100% Client-Side Streaming (Zero Backend, Zero Login):** Searches and streams directly from YouTube Music (**InnerTube**) with automatic **NewPipeExtractor** fallback.
- **Play + Eager LRU Temp Cache:** Every track you listen to past 3 seconds is automatically downloaded in full in the background into a persistent LRU temp cache (configurable `100 MB`–`2048 MB` cap + optional *Clear temp on exit* toggle).
- **Instant Zero-Network Save to `Music/DontListenUFeel/`:** Tap **Download** on any song already in temp cache and it promotes instantly to your phone's public `Music/DontListenUFeel/` folder via Android `MediaStore` — **zero re-downloading**.
- **Seamless Offline Flow:** When signal drops mid-session, playback finishes uninterrupted from temp cache and automatically transitions into **Offline Shuffle** across your temp-cached + downloaded songs (with a toggle to include local phone music), showing a subtle *"Offline · Playing cached vibe"* pill.
- **Unified Local Phone Music:** Scans Android `MediaStore` (`MP3`, `M4A`, `FLAC`, `OGG`, `WAV`) into the exact same library & queue model as streamed tracks — mix local phone files and streamed songs in the same playlists. Automatically deduplicates `Music/DontListenUFeel/` and filters out short clips (`<30s`) and voice-note folders.
- **Zero-Login Spotify Playlist Import:** Paste any public Spotify playlist link (no Spotify login or API key needed) or import an Exportify CSV file (for private playlists & Liked Songs), match against YouTube Music with manual per-track re-matching, and tap **Save & Download**.
- **Daily-Driver Controls:** Material You / Material 3 Expressive dynamic wallpaper theme (Light, Dark & Pure Black OLED), Home Quick Picks + Smart Radio auto-queue, full queue reordering, synced live lyrics (LRCLIB, cached offline, tap-to-seek), sleep timer, playback speed, built-in Android Equalizer & Bass Boost, and local JSON backup & restore.

---

## Tech Stack

- **Platform:** Android (`minSdk 26` / Android 8.0+, `compileSdk 36`, `targetSdk 35`)
- **Language & UI:** Kotlin 2.3 + Jetpack Compose + Material 3 Dynamic Color + Navigation Compose + Coil 3
- **Audio Engine:** AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `OkHttpDataSource`) + Android `Equalizer` & `BassBoost`
- **Persistence:** Room (KSP) + Jetpack DataStore Preferences + `kotlinx.serialization`
- **Sources:** Direct YouTube Music InnerTube REST + NewPipeExtractor `v0.27.1` + LRCLIB + Public Spotify Embed/CSV Parser

---

## Building & CI

This repository includes a ready-to-run GitHub Actions workflow at [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml):
- Runs `gradle testDebugUnitTest` and `gradle assembleDebug` on every push to `main`, PR, and `v*` tag.
- Uploads the compiled debug APK (`dont-listen-u-feel-debug-apk`) and JUnit test reports as workflow artifacts.

To build locally in Android Studio or with Gradle 8.14.3+ and JDK 17/21:

```bash
gradle testDebugUnitTest assembleDebug
```

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
