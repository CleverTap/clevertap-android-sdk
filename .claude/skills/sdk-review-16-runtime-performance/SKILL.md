---
name: sdk-review-16-runtime-performance
description: Phase 16 of a CleverTap Android SDK PR review - MEASURE runtime performance on a device or emulator instead of guessing - cold-start cost of SDK init (am start -W, 10 runs, median, base vs head), StrictMode violations from SDK frames in logcat, memory (dumpsys meminfo, leaked Activities/CleverTapAPI/MediaPlayer/Media3), jank (dumpsys gfxinfo framestats during inbox scroll, in-app, carousel push), battery and wakeups (batterystats, jobscheduler, alarm, flush frequency), and method/class-load cost at init. Gives regression thresholds and clearly says 'Not measured' when no device is attached. Use when the user asks 'is it slower', 'startup time', 'memory leak', 'jank', 'battery', 'wakeups', 'StrictMode', 'benchmark this PR', or as phase 16 of a full PR review.
---

# Phase 16 - Runtime performance (measure, do not infer)

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite. Phase 3 reads code for main-thread work and Phase 4 reads code for leaks. This phase **measures**. It adds numbers to their claims and finds what reading cannot.
It works alone: `/sdk-review-16-runtime-performance <PR# | branch>`.

**Read `references/checklist.md` before starting and `references/false-positives.md` before reporting.**

## Hard rules
1. **Never invent a number.** Every number in the report comes from a command you ran, shown with the command. Anything else is `Not measured`.
2. Do not edit tracked files in the review clone. Instrumentation (StrictMode on, LeakCanary) goes in a **separate disposable clone** (`perf clone`), never in a worktree and never committed.
3. Same device, same build type, same state for base and head. Interleave runs (base, head, base, head). A comparison across machines or build types is not a comparison.
4. Read-only toward GitHub. No local absolute paths in the report (use `<repo>`, `<ANDROID_HOME>`, `<device>`).
5. An emulator is allowed for StrictMode, leaks, counts and wakeups. It is **weak evidence** for startup, jank and battery. Say which device you used.

## Inputs
`<PR number | branch | base..head>`, optional `--run-dir <dir>`. Get head and base with `gh pr view <N> --json headRefName,baseRefName,headRefOid,files`.
Needs: `adb` (`<ANDROID_HOME>/platform-tools`), one ready device (`adb devices`), a base APK and a head APK of the sample app (build per AGENTS.md: `./gradlew :sample:assembleLocalDebug` in a clean clone per commit; needs a local `google-services.json`, kept untracked).
Scripts: `scripts/startup_bench.sh`, `scripts/strictmode_logcat_filter.py` (both in this skill).

## Step 0 - Is there a device?
Run `adb devices`. No device in state `device` = **static fallback** (next section). Do not pretend. If a device exists, continue with the steps. Record: model, API level, emulator or real, debuggable build (`adb shell dumpsys package <pkg> | grep -i flags`).
Decide scope from the diff. Skip a step when the diff cannot affect it, and write why (for example a push-template-only PR: skip startup, keep jank and memory for the notification path).

## Static fallback (no device)
You cannot measure. Do this and label it:
- Walk the diff for init-path work (`CleverTapAPI`/`CleverTapFactory.getCoreState`, `Application.onCreate` callers, `ActivityLifeCycleManager`), new threads/executors (`CTExecutors`), new periodic work (`PushProviders` `PeriodicWorkRequest`, `CTWorkManager`), new listeners/observers (`AppBackgroundObserver`), static caches, bitmap/video use, and `Activity`/`Context` fields.
- Write each as an **inference** with the file and line, and point to Phase 3 / Phase 4 for the finding itself. Never give a millisecond or megabyte figure.
- The report must contain the line: `Not measured: no device or emulator was attached; runtime claims below are code inferences only.` and every section below listed under Not verified.
- Severity from inference alone is capped at MEDIUM (`QUESTION` if unsure).

## Method (device available)

### A. SDK init cost: cold start
1. Normalise ART state so base and head compile alike: `adb shell cmd package compile -m verify -f <pkg>` (or reinstall and wait for dexopt). Use the same mode for both.
2. For each commit: `adb install -r -t <apk>`, then
   `scripts/startup_bench.sh -p com.clevertap.demo -a .HomeScreenActivity -n 10 -u 1 -o <run-dir>/start-<label>.csv -l <label>`
   It force-stops the app, runs `am start -W`, discards the warm-up, keeps only `LaunchState: COLD` runs, prints median, min, max, mean, stdev of `TotalTime` and the median `WaitTime`.
