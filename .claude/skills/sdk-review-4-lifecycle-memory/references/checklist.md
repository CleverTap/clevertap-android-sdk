# Phase 4 checklist: lifecycle, memory, bad input

## Rotation, fold, size change
- Dimensions or state computed once at start and cached (half-interstitial, push primer layouts): breaks after fold/rotate; compute at layout time. [SDK-6328, SDK-6342]
- Dismiss callback fires twice or never on rotation (deprecated `onBackPressed` handling). [SDK-3915]
- Impression (`onViewCreated -> didShow`) fires again on every rotation or restore. A per-display guard covers both. [1124 #7, #1120]
- Video resume position after rotation. [SDK-5584]
- Edge-to-edge insets (Android 15+), large-screen/portrait-lock behaviour when targeting 17.

## Process death and restore
- Recreated Activity/fragments touching `lateinit`/in-memory singletons that are empty in the new process: crash in `onCreate`/`onCreateView`. Pass `null` to `super.onCreate` when the data is gone, finish quietly. [SDK-6301]
- Restore branch vs normal branch: compare line by line (queueing, `notifyPushPermissionListeners`, pending notifications, caps). [1124]
- Restore path wrapped in try/catch with `finish()`; a fixed timeout (4 s) must not cover DB open, decrypt, parse and image fetch together. [1124 #3]
- Delete-on-failure: a transient error (cannot decrypt, SQLite busy) must not delete a row that a permanent failure would. [1124 #4]
- Intent extras/Bundle/saved state carrying large objects (custom HTML stored twice): `TransactionTooLargeException`. Pass ids, look up in memory. [#1120, SDK-6299]
- Activity extras missing (`configBundle`): throw, catch, `finish()`; never fall back silently to the default instance; guard `onDestroy` against a null instance. [SDK-6280, #864]

## Busy flags and queues
- `currentlyDisplayingInApp` (or any "busy" flag) cleared on EVERY early return, exception and dismissal path, else the queue wedges. [SDK-5528, SDK-5977]
- Pending/queued items dropped or shown twice when the Activity changes; cross-user leak of a buffered in-app after `onUserLogin`. [SDK-6162]
- Activity reference nulled by session timeout or `onDestroy` while a callback uses it: capture a local, null-check, use the local. [SDK-3091, SDK-5528]

## Windows, fragments, RecyclerView
- WindowManager overlays (HTML banner) torn down on Activity destroy; one-shot dismiss guard; `ActivityLifecycleCallbacks` unregistered. [SDK-5977]
- Host Activity not a `FragmentActivity` (Unity/Unreal); fragment `commit` after `onSaveInstanceState`. [SDK-5976]
- RecyclerView: reset per-row state on detach/recycle, not only on bind; player containers cleared; view-cache reuse without rebind. [SDK-6324, SDK-5999]
- Media: player released on destroy/detach; one shared player instance state survives rotation and tab change. [SDK-5584]

## Memory
- Which `Context` reaches a long-lived singleton (`instanceWithConfig(context, ...)` retains it)? Must be `applicationContext`; Activity/Fragment must never. [SDK-6254 app-ctx leak, #781, #21]
- Listeners/callbacks registered with long-lived holders (`InAppController`, `CallbackManager`): weak reference or unregister on destroy. [SDK-6301]
- Static strong references to Context/Activity/View; inner/anonymous classes and lambdas capturing `this`; Handlers with delayed messages.
- Unbounded list serialised as one string (encrypt + Base64 = 3-4x memory): size cap, chunk, catch `OutOfMemoryError` at the boundary, drop and report. `Task` catches `Exception` only. [SDK-6258, SDK-5161, SDK-3510]
- Bitmaps/GIF/video: downsample, release, RemoteViews bitmap budget (3 x 1024x512 carousel dropped as too large). [#665]
- Caches without a bound or eviction; maps keyed by Activity.

## Crash on bad input
- Every field from push extras, `/a1`/content responses, deep links, Intent/Bundle: missing, null, wrong type (Int vs String, #654), invalid colour (#888), empty list, huge size. Prefer a logged skip over a crash.
- `getCoreState()`/`getConfig()` null while an instance is being built or torn down (inbox `onDestroy`, push templates, fragments). [#864]
- Inbox/in-app/Product-Config APIs used before their sub-module is initialised. [#198, #41, SDK-670]
- Wrapper nulls: RN/Flutter/Cordova/Unity may pass null Context/listener; nested Map/array in props becomes `toString()`.
- Optional libraries absent (Glide, Media3/ExoPlayer, Firebase): see compatibility phase for `NoClassDefFoundError`.
- Parcelable: `CREATOR` kept in release; `Parcel` size; `BadParcelableException` on unmarshal. [#421]
- Arithmetic/format: divide by zero, `Integer` parse of server strings, `substring` bounds. [#888 StringIndexOutOfBounds]

## Added from web best practices (2026-12-02)
Source labels: [fetched] page was read, [search] only a search summary was seen, [known] standard behaviour, not opened. Line numbers are from the 9.0.0 era checkout: grep again before quoting.

### Process-death recipe (fixed)
- Wrong before: "`am kill` with the in-app showing". `am kill` only kills a process that is safe to kill (cached/background). With the app in the foreground it does nothing. Tested on an API 37 emulator: in the foreground the pid stayed the same; after HOME the process died and `dumpsys activity exit-info` showed `reason=10 (USER REQUESTED) subreason=24 (KILL BACKGROUND)`.
- Correct steps: 1) open the in-app/inbox screen, 2) press HOME (`adb shell input keyevent KEYCODE_HOME`), 3) `adb shell am kill <pkg>`, 4) check `adb shell pidof <pkg>` is empty, 5) return from recents (the Activity must be recreated), 6) `adb logcat -b crash -d` must show no crash from `com.clevertap.android.`.
- Alternative: Developer options "Don't keep activities", or `adb shell settings put global always_finish_activities 1` (reset with `0`). This destroys Activities but keeps the process, so singletons stay alive: it is NOT full process death. [known]
- `adb shell am force-stop <pkg>` clears saved state and is not a process-death test. [known]
- Robolectric `ActivityScenario.recreate()` does not reproduce real process death or Binder limits: say so under Not verified.

### Saved-state size numbers
- Binder buffer is about 1 MB, shared by ALL transactions of the process (`onSaveInstanceState`, `startActivity`, ...). Keep saved state under about 50 KB. [https://developer.android.com/guide/components/activities/parcelables-and-bundles] [search]
- Real `TransactionTooLargeException` can happen near 0.5 MB because other transactions share the buffer. [https://medium.com/livefront/transactiontoolargeexception-and-a-bridge-to-safety-part-1-c3736644e26] [search]
- Check: saved state plus fragment arguments of one screen under about 50 KB. A `Parcelable` config that holds lists or HTML is a finding. Pass ids, not payloads.
- Count copies. Evidence: `inbox/CTInboxActivity.java` ~143-189 puts `config` and `styleConfig` into one `Bundle`, then `bundle.clone()` for the "All" fragment and for each filter tab fragment (`setArguments`): the same data is saved once per fragment. MEDIUM while the parcelables are small (today); MAJOR if a list or HTML is added. `onSaveInstanceState` (~79) itself saves only the video states.
- Measure in a test: `Parcel.obtain()`, `writeBundle(b)`, `dataSize()` (far below 50 KB). On a device: `adb logcat | grep -i TransactionTooLarge`.

### Crash boundaries and host code
- **Global `UncaughtExceptionHandler` (top 5).** Any `setDefaultUncaughtExceptionHandler`/`setUncaughtExceptionHandler` in the diff: MAJOR (it replaces the host's crash reporter; there is only one slot). If really needed: save and call the previous handler, guard against a second install (repeated `init()`), never throw inside. A handler on an SDK-owned `Thread` is fine. How: `grep -rn "UncaughtExceptionHandler" <changed files>`. The 9.0.0 era `clevertap-core/src/main` has none: keep it that way. [https://proandroiddev.com/your-android-sdk-just-crashed-in-someone-elses-app-now-what-3586fc9f84af] [search]
- **Catch boundary tied to busy flags (top 4).** `Task.newRunnableForTask` (`task/Task.java` ~235-250) catches `Exception` only. Check whether an `Error` (OOM, `NoClassDefFoundError`) thrown inside a task submitted via `submit` is lost in an unread `Future` (no `onFailure`, no log) and whether a busy flag the task owned stays set. Not confirmed by running; phrase it as a question until a test shows it. For code that touches optional libs (Media3, Glide, Firebase, Play Services, HMS) or builds big payloads: ask for `LinkageError`/`OutOfMemoryError` handling at the boundary or proof that an outer boundary exists. MAJOR if the failure leaves a busy flag set (queue wedge), MEDIUM if only the feature dies. Do not ask for `catch Throwable` everywhere: bug `Error`s should still be reported. Many `catch (t: Throwable)` sites already exist (for example in `InAppController.kt`). [known]
- **Host-callback isolation (top 6).** Every call into host code (listeners, `beforeShow`, `onInAppButtonClick`, rendered-push listener, custom-template presenters): MEDIUM if there is no try/catch up the stack; MAJOR when it runs on the serial executor and a throw skips clearing a busy flag. Also: do not hold an SDK lock while calling it. Evidence to check: `inapp/InAppController.kt` ~396 `onInAppButtonClick(keyValues)` and ~1337 `listener.beforeShow(kvs)` have no try/catch at the call line itself. Check whether a caller higher up already has a boundary before reporting. [known]
- **Receiver exit paths.** Anything registered in a static map needs its matching remove on every exit path (`finally`). Evidence: `CTFirebaseMessagingReceiver` registers `this` with `CleverTapAPI.addNotificationRenderedListener(key, this)` (~140) and removes it in `finishReceiverAndCancelTimer` (~70). A missed path leaks the receiver, its context and `pendingResult`. MEDIUM.
- **Untrusted extras.** `Long.parseLong(messageBundle.getString("ctrmt", "4500"))` (~125) throws on a malformed value in an exported receiver. MEDIUM; only a malformed CleverTap payload reaches it because of the `SEND` permission. Parse numbers from extras with a safe parser. [https://developer.android.com/topic/performance/vitals/crash] [fetched]
- **`!!`/`lateinit` on external data.** NPE is the largest crash cause on Play. Check every `!!` on a value that comes from JSON/Bundle: MEDIUM. [https://developer.android.com/topic/performance/vitals/crash] [fetched]
- **Network and parse errors are normal.** Log and skip; never throw into the host. [https://developer.android.com/topic/performance/vitals/crash] [fetched]

### Process and lifecycle dependencies
- **Multi-process hosts.** New code that opens the DB/prefs or starts executors on first call: ask what happens when it is called from a second process. MEDIUM if the PR adds new persistent state, else QUESTION. Evidence: `Utils.isMainProcess` exists and only `pushnotification/work/CTWorkManager.kt:55` uses it; no init guard elsewhere was found. The SDK is meant for the main process: this is a guard/doc question. [https://firebase.blog/posts/2017/03/take-control-of-your-firebase-init-on] [search]
- **`ProcessLifecycleOwner` and App Startup.** New use of `ProcessLifecycleOwner.get()`: it is initialised by `androidx.lifecycle:lifecycle-process` through `androidx.startup`. If a host removes the whole `InitializationProvider`, ON_START/ON_STOP may never arrive [known], so background flush and delayed in-apps would not fire. Evidence of use: `AppBackgroundObserver.kt`, `InAppTimerManager.kt`, `InAppSchedulerFactory.kt`, `CleverTapFactory.kt` (~659). MEDIUM/QUESTION: ask for a fallback or a doc note. Rare case. [https://developer.android.com/topic/libraries/app-startup] [fetched]
- **Unbounded cache or bitmap holder.** MEDIUM; name `ComponentCallbacks2.onTrimMemory` as the fix. Today `clevertap-core/src/main` has no `onTrimMemory`/`ComponentCallbacks`: keep that PRE-EXISTING (catalog JO-7). [known]

### Leak and StrictMode recipes
- **LeakCanary on SDK objects.** In the perf clone only: `debugImplementation` of `com.squareup.leakcanary:leakcanary-android`, open and close the feature 3 times, read the result. By default it watches only destroyed Activities, Fragments, Fragment views and ViewModels. SDK-owned objects must be watched by hand: `AppWatcher.objectWatcher.expectWeaklyReachable(player, "Media3 player")` after `Media3Handle.release()`. [https://square.github.io/leakcanary/fundamentals-how-leakcanary-works/] [fetched]
- **Counts without a tool.** `adb shell dumpsys meminfo <pkg>` lines `Activities:`, `Views:`, `WebViews:`, `AppContexts:` after 3 cycles and a GC. [known]
- **Perf-clone StrictMode VM policy:** `detectLeakedClosableObjects`, `detectLeakedSqlLiteObjects`, `detectActivityLeaks`, `detectLeakedRegistrationObjects`, `setClassInstanceLimit(CleverTapAPI::class.java, 1)`, and `penaltyListener(executor, listener)` so a test can fail on a violation. The first four are named in the reference page; the Activity and registration ones are [known]. The sample app has `setupStrictMode()`, default off. [https://developer.android.com/reference/android/os/StrictMode.VmPolicy.Builder] [search]
- **Last exit reasons (API 30+).** `adb shell dumpsys activity exit-info <pkg>` after a scenario: REASON_CRASH/REASON_ANR/LOW_MEMORY with `com.clevertap.android.` frames is a finding. Your own `am kill` shows as `USER REQUESTED` and is not one. [https://developer.android.com/topic/performance/vitals/anr] [fetched: names `ApplicationExitInfo`]

### Crash boundaries added by the Java-to-Kotlin port (catalog KM-04, KM-14, KM-15)
- New `!!`, `checkNotNull`, `lateinit` or `Color.parseColor(<payload or config string>)` on a value a host app or server can leave null or invalid: MEDIUM. `onDestroy` must not assume `onCreate` finished (CTInboxActivity). A list index such as `dots[0]` needs a size check. Known, documented and kept by the Kotlin migration (open, not merged): label PRE-EXISTING when the diff only moves them.
- `writeToParcel`/`createFromParcel` and model getters must not throw for an optional field that is missing (`CTInboxMessageContent` without an action object, `getCarouselImagesData()` without alt text). Test the round trip with the optional field absent.
