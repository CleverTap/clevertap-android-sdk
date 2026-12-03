---
name: sdk-review-2-concurrency
description: Deep race-condition and thread-safety review of a CleverTap Android SDK change. Builds a thread map of every shared mutable field, checks check-then-act, read-modify-write, unsafe publication, iteration while mutating, lock misuse, executor and coroutine safety, persist-before-work ordering, duplicate singleton creation, then proves each finding with an exact interleaving and a failing multi-thread test. Use when the user asks about races, threads, synchronization, deadlocks, ConcurrentModificationException, duplicate instances, 'is this thread safe', or as phase 2 of a full PR review.
---

# Phase 2 - Race conditions and concurrency

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-2-concurrency <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Why this phase is strict
Concurrency is the number-one recurring bug class in this SDK (#1113 duplicate instance, SDK-5016/4027/5631 list races, lost counter increments,
persist-before-work). It is also where false positives are common (`@Synchronized` already present, single-thread confinement). So: **no interleaving, no finding.**

## Method: build the thread map first
1. **List the execution contexts** this code can run on (SDK facts, verify in code):
   main thread (UI, lifecycle callbacks, `MAIN_EXECUTOR` listeners) | per-account **serial queue** (`postAsyncSafely`, FIFO, one thread) |
   **IO pool** (`ioTask`, `2*cores`) | coroutine scopes (`NetworkScope`, content-fetch, file preload/cleanup, `AppLaunchInAppArbitrator`) |
   FCM/receiver threads and `goAsync` | WorkManager workers | binder callbacks (Play Services, InstallReferrer) | `ProcessLifecycleOwner` callbacks | ad-hoc `Thread` (geofence receivers).
2. **List every shared mutable thing the diff adds or touches:** fields, static/companion state, collections, SharedPreferences keys, SQLite rows, files, singletons, listener lists.
3. **Fill the table** (put it in your Scope checked line or a finding):
   `state | writers (thread, line) | readers (thread, line) | protection (lock/volatile/atomic/confinement/none)`.
   Any row with writer and reader on different contexts and protection `none` is a candidate. Include per-account vs process-global.
4. **Run the pattern pass** over each candidate with `references/checklist.md` (patterns R1-R14, then the section "Added from web best practices", lines W2-1 to W2-16). Use `scripts/risky_diff_scan.sh <base> <head>` for mechanical hits (locks, collections, threads).
5. **Prove or drop**: write the interleaving: `Thread A at L1 does X; Thread B at L2 does Y; result Z`. Then write the test (below).

## Proving a race
- Unit: `CountDownLatch` start barrier, N threads (e.g. 8) calling the method, assert a single instance/exact count; repeat 100-1000 iterations;
  inject a delay through a mocked dependency to widen the window; use `MockCTExecutors` only when the test is NOT about threading.
- Instrumentation for real StrictMode/SQLite effects: put an `androidx.test` test in `clevertap-core/src/androidTest/kotlin` (look at the existing ones there for the setup).
- State in the finding which of the two outcomes a test shows before the fix (two instances, lost count, CME) and after (one, exact, none).

## Severity for this phase
- MAJOR: race with permanent or crash effect: duplicate CleverTapAPI/DB, lost increments, CME/IOOBE on a hot path, corrupted persisted state, "done" marker written before the work, deadlock, lock held on a path main can reach.
- MEDIUM: nondeterministic data (header fields depend on timing), benign-looking race on state that is later overwritten, missing `@Volatile` where a stale read changes behaviour, unbounded pool/thread growth.
- MINOR: hygiene with no concrete interleaving (missing `@Volatile` on a write-once flag, coarse lock that works), mixed-snapshot reads.
- Pre-existing races found on the way: list as `PRE-EXISTING`.

## Do not report
- Anything protected by `@Synchronized`/`synchronized` on a common lock, confined to the serial queue only, or an immutable snapshot (read `references/checklist.md` section S "Safe patterns").
- Races where the "second thread" cannot exist (single writer on a fresh instance).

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
Write `phase-2-concurrency.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). The file starts with a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.
Use exactly this layout, because the main skill merges it by machine:

```markdown
# Phase 2 - Race conditions and concurrency
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P2-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** user/app action -> internal steps -> visible damage - for races write: Thread A at L1 does X; Thread B at L2 does Y; result Z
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
