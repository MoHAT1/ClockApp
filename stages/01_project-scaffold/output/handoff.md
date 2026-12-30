---
stage: 01_project-scaffold
status: complete
date: 2026-12-20
---

# 01_project-scaffold Handoff

## Delivered
- Root Gradle 9.4.1 project (`gradlew`, `gradlew.bat`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `local.properties`, `.gitignore`) with version catalog `gradle/libs.versions.toml` (AGP `9.2.1`, Kotlin `2.2.21`, `compileSdk = 37`, `minSdk = 26`, `targetSdk = 35`, Jetpack Compose BOM `2026.05.00`, `androidx.tv:tv-material:1.0.1`, Media3 `1.9.0`, DataStore `1.1.7`, Kotlinx Serialization `1.9.0`).
- Android TV manifest (`app/src/main/AndroidManifest.xml`) declaring Leanback & standard launchers, optional touchscreen, Arabic RTL, exact alarm / foreground media playback / boot / opt-in overlay permissions, TV banner (`tv_banner.xml`), and adaptive launcher icon.
- `app/src/main/java/com/clockapp/ui/orientation/`:
  - `DisplayOrientation.kt` (`HORIZONTAL_0`, `VERTICAL_90_CW`, `VERTICAL_270_CCW`, `ResolvedOrientation`, `resolveOrientation` with native portrait detection).
  - `DpadKeyRemapper.kt` (`DpadDirection`, `remapDpadDirection`, Compose `Key`/`FocusDirection` adapters).
  - `OrientationContainer.kt` (full-screen swapped-axis rotated Compose `Layout`, `LocalResolvedOrientation`, forced `LayoutDirection.Rtl`, and post-bubble D-pad focus remapping).
- `app/src/main/java/com/clockapp/ui/format/NumeralFormatter.kt` (`NumeralScript.EASTERN_ARABIC` / `WESTERN`, `format`, `formatInt`).
- `app/src/main/java/com/clockapp/ui/theme/ClockAppTheme.kt` (`ClockPalette`, `ClockPalettes.MidnightGold`, `LocalClockPalette`, Arabic RTL wrapper).
- `app/src/main/java/com/clockapp/MainActivity.kt` (`FLAG_KEEP_SCREEN_ON`, 2-second double-Back exit confirmation toast, interactive TV host shell for testing orientation and numeral toggles).
- Unit tests: `DisplayOrientationTest` (6), `DpadKeyRemapperTest` (5), `NumeralFormatterTest` (4).

## Interfaces & Entry Points for Next Stage
- `com.clockapp.ui.format.NumeralScript` & `NumeralFormatter` — shared formatting utility for all dates, times, and countdowns.
- `com.clockapp.ui.orientation.DisplayOrientation`, `OrientationContainer`, and `LocalResolvedOrientation` — root host wrapping all downstream screens.
- Pure-Kotlin domain package slot ready at `app/src/main/java/com/clockapp/domain/` (Stage 02).

## Verification Run
- Command: `.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon`
- Result: `BUILD SUCCESSFUL` (42 tasks executed); **15/15 unit tests passed** (`NumeralFormatterTest`: 4/4, `DisplayOrientationTest`: 6/6, `DpadKeyRemapperTest`: 5/5); debug APK produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Open Notes / Deferred Items
- Updated `_shared/android-tv-rules.md` to record `compileSdk = 37` matching the locally installed Android 17 (API 37.0) SDK while preserving `minSdk = 26` and `targetSdk = 35`.
- Notice: Gradle requires access to `~/.gradle` and Maven caches outside the sandbox on this Windows environment.
