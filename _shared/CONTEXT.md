# Shared Factory References - router

Stable specifications that constrain every build stage. Load **only** the file(s) named in your current stage's `CONTEXT.md`—never load the entire `_shared/` folder at once.

Generated index: [_index.md](_index.md)

| If your stage touches... | Load | Also see |
|---|---|---|
| Ja'fari prayer math, cities, Hijri date, occasions, Du'a scheduling | [shia-domain-spec.md](shia-domain-spec.md) | [GLOSSARY.md](../GLOSSARY.md), [ADR-0003](../docs/adr/0003-midnight-hijri-rollover-with-evening-liturgy.md) |
| Kotlin/Gradle structure, `0°/90°/270°` rotation, D-pad, FGS/Adhan, lifecycle | [android-tv-rules.md](android-tv-rules.md) | [ADR-0001](../docs/adr/0001-foreground-wall-clock-over-dreamservice.md), [ADR-0002](../docs/adr/0002-kotlin-compose-for-tv.md), [ADR-0005](../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md) |
| Bundled audio slots, Stream Catalog JSON, LRU cache, offline fallback | [audio-catalog-schema.md](audio-catalog-schema.md) | [ADR-0004](../docs/adr/0004-hybrid-audio-bundled-core-and-cached-stream-catalog.md) |
| Dynamic Sky and dark OLED palettes, occasion tinting, Analog/Digital faces, 16:9 & 9:16 layouts | [design-system.md](design-system.md) | [ADR-0005](../docs/adr/0005-in-app-rotation-for-vertical-android-tv.md) |
