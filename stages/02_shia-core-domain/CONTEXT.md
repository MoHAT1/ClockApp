# 02_shia-core-domain - Ja'fari prayer, Hijri, and Du'a engine

One job: build and exhaustively unit-test the pure-Kotlin Twelver Shia domain layer (zero Android framework imports) covering Prayer Milestones, offline Arabic cities, Hijri Date + Liturgical Nights, Religious Occasions, and Du'a scheduling.

## Inputs
- Working (this run): `../01_project-scaffold/output/handoff.md`
- Working (this run): `../01_project-scaffold/output/check.md`
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/shia-domain-spec.md`
- Reference (every run): `../../docs/adr/0003-midnight-hijri-rollover-with-evening-liturgy.md`

Do NOT load: `_shared/audio-catalog-schema.md`, `_shared/design-system.md`, `_shared/android-tv-rules.md`, or later stages.

## Process
1. Verify `../01_project-scaffold/output/check.md` starts with `pass`; if not, stop immediately.
2. Implement `app/src/main/java/com/clockapp/domain/` (pure Kotlin) to the exact rules in `_shared/shia-domain-spec.md`:
   - Offline Ja'fari **Calculation Methods**, **Prayer Milestones**, **Prayer Offsets**, and **Adhan Triggers**.
   - Offline Arabic city dataset with coordinates and IANA timezones.
   - Offline **Hijri Date** with **Hijri Offset**, midnight rollover, and post-Maghrib **Liturgical Night** resolver.
   - Annual Twelver Shia **Religious Occasions** dataset including dual narrations, visual tones, night previews, and Ramadan Imsak surfacing.
   - **Du'a** scheduler handling **Scheduled Du'as**, overlap queuing, **Rotation Pool**, **Pre-Adhan Guard**, **Quiet Hours** (with Ramadan nights exception), and **Adhan** preemption.
3. Add unit tests verifying calculated times against Najaf/Qom/Tehran references plus midnight rollover vs. Liturgical Night, Layali al-Qadr previews, Friday-morning overlap queuing, and Pre-Adhan Guard edge cases.
4. Run `./gradlew testDebugUnitTest` from the workspace root.
5. Write `output/handoff.md` and `output/check.md`.

## Outputs
- Pure-Kotlin domain code in `app/src/main/java/com/clockapp/domain/` and offline city/occasion data assets
- Unit test suite in `app/src/test/java/com/clockapp/domain/`
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
Run `./gradlew testDebugUnitTest` from the workspace root confirming all Shia prayer, Hijri rollover, Liturgical Night, occasion, and Du'a scheduling tests pass; write verdict to `output/check.md`.
