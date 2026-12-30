---
stage: 04_tv-clock-ui
status: complete
date: 2026-12-20
---

# 04_tv-clock-ui Handoff

## Delivered
- **Decoupled Theme & Occasion Tinting (`app/src/main/java/com/clockapp/ui/theme/ClockAppTheme.kt`)**:
  - 3 dark OLED-friendly palettes (`MidnightGold`, `NajafEmerald`, `PureObsidian`) and `ClockPalettes.resolve(...)` supporting toggleable `CELEBRATION` (emerald/gold), `MOURNING` (dignified crimson/silver), and `NEUTRAL` accent tinting.
- **Decoupled Clock Faces (`app/src/main/java/com/clockapp/ui/clock/`)**:
  - `AnalogClockFace.kt`: dark Islamic Canvas dial with subtle 8-pointed star motif, 60 ticks, 12 numerals in the active **Numeral Script**, and selectable sweeping vs. ticking second hand.
  - `DigitalClockFace.kt`: bold LTR-preserved `HH:MM(:SS)` tabular digits in active **Numeral Script**, 12h (`ص / م`) default with 24h & seconds toggles, scaled for both Dashboard and Minimal layouts.
- **TV Dashboard, Overlays & Live Controller (`app/src/main/java/com/clockapp/ui/dashboard/`)**:
  - `NightDimmingPolicy.kt` & `TimeDisplayFormatter`: overnight Night Dimming schedule evaluator + Numeral-Script-aware countdown and milestone formatters.
  - `ClockDashboardController.kt`: live clock ticker, Hijri/Liturgical Night updates, foreground Scheduled Du'a + Rotation Pool + Adhan orchestration, Stream Catalog auto-sync, and Quick Action Dock commands.
  - `DashboardScreen.kt`: full-screen **Horizontal (16:9)** side-by-side and **Vertical (9:16)** stacked **Dashboard** layouts (primary Hijri Date, subtle Gregorian date, Religious Occasion & post-Maghrib `الليلة:` banner, prominent next-Adhan countdown, Prayer Milestones grid with Ramadan Imsak highlight, compact Now-Playing Du'a bar), **Minimal** full-screen layout, and visual **Night Dimming** scrim (no pixel shifting).
  - `AdhanView.kt`: full-screen Adhan presentation with animated concentric rings, authentic Twelver Shia Adhan text lines, and remote Back/OK dismissal.
  - `DuaTextReaderOverlay.kt`: expandable couch-readable vowelled Arabic Du'a reader with logical D-pad Up/Down scrolling (works across `0° / 90° / 270°`).
  - `QuickActionDock.kt`: zero-clutter 5-second auto-hiding D-pad dock exposing Clock Face, Screen Layout, Display Orientation, Numeral Script, ±1 Hijri Offset, Du'a controls, Mute, and Settings.
- **`MainActivity.kt`**: wired live `ClockDashboardController`, layered Back priority (Settings → Adhan View → Du'a Reader → Quick Action Dock → 2s double-Back exit), and temporary Settings preview stub (`تجربة الأذان` & `تجربة التعتيم الليلي`) ready for Stage 05 replacement.
- Unit tests: `ThemeResolutionTest` (2), `NightDimmingAndCountdownTest` (2).

## Interfaces & Entry Points for Next Stage
- `MainActivity.kt`: replace `Stage04SettingsStub` with Stage 05's full Settings UI and gate initial entry on `!settings.onboardingCompleted` for the 3-step first-run TV setup wizard.
- `ClockDashboardController`: exposes `updateSettings { ... }`, `triggerTestAdhan()`, `previewNightDimming()`, and `uiState` for Stage 05 onboarding and Settings screens.

## Verification Run
- Command: `.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon`
- Result: `BUILD SUCCESSFUL`; **44/44 unit tests passed** (`ThemeResolutionTest` 2/2, `NightDimmingAndCountdownTest` 2/2, plus 40 Stage 01–03 tests); debug APK built at `app/build/outputs/apk/debug/app-debug.apk`.

## Open Notes / Deferred Items
- Pending human confirmation of Stage 04's `## Check` (cold D-pad walkthrough in Horizontal and Vertical modes on TV emulator or device) before writing `pass` to `output/check.md`.
