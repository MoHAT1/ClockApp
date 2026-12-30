# Run as a foreground wall-clock app instead of an Android TV DreamService

We are building the clock primarily as an always-on foreground app with an optional background Adhan scheduler, rather than implementing Android TV's `DreamService` screensaver API. Modern Google TV devices override third-party `DreamService` implementations with Google Ambient Mode unless changed via ADB, and screensaver lifecycles complicate continuous Du'a playback and D-pad controls.

## Considered Options

- **Android TV `DreamService` (Screensaver)**: Rejected for v1 due to Ambient Mode overriding third-party screensavers on Google TV and restricted interactive/audio lifecycle.
- **Foreground-only app with no background Adhan**: Rejected because the TV should still be able to sound the Adhan while watching other apps.

## Consequences

- The app must keep the screen awake intentionally and support optional Night Dimming (pixel shifting was explicitly excluded).
- Background Adhan relies on exact alarms and a foreground media service rather than active screen rendering.
