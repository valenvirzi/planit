# Agent Instructions

Answer concisely

## Source of truth

- **What it does:** the code and its tests. When a document contradicts them, the document is wrong:
  fix it or delete it.
- **What to build:** the GitHub issue. **Why it changed:** the PR and its commits.
- **Product decisions the code does not explain:** `docs/adr/`, one or two sentences each.

Do not write feature specs, or cite issue tags, criteria or test ids in comments. A comment says why, in
its own words.

Everything a person reads exists in Spanish and English: `docs/guide-texts.md`.

## Agent skills

### Issue tracker

GitHub Issues on `valenvirzi/planit`, via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Domain docs

Single-context (`CONTEXT.md` at root + `docs/adr/`). See `docs/agents/domain.md`.
