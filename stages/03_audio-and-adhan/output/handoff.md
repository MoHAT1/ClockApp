---
stage: 03_audio-and-adhan
status: complete
date: 2026-12-20
---

# 03_audio-and-adhan Handoff

## Delivered
- **Bundled offline audio slots (`app/src/main/res/raw/`)**: 6 valid PCM WAV placeholder audio files (`adhan_standard.wav`, `adhan_fajr_alt.wav`, `dua_sabah.wav`, `dua_ahd.wav`, `dua_faraj.wav`, `dua_fallback_core.wav`) ready to swap with user-supplied MP3/M4A recitations using the same base filenames.
- **Bundled offline Arabic Du'a texts (`app/src/main/assets/duas_text/duas_text_bundle.json`)**: vowelled Arabic reading texts for all 20 core, daily, weekly, occasion, and rotation Du'as.
- **`app/src/main/java/com/clockapp/data/`**:
  - `ClockSettings.kt` & `ClockSettingsRepository.kt`: Jetpack DataStore Preferences persistence for all location, prayer, Hijri, display, orientation, theme, dimming, boot, Adhan, Du'a, and Stream Catalog settings.
  - `StreamCatalogModels.kt` & `StreamCatalogRepository.kt`: remote HTTPS JSON Stream Catalog parser/fetcher (8s timeout), local persistence of last good catalog for offline restarts, and URL validation.
  - `DuaTextRepository.kt`: offline asset reader prioritizing `textInlineAr` from Stream Catalog entries before falling back to bundled Arabic texts.
- **`app/src/main/java/com/clockapp/audio/`**:
  - `AudioResolutionEngine.kt`: Bundled vs. Streamed resolution, separate Fajr Adhan support, deterministic silent offline fallback (`nextBundledFallbackDua`), and 3-second Adhan fade-in gain calculation.
  - `AudioCacheProvider.kt`: Media3 `SimpleCache` with 250 MB LRU eviction (`LeastRecentlyUsedCacheEvictor`) + `clearCache()` / `cacheBytesUsed()`.
  - `ClockAudioEngine.kt`: unified Media3 `ExoPlayer` controller with `StateFlow<AudioPlaybackState>`, immediate Du'a cancellation on Adhan, 3-second Adhan fade-in, independent Adhan/Fajr/Du'a gain, 5-second overlap queue pause, silent fallback on stream errors, and transient `AudioFocusRequest` handling.
- **`app/src/main/java/com/clockapp/adhan/` & `ClockApp.kt`**:
  - `AdhanAlarmPlanner.kt` & `AdhanAlarmScheduler.kt`: exact `AlarmManager.setExactAndAllowWhileIdle` scheduling with fallback when exact-alarm permission is unavailable.
  - `AdhanAlarmReceiver.kt` & `SystemRescheduleReceiver.kt`: exact alarm trigger, rescheduling on boot/time/timezone/permission events, and optional Auto-Launch on Boot.
  - `AdhanPlaybackService.kt`: foreground media playback service (`foregroundServiceType="mediaPlayback"`) with Media3 `MediaSession` (TV remote Pause/Stop dismissal) and automatic rescheduling of the next Adhan.
  - `FloatingAdhanOverlay.kt`: opt-in `SYSTEM_ALERT_WINDOW` floating Arabic Adhan banner rotated cleanly to match `0° / 90° / 270°` Display Orientation.
  - `ClockApp.kt` (`AppContainer`) & updated `AndroidManifest.xml` + `MainActivity.kt` foreground visibility tracking.
- Unit tests: `StreamCatalogParserTest` (3), `AudioResolutionEngineTest` (3), `AdhanAlarmPlannerTest` (2).

## Interfaces & Entry Points for Next Stage
- `(application as ClockApp).container`: exposes `settingsRepository`, `streamCatalogRepository`, `duaTextRepository`, `audioCacheProvider`, `audioEngine`, and `adhanAlarmScheduler`.
- `audioEngine.state: StateFlow<AudioPlaybackState>` — drives Stage 04's **Adhan View** (`PlaybackMode.ADHAN`), compact **Now-Playing Du'a** bar (`PlaybackMode.DUA`), Play/Pause/Skip/Mute controls, and expandable **Du'a Text Reader** (`duaTextRepository.getReadingText(...)`).
- `AdhanPlaybackService.start(context, milestone, isTest = true)` — ready for Stage 05's `"تجربة الأذان"` button.

## Verification Run
- Command: `.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon`
- Result: `BUILD SUCCESSFUL` (42 tasks); **40/40 unit tests passed** (8 new Stage 03 tests: `StreamCatalogParserTest` 3/3, `AudioResolutionEngineTest` 3/3, `AdhanAlarmPlannerTest` 2/2; plus 32 earlier tests); debug APK assembled cleanly.

## Open Notes / Deferred Items
- Placeholder `.wav` chimes are bundled for testing; Stage 05 handoff will include exact instructions for replacing them with the user's preferred reciters.
