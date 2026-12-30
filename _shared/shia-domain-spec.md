---
title: Shia Domain Specification
description: Twelver Shia prayer math, Hijri rollover, Liturgical Nights, occasions, and Du'a scheduling rules
type: reference
status: active
---

# Shia Domain Specification - Ja'fari calendar, prayer, and Du'a rules

Terminology authority: [GLOSSARY.md](../GLOSSARY.md). Day-boundary rationale: [ADR-0003](../docs/adr/0003-midnight-hijri-rollover-with-evening-liturgy.md).

## 1. Prayer Milestones & Calculation Methods

Compute all daily **Prayer Milestones** 100% offline on-device from `(latitude, longitude, timezone, date)`.

| Calculation Method | Fajr Angle | Maghrib Angle | Isha Angle | Islamic Midnight |
|---|---|---|---|---|
| **Leva Research Institute, Qom** *(default)* | `16.0°` | `4.0°` | `14.0°` | Midpoint of Sunset → next Fajr |
| **Tehran IGUT** *(option)* | `17.7°` | `4.5°` | `14.0°` | Midpoint of Sunset → next Fajr |

- **Required displayed milestones**: Fajr (`الفجر`), Sunrise (`الشروق`), Dhuhr (`الظهر`), Sunset (`الغروب`), Maghrib (`المغرب` — twilight angle, never raw sunset), Islamic Midnight (`منتصف الليل الشرعي`).
- **Optional displayed milestones**: Imsak (`الإمساك`, default `Fajr - 10 min`, **auto-surfaced prominently during Ramadan**), Asr (`العصر`), Isha (`العشاء`).
- **Prayer Offsets**: Manual per-milestone integer minute adjustments (e.g., `-30` to `+30`) applied after astronomical calculation.
- **Adhan Triggers**: Default 3 triggers (**Fajr**, **Dhuhr**, **Maghrib**); toggleable 5-trigger mode adds **Asr** and **Isha**.

## 2. Location Setup (Offline-First)

- Built-in offline Arabic city database listing Saudi Arabia first (Al-Ahsa / Qatif / Eastern Province & major cities; the default), then the Gulf (Bahrain, Kuwait, Qatar, UAE, Oman), then Iraq, Lebanon, Syria, and key global Shia diaspora cities (e.g., Dearborn, London, Sydney, Toronto, Berlin).
- Each entry stores Arabic city name, Arabic country name, latitude, longitude, and IANA timezone ID.
- Fallbacks: manual latitude/longitude input + optional one-click online IP geolocation detect button during setup/settings.

## 3. Hijri Date, Rollover & Liturgical Nights

- **Base conversion**: `CrescentCalendar`, an offline astronomical forecast of naked-eye crescent visibility calibrated on the yearly booklets of Sayyid al-Sistani's office. Middle East locations use Najaf's horizon; other locations use their own. Never use `HijrahDate` / `islamic-umalqura`: it runs a day early in most months ([ADR-0006](../docs/adr/0006-crescent-visibility-month-starts.md)). The date looked up is `LocalDate.now().plusDays(hijriOffset)`.
- **Hijri Offset**: Manual `-2` to `+2` days (adjustable in Settings and the **Quick Action Dock**).
- **12:00 AM rollover**: Both the displayed **Hijri Date** and daytime **Religious Occasions** advance strictly at 12:00 AM local midnight.
- **Liturgical Night** (`Maghrib` → `11:59:59 PM`):
  - Drives evening **Scheduled Du'as** (e.g., Thursday post-Maghrib = *Laylat al-Jumu'ah* → `دعاء كميل`; Tuesday post-Maghrib → `دعاء التوسل`).
  - Surfaces a `الليلة: ...` preview note for major night **Religious Occasions** (e.g., on the evening of 18/20/22 Ramadan, show `الليلة: ليلة القدر ١٩/٢١/٢٣ رمضان`) without advancing the main **Hijri Date**.

## 4. Religious Occasions Dataset

Offline annual Twelver Shia dataset keyed by `(hijriMonth, hijriDay)` plus `isNightPreview` metadata and visual tone (`CELEBRATION`, `MOURNING`, `NEUTRAL`):

- Wiladah and Shahadah of all **14 Infallibles** (Prophet Muhammad, Sayyida Fatima al-Zahra, and the 12 Imams).
- **Dual Fatimiyyah narrations**: include both **13 Jumada I** (`الرواية الأولى`) and **3 Jumada II** (`الرواية الثانية`), plus dual narrations where standard (e.g., Imam al-Hasan 7 Safar / 28 Safar, birth of Imam al-Askari 8 / 10 Rabi II).
- Major annual dates: 1–10 Muharram / Ashura (mourning), Arba'een (20 Safar), Eid al-Fitr (1 Shawwal), Eid al-Adha (10 Dhu al-Hijjah), Eid al-Ghadir (18 Dhu al-Hijjah), Mubahalah (24 Dhu al-Hijjah), Mid-Sha'ban (15 Sha'ban), Mab'ath (27 Rajab), Day of Arafah (9 Dhu al-Hijjah), and **Layali al-Qadr** (nights of 19, 21, 23 Ramadan).

## 5. Du'a Schedule, Rotation Pool & Quiet Hours

Every **Scheduled Du'a** is individually toggleable in Settings:

| Slot | Default Du'as | Default Window |
|---|---|---|
| Morning | `دعاء الصباح`, `دعاء العهد` | After Fajr / Sunrise |
| Daily (by weekday) | Imam al-Sajjad's 7 daily Du'as (`دعاء يوم السبت` … `دعاء يوم الجمعة`) | Morning / midday slot |
| Tuesday Liturgical Night | `دعاء التوسل` | After Maghrib/Isha |
| Thursday Liturgical Night | `دعاء كميل` | After Maghrib/Isha |
| Friday Morning | `دعاء الندبة` | Friday morning |
| Friday Afternoon | `دعاء السمات` | Late Friday afternoon before Maghrib |
| Post-Adhan *(optional)* | `دعاء الفرج` / `تعقيبات` | After Adhan finishes |
| Ramadan Nights *(optional)* | `دعاء الافتتاح` | Ramadan post-Maghrib / night |

- **Overlap queuing**: When multiple **Scheduled Du'as** fall in the same window (e.g., Friday morning: *Sabah* → *Ahd* → *Daily Friday* → *Nudbah*), queue them in deterministic priority order with a 5-second pause between entries.
- **Rotation Pool**: Cycles general Du'as/Ziyarat (e.g., `زيارة عاشوراء`, `حديث الكساء`, `دعاء يستشير`, `دعاء المشلول`, `زيارة آل ياسين`) every `N` hours (configurable, default `2` hours).
- **Pre-Adhan Guard**: Do not start a new **Rotation Pool** Du'a within **15 minutes** before an **Adhan Trigger**.
- **Quiet Hours**: Configurable overnight window (default `23:00` → `Fajr`) suppressing all automatic **Du'a** playback (both Scheduled and Rotation Pool) while **Adhan** stays active. Includes a toggleable **Ramadan Nights exception** for `دعاء الافتتاح`.
- **Adhan preemption**: Any **Adhan Trigger** immediately stops and cancels an active **Du'a** (never resumes afterward).
