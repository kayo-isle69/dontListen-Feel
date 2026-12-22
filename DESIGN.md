# DESIGN.md — Let's Vibe ("We don't listen, we feel.")

> Adapted from `awesome-design-md` Suno listening-room design language (`getdesign.md` — third-party analysis, not affiliated with Suno; `https://getdesign.md/design-md/suno`, `https://getdesign.md/license`).

## 1. Atmosphere & Philosophy
A dark, intimate listening-room interface where warm ivory pill buttons and an expressive editorial serif sit on near-black (`#101012`). Subtle amber-to-magenta radial auras glow behind the hero and app preview, echoing the warmth of music playing when the signal drops.

## 2. Color Tokens
- `--canvas`: `#101012` (primary page background)
- `--surface`: `#19191b` (elevated cards & app mockup shell)
- `--surface-raised`: `#252529` (interactive controls & secondary pills)
- `--surface-control`: `#1c1c1f` (outlined pills & badges)
- `--hairline`: `#303032` (card & button borders)
- `--hairline-strong`: `#424246` (hover borders)
- `--primary`: `#f7f4ef` (ivory primary CTA fill & primary text)
- `--on-primary`: `#101012` (text on ivory primary CTA)
- `--ink-soft`: `#c2c2c1` (secondary copy)
- `--ink-muted`: `#8f8f94` (captions & metadata)
- `--aura-orange`: `#e66121` (warm hero glow)
- `--aura-pink`: `#e64468` (secondary hero glow)
- `--accent-pink`: `#fd429c` (highlight accent)
- `--accent-green`: `#02d95c` (offline-ready / saved status indicator)

## 3. Typography
- **Display / Hero Serif:** `Instrument Serif`, Georgia, serif (editorial warmth, tight tracking `-0.02em`)
- **UI & Body Sans:** `Plus Jakarta Sans`, system-ui, -apple-system, sans-serif
- **Monospace Metadata:** `JetBrains Mono`, ui-monospace, monospace (version, APK size, track progress)

## 4. Component Rules
- **Primary CTA (Download App):** Full pill (`9999px`), `#f7f4ef` fill, `#101012` bold text, subtle warm lift on hover.
- **Update CTA (Dotted Pill beside Download):** Compact pill (`9999px`), `1.5px dotted rgba(247, 244, 239, 0.45)`, subtle translucent fill, triggers in-place update package download.
- **Secondary CTA (See Project):** Full pill (`9999px`), `#1c1c1f` surface, `1px solid #303032` hairline, `#f7f4ef` text.
- **Support CTA (Buy Me a Coffee):** Full pill (`9999px`), `#1c1c1f` surface with warm coral/amber tint border (`rgba(230, 97, 33, 0.45)`) and warm hover glow.
- **App Showcase Card:** `#19191b` surface, `24px` radius, `1px solid #303032`, deep ambient shadow (`0 28px 80px rgba(0, 0, 0, 0.65)`).
