---
name: sdk-review
description: Review a CleverTap Android SDK pull request or diff against what this SDK has already got wrong. Sweeps the diff against the regression catalogue (every known bug and race, in families, with ticket ids), then checks the areas that break most: concurrency, main thread, lifecycle and bad input, storage and upgrade from old SDK versions, tests, and release hygiene (changelog and templates trap). Use when the user says review a PR, is this safe to merge, is this a regression, did we already fix something like this, or gives a PR number or branch. For build, lint, API and size results use the commands in AGENTS.md, not this skill.
---

# SDK review

Read-only. Never post to a PR, never edit tracked files, never leave local paths in the repo. If `git status` is dirty do not checkout; read with `git show <sha>:path`.

## Input
`<PR number | branch | base..head>`. For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,files`, `gh pr view <N> --comments`, then `git fetch origin <headRefName>` and read `git diff <base>...<head>`. The scripts below need two refs, so for an uncommitted diff make one with `git stash create`.

## Steps
1. **Intent.** Read the PR title, body and ticket. Does the diff do what it says, and only that? Leftover debug code, unrelated hunks, local paths, secrets, PII in logs, a catch that hides an error, a visible change with no test or no changelog.
2. **Catalogue sweep (always).** `python3 scripts/catalog_scan.py scan <base> <head>`. For each hit open the entry (`catalog_scan.py show <ID>`), read the real code, and ask: does the diff reintroduce the root cause or weaken the fix? A regex hit alone proves nothing. For each family triggered, run its Hunt instruction on the touched code and its neighbours: siblings nobody reported are the findings that matter. Checklist: `references/checklist-regression.md`. Reference the ticket id in the finding (`Catalog: <ID> (<FAMILY>)`).
3. **Pick the areas the diff touches and read only those checklists.**

| The diff touches | Read | Script |
|---|---|---|
| shared fields, locks, executors, singletons, listeners | `references/checklist-concurrency.md` | `scripts/risky_diff_scan.sh <base> <head>` |
| main thread, init path, receivers, hot loops | `references/checklist-mainthread.md` | `scripts/risky_diff_scan.sh` |
| rotation, process death, leaks, null or malformed input | `references/checklist-lifecycle.md` | |
| DB schema, prefs keys, encryption, backup, device id, upgrade from old SDK | `references/checklist-storage.md` and `scripts/upgrade_matrix.md` | `scripts/storage_scan.sh <base> <head>` |
| tests added or changed | `references/checklist-tests.md` | |
| changelog, templates, docs, versions, CI | `references/checklist-release.md` | |
| Java to Kotlin port or `develop`-vs-migration branch | `references/kotlin-migration.md` | |

   For public API, wrappers, ProGuard, dependency bumps use the skills `hybrid-sdk-impact`, `proguard-and-shrinking-check`, `dependency-upgrade`. For build, lint, tests, size use AGENTS.md.
4. **Verify every candidate before it goes in.** Open the file on the PR head and quote the real code. Read the whole function and its callers. Name the exact condition that triggers it; if you cannot, it is not a finding. If the same code is on the base, label it PRE-EXISTING (never above MEDIUM). Try to break your own claim (a lock, a null guard, a caller already on the right thread, an existing test). Several plausible claims in this repo were wrong: read `references/false-positives.md` before reporting. If a reviewer or bot already raised it, say so.
5. **Severity** follows user impact: `references/severity.md`. Unsure between two: take the lower and say what would raise it.
6. **Report** in the layout of `references/finding-format.md`, MAJOR first. End with `Not verified` (anything needing a device, a hybrid app, or the full suite) and `Dropped / narrowed`. If the diff shows a new kind of bug, add `CATALOG-ADD: <id> <title> <root cause> <signature>` at the end.

## Keeping the catalogue current
Add an entry to `references/catalog.json` (id, cat, title, status, symptom, cause, sig, fix, test, paths, patterns, refs), put its id in a family, then run `python3 scripts/catalog_scan.py render` to rebuild `references/catalog.md`.
