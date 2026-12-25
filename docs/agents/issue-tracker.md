# Issue tracker: GitHub Issues

Issues for this repo live in GitHub Issues on `valenvirzi/planit`:
https://github.com/valenvirzi/planit/issues. Use the `gh` CLI for all operations.

Always pass `-R valenvirzi/planit`. The clone has a second remote, `team`
(`unlam-tdw/valhalla`), where issues are disabled.

The repo is public, so its issues are too: no passwords, tokens, personal data, or steps to
exploit a vulnerability that is not fixed yet.

## Conventions

- **Read an issue**: `gh issue view <n> -R valenvirzi/planit --comments`
- **List issues**: `gh issue list -R valenvirzi/planit --state open` (`--label`, `--assignee`
  and `--search` narrow it down)
- **Create an issue**: `gh issue create -R valenvirzi/planit --title "..." --body-file <file>`
- **Comment**: `gh issue comment <n> -R valenvirzi/planit --body-file <file>`
- **Edit the body, tick a task, label or assign**: `gh issue edit <n> -R valenvirzi/planit`
  (`--body-file`, `--add-label`, `--add-assignee @me`). `--body-file` replaces the whole body:
  read the current one first.
- **Close**: `gh issue close <n> -R valenvirzi/planit --reason completed` (or `"not planned"`)

A label has to exist before it is used: check `gh label list` and create it with
`gh label create`. Kind of work uses GitHub's own labels (`bug`, `enhancement`,
`documentation`, `accessibility`).

## Lifecycle

The state comes from GitHub itself, not from a parallel set of status labels:

| State | How it looks |
| :--- | :--- |
| Backlog | open, unassigned |
| Ready for dev | open, unassigned, label `ready-for-dev` |
| In progress | open, assigned |
| In review | open, with an open PR that says `Closes #<n>` |
| Done | closed by merging that PR |

## Issue anatomy

GitHub Issues is the single source of truth for the state of the work. Any change to the code,
the spec or the plan has an issue. Update its body when the scope or the behavior changes, and
comment for status, gates and migrations.

A feature maps 1:1 to a spec in `docs/specs/`, and the spec's key is the issue's tag
(`16-CAL.md` -> `[CAL] Calificaciones de Planes Públicos`). The spec is the source of truth for
ACs and test scenarios; the issue links to it and does not repeat it. A small fix does not need a
spec or the task lists below.

The body of a feature has two task lists (`- [ ]`), always in this order.

### "Implementacion"

- Items named `[CAL-001] short task description`; numbering continues the highest existing one.
- Names stay short: the spec describes the feature, the list describes the tasks, ordered as they
  landed.
- Items are ticked as each commit lands and its verification passes. Fully ticked == work done.

### "Tests"

Items named `[T-CAL-001] layer: class (spec ids)`, one per test layer, keyed to the scenarios in
the spec's "Escenarios de Test" section:

- `Unit`: one item per test class, with its `U-XX` range;
- `Integration`: its `I-XX` range, plus the UI/state test group when the run covers one;
- `Security`: its `S-XX` range;
- `E2E`: its `E-XX` flow;
- the last item is always the full gate: `pwsh -File scripts/gate.ps1 all` into green, with the
  counts written into the item (`490 unit+integration, 40/40 E2E`).

### Linking commits and PRs

- Commits that belong to an issue mention it in the message (`#12`). GitHub lists them on the
  issue, so hashes are not copied by hand.
- The PR body says `Closes #12`, which closes the issue on merge. Use `Refs #12` when the PR does
  not finish it.

### Status comments

At milestones (feature complete, hand-off to review) post one comment on the issue: gate results,
how to run it, pending steps. The same channel carries one-time local actions a pull demands from
the rest of the team (a schema reset, an `.env` flag), always with the exact command to run.

## When a skill says "publish to the issue tracker"

Create a GitHub issue.

## When a skill says "fetch the relevant ticket"

Run `gh issue view <n> -R valenvirzi/planit --comments`, or search by title with
`gh issue list -R valenvirzi/planit --state all --search "<text>"`.

## PRs as a request surface

**No.** This project does not treat external PRs as a triage surface.

## Wayfinding operations

Used by `/wayfinder`:

- **Map**: a single issue labelled `wayfinder:map`, holding the Notes / Decisions-so-far / Fog body.
- **Child ticket**: a sub-issue of the map, or an issue with `Part of #<map>` at the top of its
  body. Labels: `wayfinder:<type>` (`research`/`prototype`/`grilling`/`task`).
- **Blocking**: a `Blocked by: #<n>` line at the top of the issue body. Unblocked when every issue
  listed is closed.
- **Frontier**: open, unblocked, unassigned child issues; first in map order wins.
- **Claim**: `gh issue edit <n> -R valenvirzi/planit --add-assignee @me`.
- **Resolve**: comment with the answer, close the issue, then add a pointer to it in the map's
  Decisions-so-far.

## Trello history

Until 2026-12-25 the tracker was the Trello board **PlanIt - TP TW1**
(https://trello.com/b/znkiwK1B/planit-tp-tw1). The `> Trello:` links in older specs and in the
README point to it and stay as a record. Do not create or update cards there. When an old card
needs more work, open an issue that links to it.
