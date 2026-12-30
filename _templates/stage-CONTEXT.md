# {NN}_{stage-slug} - {the job in five words}

One job: {the single thing this stage delivers}.

## Inputs
- Working (this run): `../{prev-stage-folder}/output/handoff.md`
- Reference (every run): `../../GLOSSARY.md`
- Reference (every run): `../../_shared/{spec-file}.md`

Do NOT load: other stages' contracts, unrelated `_shared/` files, or `output/` folders beyond the listed working input.

## Process
1. If any required input is missing or the previous stage's `output/check.md` does not start with `pass`, stop and report which gate is open.
2. Implement only the packages/files owned by this stage.
3. Run the verification command from the workspace root.
4. Write `output/handoff.md` (from `_templates/handoff.md`) and `output/check.md` (from `_templates/check.md`).

## Outputs
- Code changes in `{target packages}`
- `handoff.md` -> `output/`
- `check.md` -> `output/`

## Check
{Concrete script/test command or human verification act. Automated checks write `output/check.md` starting with `pass` or `fail: <why>`.}
