---
stage: 02_shia-core-domain
status: complete
date: 2026-12-20
---

# 02_shia-core-domain Handoff

## Delivered
Pure-Kotlin domain layer under `app/src/main/java/com/clockapp/domain/` (verified zero `android.*` imports):
- `domain/prayer/JafariPrayerModels.kt` & `JafariPrayerCalculator.kt`:
  - Offline astronomical Ja'fari prayer calculator supporting **Leva Research Institute Qom** (`16.0° / 4.0° / 14.0°`) and **Tehran IGUT** (`17.7° / 4.5° / 14.0°`), twilight Maghrib vs. raw Sunset, Sunset-to-next-Fajr Islamic Midnight, Imsak (`Fajr - 10m`), per-milestone **Prayer Offsets** (`-30..+30`), **Adhan Trigger Modes** (`THREE_SHIA` default, `FIVE_ALL` option), high-latitude summer guard, and UTC-to-`ZoneId` DST-safe conversion.
- `domain/city/CityCatalog.kt`:
  - 48 offline Arabic cities across Iraq, Iran, Lebanon, Bahrain, Kuwait, Saudi Arabia (including Qatif & Al-Ahsa), Oman, UAE, Syria, and diaspora cities, with diacritic/hamza-normalized Arabic search.
- `domain/hijri/ShiaOccasionsCatalog.kt` & `HijriCalendarEngine.kt`:
  - Offline `HijrahChronology` (`islamic-umalqura`) conversion with `-2..+2` **Hijri Offset** (preserving actual civil weekday), 12:00 AM midnight rollover for **Hijri Date** and daytime **Religious Occasions**, and post-Maghrib **Liturgical Night** resolver surfacing `الليلة:` previews without advancing the displayed date (ADR-0003).
  - Full annual Twelver Shia occasions dataset covering all 14 Infallibles, both Fatimiyyah narrations (13 Jumada I & 3 Jumada II), `isLastDayOfMonth` handling for 29/30-day lunar months, visual tones (`CELEBRATION`, `MOURNING`, `NEUTRAL`), and Ramadan Imsak surfacing.
- `domain/dua/DuaScheduleModels.kt` & `DuaScheduler.kt`:
  - Complete Twelver Shia daily & weekly **Scheduled Du'a** planner (including Thursday evening *Du'a Kumayl*, Tuesday evening *Du'a al-Tawassul*, Friday *Nudbah* & *Simat*, Imam al-Sajjad's 7 daily Du'as, Ramadan nights *Du'a al-Iftitah* excluding Eid eve), deterministic overlap queue (`5s` gap), periodic **Rotation Pool**, 15-minute **Pre-Adhan Guard**, overnight **Quiet Hours** with optional Ramadan nights exception, and immediate **Adhan** preemption state transition.
- Unit tests under `app/src/test/java/com/clockapp/domain/`:
  - `JafariPrayerCalculatorTest` (6), `CityCatalogTest` (2), `HijriCalendarEngineTest` (4), `DuaSchedulerTest` (5).

## Interfaces & Entry Points for Next Stage
- `JafariPrayerCalculator.calculate(...)` -> `DailyPrayerSchedule` (`.orderedAdhanTriggers()`, `.nextAdhanAfter(...)`) for Stage 03's `AlarmManager` scheduler.
- `HijriCalendarEngine.resolveContext(now, todayMaghrib, hijriOffsetDays)` -> `LiturgicalContext` for Stage 03 scheduling & Stage 04 Dashboard display.
- `DuaScheduler` & `DuaPlaybackQueueState` + `DuaId` (`isBundledCore` marks the 4 bundled raw slots) for Stage 03's Media3 engine & Stream Catalog mapping.
- `CityCatalog` (`defaultCity`, `allCities`, `findById`, `search`) for Stage 03 DataStore defaults & Stage 05 onboarding/settings.

## Verification Run
- Command: `.\gradlew.bat testDebugUnitTest --no-daemon`
- Result: `BUILD SUCCESSFUL`; **32/32 unit tests passed** (17 new Stage 02 tests: `JafariPrayerCalculatorTest` 6/6, `CityCatalogTest` 2/2, `HijriCalendarEngineTest` 4/4, `DuaSchedulerTest` 5/5; plus 15 Stage 01 tests).
- Pure-Kotlin boundary check: zero `import android.` occurrences under `app/src/main/java/com/clockapp/domain/`.

## Open Notes / Deferred Items
- None; ready to advance to Stage 03 (`03_audio-and-adhan`).
