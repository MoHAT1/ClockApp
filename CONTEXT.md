# ClockApp - the build pipeline

The flow in one line: scaffold the TV host, verify the Shia domain math, wire hybrid Adhan/Du'a audio, build the 16:9 and 9:16 Arabic TV UI, then ship onboarding, settings, and the release APK.

Recipe: **Sequential Build Pipeline** over a shared Android Gradle codebase (`app/`, created in Stage 01), backed by stable Factory specs (`_shared/`, [GLOSSARY.md](GLOSSARY.md), [docs/adr/_index.md](docs/adr/_index.md)).

| Stage | Job | Contract |
|---|---|---|
| `01_project-scaffold` | Gradle, Compose TV, rotation container | [CONTEXT.md](stages/01_project-scaffold/CONTEXT.md) |
| `02_shia-core-domain` | Ja'fari prayer, Hijri, occasions, Du'a rules | [CONTEXT.md](stages/02_shia-core-domain/CONTEXT.md) |
| `03_audio-and-adhan` | Media3 hybrid audio, cache, background Adhan | [CONTEXT.md](stages/03_audio-and-adhan/CONTEXT.md) |
| `04_tv-clock-ui` | Clock faces, 16:9/9:16 layouts, dock, dimming | [CONTEXT.md](stages/04_tv-clock-ui/CONTEXT.md) |
| `05_onboarding-settings-release` | 3-step wizard, settings, release APK | [CONTEXT.md](stages/05_onboarding-settings-release/CONTEXT.md) |

## Factory vs. product

- **Factory (stable, every stage)**: [GLOSSARY.md](GLOSSARY.md), [docs/adr/_index.md](docs/adr/_index.md), and [_shared/CONTEXT.md](_shared/CONTEXT.md).
- **Product (accumulates by stage)**: Kotlin/Android code in `app/` (root Gradle project) plus each stage's handoff (`stages/NN_*/output/handoff.md`) and gate verdict (`stages/NN_*/output/check.md`).
- **Intentional invariant note (Invariant 5)**: Because Android Studio and Gradle expect a single cohesive `app/` module tree at the repo root, stages write code directly into their assigned packages under `app/` while keeping stage-scoped handoffs and `check.md` verdicts strictly inside `stages/NN_*/output/`.

## Status rule

A stage is complete only when `stages/NN_*/output/handoff.md` exists AND `stages/NN_*/output/check.md` starts with `pass`. Empty placeholder `.gitkeep` files do not count.
