# Phase 14 false positives and over-claims

Read the real code again. This list is a prompt to be careful, not permission to skip.

## Do not report (usually wrong)
- "Missing `SDK_INT` guard" when the called API is in the AndroidX compat library (`NotificationManagerCompat`, `ContextCompat`, `ViewCompat`, `WindowInsetsCompat`, `PendingIntentCompat`): the library guards it. Only report the compat call if the pinned library version lacks it.
- "Missing guard" when the API level of the call is at or below minSdk 23. Check "Added in API level" first.
- "Missing guard" when the call is inside a method annotated `@RequiresApi(N)` and every caller checks the level. Read the callers.
- "Needs `RECEIVER_EXPORTED` flag" / "foreground service type missing" / "exact alarm permission": the core SDK has no `registerReceiver`, `startForeground`, or `AlarmManager` (checked on release/core_9.0.0). Only report if the diff adds them.
- "Native library not 16 KB aligned" for the core AAR: it has no `.so`. The push-templates transitive `libpl_droidsonroids_gif.so` has 16 KB `p_align` today.
- "Notification will not show on 13+" when the host targets below 33: the runtime permission is only enforced for apps targeting 33+ (or that were granted); check target and OS together (`isPackageAndOsTargetsAbove`).
- "`FLAG_IMMUTABLE` breaks the Input Box template": already handled, `FLAG_MUTABLE` is used when `PT_INPUT_FEEDBACK` is present. [JD-3]
- (Security view of exported receivers and PendingIntents is phase 18.) "Exported receiver is a vulnerability" for `CTFirebaseMessagingReceiver`: it requires `com.google.android.c2dm.permission.SEND`, which only Google can hold. `CTGeofenceBootReceiver` exports only for `BOOT_COMPLETED`, a protected system broadcast.
- "Package not found means app absent" bug on 11+ when the code only logs and continues. Report only if the result drives a user-visible decision.
- "ExoPlayer v2 video no longer works": removed on purpose in 9.0.0 (changelog Breaking Changes). Not a finding. Report only if the new Media3-absent path crashes or leaves the UI broken.
- "Portrait-only in-app not shown on tablet at 37": documented in the 9.0.0 notes; header/footer/PIP exceptions are documented too.
- "Old OEM not supported" with no evidence: OEM claims need a device report, a ticket, or a catalog id. Otherwise they are QUESTIONS.
- "`catch (Throwable)` is too broad" at a receiver/callback boundary where crashing the host is worse. (Phase 1 owns style.)

- "Android 16 priority clamp breaks FCM delivery": `CTFirebaseMessagingReceiver` has `android:priority="-1"`, but FCM data goes to one app. Only a multi-process host that depends on order across processes is a question.
- "Android 17 background audio hardening kills Inbox or in-app video": those play in a resumed Activity. Flag only playback started from a callback, push action or timer.
- "Android 17 `RemoteViews` bitmap limit breaks push carousels": the documented limit is for AppWidget updates. The carousel drop (3x1024x512) has a different cause (too-large RemoteViews). Needs a device run.
- "`PackageUtils` does not catch `NoClassDefFoundError`" when the code runs only after `Class.forName` succeeded on a full GMS: real only for stubs-only or partial GMS (old Play services, microG).
- "No `ACCESS_NETWORK_STATE` / `INTERNET` in core": hosts add `INTERNET`; WorkManager adds its own permissions. Check the merged manifest first.

## Narrowed (report only the narrowed form)
- Process/multi-process: `CTWorkManager` already limits work to the main process via `Utils.isMainProcess`; report only code paths that bypass it (providers, receivers in another process, SharedPreferences writes from two processes).
- WebView missing: report only if the constructor/inflate path is not inside a try/catch that drops the in-app without marking it shown.
- Doze/OEM kill: the SDK cannot fix an OEM kill. Report only SDK behaviour on top of it (events counted as shown, lost flush, queue not retried). Delivery loss itself is a known device matter [JO-9, DV-01].
- Clock change: report only if the code reads the wall clock where an injected `Clock` exists, or if the effect is permanent (a cap that never resets).
- Emulator evidence is AOSP/Google builds. Say "emulator image X" and not "all devices".

- Job quota (Android 16): generous in the active bucket. Report only a feature that loses data or never resumes when a job is stopped.
- Boot receiver: re-registration on app start may already exist (`CTGeofenceAPI`); read it before reporting.

## Process lessons
- Re-read the head commit after the author pushes.
- Check platform facts in Android docs; memory of "which API level changed what" is wrong often enough that a wrong level number has caused refuted findings.
- Both `SDK_INT` and host `targetSdkVersion` matter. A test app with the SDK's own target hides host-target bugs: build the sample host with an old target (23) and a new target (35+) when the rule depends on it.
- A claim from a ticket or an AI suggestion about an OEM is a hypothesis until a device run backs it.
- Check the released tag before calling something a regression.
