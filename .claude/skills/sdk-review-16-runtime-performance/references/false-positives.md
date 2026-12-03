# Phase 16 false positives and over-claims

Measurements lie in specific ways. Check these before reporting a regression.

## Startup
- **First run after install or force-stop of a fresh install**: always slow (dexopt, cold page cache). The script discards one warm-up run. Never include it.
- **Noise is large on emulators**: with 5 runs on an emulator the stdev was about 150 ms. A +50 ms delta under 2x stdev is noise. Repeat in a second batch and interleave base/head.
- **Different dexopt state** between base and head (one installed with `adb install`, the other after a long idle): run `cmd package compile -m verify -f <pkg>` on both.
- **Debug build vs release build**: a debug APK is slower and is not what integrators ship. Absolute numbers are not comparable with release numbers. Only the delta on the same build type counts.
- **`TotalTime` does not include background init**. A cost moved off the main thread improves `TotalTime` but may still hurt CPU or the serial queue. Do not call it "faster" without checking the queue (RC `RC-16`).
- **Sample app cost**: MultiDex, `MyApplication` setup, Firebase and Huawei init are not the SDK. Compare base vs head, not against zero.
- **Thermal/host load**: a hot phone or a busy Mac slows an emulator. Re-run after a pause.

## StrictMode
- Violations whose stack has no `com.clevertap.android.` frame are the host app or the framework. Do not file them against the SDK.
- `com.clevertap.demo` is the sample app, not the SDK.
- The first `SharedPreferences` load on main is reported by StrictMode as a disk read. It matters only if it is **new** vs base or newly on the startup path.
- `StrictMode` flags `penaltyLog` only: the app does not crash, but the log is the evidence. A log without a stack tells you nothing: skip it.
- A `LeakedClosableViolation` shows when the object is garbage collected, which can be late. Absence in a short run is not proof; presence is real.
- Violations during Android Studio profiling or `LeakCanary` setup come from the tools.
- StrictMode `detectAll()` on a newer API reports things older APIs do not (for example `UnsafeIntentLaunch`, `IncorrectContextUse`). Compare only same API base/head.

## Memory
- **`TOTAL PSS` moves by a few MB between identical runs.** Take the median of 3 snapshots, after 10 s idle.
- **`Activities:` is read without a GC.** A count of 2 right after Back may just be garbage not yet collected. Force GC (`am send-trim-memory`, `am dumpheap`), wait, read again. Only a count that grows over repeated cycles is a leak.
- **Image/GIF caches fill by design.** A step in PSS after the first in-app image is a cache, not a leak. A leak keeps growing. The missing `onTrimMemory` release is known (RC `JO-7`): report as `PRE-EXISTING` unless the PR changed it.
- **Debug builds hold more** (no R8, extra classes). Same build type only.
- **LeakCanary reports for the host** (`MyApplication`, sample activities) are not SDK leaks. Check the leak trace for an SDK class holding the reference.
- Do not claim a Media3/`MediaPlayer` leak without seeing the player instance in a heap dump or a stale entry in `dumpsys media.player`; reading `release()` is Phase 4's job.

## Jank
- **Emulator numbers are not real device numbers.** In a test, every frame on an emulator exceeded 16.7 ms. Use them only to compare base vs head on the same emulator, labelled "indicative".
- **Gesture differences.** A swipe that is a bit faster or longer changes the frame count. Use the same script and the same list length.
- **First frames after a screen opens are slow for any app** (layout inflate). Compare the same phase of the interaction.
- **`Janky frames (legacy)` and `Janky frames` use different rules.** Quote one of them consistently.
- Frames with flag bits set in `framestats` (the awk skips them) are not normal frames.

## Battery and wakeups
- `dumpsys batterystats` is cumulative since the last reset, and charging resets part of it. Reset, run, read in the same session.
- `dumpsys jobscheduler` lists jobs of **all** libraries in the host (WorkManager from AndroidX, Firebase). Attribute a job to the SDK only by its class or unique work name.
- An alarm or job from the **sample app** or Firebase is not the SDK.
- A flush on background is intended (SDK-6343, RC `AD-09`); a network call at that moment is expected. A flush loop or a call per event is not.
- Emulator battery stats are not real. Say "not measured" for drain; wakeup counts and scheduled jobs are still valid.

## Method count and traces
- Debug AAR vs release AAR have very different dex method counts. Compare release with release.
- A trace taken with the profiler attached is slower than real. Use it to find the cause, not to quote a number.

## Process lessons
- Do not publish "X ms slower" from one run. State N, median and spread.
- If Phase 3 or Phase 4 already reported the same place, attach the measurement there.
- If you could not run a section, write `Not measured`; do not fill the cell from code reading.

## Added from web best practices (2026-12-02)
- **Absolute Play vitals are not an SDK budget.** Do not file "cold start is over 5 s" or "frame over 16 ms" against the SDK. Only the base-vs-head delta counts. The crash/ANR rates (1.09%, 0.47% overall, 8% per phone model) were read on the Android vitals page on 2026-12-03; they can change, so re-open the page before quoting.
- **TTID is not "SDK ready".** A flat `TotalTime` does not prove init is cheap (it runs off main), and a rising `TotalTime` is not always the SDK. Measure "SDK ready" separately before saying "faster" or "slower".
- **A debug build cannot support a MAJOR startup claim.** Without one release/R8 run, cap at MEDIUM and say "debug only".
- **`am trace-ipc` on a stopped process fails** (`Failure while dumping IPC traces ... Timeout`). That is not an SDK finding: start the app first. Binder frames from the framework or the sample (`com.clevertap.demo`) are not SDK frames.
- **`dumpsys activity exit-info` keeps old entries.** Your own `am kill`/force-stop shows as `reason=10 (USER REQUESTED)`. Read timestamps. Only REASON_ANR/CRASH/LOW_MEMORY with `com.clevertap.android.` frames in this scenario count.
- **A WorkManager `SystemJobService` entry for Pushamp is expected,** not a new wake source. A job or wake lock counts only if it is new vs base or is held after the scenario ends.
- **`ps -T` thread count:** `IOExecutor` threads start lazily and stay alive (no core timeout), so a high count after heavy use is expected; compare base vs head.
- **"10 wakeups per hour" is unconfirmed:** do not use it as a threshold.