3. Repeat in the order base, head, base, head (at least two batches each). Compare: `scripts/startup_bench.sh --compare <base.csv> <head.csv>`.
4. The sample app does more than the SDK (MultiDex, its own setup). The delta between base and head is what counts, not the absolute number.
5. If the SDK is initialised lazily or from a background thread, `TotalTime` may not show it. Add `adb logcat -d | grep -E "Displayed|CleverTap"` timing, or a trace (checklist, section F).

### B. StrictMode
1. In the **perf clone** only: in the sample `MyApplication.kt`, change `setupStrictMode()` to `setupStrictMode(true)` (the function exists and has `detectAll()` + `penaltyLog()` for thread and VM policy). Optional extra: `.setClassInstanceLimit(CleverTapAPI::class.java, 1)` on the VM policy to catch RC-01 (duplicate instance).
2. `adb logcat -c`, cold start, use the changed feature (event push, inbox open, in-app, push receive), `adb logcat -d -v threadtime > <run-dir>/sm-<label>.log`.
3. `python3 -I scripts/strictmode_logcat_filter.py <head.log> --base <base.log>`. It groups violations by type and top SDK frame, flags main-thread ones, and marks **NEW** signatures not in base. Exit code 1 = new SDK violation on main.
4. Only frames starting with `com.clevertap.android.` count as SDK (the sample's `com.clevertap.demo` is the host). Check by reading the stack for each NEW row.

### C. Memory
1. `adb shell dumpsys meminfo <pkg>` at four points: after cold start (before init completes if possible), after init settles (10 s), after N events (for example 1000 `pushEvent` calls from a test button or loop), after backgrounding and `adb shell am send-trim-memory <pkg> RUNNING_CRITICAL`.
   Read: `TOTAL PSS`, `Native Heap`, `Dalvik Heap`, and the object counts `Activities:`, `Views:`, `AppContexts:`, `WebViews:`.
2. Leak probe: open the inbox (`CTInboxActivity`), scroll, rotate twice, press Back to the home screen, trigger GC (`adb shell am send-trim-memory`, or `adb shell am dumpheap` which forces one), wait 5 s, read `Activities:` again. It must return to the baseline. Repeat 3 times: a count that grows by 1 each cycle is a leak.
3. Do the same with an in-app (fragment based: RC `LC-05`, `LC-12`), a video inbox row / PIP in-app (`Media3Handle.release()`), and a carousel push.
4. Optional heap analysis: `LeakCanary` as `debugImplementation` in the perf clone, or `adb shell am dumpheap <pkg> <file>` then analyse for `CleverTapAPI`, `CoreState`, `Activity` retained by `CleverTapAPI` instance fields (RC `LC-08`).
5. Growth after N events: compare PSS after 1000 events vs after 2000. Steady growth with no ceiling is a leak candidate; a single step then flat is a cache.

### D. Jank and frames
1. `adb shell dumpsys gfxinfo <pkg> reset`, do the interaction once (inbox scroll of 3 swipes, in-app show/dismiss, carousel push expand), then
   `adb shell dumpsys gfxinfo <pkg>` for `Total frames rendered`, `Janky frames`, `50th/90th/95th/99th percentile`.
2. For per-frame data: `adb shell dumpsys gfxinfo <pkg> framestats` and the awk in checklist section D (frame time = `FrameCompleted - IntendedVsync`).
3. Same gesture script for base and head (`adb shell input swipe ...`). Real device only for a verdict. On an emulator say "indicative".

### E. Battery and wakeups
1. Reset: `adb shell dumpsys batterystats --reset` (this clears the device's stats; warn the user if it is their phone). Run a fixed scenario (launch, 50 events, background 5 min).
2. Read: `adb shell dumpsys batterystats <pkg>` (wakelocks, jobs, alarms, network), `adb shell dumpsys jobscheduler | grep <pkg>` (scheduled jobs and their periods), `adb shell dumpsys alarm | grep <pkg>` (alarms; this SDK should have none), `adb shell dumpsys activity services <pkg>` (foreground services).
3. Flush frequency: events go in batches of 50 (`NetworkManager` `BATCH_SIZE`). Count network requests in the scenario (debug level logs, or the proxy log of the test backend). More than one request per batch, or a request per event, is a regression (Phase 3 MAJOR).
4. New `PeriodicWorkRequest`/job/alarm/wake lock/foreground service in the diff must show up in these dumps. If the code adds it but the dump is empty, say so.

### F. Method count and class loading at init
1. Size: use `.claude/skills/sdk-review-8-size-deps/scripts/size_delta.sh <base.aar> <head.aar>` for dex methods and classes (build both AARs per AGENTS.md).
2. Init class loading and time: `adb shell am start --start-profiler /data/local/tmp/init.trace --sampling 1000 -n <pkg>/<activity>` then `adb shell am profile stop <pkg>` and `adb pull`; or Perfetto (`adb shell perfetto -o /data/misc/perfetto-traces/t.pftrace -t 15s sched am wm dalvik`), or `simpleperf record`. Open the trace and find `CleverTapAPI.instanceWithConfig`, `CleverTapFactory.getCoreState`, and `Class.forName` calls on the main thread.
3. Only run this when A or B shows a regression, or the diff touches init. It is for finding the cause, not for the verdict.

## Thresholds (regression = head minus base, same device)
| Signal | WARN (MEDIUM) | MAJOR | Why this number |
|---|---|---|---|
| Cold start `TotalTime` median | +50 ms | +150 ms | Under about 50 ms is within device noise for 10 runs. A cold-start budget is a few hundred ms and an SDK should be a small slice of it. Needs delta above 2x stdev and reproduced in a second batch, else MINOR "needs more runs". |
| New SDK StrictMode violation on main thread (Disk/Network/slow call) | MEDIUM | MAJOR if Network, or in init / `getCoreState`, or `~duration` >= 100 ms | Same rule as Phase 3: main-thread I/O in init is MAJOR. |
| StrictMode violation off main (`DiskWrite` on a worker) | MINOR | - | Allowed on workers; only the serial queue blocking matters (RC `RC-16`). |
| Leaked Activity (`Activities:` grows each cycle) or Activity held by `CleverTapAPI` | - | MAJOR | A held Activity keeps the whole view tree alive. |
| Leaked `MediaPlayer`/Media3 player after dismiss | MEDIUM | MAJOR if repeated per open | Native memory and audio focus are not freed by GC. |
| `TOTAL PSS` after init | +5 MB | +15 MB | The SDK should be small; this includes bitmaps and caches. |
| PSS growth per 1000 events (steady, no ceiling) | +1 MB | +5 MB | Indicates unbounded queue or cache. |
| Janky frame share (inbox scroll, in-app) | +5 points | +15 points or any new frame > 700 ms | Frozen frames are user-visible freezes. |
| 95th percentile frame time | +4 ms | +16 ms | One frame budget at 60 Hz is 16.7 ms. |
| New periodic job / alarm / wake lock / foreground service | MAJOR unless justified in the PR text | - | Same as Phase 3: battery cost is silent and permanent. |
| Network requests per 50 events | - | more than 1 (or per event) | Breaks batching. |

Unsure between two labels: take the lower and say what measurement would raise it.

## Absolute Play vitals (context only, NOT the SDK budget)
These are the lines where Google marks a whole app as bad. The SDK budget is the regression table above (head minus base). Never judge an SDK change against these numbers; use them to say how big the SDK share is. Numbers can change: open the page before quoting.
| Signal | Bad line | Label | Page |
|---|---|---|---|
| Cold / warm / hot startup (TTID) | >= 5 s / >= 2 s / >= 1.5 s | fetched | https://developer.android.com/google/play/vitals/launch-time |
| Slow frame / frozen frame | > 16 ms (60 Hz) / > 700 ms | fetched | https://developer.android.com/google/play/vitals/render |
| Excessive partial wake locks | >= 2 h in 24 h (background or foreground service); flagged when > 5% of sessions over 28 days | fetched | https://developer.android.com/google/play/vitals/excessive-wakelock |
| Stuck partial wake lock | held about 1 h in background | search | https://developer.android.com/topic/performance/vitals/stuck-wakelock |
| User-perceived crash / ANR rate | overall 1.09% / 0.47%; 8% per phone model | fetched (2026-12-03) | https://developer.android.com/topic/performance/vitals |
| Saved state / binder buffer | keep under about 50 KB / about 1 MB per process | search | https://developer.android.com/guide/components/activities/parcelables-and-bundles |
Crash and ANR rates cannot be measured per PR. Measure the cause (bad-input matrix, `dumpsys activity exit-info`).

## Added measurement rules (2026-12-02)
- **SDK ready (TTFD) is separate from TTID.** `TotalTime`/`Displayed` is time to first frame; SDK init mostly runs off main (`postAsyncSafelyTask`) and is not in it. Measure "SDK ready" separately (checklist A2). MEDIUM only with a number; otherwise QUESTION. [https://developer.android.com/topic/performance/issues/launch-time]
- **Release run before any MAJOR startup claim.** One run on a non-debuggable, R8-minified build, else write "debug only" and cap at MEDIUM. Debug builds are slower and ART skips optimisations in them.
- **Binder on main: `am trace-ipc`** (checklist F2). **Exit reasons: `dumpsys activity exit-info <pkg>`** after every scenario (checklist G0). Both were run on an API 37 emulator.
- **Macrobenchmark is optional.** A `macrobenchmark` module in the sample (`StartupTimingMetric`, `FrameTimingMetric`, `CompilationMode.None()` and `Partial()`, 10 iterations, JSON output) is an upgrade, not a requirement. Keep `scripts/startup_bench.sh` as the default: it needs no extra module. [https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile]

## Do not double-report (tie to Phase 3 and Phase 4)
- If Phase 3 (`[P3-k]`) already reported main-thread work in the same place, do **not** open a new finding. Add to that finding a **Measured:** line in this phase's file under `Already raised by: Phase 3 [P3-k]`, with the numbers. Severity may go up one level only if a threshold above is crossed.
- Same for leaks: if Phase 4 (`[P4-k]`) already reported the leak by reading, attach the measurement (Activities count per cycle) as confirmation.
- A new finding here is for something reading did not show: a measured regression, a violation from a library call chain, a count that grows.
- Known catalog ids to cite when they match: `AN-01`..`AN-09`, `RC-16`, `JO-2`, `JO-7`, `LC-05`, `LC-08`, `LC-12`, `LC-13`, `RC-01`.

## Verification protocol
1. **Show the command and the raw output** for every number (a few lines).
2. **Name the condition**: device model, API, build type, scenario, N runs.
3. **Base check.** Measure base the same way. Same on base = `PRE-EXISTING` (never above MEDIUM, never blocks).
4. **Existing comments.** If the author or a bot already reported numbers, say "Already raised by".
5. **Refutation pass.** Is it noise (stdev, thermal, first run after install, emulator host load)? Did dexopt state differ? Is the violation from the sample app or the framework, not SDK frames? Re-run before reporting.
6. **Severity** follows user impact and the table above.
7. **Be honest.** Anything not run is `Not measured`.

## Output: findings file
Write `phase-16-runtime-performance.md` into the run folder (default `~/Desktop/pr-<N>/`). Layout (machine-merged). After the `Ref:` line add a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 16 - Runtime performance
**Ref:** PR #<N> @ <sha> vs base <sha> | **Scope checked:** <device model + API + emulator/real, sections A-F run or skipped, N runs>

## Measurements
| Signal | Base | Head | Delta | Verdict |
|---|---|---|---|---|
| Cold start TotalTime median (ms), N=10 | ... | ... | ... | OK / WARN / MAJOR / Not measured |
| StrictMode SDK violations (main / total) | ... | ... | ... | ... |
| Activities after 3 inbox cycles | ... | ... | ... | ... |
| TOTAL PSS after init (MB) | ... | ... | ... | ... |
| Janky frames (% / 95th ms) inbox scroll | ... | ... | ... | ... |
| Periodic jobs / alarms / wake locks | ... | ... | ... | ... |

### [P16-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (the measured output lines and the quoted code, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** user/app action -> internal steps -> measured damage (numbers)
- **Fix:** smallest correct change, code
- **Test:** how to re-measure (command) or a unit/instrumentation test sketch naming real classes
- **Already raised by:** Phase 3 [P3-k] / Phase 4 [P4-k] / <reviewer> (only if true)

## Not verified
- <each signal not measured, and how to measure it: real low-end device, release/R8 build, hybrid app, 5-minute idle battery run ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", the Measurements table (with `Not measured` where true), Scope checked and Not verified. After writing, print a 5-line chat summary (counts per label, top finding, what was not measured). Reply in the user's language, short.

## Not verified rules
- No device: the whole Measurements table says `Not measured`, with the static-fallback line above.
- Emulator only: startup, jank and battery verdicts are written "indicative, emulator".
- Debug sample build only: say that R8 release behaviour is not measured.
- Never give an average of fewer than 5 cold runs; never call a delta real if it is under 2x the stdev.
- List what a real device or a release build would still need to confirm.
