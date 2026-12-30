# Workspace Tools - link verification and index generation

Standard-library Python utilities copied from `icm-architect`. Run all commands from the workspace root.

| Script | Command | Job |
|---|---|---|
| `links.py` | `python -I _tools/links.py` | Verifies every relative markdown link, `@import` pointer, and `## Inputs` path resolves cleanly |
| `index.py` | `python -I _tools/index.py docs/adr _shared` | Rebuilds `docs/adr/_index.md` and `_shared/_index.md` from file headings and frontmatter (never hand-edit `_index.md`) |
