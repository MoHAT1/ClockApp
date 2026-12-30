# 04_tv-clock-ui - Arabic TV clock faces, layouts, and dock

One job: build the decoupled Arabic RTL Analog and Digital Clock Faces, full-screen Horizontal and Vertical Dashboard and Minimal layouts, Adhan View, Du'a bar & Arabic text reader, Quick Action Dock, and Night Dimming.

## Inputs
- Working (this run): `../03_audio-and-adhan/output/handoff.md`
- Working (this run): `../03_audio-and-adhan/output/check.md`
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/design-system.md`
- Reference (every run): `../../_shared/android-tv-rules.md`
- Reference (every run): `../../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md`

Do NOT load: `_shared/audio-catalog-schema.md`, `_shared/shia-domain-spec.md`, or Stage 05.

## Process
1. Verify `../03_audio-and-adhan/output/check.md` starts with `pass`; if not, stop immediately.
2. Implement decoupled palettes and toggleable occasion accent tinting in `ui/theme/` per `_shared/design-system.md`.
3. Implement decoupled **Clock Faces** (Analog and Digital) in `ui/clock/` respecting active **Numeral Script** and format toggles.
4. Implement `ui/dashboard/` inside Stage 01's orientation container per `_shared/design-system.md`:
   - Full-screen Horizontal and Vertical **Dashboard** and **Minimal** layouts.
   - Full-screen **Adhan View** and couch-readable **Du'a** text reader.
   - Auto-hiding **Quick Action Dock** and scheduled **Night Dimming** (no pixel shifting).
5. Run `./gradlew assembleDebug testDebugUnitTest` from the workspace root and verify Horizontal and Vertical layouts plus both **Numeral Scripts**.
6. Write `output/handoff.md` and `output/check.md`.

## Outputs
- UI packages in `app/src/main/java/com/clockapp/ui/{theme,clock,dashboard}/`
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
Run `./gradlew assembleDebug testDebugUnitTest` and complete a cold D-pad walkthrough in both Horizontal and Vertical modes (person confirms on TV emulator or physical TV); write verdict to `output/check.md`.
