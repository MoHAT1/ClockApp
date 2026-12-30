# ساعة الصلاة

An Arabic-only Android TV wall-clock application centered on Twelver Shia (Ja'fari) prayer milestones, Adhan playback, Hijri calendar and occasions, and scheduled Du'a recitations.

## Language

### Clock & Display

**Clock Face**:
The combined visual representation of the current time, displaying both the Analog dial and Digital readout together at all times.
_Avoid_: Clock mode, Watch face

**Screen Layout**:
The arrangement of the main screen: either Dashboard (showing the **Clock Face** alongside the **Hijri Date**, **Prayer Milestones**, and active **Du'a** status) or Minimal (showing only the **Clock Face**).
_Avoid_: Display mode, View mode

**Display Orientation**:
The full-screen orientation mode of the app—Horizontal (`٠°`), Vertical Clockwise (`٩٠°`), or Vertical Counter-Clockwise (`٢٧٠°`)—determining whether the **Screen Layout**, **Adhan View**, and controls arrange side-by-side (16:9) or stacked vertically (9:16).
_Avoid_: Rotation mode, Aspect ratio

**Numeral Script**:
The digit glyph set rendered across the **Clock Face**, **Prayer Milestones**, and dates—either **Eastern Arabic Numerals** or **Western Numerals**.
_Avoid_: Number language, Digit format

**Eastern Arabic Numerals**:
The digit glyphs `٠ ١ ٢ ٣ ٤ ٥ ٦ ٧ ٨ ٩` used in Mashriqi Arabic typography.
_Avoid_: Arabic numerals, Hindi numerals

**Western Numerals**:
The digit glyphs `0 1 2 3 4 5 6 7 8 9`.
_Avoid_: English numerals, Arabic numerals

**Quick Action Dock**:
The auto-hiding TV remote control bar overlaid on the main screen upon D-pad input for everyday adjustments without entering Settings.
_Avoid_: Menu bar, Toolbar, HUD

**Dynamic Sky**:
The default theme, whose background sky and colors follow the day's **Prayer Milestones** from Fajr to night, as opposed to a fixed dark palette.
_Avoid_: Auto theme, Day/night mode, Live wallpaper

**Night Dimming**:
A configurable visual schedule (`التعتيم الليلي`) that lowers display brightness during late-night hours without affecting **Adhan** or **Du'a** audio scheduling.
_Avoid_: Night mode, Dark mode, Sleep mode

### Prayer & Adhan

**Prayer Milestone**:
A daily Ja'fari liturgical time point derived for a configured location—including Fajr, Sunrise (`الشروق`), Dhuhr, Sunset (`الغروب`), Maghrib (after the eastern redness fades), and Islamic Midnight (`منتصف الليل الشرعي`, midpoint of Sunset to Fajr), plus optional Imsak, Asr, and Isha.
_Avoid_: Prayer time, Adhan time

**Calculation Method**:
The Ja'fari astronomical angle model (such as Leva Research Institute Qom or Tehran IGUT) used to compute daily **Prayer Milestones** offline before applying any **Prayer Offset**.
_Avoid_: Timetable, Schedule formula

**Prayer Offset**:
A manual per-milestone minute adjustment applied to a **Prayer Milestone** to match a local mosque or marja' timetable.
_Avoid_: Drift, Correction

**Adhan Trigger**:
A **Prayer Milestone** configured to initiate the **Adhan**—by default Fajr, Dhuhr, and Maghrib, with an option to include Asr and Isha.
_Avoid_: Alarm, Prayer notification

**Adhan**:
The Twelver Shia call to prayer (`الأذان`) associated with an **Adhan Trigger**.
_Avoid_: Prayer audio, Call chime

**Adhan View**:
The dedicated full-screen foreground presentation shown while an **Adhan** is playing, replacing the active **Screen Layout** until the **Adhan** ends or is dismissed.
_Avoid_: Adhan popup, Prayer screen

### Hijri Calendar & Liturgy

**Hijri Date**:
The current Islamic lunar day, month, and year computed offline from naked-eye crescent visibility (not the Umm al-Qura civil calendar), adjusted by the **Hijri Offset**, and advancing at 12:00 AM local midnight.
_Avoid_: Islamic date, Lunar date

**Hijri Offset**:
A manual `-2` to `+2` day adjustment applied to the **Hijri Date** and **Religious Occasions** to align with local crescent sighting (`ثبوت الهلال`) according to the user's marja'.
_Avoid_: Moon correction, Calendar shift

**Religious Occasion**:
A Twelver Shia commemoration (`مناسبة`) tied to a **Hijri Date**—such as a Wiladah, Shahadah, Eid, Ashura, or Arba'een—carrying an optional visual tone (celebration, mourning, or neutral) and advancing at 12:00 AM local midnight.
_Avoid_: Holiday, Event, Festival

**Liturgical Night**:
The Shia evening period (`ليلة شرعية`) between Maghrib and 12:00 AM midnight, during which evening **Scheduled Du'as** (such as *Du'a Kumayl* on Thursday evening) are eligible to play and major night **Religious Occasions** (such as *Layali al-Qadr*) surface a `الليلة:` preview note without advancing the **Hijri Date**.
_Avoid_: Islamic night, Evening mode

### Du'a & Audio

**Du'a**:
A Twelver Shia supplication or ziyarah (`دعاء` / `زيارة`) with Arabic metadata, optional Arabic reading text, and audio, classified as either a **Scheduled Du'a** or an entry in the **Rotation Pool**.
_Avoid_: Prayer, Track, Clip

**Scheduled Du'a**:
A **Du'a** assigned to a specific time of day, day of the week, or **Liturgical Night**, such as *Du'a al-Sabah* in the morning or *Du'a Kumayl* on Thursday evening.
_Avoid_: Timed Du'a, Routine

**Post-Adhan Du'a**:
The optional **Du'a** (*Du'a al-Faraj*) triggered automatically in the foreground after a real **Adhan** completes naturally, subject to **Quiet Hours**.
_Avoid_: After-prayer track, Follow-up audio

**Rotation Pool**:
The collection of general **Du'as** cycled periodically outside **Scheduled Du'a** windows, respecting the **Pre-Adhan Guard** and **Quiet Hours**.
_Avoid_: Playlist, Ambient loop

**Pre-Adhan Guard**:
The 15-minute buffer window before an **Adhan Trigger** during which new **Rotation Pool** **Du'as** do not start.
_Avoid_: Cooldown, Blackout, Grace period

**Quiet Hours**:
A configurable overnight audio window (`ساعات الهدوء`, defaulting to 11:00 PM until Fajr) during which automatic **Du'a** playback is suppressed while **Adhan** remains active, with an optional Ramadan nights exception.
_Avoid_: Do not disturb, Sleep mode, Night dimming

**Audio Tier**:
Whether an **Adhan** or **Du'a** recording is Bundled (shipped offline for core **Adhans** and essential **Du'as**) or Streamed (fetched online from a **Stream Catalog** and cached locally after playback).
_Avoid_: Asset type, Media source

**Silent Fallback**:
Automatic recovery from a failed Streamed **Audio Tier** recording or unreadable Bundled slot to the next available Bundled offline recording without displaying a blocking error dialog.
_Avoid_: Error retry, Offline failover

**Stream Catalog**:
The remote index describing available Streamed **Audio Tier** recordings (URLs, titles, reciters, and text metadata) that can be updated independently of app builds.
_Avoid_: Audio API, Feed, Playlist file
