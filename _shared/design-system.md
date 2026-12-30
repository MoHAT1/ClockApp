---
title: TV Design System & Layout Guide
description: Dynamic Sky and dark OLED-friendly Islamic visual tokens, occasion accent tinting, 16:9 Horizontal and 9:16 Vertical layouts, and TV remote ergonomics
type: reference
status: active
---

# Design System - Arabic TV aesthetics, palettes, and 16:9 / 9:16 layouts

Aesthetics may evolve in the future, so keep all colors, typography, and **Clock Face** painters strictly decoupled inside `ui/theme/` and `ui/clock/`. Orientation rules: [ADR-0005](../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md).

## 1. Visual Theme & Occasion Tinting

- **Dynamic Sky** *(default, `متغيّر مع وقت اليوم`)*: sky, Sun, dunes, and palette follow the day's **Prayer Milestones** — indigo first light at Fajr, rose and orange toward Sunrise, bright blue at Dhuhr, gold in the late afternoon, red at Sunset, violet at Maghrib, stars at night. The Sun is drawn only between Sunrise and Sunset. Rules and reasons: [ADR-0007](../docs/adr/0007-dynamic-sky-theme-from-prayer-milestones.md).
- **Fixed-palette Aesthetic**: High-contrast dark OLED-friendly Islamic canvas (deep midnight navy `#070B14` / obsidian `#090A0F` surfaces, crisp off-white primary text `#F4F1EA`, muted slate secondary text `#A4ADBC`).
- **Selectable Palettes**: besides Dynamic Sky, 3 built-in dark palettes (e.g., *Midnight Gold*, *Najaf Emerald*, *Pure Obsidian*).
- **Occasion-Aware Accent Tinting** *(toggleable in Settings)*:
  - `CELEBRATION` (Wiladah, Eid, Ghadir): warm emerald (`#1F9D78`) & soft gold (`#D9B15F`) accents.
  - `MOURNING` (Muharram, Ashura, Arba'een, Shahadah): dignified deep crimson (`#8E2430`) & muted silver/charcoal accents.
  - `NEUTRAL`: active user-selected palette accent.
- **Typography**: Clean, legible Arabic TV typeface (e.g., Noto Naskh Arabic / IBM Plex Sans Arabic / Amiri for ceremonial titles) sized for **10-foot TV viewing** with generous safe-area overscan padding (`32.dp`–`48.dp`).

## 2. Clock Faces (Decoupled Painters)

Both faces render in the active **Numeral Script** (`٠–٩` or `0–9`):

- **Analog**: Dark dial with crisp minute/hour ticks, 12 numerals in active **Numeral Script**, high-contrast hour/minute hands, subtle geometric center motif, and selectable smooth-sweeping vs. 1-second-ticking second hand.
- **Digital**: Large bold tabular digits, **12-hour (`ص / م`)** default (toggleable 24-hour), toggleable seconds display.

## 3. Responsive Full-Screen Layouts (Horizontal 16:9 vs. Vertical 9:16)

- **Horizontal (`16:9`) — Dashboard**:
  - RTL two-column split: prominent **Clock Face** on one half; **Hijri Date** (primary) + subtle Gregorian date + **Religious Occasion** / `الليلة:` badge + live countdown to the next visible **Prayer Milestone** (`المتبقي لأذان ...` when it triggers an Adhan, otherwise `المتبقي للشروق` etc.), whose box is highlighted, + **Prayer Milestones** grid on the other half.
  - Compact **Now-Playing Du'a** bar anchored subtly at the bottom when a Du'a is active.
- **Vertical (`9:16`) — Dashboard**:
  - Full-screen top-to-bottom stacked column: **Hijri Date**, subtle Gregorian date, and **Religious Occasion** / `الليلة:` banner at top → large centered **Clock Face** → prominent next-milestone countdown → compact **Prayer Milestones** grid → bottom **Now-Playing Du'a** bar.
- **Minimal Screen Layout**: Full-screen centered **Clock Face** only (scales up cleanly in both 16:9 and 9:16).
- **Adhan View**: Serene full-screen takeover showing e.g. `حان الآن موعد أذان المغرب`, subtle radial pulse, optional Arabic Adhan text lines, and discrete `للإغلاق اضغط رجوع` hint.
- **Du'a Text Reader**: On-demand expandable couch-readable Arabic text overlay/panel (scrollable via D-pad Up/Down, dismissible via Back).

## 4. TV Remote Ergonomics (Quick Action Dock)

- Main clock screen displays **zero permanent buttons**.
- Pressing **OK / D-pad** reveals the **Quick Action Dock** (auto-hides after **5 seconds** of inactivity) with 1–2 click toggles for:
  1. **Clock Face** (Analog ↔ Digital)
  2. **Screen Layout** (Dashboard ↔ Minimal)
  3. **Display Orientation** (`٠°` ↔ `٩٠°` ↔ `٢٧٠°`)
  4. **Numeral Script** (`٠–٩` ↔ `0–9`)
  5. **Hijri Offset** (`-1` / `+1`)
  6. **Du'a Controls** (Play/Pause, Skip, Expand Text, Mute)
  7. **Settings** (`الإعدادات`)
