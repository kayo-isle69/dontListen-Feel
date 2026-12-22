# Specification — Phase 8: Let's Vibe

## Overview
Upgrade **don't listen u Feel** into **Let's Vibe** (*"We don't listen, we feel."*), fixing background process survival and Bluetooth/AirPods headphone controls, adding a full lock-screen & notification media player, revamping Now Playing, Home, Search ("Let's vibe"), and Library, connecting Firebase Authentication (Google Sign-In) + Neon Postgres via a secure Vercel backend for personalized taste profiles, and adding an in-place dotted **Update** button to the landing page.

## Functional Requirements

### Bug Fixes
- **(A) Background Playback Survival:** Keep playback alive when offline or when the user switches to another app and types. Use `WAKE_LOCK` + `C.WAKE_MODE_NETWORK`, reliable `MediaController` binding to `PlaybackService`, `ContextCompat.startForegroundService`, runtime `POST_NOTIFICATIONS` permission request on Android 13+, and resilient offline track transitions.
- **(B) Full Headphone / AirPods Controls + Settings Toggle:** Support play, pause, next, and previous via Bluetooth headsets/AirPods using a `ForwardingPlayer` in `PlaybackService`, `MediaButtonReceiver`, and `MediaSession.Callback.onMediaButtonEvent` gated by a persisted **Headphone & AirPods Controls** toggle in Settings.

### Features & Modifications
1. **Notification & Lock Screen Media Player:** Pinned top media notification & lock-screen player with track title, artist, album art, play/pause, next, previous, seekbar, and tap-to-open `MainActivity`.
2. **Now Playing Screen:** Edge-to-edge full-width `1:1` unstretched album artwork; left transport button cycles **Normal → Shuffle → Repeat Song** with clear icon & tint state; right transport button toggles **Like / Heart** feeding the taste profile.
3. **Home & Search ("Let's vibe"):**
   - Compact Offline Vibe card on Home; compact search bar; rename **"Search" → "Let's vibe"** and **"YouTube Music" → "Listen online"**; keep **"Find your next feel"**.
   - Never-empty Search: vertical list of ≥3 artists (round avatar + name under it) sourced from search history → top 3 artists from imported playlists → YouTube Music trending artists, followed by recently searched songs in order.
   - Song search results order: top matching Artist (with Follow button) → searched song → popular songs from that artist & similar recommendations.
4. **Home Screen Vibe:** Alive, editorial layout showing only the 3 latest played songs vertically (compact) → Popular Artists tailored to user's taste profile (or worldwide for new users) → personalized/worldwide popular song mix → after ~20 songs, show *"If you didn't find what you like, try searching for a song, artist or genre"* + Open Search button.
5. **Library Overhaul:**
   - Remove top filter chips (All, Downloaded, etc.).
   - Local scan button reports **previous count, newly found count, and new total**.
   - `+` button opens 3 options: **New playlist**, **Import playlist** (Spotify import), and **Quick Vibe Mix** (1-tap auto-playlist from top/offline tracks).
   - Keep **Import Spotify playlist** card; below it show **3 playlists** ordered by last played with an expand/collapse down/up arrow.
   - Below playlists, show **Followed Artists** updating live on Follow/Unfollow.
6. **Branding:** Display name **"Let's Vibe"** (keeping `applicationId = "com.dontlistenufeel.app"` for seamless updates); launch splash with logo and *"We don't listen, we feel."*
7. **Accounts & Cloud Taste Profile (Firebase Auth + Neon Postgres + Secure Vercel Backend):**
   - Google Sign-In via Firebase Auth + Android Credential Manager.
   - First-login unique `@username` picker + optional quick genre/artist picker.
   - Taste profile saved in Neon Postgres keyed by `firebase_uid` + `username`: `favorite_genres`, `favorite_artists`, `themes`, `moods`, `listening_personality`, evolving from imports, searches, plays, skips, repeats, likes, follows, and listening time.
   - **Zero database credentials in APK:** Android talks exclusively to the Vercel backend with `Authorization: Bearer <firebase_id_token>`, verified cryptographically via Firebase JWKS.
8. **Website Update Button & Signing Consistency:**
   - Rebrand [docs/index.html](../../../docs/index.html) to **Let's Vibe** and add a small dotted **"Update"** button beside **Download App** for in-place updates (consistent signing keystore + bumped `versionCode`).
   - Do NOT push directly to GitHub; verify locally and report before pushing.
