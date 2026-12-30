# Use a hybrid audio model: bundled offline core plus cached remote stream catalog

We ship core Adhans (2 slots) and essential daily Du'as (4 slots, including a Rotation Pool fallback) bundled offline inside the app, while sourcing the extended Du'a and reciter library from an editable remote JSON Stream Catalog with local LRU disk caching (250 MB cap) and silent fallback to bundled audio on network failure. Arabic reading text for all core and weekly Du'as is bundled offline (~200 KB) even when their audio is streamed, so the couch text reader works without connectivity. Bundling every long Shia Du'a audio file (10–30+ minutes each) would bloat the APK and lock reciter choices to app rebuilds, whereas streaming everything would risk silent Adhan or broken playback whenever Wi-Fi drops.

## Considered Options

- **All audio bundled in the APK**: Rejected due to large APK size and inability to expand reciters/Du'as without rebuilding and sideloading.
- **Pure live streaming without local cache**: Rejected because repeated buffering and network drops degrade a 24/7 wall clock.
- **Local USB / filesystem scanning**: Rejected in favor of remote URLs for easier central updates across TVs.

## Consequences

- Adhan playback never depends on network availability.
- Stream failures during automatic Du'a rotation must fail silently to the next bundled offline Du'a rather than showing blocking error dialogs.
