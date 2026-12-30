# Templates - blank starters for new work

Instantiate new units of work by copying from here rather than starting from a blank page.

| Template | Produces | Copy to |
|---|---|---|
| [stage-CONTEXT.md](stage-CONTEXT.md) | A new pipeline stage contract (e.g., future v2 aesthetic redesign) | `stages/NN_<slug>/CONTEXT.md` |
| [handoff.md](handoff.md) | A stage's completed handoff artifact | `stages/NN_<slug>/output/handoff.md` |
| [check.md](check.md) | A stage gate verdict (`pass` or `fail: <why>`) | `stages/NN_<slug>/output/check.md` |
| [adr.md](adr.md) | A new Architecture Decision Record (only if hard to reverse, surprising, and a real trade-off) | `docs/adr/NNNN-<slug>.md` |
| [stream-catalog.json](stream-catalog.json) | A hostable remote **Stream Catalog** for extended audio URLs | Your web host / GitHub Pages / R2 |
