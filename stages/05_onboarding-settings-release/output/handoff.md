---
stage: 05_onboarding-settings-release
status: awaiting-human-check
date: 2026-12-20
---

# 05_onboarding-settings-release Handoff

## Delivered
- **Optional One-Click Online IP Auto-Detect (`app/src/main/java/com/clockapp/data/IpLocationDetector.kt`)**:
  - HTTPS lookup (`ipwho.is` with `ipapi.co` fallback, 6s timeout), Haversine nearest-city matcher into `CityCatalog` (within 65 km so regional cities automatically get their Arabic names), and custom-coordinates fallback.
- **3-Step First-Run TV Setup Wizard (`app/src/main/java/com/clockapp/ui/settings/OnboardingWizardScreen.kt`)**:
  - Step 1: Country-filtered offline Arabic city picker (48 cities), manual lat/lon entry, and one-click IP auto-detect.
  - Step 2: Ja'fari **Calculation Method** (Leva Qom / Tehran IGUT) and 3 vs. 5 **Adhan Triggers**.
  - Step 3: Live **Hijri Date** confirmation with `-2..+2` **Hijri Offset** and today's **Religious Occasion**.
- **Complete Arabic TV Settings (`app/src/main/java/com/clockapp/ui/settings/SettingsScreen.kt`)**:
  - Responsive 5-tab TV D-pad UI (RTL side rail in Horizontal 16:9, top tabs in Vertical 9:16):
    1. **الموقع والصلاة**: city picker, IP detect, Calculation Method, 3/5 Adhan Triggers, Hijri Offset, optional milestones toggle, per-milestone Prayer Offsets (`-30..+30`).
    2. **الأذان والصوت**: **"تجربة الأذان"**, background Adhan toggle, exact-alarm & `SYSTEM_ALERT_WINDOW` floating-banner permission helpers, independent Adhan/Du'a/Fajr volumes, separate Fajr reciter selector (bundled + Stream Catalog Adhans), Imsak chime toggle.
    3. **الأدعية والهدوء**: individual toggles for every daily/weekly/Ramadan Scheduled Du'a, post-Adhan Du'a al-Faraj, Rotation Pool cadence (`1–6h`), Quiet Hours start hour & Ramadan Nights exception.
    4. **فهرس البث والتخزين**: HTTPS **Stream Catalog** URL editor + live refresh/status, live 250 MB LRU disk cache size & Clear Cache action.
    5. **العرض والنظام**: Display Orientation (`0° / 90° / 270°`), Clock Face, Screen Layout, Numeral Script, 12h/24h, seconds, sweep/tick, 3 OLED palettes, Occasion Accent Tinting, Night Dimming schedule + **"تجربة التعتيم الليلي"**, Auto-Launch on Boot, and re-run onboarding trigger.
- **`MainActivity.kt`**: flicker-free DataStore load gate (`settingsLoaded`), automatic first-run onboarding entry, and full Settings wiring.
- **Unit tests**: `IpLocationDetectorTest` (3/3).

## How to Add Your Real Shia Adhan & Du'a Recordings

### 1. Bundled Offline Core (`app/src/main/res/raw/`)
Replace any of the 6 placeholder `.wav` files with your preferred `.mp3` or `.m4a` recitations using the **exact same base filename** (delete the old `.wav` so Android does not see duplicate resource names), then rebuild:
- `adhan_standard.mp3` — primary Shia Adhan
- `adhan_fajr_alt.mp3` — optional separate Fajr / Shrine Adhan
- `dua_sabah.mp3` — `دعاء الصباح`
- `dua_ahd.mp3` — `دعاء العهد`
- `dua_faraj.mp3` — `دعاء الفرج وتعقيبات الصلاة`
- `dua_fallback_core.mp3` — `زيارة عاشوراء` (guarantees offline Rotation Pool fallback)

### 2. Extended Library via Remote Stream Catalog
1. Copy `_templates/stream-catalog.json` and fill in direct HTTPS `.mp3` / `.m4a` URLs for weekly/extended Du'as (`dua_kumayl`, `dua_tawassul`, `dua_nudbah`, `dua_simat`, `dua_iftitah`, `hadith_al_kisa`, `dua_yastashir`, `dua_mashlool`, `ziyarat_al_yasin`, `dua_day_saturday`..`dua_day_friday`) and any extra Adhan reciters.
2. Host the JSON file on GitHub Pages, Cloudflare R2, or any HTTPS server.
3. Open **الإعدادات → فهرس البث والتخزين**, paste the HTTPS URL (easiest with the Android TV phone remote app or a USB keyboard), and press **حفظ وتحديث الفهرس**. Each streamed track is automatically cached locally (up to 250 MB LRU) after first play.

## Verification Run
- Command: `.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease --no-daemon`
- Result: `BUILD SUCCESSFUL` (91 tasks; `lintVitalRelease` passed; zero Kotlin warnings); **52/52 unit tests passed** across 13 suites (including post-code-review regression tests for silent fallback cascade, remote Stream Catalog rotation & HTTPS-only enforcement, `AdhanTriggerGuard`, early-alarm exclusion, physical 90°/270° overlay gravity, Quiet Hours post-Adhan gating, and mixed-script numeral formatting).
- Layer boundary check: 0 Android/AndroidX imports in `domain/`; 0 `ui/` imports in `data/`, `audio/`, or `adhan/`.
- Built APKs (including bundled real reciter MP3s):
  - Debug: `app/build/outputs/apk/debug/app-debug.apk` (55.7 MB)
  - Sideloadable Release (signed via debug fallback unless `keystore.properties` is provided): `app/build/outputs/apk/release/app-release.apk` (51.1 MB)

## Open Notes / Deferred Items
- Pending human confirmation of Stage 05's `## Check` (cold-launch onboarding, Test Adhan, Stream Catalog URL editing, and Vertical/Horizontal switching on Android TV emulator or physical TV) before writing `pass` to `output/check.md`.
