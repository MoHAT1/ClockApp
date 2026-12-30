# Start Hijri months from naked-eye crescent visibility instead of Umm al-Qura

We compute Hijri month starts offline from the Moon's position at sunset: a month begins the day after the first evening on which `moon altitude° + 3.75 × illuminated% >= 11.75`, or after 30 days. Java's built-in `HijrahDate` is Saudi Arabia's Umm al-Qura civil calendar, which does not require a visible crescent; it agreed with the yearly crescent booklets of Sayyid al-Sistani's office in only 20 of 132 months (1436, 1438-1447) and was a day early in the other 112. The visibility rule was calibrated on those months, matches 131 of them, and matches all 12 months of the 1448 booklet, which was kept out of the calibration.

## Considered Options

- **`HijrahDate` with a default offset of -1**: Rejected because the difference is not constant, so some months would be a day late.
- **Hard-coded month starts from the booklets**: Rejected because they are published one year at a time and the app must keep working offline for years.
- **Yallop or Odeh visibility criteria**: Rejected because their best thresholds missed 5 of the 132 months.

## Consequences

- Middle East locations (12-42°N, 25-64°E) share Najaf's horizon, since month starts are announced for the region as a whole. Other locations use their own horizon, with latitude limited to 45° where the Moon can skim the horizon for days.
- The result is a forecast, not a religious ruling. The Hijri Offset stays for months whose announced start differs, and must be set back to 0 when the next month agrees again.
- Offsets saved before this change are ignored, because they corrected the old calendar.
