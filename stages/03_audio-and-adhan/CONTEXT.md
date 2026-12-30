# 03_audio-and-adhan - Hybrid Media3 playback and background Adhan

One job: implement Media3 hybrid playback, bundled offline slots, remote Stream Catalog with LRU caching and silent fallback, volume/fade-in and preemption rules, and the exact background Adhan service.

## Inputs
- Working (this run): `../02_shia-core-domain/output/handoff.md`
- Working (this run): `../02_shia-core-domain/output/check.md`
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/audio-catalog-schema.md`
- Reference (every run): `../../_shared/android-tv-rules.md`
- Reference (every run): `../../docs/adr/0004-hybrid-audio-bundled-core-and-cached-stream-catalog.md`

Do NOT load: `_shared/design-system.md` or later stages.

## Process
1. Verify `../02_shia-core-domain/output/check.md` starts with `pass`; if not, stop immediately.
2. Create the bundled offline audio slots in `app/src/main/res/raw/` (with valid test placeholder audio) and offline Arabic reading text assets in `app/src/main/assets/duas_text/` per `_shared/audio-catalog-schema.md`.
3. Implement `data/` settings storage (DataStore) and **Stream Catalog** fetcher/persistence.
4. Implement `audio/` Media3 playback engine with LRU disk cache, silent offline fallback, independent volumes, Adhan fade-in, and immediate Du'a cancellation on **Adhan Trigger** per `_shared/audio-catalog-schema.md`.
5. Implement `adhan/` exact alarm scheduling, boot/time/timezone receivers, background `ForegroundService` with transient audio focus and `MediaSession` dismissal, and opt-in orientation-aware floating Adhan banner per `_shared/android-tv-rules.md`.
6. Add unit tests for Stream Catalog parsing, silent offline fallback, Adhan preemption, and next-alarm scheduling.
7. Run `./gradlew assembleDebug testDebugUnitTest` and write `output/handoff.md` and `output/check.md`.

## Outputs
- Packages in `app/src/main/java/com/clockapp/{audio,adhan,data}/`, bundled audio slots, and offline Du'a text assets
- Unit tests in `app/src/test/java/com/clockapp/{audio,adhan,data}/`
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
Run `./gradlew assembleDebug testDebugUnitTest` confirming catalog parsing, offline fallback, Adhan preemption, and alarm scheduling tests pass; write verdict to `output/check.md`.
