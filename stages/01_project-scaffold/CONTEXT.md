# 01_project-scaffold - Android TV Gradle and rotation host

One job: create the compiling Kotlin + Jetpack Compose for TV Gradle project, Arabic RTL baseline, Numeral Script formatter, and the Display Orientation container with D-pad remapping.

## Inputs
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/android-tv-rules.md`
- Reference (every run): `../../docs/adr/0001-foreground-wall-clock-over-dreamservice.md`
- Reference (every run): `../../docs/adr/0002-kotlin-compose-for-tv.md`
- Reference (every run): `../../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md`

Do NOT load: `_shared/shia-domain-spec.md`, `_shared/audio-catalog-schema.md`, `_shared/design-system.md`, or later stages.

## Process
1. Initialize the Android Gradle project at the repo root using the SDK range, dependencies, and package layout in `_shared/android-tv-rules.md`.
2. Configure `AndroidManifest.xml` for Android TV (Leanback launcher, optional touchscreen, Arabic RTL, foreground media & exact alarm permissions).
3. Implement `ui/orientation/` (Display Orientation container, native portrait detection, and D-pad directional key remapper), `ui/theme/` base shell, foreground keep-awake and double-Back exit lifecycle, and the **Numeral Script** formatter.
4. Add unit tests for D-pad key remapping across every orientation and **Numeral Script** formatting.
5. Run `./gradlew assembleDebug testDebugUnitTest` from the workspace root.
6. Write `output/handoff.md` (from `_templates/handoff.md`) and `output/check.md` (from `_templates/check.md`).

## Outputs
- Root Gradle project and `app/` skeleton (`ui/orientation/`, `ui/theme/`, manifest, numeral formatter)
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
Run `./gradlew assembleDebug testDebugUnitTest` from the workspace root and write `output/check.md` (`pass` if build and unit tests succeed with zero failures, otherwise `fail: <why>`).
