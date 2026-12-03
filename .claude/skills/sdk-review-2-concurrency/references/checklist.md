# Phase 2 checklist: race conditions

## Patterns (R1-R14), each with the real incident
**R1 Check-then-create (duplicate singleton).** `get(); if null { create(); put() }` without one lock. First init from FCM/WorkManager/coroutine while a main-thread listener re-enters.
 Bad: `instances[id] ?: CleverTapAPI(...).also { instances[id] = it }`  Good: one atomic `getOrCreate` (ConcurrentHashMap fast path + `synchronized` create). [#1113, SUC-137395, SDK-6254]
 Residual to check: the factory runs inside the lock; a main-thread re-entry of the same account blocks until the build ends: does the build wait on main?
**R2 Check-then-act on a lazy default + public setter.** Getter installs a default if null while a setter can replace it: both under one lock. [SDK-5848]
**R3 Non-atomic read-modify-write.** `get -> +1 -> put` on SharedPreferences/counter from two contexts: lost increments are permanent. `apply()` is async: a reader on another thread may see old data. [1106 TriggerManager, SDK-1970]
**R4 Iteration while mutating.** `for (x in list)` on a plain ArrayList/HashMap written elsewhere: CME or IOOBE. Fix: `synchronized` for both iteration and mutation, or `CopyOnWriteArrayList`/concurrent map, or iterate a snapshot. [SDK-5016, SDK-4027, SDK-5631, #132]
**R5 Unsafe publication.** Object stored in a shared field before fully built; non-final fields read on another thread; double-checked locking without `@Volatile`. [HMS registerSdkVersion race, ControllerManager.ctFeatureFlagsController]
**R6 Compound ops on concurrent collections.** `containsKey` then `put`, `size` then act, `get` then `put`: use `computeIfAbsent`/`putIfAbsent`/`merge`. `ConcurrentHashMap` rejects null keys/values (behaviour change for callers passing null). `replaceAll` as `clear()+putAll()` lets readers see empty.
**R7 Persist-before-work.** `lastReset = today` saved before the reset runs; if it throws the period is skipped. Do the work, then persist. Also: queue/dedupe state saved before the network call succeeded. [1106 NdFCManager, SDK-3510]
**R8 Overwrite good with null/partial.** A refresh that times out returns null and is assigned over the last good value. [1117 refreshPushStatus]
**R9 Lock misuse.** Lock held while calling a callback, doing IO, or building an object (deadlock/ANR if the callee needs the same lock or the main thread); two locks taken in different orders; `synchronized(this)` on a public object others also lock; `synchronized` on a path main can reach. [#784]
**R10 Serial-queue assumptions.** Code assumes "runs on the serial queue" but is also reachable from IO/main; `future.get()` or a blocking call on the serial queue waiting for a task queued behind it (self-deadlock); ordering assumptions between `postAsyncSafely` and `ioTask` tasks (no ordering across executors). A blocking call on the serial queue delays every event. [1137 GAID]
**R11 Coroutine shared state.** Variables captured by several `launch` blocks; `Mutex` vs `synchronized` mixing; state mutated in `finally` during cancellation (cancel's `finally` fired a visible side effect before reset, SDK-6162); `limitedParallelism` and `Dispatchers.IO` are not single-threaded.
**R12 Visibility.** Flag written on one thread, read in a loop on another without `@Volatile`/atomic; `lazy(NONE)`; reading a `var` twice (check then use) instead of capturing a local. [SDK-5528, #864]
**R13 Per-account vs process-global.** New static/companion state in a multi-instance SDK: two accounts share it. [customSdkVersions, CoreMetaData statics]
**R14 Task lifetime.** Callback after Activity/instance torn down; task posted from `onDestroy`; `Task` catching only `Exception` so an `Error` kills the thread (SDK-6258); future result ignored; cancellation not honoured.

## S. Safe patterns (do not flag)
- All access confined to the per-account serial queue (verify every caller, not just the main one).
- `@Synchronized`/`synchronized` on a common lock for BOTH read and write; `DBManager.loadDBAdapter` is `@Synchronized`.
- Immutable snapshots replaced atomically via a `@Volatile`/`AtomicReference` field.
- A write-once field set before the object is published (final or set in the constructor).
- `ConcurrentHashMap.getOrPut`-style single-call atomic ops (note `getOrPut` on a CHM in Kotlin is NOT atomic: it is `get` then `put`; use `computeIfAbsent`).

## T. Test sketches
```kotlin
@Test fun `concurrent first init creates exactly one instance`() {
    val n = 8; val start = CountDownLatch(1); val done = CountDownLatch(n)
    val results = Collections.synchronizedList(mutableListOf<Any>())
    repeat(n) { thread { start.await(); results += store.getOrCreate(id) { create() }; done.countDown() } }
    start.countDown(); assertTrue(done.await(5, TimeUnit.SECONDS))
    assertEquals(1, results.toSet().size); assertEquals(1, createdCount.get())
}
```
For RMW: N threads call `increment()` M times, assert `N*M`. For CME: one thread iterates while another adds in a loop for 1s; assert no exception.
Run the test 100+ times (`repeat`) because races are probabilistic; say how many runs it took to fail before the fix.

## Where to look in this SDK
`CleverTapAPI.instanceWithConfig/getInstances`, `CleverTapInstanceStore`, `CleverTapFactory.getCoreState`, `ControllerManager`, `CallbackManager` (listener lists), `PushProviders`,
`NdEvaluationManager`/`NdFCManager`/`TriggerManager`, `InAppController` (`currentlyDisplayingInApp`, `pendingNotifications`), `StoreRegistryInAppQueue`, `DeviceInfo`/`DeviceState`,
`CoreMetaData`, `ContentFetchManager`, `FilePreloaderCoroutine`, `Task`/`CTExecutors`, `ProfileStateTraverser` (documented NOT thread-safe: check every caller),
`CTExecutors.postAsyncSafelyTask` (plain `HashMap`, W2-2), `Task` (half-synchronized, W2-1), `PostAsyncSafelyExecutor`/`LocalDataStore` thread-id fields (W2-3), `IOExecutor` (pool config, W2-12), `ContentFetchManager.cancelAllResponseJobs` (`runBlocking`, W2-5).

## Added from web best practices (2026-12-02)
"Check whether" means not yet confirmed in the code; confirm before you report. Paths are under `clevertap-core/src/main/java/com/clevertap/android/sdk/`. Pre-existing items are `PRE-EXISTING`, never above MEDIUM.

**W2-1 Half-synchronized class.** [https://errorprone.info/bugpattern/GuardedBy] [https://dan-chow.github.io/notes/Java_Concurrency_in_Practice/Ch10_Avoiding_Liveness_Hazards.html]
 For a changed class, list the fields touched inside `synchronized`/`@Synchronized` and the fields of the same class touched outside it. A field in both lists is a candidate. MEDIUM if a second thread can reach the unlocked method; MINOR if the object is used on one thread by convention. Put "half-synchronized" in the title.
 Evidence (confirmed): `task/Task.java`: `successExecutables` and `failureExecutables` are plain `ArrayList`s (lines 32, 36). Only `addOnFailureListener(Executor, ...)` is `synchronized` (line 57). `addOnSuccessListener` (line 84), both `remove*` methods and the loops in `onSuccess`/`onFailure` (line 207) take no lock. `taskState` (line 38) is not `volatile`. Tasks are mostly built and executed on one thread, so likely MINOR/PRE-EXISTING; check whether any caller adds or removes a listener after `execute` from another thread.
**W2-2 Check-then-put on a plain `HashMap` in executor or registry code.** [https://kotlinlang.org/api/latest/jvm/stdlib/kotlin.collections/java.util.concurrent.-concurrent-map/get-or-put.html]
 Grep every `get(...)` then `put(...)` on a non-concurrent map in `src/main`; for each, name the threads. Fix sketch: `ConcurrentHashMap.computeIfAbsent`. Remember `ConcurrentMap.getOrPut` in Kotlin can run the default function twice, so it is not a fix.
 Evidence (confirmed): `task/CTExecutors.java` `postAsyncSafelyTask(String featureTag)` lines 96-100 on `HashMap` field line 31, no lock. Two racing first calls for one tag can create two single-thread executors and break the one-queue ordering. MEDIUM; MAJOR only with a shown two-executor case. Check whether two threads make the first call for one tag (the default tag is the account id, first call is usually in construction). Test: 8 threads call `postAsyncSafelyTask("x")`, assert one executor.
**W2-3 Thread-identity fields.** [https://developer.android.com/topic/performance/threads]
 A field compared with `Thread.currentThread().getId()` must be `volatile`, or compare a `Thread` reference or use `ThreadLocal`, because ids can be reused after a thread dies. A `static` one in a per-account class is a multi-instance bug (R13). Missing `volatile` = MINOR; static plus a PR that adds a second account path = MEDIUM. You need a trace showing a wrong inline run to go higher.
 Evidence (confirmed): `task/PostAsyncSafelyExecutor.java` line 21 `private long EXECUTOR_THREAD_ID` (instance, non-volatile; written lines 47 and 115, read lines 40 and 104). `LocalDataStore.java` line 50 `private static long EXECUTOR_THREAD_ID` (process-global; read line 638, written line 646). `geofence/CTGeofenceTaskManager.java` line 19 has the same instance pattern.
 Related (confirmed code): in `PostAsyncSafelyExecutor.submit(Callable)` the inline path calls `task.call()` and returns a `null` `Future`. `Task.submitAndGetResult` does `executor.submit(callable)` then `.get(...)` inside `catch (Exception)`, so a caller already on the executor thread gets a logged failure instead of a result. Check whether any caller of `submitAndGetResult` can run on the serial queue.
**W2-4 Uncaught exceptions in long-lived `launch` scopes.** [https://kotlinlang.org/docs/exception-handling.html] [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 A root `launch` whose body can throw, with no `try/catch` and no `CoroutineExceptionHandler`, sends the exception to the thread's uncaught handler; on Android that can crash the host. MAJOR if the exception is reachable from server or IO data. MEDIUM if the body catches only `Exception` and an `Error` can pass. Nothing to report if the whole body is inside `try { } catch (Throwable)`. A `CoroutineExceptionHandler` only works on a root coroutine; `SupervisorJob` children handle their own exceptions.
 Check whether, for each stored scope (`NetworkScope`, `FilePreloaderCoroutine`, `FileCleanupStrategyCoroutine`, `ContentFetchManager`). Already safe (confirmed): `inapp/AppLaunchInAppArbitrator.kt` lines 66-68 and `network/ContentFetchManager.kt` lines 68-84.
 Executor wrappers: `task/Task.java` `newRunnableForTask` catches `Exception` only (line 245). An `Error` (`OutOfMemoryError`, `NoClassDefFoundError`, `StackOverflowError`) skips `onFailure`, and `taskState` stays `RUNNING`. MEDIUM. Fix: catch `Throwable`, log it, call `onFailure`.
**W2-5 Blocking calls need a named caller thread and a named awaited thread.** [https://developer.android.com/topic/performance/threads] [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 For every new `runBlocking`, `Future.get(...)`, `submitAndGetResult`, `join()`: name who calls and what is awaited. Main = MAJOR. Serial queue where the awaited work needs the serial queue = MAJOR (self-deadlock). IO pool with a bounded timeout = MEDIUM or MINOR. `@WorkerThread` plus children on `Dispatchers.IO` is acceptable.
 Evidence (confirmed): `network/ContentFetchManager.kt` `cancelAllResponseJobs()` lines 177-185 does `runBlocking { parentJob.children.forEach { it.join() } }`. It is called from `login/LoginController.java` line 139 inside `asyncProfileSwitchUser`, whose task is `postAsyncSafelyTask()` (the serial queue). The joined children run on `dispatchers.io()`; check whether any of them needs the serial queue (then it deadlocks) and how long a slow request stalls every event. `inapp/InAppController.kt` `cancelAllScheduledInApps()` (line 1635, `@WorkerThread`) also uses `runBlocking`: check its caller thread.
**W2-6 Do not expose internal locks.** [https://source.android.com/docs/setup/contribute/api-guidelines] [https://dev.to/kylec32/effective-java-document-thread-safety-3l31]
 `public synchronized` method or `synchronized(this)` on a class that is public API or handed to app or wrapper code = MEDIUM (the host can lock it). Use a private lock object. Exempt: `internal` or `@RestrictTo` classes never returned to the app.
 Evidence (confirmed): `task/Task.java` line 57 `public synchronized` locks the `Task` object that callers hold. `CleverTapInstanceStore` (`internal object`) is exempt.
**W2-7 Open calls: snapshot then call.** [https://dan-chow.github.io/notes/Java_Concurrency_in_Practice/Ch10_Avoiding_Liveness_Hazards.html]
 Never call a listener or callback while holding a lock. Recipe: copy the listener list under the lock, release, then call. Calling a known SDK-internal non-blocking method under a lock is fine. Keep with R9.
**W2-8 Thread-safety documentation on new shared classes.** [https://dev.to/kylec32/effective-java-document-thread-safety-3l31] [https://errorprone.info/api/latest/com/google/errorprone/annotations/ThreadSafe.html]
 A new class with mutable state, reachable from more than one context in your thread map, must say its level in KDoc/Javadoc: immutable, thread-safe, confined to the serial queue, or not thread-safe (caller holds lock X). MINOR. If the doc says "thread-safe" but a field is plain, raise the field as MEDIUM and note the contradiction. `@GuardedBy("lock")` is useful documentation: suggest it, do not demand it (the build has no Error Prone; the repo has 0 `@GuardedBy`, 0 `@ThreadSafe`).
 Evidence: only a few classes document it (`CleverTapAPI` display-unit cache doc says "Implementations must be thread-safe"; `ProfileStateTraverser` says NOT thread-safe). `CTExecutors`, `Task`, `IOExecutor`, `PostAsyncSafelyExecutor`, `LocalDataStore` have no statement: check whether that is still true.
**W2-9 Field used under a lock in one place and bare in another.** [https://errorprone.info/bugpattern/GuardedBy]
 Read the WHOLE class, not just the hunk. Writer involved = MAJOR; read only = MEDIUM. Not a finding if all access is on one thread.
**W2-10 Thread annotations versus real caller, one hop up.** [https://developer.android.com/studio/write/annotations]
 For each changed `@WorkerThread`/`@MainThread`/`@AnyThread` method, open its callers one level up in your thread map. A `@WorkerThread` method called from `MAIN_EXECUTOR` or a receiver = MEDIUM. Lint `WrongThread` is only a warning here (`abortOnError false`).
**W2-11 Callback thread of new public listener APIs.** [https://source.android.com/docs/setup/contribute/api-guidelines]
 A new public callback with no statement of its thread = MINOR. If it runs on the serial queue or an IO thread and the doc or sample implies UI use = MEDIUM. Do not demand an `Executor` parameter on existing API (compat); ask for the documented thread.
 Evidence (confirmed): `task/CTExecutors.java` line 25 `DEFAULT_CALLBACK_EXECUTOR = MAIN_EXECUTOR`, so `Task` listeners without an executor run on main; `Task.addOnSuccessListener(Executor, listener)` lets the caller choose.
**W2-12 Pool hygiene.** [https://developer.android.com/topic/performance/threads]
 New `ThreadPoolExecutor`, `Executors.new*` or `Thread(...)` without a `ThreadFactory` that sets a name (`CT-...`) and a background priority = MINOR (hygiene, helps ANR and Perfetto traces). Pool with `corePoolSize != maximumPoolSize` and an unbounded queue = MEDIUM: max is dead config because threads above core are only added when the queue is full. Unbounded queue fed by app events with no backpressure = MEDIUM.
 Evidence (confirmed): `task/IOExecutor.java` default ctor `ThreadPoolExecutor(2*cores, 2*cores, ..., LinkedBlockingQueue)`, no `ThreadFactory`; second ctor `ThreadPoolExecutor(4, poolSize, ..., LinkedBlockingQueue)` (lines 24-30), so `poolSize` is ignored. `PostAsyncSafelyExecutor.java` line 28 `Executors.newSingleThreadExecutor()` default factory. `setThreadPriority` / `THREAD_PRIORITY` has no hit in `src/main`. `CTExecutors.java` line 40 `new IOExecutor(ioPoolSize)`: check who calls that `CTExecutors(int)` constructor before reporting.
**W2-13 Activity or View captured in threaded work.** [https://developer.android.com/topic/performance/threads]
 A non-static inner class, anonymous `Runnable` or lambda inside an Activity, Fragment or View passed to `ioTask().execute` = MEDIUM. `WeakReference` capture is fine. Keep with R14 and F-CONTEXT-LEAK.
**W2-14 Mixing the two async stacks.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 New code that uses both `postAsyncSafelyTask` and a coroutine for the same state must name the ordering contract (there is no ordering across the serial queue and `Dispatchers.IO`). MEDIUM if the contract is implicit. `limitedParallelism` is for parallelism limits, not mutual exclusion.
**W2-15 Hosts cannot supply an executor.** [https://developer.android.com/topic/libraries/architecture/workmanager/advanced/worker]
 Not a PR finding. Team idea only (WorkManager lets the host set the executor). Do not report.
**W2-16 Mechanical helper.** `scripts/risky_diff_scan.sh` now also flags `getOrPut(`, `lazy(NONE)`, hard-coded `Dispatchers.`, `runCatching`, `ThreadPoolExecutor(`, `public synchronized`, thread-id compares, and `var` jobs/scopes. Hits are hypotheses only.
**W2-17 Thread-id compare as a "same thread" test.** (catalog RC-19)
 `Thread.currentThread().id == <field>` with a plain (non-volatile) field, or a static/companion field in a per-account class, can run work inline on the wrong thread. Documented in `PostAsyncSafelyExecutor`, `LocalDataStore` (static), `CTGeofenceTaskManager`; behaviour kept by the Kotlin migration (open). New code: MEDIUM; existing code the diff only moves: PRE-EXISTING. Fix pattern: volatile `Thread` reference or `ThreadLocal`.
**W2-18 `synchronized(this)` inside an anonymous object or lambda.** (catalog KM-11)
 `this` is the per-call Callable, so the lock protects nothing (feature flags, product config). Lock the outer object or a lock field. A port that copies `synchronized(this)` into `object : Callable` is the same bug.
**W2-19 Check-then-put on a plain map, including Kotlin `getOrPut`.** (catalog RC-17, RC-18, KM-13)
 `getOrPut`/`computeIfAbsent`-less create-and-put on a `HashMap` (`CTExecutors.postAsyncSafelyTasks`), plain `ArrayList` listener lists in `Task`, or a getter that returns the live list that a lock protects (`ValidationResultStack.pendingValidationResults`). Use `ConcurrentHashMap.computeIfAbsent`, one lock, or return a copy made under the lock.
**W2-20 Scope owner and blocking join.** (catalog RC-20)
 A `CoroutineScope(...)` built per call, a job collection that is never pruned, a non-volatile replaceable `var scope`, or `runBlocking`/`join` reachable from `postAsyncSafelyTask` (stalls every event on the serial queue). One stored scope with `SupervisorJob`; prune with `invokeOnCompletion`.
**W2-21 Repeated reads of a mutable id.** (catalog KM-12)
 Two reads of `deviceInfo.deviceID` (or another late-set value) in one method can return different values. Read once into a local and null-check it.
