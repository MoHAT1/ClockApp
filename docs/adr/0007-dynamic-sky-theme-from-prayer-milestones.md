# Color the app like the sky, driven by the day's Prayer Milestones

The default theme is now **Dynamic Sky**: a sky, Sun, and matching palette that drift through the day from Fajr to night, bright around Dhuhr and dark after Maghrib. It is driven by the location's own Prayer Milestones rather than fixed clock hours, so it stays right in every city and season. The three fixed dark palettes remain selectable in Settings.

## Considered Options

- **A few fixed themes switched at clock hours**: Rejected because Fajr and Maghrib move by hours over the year, and the change would look like a jump.
- **Blending between light text and dark text gradually**: Rejected because every blend passes through a stretch where text and background have the same brightness. The look switches at two moments instead (a short while after Sunrise and before Sunset) and the UI fades it in two seconds.
- **Showing the Sun at Fajr**: Rejected because a Sun on screen before Sunrise would suggest that the time of Fajr had already ended. Dawn and dusk show its glow only.

## Consequences

- The app is no longer always dark. A TV with an OLED panel shows bright still content by day; the fixed dark palettes are the way out for owners who mind.
- `DynamicSkyTest` checks text contrast through the whole day, in several cities and seasons, with every occasion tone. New colors must keep it passing.
- Mourning days drain the color out of the sky; celebration days change only the accents.
- The saved palette key was renamed, so installs that had stored the old default palette move to Dynamic Sky once.
- The floating Adhan banner keeps the Midnight Gold colors, because it appears over other TV apps.
