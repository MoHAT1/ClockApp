# 05_onboarding-settings-release - Wizard, settings, and release APK

One job: build the 3-step first-run TV setup wizard, complete Arabic Settings screen, optional IP city auto-detect, preview/test actions, and a verified sideloadable APK.

## Inputs
- Working (this run): `../04_tv-clock-ui/output/handoff.md`
- Working (this run): `../04_tv-clock-ui/output/check.md`
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/android-tv-rules.md`
- Reference (every run): `../../_shared/shia-domain-spec.md`
- Reference (every run): `../../_shared/audio-catalog-schema.md`

Do NOT load: earlier stage contracts or unrelated stage outputs.

## Process
1. Verify `../04_tv-clock-ui/output/check.md` starts with `pass`; if not, stop immediately.
2. Implement `ui/settings/` first-run 3-step D-pad setup wizard inside the orientation container:
   - Step 1: Offline Arabic city picker, manual coordinates, and optional online IP auto-detect.
   - Step 2: **Calculation Method** and **Adhan Triggers** selection.
   - Step 3: Verify today's **Hijri Date** with **Hijri Offset**.
3. Implement full Arabic TV Settings covering every configurable rule in `_shared/shia-domain-spec.md`, `_shared/audio-catalog-schema.md`, and `_shared/android-tv-rules.md`, including the **Stream Catalog** URL field, cache clear, opt-in overlay permission helper, and **"تجربة الأذان" (Test Adhan)** / **"تجربة التعتيم الليلي"** preview buttons.
4. Document in `output/handoff.md` how to drop custom reciter audio into the bundled raw slots and publish a **Stream Catalog** from `_templates/stream-catalog.json`.
5. Run `./gradlew testDebugUnitTest assembleDebug assembleRelease` from the workspace root.
6. Write `output/handoff.md` and `output/check.md`.

## Outputs
- Onboarding and Settings UI in `app/src/main/java/com/clockapp/ui/settings/`
- Verified sideloadable APK
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
Run `./gradlew testDebugUnitTest assembleDebug` and verify cold-launch onboarding, Test Adhan, Stream Catalog URL editing, and Vertical/Horizontal switching on an Android TV emulator or physical TV (person confirms); write verdict to `output/check.md`.
