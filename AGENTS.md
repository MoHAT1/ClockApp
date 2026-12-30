# ساعة الصلاة (ClockApp)

An Arabic-only Android TV wall-clock app for Twelver Shia (Ja'fari) prayer milestones, Adhan playback, Hijri calendar and occasions, and scheduled Du'a recitations—built via a five-stage ICM development pipeline.

## Where things live

| Path | What it holds |
|---|---|
| `CONTEXT.md` | the five-stage build pipeline and workspace status rule |
| `GLOSSARY.md` | canonical domain vocabulary (one home per term) |
| `docs/adr/` | architecture decision records ([index](docs/adr/_index.md)) |
| `_shared/` | factory specs and constraints that stay stable across stages ([router](_shared/CONTEXT.md)) |
| `stages/` | sequenced build stages (`01_`–`05_`), each with a contract and `output/` gate |
| `_templates/` | blank starters for new stages, handoffs, checks, ADRs, and Stream Catalog JSON ([guide](_templates/CONTEXT.md)) |
| `_tools/` | workspace scripts (`links.py`, `index.py`) ([guide](_tools/CONTEXT.md)) |

## Route by task

| If you are... | Go to | Then stop at |
|---|---|---|
| starting from scratch or checking next stage | [CONTEXT.md](CONTEXT.md) | the first incomplete stage's `CONTEXT.md` |
| working on a stage | `stages/NN_<name>/CONTEXT.md` | that stage's `## Check` and `output/check.md` |
| checking domain vocabulary | [GLOSSARY.md](GLOSSARY.md) | canonical term (never invent synonyms) |
| checking why a major choice was made | [docs/adr/_index.md](docs/adr/_index.md) | the relevant ADR |
| looking up specs or coding rules | [_shared/CONTEXT.md](_shared/CONTEXT.md) | only the file your stage contract names |
| checking workspace status | scan `stages/*/output/` for `handoff.md` and `check.md` | report pass/fail/pending from disk |
| verifying workspace links | run `python -I _tools/links.py` | zero broken links |

## The one rule

Nothing advances to the next stage until the current stage's `output/check.md` begins with `pass`.
