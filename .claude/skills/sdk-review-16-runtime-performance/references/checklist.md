# Phase 16 checklist: runtime measurements

Commands use `<pkg>` = `com.clevertap.demo` (sample app) and `adb` from `<ANDROID_HOME>/platform-tools`.
Every item is either a measurement to run or a thing to look for in its output. Items that need only reading code belong to Phase 3 / Phase 4: cite their ids, do not repeat them.

## 0. Setup
- [ ] `adb devices` shows one device in state `device`. Record `ro.product.model`, `ro.build.version.sdk`, emulator or real (`ro.kernel.qemu`).
- [ ] Same APK type for base and head (sample `localDebug` flavor, built from the project modules). Debug builds are slower than release: say so.
- [ ] Same device state: screen on, unlocked, airplane mode or the same network, battery above 50%, no other heavy app, emulator not busy.
- [ ] Normalise AOT state: `adb shell cmd package compile -m verify -f <pkg>` for both (or the same `-m speed-profile`).
- [ ] Order runs base, head, base, head. First run after an install is always slower: it is the warm-up run.
- [ ] Sample app setup: `MyApplication.onCreate` calls `setupStrictMode()` with the default `false`; enable only in the perf clone.

## A. Cold start (SDK init)
- [ ] `scripts/startup_bench.sh -p <pkg> -a .HomeScreenActivity -n 10 -u 1 -o base.csv -l base`, then head, then `--compare`.
- [ ] Output has `LaunchState: COLD` for every kept run. A `WARM`/`HOT` run is dropped by the script.
- [ ] Report median, min, max, stdev. Verdict only when the delta is larger than 2x stdev and repeated.
- [ ] `WaitTime` is `TotalTime` plus the time to start the process; use it as a cross-check, not as the headline.
- [ ] Where does init run? On main: `Application.onCreate` -> `CleverTapAPI.getDefaultInstance`/`instanceWithConfig` -> `CleverTapFactory.getCoreState`. Cost shows up in `TotalTime`. Off main (CTExecutors tasks): cost shows up in CPU and in the serial queue latency, not in `TotalTime` (RC `RC-16`, `AN-09`).
- [ ] New work in `CleverTapFactory.getCoreState` or in the `CleverTapAPI` constructor outside a task lambda: also named in Phase 3 (RC `AN-02`, `AN-03`, `AN-08`). Attach the number.
- [ ] Direct-boot or Instant App paths (`instantapp` module) are not measured by the sample: Not verified.

## B. StrictMode (`scripts/strictmode_logcat_filter.py`)
- [ ] Capture: `adb logcat -c`, scenario, `adb logcat -d -v threadtime > x.log`. Use `-v threadtime` (the script needs pid and tid to know the main thread).
- [ ] Scenario covers: cold start, `pushEvent` x20, `pushProfile`, inbox open (`CTInboxActivity`), one in-app (fragment and HTML/WebView types, RC `JO-2`), a push received (`CTPushNotificationReceiver`), app to background (flush) and back.
- [ ] Types to read: `DiskReadViolation`/`DiskWriteViolation` (prefs, DB, files), `NetworkViolation`, `CustomViolation` (slow call), `LeakedClosableViolation` and `LeakedSqlLiteObjectViolation` (a cursor/DB not closed, RC `RC-01` symptom), `InstanceCountViolation` (instance limit; add a `CleverTapAPI` limit of 1 in the perf clone), `UnbufferedIoViolation`, `ImplicitDirectBootViolation`, `UntaggedSocketViolation`.
- [ ] A `LeakedSqlLiteObject` with a `DBAdapter`/`DatabaseHelper` frame means two DB handles: look for a duplicate `CleverTapAPI` (RC `RC-01`, SUC-137395).
- [ ] The first `SharedPreferences` read of a file is a `DiskReadViolation` by design of Android. It still counts when it is new on main; it is not a false alarm unless base has it too.
- [ ] Compare with `--base`: only NEW signatures (type + top SDK frame) are findings. Pre-existing ones are `PRE-EXISTING`.
- [ ] Exit code 2 from the script = StrictMode not enabled or log cleared: write "Not measured".

