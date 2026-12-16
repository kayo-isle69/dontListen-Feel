# Product Guidelines — don't listen u Feel

## Visual Identity & Design System
- **Material You / Material 3 Expressive:** Built natively with Jetpack Compose Material 3.
- **Dynamic Color:** Automatically adapts to the user's Android wallpaper on Android 12+ (`dynamicDarkColorScheme` / `dynamicLightColorScheme`), with a curated expressive Material 3 tonal palette fallback on Android 8–11.
- **Light & Dark Modes:** Full support for System, Light, and Dark themes (plus optional pure-black OLED surface toggle in Dark mode).
- **Expressive Surfaces & Typography:** High-contrast legible hierarchy, rounded expressive containers, smooth state transitions, and crisp album artwork presentation.

## UX & "Feel" Principles
1. **Zero Dead Air:** Losing connectivity must never crash playback or throw blocking error dialogs. Playback should gracefully absorb disconnects via the temp cache and Offline Flow.
2. **Instant Gratification:** Promoting a temp-cached song to a permanent download must feel instantaneous, with clear visual confirmation (cached badge -> saved badge).
3. **One Unified Library:** Never force users to treat local phone music as a second-class citizen. A song is a song — whether streamed, temp-cached, permanently downloaded, or already on the phone.
4. **Honest, Non-Intrusive Feedback:** Show subtle pills/badges (*"Offline · Playing cached vibe"*, *"Saved from temp cache"*, *"38/40 matched"*) instead of intrusive popups.
5. **Respect Storage & Data:** Never fill the phone silently (strict LRU temp cap), never waste data on <3s skips, and never clutter the library with WhatsApp voice notes or ringtones.

## Engineering & Code Philosophy (Ponytail)
- **Smallest Complete Solution:** Prefer a clean single-module Kotlin architecture over unnecessary multi-module ceremony.
- **Platform First:** Leverage native AndroidX Media3, Room, `MediaStore`, and Compose Material 3 primitives directly rather than wrapping them in extra abstraction layers.
- **Lean Dependencies:** Only add battle-tested open-source libraries that pull real weight.
- **Test Non-Trivial Logic:** Every parser (InnerTube, Spotify URL/CSV, LRCLIB), cache eviction/promotion rule, offline shuffle selector, and matcher gets fast JVM unit tests that run in GitHub Actions CI.
- **Explicit Shortcuts:** Any intentional v1 simplification gets a clear `// shortcut: <limit>, <when to upgrade>` comment.
