---
name: sdk-review-7-unit-tests
description: Judge whether the unit and instrumentation tests in a CleverTap Android SDK change are proper and useful: do they fail on the old code, do they test the wiring, do race/lifecycle fixes have a real multi-thread or device-level test, negative and boundary cases, determinism with MockCTExecutors, static-state isolation, over-mocking, diff coverage, and whether CI actually ran them. Use when the user asks if tests are good, test quality, coverage, missing tests, 'will this test catch the bug', or as phase 7 of a full PR review.
---

# Phase 7 - Unit tests

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-7-unit-tests <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Two states: develop today and after the Kotlin migration
the Kotlin migration (Kotlin migration, not merged yet) changes what a good test looks like and what CI runs. Detect the state (`clevertap-core/api/clevertap-core.api` exists, or `./gradlew tasks --all` lists `apiCheck`).
- **Both states:** new tests are Kotlin (`FooTest.kt`); assertions from `kotlin.test`; MockK for mocks; Hamcrest only for `samePropertyValuesAs`. Do not accept Mockito, Truth, AssertJ or JUnit 5.
- **After the Kotlin migration:** CI also runs `apiCheck`, `apiInteropCheck`, `consumerLinkCheck`, `detektRelease` and `ktfmtCheck`; a green test run does not mean these passed. A port PR must keep the old tests green (they are the equivalence proof) and add tests only for new behaviour.
- **Fixes found in a port** (the migration review fixes, not merged): each needs a test that fails on the old code, for example NaN input to `toTwoPlaces` (Java `Math.round` gave 0, Kotlin `roundToLong()` throws) and `hasIdentity(null)` (must return false, not throw).
- **Changed public signature:** a test that the old call still works (a `@Deprecated(level = HIDDEN)` bridge in the collection-parameter change, not merged) and that the argument is copied.
- More: `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## Method
1. **Map diff to tests.** For every changed production file/branch list the test that exercises it (`grep -rn ClassName clevertap-*/src/test clevertap-*/src/androidTest`). Unmapped branches are gaps.
2. **Mutation check on each new/changed test (the key step).** Ask: if I revert the production fix, does this test fail? Do it for real when the tree is clean and cheap: apply the reverse of the production hunk
   (`git stash`-free way: check out the base version of just that file into a temp copy, or reason line by line) and run the single test:
   `./gradlew :clevertap-core:testDebugUnitTest --tests '<TestClass>.<method>' --offline`. A test that stays green on the old code **cannot fail** and proves nothing.
   If you cannot run it, trace by hand and mark "not run".
3. **Wiring check.** Would deleting the call at the real call site (e.g. in `instanceWithConfig` or the factory) turn a test red? Tests that call the helper directly do not prove it is used.
4. **Risk-to-test match.** Race fix -> multi-thread test (latch, N threads) or instrumentation test; lifecycle fix -> `ActivityScenario.recreate()`/negative extras, plus a device recipe for process death; main-thread fix -> StrictMode/instrumentation or a structural test; analytics fix -> assert the event queue contents, not just a call count; R8 fix -> a minified sample build note.
5. **Quality pass** with the checklist (determinism, isolation, over-mocking, readability).
6. **CI reality.** Which workflow runs for this PR's base? `on_pr_from_task_to_develop.yml` only triggers for PRs into develop: stacked/feature PRs may have no CI. detekt `ignoreFailures`. "Tests pass" must come from CI or your own run.
7. **Added from web best practices (2026-12-02).** Run the matching checklist section: race/flaky, `mockkStatic` cleanup, Robolectric API pins, `androidTest` reality (no workflow runs it, so ask who ran it), R8 minified sample for consumer-rule changes. Evidence counts there are dated; re-count before quoting.
8. Optionally run the changed tests: `./gradlew :clevertap-core:testDebugUnitTest --tests '*<Name>*' --offline` (JVM/Robolectric). Report pass/fail honestly.

## Output addition
Besides findings, end the Scope checked line with a table of changed test files: `file | verdict (useful / weak / cannot fail / missing) | why`.

## Severity for this phase
- MAJOR: none by default. Raise to MAJOR only when a MAJOR bug fix in another phase has a test that cannot fail AND is the only guard for a crash/data-loss path.
- MEDIUM: bug-fix or race/lifecycle PR with no test; test that cannot fail; happy-path-only test for a race/lifecycle/persistence fix; test mutating shared static state without reset (new `mockkStatic` with no `unmockk*`) causing order dependence; CI not running; race test whose barrier is `Thread.sleep` or that runs once with no loop; race fix guarded only by an `androidTest` nobody runs; Robolectric-only proof for WebView/insets/PiP/process death; new `@Ignore` with no reason.
- MINOR: weak names, over-mocking, missing negative cases, `Thread.sleep` that only waits out a fake clock, readability, duplicated setup, stale test dependency versions.

## Do not report
- Missing tests for pure refactors with unchanged behaviour covered by existing tests (say which). Gaps identical on the base for untouched code.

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
Write `phase-7-unit-tests.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. The file starts with a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 7 - Unit tests
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P7-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
