# Regression catalog (generated from catalog.json; edit the JSON, then run `catalog_scan.py render`)

149 known bugs/races/risks in 33 families. Each entry: symptom, root cause, what a reintroducing diff looks like (Signature), fix pattern, guard test, evidence.

## Families (a hit on one member means: check ALL members and hunt for unreported siblings)
### F-CHECK-THEN-CREATE - Check-then-create / duplicate singleton
- **Shared root cause:** two threads both miss a `get` and both build; or a lazy default races a setter
- **Members:** RC-01 [FIXED on unreleased 9.0.0 (SDK-6254); issue #1113 still OPEN] Duplicate CleverTapAPI/CoreState on first init from a background thread; RC-05 [FIXED 8.3.x] Default DisplayUnitCache lazy-install not atomic vs public setter; RC-14 [FOUND in review (CSV #2)] HMS/provider version registered only if a race is won; RC-15 [FIXED 2023-06] Check-then-act on in-app exclude (race when deciding whether to show); RC-08 [PRE-EXISTING (noted in 1137)] Race on the first-init guid / Feature Flag controller visibility; RC-17 [KNOWN, not fixed (develop: HashMap get/put; ported as getOrPut in the Kotlin migration)] CTExecutors.postAsyncSafelyTask unsynchronized check-then-put
- **Hunt for unreported siblings:** grep for `== null` followed by assignment, `getOrPut`, lazy default getters next to setters, `static .* instance`, `companion .* instance`; every per-account manager/cache (ControllerManager, stores, controllers). Ask: who else can call this first, from which thread?

### F-SHARED-COLLECTION - Plain collection shared across threads / iterated while mutated
- **Shared root cause:** ArrayList/HashMap written on one execution context, iterated or replaced on another
- **Members:** RC-02 [FIXED 7.0.x-7.4.x] ConcurrentModificationException iterating listener lists; RC-03 [FIXED 8.1.0] IndexOutOfBounds from ArrayList mutated by coroutines (file preload/cleanup); RC-04 [FIXED 4.7.x] Instance map iterated from job-service thread (HashMap); RC-10 [FOUND in review (1106, CSV)] Plain ArrayList/HashMap shared between serial queue, coroutine and IO; RC-13 [REVERTED (fix not kept)] Push provider list CME (fix reverted); RC-06 [FIXED] Network encryption session key not thread safe; RC-07 [FIXED 4.0.3 / 4.7.x] Product Config / Feature Flag / VarCache init and fetch concurrency; JO-10 [OPEN SDK-1515 (To Do, P2, old 2022; 2025 comment says re-run automation to see if still present)] renderPushNotification overwrites shared PushProviders renderer when core and template pushes arrive together; RC-17 [KNOWN, not fixed (develop: HashMap get/put; ported as getOrPut in the Kotlin migration)] CTExecutors.postAsyncSafelyTask unsynchronized check-then-put; RC-18 [KNOWN, not fixed (develop: ArrayList; the Kotlin migration keeps plain lists)] Task listener lists are half-synchronized; RC-19 [DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed] Thread-id 'run inline' shortcut uses plain (and sometimes static) fields; KM-11 [DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed] synchronized(this) inside an anonymous Callable locks the Callable, protecting nothing; KM-13 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Live mutable list handed out of a lock
- **Hunt for unreported siblings:** grep `ArrayList<|HashMap<|mutableListOf|mutableMapOf|HashSet<` in main sources; for each field list writers and readers by thread (serial queue / IO / coroutine / main). Listener lists, caches, handler maps, provider lists, pending queues.

### F-RMW-COUNTER - Non-atomic read-modify-write on counters and persisted state
- **Shared root cause:** get, modify, put with no lock; apply() async visibility
- **Members:** RC-09 [FOUND in review of ND PR (1106)] Lost increments: read-modify-write of persisted counters across threads; AD-05 [FIXED (1108) / FOUND (1097)] Cap/frequency definitions disagree; calendar window off-by-one
- **Hunt for unreported siblings:** grep `putInt|putLong|increment|count\+\+|+= 1` near SharedPreferences/StorageHelper/DB; every cap, trigger count, session counter, first-time-request count.

### F-SERIAL-QUEUE-BLOCK - Blocking or slow work on the per-account serial queue
- **Shared root cause:** one thread carries all events; anything slow delays everything
- **Members:** RC-16 [FOUND in review (1137)] Blocking call placed on the per-account serial queue; AN-09 [FOUND in review (1117, 1137)] Per-event/hot-path cost: sequential timed reads, GAID on serial queue; RC-11 [FIXED pre-merge (8.5.0)] Cancel `finally` fires a visible side effect before state reset (cross-user leak); RC-20 [KNOWN, not fixed (develop and the Kotlin migration branch)] Coroutine scope ownership: unpruned job queue, replaceable scope, runBlocking on the serial queue
- **Hunt for unreported siblings:** read every `postAsyncSafely`/`postAsyncSafelyTask` lambda: any network, GAID, `future.get`, sleep, large parse, lock wait?

### F-PERSIST-ORDER - Persist-before-work / overwrite-good-with-bad / delete-on-transient
- **Shared root cause:** state is saved or destroyed before success is known
- **Members:** PS-01 [FOUND in review (1106)] 'Done' marker saved before the work; PS-02 [FOUND in review (1117)] Good saved value overwritten by null/timeout; PS-03 [FOUND in review (1124)] Destructive delete on a transient failure; PS-04 [FOUND in review (1097)] Cache overwritten by empty/partial/stub-only response; PS-07 [FIXED] Migration/encryption failure leaves flag wrong; OOM on big strings; PS-05 [IN PROGRESS (PR 1164 / SDK-6376)] Stale server state not removed (CS in-app)
- **Hunt for unreported siblings:** grep `last\w* =`, `setMigrated`, `delete|remove` after a nullable get, cache `set/clear` in response handlers; every migration, reset-daily, restore, response-to-cache code path.

### F-ROUNDTRIP - Serialization asymmetry
- **Shared root cause:** a field read by one side but not written by the other
- **Members:** PS-06 [FOUND in review (1138)] Serialization round-trip drops a field; JO-8 [OPEN SDK-6422 (To Do, P2)] Push primer in-app JSON stores enum object InActionType.CLOSE instead of text 'close'; JO-12 [OPEN SDK-1773 (To Do, P2, 2022)] Negative wzrk_ttl stored in DB as ms + 5 days, read back as seconds (never cleaned up); JD-5 [FIXED (SDK-3694, hotfix 6.1.1 per link to SDK-3696)] tlc (trigger limit counter) header sent in wrong wire format; JD-6 [DONE (SDK-3806, fix details not stated; one comment says approval of the historical-context owner was awaited)] Local profile cache format differs by API path ($set stored for some, arrays/$incr/$add/dates stored differently)
- **Hunt for unreported siblings:** every class with both a JSON constructor and toJSON/toString/Parcel: diff the field lists.

### F-OOM-UNBOUNDED - Unbounded data in one piece (OOM / TransactionTooLarge / RemoteViews)
- **Shared root cause:** size grows with server or user data and nothing caps it
- **Members:** PS-08 [FIXED 8.6.0] Whole in-app queue serialised+encrypted+Base64 as one string (OOM, Error kills thread); PS-07 [FIXED] Migration/encryption failure leaves flag wrong; OOM on big strings; LC-02 [FIXED 8.6.0] TransactionTooLargeException: whole in-app parceled into Intent extras; LC-12 [FIXED 2024-09] OOM/crash with large image in InAppNotificationActivity; LC-13 [BY DESIGN (documented)] RemoteViews bitmap budget exceeded -> notification dropped; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI; JO-7 [OPEN SDK-6374 (To Do, P2, reclassified as feature request)] In-app image/GIF caches never freed on background; no onTrimMemory hook; broad consumer keep attributes
- **Hunt for unreported siblings:** grep `putExtra|putParcelable|Base64|toString()` on collections, bitmap decoding, JSON of whole queues, payload readers: where is the cap?

### F-MAIN-THREAD-INIT - Disk/binder/prefs work on main or in init
- **Shared root cause:** constructors and lifecycle callbacks run on the caller (main) thread
- **Members:** AN-02 [FIXED (8.2.0 regression)] Eager dereference of lazy @WorkerThread CtApi (SharedPrefs on main, Direct Boot); AN-03 [FIXED 7.4.0 and earlier] Disk/prefs/DB work on main in init (FileResourceProvider, InAppFCManager, ctVariables, repo); AN-04 [FIXED] Heavy static initialiser (SimpleDateFormat in Constants); AN-08 [FIXED 6.2.0] Heavy work during init via DeviceID callback (CtApi eager); AN-01 [FIXED 8.0.0] InstallReferrer binder calls on main thread; AN-05 [FIXED] `synchronized` on ActivityLifecycleCallback.register + logging
- **Hunt for unreported siblings:** read getCoreState, CleverTapAPI constructor, ActivityLifeCycleManager, every `object`/static init, every lazy `@WorkerThread` object wired in the factory; grep `getSharedPreferences|File\(|SQLite|InstallReferrer|getSystemService`.

### F-RECEIVER-BUDGET - Receiver / service work exceeding its time budget
- **Shared root cause:** onReceive/FCM have ~10 s; heavy parse/render/network blocks
- **Members:** AN-06 [FIXED (several)] Push parse/render on receiver/main thread; AN-07 [FIXED (job service later removed)] Work on main inside CTBackgroundJobService / onPause
- **Hunt for unreported siblings:** read CTFirebaseMessagingReceiver, CTPushNotificationReceiver, FCM service paths, template renderers: any unbounded download or sync wait?

### F-PROCESS-DEATH - Process death / restore / Activity recreation
- **Shared root cause:** Android recreates UI in a fresh process where in-memory state is empty
- **Members:** LC-01 [FIXED 8.6.0] Process-death restore: recreated fragment hits lateinit before orphan removal; LC-02 [FIXED 8.6.0] TransactionTooLargeException: whole in-app parceled into Intent extras; LC-03 [FIXED partly; guard reverted (0d6b513ed)] CTInboxActivity NPE without configBundle / getCoreState null in onDestroy; LC-10 [FOUND in review (1124)] Restore path diverges from normal show path; LC-11 [KNOWN (team decision)] Impression fires again on rotation/restore; LC-06 [FIXED 6.x] Dismiss callback and alert template crash on rotation; LC-04 [FIXED 9.0.0] Fold/rotation: dimensions computed once at start
- **Hunt for unreported siblings:** every Activity/Fragment of the SDK (in-app, inbox, push primer, PIP): what does onCreate/onCreateView assume exists in memory? Extras missing? lateinit?

### F-CONTEXT-LEAK - Context/Activity/listener retained by long-lived holders
- **Shared root cause:** singletons and static holders outlive the Activity
- **Members:** LC-08 [FIXED] Activity context retained by CleverTapAPI instance (leak); LC-09 [FIXED] Activity nulled on session timeout -> push primer NPE; LC-05 [FIXED 8.4.1] HTML banner overlay not torn down; double dismiss (window leak); LC-07 [FIXED 8.5.0 / 9.0.0] Inbox video: container shown next to another row, state tied to row, resume after rotation
- **Hunt for unreported siblings:** grep `instanceWithConfig\(|fromAccountId\(` call sites for Activity contexts; static fields, listeners registered in singletons, WindowManager overlays, players in RecyclerView rows.

### F-BUSY-FLAG - Busy/pending flag not cleared on every path (queue wedges, duplicate shows)
- **Shared root cause:** early returns and exceptions skip the reset
- **Members:** RC-12 [FIXED 8.0.0] Activity reference nulled while a fragment-based in-app is shown; LC-10 [FOUND in review (1124)] Restore path diverges from normal show path; LC-11 [KNOWN (team decision)] Impression fires again on rotation/restore; JR-5 [Won't Do (SDK-6097, Rejected); ticket states not fixed at corev8.4.1 HEAD and proposes a 403-only fix. Local checkout still has the blanket else->Disabled branch.] Inbox v2 on-demand fetch latches 'disabled for session' on any non-200 (only 403 is a disable signal); JD-14 [FIXED in Leanplum Android SDK 6.0.0-beta4 (SDK-1827, SDK-1826) and LP PR 505 (SDK-1960); pattern applies to CleverTap in-app queue] Queued item shown after its gate changed (queue disabled/suspended between enqueue and pop; queue stops continuing)
- **Hunt for unreported siblings:** `currentlyDisplayingInApp`, pending queues, `isShowing`-style flags: list every exit path of the function that sets them.

### F-EVENT-TRUTH - Event truthfulness: fired when not shown / fired twice / wrong data
- **Shared root cause:** recording is decoupled from the thing actually happening
- **Members:** AD-01 [NARROWED (null-channel edge)] Viewed/Rendered fires though nothing was shown; AD-02 [CONTRACT DECISION] Duplicate Notification Viewed on second delivery path; LC-11 [KNOWN (team decision)] Impression fires again on rotation/restore; AD-03 [FOUND in review (1117/af)] af header wrong/missing/stale; AD-04 [FOUND in review (1115)] Manifest meta-data key overwrites core af field; AD-09 [NEW FEATURE 9.0.0] Flushed-on-background delivery must not lose or duplicate events; JO-13 [OPEN SDK-3930 (To Do, P2)] Notification Viewed fires on every rotation of an image in-app (Android, since 5.2.0); JD-7 [DONE as duplicate (SDK-3899 duplicate of SDK-3898); root cause/fix not stated in ticket. P1 (SUC-125142)] App Launched fired twice after switching to custom CleverTap ID + login; JD-8 [DONE as known limitation for hybrids (SDK-3674); no SDK fix recorded] Forced App Launched on new anonymous ID is sent with useIP=false, so first-launch location is missing; JD-10 [FIXED (SDK-3580, 6.0.0)] Cover in-app: tapping the image fires the button's deeplink; JD-15 [DONE (SDK-2191 Leanplum; SDK-2974 'possible misuse causing multiple push open events')] Open/click event tracked before the action that can throw (duplicate push-open events on retry)
- **Hunt for unreported siblings:** every call to Viewed/Clicked/Rendered/App Launched/push-impression recording: what early returns exist before it, what retriggers it (rotation, restore, second delivery path, retries)?

### F-IDENTITY-SWITCH - User switch leaves old-user state behind
- **Shared root cause:** per-user caches/queues/jobs not reset before the new identity is used
- **Members:** AD-06 [FIXED / classes] Identity switch leaves caches/queues of the old user; RC-11 [FIXED pre-merge (8.5.0)] Cancel `finally` fires a visible side effect before state reset (cross-user leak); AD-07 [FIXED] Event/profile property normalisation after the DB query
- **Hunt for unreported siblings:** list every per-user cache, queue, buffered item and in-flight job; confirm each is reset in the onUserLogin/asyncProfileSwitchUser path.

### F-CAPS-WINDOWS - Caps, counters and calendar windows
- **Shared root cause:** gate, count and trim defined differently; off-by-one at midnight; parity with iOS
- **Members:** AD-05 [FIXED (1108) / FOUND (1097)] Cap/frequency definitions disagree; calendar window off-by-one; RC-09 [FOUND in review of ND PR (1106)] Lost increments: read-modify-write of persisted counters across threads; AD-08 [OPEN (#1013)] Debug level 2 does not send debug=true; JR-4 [FIXED (version not stated; SDK-6131)] ImpressionManager day/week windows built from Date() instead of the injected Clock
- **Hunt for unreported siblings:** every place that compares counts to limits or resets by date: one helper? matches iOS rule?

### F-R8-REFLECTION - Things that only break in minified/shrunk release builds
- **Shared root cause:** names, reflection, generated constructors, resource names do not survive R8
- **Members:** CP-03 [FIXED 8.6.0 (must exist on shipping branch)] R8/AGP 9 strips Room database constructor; CP-04 [FIXED] Resource looked up by name vanishes under strict resource shrinking; CP-05 [FIXED] Obfuscated release: reflection, class names, enums; CR-04 [FIXED] Parcel unmarshalling / CREATOR stripped in release; KM-06 [FIX OPEN in the migration review fixes (open); the gap is also in today's develop consumer-rules.pro and in 8.x] Consumer R8 rule missing for a class read by name (AdvertisingIdClient$Info); KM-07 [FIX OPEN in the migration review fixes (open); present only on origin/feat/kotlin-migration (the Kotlin migration), not on develop today] Invalid ProGuard attribute name in consumer rules
- **Hunt for unreported siblings:** grep `Class.forName|getIdentifier|valueOf\(|javaClass.name|Parcelable|_Impl`; confirm keep rules exist in consumer-rules.pro on the SHIPPING branch; test with minify+shrinkResources.

### F-VERSION-SKEW - Host library / module / OS version skew
- **Shared root cause:** the integrator pins older libraries or older Core; Kotlin/Java 8 constructs need newer classes
- **Members:** CP-01 [FIXED 8.6.0] WorkManager Companion class missing on 2.9.1; CP-02 [FIXED 8.4.0] Media3 Player.Listener default methods -> AbstractMethodError on API 23; CP-06 [FIXED] Missing optional dependency classes (Glide, Mipush, ExoPlayer); CP-07 [FOUND in review (CSV #1)] New Core type required by a compileOnly module; CP-09 [FOUND in review] Public API behaviour changed without a note (live->copy, never null, side effects); CP-10 [DECISION (1163 obsolete)] Nullability annotations on public callbacks break Kotlin overrides; PS-09 [FIXED 8.4.0] UPSERT unsupported on SQLite < 3.24 (API 23-29); CP-11 [KNOWN] Edge-to-edge, tablets, portrait lock, foldables, Android 13/14/16/17 behaviours; DV-01 [KNOWN / closed without repro] OEM/OS-specific delivery and events (Vivo/Samsung A16, Xiaomi); JO-1 [OPEN SDK-6145 (Blocked, P1)] InAppNotificationActivity depends on framework decor having android:id/content (no setContentView, setTheme override removed); JO-3 [OPEN SDK-6279 (To Do, P1); SDK-6153 Done (shim in CTWorkManagerAccessor on some branches)] Kotlin WorkManager.getInstance call sites compile to WorkManager$Companion (requires work-runtime >= 2.10) and WM 2.10.x forNamespace startup crash; JO-9 [OPEN SDK-5996 (Need More Information, P2); SDK-6155 (To Do, P2, customer impression drop)] Push not delivered to OEM devices when app swiped away (force-stopped state); impression drop on Samsung/Oppo; JO-15 [OPEN SDK-4409 (To Do, P4)] Emojis render incorrectly in HTML in-app on API 33; JD-11 [FIXED in later versions (SDK-4208: renders on 7.x; SDK-3941: 'fixed in 700 release'); exact commit not stated] AppCompat-only widget inflated in a host activity with non-AppCompat theme (custom HTML in-app not rendering); JD-12 [NOT CLEARLY FIXED: SDK-3536 'fixed in 6.1.0' then reported again and closed for lack of client response; SDK-1426 closed for inactivity] Fragment-based in-app committed into android.R.id.content when the host content container is gone
- **Hunt for unreported siblings:** every library singleton accessor called from Kotlin, every interface default method implemented, every optional library reference, every SQL feature, every new Core type used by a compileOnly module.

### F-SECURITY-HYGIENE - Security feature gaps
- **Shared root cause:** mutable PendingIntent, exported components, weak crypto, silent fail-open, leaked logs, untrusted payloads
- **Members:** SC-01 [FIXED] Implicit / mutable PendingIntent (Android 12); SC-02 [FIXED] Exported components; SC-03 [FIXED (AES-GCM added)] Weak crypto (AES-CBC/PKCS5); SC-04 [FIXED 8.0.0] printStackTrace leaks; SC-05 [FIXED 2021] SecurityException from telephony/network APIs; SC-06 [FIXED 8.6.0 / minor open] Security feature that fails open silently (SSL pinning); CP-08 [FIXED 8.6.0] `javaClass` inside Kotlin apply{} is the receiver; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI; JD-13 [DONE (SDK-3774); fix not stated. The static.wizrocket.com/android/ico URL is not present in current source] Cleartext http:// URL hard-coded in the SDK flagged by security scanners
- **Hunt for unreported siblings:** grep `PendingIntent\.|exported|Cipher.getInstance|printStackTrace|sslContext`; every security fallback path: loud log + test that fails on old code?

### F-BAD-INPUT - Malformed or unexpected input crashes
- **Shared root cause:** server/push/Intent data trusted without validation
- **Members:** CR-01 [FIXED 7.7.0] Invalid colour string in in-app payload; CR-02 [FIXED] Null/uninitialised inbox/in-app/listener used; CR-03 [FIXED] Wrong type from server (Int vs String, Int vs Long, Double vs Long); CR-04 [FIXED] Parcel unmarshalling / CREATOR stripped in release; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI; LC-03 [FIXED partly; guard reverted (0d6b513ed)] CTInboxActivity NPE without configBundle / getCoreState null in onDestroy; KM-02 [FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)] Java-to-Kotlin: non-null parameter turns a null key into an NPE that drops a whole login; KM-15 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Unguarded Color.parseColor, dots[0] and fields used in onDestroy that onCreate may not have set
- **Hunt for unreported siblings:** every parser of payload fields: missing, null, wrong type, empty, huge; every API usable before its sub-module is initialised.

### F-RELEASE-DRIFT - Release drift
- **Shared root cause:** docs/templates overwrite, missing or reverted fixes, CI blind spots, visible change in 'cleanup'
- **Members:** RL-01 [KNOWN TRAP] Changelog written only to docs/ (overwritten by copyTemplates); RL-02 [KNOWN] Fix present on develop but missing on the shipping branch / reverted; RL-03 [KNOWN] CI guard cannot see regressions / does not run on stacked PRs; RL-04 [FOUND in review (1166)] Build tooling hazards (git exec at config time, hooks); RL-05 [RULE (SDK-6327)] Cleanup PR changed something visible; RL-06 [RULE] Local paths or scratch files in tracked changes
- **Hunt for unreported siblings:** diff templates/ vs docs/, check consumer-rules.pro and reverted commits on the shipping branch, CI triggers and baselines.

### F-PUSH-TEMPLATE - Push-template rendering parity and limits
- **Shared root cause:** two render tiers, OS limits, per-template quirks
- **Members:** PT-01 [FOUND in review (1106)] Renderer re-parses raw extras instead of TemplateData; PT-02 [FIXED (many)] Timer / FiveIcon / InputBox template notification bugs (Android 12+, margins, impressions); PT-03 [KNOWN] Rating/custom templates: limits measured on device; LC-13 [BY DESIGN (documented)] RemoteViews bitmap budget exceeded -> notification dropped; JR-8 [FIXED (version not stated; SDK-5370)] Custom FCM handler path: CTFcmMessageHandler.createNotification does not render because CleverTapAPI instance is null; JO-4 [OPEN SDK-6151 (To Do, P1)] Five Icons collapsed layout with title/message is ~98dp against a ~64dp collapsed budget (strip clipped); JO-11 [OPEN SDK-1497 (To Do, P1, from 2022; no later analysis)] Five Icons notification with no valid small icon: IllegalArgumentException 'Invalid notification' and 'Logo is null'; JD-4 [FIXED (SDK-2799 PR); SDK-3341 outcome not stated in ticket] Rating template: per-notification PendingIntent identity and Rating Submitted vs Notification Clicked
- **Hunt for unreported siblings:** template renderers: same TemplateData for both tiers, RemoteViews size, device run per template.

### F-OS-GATED-API - Platform API restricted by OS version or target SDK
- **Shared root cause:** Calls that were legal become SecurityException/IllegalArgumentException on newer Android; both a missing guard and a blanket flag change can regress.
- **Members:** JD-2 [CLOSED as Done after investigation (SDK-3878, SDK-3509); no code change recorded in tickets] ACTION_CLOSE_SYSTEM_DIALOGS broadcast on Android 12+ throws SecurityException; JD-3 [FIXED (SDK-3634, version not stated). Current PendingIntentFactory uses FLAG_MUTABLE when PT_INPUT_FEEDBACK is present] Blanket FLAG_IMMUTABLE on a PendingIntent that carries a RemoteInput (Input Box template not rendered); SC-01 [FIXED] Implicit / mutable PendingIntent (Android 12); SC-05 [FIXED 2021] SecurityException from telephony/network APIs
- **Hunt for unreported siblings:** grep sendBroadcast(Intent.ACTION_CLOSE_SYSTEM_DIALOGS, PendingIntent flags, startForeground, exact alarms, telephony getters; for each check SDK_INT guard + try/catch and a test at API 31+/33+.

### F-PERSISTED-SCHEDULE-ORPHAN - Removed or renamed component still referenced by persisted schedules
- **Shared root cause:** JobScheduler/alarms/PendingIntents survive app upgrade and point at classes the new version no longer has.
- **Members:** JD-1 [FIXED (SDK-3713 'Disable CTBackgroundJobService to prevent crashes'; release version not stated in SDK-3699)] Class removed/renamed while a persisted JobScheduler job still points at it (CTBackgroundJobService ClassNotFoundException after upgrade)
- **Hunt for unreported siblings:** In any PR deleting/renaming Service/Receiver/Worker classes, grep git history for scheduling calls of that class; require a first-run cancel/migration and an upgrade test.

### F-VARIANT-NULLABLE - Template variant with an absent field (null action) hit by shared handler
- **Shared root cause:** A handler written for the common variant dereferences a field that is null for a special variant (Push Primer).
- **Members:** JD-9 [FIXED (SDK-4028, 7.0.1)] Push Primer half-interstitial: button click handler dereferences a null action; CR-02 [FIXED] Null/uninitialised inbox/in-app/listener used
- **Hunt for unreported siblings:** For each in-app/push variant list nullable fields (action, media, button) and read every shared click/render handler for unguarded dereference; add variant x handler matrix tests.

### F-DEFERRED-PATH-PARITY - Secondary delivery path skips the gate the primary path applies
- **Shared root cause:** content-in-advance, delayed, pending/queued and restore paths reuse show/cache code but omit trigger increment, whenLimits, suspend/discard or key normalisation (JR-3, JR-6, JR-7, JR-2)
- **Members:** JR-2 [FIXED (version not stated; SDK-6132, Native Display frequency caps epic SDK-6055)] ND frequency impressions keyed by wzrk_id but evaluated by ti (caps never enforce; lifetime cap resets daily); JR-3 [FIXED (version not stated; SDK-6138, PRs merged per Jira dev panel)] Content delivered in advance (App Launched) bypasses client-side whenLimits (ND vs in-app parity); JR-6 [FIXED in core 7.7.0 per linked release task SDK-5335 (SDK-5252: discardInApps(boolean) overload plus discarded check on main thread just before showing); SDK-4480 (pending in-app ignoring suspend) FIXED, version not stated] Delayed/pending in-app shown after suspend or discard (state not re-checked at show time on the main thread); JR-7 [FIXED (version not stated; SDK-4388, LP wrapper context)] App Launched in-app dropped when no Activity reference yet; later in-apps queue behind it forever; LC-10 [FOUND in review (1124)] Restore path diverges from normal show path; AD-05 [FIXED (1108) / FOUND (1097)] Cap/frequency definitions disagree; calendar window off-by-one
- **Hunt for unreported siblings:** For every feature with more than one way to reach show(): list the gates in the primary path (triggers, whenLimits, fcap key, suspended/discarded state, busy flag) and diff them against each alternate path; check the id form (ti vs wzrk_id) used on read and write.

### F-LATE-INSTANCE-STATE - State captured only at event time, missing for instances created later
- **Shared root cause:** SDK-6397 (current activity not remembered when no instance exists at resume) and the duplicate-instance bugs share the pattern that lifecycle state is attached to instances that exist at that moment.
- **Members:** JO-6 [OPEN SDK-6397 (To Do, P2); a linked PR is shown MERGED in Jira dev panel, ticket status not updated] onActivityResumed returns early when no instances exist, so current activity is never remembered (in-app and App Launched lost for later-created accounts); RC-01 [FIXED on unreleased 9.0.0 (SDK-6254); issue #1113 still OPEN] Duplicate CleverTapAPI/CoreState on first init from a background thread; RC-08 [PRE-EXISTING (noted in 1137)] Race on the first-init guid / Feature Flag controller visibility; JO-14 [OPEN SDK-4532 (To Do, P2)] Variables callbacks not fired for first defineVariables before fetch
- **Hunt for unreported siblings:** Look for early returns in lifecycle callbacks and for per-instance setup that assumes onActivityResumed already ran.

### F-EMPTY-RESPONSE-NOT-CLEARED - Present-but-empty server list ignored instead of clearing local state
- **Shared root cause:** SDK-6376 (CS) and SDK-6437 (SS) both skip persistence when the list is empty.
- **Members:** JO-5 [OPEN SDK-6437 (To Do, P2)] Empty inapp_notifs_ss list ignored: saved server-side in-app metadata never cleared; PS-05 [IN PROGRESS (PR 1164 / SDK-6376)] Stale server state not removed (CS in-app); PS-04 [FOUND in review (1097)] Cache overwritten by empty/partial/stub-only response
- **Hunt for unreported siblings:** Search added 'if (!list.isEmpty())' / has*() guards before save when the response key is present.

### F-MAIN-THREAD-WEBVIEW - Heavy UI object construction in fragment/activity lifecycle on main thread
- **Shared root cause:** JO-2 (WebView cold start) is an ANR from UI-thread-only construction that cannot be moved off-thread; needs warm-up.
- **Members:** JO-2 [OPEN SDK-6325 (To Do, P1)] HTML in-app WebView constructed and HTML loaded on main thread inside fragment onCreateView/onViewCreated; AN-03 [FIXED 7.4.0 and earlier] Disk/prefs/DB work on main in init (FileResourceProvider, InAppFCManager, ctVariables, repo)
- **Hunt for unreported siblings:** New WebView/MediaPlayer/large inflate inside onCreateView/onStart without warm-up.

### F-THREAD-AFFINITY - UI/view/permission calls made off the main thread
- **Shared root cause:** framework UI APIs need the main thread; wrappers (RN, Flutter) call from other threads
- **Members:** JR-1 [FIXED in clevertap-react-native 4.3.0 via UiThreadUtil.runOnUiThread (SDK-6004); core-side wrap was suggested in the ticket, merge not stated] startActivity / requestPermissions called off the main thread (RN default path) -> NPE in ViewGroup traversal; LC-05 [FIXED 8.4.1] HTML banner overlay not torn down; double dismiss (window leak)
- **Hunt for unreported siblings:** grep startActivity|requestPermissions|addView|show( in code reachable from public APIs; hop to main explicitly and audit sibling calls

### F-PORT-SEMANTICS - Java-to-Kotlin port changes a runtime behaviour (math, null, string, exceptions)
- **Shared root cause:** Kotlin looks the same but differs from Java in small rules: roundToLong throws on NaN, isBlank is not trim(), a non-null parameter throws on a Java null, platform types turn into !!. Found in the Kotlin migration re-review (the migration review fixes fixes the first three).
- **Members:** KM-01 [FIX OPEN in the migration review fixes (open, not merged); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)] Java-to-Kotlin: roundToLong() throws on NaN where Math.round returned 0; KM-02 [FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)] Java-to-Kotlin: non-null parameter turns a null key into an NPE that drops a whole login; KM-03 [FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)] Java-to-Kotlin: trim() vs isBlank()/isNullOrBlank() differ on which characters count as empty; KM-04 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Java-to-Kotlin: implicit platform-type NPE became an explicit !! / IllegalStateException; KM-14 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Parcel and getter code that throws on content without an optional field; KM-19 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Log line prints a field instead of the parameter (copy of a Java slip)
- **Hunt for unreported siblings:** In every ported function, read the Java original on 8.x (git show of the 8.x tag) beside the Kotlin: list each numeric conversion, trim/blank/isEmpty call, parameter that Java callers can pass null to, and `!!`/checkNotNull. Check the SDK-wide Phase 1 family reference (sdk-pr-review/references/kotlin-migration.md).

### F-KOTLIN-BINARY-SURFACE - Public JVM surface changes in a Kotlin port (names, descriptors, overloads, statics)
- **Shared root cause:** Apps and wrappers (Cordova, Flutter, RN, Segment, Rudder, Leanplum) link by JVM name and descriptor: internal name mangling, changed parameter types, missing @JvmOverloads or @JvmStatic break them at run time even when source still compiles.
- **Members:** KM-05 [FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)] Kotlin `internal` member gets a mangled JVM name; wrappers that call it break; KM-08 [HANDLED in the collection-parameter change for 9 methods (open, not merged); a general rule for any later signature change] Public signature changed without a hidden synthetic bridge: apps compiled against 8.x break; KM-09 [DOCUMENTED (2 findings kept in config/api-interop/baseline.txt on the Kotlin migration, open)] Kotlin default arguments without @JvmOverloads: Java and hybrid callers lose the short overloads; KM-10 [HANDLED in the Kotlin migration (open) for the former Java statics; a hazard for every new companion] Kotlin companion object members without @JvmStatic: Java static calls stop linking; CP-09 [FOUND in review] Public API behaviour changed without a note (live->copy, never null, side effects); CP-10 [DECISION (1163 obsolete)] Nullability annotations on public callbacks break Kotlin overrides
- **Hunt for unreported siblings:** Diff the public API (clevertap-core/api/*.api once it exists, else javap or phase 15 public_api_diff.sh): every removed or changed line needs a hidden synthetic bridge or a reason. Check wrapper calls in consumers.txt (consumerLinkCheck).

### F-COROUTINE-SCOPE-OWNER - Coroutine scope, job and blocking-join ownership
- **Shared root cause:** Scopes created per call, unpruned job queues, replaceable non-volatile scopes and runBlocking on the serial queue leak, drop work or stall every event.
- **Members:** RC-20 [KNOWN, not fixed (develop and the Kotlin migration branch)] Coroutine scope ownership: unpruned job queue, replaceable scope, runBlocking on the serial queue; RC-03 [FIXED 8.1.0] IndexOutOfBounds from ArrayList mutated by coroutines (file preload/cleanup); RC-16 [FOUND in review (1137)] Blocking call placed on the per-account serial queue
- **Hunt for unreported siblings:** grep CoroutineScope(|runBlocking|parentJob|Job> in the touched code: who owns the scope, who cancels it, can the queue grow, can a join run on postAsyncSafelyTask.

### F-PORT-LATENT-BUGS - Latent bugs copied from Java into Kotlin and kept on purpose
- **Shared root cause:** The port preserves behaviour, so old Java flaws came along; the migration doc lists them. They are not regressions of the PR, but a PR that touches the same code should not make them worse and may fix them.
- **Members:** KM-11 [DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed] synchronized(this) inside an anonymous Callable locks the Callable, protecting nothing; KM-12 [FIXED on the Kotlin migration head for ControllerManager._initializeInbox (open, not merged); the pattern stays a hunt] Racy repeated reads of a mutable id (deviceID read three times); KM-13 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Live mutable list handed out of a lock; KM-14 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Parcel and getter code that throws on content without an optional field; KM-15 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Unguarded Color.parseColor, dots[0] and fields used in onDestroy that onCreate may not have set; KM-16 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] hashCode() identity-based while equals() compares values (and NPEs on a null id); KM-17 [DOCUMENTED as-is (KDoc, SDK-6388); the Kotlin migration (open)] Expiry in milliseconds on one path and seconds on the others; KM-18 [DOCUMENTED as-is (KDoc, SDK-6388); the Kotlin migration (open)] Public API fields and callbacks that are never set or never called; KM-19 [DOCUMENTED, behaviour preserved in the Kotlin migration (open)] Log line prints a field instead of the parameter (copy of a Java slip); RC-19 [DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed] Thread-id 'run inline' shortcut uses plain (and sometimes static) fields
- **Hunt for unreported siblings:** When the diff touches a class named in the entry, label the bug PRE-EXISTING (documented in docs/KotlinMigrationPublicSurface.md), say whether the diff fixes it or worsens it, and look for the same shape next to it.

## Entries by category
### race

#### RC-01 - Duplicate CleverTapAPI/CoreState on first init from a background thread
- **Status:** FIXED on unreleased 9.0.0 (SDK-6254); issue #1113 still OPEN
- **Symptom:** StrictMode SQLiteDatabase leak, two DB handles, duplicate instance; ANR via class-init lock
- **Root cause:** instanceWithConfig put the instance into the static map only after `new CleverTapAPI` returned; a DeviceInfo main-thread listener re-entered and built a second CoreState
- **Signature in a diff:** Any check-then-create of an instance/singleton (`get` then `create` then `put`) without one atomic getOrCreate; construction that can trigger a callback which looks the instance up again
- **Fix pattern:** CleverTapInstanceStore.getOrCreate (ConcurrentHashMap fast path + synchronized create). Residual: main-thread re-entry blocks while the lock is held
- **Guard test:** N threads call instanceWithConfig for one account, assert one CleverTapAPI and one DB (LeakedDbInstanceRaceInstrumentationTest pattern)
- **Families:** F-CHECK-THEN-CREATE, F-LATE-INSTANCE-STATE
- **Evidence:** #1113, SUC-137395, SDK-6254, SDK-6007

#### RC-02 - ConcurrentModificationException iterating listener lists
- **Status:** FIXED 7.0.x-7.4.x
- **Symptom:** CME in CallbackManager (onInitCleverTapIDListeners, changeUserCallbackList)
- **Root cause:** list iterated on one thread while another added/removed listeners
- **Signature in a diff:** `for/forEach` over an ArrayList/HashMap field that another executor mutates; new listener lists without sync
- **Fix pattern:** synchronized list + synchronized iteration (or CopyOnWriteArrayList / iterate a snapshot)
- **Guard test:** thread A iterates, thread B adds in a loop for 1s, assert no exception
- **Families:** F-SHARED-COLLECTION
- **Evidence:** SDK-5016, SDK-4027

#### RC-03 - IndexOutOfBounds from ArrayList mutated by coroutines (file preload/cleanup)
- **Status:** FIXED 8.1.0
- **Symptom:** IOOBE in FileCleanupStrategyCoroutine / FilePreloaderCoroutine
- **Root cause:** plain ArrayList written from several coroutines
- **Signature in a diff:** plain collection shared between coroutines/IO tasks
- **Fix pattern:** thread-safe collection or confinement
- **Guard test:** parallel coroutines adding/removing, assert no exception and exact size
- **Families:** F-SHARED-COLLECTION, F-COROUTINE-SCOPE-OWNER
- **Evidence:** SDK-5631 (PR 978)

#### RC-04 - Instance map iterated from job-service thread (HashMap)
- **Status:** FIXED 4.7.x
- **Symptom:** CME in CleverTapAPI runJobWork / getInstances
- **Root cause:** plain HashMap of instances iterated from another thread
- **Signature in a diff:** static instance/handler maps that are not concurrent; getInstances returning the live map
- **Fix pattern:** concurrent map, later CleverTapInstanceStore; note getInstances now returns a copy (behaviour change)
- **Guard test:** register an instance while another thread iterates getInstances
- **Families:** F-SHARED-COLLECTION
- **Evidence:** #132, #31, SDK-2293

#### RC-05 - Default DisplayUnitCache lazy-install not atomic vs public setter
- **Status:** FIXED 8.3.x
- **Symptom:** two caches / lost setter
- **Root cause:** check-then-create on a lazy default next to `setDisplayUnitCache`
- **Signature in a diff:** `if (x == null) x = createDefault()` next to a public setter for the same field without one lock
- **Fix pattern:** getOrCreate under one lock, synchronized setter (ControllerManager)
- **Guard test:** concurrent get and set, assert the set value wins
- **Families:** F-CHECK-THEN-CREATE
- **Evidence:** SDK-5848 follow-up (1ba33bbbb)

#### RC-06 - Network encryption session key not thread safe
- **Status:** FIXED
- **Symptom:** wrong/mixed session key under concurrent requests
- **Root cause:** shared key state mutated without sync
- **Signature in a diff:** shared crypto/session state read and written from request threads
- **Fix pattern:** thread-safe key access
- **Guard test:** parallel encrypt/decrypt calls keep key consistent
- **Families:** F-SHARED-COLLECTION
- **Evidence:** SDK-4341

#### RC-07 - Product Config / Feature Flag / VarCache init and fetch concurrency
- **Status:** FIXED 4.0.3 / 4.7.x
- **Symptom:** crash/inconsistent config on init+fetch
- **Root cause:** settings and VarCache read/written across threads unsynchronised
- **Signature in a diff:** init and fetch of config/variables from different executors; VarCache read while save runs
- **Fix pattern:** synchronised init, async save, synchronised VarCache; callbacks on UI thread
- **Guard test:** init and fetch from two threads, assert consistent settings
- **Families:** F-SHARED-COLLECTION
- **Evidence:** SDK-670, SDK-2422, SDK-609

#### RC-08 - Race on the first-init guid / Feature Flag controller visibility
- **Status:** PRE-EXISTING (noted in 1137)
- **Symptom:** nondeterministic feature-flag guid; field read stale
- **Root cause:** IO task and serial-queue barrier both set a field with no common lock; non-volatile field
- **Signature in a diff:** cross-thread flags/controllers written without @Volatile or a common lock
- **Fix pattern:** @Volatile or one lock; single writer
- **Guard test:** —
- **Families:** F-CHECK-THEN-CREATE, F-LATE-INSTANCE-STATE
- **Evidence:** 1137 #4

#### RC-09 - Lost increments: read-modify-write of persisted counters across threads
- **Status:** FOUND in review of ND PR (1106)
- **Symptom:** counters permanently too low (trigger/cap counts)
- **Root cause:** get +1 put on SharedPreferences from serial queue and coroutine at once
- **Signature in a diff:** `prefs.get` then `+1` then `put`, or `count++` on state shared between executors
- **Fix pattern:** lock around RMW, or keep it on one thread
- **Guard test:** N threads x M increments, assert N*M
- **Families:** F-RMW-COUNTER, F-CAPS-WINDOWS
- **Evidence:** 1106 #2, SDK-1970

#### RC-10 - Plain ArrayList/HashMap shared between serial queue, coroutine and IO
- **Status:** FOUND in review (1106, CSV)
- **Symptom:** wrong ND evaluation, partial header, CME swallowed by catch
- **Root cause:** lists written on one executor and replaced/iterated on another; customSdkVersions HashMap
- **Signature in a diff:** new mutable collection field touched by more than one execution context
- **Fix pattern:** synchronized(lock) or ConcurrentHashMap; or keep on one thread
- **Guard test:** multi-thread add + iterate
- **Families:** F-SHARED-COLLECTION
- **Evidence:** 1106 #1, 1115 CSV #3

#### RC-11 - Cancel `finally` fires a visible side effect before state reset (cross-user leak)
- **Status:** FIXED pre-merge (8.5.0)
- **Symptom:** previous user's buffered in-app shown to the new user
- **Root cause:** onUserLogin did not reset the arbitration window; cancel's finally fired completion
- **Signature in a diff:** coroutine cancel/finally that triggers UI or callbacks; login path that does not abandon/reset in-flight jobs first
- **Fix pattern:** abandon() before cancelAllResponseJobs()
- **Guard test:** login while an in-app is buffered; assert nothing shown for the new user
- **Families:** F-SERIAL-QUEUE-BLOCK, F-IDENTITY-SWITCH
- **Evidence:** SDK-6162 (PR 1100)

#### RC-12 - Activity reference nulled while a fragment-based in-app is shown
- **Status:** FIXED 8.0.0
- **Symptom:** NPE on null Activity
- **Root cause:** activity field cleared concurrently; field re-read after the null check
- **Signature in a diff:** `if (activity != null) activity.foo()` re-reading a mutable field; busy flag not cleared on early return
- **Fix pattern:** capture a local, null-check, use the local; set currentlyDisplayingInApp=null on early return
- **Guard test:** clear the Activity between check and use
- **Families:** F-BUSY-FLAG
- **Evidence:** SDK-5528 (PR 940), SDK-3091

#### RC-13 - Push provider list CME (fix reverted)
- **Status:** REVERTED (fix not kept)
- **Symptom:** CME on availableCTPushProviders
- **Root cause:** list mutated concurrently; first fix reverted
- **Signature in a diff:** changes to availableCTPushProviders or iteration over provider lists
- **Fix pattern:** needs a tested fix: a one-line synchronized swap was reverted once
- **Guard test:** iterate while another thread registers a provider
- **Families:** F-SHARED-COLLECTION
- **Evidence:** SDK-3604

#### RC-14 - HMS/provider version registered only if a race is won
- **Status:** FOUND in review (CSV #2)
- **Symptom:** HMS version missing from af header on some devices
- **Root cause:** background task looks up instances before the constructor stored the new instance
- **Signature in a diff:** background registration that reads `CleverTapAPI.getInstances()` right after construction
- **Fix pattern:** register from inside construction or use the store
- **Guard test:** start with a delayed constructor, assert version registered
- **Families:** F-CHECK-THEN-CREATE
- **Evidence:** 1115 CSV #2

#### RC-15 - Check-then-act on in-app exclude (race when deciding whether to show)
- **Status:** FIXED 2023-06
- **Symptom:** in-app shown or skipped wrongly
- **Root cause:** checkExistingInAppNotifications racing with evaluation
- **Signature in a diff:** re-ordering of eligibility checks around async state
- **Fix pattern:** reorder the check
- **Guard test:** two triggers at once
- **Families:** F-CHECK-THEN-CREATE
- **Evidence:** #428, SDK-3041

#### RC-16 - Blocking call placed on the per-account serial queue
- **Status:** FOUND in review (1137)
- **Symptom:** all events/profile/in-app evaluation delayed (GAID fetch without timeout)
- **Root cause:** Play Services call inside the serial queue
- **Signature in a diff:** `postAsyncSafely` lambda containing a blocking/timed call (future.get, GAID, network, sleep)
- **Fix pattern:** run on IO with a timeout, post the result back
- **Guard test:** assert the serial queue is not held longer than N ms
- **Families:** F-SERIAL-QUEUE-BLOCK, F-COROUTINE-SCOPE-OWNER
- **Evidence:** 1137 #1

#### JD-14 - Queued item shown after its gate changed (queue disabled/suspended between enqueue and pop; queue stops continuing)
- **Status:** FIXED in Leanplum Android SDK 6.0.0-beta4 (SDK-1827, SDK-1826) and LP PR 505 (SDK-1960); pattern applies to CleverTap in-app queue
- **Symptom:** Message queued while queue was paused, queue then set to Disable, but banner still displayed on pop; in other cases the queue did not continue after a dismiss. SDK-4290 (Unity): suspend/resume used around a purchase flow did not give reliable back-to-back in-apps.
- **Root cause:** SDK-1827: no check on queue status at pop time. SDK-1960 cause not stated.
- **Signature in a diff:** Dequeue/show path that evaluates suspend/discard/exclude/foreground only at enqueue time; showNextInApp without rechecking suspended state; early return that forgets to schedule the next item.
- **Fix pattern:** Recheck status at pop; ensure every exit path continues the queue.
- **Guard test:** Enqueue 2 in-apps, suspend, dismiss first, assert 2nd not shown; resume, assert shown once; ensure queue continues after dismiss, back press and button click.
- **Families:** F-BUSY-FLAG
- **Evidence:** SDK-1827, SDK-1826, SDK-1960, SDK-4290

#### JR-1 - startActivity / requestPermissions called off the main thread (RN default path) -> NPE in ViewGroup traversal
- **Status:** FIXED in clevertap-react-native 4.3.0 via UiThreadUtil.runOnUiThread (SDK-6004); core-side wrap was suggested in the ticket, merge not stated
- **Symptom:** Fatal NPE 'View.dispatchCancelPendingInputEvents() on a null object reference' in promptForPushPermission; 17 crashes/16 users in 7 days; user lands on Settings and app dies. Third report of the same crash since 2023 (SDK-3047, SDK-2918, SUC-121840).
- **Root cause:** Utils.navigateToAndroidSettingsForNotifications calls context.startActivity(intent) on the calling thread; React Native invokes it on a NativeModules background thread, so Activity.startActivityForResult walks the view tree racing the main thread's ViewGroup.mChildren mutation.
- **Signature in a diff:** New or moved code calling startActivity/startActivityForResult/ActivityCompat.requestPermissions/window or view APIs directly from a public SDK API with no main-thread hop (Utils.runOnUiThread or Handler(Looper.getMainLooper())).
- **Fix pattern:** Post the call to the main thread (Utils.runOnUiThread exists and no-ops when already on main); ticket also asks to audit PushPermissionHandler ActivityCompat.requestPermissions. Shipped fix was in the RN bridge with UiThreadUtil.runOnUiThread.
- **Guard test:** Call promptForPushPermission from a background thread (HandlerThread) with permission denied twice and assert startActivity runs on the main Looper (Robolectric: shadow looper thread check).
- **Families:** F-THREAD-AFFINITY
- **Evidence:** SDK-6004, SUC-137388, SDK-3047

#### JO-10 - renderPushNotification overwrites shared PushProviders renderer when core and template pushes arrive together
- **Status:** OPEN SDK-1515 (To Do, P2, old 2022; 2025 comment says re-run automation to see if still present)
- **Symptom:** Rare: two notifications at the same time (one template, one core): template push rendered as a normal push.
- **Root cause:** Ticket: coreState.getPushProviders().setPushNotificationRenderer(iNotificationRenderer) in CleverTapAPI#renderPushNotification mutates shared state; PushTemplateRenderer overwritten by CoreNotificationRenderer; ticket says method needs synchronising. Current status unverified. Repo still has setPushNotificationRenderer at CleverTapAPI.java:299, 3518, 3549.
- **Signature in a diff:** Per-call renderer stored into a shared PushProviders field before render; no synchronization/pass-by-parameter.
- **Fix pattern:** none yet. Proposed: synchronize renderPushNotification (better: pass renderer as parameter).
- **Guard test:** Concurrent renderPushNotification test with a core payload and a template payload; assert each rendered by its own renderer.
- **Families:** F-SHARED-COLLECTION
- **Evidence:** SDK-1515, SDK-1497

#### RC-17 - CTExecutors.postAsyncSafelyTask unsynchronized check-then-put
- **Status:** KNOWN, not fixed (develop: HashMap get/put; ported as getOrPut in the Kotlin migration)
- **Symptom:** Two racing first calls for one feature tag can build two single-thread executors, which breaks the one-queue ordering; a racing put on a HashMap can corrupt it.
- **Root cause:** Same shape as RC-01 (CleverTapInstanceStore.getOrCreate, fixed) but this sibling was never fixed. `postAsyncSafelyTasks` is a plain HashMap; `get(tag)`, then `new PostAsyncSafelyExecutor()`, then `put`, with no lock. Kotlin `getOrPut` on a HashMap is the same race.
- **Signature in a diff:** A plain HashMap/getOrPut/computeIfAbsent-less check-then-put of executors or per-tag state in CTExecutors or a similar registry.
- **Fix pattern:** ConcurrentHashMap + computeIfAbsent(tag) { PostAsyncSafelyExecutor() }.
- **Guard test:** 8 threads behind a CountDownLatch call postAsyncSafelyTask("x") and report their executor; assert exactly one distinct executor; repeat 200 times.
- **Families:** F-CHECK-THEN-CREATE, F-SHARED-COLLECTION
- **Evidence:** CAND-1 of the web-research pass; code read on develop and on the Kotlin migration branch

#### RC-18 - Task listener lists are half-synchronized
- **Status:** KNOWN, not fixed (develop: ArrayList; the Kotlin migration keeps plain lists)
- **Symptom:** ConcurrentModificationException or a lost listener if a listener is added or removed while the task runs or completes.
- **Root cause:** `successExecutables` / `failureExecutables` are plain ArrayLists. Only some entry points lock (on develop only `addOnFailureListener(Executor, ...)` is synchronized); the other add/remove methods and the loops in onSuccess/onFailure take no lock. Usually the task is built and executed on one thread, so likely PRE-EXISTING and MINOR.
- **Signature in a diff:** New add/remove-listener entry points on Task, or a caller that adds a listener after execute() from another thread.
- **Fix pattern:** One lock (or CopyOnWriteArrayList) for all list access; volatile task state.
- **Guard test:** One thread loops addOnSuccessListener/removeOnSuccessListener for 1 s while the task completes 1000 times; no exception, each listener called once.
- **Families:** F-SHARED-COLLECTION
- **Evidence:** CAND-2 of the web-research pass; code read on develop and on the Kotlin migration branch

#### RC-19 - Thread-id 'run inline' shortcut uses plain (and sometimes static) fields
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed
- **Symptom:** A wrong 'same thread' answer runs a task inline on the caller thread (possibly main) instead of the serial queue. The static copy in LocalDataStore is shared by all accounts. Needs a trace to prove; likely MINOR.
- **Root cause:** `EXECUTOR_THREAD_ID` is a plain `long`/`var Long` (no volatile) written on the executor thread and read on any thread: PostAsyncSafelyExecutor (instance), LocalDataStore (static, process-global in a per-account class), CTGeofenceTaskManager. Thread ids can also be reused after a thread dies. Related: in PostAsyncSafelyExecutor.submit(Callable) the inline path returns null for the Future, so a caller already on the executor thread gets a logged failure from Task.submitAndGetResult.
- **Signature in a diff:** `Thread.currentThread().id == <field>` compare, a new `executorThreadId` field, or a `static`/`companion` var holding a thread id.
- **Fix pattern:** Compare a volatile Thread reference or use a ThreadLocal, never an id; make it non-static.
- **Guard test:** Two LocalDataStore instances on two executors; run a task on each; assert the second is not run inline on the first thread.
- **Families:** F-SHARED-COLLECTION, F-PORT-LATENT-BUGS
- **Evidence:** CAND-3; docs/KotlinMigrationPublicSurface.md 'Possible latent bugs found during conversion' (the Kotlin migration)

#### RC-20 - Coroutine scope ownership: unpruned job queue, replaceable scope, runBlocking on the serial queue
- **Status:** KNOWN, not fixed (develop and the Kotlin migration branch)
- **Symptom:** The job queue of FileCleanupStrategyCoroutine grows for the life of the instance (MINOR to MEDIUM). A stale read of ContentFetchManager.scope can launch into a cancelled scope and drop a fetch. cancelAllResponseJobs() blocks the serial queue until the joined children end.
- **Root cause:** FileCleanupStrategyCoroutine builds `CoroutineScope(dispatchers.io()).launch {}` per call (no SupervisorJob, no handler) and adds each Job to a ConcurrentLinkedQueue that is never pruned; stop() only cancels. ContentFetchManager has a public `var parentJob` and a private non-volatile `var scope` replaced by resetScope(); cancelAllResponseJobs() does `runBlocking { parentJob.children.forEach { it.join() } }`, reached from LoginController.asyncProfileSwitchUser on the serial queue.
- **Signature in a diff:** A new `CoroutineScope(...)` per call, a `var` scope/job, a growing Job collection, or `runBlocking`/`join` reachable from postAsyncSafelyTask.
- **Fix pattern:** One stored scope with SupervisorJob and a name; prune finished jobs (invokeOnCompletion { jobs.remove(job) }); @Volatile or AtomicReference for a replaceable scope; never join on the serial queue.
- **Guard test:** Call clearFileAssets 1000 times with a fake provider; assert the job queue is empty afterwards. Latch test: handleContentFetch from 8 threads while another calls cancelAllResponseJobs(); no work launched into the old scope.
- **Families:** F-SERIAL-QUEUE-BLOCK, F-COROUTINE-SCOPE-OWNER
- **Evidence:** CAND-4; code read on develop and on the Kotlin migration branch

#### KM-11 - synchronized(this) inside an anonymous Callable locks the Callable, protecting nothing
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open); not fixed
- **Symptom:** The feature-flag and product-config init/fetch bodies are not mutually exclusive as the code reads; two runs can interleave on the controller state.
- **Root cause:** Inside `object : Callable<Boolean> { override fun call() { synchronized(this) {...} } }` `this` is the Callable, a new object per call. The Java original had the same flaw. Seen in CTFeatureFlagsController and CTProductConfigController (several sites).
- **Signature in a diff:** `synchronized(this)`, `@Synchronized` or `Mutex` inside an anonymous object, lambda or inner class that is created per call.
- **Fix pattern:** Lock the outer object (`this@CTFeatureFlagsController`) or a dedicated lock field; or run it on the serial queue.
- **Guard test:** Two init calls started together on two threads: the second waits (or is skipped) while the first runs.
- **Families:** F-SHARED-COLLECTION, F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md 'Possible latent bugs' (the Kotlin migration); RC-07

#### KM-12 - Racy repeated reads of a mutable id (deviceID read three times)
- **Status:** FIXED on the Kotlin migration head for ControllerManager._initializeInbox (open, not merged); the pattern stays a hunt
- **Symptom:** The inbox controller can be built from a guid that changed between reads, or from a null on the second read.
- **Root cause:** Java re-read `deviceInfo.getDeviceID()` three times while building the controller. The ported code reads once into a local. The doc section still lists it, so check other readers.
- **Signature in a diff:** Two or more reads of `deviceInfo.deviceID` / a volatile or lazily set id in one method.
- **Fix pattern:** Read once into a local, null-check it, use the local.
- **Guard test:** A fake DeviceInfo whose second read returns another id; assert the controller uses the first.
- **Families:** F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration); code read on the branch

#### KM-13 - Live mutable list handed out of a lock
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** Callers iterate ValidationResultStack.pendingValidationResults while pushValidationResult/pop mutate it: ConcurrentModificationException or a missed result.
- **Root cause:** `var pendingValidationResults = ArrayList<...>()` is a public property: it hands out the live list that the class only mutates under `pendingValidationResultsLock`.
- **Signature in a diff:** A getter or public/internal `var` returning an ArrayList/HashMap field that other methods change under a lock.
- **Fix pattern:** Return a copy made inside the lock, or keep the field private.
- **Guard test:** One thread pushes 1000 results while another reads the list; no exception.
- **Families:** F-SHARED-COLLECTION, F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration); RC-02

### persistence

#### PS-01 - 'Done' marker saved before the work
- **Status:** FOUND in review (1106)
- **Symptom:** a whole day of ND frequency reset skipped after one exception
- **Root cause:** `lastReset = today` persisted before the reset ran
- **Signature in a diff:** any lastX/migrated/sent/done flag written before the operation it guards
- **Fix pattern:** do the work, then persist
- **Guard test:** make the work throw; assert the marker is not set
- **Families:** F-PERSIST-ORDER
- **Evidence:** 1106 #3, SDK-3510

#### PS-02 - Good saved value overwritten by null/timeout
- **Status:** FOUND in review (1117)
- **Symptom:** push status becomes null/wrong after a timeout
- **Root cause:** refresh returns null on exception and is assigned over the last good value
- **Signature in a diff:** assignment of a possibly-null/failed result over a cached good value
- **Fix pattern:** keep the last good value; distinguish failed/timed-out/unsupported
- **Guard test:** timeout in the refresh; assert old value kept
- **Families:** F-PERSIST-ORDER
- **Evidence:** 1117 #1

#### PS-03 - Destructive delete on a transient failure
- **Status:** FOUND in review (1124)
- **Symptom:** restored in-app row deleted after a SQLite hiccup
- **Root cause:** get() returns null for 'no row', 'too big', 'cannot decrypt', 'bad JSON', exception
- **Signature in a diff:** `val x = store.get(); if (x == null) delete(...)`
- **Fix pattern:** delete only on permanent failure; return a result type
- **Guard test:** decrypt failure keeps the row
- **Families:** F-PERSIST-ORDER
- **Evidence:** 1124 #4

#### PS-04 - Cache overwritten by empty/partial/stub-only response
- **Status:** FOUND in review (1097)
- **Symptom:** display units vanish; no callback
- **Root cause:** cache always written even when the list is empty; CG-stub response clears cache; code outside the try block aborts delivery
- **Signature in a diff:** unconditional cache write/clear on response handling
- **Fix pattern:** write only when meaningful; keep calls inside the try; callback on clear
- **Guard test:** empty response keeps cache
- **Families:** F-PERSIST-ORDER, F-EMPTY-RESPONSE-NOT-CLEARED
- **Evidence:** 1097 #2, #3

#### PS-05 - Stale server state not removed (CS in-app)
- **Status:** IN PROGRESS (PR 1164 / SDK-6376)
- **Symptom:** in-app keeps showing after the server removed it
- **Root cause:** empty inapp_notifs_cs ignored; inapp_stale cleared counts but not the stored campaign
- **Signature in a diff:** response handlers that ignore empty lists or clear only counters
- **Fix pattern:** treat empty as authoritative; remove stored campaign
- **Guard test:** server sends empty list; assert store empty
- **Families:** F-PERSIST-ORDER, F-EMPTY-RESPONSE-NOT-CLEARED
- **Evidence:** SDK-6376, SDK-6376, SDK-3853, SDK-6102, SDK-6437

#### PS-06 - Serialization round-trip drops a field
- **Status:** FOUND in review (1138)
- **Symptom:** identityTypes lost when an instance is rebuilt from toJSONString
- **Root cause:** JSON constructor reads a field toJSONString does not write
- **Signature in a diff:** new field added to the JSON constructor or toJSONString but not both
- **Fix pattern:** write and read the same fields; add a round-trip test
- **Guard test:** toJSONString -> constructor -> equals
- **Families:** F-ROUNDTRIP
- **Evidence:** 1138 #7

#### PS-07 - Migration/encryption failure leaves flag wrong; OOM on big strings
- **Status:** FIXED
- **Symptom:** flag inconsistent; OutOfMemory on migration
- **Root cause:** error not handled; very large string encrypted in one go
- **Signature in a diff:** encrypt/decrypt or migrate of unbounded data in one call
- **Fix pattern:** guard sizes, catch OOM at the boundary, keep flag consistent
- **Guard test:** migrate a huge value; assert flag state
- **Families:** F-PERSIST-ORDER, F-OOM-UNBOUNDED
- **Evidence:** SDK-3510, SDK-5161

#### PS-08 - Whole in-app queue serialised+encrypted+Base64 as one string (OOM, Error kills thread)
- **Status:** FIXED 8.6.0
- **Symptom:** OutOfMemoryError killing the executor thread
- **Root cause:** unbounded queue as one string; Task catches Exception only
- **Signature in a diff:** unbounded collection -> one big String/JSON; catch of Exception where an Error can occur
- **Fix pattern:** catch OOM in save/read, drop the queue, report
- **Guard test:** huge queue save
- **Families:** F-OOM-UNBOUNDED
- **Evidence:** SDK-6258 (PR 1127), SDK-6121

#### PS-09 - UPSERT unsupported on SQLite < 3.24 (API 23-29)
- **Status:** FIXED 8.4.0
- **Symptom:** inbox silently empty on older devices; error logged at verbose
- **Root cause:** UPSERT needs SQLite 3.24
- **Signature in a diff:** `ON CONFLICT ... DO UPDATE`, window functions, RETURNING in SQL; insertWithOnConflict assumptions
- **Fix pattern:** UPDATE then INSERT
- **Guard test:** run on API 23-29 emulator
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-5955 (PR 1041)

#### JD-6 - Local profile cache format differs by API path ($set stored for some, arrays/$incr/$add/dates stored differently)
- **Status:** DONE (SDK-3806, fix details not stated; one comment says approval of the historical-context owner was awaited)
- **Symptom:** Multi-valued user attributes stored incorrectly in the DB: onUserLogin/pushProfile saved with $set; setMultiValuesForKey/addMultiValuesForKey stored as plain array; $incr and $add never saved; date fields saved with a $D_ prefix.
- **Root cause:** Code walkthrough in ticket: each entry point writes the local profile in its own format. $set is only needed on the wire, not in the local store.
- **Signature in a diff:** A new profile-mutation entry point (or edit to an existing one) that writes to the local profile/DB without going through the shared normalisation, or that persists the wire command ($set/$add/$incr/$D_) instead of the resulting value.
- **Fix pattern:** Not stated.
- **Guard test:** For every profile API (push, multi-value add/set/remove, increment/decrement, date) assert local-cache value after call equals value after a restart and equals value sent minus the command wrapper.
- **Families:** F-ROUNDTRIP
- **Evidence:** SDK-3806

#### JR-5 - Inbox v2 on-demand fetch latches 'disabled for session' on any non-200 (only 403 is a disable signal)
- **Status:** Won't Do (SDK-6097, Rejected); ticket states not fixed at corev8.4.1 HEAD and proposes a 403-only fix. Local checkout still has the blanket else->Disabled branch.
- **Symptom:** After one transient 500/401/gateway error the inbox never fetches again until process restart; pull-to-refresh silently does nothing. iOS additionally lets a failed delete disable fetch.
- **Root cause:** InboxFetchCall maps every non-200 to CallResult.Disabled; InboxV2Fetcher sets disabledForSession=true with no reset path (not even onUserLogin). InboxDeleteCall has the same misclassification but the coordinator discards it.
- **Signature in a diff:** A permanent in-memory kill flag set from a broad status class (else ->, !isSuccessful, code != 200) instead of the one definitive code (403 API_NOT_ENABLED_FOR_ACCOUNT); no reset on login.
- **Fix pattern:** Proposed: 403 -> Disabled, else -> existing CallResult.HttpError (retryable); same in InboxDeleteCall; clear the session flag on onUserLogin.
- **Guard test:** Fake CtApi returning 500 then 200 for sendInboxFetch: assert second fetch is attempted; 403 asserts disabled; login clears it.
- **Families:** F-BUSY-FLAG
- **Evidence:** SDK-6097, SUC-137591

#### JO-5 - Empty inapp_notifs_ss list ignored: saved server-side in-app metadata never cleared
- **Status:** OPEN SDK-6437 (To Do, P2)
- **Symptom:** Server sends inapp_notifs_ss:[]; phone keeps old SS metadata (unknown-duration and in-action lists) and EvaluationManager keeps evaluating campaigns that no longer exist. Server still decides final show, so impact lower than SDK-6376.
- **Root cause:** Ticket: InAppResponse.handleServerSideInAppsMeta saves each list only when hasUnknownDurationInApps()/hasInActionInApps() is true. 7.6.0-7.7.1 saved whenever key present; 7.8.0+ affected (since split into two lists).
- **Signature in a diff:** Persisting a list only inside an 'if (!empty)' guard when the response key is present; no distinction between key missing (keep) and key present-but-empty (clear); no content-fetch guard.
- **Fix pattern:** none yet. Proposed: when key present save both lists even if empty; when missing keep; check whether content fetch responses can carry the key and ignore for them (as SDK-6376 does for CS).
- **Guard test:** Unit tests: empty list clears stored, missing key keeps, content-fetch response ignored.
- **Families:** F-EMPTY-RESPONSE-NOT-CLEARED
- **Evidence:** SDK-6437, SDK-6376

#### JO-12 - Negative wzrk_ttl stored in DB as ms + 5 days, read back as seconds (never cleaned up)
- **Status:** OPEN SDK-1773 (To Do, P2, 2022)
- **Symptom:** If wzrk_ttl is negative, TTL stored as currentTimeMillis + 5 days, then read as seconds at cleanup so expiry is ~5000 days away; rows never cleaned, DB grows.
- **Root cause:** Ticket: PushProviders#triggerNotification stores wzrk_ttl or now(s)+345600; DBAdapter#storePushNotificationId fallback uses milliseconds. Repo now has PushNotificationDAO.storePushNotificationId(id, ttlInSeconds) so the ticket text may be partly stale; current behaviour unverified.
- **Signature in a diff:** Mixed units (ms vs seconds) in TTL/expiry computations written to or read from the DB.
- **Fix pattern:** none yet. Proposed: store seconds consistently.
- **Guard test:** storePushNotificationId with negative ttl then cleanup removes it.
- **Families:** F-ROUNDTRIP
- **Evidence:** SDK-1773

### anr

#### AN-01 - InstallReferrer binder calls on main thread
- **Status:** FIXED 8.0.0
- **Symptom:** ANR in ActivityLifeCycleManager
- **Root cause:** startConnection/endConnection called on main in the disconnect callback
- **Signature in a diff:** InstallReferrerClient or other binder calls inside lifecycle/callback code
- **Fix pattern:** move to postAsyncSafely/ioTask
- **Guard test:** StrictMode run
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** #883, SDK-5542, #106, SDK-2293

#### AN-02 - Eager dereference of lazy @WorkerThread CtApi (SharedPrefs on main, Direct Boot)
- **Status:** FIXED (8.2.0 regression)
- **Symptom:** ANR and IllegalStateException before user unlock
- **Root cause:** Inbox v2 wiring touched CtApi (SharedPrefs, DeviceCachedInfo window size) on main
- **Signature in a diff:** factory/constructor code that reads a lazy object created for background use
- **Fix pattern:** keep CtApiWrapper lazy, use only in workers
- **Guard test:** boot-aware app, StrictMode
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** SDK-5947, SDK-3717

#### AN-03 - Disk/prefs/DB work on main in init (FileResourceProvider, InAppFCManager, ctVariables, repo)
- **Status:** FIXED 7.4.0 and earlier
- **Symptom:** StrictMode violations, ANR at getDefaultInstance
- **Root cause:** constructors and counts read on the caller thread
- **Signature in a diff:** new SharedPreferences/File/DB access in getCoreState, constructors, lifecycle callbacks
- **Fix pattern:** move to IO/serial queue; singleton init on IO
- **Guard test:** StrictMode
- **Families:** F-MAIN-THREAD-INIT, F-MAIN-THREAD-WEBVIEW
- **Evidence:** #679, #669, #156, #35, #666, SDK-3925, SDK-4504, SDK-4215, SDK-3530, SDK-1970, SDK-934, SDK-3875, SDK-3513, SDK-4139, SDK-4377

#### AN-04 - Heavy static initialiser (SimpleDateFormat in Constants)
- **Status:** FIXED
- **Symptom:** class-init ANR
- **Root cause:** unused static SimpleDateFormat initialiser
- **Signature in a diff:** heavy `static {}`/`object` init on the startup path
- **Fix pattern:** delete/lazy it
- **Guard test:** —
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** SDK-2328

#### AN-05 - `synchronized` on ActivityLifecycleCallback.register + logging
- **Status:** FIXED
- **Symptom:** ANR trace on register
- **Root cause:** synchronized keyword on a main-reachable method
- **Signature in a diff:** synchronized on a method main can reach
- **Fix pattern:** remove synchronized
- **Guard test:** —
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** #784, SDK-3630

#### AN-06 - Push parse/render on receiver/main thread
- **Status:** FIXED (several)
- **Symptom:** ANR in CTFirebaseMessagingReceiver / FcmNotificationParser / RenderMax
- **Root cause:** parse+render inside onReceive; future not returned
- **Signature in a diff:** heavy work or blocking get inside a receiver/FCM service
- **Fix pattern:** render via executor, return a Future, bounded
- **Guard test:** simulated slow image
- **Families:** F-RECEIVER-BUDGET
- **Evidence:** #771, #678, #677, #397, SDK-2667, SDK-2938, SDK-4128, SDK-4032

#### AN-07 - Work on main inside CTBackgroundJobService / onPause
- **Status:** FIXED (job service later removed)
- **Symptom:** ANR in background job
- **Root cause:** work on main in a JobService; onPause moved to bg then reverted
- **Signature in a diff:** job/service doing work on main
- **Fix pattern:** executor; keep onPause on main as before
- **Guard test:** —
- **Families:** F-RECEIVER-BUDGET
- **Evidence:** #327, #158, #221, SDK-3713

#### AN-08 - Heavy work during init via DeviceID callback (CtApi eager)
- **Status:** FIXED 6.2.0
- **Symptom:** ANR at instance creation
- **Root cause:** CtApi initialised eagerly during DeviceID callback
- **Signature in a diff:** eager init inside a callback delivered on main
- **Fix pattern:** lazy init
- **Guard test:** —
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** SDK-3717

#### AN-09 - Per-event/hot-path cost: sequential timed reads, GAID on serial queue
- **Status:** FOUND in review (1117, 1137)
- **Symptom:** slow header build; delayed events
- **Root cause:** 11 sequential 500 ms reads; GAID fetch on serial queue
- **Signature in a diff:** timed/blocking reads chained on one thread
- **Fix pattern:** parallelise or cache; run on IO
- **Guard test:** —
- **Families:** F-SERIAL-QUEUE-BLOCK
- **Evidence:** 1117 #5

#### JO-2 - HTML in-app WebView constructed and HTML loaded on main thread inside fragment onCreateView/onViewCreated
- **Status:** OPEN SDK-6325 (To Do, P1)
- **Symptom:** ~147 ANR events/133 users in 30 days (a customer app, 8.4.1): InAppNotificationActivity onStart->onResume ~12.9s on low-end devices; first WebView in process cold-starts Chromium. ANR is reported against the activity underneath.
- **Root cause:** Ticket: CTInAppBaseFullHtmlFragment.displayHTMLView does new CTInAppWebView(requireContext()) and loadInAppHtml->loadDataWithBaseURL synchronously on main; try/catch guards exceptions not latency. Still present at 8.6.0. SDK-6282 added lockDownLocalAccess() in CTInAppWebView init (more work in same frame).
- **Signature in a diff:** Diff adding more synchronous work (WebView settings, JS bridge, CleverTapAPI.instanceWithConfig, large HTML processing) to CTInAppBaseFullHtmlFragment.onCreateView/onViewCreated/displayHTMLView or CTInAppWebView init.
- **Fix pattern:** none yet. Proposed: warm WebView provider off critical path (WebViewCompat.startUpWebView or throwaway WebView on idle slot) before queueing HTML in-app; split construction and load across frames. WebView must stay on UI thread.
- **Guard test:** Instrumented timing test: first HTML in-app show with cold WebView; StrictMode/ANR watchdog budget on onStart.
- **Families:** F-MAIN-THREAD-WEBVIEW
- **Evidence:** SDK-6325, SUC-138179, SDK-6282

### lifecycle

#### LC-01 - Process-death restore: recreated fragment hits lateinit before orphan removal
- **Status:** FIXED 8.6.0
- **Symptom:** crash after process kill with an in-app on screen
- **Root cause:** fragment saved by Android recreated in new process; in-memory in-app gone
- **Signature in a diff:** in-app activity/fragment onCreate/onCreateView using lateinit or in-memory state; restore path without try/catch
- **Fix pattern:** pass null to super.onCreate when missing; wrap restore; WeakReference to activity; show restored in-app on main
- **Guard test:** am kill the process while an in-app is shown
- **Families:** F-PROCESS-DEATH
- **Evidence:** SDK-6301 (PR 1128)

#### LC-02 - TransactionTooLargeException: whole in-app parceled into Intent extras
- **Status:** FIXED 8.6.0
- **Symptom:** crash launching a large custom-HTML in-app
- **Root cause:** CTInAppNotification (HTML) written to a Parcel twice
- **Signature in a diff:** putExtra/Bundle of a large object (HTML, JSON list, whole config)
- **Fix pattern:** pass the id only, look up in memory, finish quietly on process death
- **Guard test:** large HTML in-app launch
- **Families:** F-OOM-UNBOUNDED, F-PROCESS-DEATH
- **Evidence:** #1120, SDK-6299 (PR 1122)

#### LC-03 - CTInboxActivity NPE without configBundle / getCoreState null in onDestroy
- **Status:** FIXED partly; guard reverted (0d6b513ed)
- **Symptom:** crash opening inbox without extras
- **Root cause:** onCreate/onDestroy dereference cleverTapAPI/getCoreState without null guard
- **Signature in a diff:** Activity using config/instance extras without a null path
- **Fix pattern:** InAppNotificationActivity pattern: throw, catch, finish(), guard onDestroy
- **Guard test:** start activity with no extras
- **Families:** F-PROCESS-DEATH, F-BAD-INPUT
- **Evidence:** #864, SDK-6280

#### LC-04 - Fold/rotation: dimensions computed once at start
- **Status:** FIXED 9.0.0
- **Symptom:** push primer / half-interstitial crash or cut off after fold
- **Root cause:** layout assumed screen size at app start
- **Signature in a diff:** cached display metrics reused at layout time
- **Fix pattern:** compute at layout time; bounds from available height
- **Guard test:** fold/unfold, rotate
- **Families:** F-PROCESS-DEATH
- **Evidence:** SDK-6328, SDK-6342

#### LC-05 - HTML banner overlay not torn down; double dismiss (window leak)
- **Status:** FIXED 8.4.1
- **Symptom:** WindowLeaked, double didDismiss
- **Root cause:** overlay not removed on Activity destroy
- **Signature in a diff:** WindowManager.addView without lifecycle teardown/one-shot dismiss
- **Fix pattern:** ActivityLifecycleCallbacks teardown, finishDismiss once
- **Guard test:** destroy the Activity with the overlay shown
- **Families:** F-CONTEXT-LEAK, F-THREAD-AFFINITY
- **Evidence:** SDK-5977 (PR 1046)

#### LC-06 - Dismiss callback and alert template crash on rotation
- **Status:** FIXED 6.x
- **Symptom:** crash on rotation
- **Root cause:** onBackPressed/dismiss handling
- **Signature in a diff:** dismiss callback logic changes
- **Fix pattern:** —
- **Guard test:** rotate during alert in-app
- **Families:** F-PROCESS-DEATH
- **Evidence:** SDK-3915, SDK-334

#### LC-07 - Inbox video: container shown next to another row, state tied to row, resume after rotation
- **Status:** FIXED 8.5.0 / 9.0.0
- **Symptom:** old video container visible; no autoplay on tab switch
- **Root cause:** detach left container visible; view cache reused without rebind
- **Signature in a diff:** per-row player state, rebinding assumptions
- **Fix pattern:** removeVideoView() on detach; play on pager idle + retry after layout; save/restore position
- **Guard test:** scroll away and back, switch tab, rotate
- **Families:** F-CONTEXT-LEAK
- **Evidence:** SDK-6324, SDK-5999, SDK-5584, #1096, #1133

#### LC-08 - Activity context retained by CleverTapAPI instance (leak)
- **Status:** FIXED
- **Symptom:** Activity leak (LeakCanary, Android 14)
- **Root cause:** Activity/Fragment context passed to instanceWithConfig and retained
- **Signature in a diff:** `instanceWithConfig(activity|context, ...)` without getApplicationContext()
- **Fix pattern:** pass applicationContext at every resolution site
- **Guard test:** LeakCanary after rotation
- **Families:** F-CONTEXT-LEAK
- **Evidence:** #781, #21, SDK-6254 (0d6b513ed kept)

#### LC-09 - Activity nulled on session timeout -> push primer NPE
- **Status:** FIXED
- **Symptom:** NPE in push primer / stale activity in webview primer
- **Root cause:** setCurrentActivity(null) on timeout
- **Signature in a diff:** code that nulls or caches the current Activity
- **Fix pattern:** stop nulling on timeout; pass the activity explicitly
- **Guard test:** push primer after session timeout
- **Families:** F-CONTEXT-LEAK
- **Evidence:** SDK-3091

#### LC-10 - Restore path diverges from normal show path
- **Status:** FOUND in review (1124)
- **Symptom:** restored in-app dropped instead of queued; permission listeners not notified; fixed 4 s timeout repeats
- **Root cause:** restore branch rewritten instead of reusing showInApp/displayNotification
- **Signature in a diff:** a second code path that shows an in-app
- **Fix pattern:** compare restore vs normal line by line; one shared path
- **Guard test:** restore while another in-app is showing
- **Families:** F-PROCESS-DEATH, F-BUSY-FLAG, F-DEFERRED-PATH-PARITY
- **Evidence:** 1124 #1-#3

#### LC-11 - Impression fires again on rotation/restore
- **Status:** KNOWN (team decision)
- **Symptom:** duplicate Notification Viewed
- **Root cause:** onViewCreated -> didShow every time
- **Signature in a diff:** didShow/Viewed in a lifecycle callback without a per-display guard
- **Fix pattern:** per-display guard
- **Guard test:** rotate
- **Families:** F-PROCESS-DEATH, F-BUSY-FLAG, F-EVENT-TRUTH
- **Evidence:** 1124 #7, #1120, SDK-3930

#### JD-12 - Fragment-based in-app committed into android.R.id.content when the host content container is gone
- **Status:** NOT CLEARLY FIXED: SDK-3536 'fixed in 6.1.0' then reported again and closed for lack of client response; SDK-1426 closed for inactivity
- **Symptom:** Rapido: IllegalArgumentException 'No view found for id (android:id/content) for fragment CTInAppNativeInterstitialImageFragment' while the host navigated; earlier 'RuntimeException: Window couldn't find content container view' in InAppNotificationActivity on Android 6 (Vivo Y53).
- **Root cause:** not stated in ticket - HYPOTHESIS: fragment transaction executed after the host activity swapped/removed its content view (in-app shown on one screen while app navigates to another).
- **Signature in a diff:** Fragment add/replace into android.R.id.content from a possibly stale Activity reference, commit() instead of a state-checked commit, or showing in-app without checking activity is resumed and not finishing.
- **Fix pattern:** Not stated.
- **Guard test:** Show a native interstitial and immediately navigate/replace the host content; also run on API 23.
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-3536, SDK-1426, SUC-123827

#### JR-6 - Delayed/pending in-app shown after suspend or discard (state not re-checked at show time on the main thread)
- **Status:** FIXED in core 7.7.0 per linked release task SDK-5335 (SDK-5252: discardInApps(boolean) overload plus discarded check on main thread just before showing); SDK-4480 (pending in-app ignoring suspend) FIXED, version not stated
- **Symptom:** Mobikwik: moving from screen A (in-apps allowed) to B (discard) still rendered the in-app on B (70-80% worked); pending queued in-app displayed although rendering was suspended on button tap/dismiss of the first.
- **Root cause:** prepareNotificationForDelay in InAppController hops threads so the discard state is read before the hop and not at display time; pending-queue path displays directly without checking the rendering status.
- **Signature in a diff:** A deferred/queued/posted show path (Handler.post, delayed schedule, pending list pop) that evaluates inAppState / suspended only before the hop or not at all.
- **Fix pattern:** Add discardInApps(discardInAppIfVisible) and re-check the DISCARDED/suspended state on the main thread immediately before showing; pending notifications also check suspend status.
- **Guard test:** Queue two in-apps, suspend on dismiss of the first, assert second is not shown; discard between schedule and delayed show, assert dropped.
- **Families:** F-DEFERRED-PATH-PARITY
- **Evidence:** SDK-5252, SDK-4480, SDK-5335

#### JR-7 - App Launched in-app dropped when no Activity reference yet; later in-apps queue behind it forever
- **Status:** FIXED (version not stated; SDK-4388, LP wrapper context)
- **Symptom:** Kill app before a push arrives, reopen: App Launched in-app not displayed; the next in-app logs 'In App already displaying, queueing this In App' and never shows.
- **Root cause:** InAppController.showInApp throws IllegalStateException 'Current activity reference not found' (activity not yet registered because a wrapper tracked an event before App Launched / Leanplum callback timing); the busy flag stays set so later in-apps queue.
- **Signature in a diff:** Show path that returns/throws on missing current activity without clearing the 'currently displaying' flag or re-queuing for the next activity resume.
- **Fix pattern:** not stated in ticket; HYPOTHESIS: reset the displaying flag on the failed show and retry when an activity is registered.
- **Guard test:** Fire notificationReady with no current activity, then register an activity and a second in-app; assert both eventually show.
- **Families:** F-DEFERRED-PATH-PARITY
- **Evidence:** SDK-4388

#### JO-6 - onActivityResumed returns early when no instances exist, so current activity is never remembered (in-app and App Launched lost for later-created accounts)
- **Status:** OPEN SDK-6397 (To Do, P2); a linked PR is shown MERGED in Jira dev panel, ticket status not updated
- **Symptom:** App with no default account creates account B in code after first screen resumed: in-app fails with IllegalStateException 'Current activity reference not found' (InAppController.showInApp) and no App Launched event is queued. Works after Home and reopen. Typical for Flutter/RN.
- **Root cause:** Ticket: CleverTapAPI.onActivityResumed returns at 'Instances is null' before CoreMetaData.setCurrentActivity(activity) and before ActivityLifeCycleManager.activityResumed for any later instance. Verified on 8.6.0.
- **Signature in a diff:** Early return placed before CoreMetaData.setCurrentActivity / activityResumed in lifecycle callbacks; new per-instance init that assumes a resume already happened.
- **Fix pattern:** Proposed (not tested): remember current activity before early return, or run activityResumed for a newly created instance when a screen is already resumed. A PR is MERGED per Jira development field (details not verified).
- **Guard test:** Instrumented: no manifest account, resume activity, then instanceWithConfig + in-app response must show and App Launched must queue.
- **Families:** F-LATE-INSTANCE-STATE
- **Evidence:** SDK-6397, SDK-6231

#### JO-14 - Variables callbacks not fired for first defineVariables before fetch
- **Status:** OPEN SDK-4532 (To Do, P2)
- **Symptom:** CleverTapVariablesChangedAndNoDownloadsPending and OneTime variant are not called when variables are defined first after app start and before fetchVariables; start working after fetch. iOS calls both.
- **Root cause:** not stated in ticket. HYPOTHESIS: callbacks are only dispatched from the fetch response path, not on first define.
- **Signature in a diff:** Changes to variable callback registration/dispatch that gate on a fetch having completed.
- **Fix pattern:** none yet.
- **Guard test:** define variables, register callback, no fetch; assert callback fires once.
- **Families:** F-LATE-INSTANCE-STATE
- **Evidence:** SDK-4532

### memory

#### LC-12 - OOM/crash with large image in InAppNotificationActivity
- **Status:** FIXED 2024-09
- **Symptom:** crash on large image
- **Root cause:** image decoded at full size
- **Signature in a diff:** bitmap decode/set without downsampling
- **Fix pattern:** downscale
- **Guard test:** big image payload
- **Families:** F-OOM-UNBOUNDED
- **Evidence:** #665

#### LC-13 - RemoteViews bitmap budget exceeded -> notification dropped
- **Status:** BY DESIGN (documented)
- **Symptom:** carousel 3x1024x512 notification removed by the OS
- **Root cause:** bitmap size x count over the RemoteViews limit
- **Signature in a diff:** new/larger bitmaps in notification layouts
- **Fix pattern:** downsample; cap counts
- **Guard test:** logcat 'Removed too large RemoteViews'
- **Families:** F-OOM-UNBOUNDED, F-PUSH-TEMPLATE
- **Evidence:** carousel RemoteViews size-limit device test, SDK-3382, SDK-6374

#### JO-7 - In-app image/GIF caches never freed on background; no onTrimMemory hook; broad consumer keep attributes
- **Status:** OPEN SDK-6374 (To Do, P2, reclassified as feature request)
- **Symptom:** Google Play memory/bitmap requirements gap (a customer app, core 8.1.0): in-memory LRU for in-app images stays after app backgrounds. Not a crash.
- **Root cause:** Ticket: CTCaches singleton with memory sized max(heap/32, 20MB); freeInMemory() defined in Memory implementations (InAppImageMemoryV1, InAppGifMemoryV1, FileMemoryV2) but has zero call sites; no onTrimMemory/ComponentCallbacks2 in core. consumer-rules.pro applies -keepattributes app-wide. Anti-regression noted: keep -dontwarn com.clevertap.android.sdk.** and the Room keep rule (SDK-6284).
- **Signature in a diff:** New long-lived static caches or bitmap holders with no release path; removal of the Room RoomDatabase keep rule or -dontwarn when narrowing consumer rules; package-wide keeps added.
- **Fix pattern:** none yet. Proposed: call freeInMemory on all three memories on TRIM_MEMORY_UI_HIDDEN/background; move -keepattributes to library build rules.
- **Guard test:** Heap test: show image in-app, background, trim, assert cache size zero.
- **Families:** F-OOM-UNBOUNDED
- **Evidence:** SDK-6374, SUC-138286, SDK-6284

### crash

#### CR-01 - Invalid colour string in in-app payload
- **Status:** FIXED 7.7.0
- **Symptom:** StringIndexOutOfBounds in in-app fragments
- **Root cause:** colour parsed without validation
- **Signature in a diff:** Color.parseColor/substring on payload strings without validation
- **Fix pattern:** validate and fall back
- **Guard test:** payload with bad colour
- **Families:** F-BAD-INPUT
- **Evidence:** #888

#### CR-02 - Null/uninitialised inbox/in-app/listener used
- **Status:** FIXED
- **Symptom:** NPE on inbox APIs before init, null listeners, null jsonObj on click
- **Root cause:** missing null/ordering guards
- **Signature in a diff:** API that dereferences a sub-controller without a null guard
- **Fix pattern:** guard + log
- **Guard test:** call before init
- **Families:** F-BAD-INPUT, F-VARIANT-NULLABLE
- **Evidence:** #198, #41, #134, #66, #64, #93, SDK-3422, SDK-2603, SDK-3795, MC-1881, SDK-3509

#### CR-03 - Wrong type from server (Int vs String, Int vs Long, Double vs Long)
- **Status:** FIXED
- **Symptom:** ClassCastException / parse issues, `ti` only when minified
- **Root cause:** type assumptions on JSON values
- **Signature in a diff:** `getInt/getString` or casts on server JSON without type tolerance
- **Fix pattern:** tolerant parsing
- **Guard test:** payload variants
- **Families:** F-BAD-INPUT
- **Evidence:** #654, SDK-4246, SDK-3328

#### CR-04 - Parcel unmarshalling / CREATOR stripped in release
- **Status:** FIXED
- **Symptom:** BadParcelableException in release
- **Root cause:** R8 stripped Parcelable CREATOR
- **Signature in a diff:** new Parcelable class without consumer keep
- **Fix pattern:** consumer proguard keep CREATOR
- **Guard test:** release build run
- **Families:** F-R8-REFLECTION, F-BAD-INPUT
- **Evidence:** #421

#### CR-05 - Custom/preview payload can crash or drive UI
- **Status:** FIXED then policy reverted
- **Symptom:** app crash on tapping hostile Send Test preview
- **Root cause:** untrusted JSON used without bounds
- **Signature in a diff:** untrusted payload size/depth not capped
- **Fix pattern:** trusted copy at arrival, bounded reader, 64 KB cap
- **Guard test:** oversized preview
- **Families:** F-OOM-UNBOUNDED, F-SECURITY-HYGIENE, F-BAD-INPUT
- **Evidence:** SDK-6282

#### JD-1 - Class removed/renamed while a persisted JobScheduler job still points at it (CTBackgroundJobService ClassNotFoundException after upgrade)
- **Status:** FIXED (SDK-3713 'Disable CTBackgroundJobService to prevent crashes'; release version not stated in SDK-3699)
- **Symptom:** App updated from SDK 6.0.0 or below to 6.1.1 crashed in the background with 'Unable to create service ...pushnotification.amp.CTBackgroundJobService: ClassNotFoundException'. P1 (SUC-124349). Once per user, user sees 'app stopped' dialog.
- **Root cause:** Push Amplification edge case: user updates the app but does not launch it within pingFrequency (default 4h); the job scheduled by the old SDK is not cancelled, and the class no longer exists in the new SDK (SDK-3699 comment).
- **Signature in a diff:** A diff deletes/renames a Service, Receiver, Worker or job class (or its manifest entry) that older SDK versions registered with JobScheduler / AlarmManager / WorkManager / PendingIntent, without a one-time migration that cancels the old schedule on first launch of the new version.
- **Fix pattern:** Workaround for the client: disable the service in the manifest (android:enabled=false, tools:ignore=MissingClass). SDK side: SDK-3713 disables CTBackgroundJobService.
- **Guard test:** Install old SDK build, let it schedule the job, upgrade in place to the new build, do not open the app, fire the job (adb shell cmd jobscheduler run) and assert no crash.
- **Families:** F-PERSISTED-SCHEDULE-ORPHAN
- **Evidence:** SDK-3699, SUC-124349, SDK-3713, SDK-3696 (6.1.1 hotfix)

#### JD-2 - ACTION_CLOSE_SYSTEM_DIALOGS broadcast on Android 12+ throws SecurityException
- **Status:** CLOSED as Done after investigation (SDK-3878, SDK-3509); no code change recorded in tickets
- **Symptom:** Dream11: 'SecurityException: Permission Denial: android.intent.action.CLOSE_SYSTEM_DIALOGS broadcast ... requires android.permission.BROADCAST_CLOSE_SYSTEM_DIALOGS', 40,929 crash events / 4,948 users on Oppo CPH2269 Android 12 (SDK-3878); 376 events/95 users earlier (SDK-3509). P1.
- **Root cause:** Apps targeting Android 12+ cannot send this broadcast. Reporter listed senders: PushTemplateReceiver, CTPushNotificationReceiver, FiveIconBigContentView, FiveIconSmallContentView. SDK team replied the SDK calls are version-checked and the stack trace had no CleverTap frames; root cause not established in the ticket (suggested OEM-specific).
- **Signature in a diff:** Any added sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)) without an SDK_INT < S guard (and a try/catch), or removal of such a guard. HYPOTHESIS from current source: CTPushNotificationReceiver has the guard commented out (/*VERSION.SDK_INT < VERSION_CODES.S && */) and CTNotificationIntentService and PushTemplateReceiver (2 sites) send it unguarded.
- **Fix pattern:** Not stated. Reporter's tip: gate the broadcast on Android < 12.
- **Guard test:** Robolectric/instrumented: set SDK_INT=31, click notification body and action buttons of five-icon/rating templates, assert no SecurityException and drawer still closes via other means.
- **Families:** F-OS-GATED-API
- **Evidence:** SDK-3878, SDK-3509, SUC-125042

#### JD-9 - Push Primer half-interstitial: button click handler dereferences a null action
- **Status:** FIXED (SDK-4028, 7.0.1)
- **Symptom:** After 6.2.1 -> 7.0.0 the Allow button of a half-interstitial Push Primer did not show the OS permission dialog (Alert type worked). Log: NPE 'CTInAppAction.getType() on a null object reference'.
- **Root cause:** didClick() ran even though the action is null for Push Primer in-apps (stated in comment).
- **Signature in a diff:** Refactor of button click/action handling (CTInAppAction) that reads action.type without a null check, or that moves the push-permission branch after a generic action handler.
- **Fix pattern:** Fixed in 7.0.1. Manager remark: more testing needed for such variants.
- **Guard test:** Matrix test: every in-app type (alert, half-interstitial, interstitial, cover, header/footer) x Push Primer with and without action; click each button.
- **Families:** F-VARIANT-NULLABLE
- **Evidence:** SDK-4028

#### JR-8 - Custom FCM handler path: CTFcmMessageHandler.createNotification does not render because CleverTapAPI instance is null
- **Status:** FIXED (version not stated; SDK-5370)
- **Symptom:** createNotification(context, message) called from the app's own FirebaseMessagingService logs 'FCM not rendering since cleverTapAPI is null' even though the SDK was initialised earlier in the process.
- **Root cause:** not stated in ticket; HYPOTHESIS: the handler resolves the instance via a lookup keyed by account id/default that is not yet populated on the FCM thread (see RC-01 duplicate/first-init family).
- **Signature in a diff:** Push render path resolving CleverTapAPI by default/accountId lookup and bailing with a log when null, without creating or waiting for the instance.
- **Fix pattern:** not stated in ticket.
- **Guard test:** Call CTFcmMessageHandler().createNotification in a fresh process before any app code touched CleverTapAPI; assert the notification is rendered.
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** SDK-5370, SUC-128960

#### JO-1 - InAppNotificationActivity depends on framework decor having android:id/content (no setContentView, setTheme override removed)
- **Status:** OPEN SDK-6145 (Blocked, P1)
- **Symptom:** Host app dies with 'Window couldn't find content container view' when an in-app launches InAppNotificationActivity on Android 15 (Motorola Edge 40 Neo, SDK 8.3.0). No SDK onCreate frame: decor inflation happens in performCreate before onCreate, so no try/catch can catch it.
- **Root cause:** Ticket: setTheme override removed in 7.8.0 (SDK-5365, PR #919) so the merged app manifest theme decides; the activity never calls setContentView and adds its fragment to android.R.id.content. Trigger (medium confidence per ticket): app manifest declares the activity with a different theme, or an OEM overlay.
- **Signature in a diff:** Diff that adds/keeps fragment attach to android.R.id.content in a theme-dependent activity, removes theme forcing, or reintroduces a setTheme(int) override (which brings back AbstractMethodError SDK-5365).
- **Fix pattern:** none yet. Proposed: activity owns content via setContentView(minimal container) and adds fragment to that id; optionally apply translucent theme before super.onCreate. Do NOT just restore setTheme override.
- **Guard test:** Robolectric/instrumented launch of InAppNotificationActivity with a theme lacking a content container (or manifest overlay with non-translucent theme) must not throw.
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-6145, SDK-5365, SUC-137733, PR #919

#### JO-8 - Push primer in-app JSON stores enum object InActionType.CLOSE instead of text 'close'
- **Status:** OPEN SDK-6422 (To Do, P2)
- **Symptom:** CTInAppNotification.jsonDescription for the push primer has buttons[].actions.type as an InAppActionType object. toString() looks fine; reading the value returns the enum. Flutter codec threw IllegalArgumentException (onShow event silently lost on master, crash on multi-instance branch). Other wrappers unchecked.
- **Root cause:** Ticket: CTLocalInApp.kt lines 74 and 90 do put(Constants.KEY_TYPE, InAppActionType.CLOSE) (since core 7.0.1, commit 3f86ac5d7). JSONObject.put(String,Object) keeps the object.
- **Signature in a diff:** JSONObject.put with an enum/domain object value for an in-app payload key instead of a String/primitive (also check KEY_TYPE at line 32 uses inAppType.type, which is text).
- **Fix pattern:** none yet. Proposed: put(KEY_TYPE, InAppActionType.CLOSE.toString()) after confirming toString gives 'close'. Flutter plugin already sanitizes (clevertap-flutter 9e97f36).
- **Guard test:** Unit test: CTLocalInApp JSON buttons[i].actions.get('type') is instance of String.
- **Families:** F-ROUNDTRIP
- **Evidence:** SDK-6422, SDK-6231

#### KM-01 - Java-to-Kotlin: roundToLong() throws on NaN where Math.round returned 0
- **Status:** FIX OPEN in the migration review fixes (open, not merged); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)
- **Symptom:** Every device-info read throws when screen width and density are 0 (NaN after the division); Java returned 0 and the SDK kept running.
- **Root cause:** DeviceInfo.toTwoPlaces became `(n * 100).roundToLong() / 100.0`. Kotlin `roundToLong()` throws IllegalArgumentException on NaN; Java `Math.round(NaN)` is 0.
- **Signature in a diff:** A port that replaces Math.round/Math.floor/(int) casts with roundToInt/roundToLong/toInt()/toLong() on a Double or Float that can be NaN or infinite.
- **Fix pattern:** Keep Java `Math.round(...)` (as the migration review fixes do, in a top-level internal function so it can be tested), or guard `isNaN()` first.
- **Guard test:** toTwoPlaces(Double.NaN) == 0.0 (DeviceInfoTwoPlacesTest in the migration review fixes).
- **Families:** F-PORT-SEMANTICS
- **Evidence:** the migration review fixes (M2); the Kotlin migration

#### KM-02 - Java-to-Kotlin: non-null parameter turns a null key into an NPE that drops a whole login
- **Status:** FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)
- **Symptom:** onUserLogin with a Java profile map holding a null key: the whole login is dropped (NPE is caught and logged); Java skipped only that key.
- **Root cause:** IdentityRepo.hasIdentity(key: String) became non-null. A Java caller can still pass null; Kotlin inserts a null check that throws before the body runs.
- **Signature in a diff:** A port of a Java method taking a value from a Map/JSON/Bundle/Intent (all can hold null) to a non-null Kotlin parameter, or `!!` on such a value.
- **Fix pattern:** Take `String?` and return the Java answer for null (`key != null && identitySet.contains(key)`, as in the migration review fixes).
- **Guard test:** hasIdentity(null) returns false for every IdentityRepo implementation; onUserLogin with a null key still logs the user in.
- **Families:** F-BAD-INPUT, F-PORT-SEMANTICS
- **Evidence:** the migration review fixes (m1); the Kotlin migration

#### KM-04 - Java-to-Kotlin: implicit platform-type NPE became an explicit !! / IllegalStateException
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** A host app with no launcher intent makes pushtemplates PendingIntentFactory throw; CTInboxActivity.onDestroy throws if onCreate bailed out early. Java threw an NPE at the same places, so users see the same crash, now with a different type and message.
- **Root cause:** Java dereferenced a nullable framework return (getLaunchIntentForPackage, a field set late in onCreate) and an NPE appeared on use. The port writes `!!` or `checkNotNull(...)`, which is the same crash made visible. Latent bug, not new.
- **Signature in a diff:** New `!!`, `checkNotNull`, `requireNotNull` or `lateinit` on a framework or Java return value in SDK code that runs on a host thread (the SDK must never crash the host app).
- **Fix pattern:** Handle null (return, log, skip) where a host-app condition can cause it; keep `!!` only for true invariants. Any behaviour change is a visible change (see RL-05).
- **Guard test:** No launch intent in the package: the renderer logs and skips instead of throwing.
- **Families:** F-PORT-SEMANTICS
- **Evidence:** docs/KotlinMigrationPublicSurface.md 'Possible latent bugs found during conversion' (the Kotlin migration)

#### KM-14 - Parcel and getter code that throws on content without an optional field
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** CTInboxMessageContent.writeToParcel throws NullPointerException for content without an 'action' object; CTInboxMessage.getCarouselImagesData() throws when a carousel item has no media or alt text. Both can crash the host when the inbox is saved or rendered.
- **Root cause:** Java unboxed a null Boolean/String there; the port keeps the exception on purpose (explicit `throw NullPointerException`).
- **Signature in a diff:** Boolean/Integer `?:` throw, `!!` or non-null constructor arguments fed from server JSON inside writeToParcel, createFromParcel, getters of model classes.
- **Fix pattern:** Write a default (false/empty) for a missing field and test the round trip (F-ROUNDTRIP); a behaviour change needs a note.
- **Guard test:** Parcel round trip of content with no action object and of a carousel item with no alt text.
- **Families:** F-PORT-SEMANTICS, F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration); CR-02, PS-06

#### KM-15 - Unguarded Color.parseColor, dots[0] and fields used in onDestroy that onCreate may not have set
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** An invalid colour string in the inbox style config throws IllegalArgumentException; a carousel with no dots throws IndexOutOfBounds; closing CTInboxActivity after an early bail-out in onCreate throws.
- **Root cause:** Style colours are passed to Color.parseColor with no try/catch in CTInboxActivity (8 call sites) and in view holders; carousel holders index dots[0] with no empty check; onDestroy uses checkNotNull on fields that onCreate may not have set. Compare CR-01, where the in-app colours were already guarded.
- **Signature in a diff:** New Color.parseColor(string from payload or config), a list index without a size check, or a lifecycle callback that assumes onCreate completed.
- **Fix pattern:** Wrap parseColor with a fallback (the helper used for in-app colours), check emptiness, null-check lateinit fields in onDestroy.
- **Guard test:** Style config with colour "red" or ""; a carousel message with an empty list; start CTInboxActivity with no config and finish it.
- **Families:** F-BAD-INPUT, F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration); CR-01, LC-03

#### KM-16 - hashCode() identity-based while equals() compares values (and NPEs on a null id)
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** CTGeofenceSettings objects that are equal land in different HashSet/HashMap buckets; equals() on an object without an id throws.
- **Root cause:** equals() compares all values and uses `idValue!!`; hashCode() returns super.hashCode() (identity). Breaks the equals/hashCode contract.
- **Signature in a diff:** An overridden equals() with no hashCode() of the same fields (or `super.hashCode()`), or `!!` inside equals/hashCode/toString.
- **Fix pattern:** hashCode over the same fields as equals (`Objects.hash(...)`), null-safe compare for the id.
- **Guard test:** Two equal settings objects have equal hashCode; equals with a null id returns false.
- **Families:** F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration)

#### KM-18 - Public API fields and callbacks that are never set or never called
- **Status:** DOCUMENTED as-is (KDoc, SDK-6388); the Kotlin migration (open)
- **Symptom:** Integrators read CTInboxMessage.getTitle/getBody/getImageUrl/getActionUrl or CTInAppNotification.actionExtras/landscapeImageUrl and always get null for messages the SDK builds (they are only restored from a Parcel); SyncListener.profileDataUpdated is never called.
- **Root cause:** The JSON parser fills other fields; these were only written by the Parcel constructor. A documented public callback has no call site.
- **Signature in a diff:** A new public getter or listener method with no writer or no call site in the SDK, or a removed writer during a port.
- **Fix pattern:** Fill the field or document it as always null; add a call site or deprecate the callback.
- **Guard test:** A message built by the SDK from JSON returns a non-null value for each documented getter.
- **Families:** F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration)

