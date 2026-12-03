# Regression catalog (generated from catalog.json; edit the JSON, then run `catalog_scan.py render`)

88 known bugs/races/risks in 21 families. Each entry: symptom, root cause, what a reintroducing diff looks like (Signature), fix pattern, guard test, evidence.

## Families (a hit on one member means: check ALL members and hunt for unreported siblings)
### F-CHECK-THEN-CREATE - Check-then-create / duplicate singleton
- **Shared root cause:** two threads both miss a `get` and both build; or a lazy default races a setter
- **Members:** RC-01 [FIXED on unreleased 9.0.0 (SDK-6254); issue #1113 still OPEN] Duplicate CleverTapAPI/CoreState on first init from a background thread; RC-05 [FIXED 8.3.x] Default DisplayUnitCache lazy-install not atomic vs public setter; RC-14 [FOUND in review (CSV #2)] HMS/provider version registered only if a race is won; RC-15 [FIXED 2023-06] Check-then-act on in-app exclude (race when deciding whether to show); RC-08 [PRE-EXISTING (noted in 1137)] Race on the first-init guid / Feature Flag controller visibility
- **Hunt for unreported siblings:** grep for `== null` followed by assignment, `getOrPut`, lazy default getters next to setters, `static .* instance`, `companion .* instance`; every per-account manager/cache (ControllerManager, stores, controllers). Ask: who else can call this first, from which thread?

### F-SHARED-COLLECTION - Plain collection shared across threads / iterated while mutated
- **Shared root cause:** ArrayList/HashMap written on one execution context, iterated or replaced on another
- **Members:** RC-02 [FIXED 7.0.x-7.4.x] ConcurrentModificationException iterating listener lists; RC-03 [FIXED 8.1.0] IndexOutOfBounds from ArrayList mutated by coroutines (file preload/cleanup); RC-04 [FIXED 4.7.x] Instance map iterated from job-service thread (HashMap); RC-10 [FOUND in review (1106, CSV)] Plain ArrayList/HashMap shared between serial queue, coroutine and IO; RC-13 [REVERTED (fix not kept)] Push provider list CME (fix reverted); RC-06 [FIXED] Network encryption session key not thread safe; RC-07 [FIXED 4.0.3 / 4.7.x] Product Config / Feature Flag / VarCache init and fetch concurrency
- **Hunt for unreported siblings:** grep `ArrayList<|HashMap<|mutableListOf|mutableMapOf|HashSet<` in main sources; for each field list writers and readers by thread (serial queue / IO / coroutine / main). Listener lists, caches, handler maps, provider lists, pending queues.

### F-RMW-COUNTER - Non-atomic read-modify-write on counters and persisted state
- **Shared root cause:** get, modify, put with no lock; apply() async visibility
- **Members:** RC-09 [FOUND in review of ND PR (1106)] Lost increments: read-modify-write of persisted counters across threads; AD-05 [FIXED (1108) / FOUND (1097)] Cap/frequency definitions disagree; calendar window off-by-one
- **Hunt for unreported siblings:** grep `putInt|putLong|increment|count\+\+|+= 1` near SharedPreferences/StorageHelper/DB; every cap, trigger count, session counter, first-time-request count.

### F-SERIAL-QUEUE-BLOCK - Blocking or slow work on the per-account serial queue
- **Shared root cause:** one thread carries all events; anything slow delays everything
- **Members:** RC-16 [FOUND in review (1137)] Blocking call placed on the per-account serial queue; AN-09 [FOUND in review (1117, 1137)] Per-event/hot-path cost: sequential timed reads, GAID on serial queue; RC-11 [FIXED pre-merge (8.5.0)] Cancel `finally` fires a visible side effect before state reset (cross-user leak)
- **Hunt for unreported siblings:** read every `postAsyncSafely`/`postAsyncSafelyTask` lambda: any network, GAID, `future.get`, sleep, large parse, lock wait?

### F-PERSIST-ORDER - Persist-before-work / overwrite-good-with-bad / delete-on-transient
- **Shared root cause:** state is saved or destroyed before success is known
- **Members:** PS-01 [FOUND in review (1106)] 'Done' marker saved before the work; PS-02 [FOUND in review (1117)] Good saved value overwritten by null/timeout; PS-03 [FOUND in review (1124)] Destructive delete on a transient failure; PS-04 [FOUND in review (1097)] Cache overwritten by empty/partial/stub-only response; PS-07 [FIXED] Migration/encryption failure leaves flag wrong; OOM on big strings; PS-05 [IN PROGRESS (PR 1164 / SDK-6376)] Stale server state not removed (CS in-app)
- **Hunt for unreported siblings:** grep `last\w* =`, `setMigrated`, `delete|remove` after a nullable get, cache `set/clear` in response handlers; every migration, reset-daily, restore, response-to-cache code path.

### F-ROUNDTRIP - Serialization asymmetry
- **Shared root cause:** a field read by one side but not written by the other
- **Members:** PS-06 [FOUND in review (1138)] Serialization round-trip drops a field
- **Hunt for unreported siblings:** every class with both a JSON constructor and toJSON/toString/Parcel: diff the field lists.

### F-OOM-UNBOUNDED - Unbounded data in one piece (OOM / TransactionTooLarge / RemoteViews)
- **Shared root cause:** size grows with server or user data and nothing caps it
- **Members:** PS-08 [FIXED 8.6.0] Whole in-app queue serialised+encrypted+Base64 as one string (OOM, Error kills thread); PS-07 [FIXED] Migration/encryption failure leaves flag wrong; OOM on big strings; LC-02 [FIXED 8.6.0] TransactionTooLargeException: whole in-app parceled into Intent extras; LC-12 [FIXED 2024-09] OOM/crash with large image in InAppNotificationActivity; LC-13 [BY DESIGN (documented)] RemoteViews bitmap budget exceeded -> notification dropped; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI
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
- **Members:** RC-12 [FIXED 8.0.0] Activity reference nulled while a fragment-based in-app is shown; LC-10 [FOUND in review (1124)] Restore path diverges from normal show path; LC-11 [KNOWN (team decision)] Impression fires again on rotation/restore
- **Hunt for unreported siblings:** `currentlyDisplayingInApp`, pending queues, `isShowing`-style flags: list every exit path of the function that sets them.

### F-EVENT-TRUTH - Event truthfulness: fired when not shown / fired twice / wrong data
- **Shared root cause:** recording is decoupled from the thing actually happening
- **Members:** AD-01 [NARROWED (null-channel edge)] Viewed/Rendered fires though nothing was shown; AD-02 [CONTRACT DECISION] Duplicate Notification Viewed on second delivery path; LC-11 [KNOWN (team decision)] Impression fires again on rotation/restore; AD-03 [FOUND in review (1117/af)] af header wrong/missing/stale; AD-04 [FOUND in review (1115)] Manifest meta-data key overwrites core af field; AD-09 [NEW FEATURE 9.0.0] Flushed-on-background delivery must not lose or duplicate events
- **Hunt for unreported siblings:** every call to Viewed/Clicked/Rendered/App Launched/push-impression recording: what early returns exist before it, what retriggers it (rotation, restore, second delivery path, retries)?

### F-IDENTITY-SWITCH - User switch leaves old-user state behind
- **Shared root cause:** per-user caches/queues/jobs not reset before the new identity is used
- **Members:** AD-06 [FIXED / classes] Identity switch leaves caches/queues of the old user; RC-11 [FIXED pre-merge (8.5.0)] Cancel `finally` fires a visible side effect before state reset (cross-user leak); AD-07 [FIXED] Event/profile property normalisation after the DB query
- **Hunt for unreported siblings:** list every per-user cache, queue, buffered item and in-flight job; confirm each is reset in the onUserLogin/asyncProfileSwitchUser path.

### F-CAPS-WINDOWS - Caps, counters and calendar windows
- **Shared root cause:** gate, count and trim defined differently; off-by-one at midnight; parity with iOS
- **Members:** AD-05 [FIXED (1108) / FOUND (1097)] Cap/frequency definitions disagree; calendar window off-by-one; RC-09 [FOUND in review of ND PR (1106)] Lost increments: read-modify-write of persisted counters across threads; AD-08 [OPEN (#1013)] Debug level 2 does not send debug=true
- **Hunt for unreported siblings:** every place that compares counts to limits or resets by date: one helper? matches iOS rule?

### F-R8-REFLECTION - Things that only break in minified/shrunk release builds
- **Shared root cause:** names, reflection, generated constructors, resource names do not survive R8
- **Members:** CP-03 [FIXED 8.6.0 (must exist on shipping branch)] R8/AGP 9 strips Room database constructor; CP-04 [FIXED] Resource looked up by name vanishes under strict resource shrinking; CP-05 [FIXED] Obfuscated release: reflection, class names, enums; CR-04 [FIXED] Parcel unmarshalling / CREATOR stripped in release
- **Hunt for unreported siblings:** grep `Class.forName|getIdentifier|valueOf\(|javaClass.name|Parcelable|_Impl`; confirm keep rules exist in consumer-rules.pro on the SHIPPING branch; test with minify+shrinkResources.

### F-VERSION-SKEW - Host library / module / OS version skew
- **Shared root cause:** the integrator pins older libraries or older Core; Kotlin/Java 8 constructs need newer classes
- **Members:** CP-01 [FIXED 8.6.0] WorkManager Companion class missing on 2.9.1; CP-02 [FIXED 8.4.0] Media3 Player.Listener default methods -> AbstractMethodError on API 23; CP-06 [FIXED] Missing optional dependency classes (Glide, Mipush, ExoPlayer); CP-07 [FOUND in review (CSV #1)] New Core type required by a compileOnly module; CP-09 [FOUND in review] Public API behaviour changed without a note (live->copy, never null, side effects); CP-10 [DECISION (1163 obsolete)] Nullability annotations on public callbacks break Kotlin overrides; PS-09 [FIXED 8.4.0] UPSERT unsupported on SQLite < 3.24 (API 23-29); CP-11 [KNOWN] Edge-to-edge, tablets, portrait lock, foldables, Android 13/14/16/17 behaviours; DV-01 [KNOWN / closed without repro] OEM/OS-specific delivery and events (Vivo/Samsung A16, Xiaomi)
- **Hunt for unreported siblings:** every library singleton accessor called from Kotlin, every interface default method implemented, every optional library reference, every SQL feature, every new Core type used by a compileOnly module.

### F-SECURITY-HYGIENE - Security feature gaps
- **Shared root cause:** mutable PendingIntent, exported components, weak crypto, silent fail-open, leaked logs, untrusted payloads
- **Members:** SC-01 [FIXED] Implicit / mutable PendingIntent (Android 12); SC-02 [FIXED] Exported components; SC-03 [FIXED (AES-GCM added)] Weak crypto (AES-CBC/PKCS5); SC-04 [FIXED 8.0.0] printStackTrace leaks; SC-05 [FIXED 2021] SecurityException from telephony/network APIs; SC-06 [FIXED 8.6.0 / minor open] Security feature that fails open silently (SSL pinning); CP-08 [FIXED 8.6.0] `javaClass` inside Kotlin apply{} is the receiver; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI
- **Hunt for unreported siblings:** grep `PendingIntent\.|exported|Cipher.getInstance|printStackTrace|sslContext`; every security fallback path: loud log + test that fails on old code?

### F-BAD-INPUT - Malformed or unexpected input crashes
- **Shared root cause:** server/push/Intent data trusted without validation
- **Members:** CR-01 [FIXED 7.7.0] Invalid colour string in in-app payload; CR-02 [FIXED] Null/uninitialised inbox/in-app/listener used; CR-03 [FIXED] Wrong type from server (Int vs String, Int vs Long, Double vs Long); CR-04 [FIXED] Parcel unmarshalling / CREATOR stripped in release; CR-05 [FIXED then policy reverted] Custom/preview payload can crash or drive UI; LC-03 [FIXED partly; guard reverted (0d6b513ed)] CTInboxActivity NPE without configBundle / getCoreState null in onDestroy
- **Hunt for unreported siblings:** every parser of payload fields: missing, null, wrong type, empty, huge; every API usable before its sub-module is initialised.

### F-RELEASE-DRIFT - Release drift
- **Shared root cause:** docs/templates overwrite, missing or reverted fixes, CI blind spots, visible change in 'cleanup'
- **Members:** RL-01 [KNOWN TRAP] Changelog written only to docs/ (overwritten by copyTemplates); RL-02 [KNOWN] Fix present on develop but missing on the shipping branch / reverted; RL-03 [KNOWN] CI guard cannot see regressions / does not run on stacked PRs; RL-04 [FOUND in review (1166)] Build tooling hazards (git exec at config time, hooks); RL-05 [RULE (SDK-6327)] Cleanup PR changed something visible; RL-06 [RULE] Local paths or scratch files in tracked changes
- **Hunt for unreported siblings:** diff templates/ vs docs/, check consumer-rules.pro and reverted commits on the shipping branch, CI triggers and baselines.

### F-PUSH-TEMPLATE - Push-template rendering parity and limits
- **Shared root cause:** two render tiers, OS limits, per-template quirks
- **Members:** PT-01 [FOUND in review (1106)] Renderer re-parses raw extras instead of TemplateData; PT-02 [FIXED (many)] Timer / FiveIcon / InputBox template notification bugs (Android 12+, margins, impressions); PT-03 [KNOWN] Rating/custom templates: limits measured on device; LC-13 [BY DESIGN (documented)] RemoteViews bitmap budget exceeded -> notification dropped
- **Hunt for unreported siblings:** template renderers: same TemplateData for both tiers, RemoteViews size, device run per template.

## Entries by category
### race

#### RC-01 - Duplicate CleverTapAPI/CoreState on first init from a background thread
- **Status:** FIXED on unreleased 9.0.0 (SDK-6254); issue #1113 still OPEN
- **Symptom:** StrictMode SQLiteDatabase leak, two DB handles, duplicate instance; ANR via class-init lock
- **Root cause:** instanceWithConfig put the instance into the static map only after `new CleverTapAPI` returned; a DeviceInfo main-thread listener re-entered and built a second CoreState
- **Signature in a diff:** Any check-then-create of an instance/singleton (`get` then `create` then `put`) without one atomic getOrCreate; construction that can trigger a callback which looks the instance up again
- **Fix pattern:** CleverTapInstanceStore.getOrCreate (ConcurrentHashMap fast path + synchronized create). Residual: main-thread re-entry blocks while the lock is held
- **Guard test:** N threads call instanceWithConfig for one account, assert one CleverTapAPI and one DB (LeakedDbInstanceRaceInstrumentationTest pattern)
- **Families:** F-CHECK-THEN-CREATE
- **Evidence:** #1113, SUC-137395, SDK-6254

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
- **Families:** F-SHARED-COLLECTION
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
- **Families:** F-CHECK-THEN-CREATE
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
- **Evidence:** #428

#### RC-16 - Blocking call placed on the per-account serial queue
- **Status:** FOUND in review (1137)
- **Symptom:** all events/profile/in-app evaluation delayed (GAID fetch without timeout)
- **Root cause:** Play Services call inside the serial queue
- **Signature in a diff:** `postAsyncSafely` lambda containing a blocking/timed call (future.get, GAID, network, sleep)
- **Fix pattern:** run on IO with a timeout, post the result back
- **Guard test:** assert the serial queue is not held longer than N ms
- **Families:** F-SERIAL-QUEUE-BLOCK
- **Evidence:** 1137 #1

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
- **Families:** F-PERSIST-ORDER
- **Evidence:** 1097 #2, #3

#### PS-05 - Stale server state not removed (CS in-app)
- **Status:** IN PROGRESS (PR 1164 / SDK-6376)
- **Symptom:** in-app keeps showing after the server removed it
- **Root cause:** empty inapp_notifs_cs ignored; inapp_stale cleared counts but not the stored campaign
- **Signature in a diff:** response handlers that ignore empty lists or clear only counters
- **Fix pattern:** treat empty as authoritative; remove stored campaign
- **Guard test:** server sends empty list; assert store empty
- **Families:** F-PERSIST-ORDER
- **Evidence:** SDK-6376, mem sdk6376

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
- **Evidence:** SDK-6258 (PR 1127)

#### PS-09 - UPSERT unsupported on SQLite < 3.24 (API 23-29)
- **Status:** FIXED 8.4.0
- **Symptom:** inbox silently empty on older devices; error logged at verbose
- **Root cause:** UPSERT needs SQLite 3.24
- **Signature in a diff:** `ON CONFLICT ... DO UPDATE`, window functions, RETURNING in SQL; insertWithOnConflict assumptions
- **Fix pattern:** UPDATE then INSERT
- **Guard test:** run on API 23-29 emulator
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-5955 (PR 1041)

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
- **Families:** F-MAIN-THREAD-INIT
- **Evidence:** #679, #669, #156, #35, #666, SDK-3925, SDK-4504, SDK-4215, SDK-3530, SDK-1970, SDK-934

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
- **Evidence:** #771, #678, #677, #397, SDK-2667, SDK-2938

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
- **Families:** F-CONTEXT-LEAK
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
- **Families:** F-PROCESS-DEATH, F-BUSY-FLAG
- **Evidence:** 1124 #1-#3

#### LC-11 - Impression fires again on rotation/restore
- **Status:** KNOWN (team decision)
- **Symptom:** duplicate Notification Viewed
- **Root cause:** onViewCreated -> didShow every time
- **Signature in a diff:** didShow/Viewed in a lifecycle callback without a per-display guard
- **Fix pattern:** per-display guard
- **Guard test:** rotate
- **Families:** F-PROCESS-DEATH, F-BUSY-FLAG, F-EVENT-TRUTH
- **Evidence:** 1124 #7, #1120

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
- **Evidence:** mem carousel-remoteviews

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
- **Families:** F-BAD-INPUT
- **Evidence:** #198, #41, #134, #66, #64, #93, SDK-3422, SDK-2603, SDK-3795, MC-1881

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

### compat

#### CP-01 - WorkManager Companion class missing on 2.9.1
- **Status:** FIXED 8.6.0
- **Symptom:** NoClassDefFoundError WorkManager$Companion at Push Amp
- **Root cause:** Kotlin call compiles to Companion (2.10+ only); catch Exception not Throwable
- **Signature in a diff:** Kotlin call into a library singleton accessor; catch of Exception around library use
- **Fix pattern:** Java accessor (CTWorkManagerAccessor); catch Throwable
- **Guard test:** run on WorkManager 2.9.1
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-6153 (PR 1129), #453

#### CP-02 - Media3 Player.Listener default methods -> AbstractMethodError on API 23
- **Status:** FIXED 8.4.0
- **Symptom:** AbstractMethodError on old devices
- **Root cause:** interface default methods not implemented on API 23
- **Signature in a diff:** implementing a library interface relying on Java 8 default methods
- **Fix pattern:** explicit overrides
- **Guard test:** API 23 emulator
- **Families:** F-VERSION-SKEW
- **Evidence:** SDK-5951, SDK-1429

#### CP-03 - R8/AGP 9 strips Room database constructor
- **Status:** FIXED 8.6.0 (must exist on shipping branch)
- **Symptom:** NoSuchMethodException WorkDatabase_Impl.<init> at start
- **Root cause:** R8 removed the generated constructor
- **Signature in a diff:** new reflection-reached classes without keep rules; keep rule missing on the feature branch
- **Fix pattern:** ship keep rule in consumer-rules.pro
- **Guard test:** minified sample build
- **Families:** F-R8-REFLECTION
- **Evidence:** SDK-6284 (PR 1121)

#### CP-04 - Resource looked up by name vanishes under strict resource shrinking
- **Status:** FIXED
- **Symptom:** close button missing in release
- **Root cause:** getIdentifier("ct_close") invisible to the shrinker
- **Signature in a diff:** getIdentifier/resource by name
- **Fix pattern:** static R reference + tools:keep
- **Guard test:** shrinkResources build
- **Families:** F-R8-REFLECTION
- **Evidence:** SDK-5897 (PR 1021)

#### CP-05 - Obfuscated release: reflection, class names, enums
- **Status:** FIXED
- **Symptom:** crashes only in minified builds (in-app, RenderMax, Logger)
- **Root cause:** reflection on SDK classes / names used as keys
- **Signature in a diff:** Class.forName, javaClass.name as key, enum valueOf on payload
- **Fix pattern:** keep rules; avoid reflection on SDK classes
- **Guard test:** minified build
- **Families:** F-R8-REFLECTION
- **Evidence:** #385, #379, #389, #479, #654, #488

#### CP-06 - Missing optional dependency classes (Glide, Mipush, ExoPlayer)
- **Status:** FIXED
- **Symptom:** NoClassDefFoundError
- **Root cause:** optional class reached when absent
- **Signature in a diff:** new code touching an optional library without a presence guard and Throwable catch
- **Fix pattern:** guard + catch Throwable
- **Guard test:** app without the library
- **Families:** F-VERSION-SKEW
- **Evidence:** #648, #456, #345, #361, #155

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
- **Families:** F-VERSION-SKEW
- **Evidence:** 1137 #2, 1138 #3

#### CP-10 - Nullability annotations on public callbacks break Kotlin overrides
- **Status:** DECISION (1163 obsolete)
- **Symptom:** compile errors in K1/K2 consumers
- **Root cause:** @NonNull/@Nullable added to public Java callbacks
- **Signature in a diff:** adding nullability annotations to public interfaces
- **Fix pattern:** avoid or document
- **Guard test:** —
- **Families:** F-VERSION-SKEW
- **Evidence:** 1163

#### CP-11 - Edge-to-edge, tablets, portrait lock, foldables, Android 13/14/16/17 behaviours
- **Status:** KNOWN
- **Symptom:** layout cut-off, lost notification click, permission prompt crash
- **Root cause:** OS behaviour changes
- **Signature in a diff:** new UI/permission/notification code without version guards
- **Fix pattern:** SDK_INT guards, tests on those versions
- **Guard test:** device matrix
- **Families:** F-VERSION-SKEW
- **Evidence:** #873, #692, #393, #693, #202

### security

#### SC-01 - Implicit / mutable PendingIntent (Android 12)
- **Status:** FIXED
- **Symptom:** vulnerability report; push not appearing targeting 12
- **Root cause:** missing FLAG_IMMUTABLE / implicit intents
- **Signature in a diff:** PendingIntent.get* without FLAG_IMMUTABLE/explicit component
- **Fix pattern:** FLAG_IMMUTABLE (or deliberate MUTABLE), explicit Intent
- **Guard test:** lint/PendingIntent scan
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** #232, #329, #472, #12, #202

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
- **Evidence:** #926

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
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** #148, #147, #139

#### SC-06 - Security feature that fails open silently (SSL pinning)
- **Status:** FIXED 8.6.0 / minor open
- **Symptom:** pinning silently off for ~3 years
- **Root cause:** sslContext null falls back to system trust, logged at Logger.i
- **Signature in a diff:** fallback path of a security feature without a loud log/test
- **Fix pattern:** pin all roots; warn-level log; test that fails on old code
- **Guard test:** unit test with KeyStore classloader
- **Families:** F-SECURITY-HYGIENE
- **Evidence:** SDK-6256, 1116 #3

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
- **Evidence:** 1106 #4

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
- **Families:** F-RMW-COUNTER, F-CAPS-WINDOWS
- **Evidence:** SDK-6157 (PR 1108), 1097 #1,#4,#5

#### AD-06 - Identity switch leaves caches/queues of the old user
- **Status:** FIXED / classes
- **Symptom:** wrong profile merge, buffered in-app shown to new user
- **Root cause:** onUserLogin did not reset per-user state
- **Signature in a diff:** new per-user cache/queue/job without a reset in the login path
- **Fix pattern:** reset all before using new identity
- **Guard test:** login with buffered state
- **Families:** F-IDENTITY-SWITCH
- **Evidence:** #552, #521, #486, #177, #113, SDK-6162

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
- **Evidence:** mem feedback-cleanup-no-visible-change

#### RL-06 - Local paths or scratch files in tracked changes
- **Status:** RULE
- **Symptom:** wrapper URL incident
- **Root cause:** local path committed
- **Signature in a diff:** absolute /Users/... paths, .claude/, .kotlin/ in a diff
- **Fix pattern:** remove
- **Guard test:** —
- **Families:** F-RELEASE-DRIFT
- **Evidence:** mem feedback-no-local-paths-in-repo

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
- **Evidence:** #579, #470, SDK-1808, SDK-1447, SDK-1446, SDK-1449, SDK-1804, SDK-2160

#### PT-03 - Rating/custom templates: limits measured on device
- **Status:** KNOWN
- **Symptom:** clipped Submit, chip height not applied, old PT drops unknown pt_id
- **Root cause:** layout limits (row max 358dp)
- **Signature in a diff:** new fields in expanded rows
- **Fix pattern:** measure with uiautomator
- **Guard test:** device
- **Families:** F-PUSH-TEMPLATE
- **Evidence:** mem custom-rating-pr1050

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

## Added from web best practices (2026-12-02)
Each line: what to check | how | severity | source | SDK evidence. "Check whether" means not yet confirmed in the code; confirm before you report.

**W0-1 Family sweep covers the whole module, not only the diff.** [https://www.skills.sh/trailofbits/skills/variant-analysis]
 For a family with a fixed member, list EVERY `get(...)` then `put(...)` on a non-concurrent map in `src/main`: `grep -rn "\.get(" -A3 --include=*.java --include=*.kt clevertap-*/src/main | grep -n "put("`.
 For each hit say which threads can reach it. Two reachable threads = MEDIUM (MAJOR if it breaks ordering or creates two owners). One thread only = drop.
 Evidence (verified): `CTExecutors.postAsyncSafelyTask(featureTag)` does `postAsyncSafelyTasks.get(tag)` then `put(...)` on a plain `HashMap`, no lock (`CTExecutors.java` lines 31, 96-100). The same shape was fixed in `CleverTapInstanceStore.getOrCreate`. Callers use `CTExecutorFactory.executors(config).postAsyncSafelyTask()` from the serial queue and elsewhere: check whether two threads can make the first call for one tag.
**W0-2 Write the family as a rule, then an exact and a widened pattern.** [https://www.skills.sh/trailofbits/skills/variant-analysis]
 For every family hit, write: (1) the root cause as a rule ("state X must be created once"), (2) the exact regex, (3) the widened regex. In Scope checked write `hits / real` per family. MINOR (process). Do not widen outside the touched module unless the exact pattern already found a real case.
**W0-3 Every catalog fix needs a test that fails on the base.** [https://groups.google.com/g/golang-dev/c/74YDGx_sZF4] (community practice, one thread)
 Fix PR for a catalog entry with no test that fails on the base = MEDIUM. With a written reason (too hard to test) = MINOR. Read the test: does it call the old code path and assert the bad outcome? If you did not run it say "not run" under Not verified. Pure refactor or docs: no test needed.
 Evidence: `LeakedDbInstanceRaceInstrumentationTest` exists but is untracked in git (`git status`), so CI does not run it. Check whether it is added in the PR.
**W0-4 A fix is incomplete if it guards writers but leaves readers or sibling entry points open.** [https://arxiv.org/pdf/1311.1895]
 For every fix in the diff, list the other entry points of the same state (public setters, `setInstances`, factory paths, readers) and say which got the same protection.
 Writers guarded, reader can see a half-built or empty state = MEDIUM. If only tests call the open entry point (`grep -rn`), MINOR.
 Evidence (verified): `CleverTapInstanceStore.replaceAll` does `instances.clear()` then `putAll()` under `synchronized(this)`, but `all()`, `get()`, `isEmpty()` (lines 40-47) are lock-free. A reader between the two calls sees an empty registry. Check who calls `replaceAll` (`grep -rn replaceAll`).
**W0-5 Tool-existence check before any Gradle gate.** [https://github.com/Kotlin/binary-compatibility-validator]
 Run `./gradlew tasks --all | grep -i "apiCheck\|apiDump"` first. In the 9.0.0 checkout there is no `explicitApi`, no binary-compatibility-validator and no `.api` file (grep of `*.gradle`, `*.kts`, `*.toml` found none). `apiCheck`, `apiInteropCheck`, `consumerLinkCheck` do not exist here.
 No task: do a manual public-signature diff, see skill `sdk-review-15-hybrid-wrappers` `scripts/public_api_diff.sh` (compares two AARs), plus `git diff` on `public`/`protected`/`@RestrictTo` declarations. Write "no API snapshot in this branch" under Not verified. Never write "apiCheck passed".
 Team proposal (not a PR finding): add `apiDump`/`apiCheck` or the KGP 2.2 built-in validation (the repo is on Kotlin 2.2.10).
**W0-6 Behaviour compatibility: changed defaults.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 A default value is compiled into the caller. A changed default argument, default dispatcher, timeout, retry count or cap on a public or `@RestrictTo(LIBRARY_GROUP)` signature changes behaviour for already-compiled callers. MEDIUM in a cleanup PR (SDK-6327 rule), MINOR otherwise. `internal` classes always rebuilt with the SDK are exempt.
 How: `git diff <base>...<head> | grep -n "^[-+].*= .*[,)]"` on constructor and function signatures, then read the callers.
**W0-7 Deprecation hygiene.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 New `@Deprecated` with no message naming the replacement and no `ReplaceWith` = MINOR. Removing an API that is still `@Deprecated(level = WARNING)` in a minor release = MAJOR (public break). `@RestrictTo` APIs are not covered by this promise. The SDK has many `@Deprecated` uses (for example `CTFeatureFlagsListener`, `ControllerManager`): check whether each states a replacement.
**W0-8 Runtime detector for main-thread and DB-leak families.** [https://developer.android.com/reference/android/os/StrictMode]
 For `F-MAIN-THREAD-INIT` and DB-leak entries ask for a debug run with StrictMode thread policy (`detectDiskReads`, `detectNetwork`) and VM policy (`detectLeakedSqlLiteObjects`, `detectLeakedClosableObjects`). If not run, write "Not verified". MINOR. StrictMode is debug-only and not complete.
**W0-9 Baseline edits are reviewable events.** [https://detekt.dev/docs/rules/coroutines]
 If the diff touches a lint baseline file or `config/detekt/detekt.yml` to hide a warning, ask why. MEDIUM when a baseline entry is added for code the same PR wrote. Regenerating after a tool upgrade is fine. Note: detekt runs with `ignoreFailures = true` (see `config/detekt/detekt.yml` comment), so a clean exit proves nothing; read the report.
**W0-10 Catalog candidates from the research.** The unapproved entries are listed at the end of `references/catalog.md` under "CATALOG-ADD candidates (not yet approved)". In a review, if the diff touches `CTExecutors`, `Task`, `PostAsyncSafelyExecutor`, `LocalDataStore` thread-id code or a coroutine scope owner, run those candidates as extra hunts and say they are candidates, not catalog facts.
