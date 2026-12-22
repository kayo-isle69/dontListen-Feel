# Implementation Plan — Phase 8: Let's Vibe

## Phase 1: Infrastructure (Firebase Auth, Neon Postgres & Secure Vercel Backend)
- [x] Task: Configure Firebase project (`lets-vibe-app-1c2aa`), Android apps, SHA-1/SHA-256 fingerprints, and `app/google-services.json`
- [x] Task: Create isolated `lets_vibe` Neon Postgres database and initialize SQL schema (`users`, `taste_profiles`, `taste_events`, `followed_artists`)
- [x] Task: Build & test secure Vercel backend (`backend/`) verifying Firebase ID tokens via JWKS and reading/writing Neon with `@neondatabase/serverless`
- [x] Task: Deploy backend to Vercel (`https://lets-vibe-api.vercel.app`) with `DATABASE_URL` and `FIREBASE_PROJECT_ID` secrets

## Phase 2: Background Survival, Headset Controls & Notification/Lock-Screen Player
- [x] Task: Add `WAKE_LOCK`, `MediaButtonReceiver`, `MediaBrowserService` intent filter, and `C.WAKE_MODE_NETWORK`
- [x] Task: Upgrade `PlaybackService` with `ForwardingPlayer`, `onMediaButtonEvent` (respecting `headphoneControlsEnabled`), `DefaultMediaNotificationProvider`, lock-screen artwork, and `sessionActivity`
- [x] Task: Wire `PlaybackController` to bind `MediaController`, start foreground service reliably, track play/skip/repeat/duration signals, and support 3-state mode cycling (`NORMAL -> SHUFFLE -> REPEAT_ONE`)
- [x] Task: Add Headphone & AirPods Controls toggle in Settings + runtime `POST_NOTIFICATIONS` request in `MainActivity`
- [x] Task: Add JVM unit tests for playback mode cycling, headset button gating, and queue transitions

## Phase 3: Branding ("Let's Vibe") & Now Playing Upgrade
- [x] Task: Rename display strings to **Let's Vibe** and add animated launch splash (*"We don't listen, we feel."*)
- [x] Task: Upgrade Now Playing with edge-to-edge `1:1` unstretched artwork, 3-state mode left button, and Like/Heart right button

## Phase 4: Room Schema, InnerTube Artist/Discovery Support & Taste Profile Engine
- [x] Task: Upgrade Room DB (v4 + non-destructive `MIGRATION_3_4`) with `SearchHistoryEntity`, `FollowedArtistEntity`, `LikedTrackEntity`, and `PlaylistEntity.lastPlayedAt`
- [x] Task: Extend `InnerTubeClient` & `MusicRepository` for artist search/cards, trending artists/songs, personalized mixes, and local scan delta counts (`previousCount`, `newCount`, `totalCount`)
- [x] Task: Implement `TasteProfileEngine` + `CloudApiClient` + `AccountProfileManager` (Google Sign-In via Credential Manager, unique `@username`, optional onboarding picker)
- [x] Task: Add JVM unit tests for `TasteProfileEngine`, search history ordering, local scan delta math, and artist parsing

## Phase 5: Home, Search ("Let's vibe") & Library UI Overhaul
- [x] Task: Redesign `HomeScreen` (compact Offline Vibe, 3 latest played songs, personalized/worldwide Popular Artists, 20+ song mix + search prompt CTA)
- [x] Task: Redesign `SearchScreen` ("Let's vibe", compact search bar, "Listen online", never-empty 3+ vertical artists + recent songs, structured Artist -> Song -> Popular/Similar results)
- [x] Task: Redesign `LibraryScreen` (no top filter chips, scan delta feedback, 3-option `+` menu with Quick Vibe Mix, 3-playlist showroom with expand/collapse arrow, Followed Artists)
- [x] Task: Add Account / Sign-In / Username / Onboarding UI and wire into `MainActivity` & `SettingsScreen`

## Phase 6: Website Dotted "Update" Button, CI Signing & Verification
- [x] Task: Update `docs/index.html`, `DESIGN.md`, `app/build.gradle.kts` (`versionCode = 2`, `versionName = "0.2.0"`, persistent signing config), and `.github/workflows/android-ci.yml`
- [x] Task: Run backend tests, live API security checks, and code quality review locally without pushing to GitHub