### compat

#### CP-01 - WorkManager Companion class missing on 2.9.1
- **Status:** FIXED 8.6.0
- **Symptom:** NoClassDefFoundError WorkManager$Companion at Push Amp
- **Root cause:** Kotlin call compiles to Companion (2.10+ only); catch Exception not Throwable
- **Signature in a diff:** Kotlin call into a library singleton accessor; catch of Exception around library use
- **Fix pattern:** Java accessor (CTWorkManagerAccessor); catch Throwable
- **Guard test:** run on WorkManager 2.9.1
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-6153 (PR 1129), #453, SDK-4840, SDK-6279

#### CP-02 - Media3 Player.Listener default methods -> AbstractMethodError on API 23
- **Status:** FIXED 8.4.0
- **Symptom:** AbstractMethodError on old devices
- **Root cause:** interface default methods not implemented on API 23
- **Signature in a diff:** implementing a library interface relying on Java 8 default methods
- **Fix pattern:** explicit overrides
- **Guard test:** API 23 emulator
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-5951, SDK-1429, SDK-4165

#### CP-03 - R8/AGP 9 strips Room database constructor
- **Status:** FIXED 8.6.0 (must exist on shipping branch)
- **Symptom:** NoSuchMethodException WorkDatabase_Impl.<init> at start
- **Root cause:** R8 removed the generated constructor
- **Signature in a diff:** new reflection-reached classes without keep rules; keep rule missing on the feature branch
- **Fix pattern:** ship keep rule in consumer-rules.pro
- **Guard test:** minified sample build
- **Families:** F-R8-REFLECTION
- **Evidence:** SDK-6284 (PR 1121), SDK-6374

