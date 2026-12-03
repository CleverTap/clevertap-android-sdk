---
name: sdk-review-3-mainthread-perf
description: Review a CleverTap Android SDK change for main-thread work, ANR risk and performance regressions: disk/DB/SharedPreferences/binder/network on the main thread or in init, startup path cost, push receiver time budget, hot-path allocations, repeated lookups, N+1 queries, unbounded work, new threads and periodic work. Use when the user asks about ANR, StrictMode, startup time, jank, performance, 'does this run on main', or as phase 3 of a full PR review.
---

# Phase 3 - Main thread, ANR and performance

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-3-mainthread-perf <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Find the entry points the diff can be reached from** and mark which run on the main thread: `Application.onCreate` -> `getDefaultInstance`/`instanceWithConfig` -> `CleverTapFactory.getCoreState` and the `CleverTapAPI` constructor body (outside task lambdas);
   Activity/Fragment lifecycle (`ActivityLifeCycleManager`, in-app/inbox UI); user-listener callbacks (`MAIN_EXECUTOR`); `ProcessLifecycleOwner` (`AppBackgroundObserver`);
   broadcast receivers (`CTFirebaseMessagingReceiver`, `CTPushNotificationReceiver`: about a 10 s budget, `goAsync` only helps so far); public API methods called by integrators from `onCreate`.
2. **Taint-trace**: from each main entry point follow calls into the diff. Any disk, SQLite, `SharedPreferences` read/write (first read loads the file), JSON parse of a non-trivial payload, file/network, binder call
   (InstallReferrer, ConnectivityManager, PackageManager, WindowManager/DisplayMetrics, Play Services), `Thread.sleep`, `future.get`, lock wait = a finding.
3. **Lazy `@WorkerThread` objects** (CtApi, DeviceCachedInfo, FileResourceProvider, DB adapter) dereferenced in wiring code that can run on main: the SDK-5947 regression.
4. **Hot-path cost**: events (`pushEvent`), activity resume/pause, each push received, each in-app evaluation. Count allocations, repeated prefs lookups, JSON rebuilds, DB opens, queries per call.
5. **Threads and work**: any new `Thread`, executor, `HandlerThread`, `CoroutineScope`, periodic/WorkManager job, wake lock. The SDK has one serial executor + lazy `2*cores` IO pool per account: new pools are a footprint increase.
6. Use `scripts/risky_diff_scan.sh <base> <head>` for mechanical hits, then judge each one by whether it is actually reachable from main.
7. **Measure when the claim matters** (and only on a clean tree): sample app (in `MyApplication.kt` the call is `setupStrictMode()` with default `false`: change it to `true` locally, do not commit) and read StrictMode logcat; `adb shell am start -W` cold start, 5 runs each side, compare medians;
   DB timings via `DatabaseAccessBenchmarkTest`. For binder calls on main use `adb shell am trace-ipc` (checklist, "Added from web best practices"). If you could not run it, write "not measured".

## Severity for this phase
- MAJOR: new disk/DB/prefs/network/binder/blocking wait on main or in `getCoreState`; push receiver work that can exceed its budget; per-event network request (breaks 50-event batching); periodic work; static reference to Context/Activity/View.
- MEDIUM: new executor/thread outside `CTExecutors`; new hot-path prefs write (MAJOR if `commit()` or on main); DB query per event without index; open/close DB per call; extra work in lifecycle callbacks; new endpoint call at launch; bitmap work without downsampling.
- MINOR: avoidable allocations/lookups off the hot path, cacheable `getSharedPreferences`, micro-optimisations.

## Do not report
- Main-thread use that is by design (UI work, delivering a listener callback). Only the work done *inside* it counts.
- Work inside `postAsyncSafelyTask`/`ioTask` lambdas for the main-thread rule (it is off main), but still check serial-queue blocking (blocks all events).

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
Write `phase-3-mainthread-perf.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). The file starts with a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.
Use exactly this layout, because the main skill merges it by machine:

```markdown
# Phase 3 - Main thread, ANR and performance
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P3-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
