# Phase 14 checklist: device and OS compatibility

Ids in `[]` are catalog ids (`skills/sdk-review-0-regression-catalog`) or ticket/PR numbers. Families: `F-OS-GATED-API`, `F-VERSION-SKEW`, `F-PROCESS-DEATH`. Confirm every class and file name on the head commit. Android behaviour facts: confirm in the Android docs for that level; write unchecked facts under Not verified.

## 0. What the SDK does and does not do today (release/core_9.0.0 baseline)
Use this to spot new risk. If a diff adds one of the "not today" items, that is a big change: review it hard.
- Not today: foreground service, exact alarms (`AlarmManager`), `registerReceiver(...)` at runtime, `<queries>`, `android:process`, native `.so` in the core AAR, `USE_FULL_SCREEN_INTENT`, `SYSTEM_ALERT_WINDOW`.
- Today: manifest-declared receivers/activities/provider in `clevertap-core/src/main/AndroidManifest.xml` (`CTFirebaseMessagingReceiver` exported with `com.google.android.c2dm.permission.SEND`, `CTPushNotificationReceiver` and `CTLiveUpdateDismissReceiver` not exported, `InAppNotificationActivity`, `CTInboxActivity`, `CleverTapFileProvider` not exported); `POST_NOTIFICATIONS` permission declared; WorkManager for background work (`CTWorkManager`); a one-time `JobScheduler` cleanup (`PushProviders.stopJobScheduler`); `ProcessLifecycleOwner` for background/foreground (`AppBackgroundObserver`, `InAppTimerManager`); `Utils.isMainProcess` used by `CTWorkManager`.
- Optional modules (each its own manifest): `clevertap-geofence` (location permissions, `RECEIVE_BOOT_COMPLETED`, exported `CTGeofenceBootReceiver`), `clevertap-hms` (`CTHmsMessageService`), `clevertap-pushtemplates` (two non-exported receivers, version meta-data).
- The core AAR has no native libraries. `clevertap-pushtemplates` has `implementation(libs.android.gif.drawable)` (1.2.29), which ships `libpl_droidsonroids_gif.so` for four ABIs. Checked: every PT_LOAD segment of those four `.so` files has `p_align` 0x4000 (16 KB), so the ELF files are 16 KB ready (zip alignment is the host AGP's job). Re-check this when that dependency version changes. Any new dependency with `.so` files needs the same check (`scripts/emulator_matrix.md`, section 16 KB).

## 1. Platform API use and version guards
- Every new platform class or method: check "Added in API level". Below that level it needs `Build.VERSION.SDK_INT >= ...` at the call site, in the same method or a guarded helper. A `@RequiresApi` on the callee alone does not protect callers. [F-OS-GATED-API]
- Kotlin: a guarded call inside a lambda or a companion still loads the class on old levels when the verifier needs it. Put new-API calls in a separate small class or function (the repo's `UPSIDE_DOWN_CAKE` checks in `CoreNotificationRenderer`, `InAppNotificationActivity`).
- Use `VERSION_CODES.X` constants (compileSdk 37 knows all), not bare numbers, unless the constant is newer than compileSdk.
- Compat libraries first: `NotificationManagerCompat`, `ContextCompat.registerReceiver`, `ContextCompat.checkSelfPermission`, `ViewCompat`, `WindowInsetsCompat`, `PendingIntentCompat`. A direct platform call where a compat one exists is a finding unless the compat call is not available at the pinned library version.
- `Build.VERSION.SDK_INT` vs `targetSdkVersion`: use `Context.isPackageAndOsTargetsAbove(level)` (`CTXtensions.kt`) when the rule needs both.
- Lint-only hacks: `@SuppressLint("NewApi")`, `@TargetApi` hide missing guards. Each must have a reason in a comment and a real guard.
- Exception types differ by level: `SecurityException`, `IllegalStateException` (background start), `ForegroundServiceStartNotAllowedException` (31+), `ActivityNotFoundException`, `RuntimeException` from `RemoteViews`. Catch `Throwable` only on boundaries that must not crash the host (receivers, callbacks), and log.

## 2. Android 6 to 17 behaviour changes the SDK touches
Check each against the diff. (Level names: 6=23, 7=24, 8=26, 9=28, 10=29, 11=30, 12=31, 13=33, 14=34, 15=35, 16=36, 17=37.)
- 23 (minSdk): runtime permissions, Doze/App Standby, no `Notification.Builder` features of later levels, SQLite 3.8 (no UPSERT before 3.24, API 29 and below). [PS-09]
- 24: `FileUriExposedException` (use `CleverTapFileProvider`, not `file://`); multi-window; `Chronometer` countdown mode (`setChronometerCountDown` is API 24). Timer template on 23 needs a fallback.
- 26: notification channel required (`CoreNotificationRenderer`, `PushProviders` lines using `requiresChannelId`); background service start throws `IllegalStateException`; manifest receivers lose implicit broadcasts.
- 28: cleartext HTTP blocked for target 28+: any `http://` URL in the SDK fails; image/GIF URLs from payload may be http. [JD-13]
- 29: background activity start blocked; scoped storage; SQLite 3.22 on API 29.
- 30: package visibility: resolving other apps (`queryIntentActivities`, `getLaunchIntentForPackage`, `getPackageInfo` of another package, Play Store intents) returns empty/null without `<queries>` in the host manifest. SDK code that checks other apps (Play Store, browser, HMS/GMS availability, `PackageUtils`) must treat "not found" as unknown, not as absent. Library manifest `<queries>` merges into the host: declare only what is needed.
- 31: `PendingIntent` mutability flag and explicit `android:exported` are required (target 31+): safety rules are in phase 18, only check here that both paths still work. [SC-01, JD-3] Notification trampoline: for target 31+ a service or receiver cannot start an activity when a notification is tapped; the SDK uses an activity `PendingIntent` on S+ (`LaunchPendingIntentFactory.getActivityIntent`) and a broadcast on older. A change here needs both paths tested. [SDK_INT >= S]. `ACTION_CLOSE_SYSTEM_DIALOGS` is restricted for non-system apps on 12+ (an exception or ignored, depending on the target; confirm in the Android 12 docs). [JD-2] Foreground service start from background restricted. Exact alarms need permission (`SCHEDULE_EXACT_ALARM`). Custom notification layouts get the new system decor and rounded corners (`layout-v31` in push templates).
- 33: `POST_NOTIFICATIONS` runtime permission when the host targets 33+ (`PushPermissionHandler`: check the target and OS together). Notification shown without permission is silently dropped. Per-app language (`LocaleManager`). Predictive back dev option.
- 34: `registerReceiver` for non-system broadcasts needs `RECEIVER_EXPORTED` or `RECEIVER_NOT_EXPORTED` (target 34+): use `ContextCompat.registerReceiver` with a flag. Foreground service types are mandatory. Implicit intents to non-exported components and mutable PendingIntents with no explicit target are blocked or throw: rules in phase 18. Background activity launch: `PendingIntent` sender opt-in. `USE_FULL_SCREEN_INTENT` is denied by default for apps that are not calls/alarms. Exact alarm permission denied by default for target 33+ new installs (`USE_EXACT_ALARM` is for alarm/calendar apps only). GIF/animated image handling changes in `CoreNotificationRenderer` (`UPSIDE_DOWN_CAKE` branch). 
- 35: edge-to-edge enforced for target 35+ (Phase 13). Foreground service timeouts for some types. 16 KB page size devices appear. Back-compat for predictive back still opt-in at 35.
- 36: predictive back enabled by default for target 36 (`onBackPressed` not called; use `OnBackPressedCallback`); edge-to-edge opt-out ignored; `Notification.ProgressStyle` and promoted ongoing notifications (`POST_PROMOTED_NOTIFICATIONS`), needs `androidx.core` 1.17+ for the SDK's native style (`docs/CTLIVEUPDATES.md`); large-screen orientation/resizability ignore starts.
- 37 (repo changelog 9.0.0): `static final` fields cannot be changed by reflection (`@Variable` fields must not be `final`, `docs/Variables.md`); orientation and resizability limits are ignored on >= 600dp for apps targeting 36 (with a temporary opt-out) and the opt-out ends for apps targeting 37; the SDK's 9.0.0 rule: portrait-only in-apps are not shown in landscape except header/footer/PIP. Verify any new 17 claim against the docs before writing it. [CP-11]
- Each of the above with the host `targetSdk` lower than the level: the old behaviour still applies. Test target 23 and target 35+ hosts.

## 3. Components, permissions, manifest merge
- New `<receiver>/<service>/<activity>/<provider>`: exported, permission and input-validation review is phase 18. Here check only that the host still installs and merges (manifest merger, explicit `exported` on 31+). [SC-02, JD-13]
- `<uses-permission>` added by a library lands in every host app: the privacy gate is phase 18. Here check only that old OS levels without that permission still work. `POST_PROMOTED_NOTIFICATIONS` is deliberately NOT in the push-templates manifest (see the comment there); keep it that way.
- Manifest placeholders and meta-data (`${ctPushTemplatesSdkVersionCode}`, `com.clevertap.sdk.version.*`) resolve in each module's build; check that a new key does not collide with host keys. [AD-04]
- `<queries>` added by a library merges into the host and widens package visibility: Question for the owner.
- `android:taskAffinity`, `launchMode`, `excludeFromRecents`, `allowTaskReparenting` on SDK activities change host back-stack behaviour: any change is MEDIUM at least.
- Components in a library that need a host-theme parent (AppCompat widgets inside an activity with a non-AppCompat theme). [JD-11, JO-1]

## 4. Notification specifics
- Permission denied or channel blocked: `areNotificationsEnabled()` / `isNotificationChannelEnabled` (`CTXtensions.kt`) before counting a push as shown. Viewed analytics must reflect what was posted. [AD-01, F-EVENT-TRUTH]
- Channel ids and importance: a channel's importance is fixed after creation (the user owns it); changing code to "update importance" does nothing on 26+ for existing channels.
- Notification channel group, sound, vibration per level; no `setSound` on 26+ outside the channel.
- PendingIntent safety (immutable, explicit target) is phase 18. Here: `LaunchPendingIntentFactory` uses `new Random().nextInt()` request codes; any change must keep tap handling unique per notification.
- Custom layouts (RemoteViews): size limits per OEM, `layout-v31`, dark shade (Phase 13). Collapsed height differs by OEM skin. [JO-4, LC-13]
- Android 16 ProgressStyle: promoted notifications are always expanded; the collapsed layout shows only when not promoted; 4-point native limit. Both native and fallback paths need a run. [`ProgressStyle.kt`, `NativeProgressApi.kt`, `pt_progress_fallback.xml`]
- Push delivery under Doze / App Standby / OEM kill: high-priority FCM only; the SDK must not rely on a service staying alive. Foreground-state-dependent logic (`AppBackgroundObserver`) must not assume process continuity.
- Full-screen intent / heads-up: not used; adding it needs the permission flow.

## 5. OEM battery killers and no-Play-Services devices
- Xiaomi/Redmi/POCO (MIUI/HyperOS): autostart off by default, aggressive background kill, "notification shade" style differences. A swiped-away app can be force-stopped and receive no FCM (known as the Picsart/Oppo/Samsung report). [JO-9, DV-01, SDK-5996] Any claim of "delivered when app killed" is Not verified without a real device.
- Oppo/Realme/OnePlus (ColorOS), Vivo (Funtouch/OriginOS), Samsung (One UI sleeping apps): same class. Do not add code that "fixes" this inside the SDK; the SDK can only log and document. Any new SDK-side workaround that deep-links to OEM settings screens is a Question and a Play policy risk.
- Huawei without GMS: `clevertap-hms` path; provider selection in `PushProviders` (`FCM` vs `HPS`). Core must not call `GoogleApiAvailability` or Play classes unguarded: check `Class.forName`/`try Throwable`. `AdvertisingIdClient`, `ReviewManagerFactory` (Play in-app review, `compileOnly`), `InstallReferrerClient` (Play) must fail soft. Test on an AOSP image with no `com.google.android.gms`. [CP-06, AN-01]
- Devices with no FCM at all (China ROMs, AOSP): the SDK must init, show in-apps and inbox without a push provider; no crash at `PushProviders` init.
- GAID missing or zero (limited ad tracking, no Play): identity falls back; code must not block waiting for it. [AN-09]
- `DeviceInfo` telephony getters: tablets and Wi-Fi-only devices have no `TelephonyManager` data; `SecurityException` without permission. [SC-05]

## 6. Process, user and storage models
- Multi-process hosts (`android:process=":xyz"` services, WebView/Chromium process, content providers in another process): SDK init runs per process. Check `Utils.isMainProcess` use (`CTWorkManager`), SharedPreferences (not multi-process safe; `MODE_MULTI_PROCESS` is deprecated), the SQLite DB (WAL, file lock across processes), and a static singleton that exists once per process: two processes = two `CleverTapAPI` instances and two flush timers. [RC-01, F-PROCESS-DEATH]
- A second process starting from a push receiver or provider before `Application.onCreate` of the main flow. Receivers run in the main process unless the host sets `android:process`.
- Process death and restore: persisted state vs memory (`InAppNotificationActivity` recreated, inbox, push primer). [LC-01..LC-11, Phase 4]
- Work profile / secondary user / guest: `getSharedPreferences` and DB are per user; `Context.createPackageContext`/`UserManager` not used; device id and GAID can differ. Notification permission is per user. Check nothing stores absolute paths from another user.
- Direct boot: before first unlock, credential-encrypted storage (default `Context`) is not available; `SharedPreferences` read throws or returns empty. `CTGeofenceBootReceiver` runs on `BOOT_COMPLETED` (after unlock). A receiver with `directBootAware` must use device-protected storage. [AN-02]
- App on SD / moved storage: file paths cached in prefs (image/GIF/video cache dirs) must be recomputed from `Context`, not stored absolute.
- Low-RAM and `ActivityManager.isLowRamDevice()`: image sizes, caches, RemoteViews bitmaps. [LC-12, LC-13, JO-7] `onTrimMemory` handling.
- Multi-instance / multi-window / freeform / Chromebook (ARC, no touch, keyboard + mouse, no telephony, resizable windows): activity may be resumed in more than one window; `Display` size is not window size; no hover/focus handling. In-app dialogs must work with keyboard focus and mouse.
- Foldables: rotation-like `Configuration` changes with no rotation; SDK activities only declare `keyboardHidden` so they recreate. [LC-04]
- Tablets: `sw600dp` layouts and orientation rules (Phase 13).

## 7. Time, locale and clock
- Clock change or wrong device time: TTL (`wzrk_ttl`), in-app frequency windows, `ImpressionManager` day/week windows, session timeout use the injected `Clock`? A user setting the clock back must not freeze caps or make TTL negative. [JR-4, JO-12, AD-05]
- Time zone change/DST: calendar-day windows use the device zone; test across midnight and DST switch. Do not use `System.currentTimeMillis()` for elapsed time (use `SystemClock.elapsedRealtime`).
- Locale: `String.format`/`toLowerCase()`/`SimpleDateFormat` without `Locale` (Turkish dotless i, Arabic digits). `toLowerCase(Locale.ROOT)` for keys. 12/24-hour display. [AN-04]
- Per-app language (33+) and runtime locale change recreate activities: state survives?

## 8. WebView and custom HTML in-apps
- WebView missing (some Android Go/AOSP/Huawei images, disabled by user/enterprise), outdated or being updated: `WebView` constructor throws `AndroidRuntimeException`/`MissingWebViewPackageException`. `CTInAppWebView` and the HTML fragments must catch it and drop the in-app quietly, with a log, and not mark it as shown. [JO-2, F-EVENT-TRUTH]
- Old WebView: JS features (ES2015+), `loadDataWithBaseURL`, `WebSettings` APIs: the SDK's own JS interface (`CTWebInterface`, `docs/InAppNotificationsJavascriptInterface.md`) must not depend on a newer WebView. `WebViewCompat`/`WebSettingsCompat` calls require `WebViewFeature.isFeatureSupported`.
- Emoji rendering in HTML on API 33 (known). [JO-15]
- WebView created and HTML loaded on the main thread inside `onCreateView` (known). [JO-2]
- File access flags, mixed content, JS interface exposure: phase 18 section B.
- Dark mode in WebView content is the content's choice (Phase 13).

## 9. Optional libraries (Media3, Glide, WorkManager, Firebase, Play)
- Media3 absent: `VideoLibChecker` (`haveVideoPlayerSupport`, `mediaLibType` NONE) gates video/audio in-apps and Inbox video; without Media3 those in-apps are not shown and Inbox video/audio messages are deleted from the device (9.0.0 changelog). New code touching `androidx.media3` classes must stay behind that gate. `NoClassDefFoundError` risk on the first class reference. [CP-06, CP-02]
- Media3 old versions: `Player.Listener` default methods on API 23 give `AbstractMethodError`: explicit overrides. Media3 < 1.6.0 buffer values differ (9.0.0 note). Test an old Media3 (e.g. 1.0.x) and a new one. [CP-02]
- Hosts still on ExoPlayer v2 get no video after 9.0.0: logged via `hasLegacyExoPlayer`; that is intended, not a finding.
- WorkManager 2.9.x vs 2.10.x: Kotlin `WorkManager.getInstance` compiles to `WorkManager$Companion` (missing in 2.9.1). New calls must use a Java accessor or catch `Throwable`. [CP-01, JO-3]
- Glide absent: guard by class check, fail soft. Firebase absent (HMS-only hosts): `FcmSdkHandlerImpl` guard.
- Play Review, Install Referrer (`implementation`), Google Ads ID: fail soft with no Play. [AN-01]
- Core older than module (push templates newer than Core): new Core types referenced from a `compileOnly` module crash at class load. [CP-07]

## 10. 16 KB page size, size, packaging
- Core AAR contains no `.so`; confirm with `unzip -l <aar> | grep -E "jni/|\.so"` (the 9.0.0 core AAR has none; push templates pull one in through gif-drawable, see section 0). Any new dependency or asset with a native library must be 16 KB aligned (NDK r28+ or `-Wl,-z,max-page-size=16384`) and `useLegacyPackaging` must not be forced.
- `compileSdk`/AGP bumps change what hosts must use: AGP 9.1.1 and compileSdk 37 build the SDK; host requirements stay compileSdk 35+, AGP 8.1.1+, Kotlin 1.9+ (9.0.0 changelog). Raising any of those is a break for hosts and wrappers (`hybrid-sdk-impact` skill).

## 11. Test and evidence expectations
- Behaviour per OS level needs a test at that level: Robolectric `@Config(sdk = [..])` for guards and flags; instrumentation on an image for platform behaviour. A `SDK_INT` branch with a test for only one side is MEDIUM.
- State exactly which image, API level, target SDK of the test app, and which Play/AOSP flavour was used.

## Added from web best practices (2026-12-02)
Each line: what to check - how - severity - source - SDK evidence (release/core_9.0.0 tree). Unconfirmed = "check whether". Level facts: confirm in the Android docs for that level. Security and privacy lines are in phase 18, see the pointers above.

### Android 16 and 17 all-apps changes (top-10 item 8)
1. **Job quota and "tolerate being stopped" (Android 16).** JobScheduler and WorkManager quota depends on the standby bucket, top state and FGS. A feature that relies on a scheduled job running on time (event flush, geofence refresh, inbox sync) must be idempotent, resume, and lose no data when stopped. How: read the Worker; test `adb shell am set-standby-bucket <pkg> rare` and `restricted`; log `WorkInfo.getStopReason()` for diagnosis. MEDIUM. Source: https://developer.android.com/about/versions/16/behavior-changes-all . Evidence: background flush via `CTWorkManager` (9.0.0 "Faster Event Delivery On Background"). Quota is generous in the active bucket.
2. **Ordered-broadcast `android:priority` (Android 16).** Priority is no longer global across processes and is clamped; only same-process order holds. Do not rely on it to order the SDK receiver against the host or another process. MEDIUM, QUESTION. Evidence: `CTFirebaseMessagingReceiver` has `<intent-filter android:priority="-1">` in `clevertap-core/src/main/AndroidManifest.xml`. FCM data goes to one app, usually one process, so it is normally fine; matters for multi-process hosts. Check whether the receiver needs ordering at all.
3. **Background audio hardening (Android 17).** Audio playback, focus and volume calls started outside a valid lifecycle (callback, push action, timer, no visible Activity) fail silently. Start playback only from visible UI; handle `AUDIOFOCUS_REQUEST_FAILED`; no auto-resume after backgrounding. MEDIUM. Source: https://developer.android.com/about/versions/17/behavior-changes-all . Evidence: Media3 audio/video in-apps and Inbox video (9.0.0). They run in a resumed Activity: only flag background starts.
4. **App memory limits (Android 17).** New in-memory caches or bitmap pools need a cap tied to `ActivityManager.memoryClass` or `isLowRamDevice()`, and release on `onTrimMemory`. Kill shows as `ApplicationExitInfo` reason `REASON_OTHER` with `MemoryLimiter:AnonSwap`. MEDIUM. Test: `adb shell am memory-limiter manual <pid> 30` (check the exact command in the docs). Evidence: carousels, GIFs, video, Glide caches. Overlaps phase 16.
5. **IME visibility after rotation (Android 17).** Screens with text input that recreate on rotation (Input Box, custom HTML forms, rating) need `windowSoftInputMode` or code to re-show the keyboard. MINOR. Evidence: `CTInboxActivity` handles only `keyboardHidden` in `configChanges`; the inbox has no text field today.
6. **Keystore key limit (Android 17).** The system limits keys per app (50,000 for apps targeting 37, 200,000 otherwise; creation fails with `KeyStoreException`). The SDK uses one alias (`EncryptionKey`), so no risk today. A PR that creates a key per item or per account needs a look. See phase 18 crypto.
7. **`ACCESS_LOCAL_NETWORK` (Android 17).** A PR that opens sockets to private IP ranges may need a local network permission and a no-permission path. Unverified: the Android 16 docs describe an opt-in local network restriction that is enforced later; read the Android 17 pages for the exact permission and target level before citing one. MAJOR if added. None today.
8. **Cross-profile and FileProvider.** A `content://` URI from a work-profile app to personal-side UI can fail (the 17 note is about `RemoteViews` for widgets). Do not pass `content://` where a bitmap is possible. MINOR; verify on a device. Do not apply the 17 `RemoteViews` bitmap limit (AppWidget only) to push notifications without a device test.

### Android 14 crash conditions as tests (top-10 item 7)
9. **Mutable PendingIntent needs an explicit component (target 34+).** A `FLAG_MUTABLE` with a component-less Intent throws `IllegalArgumentException`. Add a test with `targetSdk=34` (Robolectric or instrumented). MAJOR if broken. Safety side is phase 18. Evidence: `PendingIntentFactory.kt` (push-templates) uses `FLAG_MUTABLE` only for `PT_INPUT_FEEDBACK`, callers build `Intent(context, PTPushNotificationReceiver::class.java)` or `PushTemplateReceiver`.
10. **Implicit intents to non-exported components (target 34+).** A new `Intent(String action)` aimed at SDK or host-internal components must set a component or package, or throws `ActivityNotFoundException`. MAJOR. `ACTION_VIEW` to a public scheme is intended implicit.
11. **Network-constrained jobs.** Core declares neither `INTERNET` nor `ACCESS_NETWORK_STATE`. Any new network-state API call must catch `SecurityException`; any new `Worker` must not block the callback thread (Android 14 ANR "No response to onStartJob"). MEDIUM. Do not claim a missing permission without the merged manifest (WorkManager adds its own).

### Optional libraries, boot, process (top-10 item 9)
12. **Optional-class guards must catch `Throwable` or `LinkageError`.** `ClassNotFoundException` alone is not enough: a class can exist while its dependencies are missing (partial Play services, microG, AOSP, HMS-only). MEDIUM, `NoClassDefFoundError`. Evidence: `PackageUtils.isGooglePlayServicesAvailable` does `Class.forName("com.google.android.gms.common.GooglePlayServicesUtil")` and catches only `ClassNotFoundException`. If `Class.forName` succeeded and real GMS is installed the next call is safe; test on an AOSP image and a stubs-only case.
13. **Boot receiver work and the restricted bucket (13+, 15).** Boot receiver work must not start a foreground service or an alarm; it can be skipped when the app is in the restricted bucket, so the SDK must also re-register on next app start. MEDIUM. Evidence: `CTGeofenceBootReceiver` (`RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`). Check whether `CTGeofenceAPI` re-registers geofences on app start.
14. **Multi-process hosts.** Any new static state or file/DB access must be safe with a second process. On Android 16 broadcast order is per process. `getRunningAppProcesses` returns only the own process on newer levels, so comparing with `Process.myPid()` is the only reliable use. MEDIUM. Evidence: `Utils.isMainProcess` uses `getRunningAppProcesses`.
15. **Auto-backup restore on a new device / D2D transfer.** Add this as a matrix row. SDK ids restored to a different device must not merge two users. MEDIUM, QUESTION (SDK cannot set host backup rules; no `allowBackup`, `dataExtractionRules` or `fullBackupContent` in library manifests). Policy is phase 18 section D.

### Test recipes (add to `scripts/emulator_matrix.md` if needed)
16. Compat flags `adb shell am compat enable|disable <FLAG> <pkg>`, `am set-standby-bucket`, `dumpsys deviceidle`, `cmd appops`. Flags work on debuggable or userdebug builds only. MINOR.
