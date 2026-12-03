---
name: sdk-review-9-release-hygiene
description: Check the release hygiene of a CleverTap Android SDK change: changelog and docs (templates/ vs docs/ copyTemplates overwrite trap), behaviour-change notes, minimum Core version for modules, version bumps and gradle properties, consumer-rules and keep rules on the shipping branch, reverted or missing fixes, API-check/CI coverage, PR description accuracy, commit message convention, no local paths or scratch files in tracked files. Use when the user asks if a PR is ready to release or merge, about changelog/docs, or as phase 9 of a full PR review, even for docs-only PRs.
---

# Phase 9 - Release hygiene

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-9-release-hygiene <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Changelog/docs trap.** `docs/*CHANGELOG.md` is overwritten by the root `copyTemplates` task from `templates/`. Entries added only to `docs/` are lost on the next build. For every changelog change confirm the same text exists in `templates/` (`scripts/risky_diff_scan.sh` prints a WARN for this).
   Diff `templates/CTCORECHANGELOG.md` against `docs/CTCORECHANGELOG.md` for the touched module.
2. **Every user-visible or behaviour change has an entry**: new/changed API, default change, enforcement change (SSL pinning), removed behaviour, new min Core version for a module, new gradle property, new permission/manifest entry, new dependency. Wording tells a developer what to do, in plain language.
3. **Version coherence**: module version bumps, `gradle.properties`/`libs.versions.toml`, compile/min/target SDK changes, Core vs push-templates/HMS/geofence minimum versions documented, README/doc tables.
4. **Fix really present on the shipping branch**: keep rules in `consumer-rules.pro`, reverted commits (0d6b513ed reverted several), cherry-pick gaps between develop and the feature/release chain.
5. **Gates**: which CI runs for this PR base; results of `lint`, `detekt`, `checkstyle` and unit tests. If the PR is based on the `feat/kotlin-migration` line (the Kotlin migration, not merged yet), the extra tasks `apiCheck`, `apiInteropCheck`, `consumerLinkCheck`, `detektRelease`, `ktfmtCheck` exist there only (not on `develop` today; after the Kotlin migration merges they are on `develop` too, so detect with `./gradlew tasks --all`). On that line:
   - **API dump:** a PR that changes public API must update `<module>/api/<module>.api` (`./gradlew apiDump`) and the reviewer reads that diff. A PR whose `.api` diff shows a removed line, or that changes public Kotlin without touching the `.api` file, is a finding. `apiCheck` green only proves the dump matches the code.
   - **Baselines:** `config/api-interop/baseline.txt`, `consumer_link_baseline.txt` and `<module>/detekt-baseline-release.xml` may only shrink. `config/detekt/baseline_ratchet.sh` fails CI when a detekt baseline grows against the base branch; a regenerated baseline (`detektBaselineRelease`, `apiInteropBaseline`) that absorbs new findings hides a regression (MEDIUM).
   - **Changelog for the migration:** `templates/CTCORECHANGELOG.md` needs an integrator-facing item for the Kotlin migration (the migration review fixes, not merged: "Kotlin-First SDK" under New Features, plus `UPGRADING_TO_9.0.0.md` listing classes that are no longer public or are now final) and one for each visible signature change (the collection-parameter change, not merged: "List And Map Parameters"). Read `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.
6. **PR hygiene**: description matches the diff and states intent, gradle properties, test evidence; commit messages follow the repo convention (one subject line, no attribution lines); no local paths, scratch files, secrets, `.claude/`, `.kotlin/` or IDE files in tracked changes; build files do not break when `git` is absent.
7. **Added from web best practices (2026-12-02).** For any changed public signature write "binary compatible yes/no" plus the signature list (on `develop` today no API dump exists; after the Kotlin migration the `.api` diff is that list, see step 5). Check deprecation form (message, Javadoc `{@link}`/Kotlin `ReplaceWith`, changelog line, minor/major only), removal after a prior deprecation, SemVer level, publishing block in `gradle-scripts/commons.gradle`, and workflow lines (`uses:` pinned by SHA, `permissions:`, no `pull_request_target` + PR checkout). Details in the checklist section of that name.
8. Hybrids: does the change need a matching RN/Flutter/Cordova/Unity release note or minimum-version bump?

## Severity for this phase
- MAJOR: public API removed with no earlier deprecation release; secret/keystore added to a workflow or publishing block; `pull_request_target` with PR-head checkout; changelog entry that will be erased by `copyTemplates` for a user-visible change in a release PR; shipping branch missing a crash fix (keep rule); module requires newer Core with no minimum-version note; secrets or local paths committed.
- MEDIUM: public signature changed with no "binary compatible yes/no" statement; new `@Deprecated` without message or changelog line, or in a patch; SemVer level does not match the diff; publishing/signing/POM field dropped; new third-party action not pinned by SHA; workflow with no `permissions:`; behaviour change/new property/new dependency without a changelog line; CI not running for this base; baseline updated to mask a regression; PR description contradicts the diff.
- MINOR: wording, anchors, formatting, stale version tables, commit message style.

## Do not report
- Missing changelog for pure internal refactors with no visible effect (say so). Release-process steps owned by the release owner.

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
Write `phase-9-release-hygiene.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. The file starts with a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 9 - Release hygiene
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P9-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
