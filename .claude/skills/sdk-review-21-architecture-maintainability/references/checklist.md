# Phase 21 checklist: architecture, design, maintainability

Numbers below were mined from `release/core_9.0.0` at commit `d481ed90b` (core, pushtemplates, geofence, hms main sources; tests excluded) with the scripts in this skill. Re-run `scripts/import_graph.py --full` and `scripts/arch_scan.sh` to refresh them. Counts are text-based: good for trend and direction, not exact to the line. File, line, package-edge, cycle, wrong-direction, method-size, `CoreState`, static-field, catch and `Clock` numbers were re-counted on the `develop` tree on 2026-12-03 and matched; the commit-history trend rows and "in 40 commits" growth figures were not re-counted.

## 0. Current architecture in numbers (the baseline you compare a diff against)
| Fact | Number |
|---|---|
| Source files / lines (main) | core 514 files, 72,097 lines (346 `.kt` 40,975 lines, 168 `.java` 31,122 lines); pushtemplates 81 files, 9,053 lines; geofence 28 Java files, 3,905 lines; hms 8 Java files, 397 lines |
| Biggest files | `CleverTapAPI.java` 4,038; `InAppController.kt` 1,676; `AnalyticsManager.java` 1,343; `PushProviders.kt` 1,205; `DeviceInfo.java` 982; `CleverTapFactory.kt` 850; `PushTemplateReceiver.java` 832 |
| Biggest packages (lines) | `inapp` 19,347 (155 files); `inbox` 5,403; `pushnotification` 3,817; `network` 3,361; `db` 3,202 |
| Longest method | `CleverTapFactory.getCoreState` 731 lines (was 542 at 100 commits ago, 73 `= SomeClass(` constructions) |
| Long / complex methods (heuristic) | 3,963 methods; 90 over 60 lines; 25 over 100 lines; 52 with complexity 15 or more; 11 with 25 or more. Worst: `PushProviders.triggerNotification` (177 lines, cc about 35), `InAppController.showInApp` (188, cc about 34), `TemplateRenderer.renderNotification` (169, cc about 32) |
| `CoreState` | 35 constructor properties (a service locator that every feature reads from) |
| Package graph | 24 of the 29 nodes (25 core packages, the root package, 3 add-on modules) sit in ONE cycle; 157 package-to-package edges (21 even without the `(root)` hub); biggest edges `inapp -> (root)` 186 imports, `(root) -> inapp` 90, `pushnotification -> (root)` 73, `inbox -> (root)` 64 |
| Wrong-direction edges (by this skill's rules) | 15 package pairs, 35 imports (`response` and `login` are left out of the plumbing set because they are dispatchers by design): `db -> inbox` 5, `validation -> pushnotification` 5, `inapp -> variables` 5, `network -> inapp` 4, `utils -> inapp` 3 |
| Add-on modules -> core | pushtemplates 38 imports of root package + 18 `pushnotification` + 8 `bitmap` + 6 `task` + 4 `network`; hms 10 `pushnotification` + 7 root; geofence 8 root. No add-on imports another add-on. Core never imports an add-on. |
| Kotlin `object`s | about 70 by a grep of `object Name` declarations (61 when first mined; most `internal`, stateless helpers); `companion object` count is higher |
| Java static non-final fields (regex) | about 30: `CleverTapAPI` (debug level, default config, notification handlers, live-update factory, clock), `ManifestInfo` (6 account strings + instance), `CoreMetaData` (foreground flag, current activity, activity count), `LocalDataStore.EXECUTOR_THREAD_ID`, geofence singletons |
| Static instance lookups in core | 14 calls of `CleverTapAPI.getDefaultInstance/instanceWithConfig/getInstances` in 8 files outside the API class and the store (for example `InAppNotificationActivity`, `CTInAppBaseFullHtmlFragment`, `CTInboxListViewFragment`) |
| Wall clock vs `Clock` | 35 `System.currentTimeMillis()` in main; `Clock` is injected in many managers (`ImpressionManager`, `NdFCManager`) |
| Threads outside `CTExecutors` | 9 direct `Executors.new*` / `Thread(` calls in main (several are the executors themselves); coroutine scopes are extra |
| Error strategy | 437 `catch (Exception/Throwable)`, 248 of them `Throwable`; 0 `printStackTrace`; errors go to `Logger` |
| Public surface | 104 `@RestrictTo` in 71 files; 278 Kotlin files with an `internal` declaration; `CleverTapAPI` has about 202 public methods (50 of them static), 14 `@Deprecated`; 101 `@Deprecated` in the four main source sets |
| Debt markers | only 2 `TODO/FIXME` in main (low); 101 `@Deprecated` (the real compat debt) |
| Duplication | `inapp/fragment` 20 Kotlin fragments, 2,304 lines with a base-class family (`CTInAppBase*Fragment`); 2 copy-paste hits in the last 40 commits (`IconsStyle` vs sibling styles) |
| Trend (last 100 commits, 2025-07 to now) | `InAppController.kt` 809 -> 1,676 lines; `CleverTapFactory.kt` 545 -> 851; `CleverTapAPI.java` 3,798 -> 4,038; `AnalyticsManager.java` 1,248 -> 1,343; core Kotlin files 190 -> 346, Java 171 -> 168 (port plus new code in Kotlin); 100 commits touched `inapp` files 100 times, `pushtemplates` 53, `pushnotification` 38, `inbox` 25, `db` 17; 20 new package-to-package edges, one new package pulled into the cycle |
| Change amplification | last 40 commits: 187 main files across 8+ packages and 112 test files (feature work is wide, mostly `inapp`) |

## A. Layering and dependency direction (scan section 1)
Target picture (what the code mostly does; new code should keep to it):
```
add-on modules (pushtemplates, geofence, hms)  ->  core public / @RestrictTo(LIBRARY_GROUP) surface only
CleverTapAPI (facade)  ->  CoreState (wiring)  ->  feature managers (inapp, inbox, variables, product_config, displayunits, pushnotification, login, profile)
feature managers  ->  plumbing (network, db, store, utils, task, validation, cryption, events)
plumbing  -/->  features   (should not point back up)
```
- A1 Plumbing imports a feature package (`db -> inbox`, `network -> inapp`, `utils -> inapp`, `validation -> pushnotification`). New instance: MEDIUM. Fix: move the shared type down (a model or an interface in the lower package), or pass a lambda/interface in.
- A2 Two feature packages import each other directly (`inapp <-> variables`, `displayunits -> inapp`). New instance: MEDIUM when it creates a two-way link, MINOR when one-way. Fix: depend on an interface in `interfaces/` or go through `CoreState`.
- A3 New package-to-package edge that makes a two-way dependency (`import_graph.py` prints "two-way dependency"): MEDIUM.
- A4 Add-on module uses core internals: `DownloadedBitmapFactory`, `HttpBitmapLoader`, `CTExecutorFactory`, `Task`, `CTNotificationIntentService` are `public` with no `@RestrictTo`, so integrators and add-ons can both use them; removing them later breaks both. New add-on import of a core class that is not `@RestrictTo`/documented API: MEDIUM ("leaks internals"); also check the pushtemplates minimum-core-version note (Phase 9, `public-api-check` skill).
- A5 Core imports an add-on module: never allowed. MEDIUM-or-higher, ask the `hybrid-sdk-impact` skill.
- A6 Root package `(root)` (classes directly in `com.clevertap.android.sdk`) is a hub: new feature logic belongs in the feature package, not in the root next to `CleverTapAPI`.
- A7 `Constants.java` grew 383 -> 512 lines in 40 commits: new string keys for one feature should live in that feature's own constants object (for example `InAppDelayConstants`) to stop the shared file from becoming a change hotspot.

## B. Wiring and state ownership (scan sections 3 and 4)
How the SDK wires things: `CleverTapAPI.instanceWithConfig` -> `CleverTapInstanceStore.getOrCreate` -> `CleverTapFactory.getCoreState(context, config, id)` builds every manager in one long function and returns a `CoreState`; features receive their collaborators by constructor. Statics exist for process-wide facts (`CleverTapAPI` handlers and debug level, `ManifestInfo`, `CoreMetaData` foreground state, `CleverTapInstanceStore`).
- B1 New collaborator is created inside the class that uses it (`SomeManager(...)` in a method body) or fetched with `CleverTapAPI.instanceWithConfig(...)`, `CleverTapInstanceStore.get(...)`, `CoreState` from a static: MINOR (hard to test), MEDIUM if it is on a lifecycle path where instance resolution can block or create a second instance (`F-CHECK-THEN-CREATE`).
- B2 New `object` holding `var` state, a `companion` `var`, a Java `static` non-final field, or a static collection in code that runs per account: MEDIUM. The second account in the same process shares it. Fix: make it an instance field of a per-account class (owned by `CoreState`) or key it by `accountId`. Process-global by design is fine only when it is truly global (screen state, a debug level) and documented. Evidence of the harm: `customSdkVersions` shared map and `EXECUTOR_THREAD_ID` static (Phase 2 R13).
- B3 Two sources of truth: the same fact kept in a field and in SharedPreferences/DB, or two flags that must be kept equal. Ask: which is authoritative on restart (`F-PERSIST-ORDER`)? Fix: one owner and a read-through accessor.
- B4 Singleton holding `Context`: always `applicationContext`. `CleverTapFactory.getCoreState` already converts it (SDK-6254). A new long-lived field of type `Activity`/`View`/`Fragment` outside UI classes is a leak (hand over to Phase 4).
- B5 Factory growth: `getCoreState` is 731 lines. Adding one more manager is expected; adding logic (conditions, parsing, branching) into the factory is not. Fix: a small `init<Feature>(...)` function like the existing `initFeatureFlags`, or a per-feature factory (`InAppSchedulerFactory`, `PIPConfigFactory` show the pattern).
- B6 New feature flag or config switch: where is it read (once at init into a constructor value, or on every call)? Is it per account (`CleverTapInstanceConfig`) or global? Is the default documented and is there a test for both values? A flag that is read from several places is a smell (a second reader will forget it).
- B7 Hybrid extension points: new public hooks for wrappers should be interfaces or a single registration point on `CleverTapAPI`, not new static setters (the static notification handlers on `CleverTapAPI` are the legacy shape).

## C. Responsibility size (scan sections 2 and 6)
Limits (adapted from detekt defaults: `LongMethod` 60 lines, `CyclomaticComplexMethod` 15, `LargeClass` 600 lines; `TooManyFunctions` has its own thresholds, check the version in use):
- C1 A method the PR pushes over 60 lines or cc 15, or makes longer when it was already over: MINOR (MEDIUM when it is a hot decision point like `InAppController.showInApp` or `PushProviders.triggerNotification`, where every feature adds a branch). Fix: extract the new branch into a named function or small class; do not rewrite the old body in a feature PR.
- C2 A god class grows by a NEW responsibility (a new concept, not one more field): MEDIUM. Report the before -> after line numbers. Biggest: `CleverTapAPI` (+112 in 40 commits), `InAppController` (+525), `AnalyticsManager` (+267), `CleverTapFactory` (+193). Fix: a new class in the feature package, wired in the factory, called from the god class in one line.
- C3 New class that is a "manager of managers" or a "Utils" bucket: MINOR. Look for a noun that says what it owns.
- C4 Data model with behaviour that touches Android (a model that builds a `Bitmap`, reads prefs): MINOR. Models should be plain data (`CTInAppNotification.kt` at 698 lines mixes parsing, state and copy logic already; do not add more).
- C5 A new `*Helper`/`*Util`/`*Manager` name where an existing class already owns the concept: MINOR, with the existing class named.
- C6 Constructor with more than about 8 parameters, or a class that needs `CoreState` just to reach two fields: MINOR; ask for the two dependencies instead of the whole locator.

## D. Testability (scan section 4)
- D1 Seams to use: `Clock`, `CTExecutors`/`MockCTExecutors`, `DispatcherProvider` (`CtDefaultDispatchers`), `StoreRegistry`, `ICTPreference`. A new class that uses `Dispatchers.IO`, `System.currentTimeMillis()`, `new Thread`, `getSharedPreferences` directly bypasses them.
- D2 Logic that needs a real `Context` to be tested (resources, files) should take a small interface or the values it needs.
- D3 A static call in the middle of a method that a test cannot replace (`CleverTapAPI.instanceWithConfig(...)` in a fragment) means the fragment can only be tested on a device; pass the controller in through the activity or fragment arguments factory.
- D4 Is there a test that builds the class with plain constructor arguments? If the PR adds a class and no constructor-level test, say so (the test phase 7 owns coverage; this phase owns "could it be tested").
- D5 Static state introduced: tests must reset it (`@After`); state that leaks between tests is a design smell and often a real two-account bug.

## E. Error-handling consistency
- E1 The SDK strategy is: never throw to the host app; catch `Throwable` at entry points, log with `Logger`, return a safe default. A new entry point that lets an exception out, or a new inner `catch (Throwable)` that swallows and hides a programming error with no log: MINOR (MEDIUM if it can hide data loss).
- E2 Mixed styles in one flow (`Result`/sealed `CallResult` in `network`, boolean returns in `db`, exceptions elsewhere). New code should follow the style of the package it lives in. Do not ask for a new style.
- E3 `runCatching` swallows `CancellationException` in coroutine code (Phase 1/2 owns it).

## F. Public surface and module boundaries (scan section 5)
- F1 New Kotlin class/object/interface in core is public by default. Ask: should it be `internal`? Kotlin `internal` is invisible to other modules, but add-on modules (pushtemplates, hms, geofence) need some core types; use `@RestrictTo(LIBRARY_GROUP)` for those, and say so in the finding fix.
- F2 `internal` becomes public in Java and in bytecode: Java callers and hybrid wrappers can still call it. Do not count on it for security (Phase 18, `public-api-check` skill).
- F3 New public method on `CleverTapAPI`: needs hybrid-wrapper impact (`hybrid-sdk-impact` skill), docs, and a deprecation plan; it also grows the roughly 200-method facade. Prefer a feature object (`cleverTapAPI.getXxx()`), as done for product config, variables, inbox.
- F4 Constructor of a public class has `internal constructor` already in many managers (`PushProviders internal constructor`): follow that.
- F5 Anything named `*Impl`, `*Internal`, `*Controller` that is exposed through a public signature leaks the implementation type. Return an interface.

## G. Duplication and dead code (scan section 7)
- G1 Added code that repeats six or more lines of existing code (scan hint), or a new `when` over template/in-app types that already exists elsewhere: MINOR. Name both locations. Typical places: `inapp/fragment` families, pushtemplates `styles/`, `content/` views, `PushTemplateReceiver` vs `TemplateRenderer` action-button code.
- G2 Duplicate means identical edge cases. Two similar blocks with different null/limit handling are not duplicates; say so in Dropped.
- G3 Dead code: a new private function never called, a parameter never read, a flag never set; a removed feature that left its constant, its keep rule, its string, its test. Use `grep -rn` on the symbol over main, test and sample.
- G4 Public member with no caller in the repo: only a finding if it is NOT API (hybrid wrappers and apps call public API; do not flag).

## H. Java-to-Kotlin migration (SDK-5701 pattern: port first, refactor later)
Core is now 57% Kotlin by lines and moving (190 -> 346 Kotlin files in 100 commits). The agreed pattern: a port PR changes language only; refactors come in a separate PR.
- H1 Mixed PR: port plus behaviour change plus restructuring in one diff (scan section 0 shows ported pairs): MEDIUM, because equivalence cannot be reviewed. Ask to split, or for a mapping table old -> new.
- H2 A port that silently changes public Java signatures (`@JvmStatic`, `@JvmOverloads`, nullability, getter names, checked exceptions): binary break for hybrids (Phase 1/5/15).
- H3 A port that turns a Java `static` into a Kotlin `object` property: state stays process-wide; fine for a port, a finding only if the PR claims to fix per-account state.
- H4 New code in Java in a package already ported: MINOR ("new files should be Kotlin"). New code in a Java file that is an obvious next port target is fine.
- H5 Port left Java idioms (getters, `Companion` constants without `const`): not a finding (see false-positives).
- H6 After the Kotlin migration: new Java files are not expected; a new `internal` without `@RestrictTo(LIBRARY_GROUP)` fails `apiInteropCheck`; a member used by another module must be `public` + `@RestrictTo`. See `sdk-pr-review/references/kotlin-migration.md`.

## I. Deprecation and compat debt
- I1 `@Deprecated` without `ReplaceWith`, a removal version, or a changelog line: MINOR.
- I2 New API added next to a deprecated twin without routing the old one to the new (two implementations to maintain): MINOR.
- I3 A compat shim (old key, old payload name) that has no TODO or ticket for removal: MINOR; they are how about 100 `@Deprecated` items accumulated.
- I4 Added `TODO/FIXME/HACK`: count them (the SDK has only 2, so even one new one is a visible trend); each needs a ticket id, otherwise MINOR.

## J. Change amplification (scan section 8)
- J1 A one-rule change that touches many files (a new in-app type edits `CTInAppType`, parser, controller, inflater, fragments, constants, tests) is the SDK's normal shape. A PR that touches 6+ packages should show a seam; ask "which one class owns this rule?".
- J2 The same string key or default repeated in three files: put it in one constant or one function (`F-ROUNDTRIP` risk, reader and writer drift).
- J3 Two switches on the same enum in two files: move the behaviour next to the enum (or into a strategy).

## K. Web best practices (used as references; one-line notes)
- Android app architecture guide, layers and dependency injection: https://developer.android.com/topic/architecture - UI/data layers, optional domain layer, one-way data flow; classes declare what they need and something else provides it (constructor injection).
- Guide to app architecture, DI section: https://developer.android.com/training/dependency-injection - why manual DI or a container beats hard-coded or static lookups for testing.
- Kotlin library authors' guidelines, testability: https://kotlinlang.org/docs/api-guidelines-testability.html - avoid global variables and stateful top-level functions in a library API so consumers can test.
- Jetpack library API guidelines: https://android.googlesource.com/platform/frameworks/support/+/refs/heads/sparse-8718359-L54500000955100181/docs/api_guidelines.md - public resources and classes are API surface; hiding APIs with annotations is a sign the surface is badly shaped.
- Android Azure SDK design guidelines: https://weshaggard.github.io/azure-sdk/android_design.html - minimal public API; implementation models in an implementation package; return interfaces.
- Mobile SDK development guidelines: https://anil-gudigar.medium.com/mobile-sdk-development-guidelines-eccb276d4df4 - keep everything private unless needed; hide classes that are public only for technical reasons.
- Modern guide to Android SDK architecture and API design: https://proandroiddev.com/the-modern-guide-to-android-sdk-development-architecture-api-design-part-1-of-3-dfa8db19d55b - design the public API first; explicit init entry point.
- Android library modularization (hiding internals with `internal`, packages, R8): https://jeroenmols.com/blog/2020/11/04/library-modularization/ - what each option really hides.
- Detekt complexity rules: https://detekt.dev/docs/rules/complexity - `CyclomaticComplexMethod` default 15, `LargeClass` 600 lines, `LongMethod` about 60 lines (the search could not confirm 60 from the official page), `TooManyFunctions` thresholds vary by version; check the version in `config/detekt`.
- Kotlin forum, singletons and shared mutable state: https://discuss.kotlinlang.org/t/singleton-for-storing-lots-of-variables/12949 - vars in an `object` are almost always a poor choice, worse with concurrency.
- Kotlin code smell, singletons: https://dev.to/yonatankarp/kotlin-code-smell-23-singletons-2j4o - hidden dependencies and shared state across tests.
- Adopt Kotlin for large teams (small chunks, coexist with Java): https://developer.android.com/kotlin/adopt-for-large-teams - migrate in small pieces and test often; supports "port first, refactor later".
- Kotlin enterprise playbook (strangler fig, module by module): https://kotlinlang.org/lp/enterprise-playbook/ - modernise in place, new code in the new language, no big rewrite.
- SOLID in practice (project view): the rules that pay off here are single responsibility for the god classes, dependency inversion for the feature-to-plumbing edges (depend on an interface in the lower package), and interface segregation for the add-on boundary (a small stable surface for pushtemplates/hms/geofence).

## L. Finding templates (copy and fill)
- New feature -> plumbing back edge: "`db` now imports `inbox.X` (db -> inbox, 5 imports before, 6 now). A low-level package must not know a feature. Move `X` to `db` or pass an interface."
- God class: "`InAppController.kt` 1,152 -> 1,677 lines in this PR; the new `Y` handling is a separate concept. Put it in `inapp/Y.kt` built in `CleverTapFactory` and call it with one line."
- Static state: "`object Z` keeps `var cache`; with two accounts both write it (`F-SHARED-COLLECTION` risk). Make it a field of the per-account manager."
