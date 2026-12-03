---
name: sdk-review-0-regression-catalog
description: Sweeps a CleverTap Android SDK PR or diff against the catalog of every bug, race and risk this SDK has already had (149 entries in 33 root-cause families, taken from Jira, GitHub, past reviews and the Kotlin migration the Kotlin migration PRs, with symptom, root cause, what a reintroducing diff looks like, fix pattern and guard test), and hunts for related, not-yet-reported siblings of each match. Use on every PR review, when asked 'did we already fix something like this', 'is this a regression', 'could this reintroduce an old bug/race', or as phase 0 of a full review. Also use to look up the history of a bug or family.
---

# Phase 0 - Known-issue regression sweep

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-0-regression-catalog <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist, including the section "Added from web best practices") before starting, and `references/false-positives.md` before reporting.**

## What this phase is
The memory of every bug and race this SDK has already had. A PR that reintroduces one of them, or contains a *sibling* of one, is
the most avoidable kind of bug. The catalog has 149 entries in 33 **families**. A family groups bugs that share one root cause, so a hit on one
member means: check the whole family, then hunt for the same pattern elsewhere that nobody has reported yet.

## Method
1. **Scan.** From the repo root: `scripts/catalog_scan.py scan <base> <head>` (needs the refs fetched). Read the four sections:
   A pattern hits, B touched areas of known bugs, C families triggered (with members and a hunt instruction), D open/reverted/in-progress items in touched areas.
2. **For each A hit and each B area**, open `references/catalog.md` (or `scripts/catalog_scan.py show <ID>`), read Symptom, Root cause and Signature, then read the real code on the PR head.
   Question: does this diff reintroduce the root cause, or bypass the fix pattern? Quote the code. A matching regex alone proves nothing.
3. **Family sweep (the part that finds new bugs).** For every family in section C: take the root cause, run the family's **Hunt** instruction against the code the PR touches
   AND the neighbouring code in the same class/module. Example: the PR adds a listener list -> family F-SHARED-COLLECTION -> list writers and readers by thread.
   A sibling you find is a **new finding**, severity by its own impact, with `Catalog family:` named.
4. **Fix intact check.** For each touched known fix, confirm the PR did not remove or weaken it (the guard, the lock, the null check, the keep rule, the try/catch Throwable). Revert-style diffs matter most.
5. **Open and reverted entries (section D).** The PR touches an area with a known open bug or a reverted fix: say whether it makes it better, worse or untouched.
6. **Guard test.** Each entry names the test that would catch it. If the PR re-touches that area, is such a test present?
   Rule: **every catalog fix needs a test that fails on the base.** No such test = MEDIUM; a written reason why it is hard = MINOR (checklist W0-3).
7. **Fix completeness.** A fix that guards writers but leaves readers or sibling entry points open is incomplete. For each fix in the diff, list the other
   entry points of the same state (setters, `setInstances`-style replace methods, factory paths, readers) and say which got the same protection (checklist W0-4).
8. **Tool check before any gate.** Never run or quote a Gradle task you have not confirmed. Detect tasks first (`./gradlew tasks --all`). On `develop` today `apiCheck`-style tasks are missing (they arrive with the Kotlin migration, open, not merged): fall back to a manual public-signature diff, see skill `sdk-review-15-hybrid-wrappers` `scripts/public_api_diff.sh`, and write "no API snapshot" under Not verified. Once `clevertap-core/api/clevertap-core.api` exists, use `apiCheck` and `consumerLinkCheck` instead.
9. If the diff shows a *new* kind of bug not in the catalog, propose a new entry at the end of your findings file under `## Dropped / narrowed` as `CATALOG-ADD: <id> <title> <root cause> <signature>`, so the main skill can add it. The old candidates (RC-17 to RC-20) are now normal entries; unapproved ones, if any, are listed at the end of `references/catalog.md`.
10. **Kotlin migration entries (KM-01 to KM-19, RC-19).** They record what the review of the Kotlin migration (Java to Kotlin, open, not merged) found: port hazards (roundToLong on NaN, null key in a non-null parameter, `trim()` vs `isBlank()`, `internal` name mangling, keep rules for classes read by name, missing hidden bridge, missing `@JvmOverloads`/`@JvmStatic`) and latent Java bugs kept on purpose. Each status says whether the fix is open in the migration review fixes or the collection-parameter change, or "documented, behaviour preserved". On `develop` today read them as a checklist for ports; after the Kotlin migration merges they apply to every diff. Shared rules: `sdk-pr-review/references/kotlin-migration.md`.

## Severity for this phase
- Reintroduced bug = the original bug's severity (crash, race, data loss, ANR = MAJOR), titled "Regression of <ID>".
- Sibling in the same family with a concrete trigger = by its own impact (usually MEDIUM to MAJOR); with no concrete trigger = MINOR or QUESTION.
- Open/reverted item made worse = MEDIUM at least. Fix weakened or removed = MAJOR.

## Output addition
Start each finding's **Why it is a problem** line with `Catalog: <ID> (<FAMILY-ID>)` so the reader can trace it. Add to Scope checked: the number of A hits, B areas and families triggered.

## Do not report
- A pattern hit whose code is already guarded or off the relevant thread (check first). The same code on the base (label PRE-EXISTING).

## Keeping the catalog current
Add a bug: append an entry to `references/catalog.json` (id, cat, title, status, symptom, cause, sig, fix, test, paths, patterns, refs) and put its id in a family; run `scripts/catalog_scan.py render`.
Closed tickets from Jira or GitHub that are not here yet are exactly what to add next.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code.
   Read the whole function, and the callers (`grep -rn`), not just the hunk.
2. **Name the condition.** A finding needs the exact situation that triggers it. If you cannot state it, it is not a finding.
3. **Base check.** If the same code exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Try to break your own claim: is there a `@Synchronized`, a null guard, a caller that already runs on the right thread,
   a test that covers it? Several plausible claims in this repo were wrong (`references/false-positives.md`). Narrow or drop.
6. **Severity** follows user impact (below). Unsure between two labels: take the lower and say what evidence would raise it.
7. **Be honest about limits.** Anything you could not run (device, hybrid, full suite) goes under Not verified. Never claim it.

## Output: findings file
Write `phase-0-regression-catalog.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Exactly this layout,
because the main skill merges it by machine. Under the `Ref:` line put a `## Summary table` (No. | Severity | Review | Example | Recommended solution,
MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 0 - Known-issue regression sweep
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P0-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** user/app action -> internal steps -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, a hybrid app, the full suite ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