## C. Memory
- [ ] `adb shell dumpsys meminfo <pkg>`: take `TOTAL PSS` (also `TOTAL RSS`), `Native Heap`, `Dalvik Heap`; objects `Activities:`, `Views:`, `AppContexts:`, `WebViews:`.
- [ ] Four snapshots: after cold start, after 10 s idle, after 1000 events, after background + `am send-trim-memory <pkg> RUNNING_CRITICAL`.
- [ ] After the trim, in-app image/GIF memory should drop. There is no `onTrimMemory` hook in the SDK today (RC `JO-7`, SDK-6374): PSS that stays high after trim is the known gap, mark `PRE-EXISTING` if base is the same.
- [ ] Inbox cycle x3 (open `CTInboxActivity`, scroll, rotate twice, Back): `Activities:` back to baseline after GC. Growth by 1 per cycle = leak (MAJOR). Look at `CTInboxListViewFragment`, `CTInboxTabAdapter`, view holders (`CTInboxBaseMessageViewHolder`) holding the Activity.
- [ ] In-app cycle x3 for each type: fragment-based (`CTInAppBaseFullFragment` family, `InAppNotificationActivity`), half-interstitial, cover, HTML (`WebViews:` must return to 0), push primer. Rotation during display too (RC `LC-05`, `LC-06`, `LC-11`).
- [ ] Video: inbox video row and PIP in-app. After dismiss/scroll away, `Media3Handle.release()` (inbox and inapps variants) must run. In heap: no `ExoPlayer`/`MediaPlayer` instance; `dumpsys media.player` or `dumpsys audio` shows no stale player or audio focus.
- [ ] Carousel push (`CTCarouselViewPagerAdapter` for inbox; carousel push template): expand, collapse, dismiss; RemoteViews size limit (RC `LC-13`) shows as a dropped notification, not as memory.
- [ ] Instance retention: with LeakCanary or `am dumpheap`: more than one `CleverTapAPI` per account id; `CleverTapAPI` or `CoreState` holding an `Activity`/`Context` that is not the application context (RC `LC-08`, `LC-12`).
- [ ] `CleverTapInstanceStore` (static map of instances): size equals the number of accounts, not growing on each `onUserLogin`.
- [ ] Large payload: 100 KB event/profile and a large in-app JSON (RC `PS-08`, `LC-02`): no OOM, no step in PSS that never comes back.
- [ ] Events x1000, x2000: compare PSS. Flat after a step = cache. Linear growth = unbounded queue/list/cache.

## D. Jank (`dumpsys gfxinfo`)
- [ ] Reset, interact, read: `adb shell dumpsys gfxinfo <pkg> reset`, then `adb shell dumpsys gfxinfo <pkg>`. Lines to read: `Total frames rendered`, `Janky frames`, `50th/90th/95th/99th percentile`.
- [ ] Per-frame awk (frame time in ms from `framestats`; skips frames with flags set):
  `adb shell dumpsys gfxinfo <pkg> framestats | awk -F, '/---PROFILEDATA---/{p=!p;next} p&&$1=="Flags"{for(i=1;i<=NF;i++){if($i=="IntendedVsync")a=i;if($i=="FrameCompleted")b=i;if($i=="Flags")f=i};next} p&&$f==0&&NF>b{d=($b-$a)/1e6;n++;s+=d;if(d>16.7)j++;if(d>700)z++;if(d>m)m=d} END{printf "frames=%d janky=%d frozen=%d max=%.1f avg=%.1f\n",n,j,z,m,s/(n?n:1)}'`
- [ ] Scenarios: inbox list scroll with images and video rows; open inbox from cold; in-app show and dismiss (image decode must be off main, bitmap downsampled); carousel push expand/collapse; notification shade pull-down with a custom-layout push (RemoteViews inflate cost).
- [ ] Use the identical gesture (`adb shell input swipe 500 1500 500 500 200`) and the same item count for base and head.
- [ ] A new janky share in the first scroll after the screen opens usually means decode/layout on main. Name the screen and the view type.
- [ ] Emulator frame times are not representative (software rendering, host load). Write "indicative" and compare base vs head on the same emulator.