#### CP-04 - Resource looked up by name vanishes under strict resource shrinking
- **Status:** FIXED
- **Symptom:** close button missing in release
- **Root cause:** getIdentifier("ct_close") invisible to the shrinker
- **Signature in a diff:** getIdentifier/resource by name
- **Fix pattern:** static R reference + tools:keep
- **Guard test:** shrinkResources build
- **Families:** F-R8-REFLECTION
- **Evidence:** SDK-5897 (PR 1021), SDK-3222

#### CP-05 - Obfuscated release: reflection, class names, enums
- **Status:** FIXED
- **Symptom:** crashes only in minified builds (in-app, RenderMax, Logger)
- **Root cause:** reflection on SDK classes / names used as keys
- **Signature in a diff:** Class.forName, javaClass.name as key, enum valueOf on payload
- **Fix pattern:** keep rules; avoid reflection on SDK classes
- **Guard test:** minified build
- **Families:** F-R8-REFLECTION
- **Evidence:** #385, #379, #389, #479, #654, #488, SDK-2631

#### CP-06 - Missing optional dependency classes (Glide, Mipush, ExoPlayer)
- **Status:** FIXED
- **Symptom:** NoClassDefFoundError
- **Root cause:** optional class reached when absent
- **Signature in a diff:** new code touching an optional library without a presence guard and Throwable catch
- **Fix pattern:** guard + catch Throwable
- **Guard test:** app without the library
- **Families:** F-VERSION-SKEW
- **Evidence:** #648, #456, #345, #361, #155, SDK-3955, SDK-3720

