---
title: Android TV Platform & Architecture Rules
description: Kotlin/Compose TV stack, package layout, 0/90/270 rotation with D-pad remapping, background Adhan FGS, and lifecycle rules
type: reference
status: active
---

# Android TV Rules - stack, orientation, audio focus, and lifecycle

ADRs in force: [ADR-0001](../docs/adr/0001-foreground-wall-clock-over-dreamservice.md), [ADR-0002](../docs/adr/0002-kotlin-compose-for-tv.md), [ADR-0005](../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md).

## 1. Platform & Dependencies

- **Language & UI**: Native Kotlin + Jetpack Compose for TV (`androidx.tv:tv-material`, `androidx.tv:tv-foundation`), Material 3 primitives where needed.
- **SDK range**: `minSdk = 26` (Android 8.0 Oreo), `targetSdk = 35` (Android 15), `compileSdk = 37`.
- **Media**: AndroidX `Media3` (`media3-exoplayer`, `media3-session`, `media3-datasource`) with `SimpleCache` for LRU disk caching.
- **Persistence**: Jetpack DataStore (Preferences / Proto) for settings and offsets.
- **Locale & RTL**: Arabic-only UI (`ar`), forced `LayoutDirection.Rtl` across the entire app.
- **Numeral formatting**: Dedicated single formatter utility converting digits to **Eastern Arabic Numerals** (`٠–٩`) or **Western Numerals** (`0–9`) based on the active **Numeral Script** setting—used uniformly by clocks, dates, countdowns, milestones, and settings.

## 2. Target Android Package Structure (`app/`)

Created in Stage 01 and populated by subsequent stages; keep clock faces and theme isolated so aesthetics can change later without touching domain or audio code:

```
app/src/main/java/com/clockapp/
├── domain/          # Stage 02: pure Kotlin (zero Android imports) — prayer math, Hijri, occasions, cities, Du'a scheduler
├── data/            # Stage 02/03: DataStore settings, offline JSON/raw loaders, Stream Catalog repository, IP lookup
├── audio/           # Stage 03: Media3 controller, LRU cache, silent fallback, volume/fade-in, preemption state machine
├── adhan/           # Stage 03: AlarmManager scheduler, BroadcastReceivers (BOOT/TIME/TIMEZONE), Foreground Media Service, optional overlay
└── ui/
    ├── orientation/ # Stage 01: Display Orientation container (0°/90°/270° + native portrait detection + D-pad remapper)
    ├── theme/       # Stage 01/04: Dark OLED tokens + occasion accent tinting (decoupled for future redesigns)
    ├── clock/       # Stage 04: Analog & Digital Clock Faces (decoupled from Dashboard state)
    ├── dashboard/   # Stage 04: 16:9 Horizontal & 9:16 Vertical Dashboard/Minimal, Adhan View, Du'a bar & reader, Quick Action Dock, Night Dimming
    └── settings/    # Stage 05: 3-step first-run TV wizard + Settings screens
```

## 3. Display Orientation (`0° / 90° / 270°`) & D-Pad Remapping

- Supported **Display Orientation** values: `HORIZONTAL_0`, `VERTICAL_90_CW`, `VERTICAL_270_CCW`.
- **Native portrait detection**: If the Android window itself already reports `height > width` (e.g., signage OS or portrait emulator), render the 9:16 stacked layout natively without applying extra canvas rotation.
- **Landscape-locked TV rotation**: When `width > height` and a vertical mode is selected, rotate the root Compose container by `90f` or `270f` with swapped width/height constraints so the UI fills 100% edge-to-edge.
- **D-pad remapping**: Intercept `KeyEvent` at the root when in-app rotation is active and remap `KEYCODE_DPAD_UP / DOWN / LEFT / RIGHT` to match physical screen directions across every surface (Dashboard, Minimal, Adhan View, Du'a Reader, Quick Action Dock, Onboarding, Settings).
- Apply the same active rotation angle to the optional `SYSTEM_ALERT_WINDOW` floating Adhan banner.

## 4. Foreground Wall-Clock Lifecycle

- Keep screen awake via `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` while the Activity is foreground.
- **No pixel shifting** (explicitly excluded).
- **Night Dimming**: Overlay/window brightness reduction during configurable late-night hours; never alters audio scheduling.
- **Double-Back to exit**: Pressing Back closes active overlays first (Adhan View, Du'a Reader, Quick Action Dock); on the bare clock screen, require a second Back press within 2 seconds (with brief Arabic toast) before exiting.
- **Auto-Launch on Boot**: Optional toggle backed by `RECEIVE_BOOT_COMPLETED` receiver (respecting Android background start rules / system permission where applicable).

## 5. Background Adhan Scheduler & Audio Focus

- Schedule exact next **Adhan Trigger** via `AlarmManager.setExactAndAllowWhileIdle` (re-scheduled after every Adhan, device boot, timezone change, time change, and settings change).
- On trigger while app is in background: start a `ForegroundService` (`foregroundServiceType="mediaPlayback"`), request `AUDIOFOCUS_GAIN_TRANSIENT` via `AudioFocusRequest` to pause/duck other TV apps, play Adhan, expose `MediaSession` controls so remote Pause/Stop dismisses it, and abandon focus cleanly on completion.
- Never force raw background Activity starts (blocked on Android 12–14). Only show a floating visual Adhan banner over other apps if the user explicitly opts in and grants `SYSTEM_ALERT_WINDOW`.