## E. Battery and wakeups
- [ ] `adb shell dumpsys jobscheduler | grep <pkg>`: lists scheduled jobs. Look for any legacy job (the old `CTBackgroundJobService` was removed from the repo in #588; `PushProviders.stopJobScheduler` cancels an old persisted job, RC `JD-1`) and any WorkManager `SystemJobService` entries.
- [ ] `adb shell dumpsys alarm | grep <pkg>`: the SDK should schedule none. Any new alarm is MAJOR unless justified.
- [ ] `PushProviders` schedules the Pushamp `PeriodicWorkRequest` (`CTPushAmpWorker`, unique work name = account id, network CONNECTED, battery-not-low, ping frequency in minutes plus a flex interval). `CTWorkManager` and `CTFlushPushImpressionsWork` handle flush of push impressions. A changed interval, constraint or work name changes the wakeups: compare the period shown by `jobscheduler` for base and head. A second periodic request for the same account (a new unique name) doubles the wakeups.
- [ ] `adb shell dumpsys batterystats <pkg>`: wake locks (any SDK wake lock is new), `Foreground activities`, job counts and network bytes. Reset first with `dumpsys batterystats --reset` (clears everything on the device).
- [ ] Flush: events batch at 50 (`NetworkManager` `BATCH_SIZE = 50`); flush on app background is intended (SDK-6343, RC `AD-09`). Count requests in the scenario: 1 per batch plus 1 on background. A request per event, a retry storm, or a flush loop is MAJOR (RC `AN-09`).
- [ ] Background for 5 minutes after the scenario: no further network, no job runs, no wakelock. `adb shell dumpsys netstats` or a proxy shows bytes sent by uid.
- [ ] `ProcessLifecycleOwner` observer (`AppBackgroundObserver`): one callback per background/foreground, no timers left running.
- [ ] Foreground services (`adb shell dumpsys activity services <pkg>`): none from the SDK in a normal run (Live Updates / progress style notifications are not services).

## F. Method count and class loading at init
- [ ] Dex methods/classes: `skills/sdk-review-8-size-deps/scripts/size_delta.sh <base.aar> <head.aar>` (needs `ANDROID_HOME`). Judging the size is Phase 8; here only note if method count jumps (more classes to load).
- [ ] Trace the init: `adb shell am start --start-profiler /data/local/tmp/init.trace --sampling 1000 -n <pkg>/.HomeScreenActivity`, then `adb shell am profile stop <pkg>`, `adb pull /data/local/tmp/init.trace`. Open in Android Studio profiler. Or Perfetto: `adb shell perfetto -o /data/misc/perfetto-traces/t.pftrace -t 15s sched am wm dalvik view`.
- [ ] In the trace look for, on the main thread: `CleverTapFactory.getCoreState`, `DeviceInfo`, `CTPreferenceCache`, `Class.forName` (for example `VideoLibChecker` checks for Media3/ExoPlayer classes; must be cheap or off main), `SharedPreferencesImpl.awaitLoadedLocked`, `SQLiteOpenHelper.getWritableDatabase`.
- [ ] `Debug.startMethodTracing("init")` / `Debug.stopMethodTracing()` around the SDK init call in the perf clone is the simplest way to see only the SDK part. `Debug.getRuntimeStat("art.gc.gc-count")` before and after shows GC pressure.
- [ ] Heavy static/`object` initialisers: RC `AN-04` (`SimpleDateFormat` in `Constants`). A new `object`/`companion` that builds big structures at load shows as time in `<clinit>`.
- [ ] Number of threads after init: `adb shell ps -T -p $(adb shell pidof <pkg>) | wc -l`. New threads outside `CTExecutors` (serial queue + lazy 2*cores IO pool per account) are MEDIUM (Phase 3).

## G. Reporting
- [ ] Table filled with measured numbers or `Not measured`.
- [ ] Each finding cites the raw output lines and the command.
- [ ] Each duplicate with Phase 3 / Phase 4 is merged via `Already raised by`, not re-opened.
- [ ] Not verified lists: real low-end device, release/R8 build, hybrid apps, long idle battery run, direct boot, multi-account init.

## Added from web best practices (2026-12-02)
Labels: [fetched] page read, [search] search summary only, [known] standard behaviour. Commands marked "run" were tried on an API 37 emulator; "not run" were not.

### A2. "SDK ready" (TTFD) next to TTID
- [ ] `TotalTime` and `Displayed` are TTID: time to first frame. `reportFullyDrawn` is TTFD. SDK init runs mostly off main (`postAsyncSafelyTask`), so TTID may not move. [https://developer.android.com/topic/performance/issues/launch-time] [fetched]
- [ ] Measure "SDK ready" in the perf clone: log a marker at `Application.onCreate` start and in the callback that says the instance is usable; take the difference from `adb logcat -v threadtime`. Or `Trace.beginAsyncSection("sdk-ready", 0)` around init and read it in Perfetto. Not run.
- [ ] Verdict: MEDIUM only with a base vs head number over 2x stdev; otherwise QUESTION.

### A3. Release-like run
- [ ] Before any MAJOR startup claim: one base/head pair on a non-debuggable, R8 build of the sample (the sample has a `release` build type with R8 on, for example `./gradlew :sample:assembleLocalRelease`; it has no signing config, so sign it or use the `signed` build type, which needs the `com.clevertap.signing.*` values in an untracked `local.properties`). Without it: "debug only", cap MEDIUM. Not run.
- [ ] Compile mode: `adb shell cmd package compile -m speed-profile -f <pkg>` for both, or `-m verify` for both (run: the command form is the same as the existing step).
- [ ] Between batches let the device cool 30 s, keep the screen on, same network. 10+ cold runs, median and stdev.

### F2. Binder calls on main: `am trace-ipc` (run)
- [ ] Start the app first (the tracer only dumps running processes; a stopped process printed `Failure while dumping IPC traces ... Timeout`).
- [ ] `adb shell am trace-ipc start`, run the scenario (cold start, inbox open, in-app show, push receive), then `adb shell am trace-ipc stop --dump-file /data/local/tmp/ipc.txt`, then `adb pull /data/local/tmp/ipc.txt`.
- [ ] Read: any stack with `com.clevertap.android.` on the main thread is a Phase 3 finding (MAJOR on the startup path). Attach the stack lines as the number. [https://developer.android.com/topic/performance/vitals/render] [fetched]

### G0. Exit reasons after each scenario (run)
- [ ] `adb shell dumpsys activity exit-info <pkg>`. REASON_ANR or REASON_CRASH with `com.clevertap.android.` frames = MAJOR. REASON_LOW_MEMORY after the scenario = look at Section C.
- [ ] Your own `am kill` or force-stop shows as `reason=10 (USER REQUESTED)`: ignore it. Older entries from earlier runs stay in the list: read the timestamp. [https://developer.android.com/topic/performance/vitals/anr] [fetched: `ApplicationExitInfo`; the command is [known] and was run]

### Absolute vitals: how to read the device against them
Context only. The regression thresholds in `SKILL.md` stay the SDK budget.
- [ ] Startup: `adb shell am start -S -W -n <pkg>/<activity>` x10, `TotalTime`; warm = HOME then `am start -W` (`LaunchState: WARM`); hot = process and Activity alive (`LaunchState: HOT`). Compare with 5 s / 2 s / 1.5 s only to say how small the SDK share is. [fetched]
- [ ] Frames: `dumpsys gfxinfo <pkg> framestats`; any frame over 700 ms is frozen (MAJOR). Refresh rate matters: slow-frame line is 16 ms at 60 Hz, about 11 ms at 90 Hz, about 8 ms at 120 Hz (`adb shell dumpsys display | grep -i refreshRate`). [fetched]
- [ ] Wake locks: `adb shell dumpsys batterystats --reset`, scenario, 5 min in background, `adb shell dumpsys batterystats <pkg>` and `adb shell dumpsys power | grep -i "wake lock"`. The SDK holds none today (`clevertap-core/src/main` has no `WakeLock`/`AlarmManager` use). A wake lock still held after the scenario ends is MAJOR (stuck lock: about 1 h in background [search]). Expected: WorkManager `SystemJobService` entries for Pushamp.
- [ ] Wakeup alarms: `adb shell dumpsys alarm | grep <pkg>`; any `*_WAKEUP` alarm from the SDK = MAJOR. The "10 wakeups per hour" number was not confirmed: do not quote it. [https://developer.android.com/topic/performance/vitals/wakeup] [fetched definition]
- [ ] Crash/ANR rates (1.09% / 0.47% overall, [fetched] 2026-12-03) are not measurable per PR.

### Thread and pool footprint
- [ ] After init: `adb shell ps -T -p $(adb shell pidof <pkg>) | wc -l` (not run). Expected from the SDK: one serial queue thread plus up to `2*cores` IO threads per account (`task/IOExecutor.java`), started lazily. A new pool or a new raw `Thread` per event is a Phase 3 MEDIUM.

### Hot-path logging cost
- [ ] Compare `Debug.getRuntimeStat("art.gc.gc-count")` before and after 1000 events (perf clone). A jump from string building in `Task.newRunnableForTask` is MINOR.

### Optional: Macrobenchmark
- [ ] A `macrobenchmark` module in the sample with `StartupTimingMetric` and `FrameTimingMetric`, `CompilationMode.None()` vs `Partial()`, 10 iterations, JSON out for CI. Idea only; the shell script stays the default. [https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile] [search]

### Job queue growth (catalog RC-20)
- [ ] After 1000 calls of `FileCleanupStrategyCoroutine.clearFileAssets` (fake provider) the internal job queue should be empty; on the current code it grows by one per call. A heap dump or a unit test shows it. MINOR to MEDIUM, PRE-EXISTING unless the diff adds a new per-call `CoroutineScope`.
