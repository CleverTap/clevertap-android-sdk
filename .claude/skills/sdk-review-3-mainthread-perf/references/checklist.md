# Phase 3 checklist: main thread, ANR, performance

## Main-thread and startup
- Anything in `Application.onCreate`/`getDefaultInstance`/`getCoreState`/`CleverTapAPI` constructor not inside a task lambda: prefs read, file/DB open, JSON parse, window size, binder calls. [#883 InstallReferrer, #679 FileResourceProvider ctor, SDK-5947, #666]
- Eager dereference of a lazy `@WorkerThread` object during wiring. [SDK-5947, SDK-4215, SDK-3717]
- Direct Boot: storage access before user unlock when components are `directBootAware`. [SDK-5947]
- Heavy `static {}` / `object` init / `companion` init on the startup path. [SDK-2328 SimpleDateFormat]
- Callback delivered on main (listeners) that then does heavy work or builds an instance. [#1113]
- `synchronized` that main can reach, or held across a factory/constructor. [#784]
- Lifecycle callbacks (`onActivityResumed/Paused`): only enqueue, never compute.
- Class loading cost: reflection `Class.forName` on startup, `VideoLibChecker`-style checks run synchronously.

## Receivers and push (about 10 s limit)
- Parse, render, bitmap download and network inside `onReceive` or FCM service without a bounded executor/future. [#771, #678, #677, SDK-2667]
- Notification rendering with large bitmaps: RemoteViews total bitmap budget; downsample; timeouts on image fetch.
- Work continues after `goAsync()` finished; no `finish()` on the pending result.

## Serial queue
- A call that can block (GAID fetch without timeout, timed reads, `Future.get`) placed on the per-account serial queue delays every event/profile/in-app evaluation. [1137, 1117 DeviceState.read]
- Long chains of sequential timed reads (11 x 500 ms) on the network thread.

## Hot paths
- Per event / per activity / per push: repeated `getSharedPreferences` (cache the instance), JSON re-parse, `SimpleDateFormat` creation, `Regex(...)` creation, string concatenation in loops, `.map{}.filter{}` on big lists.
- DB: open/close per call; query without index; `SELECT *` on events; N+1 queries in loops; no batching; transactions missing around multi-row writes.
- Network: per-event request; missing 50-event batching; removed backoff; retry storms; new endpoint call at launch; payload not compressed/trimmed.
- Prefs: `commit()` (sync disk) anywhere; write on every event/resume/push; read-modify-write of large JSON blobs; config JSON rewritten on every init.
- Memory churn: large temporary arrays/strings (encrypt + Base64 = 3-4x), bitmap decode at full size.

## Background work
- New periodic work (timers, `PeriodicWorkRequest`), wake locks, foreground services, `AlarmManager`: MAJOR unless justified.
- New executor/thread: should reuse `CTExecutors.postAsyncSafelyTask/ioTask`. Per-call or unbounded creation is MAJOR.
- Work that survives when the app is backgrounded for no reason; flush on background is intended (SDK-6343) but must be bounded.

## Measurement recipes
- StrictMode: in the sample `MyApplication.kt` change `setupStrictMode()` (default `false`) to `setupStrictMode(true)` locally, never commit it; watch `StrictMode` tag in logcat; look for DiskRead/DiskWrite/Network violations with SDK stack frames.
- Cold start: `adb shell am start -W -n <pkg>/<activity>` (TotalTime) x5 before/after; compare medians; or a Perfetto trace of `Application.onCreate`.
- DB: `./gradlew :clevertap-core:testDebugUnitTest --tests '*DatabaseAccessBenchmarkTest*' -i` (prints timings; assertions disabled by default).
- Always say what was not measured (post-R8, real devices, low-end hardware).

## Added from web best practices (2026-12-02)
Source labels: [fetched] page was read, [search] only a summary was seen, [known] standard behaviour. Line numbers are from the 9.0.0 era checkout: grep again before quoting.

- **Manifest audit (top 1).** A PR adds a `<provider>`, an `androidx.startup` `<meta-data>`, a `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` receiver or a launch-time `<service>` to any module manifest. How: `git diff <base>...<head> -- '*AndroidManifest.xml'`. MAJOR: every host app pays and cannot opt out. A lazy `FileProvider` that does no work in `onCreate` is MINOR. Evidence: `clevertap-core/src/main/AndroidManifest.xml` has one `CleverTapFileProvider` (not exported), 2 activities (`InAppNotificationActivity`, `CTInboxActivity`) and 3 receivers, no init provider, no boot receiver. Init is explicit (`getDefaultInstance`/`instanceWithConfig`). Protect that. [https://developer.android.com/topic/libraries/app-startup] [fetched]
- **`apply()` at lifecycle edges (top 2).** New `apply()` in `onActivityPaused/Stopped/Destroyed`, `appBackgrounded`, `BroadcastReceiver.onReceive` or a Service callback: MEDIUM (MAJOR if the write is large), because the framework may wait for pending `apply()` writes (`QueuedWork.waitToFinish`) when an Activity stops. Evidence is third-party only, so keep MEDIUM. How: `grep -rn "\.apply()\|writeString\|writeBoolean\|writeInt\|writeLong" <changed files>` then read who calls it. Evidence: `store/preference/CTPreference.kt` `writeString` etc. call `apply()`. [https://dev.to/nek12/i-found-the-1-cause-of-freezes-in-your-app-and-heres-the-proof-59h7] [search]
- **`@WorkerThread` is not proof.** `CTPreference.writeStringImmediate` and `StorageHelper.persistImmediately` do a `commit()` and are only annotated `@WorkerThread`; nothing enforces it. A new caller: read the call chain up to a `postAsyncSafelyTask`/`ioTask` lambda. If it can start on main: MAJOR. How: `grep -rn "persistImmediately\|Immediate(" <changed files>`. [known]
- **`ThreadPoolExecutor` shape (top 3).** New or changed pool: with an unbounded `LinkedBlockingQueue` the pool never grows past `corePoolSize`, so `maximumPoolSize` is ignored, and core threads never time out without `allowCoreThreadTimeOut(true)`. MEDIUM (threads per account multiply in multi-account apps). Evidence: `task/IOExecutor.java` builds `ThreadPoolExecutor(numCores*2, numCores*2, 60s, LinkedBlockingQueue)`; the second constructor is `(4, poolSize, 60s, LinkedBlockingQueue)`, so a `poolSize` above 4 has no effect; no `allowCoreThreadTimeOut` call was found. Threads start lazily, so an idle app does not pay: confirm with `adb shell ps -T` (phase 16 F). [https://docs.oracle.com/javase/8/docs/api/java/util/concurrent/ThreadPoolExecutor.html] [known]
- **Receiver path audit (top 10).** In `CTFirebaseMessagingReceiver.onReceive`: (a) every branch after `goAsync()` must reach `pendingResult.finish()`; today `finishReceiverAndCancelTimer` is called on 5 paths (render ok, expired timer, flush done in `finally`, not render fallback, not from CleverTap): any new branch needs the same; (b) payload-supplied time limit `ctrmt` is read with `Long.parseLong(...)` at line ~125, BEFORE `goAsync()` at ~128: a malformed value throws `NumberFormatException` in an exported receiver. MEDIUM (the manifest permission `com.google.android.c2dm.permission.SEND` restricts the sender to the push service). Ask for `toLongOrNull` and a cap well below the 10 s limit. (c) a raw `new Thread` per push (~line 156): MEDIUM, ask for `CTExecutors`; a short-lived thread under `goAsync` is a tolerated pattern. (d) `addNotificationRenderedListener(key, this)` must have its `removeNotificationRenderedListener(key)` on every exit (done in `finishReceiverAndCancelTimer`). [https://developer.android.com/topic/performance/vitals/anr] [fetched]
- **Other ANR types.** Any `Service`/`JobService`/`startForegroundService` in the diff: `startForeground` must be called within 5 s; `onStartJob`/`onStopJob` must return fast and hand work to an executor. MAJOR if it blocks. This repo has no `JobService` today (checked 9.0.0). `JobService` ANRs may be silent on older targetSdk. [https://developer.android.com/topic/performance/vitals/anr] [fetched]
- **Host callbacks.** A host callback whose return value we wait for must not run under a lock or on the serial queue: MAJOR if it does. Evidence to check: `inapp/InAppController.kt` ~396 `onInAppButtonClick(keyValues)` and ~1337 `listener.beforeShow(kvs)` (return value used). `beforeShow` runs on main by design. Check whether the caller up the stack holds a lock or the serial queue. [known]
- **Hot-path log strings.** String concatenation or `Thread.currentThread().getName()` passed to `Logger`/`logProperly` per event, per task or per resume: MINOR; MEDIUM in a loop over events/rows. Ask for a log-level check first. Evidence: `task/Task.java` `newRunnableForTask` (~235-247) builds `taskName + " Task: " + logTag + " starting on..." + Thread.currentThread().getName()` before each `logProperly`, at least twice per task. Error paths and one-time init logs are fine. [https://developer.android.com/topic/performance/vitals/crash] [fetched]
- **Binder calls: trace, do not only read.** When a PR adds `PackageManager`, `ConnectivityManager`, `WindowManager`, `Display` calls near lifecycle, run `adb shell am trace-ipc start`, the scenario, `adb shell am trace-ipc stop --dump-file /data/local/tmp/ipc.txt`, `adb pull`, and list frames starting with `com.clevertap.android.` on the main thread (MAJOR on the startup path). The tracer only dumps processes that are running: start the app first. Command run on an API 37 emulator: it worked (dump written; a not-running process shows `Failure while dumping IPC traces ... Timeout`). [https://developer.android.com/topic/performance/vitals/render] [fetched]
- **Moving cost is not removing it.** If a PR "fixes" startup by moving init into `Application.onCreate` or a different call site, check that the heavy part really runs off main (the main thread must not block on it later). [https://github.com/firebase/quickstart-android/issues/2754] [search, one anecdote]
- **`Future.get()` without timeout.** MAJOR on main or the serial queue; MEDIUM on a dedicated thread. Evidence to check: `CTXtensions.kt` (~251) `flushFutureResult.get()` is called from the receiver's helper thread; acceptable there only because the `CountDownTimer` finishes the receiver. [known]
- **Idea only (not a gate):** if the SDK ships a baseline profile, new init classes should be added to it. Not verified in the repo. [https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile] [search]
- **`runBlocking` or `join` near the serial queue.** (catalog RC-20) `ContentFetchManager.cancelAllResponseJobs()` joins child jobs and is called from `LoginController.asyncProfileSwitchUser`, which runs on `postAsyncSafelyTask()`. A new join or `runBlocking` reachable from the serial queue is MEDIUM (every event waits). Not a main-thread rule, but the same stall.
