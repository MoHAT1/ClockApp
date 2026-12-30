# Implement vertical TV mode with in-app root rotation and D-pad remapping

We implement full-screen Vertical (9:16) and Horizontal (16:9) orientation modes using an in-app Display Orientation setting (`0°`, `90°`, `270°`) that rotates the root Compose container with swapped dimensions and remaps D-pad directional keys, while also detecting native portrait displays to avoid double rotation. Most consumer Android TV and Google TV hardware locks HDMI output to 16:9 landscape and ignores `SCREEN_ORIENTATION_PORTRAIT` or pillarboxes it sideways; in-app rotation guarantees edge-to-edge vertical display on any vertically mounted TV without OS or ADB modifications.

## Considered Options

- **Android `requestedOrientation` (`SCREEN_ORIENTATION_PORTRAIT` / `LANDSCAPE`) only**: Rejected because stock Google TV and many Android TV OEM builds ignore portrait requests or letterbox them sideways.

## Consequences

- Every top-level surface—Dashboard, Minimal, Adhan View, Du'a Text Reader, Quick Action Dock, Onboarding, Settings, and the opt-in background Adhan overlay—must render inside the orientation-aware container and adapt cleanly to both 16:9 and 9:16 aspect ratios.
- D-pad navigation events (`UP`, `DOWN`, `LEFT`, `RIGHT`) must be intercepted and remapped according to the active `90°` or `270°` rotation so remote controls match the physical TV orientation.
