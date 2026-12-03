# Phase 2 (concurrency) false positives and over-claims already seen

Check these before reporting. Source: past reviews, where each was refuted or narrowed after reading the code. Read the real file again; this list is a prompt to be careful, not an excuse to skip. No interleaving, no finding.

## Refuted (do not report)
- "Race creating DBAdapter": `DBManager.loadDBAdapter` is `@Synchronized`.
- "Concurrent mutation of `_jsonDescription`": only writer runs on a freshly created instance.
- "`initDeviceID` can return null": every branch returns non-null.
- "CME in `setNotificationHandler` loop": any missed instance registers itself in `instanceWithConfig`.
- "Break in push-templates / missing Signed Call versions": same on released 8.6.0 or already baselined. Not a regression.
- A claim from an AI ticket suggestion or a teammate ("close DB in finally", "prefs persist so kill needs no handling") is a hypothesis; several were wrong.

## Looks unsafe, is fine here (phase 2)
- `CleverTapInstanceStore` uses `synchronized(this)` on an `internal object`: apps cannot lock it, so the "do not expose internal locks" rule does not apply. `getOrCreate` (ConcurrentHashMap fast path plus `synchronized` create) is the correct double-checked shape.
- Everything confined to the per-account serial queue (`postAsyncSafelyTask()`): verify EVERY caller, not just the main one, then drop.
- `AppLaunchInAppArbitrator` scope has no `CoroutineExceptionHandler`, but the lifecycle body is wrapped in `catch (c: CancellationException) { throw c }` then `catch (t: Throwable)` (lines 66-68), so an uncaught exception does not reach the host. Do not report "no handler" for it.
- `ContentFetchManager.handleContentFetch` catches `CancellationException` first, then `Exception`, and guards the completion callback with `catch (t: Throwable)` in `finally`. Correct.
- `FilePreloaderCoroutine` installs its `CoroutineExceptionHandler` on the root `scope.launch(handler)`: a handler on a root coroutine works. `limitedParallelism(...)` there is used to bound parallelism, which is its correct use (not mutual exclusion).
- `@WorkerThread` plus `runBlocking` around children that run on `Dispatchers.IO` with a bounded wait is safe on an IO thread. It is only a finding on the main thread or the serial queue (see candidate CAND-4 in the phase 0 catalog file for `ContentFetchManager.cancelAllResponseJobs`).
- `Task` listener lists are plain `ArrayList`s, but tasks are usually built and executed on one thread: report as MINOR/PRE-EXISTING "half-synchronized class", not MAJOR, unless you find a second thread adding listeners after `execute`.
- `PostAsyncSafelyExecutor.EXECUTOR_THREAD_ID` is an instance field, not static. Only `LocalDataStore.EXECUTOR_THREAD_ID` (and the geofence copy is an instance field) is process-global. A stale read normally means "run async", which is safe; you need a trace showing a wrong inline run.
- `IOExecutor(int poolSize)` is `ThreadPoolExecutor(4, poolSize, ..., unbounded queue)`: max is dead config. Check who calls that constructor before reporting; the default constructor has core equal to max.
- `lazy { }` default is synchronized. Only `lazy(LazyThreadSafetyMode.NONE)` on shared state is a bug.

## Narrowed (report only the narrowed form)
- `customSdkVersions` HashMap "crash": only the first insert of a key can race and the CME is swallowed by `catch (Throwable)`.
- GAID on serial queue: only first launch with `useGoogleAdId=true`.
- Global lock deadlock: no re-entrant lookup found in construction. Main-thread build: old code also built on main.
- Duplicate Viewed on merge: code-true but depends on host re-bind; it is a contract decision.

## Process lessons
- Re-read the PR head after author pushes (1163's comments became obsolete).
- Check existing bot/human comments first (1166: 3 of 4 findings were already commented).
- Findings that also exist on the released tag are PRE-EXISTING, never above MEDIUM.
- Do not claim device behaviour without a device run; write it under "Not verified".
