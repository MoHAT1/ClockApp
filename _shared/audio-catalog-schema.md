---
title: Hybrid Audio & Stream Catalog Schema
description: Bundled offline audio slots, offline Arabic Du'a text, remote Stream Catalog JSON format, 250 MB LRU cache, and silent fallback rules
type: reference
status: active
---

# Audio Catalog Schema - bundled core, remote streaming, and fallback

Decision rationale: [ADR-0004](../docs/adr/0004-hybrid-audio-bundled-core-and-cached-stream-catalog.md). Starter JSON template: [_templates/stream-catalog.json](../_templates/stream-catalog.json).

## 1. Bundled Offline Core (`res/raw/` & `assets/`)

The app ships with clean asset slots so the user can drop in their preferred reciter MP3/M4A files (tested with generated/placeholder audio during development):

- **Bundled Adhans (3 named reciters; there is no unnamed "default" option)**:
  1. `adhan_abdulhai_qambar` — `عبد الحي آل قمبر` (default Adhan)
  2. `adhan_ali_hamadi` — `علي حمادي`
  3. `adhan_abazar` — `أباذر الحلواجي` (default for the optional separate Fajr Adhan, and Silent Fallback)
- **Bundled Essential Du'as (4 core slots + optional per-Du'a reciter drop-ins)**:
  1. `dua_sabah` — `دعاء الصباح` (`أباذر الحلواجي`)
  2. `dua_ahd` — `دعاء العهد` (`أباذر الحلواجي`)
  3. `dua_faraj` — `دعاء الفرج` (`أباذر الحلواجي`)
  4. `dua_fallback_core` — `زيارة عاشوراء` (`علي حمادي`; guarantees the **Rotation Pool** always has offline audio)
  - Optional per-Du'a reciter files follow `<dua_id>_<reciter_id>.mp3` (`abazar`, `maytham_altammar`, `hussain_ghareeb`, `abdulhai_qambar`) — e.g., `dua_sabah_abazar.mp3` or `dua_kumayl_maytham_altammar.mp3` — and fall back silently to the Du'a's default bundled slot if not present.
  - Every Du'a's default is a named reciter: the one bundled for it (`DuaId.bundledReciterId`), otherwise `abazar`. A bundled default therefore plays offline.
  - Not offered, because no recording was found: `abazar` for `ziyarat_ashura`; `maytham_altammar` for `hadith_al_kisa`, `dua_mashlool`, `ziyarat_al_yasin`; `abdulhai_qambar` for `dua_yastashir`.
- **Bundled Arabic Reading Texts (`assets/duas_text/`)**:
  - Offline JSON/text bundle (~200 KB total) containing full vowelled Arabic reading text for all core and weekly Shia Du'as so the couch text reader works instantly even offline.

## 2. Remote Stream Catalog JSON Schema

A built-in catalog ships in `assets/stream_catalog_default.json` (72 per-reciter Du'a streams, IDs `<dua_id>_<reciter_id>`: 48 from `static.rafed.net`, 24 from the public GitHub repo `MoHAT1/dua-audio`), so named reciters stream even before any download. The Settings URL defaults to `https://raw.githubusercontent.com/MoHAT1/dua-audio/main/stream_catalog.json`, a hosted copy of the same file, so recordings can be changed there without an app update. The loaded catalog is merged on top: same-ID entries replace the built-in ones. An entry whose ID is the Du'a's own ID replaces the recording of the reciter it names (or the default reciter's if `reciterAr` is blank); any other reciter it names is added as an extra choice.

Settings provides an editable HTTPS URL pointing to a JSON catalog file (a blank value or the reset button restores the default URL). Cached locally so offline restarts still know the catalog metadata.

```json
{
  "version": 1,
  "updatedAt": "2026-12-20",
  "adhans": [
    {
      "id": "adhan_moazzenzadeh",
      "titleAr": "أذان مؤذن زاده أردبيلي",
      "reciterAr": "رحيم مؤذن زاده أردبيلي",
      "url": "https://example.com/audio/adhan-moazzenzadeh.mp3",
      "durationSec": 210
    }
  ],
  "duas": [
    {
      "id": "dua_kumayl",
      "titleAr": "دعاء كميل",
      "reciterAr": "أباذر الحلواجي",
      "category": "SCHEDULED_WEEKLY",
      "scheduleKey": "THURSDAY_NIGHT",
      "url": "https://example.com/audio/dua-kumayl.mp3",
      "durationSec": 1140,
      "textAssetId": "dua_kumayl",
      "textInlineAr": null
    }
  ]
}
```

- `category`: `SCHEDULED_DAILY`, `SCHEDULED_WEEKLY`, `SCHEDULED_OCCASION`, `POST_ADHAN`, or `ROTATION_POOL`.
- `textAssetId` resolves to the bundled offline Arabic text; `textInlineAr` allows newly added remote Du'as to supply Arabic text directly.

## 3. Caching, Playback & Failure Rules

- **LRU Disk Cache**: Media3 `SimpleCache` with `LeastRecentlyUsedCacheEvictor(250L * 1024 * 1024)` (250 MB cap) inside app cache storage. Once a streamed Du'a plays, subsequent plays read from local cache.
- **Silent Offline Fallback**: During automatic **Scheduled Du'a** or **Rotation Pool** playback, if a remote stream fails (no Wi-Fi, HTTP error, timeout > 8s), **never display a blocking error dialog**. Log the failure and silently fall back to the next available **Bundled** offline Du'a (or cached track).
- **Volume & Fade-In**:
  - Independent in-app gain sliders (`0.0f..1.0f`) for **Adhan**, optional **Fajr Adhan**, and **Du'a**.
  - **Adhan** ramps smoothly from `0.15f` to target gain over **3 seconds** (gentle fade-in).
- **Preemption**: Any **Adhan Trigger** immediately stops and clears the active **Du'a** playback and queue; Du'a does not resume after Adhan.
