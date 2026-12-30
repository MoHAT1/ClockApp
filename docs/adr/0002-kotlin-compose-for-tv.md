# Build natively with Kotlin and Jetpack Compose for TV

We chose native Android using Kotlin and Jetpack Compose for TV (`androidx.tv`) over cross-platform frameworks and legacy Android Leanback views. Android TV requires dependable D-pad focus navigation, low-overhead 24/7 Canvas rendering for the analog clock, native Media3 audio focus handling, and exact background AlarmManager scheduling—areas where cross-platform wrappers add friction and Leanback UI widgets are in maintenance mode.

## Considered Options

- **Flutter / React Native**: Rejected due to Android TV D-pad focus quirks and native-bridge complexity for exact background Adhan scheduling.
- **Android Leanback Views (XML)**: Rejected because Jetpack Compose for TV is Android's actively developed TV toolkit and makes custom analog clock Canvas rendering and Arabic RTL layouts cleaner.