#### CP-07 - New Core type required by a compileOnly module
- **Status:** FOUND in review (CSV #1)
- **Symptom:** NoClassDefFoundError on older Core
- **Root cause:** push-templates class implements a new interface that exists only in new Core
- **Signature in a diff:** module class implementing/extending a type newly added to Core
- **Fix pattern:** Java 8 default method on an existing interface, or document minimum Core
- **Guard test:** new PT with old Core
- **Families:** F-VERSION-SKEW
- **Evidence:** 1115 CSV #1

#### CP-08 - `javaClass` inside Kotlin apply{} is the receiver
- **Status:** FIXED 8.6.0
- **Symptom:** pinning certificate stream null -> silent fallback
- **Root cause:** `KeyStore.apply{ javaClass... }` used KeyStore's classloader
- **Signature in a diff:** javaClass/this::class inside apply/with/run for resource loading
- **Fix pattern:** explicit Class::class.java.classLoader; log setup failures
- **Guard test:** unit test that fails on old code
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** SDK-6256 (PR 1116)

#### CP-09 - Public API behaviour changed without a note (live->copy, never null, side effects)
- **Status:** FOUND in review
- **Symptom:** wrappers break silently
- **Root cause:** getInstances() copy/never null; setInstances rejects null; getGlobalInstance creates default instance
- **Signature in a diff:** change in return semantics of a public method
- **Fix pattern:** changelog line; keep semantics or document
- **Guard test:** —
- **Families:** F-VERSION-SKEW, F-KOTLIN-BINARY-SURFACE
- **Evidence:** 1137 #2, 1138 #3

#### CP-10 - Nullability annotations on public callbacks break Kotlin overrides
- **Status:** DECISION (1163 obsolete)
- **Symptom:** compile errors in K1/K2 consumers
- **Root cause:** @NonNull/@Nullable added to public Java callbacks
- **Signature in a diff:** adding nullability annotations to public interfaces
- **Fix pattern:** avoid or document
- **Guard test:** —
- **Families:** F-VERSION-SKEW, F-KOTLIN-BINARY-SURFACE
- **Evidence:** 1163

#### CP-11 - Edge-to-edge, tablets, portrait lock, foldables, Android 13/14/16/17 behaviours
- **Status:** KNOWN
- **Symptom:** layout cut-off, lost notification click, permission prompt crash
- **Root cause:** OS behaviour changes
- **Signature in a diff:** new UI/permission/notification code without version guards
- **Fix pattern:** SDK_INT guards, tests on those versions
- **Guard test:** device matrix
- **Families:** F-VERSION-SKEW
- **Evidence:** #873, #692, #393, #693, #202, SDK-5841

#### JD-11 - AppCompat-only widget inflated in a host activity with non-AppCompat theme (custom HTML in-app not rendering)
- **Status:** FIXED in later versions (SDK-4208: renders on 7.x; SDK-3941: 'fixed in 700 release'); exact commit not stated
- **Symptom:** Custom HTML interstitial with GIF/carousel did not render on 6.2 / 5.x but worked on 7.x. Log: 'View class com.clevertap.android.sdk.customviews.CloseImageView is an AppCompat widget that can only be used with a Theme.AppCompat theme'.
- **Root cause:** Stated in SDK-4208 log; for SDK-3941 cause not stated - HYPOTHESIS: same family.
- **Signature in a diff:** Introducing or restoring AppCompat widgets (AppCompatImageView subclasses, MaterialButton) in in-app fragments without ContextThemeWrapper/forcing an AppCompat theme.
- **Fix pattern:** Moved to newer SDK; client told to upgrade.
- **Guard test:** Show every in-app type from an Activity whose theme is android:Theme.Material (non AppCompat).
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-4208, SDK-3941

#### JO-3 - Kotlin WorkManager.getInstance call sites compile to WorkManager$Companion (requires work-runtime >= 2.10) and WM 2.10.x forNamespace startup crash
- **Status:** OPEN SDK-6279 (To Do, P1); SDK-6153 Done (shim in CTWorkManagerAccessor on some branches)
- **Symptom:** Fatal NoSuchMethodError JobScheduler.forNamespace in InitializationProvider before Application.onCreate, on devices reporting SDK_INT 34 with an API 33 framework (Pixel 8 Pro images; third customer in the SDK-6153 family). Host cannot pin work-runtime 2.9.1 to dodge it.
- **Root cause:** Ticket: forNamespace defect is Google's (work-runtime 2.10.x JobScheduler34). CleverTap part: Kotlin call WorkManager.getInstance(context) at CTWorkManager.kt:37 compiles to Companion accessor present only in >= 2.10.0. 8.5.0 widened it: PushProviders.java->PushProviders.kt added two more Kotlin getInstance calls (PushProviders.kt:459, :498). Acceptance criterion is bytecode (javap shows zero androidx/work/WorkManager$Companion).
- **Signature in a diff:** Any added Kotlin line calling WorkManager.getInstance( directly (or converting CTWorkManagerAccessor.java to Kotlin); also downgrading default work_runtime to 2.9.1 (reintroduces TooManyRequestsException from SDK-4840).
- **Fix pattern:** Java shim CTWorkManagerAccessor.getInstance (present in the working tree, comment says do not convert to Kotlin); verify PushProviders.kt call sites use it. Keep work-runtime pin 2.10.2. Widen catch(Exception) to Throwable around WM calls (low priority).
- **Guard test:** Bytecode test on built AAR: no reference to androidx/work/WorkManager$Companion in clevertap-core classes.
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-6279, SDK-6153, SDK-4840, SUC-138079, SUC-137759, SUC-137765

#### JO-15 - Emojis render incorrectly in HTML in-app on API 33
- **Status:** OPEN SDK-4409 (To Do, P4)
- **Symptom:** Emojis in custom HTML in-app templates do not render correctly on Android 13. Description only links a Slack thread.
- **Root cause:** not stated in ticket. HYPOTHESIS: charset/encoding (loadDataWithBaseURL mime/encoding args) or WebView font fallback.
- **Signature in a diff:** Changes to loadDataWithBaseURL encoding/mime arguments or HTML wrapper charset meta.
- **Fix pattern:** none yet.
- **Guard test:** Load HTML with emoji on API 33 and compare rendering.
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-4409

#### KM-05 - Kotlin `internal` member gets a mangled JVM name; wrappers that call it break
- **Status:** FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)
- **Symptom:** The Cordova plugin calls CTFeatureFlagsController.isInitialized() and fails at link/run time (NoSuchMethodError) against 9.0.0.
- **Root cause:** isInitialized() became an `internal val`; the JVM name is `isInitialized$clevertap_core_release`. Internal members are not callable under their old name by Java, and wrappers are not Kotlin modules. The product-config twin was still public.
- **Signature in a diff:** A Java public/protected/package-visible method changed to Kotlin `internal` or `private`, or a `public` member moved into an `internal` class, even with @RestrictTo.
- **Fix pattern:** Keep it `public` with the exact 8.x name (as the migration review fixes do), or add `@JvmName`; run apiCheck and consumerLinkCheck when they exist.
- **Guard test:** consumerLinkCheck (config/api-interop/consumer_link_check.py) over the shipped wrapper artifacts; a sample file calling the method from Java.
- **Families:** F-KOTLIN-BINARY-SURFACE
- **Evidence:** the migration review fixes (M1); the Kotlin migration

#### KM-06 - Consumer R8 rule missing for a class read by name (AdvertisingIdClient$Info)
- **Status:** FIX OPEN in the migration review fixes (open); the gap is also in today's develop consumer-rules.pro and in 8.x
- **Symptom:** In minified apps that opted in to the ad id, the GAID is never sent: R8 renames isLimitAdTrackingEnabled() and getId() on the Info class.
- **Root cause:** DeviceInfo reads `isLimitAdTrackingEnabled()` and `getId()` on `AdvertisingIdClient.Info` by name via reflection. consumer-rules.pro kept only `AdvertisingIdClient`, not the nested `$Info`.
- **Signature in a diff:** New Class.forName/getMethod/getDeclaredField on a third-party class, or a consumer-rules.pro change, with no matching `-keep class ...$Inner{*;}` line.
- **Fix pattern:** -keep class com.google.android.gms.ads.identifier.AdvertisingIdClient$Info{*;} in clevertap-core/consumer-rules.pro (as the migration review fixes).
- **Guard test:** A minified release sample build on a device with Play services and ad id opted in sends the ad id.
- **Families:** F-R8-REFLECTION
- **Evidence:** the migration review fixes (P1)

#### KM-07 - Invalid ProGuard attribute name in consumer rules
- **Status:** FIX OPEN in the migration review fixes (open); present only on origin/feat/kotlin-migration (the Kotlin migration), not on develop today
- **Symptom:** `-keepattributes JavascriptInterface` is not a real attribute, so it keeps nothing and gives a false sense of safety; the real keep comes from `*Annotation*` already in the list.
- **Root cause:** Attribute names for -keepattributes are a fixed list (Signature, *Annotation*, InnerClasses, EnclosingMethod ...). A made-up name is ignored silently.
- **Signature in a diff:** A new `-keepattributes <name>` line whose name is not in the R8 attribute list, or a keep rule that duplicates an existing broader one.
- **Fix pattern:** Delete the line (as the migration review fixes do); keep the annotation through `*Annotation*` and `-keepclassmembers` for @JavascriptInterface methods.
- **Guard test:** Review: check each name against the R8 documentation; a release build of the sample with an in-app JS bridge works.
- **Families:** F-R8-REFLECTION
- **Evidence:** the migration review fixes (m6); the Kotlin migration

#### KM-08 - Public signature changed without a hidden synthetic bridge: apps compiled against 8.x break
- **Status:** HANDLED in the collection-parameter change for 9 methods (open, not merged); a general rule for any later signature change
- **Symptom:** NoSuchMethodError in apps and wrappers (Segment, Rudder, Leanplum, Flutter, RN) compiled against 8.x when a parameter type changes (ArrayList to List, HashMap to Map).
- **Root cause:** The JVM descriptor includes the parameter types. Changing ArrayList to List is source compatible but a different method at link time. The collection-parameter change keeps the old method as `@Deprecated(level = HIDDEN)` so the compiler marks it ACC_SYNTHETIC with the exact 8.x descriptor and delegates to the new one, with an argument copy.
- **Signature in a diff:** A changed parameter or return type, nullability on a platform name, or a removed overload on a public or @RestrictTo(LIBRARY_GROUP) method that wrappers call, with no `@Deprecated(level = DeprecationLevel.HIDDEN)` bridge and no `.api` line marked synthetic.
- **Fix pattern:** Add the hidden bridge with the old descriptor; apiDump to see the synthetic line; run consumerLinkCheck. On develop today, with no .api file, diff the public signatures manually (phase 15 script).
- **Guard test:** A test calling the old signature through reflection (getMethod with the 8.x parameter types) finds it and it delegates.
- **Families:** F-KOTLIN-BINARY-SURFACE
- **Evidence:** the collection-parameter change (SDK-6445)

#### KM-09 - Kotlin default arguments without @JvmOverloads: Java and hybrid callers lose the short overloads
- **Status:** DOCUMENTED (2 findings kept in config/api-interop/baseline.txt on the Kotlin migration, open)
- **Symptom:** Java callers (and wrappers) must pass every argument; a Java 8.x call that used a shorter overload no longer links.
- **Root cause:** Kotlin generates one JVM method plus a synthetic `$default` method; Java sees only the full signature unless @JvmOverloads is present. the Kotlin migration added @JvmOverloads where the 8.x API had overloads, and baselines 2 DEFAULT_ARGS findings (CTInboxImageData.copy, UserEventLog.copy).
- **Signature in a diff:** A public Kotlin function, constructor or `data class` copy() with default values that replaces two or more Java overloads, with no @JvmOverloads.
- **Fix pattern:** Add @JvmOverloads; for data-class copy() decide and write it down in the baseline.
- **Guard test:** apiInteropCheck (gradle-scripts/api-interop.gradle) reports DEFAULT_ARGS; a Java sample calls the short form.
- **Families:** F-KOTLIN-BINARY-SURFACE
- **Evidence:** docs/KotlinMigrationPublicSurface.md; config/api-interop/baseline.txt (the Kotlin migration)

#### KM-10 - Kotlin companion object members without @JvmStatic: Java static calls stop linking
- **Status:** HANDLED in the Kotlin migration (open) for the former Java statics; a hazard for every new companion
- **Symptom:** Java and wrappers calling `Foo.getInstance(...)` or `Foo.CONST` get a compile or link error because the member now lives on `Foo.Companion`.
- **Root cause:** Java `static` becomes `companion object` in Kotlin; without @JvmStatic / @JvmField / const val there is no static method on the class.
- **Signature in a diff:** A Java `public static` member (method or field) ported into a companion object with none of @JvmStatic, @JvmField, const val.
- **Fix pattern:** Add @JvmStatic (methods), @JvmField or const val (fields) so the old descriptor exists; apiCheck shows `public static`.
- **Guard test:** apiCheck/.api diff shows `public static` for each former static; Java sample calls it.
- **Families:** F-KOTLIN-BINARY-SURFACE
- **Evidence:** docs/KotlinMigrationPublicSurface.md (statics restored, the Kotlin migration)

### security

#### SC-01 - Implicit / mutable PendingIntent (Android 12)
- **Status:** FIXED
- **Symptom:** vulnerability report; push not appearing targeting 12
- **Root cause:** missing FLAG_IMMUTABLE / implicit intents
- **Signature in a diff:** PendingIntent.get* without FLAG_IMMUTABLE/explicit component
- **Fix pattern:** FLAG_IMMUTABLE (or deliberate MUTABLE), explicit Intent
- **Guard test:** lint/PendingIntent scan
- **Families:** F-SECURITY-HYGIENE, F-OS-GATED-API
- **Evidence:** #232, #329, #472, #12, #202, SDK-3634

#### SC-02 - Exported components
- **Status:** FIXED
- **Symptom:** exposed receivers/services
- **Root cause:** exported default
- **Signature in a diff:** manifest component without exported attribute
- **Fix pattern:** exported=false unless needed
- **Guard test:** manifest merge check
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** #301

#### SC-03 - Weak crypto (AES-CBC/PKCS5)
- **Status:** FIXED (AES-GCM added)
- **Symptom:** security scanner finding
- **Root cause:** padding-oracle-prone mode
- **Signature in a diff:** new Cipher with CBC/ECB/NoPadding
- **Fix pattern:** AES-GCM random IV
- **Guard test:** —
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** #926, SDK-4185

#### SC-04 - printStackTrace leaks
- **Status:** FIXED 8.0.0
- **Symptom:** scanner findings
- **Root cause:** printStackTrace across modules
- **Signature in a diff:** printStackTrace/println/Log.* in main sources
- **Fix pattern:** Logger
- **Guard test:** —
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** SDK-5461 (PR 942/944/945/960)

#### SC-05 - SecurityException from telephony/network APIs
- **Status:** FIXED 2021
- **Symptom:** crash on startup on API 30
- **Root cause:** missing READ_PHONE_STATE
- **Signature in a diff:** telephony/network-state API without try/catch
- **Fix pattern:** guard SecurityException
- **Guard test:** —
- **Families:** F-SECURITY-HYGIENE, F-OS-GATED-API
- **Evidence:** #148, #147, #139

#### SC-06 - Security feature that fails open silently (SSL pinning)
- **Status:** FIXED 8.6.0 / minor open
- **Symptom:** pinning silently off for ~3 years
- **Root cause:** sslContext null falls back to system trust, logged at Logger.i
- **Signature in a diff:** fallback path of a security feature without a loud log/test
- **Fix pattern:** pin all roots; warn-level log; test that fails on old code
- **Guard test:** unit test with KeyStore classloader
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** SDK-6256, 1116 #3, SDK-4008

#### JD-13 - Cleartext http:// URL hard-coded in the SDK flagged by security scanners
- **Status:** DONE (SDK-3774); fix not stated. The static.wizrocket.com/android/ico URL is not present in current source
- **Symptom:** Scanner flagged http://static.wizrocket.com/android/ico/ built in NotificationBitmapDownloadRequestHandler.
- **Root cause:** Hard-coded http scheme for the default icon host (ticket text).
- **Signature in a diff:** Any added string literal starting with http:// (non-localhost, non-schema) in main sources; or manifest usesCleartextTraffic.
- **Fix pattern:** Not stated; current code has no such literal.
- **Guard test:** Grep gate in CI for "http://" in main source sets (allowlist XML namespaces).
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** SDK-3774

### analytics

#### AD-01 - Viewed/Rendered fires though nothing was shown
- **Status:** NARROWED (null-channel edge)
- **Symptom:** analytics for dropped notifications
- **Root cause:** postNotificationRendered after notify() with no post check
- **Signature in a diff:** record-event call after notify/show without verifying it posted
- **Fix pattern:** gate on channel enabled / posted
- **Guard test:** channel disabled
- **Families:** F-EVENT-TRUTH
- **Evidence:** 1106 #5

#### AD-02 - Duplicate Notification Viewed on second delivery path
- **Status:** CONTRACT DECISION
- **Symptom:** units re-bound and Viewed again
- **Root cause:** /content merge re-notifies the full list
- **Signature in a diff:** re-notify of already delivered items
- **Fix pattern:** delta vs full-set contract; idempotent counting
- **Guard test:** merge twice
- **Families:** F-EVENT-TRUTH
- **Evidence:** 1106 #4, SDK-3359

#### AD-03 - af header wrong/missing/stale
- **Status:** FOUND in review (1117/af)
- **Symptom:** App Launched carries old battery/dark mode; fields missing on first request
- **Root cause:** refreshDeviceState after pushAppLaunchedEvent; mixed snapshot; thread timing
- **Signature in a diff:** header/af built from several live getters or before refresh
- **Fix pattern:** one immutable snapshot; refresh before event
- **Guard test:** first-launch header
- **Families:** F-EVENT-TRUTH
- **Evidence:** 1117 #1-#3, #7

#### AD-04 - Manifest meta-data key overwrites core af field
- **Status:** FOUND in review (1115)
- **Symptom:** Version overwritten
- **Root cause:** custom keys put after core keys
- **Signature in a diff:** dynamic keys merged into a fixed key set without collision check
- **Fix pattern:** skip keys already present
- **Guard test:** key 'Version'
- **Families:** F-EVENT-TRUTH
- **Evidence:** 1115 #6

#### AD-05 - Cap/frequency definitions disagree; calendar window off-by-one
- **Status:** FIXED (1108) / FOUND (1097)
- **Symptom:** wrong caps, early/late reset
- **Root cause:** gate, count and trim use different rules; reset at wrong midnight
- **Signature in a diff:** new cap/counter logic or window math
- **Fix pattern:** one helper; match iOS rule
- **Guard test:** midnight boundary test
- **Families:** F-RMW-COUNTER, F-CAPS-WINDOWS, F-DEFERRED-PATH-PARITY
- **Evidence:** SDK-6157 (PR 1108), 1097 #1,#4,#5

#### AD-06 - Identity switch leaves caches/queues of the old user
- **Status:** FIXED / classes
- **Symptom:** wrong profile merge, buffered in-app shown to new user
- **Root cause:** onUserLogin did not reset per-user state
- **Signature in a diff:** new per-user cache/queue/job without a reset in the login path
- **Fix pattern:** reset all before using new identity
- **Guard test:** login with buffered state
- **Families:** F-IDENTITY-SWITCH
- **Evidence:** #552, #521, #486, #177, #113, SDK-6162, SDK-4169

#### AD-07 - Event/profile property normalisation after the DB query
- **Status:** FIXED
- **Symptom:** triggers not matching
- **Root cause:** normalise after query
- **Signature in a diff:** comparison/query on un-normalised strings
- **Fix pattern:** normalise first
- **Guard test:** case/space variants
- **Families:** F-IDENTITY-SWITCH
- **Evidence:** MC-2432

#### AD-08 - Debug level 2 does not send debug=true
- **Status:** OPEN (#1013)
- **Symptom:** events not visible in live debug at DEBUG level
- **Root cause:** `getDebugLevel() == 3` only
- **Signature in a diff:** debug-level comparisons with == instead of >=
- **Fix pattern:** decide intent, document
- **Guard test:** —
- **Families:** F-CAPS-WINDOWS
- **Evidence:** #1013

#### AD-09 - Flushed-on-background delivery must not lose or duplicate events
- **Status:** NEW FEATURE 9.0.0
- **Symptom:** —
- **Root cause:** new background flush
- **Signature in a diff:** changes to flush/queue timing
- **Fix pattern:** bounded, once
- **Guard test:** background test
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-6343 (PR 1136)

#### JD-5 - tlc (trigger limit counter) header sent in wrong wire format
- **Status:** FIXED (SDK-3694, hotfix 6.1.1 per link to SDK-3696)
- **Symptom:** Header carried tlc:[["1709023290=1,1",1,1],["1704732400=1,1",1,1]] i.e. a different shape from what the backend expects. Verified by QA on a CT-Apps build.
- **Root cause:** not stated in ticket - HYPOTHESIS: new user-attribute / offset trigger counting code in 6.1.0 changed serialisation of the per-campaign counters.
- **Signature in a diff:** Edits to the tlc header builder or to the structure returned by getInAppsCount; any change to the shape of header fields without a wire-format test.
- **Fix pattern:** Hotfix release 6.1.1.
- **Guard test:** Unit-test QueueHeaderBuilder output: assert exact JSON shape of tlc for 0, 1 and N tracked campaigns.
- **Families:** F-ROUNDTRIP
- **Evidence:** SDK-3694, SDK-3696

#### JD-7 - App Launched fired twice after switching to custom CleverTap ID + login
- **Status:** DONE as duplicate (SDK-3899 duplicate of SDK-3898); root cause/fix not stated in ticket. P1 (SUC-125142)
- **Symptom:** With CLEVERTAP_USE_CUSTOM_ID, events before the custom ID go to the __i profile (one App Launched). After re-init with the custom ID and login, the new profile receives two App Launched, ~1s apart; logs also show fcm register queued twice and an unregister.
- **Root cause:** not stated - HYPOTHESIS: the forced App Launched on new device-id creation plus the lifecycle App Launched both run after ID switch; token register is also queued twice.
- **Signature in a diff:** Changes to device-ID change / onUserLogin / re-init paths that call the app-launched push or the push-token registration without a once-per-session guard.
- **Fix pattern:** Not stated.
- **Guard test:** Instrumented: init with custom ID flag, set ID later, onUserLogin; count App Launched and fcm register entries in queue (expect 1 each).
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-3899, SDK-3898, SUC-125142

#### JD-8 - Forced App Launched on new anonymous ID is sent with useIP=false, so first-launch location is missing
- **Status:** DONE as known limitation for hybrids (SDK-3674); no SDK fix recorded
- **Symptom:** Profiles had no city/state after first launch on Samsung/Xiaomi, filled after the second launch; OnePlus unaffected.
- **Root cause:** Reporter comment: once a new anonymous ID is created the SDK force-pushes App Launched, which may carry useIP=false (network info reporting not yet enabled). Team later called it a known limitation when the app enables reporting after init (Flutter).
- **Signature in a diff:** Ordering change between enabling network-info reporting and the first App Launched / device-id creation event; defaults for enableNetworkInfoReporting.
- **Fix pattern:** Workaround: call the platform-specific API in Application.onCreate before the first event.
- **Guard test:** Fresh install on a device with IP geolocation: assert first App Launched has useIP=true when reporting is enabled before init.
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-3674

#### JD-10 - Cover in-app: tapping the image fires the button's deeplink
- **Status:** FIXED (SDK-3580, 6.0.0)
- **Symptom:** For in-app-cover (content with image) users tapping the image instead of the button were redirected to the button's deeplink; iOS does not make the image clickable.
- **Root cause:** Current behaviour per comments: if a button exists its deeplink is also bound to the image; with no button the image click dismisses.
- **Signature in a diff:** Click listeners added to image/background views of native in-app fragments that reuse the button action; changes to CTInAppNativeCoverImageFragment click wiring.
- **Fix pattern:** Fixed in 6.0.0 (iOS behaviour is the reference: image not clickable).
- **Guard test:** UI test per native template: click non-button areas and assert no didClick / no action extras.
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-3580

#### JD-15 - Open/click event tracked before the action that can throw (duplicate push-open events on retry)
- **Status:** DONE (SDK-2191 Leanplum; SDK-2974 'possible misuse causing multiple push open events')
- **Symptom:** Some users had the push open event tracked twice or more when opening a URL from a push; reproduced only on Android 11 and older.
- **Root cause:** Tracking ran before startActivity; ActivityNotFoundException (from isActivityWithIntentStarted) led to a second attempt that tracked again. Proposed fix: track after startActivity.
- **Signature in a diff:** Event tracking placed before startActivity/deeplink resolution in notification click handlers, or a try/catch that falls through to a second launch attempt that re-tracks.
- **Fix pattern:** Move tracking after successful launch / dedupe by notification id (SDK-2191 comment, LP code).
- **Guard test:** Click a push with an unresolvable deeplink and a resolvable fallback; assert exactly one Notification Clicked.
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-2191, SDK-2974

#### JR-2 - ND frequency impressions keyed by wzrk_id but evaluated by ti (caps never enforce; lifetime cap resets daily)
- **Status:** FIXED (version not stated; SDK-6132, Native Display frequency caps epic SDK-6055)
- **Symptom:** Native Display whenLimits (session/minutes/hours/days/ever) and lifetime tlc do not enforce; 7 of 12 NdCampaignScenariosTest cases fail when the key is swapped.
- **Root cause:** NdEvaluationManager reads limits under the stable campaign ti; the show path records didShow and calls NdFcapGate.canShow with the display unit's wzrk_id (= ti_yyyyMMdd), which also rotates daily so tlc resets every day. In-app was consistent (InAppFCManager.getInAppID() returns ti).
- **Signature in a diff:** A counter/impression is written under one id form (wzrk_id, campaignId) and read under another (ti, id); or a new ND/in-app show path passes unit.unitID / wzrk_id to didShow/canShow.
- **Fix pattern:** Key the ND show/delivery path on ti extracted from the unit JSON: pushDisplayUnitViewedEventForID -> ndFCManager.didShow(ti); NdFcapGate -> canShow(ti, ...).
- **Guard test:** Scenario test: record impression through the real show path, then evaluate whenLimits and tlc for the same campaign; swap key form and assert failure (the ticket's NdCampaignScenariosTest).
- **Families:** F-DEFERRED-PATH-PARITY
- **Evidence:** SDK-6132, SDK-6055

#### JR-3 - Content delivered in advance (App Launched) bypasses client-side whenLimits (ND vs in-app parity)
- **Status:** FIXED (version not stated; SDK-6138, PRs merged per Jira dev panel)
- **Symptom:** App-Launched advanced Native Display campaigns are shown even when occurrenceLimits or minute/hour frequencyLimits should suppress them; session/days/ever only roughly shadowed by mdc/tdc/tlc.
- **Root cause:** adUnit_notifs_applaunched is parsed in DisplayUnitResponse and gated only by NdFcapGate counter caps; no matchWhenLimits or TriggerManager.increment on that path, and the App Launched event is never voted online (EventQueueManager.initInAppEvaluation skips it). Docs justified skipping the re-check by 'already applied at vote time', which is false for never-voted content.
- **Signature in a diff:** A second delivery path for the same feature (content-in-advance, restore, preview, CG stub ack) that reuses cache/show code but skips the trigger-increment and whenLimits check the primary path performs.
- **Fix pattern:** Add NdEvaluationManager.retainAppLaunchedWithinLimits: join advanced rules by ti from the ss-metadata, increment trigger, keep only if matchWhenLimits passes; simple campaigns pass through; no single-winner selection; CG-suppressed stubs unchanged.
- **Guard test:** Feed 4 App-Launched ND units with one over its whenLimits and assert the listener gets 3; assert trigger count increments once per unit.
- **Families:** F-DEFERRED-PATH-PARITY
- **Evidence:** SDK-6138, SDK-6055

#### JR-4 - ImpressionManager day/week windows built from Date() instead of the injected Clock
- **Status:** FIXED (version not stated; SDK-6131)
- **Symptom:** perDay/perWeek caps use real device date, bypass the Clock abstraction; day/week windows untestable with a FakeClock. No production behaviour change (Clock.SYSTEM equals now).
- **Root cause:** perDay()/perWeek() build the Calendar from java.util.Date(); perSecond/perMinute/perHour use clock.currentTimeSeconds().
- **Signature in a diff:** new Date() / System.currentTimeMillis() / Calendar.getInstance() added in ImpressionManager or other cap/window code that already receives a Clock.
- **Fix pattern:** Use clock.newDate() in perDay and perWeek; update ImpressionManagerTest to stub clock.newDate().
- **Guard test:** FakeClock test fast-forwarding past midnight and week boundary asserting window reset.
- **Families:** F-CAPS-WINDOWS
- **Evidence:** SDK-6131

#### JO-13 - Notification Viewed fires on every rotation of an image in-app (Android, since 5.2.0)
- **Status:** OPEN SDK-3930 (To Do, P2)
- **Symptom:** Cover and Half-interstitial with different portrait/landscape images: new Notification Viewed event on each rotation. iOS sends one.
- **Root cause:** not stated in ticket. HYPOTHESIS: fragment/activity recreation re-runs the show path that fires the impression (same mechanism as catalog LC-11).
- **Signature in a diff:** Impression/viewed raised from onCreate/onResume/onCreateView without a once-only guard tied to the in-app id.
- **Fix pattern:** none yet.
- **Guard test:** Rotate while an in-app is shown; assert exactly one Notification Viewed event.
- **Families:** F-EVENT-TRUTH
- **Evidence:** SDK-3930, LC-11

#### KM-03 - Java-to-Kotlin: trim() vs isBlank()/isNullOrBlank() differ on which characters count as empty
- **Status:** FIX OPEN in the migration review fixes (open); bug is on origin/feat/kotlin-migration (the Kotlin migration, open)
- **Symptom:** pushEvent(name) with a name made of characters that Java trim() keeps or removes behaves differently from 8.x (an event is sent or dropped that was not before).
- **Root cause:** Java String.trim() strips chars <= U+0020; Kotlin isBlank() uses Unicode whitespace (also removes U+2003 etc., keeps some control chars). `isNullOrBlank()` is not a drop-in for `trim().isEmpty()`.
- **Signature in a diff:** `isBlank()`/`isNullOrBlank()`/`trim()` (Kotlin trim() is also Unicode-aware) replacing a Java `.trim().isEmpty()` or `.trim().length() == 0` on user input or server keys.
- **Fix pattern:** Use `trim { it <= ' ' }` where Java semantics must be kept (as the migration review fixes do for pushEvent).
- **Guard test:** Names made of U+0020, U+0009, U+2003 and U+0001 behave exactly as on 8.x.
- **Families:** F-PORT-SEMANTICS
- **Evidence:** the migration review fixes (m3); the Kotlin migration

#### KM-17 - Expiry in milliseconds on one path and seconds on the others
- **Status:** DOCUMENTED as-is (KDoc, SDK-6388); the Kotlin migration (open)
- **Symptom:** A message built by the app with CTInboxMessage(JSONObject) and no wzrk_ttl gets expiry now+24h in milliseconds, while every SDK-built message uses epoch seconds; the message looks never-expiring. Related to JO-12.
- **Root cause:** CTMessageDAO.toJSON always writes wzrk_ttl (fallback receive time + 24h in seconds); the public constructor's fallback uses milliseconds.
- **Signature in a diff:** Any new time/expiry/ttl field with a fallback or default computed with currentTimeMillis() where neighbours use seconds.
- **Fix pattern:** Name the unit in every field; one conversion helper; test both entry paths.
- **Guard test:** Build a CTInboxMessage from JSON without wzrk_ttl and assert expiry equals the seconds value.
- **Families:** F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration); JO-12

#### KM-19 - Log line prints a field instead of the parameter (copy of a Java slip)
- **Status:** DOCUMENTED, behaviour preserved in the Kotlin migration (open)
- **Symptom:** asyncProfileSwitchUser logs the old `cachedGUID` field where it means the `cacheGuid` parameter, so the debug log misleads support.
- **Root cause:** A Java slip ported literally; the Kotlin comment says so.
- **Signature in a diff:** A field and a parameter with nearly the same name (`cachedGUID` / `cacheGuid`) used in one function.
- **Fix pattern:** Log the parameter; rename one of the two.
- **Guard test:** None needed (log text only); review the names.
- **Families:** F-PORT-SEMANTICS, F-PORT-LATENT-BUGS
- **Evidence:** docs/KotlinMigrationPublicSurface.md (the Kotlin migration)

### release

#### RL-01 - Changelog written only to docs/ (overwritten by copyTemplates)
- **Status:** KNOWN TRAP
- **Symptom:** entries disappear from docs/ on next build
- **Root cause:** root copyTemplates copies templates/ over docs/
- **Signature in a diff:** edit of docs/*CHANGELOG.md without the matching templates/ edit
- **Fix pattern:** edit templates/ and docs/
- **Guard test:** script warning
- **Families:** F-RELEASE-DRIFT
- **Evidence:** 1162 #2

#### RL-02 - Fix present on develop but missing on the shipping branch / reverted
- **Status:** KNOWN
- **Symptom:** R8 keep rule missing on feature chain; 0d6b513ed reverted several fixes
- **Root cause:** stacked branches; reverts
- **Signature in a diff:** release/feature PR without the fixes it promises
- **Fix pattern:** verify each fix in the diff
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** 1121, 1114 #2, 0d6b513ed

#### RL-03 - CI guard cannot see regressions / does not run on stacked PRs
- **Status:** KNOWN
- **Symptom:** baseline key hides defect in newer version; no CI on feature PRs
- **Root cause:** baseline without consumer version; trigger only for develop
- **Signature in a diff:** changes to baselines/CI triggers
- **Fix pattern:** key with version; run CI
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** 1162 #1,#5, 1114 #5

#### RL-04 - Build tooling hazards (git exec at config time, hooks)
- **Status:** FOUND in review (1166)
- **Symptom:** build fails without git; pre-commit blocks partial staging
- **Root cause:** providers.exec{git}; hook design
- **Signature in a diff:** gradle config-time exec of external tools
- **Fix pattern:** guard, handle absence
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** 1166 #1-#5

#### RL-05 - Cleanup PR changed something visible
- **Status:** RULE (SDK-6327)
- **Symptom:** behaviour change in a 'no change' cleanup
- **Root cause:** new logs, signature, UI, exception-type changes
- **Signature in a diff:** cleanup PR that touches logs/signatures/UI
- **Fix pattern:** revert the visible change
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** team rule: cleanup PRs must not change anything visible

#### RL-06 - Local paths or scratch files in tracked changes
- **Status:** RULE
- **Symptom:** wrapper URL incident
- **Root cause:** local path committed
- **Signature in a diff:** absolute /Users/... paths, .claude/, .kotlin/ in a diff
- **Fix pattern:** remove
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** team rule: no local paths in tracked files

### push-template

#### PT-01 - Renderer re-parses raw extras instead of TemplateData
- **Status:** FOUND in review (1106)
- **Symptom:** native and fallback tiers disagree
- **Root cause:** tiers read raw extras
- **Signature in a diff:** new reads of raw extras in a renderer
- **Fix pattern:** consume parsed TemplateData
- **Guard test:** —
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** 1106 #7

#### PT-02 - Timer / FiveIcon / InputBox template notification bugs (Android 12+, margins, impressions)
- **Status:** FIXED (many)
- **Symptom:** timer not updating, impressions missing, margins on API 31
- **Root cause:** template-specific logic
- **Signature in a diff:** timer/input-box/fiveicon changes
- **Fix pattern:** see SDK-1808, 1447, 1446, 1449, 1804, 2160
- **Guard test:** device run per template
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** #579, #470, SDK-1808, SDK-1447, SDK-1446, SDK-1449, SDK-1804, SDK-2160, SDK-3382, SDK-6151

#### PT-03 - Rating/custom templates: limits measured on device
- **Status:** KNOWN
- **Symptom:** clipped Submit, chip height not applied, old PT drops unknown pt_id
- **Root cause:** layout limits (row max 358dp)
- **Signature in a diff:** new fields in expanded rows
- **Fix pattern:** measure with uiautomator
- **Guard test:** device
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** PR 1050 device test

#### JD-3 - Blanket FLAG_IMMUTABLE on a PendingIntent that carries a RemoteInput (Input Box template not rendered)
- **Status:** FIXED (SDK-3634, version not stated). Current PendingIntentFactory uses FLAG_MUTABLE when PT_INPUT_FEEDBACK is present
- **Symptom:** 'Couldn't render notification: IllegalArgumentException ... Not posted. PendingIntents attached to actions with remote inputs must be mutable'. Input Box template with text input was dropped.
- **Root cause:** FLAG_MUTABLE was changed to FLAG_IMMUTABLE across the SDK to close the Android 12 vulnerability (SC-01) which broke RemoteInput actions.
- **Signature in a diff:** A sweep that sets FLAG_IMMUTABLE on every PendingIntent in pushtemplates, including the one attached to RemoteInput.Builder / pt_input_feedback.
- **Fix pattern:** Mutable flag only for the PendingIntent with the remote input; immutable elsewhere (see the comment in PendingIntentFactory).
- **Guard test:** Render pt_input on API 31+ with pt_input_feedback and an action button; assert notification is posted. Note SDK-3816: payload without an action button is invalid by design, not a bug.
- **Families:** F-OS-GATED-API
- **Evidence:** SDK-3634, SDK-3816

#### JD-4 - Rating template: per-notification PendingIntent identity and Rating Submitted vs Notification Clicked
- **Status:** FIXED (SDK-2799 PR); SDK-3341 outcome not stated in ticket
- **Symptom:** (a) Android 11+: rating push raised Notification Clicked instead of Rating Submitted; user could change the rating before confirm (SDK-2799). (b) Android 12 and below: from the second rating notification onward star clicks neither open the deeplink nor update UI; with two rating notifications, clicking the latest updates the UI of the older one (SDK-3341).
- **Root cause:** (a) Not stated beyond platform difference; fix cancels all pending intents once a rating is clicked so behaviour is identical on all OS versions and the event can always be Rating Submitted. (b) not stated in ticket - HYPOTHESIS: request code / intent extras not unique per notification id so PendingIntents collide.
- **Signature in a diff:** Changes to PendingIntent request codes, FLAG_UPDATE_CURRENT vs FLAG_CANCEL_CURRENT, or notificationId plumbing in rating template; star click handler that stops cancelling sibling intents.
- **Fix pattern:** SDK-2799: new method cancelling all pending intents on rating click.
- **Guard test:** Send two rating notifications back to back on API 30 and 33; click a star on the newer one; assert only that notification updates and the Rating Submitted event is raised once.
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** SDK-2799, SDK-3341

#### JO-4 - Five Icons collapsed layout with title/message is ~98dp against a ~64dp collapsed budget (strip clipped)
- **Status:** OPEN SDK-6151 (To Do, P1)
- **Symptom:** Icon strip and baked captions clipped at bottom in collapsed Five Icons push when pt_title/pt_msg set (a customer app, Samsung SM-A057F, PT 2.5.0). Expanded fine. Raising system font size hides it.
- **Root cause:** Ticket: FiveIconSmallContentView.kt switches to five_cta_collapsed_with_text.xml when title/msg present; strip hardcoded 40dp plus text block ~58dp = ~98dp vs 64dp budget of five_cta_collapsed.xml; ImageViews match_parent with no scaleType/adjustViewBounds so overflow is clipped. 2.5.0 fix only shortened the strip. Introduced by commit f026023f (PR #1003).
- **Signature in a diff:** Layout change in five_cta_collapsed_with_text.xml / content_view_small_single_line_msg.xml that adds fixed dp heights without budget check; new collapsed RemoteViews with fixed strip height next to a text block.
- **Fix pattern:** none yet. Proposed: derive strip height from remaining space (text + strip <= 64dp), add scaleType=fitCenter + adjustViewBounds, design call on baked captions.
- **Guard test:** Device uiautomator measurement of collapsed notification height at default font scale (measure the notification layout on a device with uiautomator, do not infer it from XML).
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** SDK-6151, SUC-137754, PR #1003

#### JO-11 - Five Icons notification with no valid small icon: IllegalArgumentException 'Invalid notification' and 'Logo is null'
- **Status:** OPEN SDK-1497 (To Do, P1, from 2022; no later analysis)
- **Symptom:** Crash IllegalArgumentException 'Invalid notification (no valid small icon)' for Five Icon template on Samsung Galaxy A11 / Android 10 (BrowserStack). Device log shows 'Logo is null' from Utils.getAppIcon via getNotificationBitmap in CoreNotificationRenderer.
- **Root cause:** not stated in ticket. HYPOTHESIS: small icon resource not resolved (pt_small_icon / manifest meta / app logo null) so setSmallIcon receives 0.
- **Signature in a diff:** Notification build path that calls setSmallIcon with an unvalidated resource id or app icon that may be null.
- **Fix pattern:** none yet.
- **Guard test:** Render with no configured small icon and null app logo; must fall back to a valid icon or skip, not throw.
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** SDK-1497, SDK-1449

### device

#### DV-01 - OEM/OS-specific delivery and events (Vivo/Samsung A16, Xiaomi)
- **Status:** KNOWN / closed without repro
- **Symptom:** events not captured on some devices
- **Root cause:** OEM background limits
- **Signature in a diff:** changes to delivery/scheduling
- **Fix pattern:** —
- **Guard test:** device matrix
- **Families:** F-VERSION-SKEW
- **Evidence:** #948, #239, #268

#### JO-9 - Push not delivered to OEM devices when app swiped away (force-stopped state); impression drop on Samsung/Oppo
- **Status:** OPEN SDK-5996 (Need More Information, P2); SDK-6155 (To Do, P2, customer impression drop)
- **Symptom:** No push when app killed on Oppo/Samsung; logs only when foreground/background. A customer reports push impression drop since June 2026, notifications appear only when app is launched.
- **Root cause:** SDK-5996 comment: expected OS behaviour, OEM puts the package in force-stopped state so FCM drops the message before any CleverTap code runs; not an SDK defect. SDK-6155: no root cause in ticket; assumption is OEM suppression; R&D needed (not stated in ticket otherwise).
- **Signature in a diff:** Not diff-detectable as a bug. Review relevance: a PR claiming to fix killed-state delivery without an OEM push channel; or adding delivery-rate claims.
- **Fix pattern:** none; only OEM push channels (OPPO/Heytap etc) are suggested in the SDK-5996 comment.
- **Guard test:** Manual OEM matrix; do not write unit tests.
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-5996, SDK-6155, SUC-137381, SUC-137772

---

## CATALOG-ADD candidates (approved and added)
The four candidates CAND-1 to CAND-4 were checked against the code and are now catalog entries RC-17 (CTExecutors check-then-put), RC-18 (Task lists), RC-19 (thread-id shortcut) and RC-20 (coroutine scope ownership, family F-COROUTINE-SCOPE-OWNER). New unapproved candidates go here.
