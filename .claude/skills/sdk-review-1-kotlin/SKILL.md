---
name: sdk-review-1-kotlin
description: Deep Kotlin and Java quality review of a CleverTap Android SDK change: Java-to-Kotlin port equivalence, null safety, coroutine misuse, Java interop and binary compatibility of the public API, resource handling, idioms, duplication, dead code, detekt. Use when the user asks for Kotlin review, code style, 'is this idiomatic', port correctness, or as phase 1 of a full PR review, even if they only say 'check the Kotlin in PR 1234'.
---

# Phase 1 - Kotlin

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-1-kotlin <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method (do all four passes; the SDK is mid Java-to-Kotlin migration, so both languages matter)
1. **Inventory.** List changed `.kt` and `.java` files. Mark each as new, modified, or *ported* (a Java file deleted and a Kotlin file with the same name added).
2. **Port-equivalence pass** for every ported class. Open the old Java (`git show <base>:path`) next to the new Kotlin and compare method by method
   using the table in `references/checklist.md` section P. Behaviour that silently changes in a port is the highest-value thing this phase finds.
3. **Idiom and safety pass** over every changed Kotlin hunk using checklist sections N (null safety), C (coroutines), L (collections and state),
   R (resources), T (time/format/locale), X (style).
4. **Interop and binary-compat pass** over every changed *public* or `@RestrictTo` signature, checklist section J. Detect tasks first (`./gradlew tasks --all`).
   On develop today there is no binary-compatibility-validator, so `apiCheck`, `apiInteropCheck` and `consumerLinkCheck` do not exist there; fallback: a manual public-signature diff
   (skill `sdk-review-15-hybrid-wrappers` `scripts/public_api_diff.sh`, plus `javap -p` on the compiled class) and "no API snapshot in this branch" under Not verified.
   Once the Kotlin migration (PR #1152, open when this was written) is merged they exist: read `../sdk-pr-review/references/kotlin-migration.md`, run `apiCheck apiInteropCheck` and read the `.api` diff first (removed line = break, `synthetic` = hidden bridge). Check `internal` members for name mangling and `@RestrictTo`, hidden `@Deprecated(level = HIDDEN)` bridges for changed parameter types, and Java stdlib semantics lost in a port (`Math.round`, `trim()`, null).
   Style gate on develop today: `./gradlew :clevertap-core:detekt` (`ignoreFailures`, so read its report; no ktfmt or ktlint). After the merge: `detektRelease` (fails on new findings, baselines must not grow) and `ktfmtCheck`. If the tree is dirty, skip running and say so under Not verified.
   Then read checklist section "Added from web best practices" (W1-x) for the extra lines on return types, `data class`, scope ownership and `CancellationException`.

For each candidate also ask: *what does the Java caller (RN/Flutter/Cordova/Unity wrappers, integrators) see?*

## Severity for this phase
- MAJOR: behaviour changed by a port (lost `synchronized`, lost null guard, changed default), public API/binary break, `!!`/unsafe cast on server or Intent data that crashes,
  `runBlocking` on main or the serial queue, swallowed `CancellationException` that leaks work, unclosed Cursor/stream on a hot path.
- MEDIUM: wrong coroutine scope/dispatcher choice, mutable state exposed from a data class, missing `@JvmStatic` or a missing `@JvmOverloads` that only hurts Java ergonomics (not a binary-compat guarantee, see W1-1), logic duplicated in two places that can drift.
- MINOR: style, naming, dead code, duplication, stale comments, scope-function overuse, missing KDoc.
- Cleanup PRs (SDK-6327 rule): any visible change (signature, log line, UI, exception type) is at least MEDIUM.

## Do not report
- A discarded call in a port as "dead" until you checked it does not set state (the `getTitle()` case was a false positive).
- Style the formatter already enforces. Findings that also exist on the base.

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
Write `phase-1-kotlin.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). The file starts with a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.
Use exactly this layout, because the main skill merges it by machine:

```markdown
# Phase 1 - Kotlin
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P1-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
