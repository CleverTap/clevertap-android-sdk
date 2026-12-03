# Kotlin migration - what changes for a reviewer

Read this when `scripts/live_facts.sh` says `Kotlin migration merged: yes`, or when the PR touches `*/api/*.api`, `config/api-interop`, `config/detekt`, detekt baselines, `ktfmt`, `.githooks` or `explicitApi`.
Numbers here are a snapshot from the open PRs; `facts.md` wins.

## State: what is where (re-check with `live_facts.sh`)
| Item | develop today | Only on open PRs |
|---|---|---|
| Java-heavy core (168 Java files in `clevertap-core/src/main`), no `.api` files, no `explicitApi`, no ktfmt, detekt without baselines | yes | |
| The Kotlin migration (branch `feat/kotlin-migration`, base develop): Java to Kotlin, all gates below, consumer R8 rules | | yes, NOT merged |
| The collection-parameter change (base `feat/kotlin-migration`): `List`/`Map` parameters with hidden bridges | | yes, NOT merged |
| The migration review fixes (base `feat/kotlin-migration`): fixes from the Kotlin migration re-review (SDK-6447) | | yes, NOT merged |

Before the merge, every gate below is ABSENT on develop: write `ABSENT`, never "passed". After the merge, a missing gate is a finding. Detect, do not assume: `./gradlew tasks --all | grep -E 'apiCheck|apiInteropCheck|consumerLinkCheck|ktfmtCheck|detektRelease'`.

## The gates (all from the Kotlin migration)
| Task | What it guards | Fix when red |
|---|---|---|
| `./gradlew apiCheck` | public ABI of each module equals `<module>/api/<module>.api` (binary-compatibility-validator). `@RestrictTo` types and members are excluded (`nonPublicMarkers`). `sample`, `instantapp`, `test_shared` are ignored. | Intended change: `./gradlew apiDump`, commit the `.api` diff, review it (below). Unintended: fix the code. |
| `./gradlew apiInteropCheck` | Shape of the public API for Java and hybrid callers; reads the `.api` files, so run `apiDump` first. Fails on findings not in `config/api-interop/baseline.txt`. | Fix the code. `apiInteropBaseline` rewrites the baseline: only after review, and a PR that adds a baseline line for its own new code is a finding. |
| `./gradlew consumerLinkCheck` | Shipped artifacts built against older SDKs (list in `config/api-interop/consumers.txt`: Signed Call, push-templates, hms, geofence, Leanplum) still link against this build: missing class or member, static vs instance, access, final. Baseline `config/api-interop/consumer_link_baseline.txt` holds only findings that also failed on the Java SDK. | Restore the member (public, `@JvmStatic`, or a hidden bridge). Never add to the baseline for a new break. Needs Maven Central, or `-PconsumerJarsDir=<dir>` (`-PconsumerAllowMissing` skips absent files). |
| `./gradlew :<module>:detektRelease` | Type-resolved detekt. Plain `detekt` has no type resolution and skips rules. `ignoreFailures = false`: any finding not in `<module>/detekt-baseline-release.xml` fails. | Fix the finding. `detektBaselineRelease` regenerates the baseline: only to shrink it. |
| `config/detekt/baseline_ratchet.sh [base-ref]` | CI-only ratchet: a baseline with MORE `<ID>` entries than the base fails. Shrinking is fine. | Fix the new findings instead of baselining them. |
| `./gradlew ktfmtCheck` / `ktfmtFormat` | One formatter, kotlinlang style, 120 columns, all source sets. CI runs `ktfmtCheck`. | `ktfmtFormat`, commit. |
| `./gradlew installGitHooks` | Opt-in: sets `core.hooksPath=.githooks`; the pre-commit hook formats staged `.kt` files only. `--no-verify` skips it; CI still checks. | none |
| `explicitApi()` (`gradle-scripts/commons.gradle`) | A public declaration without visibility or return type is a compile error (tests exempt). | Write the visibility; do not turn the mode off. |

`apiInteropCheck` finding kinds (the PR must not add any):
- `DEFAULT_ARGS`: default arguments, Java sees only the full signature. Add `@JvmOverloads` or overloads.
- `COMPANION_NO_STATIC`: Java must call `X.Companion.f()`. Add `@JvmStatic`.
- `KOTLIN_TYPE`: `Pair`, `Triple`, `Result`, `Unit`, function types, `Duration`, unsigned types in a public signature.
- `OBJECT_INSTANCE`: public `object` member without static bridge (`X.INSTANCE.f()`).
- `MANGLED_NAME`: inline or value class parameter, not callable from Java.
- `INTERNAL_NO_RESTRICT`: Kotlin `internal` without `@RestrictTo` (see rules below).
Known baselined: the `copy` default-arg bridges of the public data classes `UserEventLog` and `CTInboxImageData` (2 lines). Changing the class kind would itself break the API.

## Visibility rules (buckets from `docs/KotlinMigrationPublicSurface.md`)
- A public API: `public`, ABI frozen. B/F accidental or leaked: `internal`. C platform-instantiated (manifest, reflection): `internal` is safe, FQN must stay.
- D cross-module internals and E wrapper-only types: `public` + `@RestrictTo(LIBRARY_GROUP)` (E: `LIBRARY_GROUP_PREFIX`). `@RestrictTo` is lint-only, so moving A to D/E is source- and binary-compatible.
- Kotlin `internal` is JVM-public. Every `internal` declaration must also carry `@RestrictTo(LIBRARY_GROUP)`: class/object/interface/function: `@RestrictTo`; `const val`: `@RestrictTo`; `val`/`var`: `@get:`/`@set:`; every `internal` constructor of a public class. `apiInteropCheck` enforces it.
- Final by default: new public classes and methods are final in Kotlin. An `open` public class is a decision (wrappers extend `Application`, Leanplum extends `CTFcmMessageHandler`); ask why.
- `internal` hides a type from Kotlin callers only. Moving a public Kotlin type to `internal` is a source break for Kotlin integrators: check the changelog.
- Check before narrowing anything: who calls it (wrappers, Signed Call, Segment, Rudder, Leanplum, native-ui-kit). The doc lists them per bucket.

## Source and binary compatibility
- Changing a public parameter type (for example `ArrayList` to `List`) is source-compatible but a binary break (new descriptor). Keep the old method as a hidden bridge: `@Deprecated("...", level = DeprecationLevel.HIDDEN)` with the exact old descriptor. It is `ACC_SYNTHETIC`, invisible to Java and Kotlin source, still linkable for apps compiled against 8.x. Also check: the bridge delegates, argument copies (the SDK reads many of them later on a worker thread), nullability kept where wrappers pass null. (the collection-parameter change does this for 9 methods.)
- `@JvmStatic` on companion members that were `static` in Java; `@JvmField`/`const` for constants; `@JvmOverloads` for default args; `@Throws` where Java declared a checked exception. Removing `@JvmStatic` is a binary break.
- Kotlin `object`/`Companion` adds `X.Companion`/`X.INSTANCE`; wrappers written in Java must still call `X.method()`.
- Wrappers and partners link by name: a changed owner class, descriptor, static-ness or access is `NoSuchMethodError`/`IncompatibleClassChangeError` at runtime, not at their compile time.

## When `.api` must be dumped and reviewed
- Any PR that changes a public or `@RestrictTo`-adjacent signature must include the `.api` diff (`apiDump`). A PR that changes public code but not the `.api` file is suspect (the dump is stale, or the change is not really public).
- `.api` diff is the quickest API diff for a reviewer: lines removed = breaks (check each against wrappers and the changelog); lines added = new API to name and document; `synthetic` lines = intentional bridges.
- Never accept an `apiDump` just to turn CI green. Each removed line needs a reason in the PR and a changelog line.

## Name mangling of `internal` members
- A Kotlin `internal` member compiles to `name$<module>_<variant>`, for example `isInitialized$clevertap_core_release`. Java callers, wrappers, reflection and released add-on modules calling the old name get `NoSuchMethodError`.
- Same trap for an `internal` property getter. Applies to class members; confirm any doubtful case with `javap -p` on the built class.
- Case in the migration review fixes (M1): `CTFeatureFlagsController.isInitialized()` became `internal`, but the Cordova plugin calls it. The fix makes it `public fun isInitialized()` again, like the product-config twin. Check each `internal` move against the wrapper matrix (skill 15) and `consumers.txt`.
- A wrapper or partner call to a member that is `internal` is a MAJOR unless `consumerLinkCheck` passes for it.

## Behaviour changes a port can hide
- Nullable returns where Java could return null (`getDefaultInstance`, `instanceWithConfig`, `createInstance`): Kotlin callers now see `?`. Not a binary change; a changelog item.
- Implicit Java NPE became `IllegalStateException`/`IllegalArgumentException` (`checkNotNull`, `requireNotNull`, `!!`). Any place the SDK threw before, check the catch: the SDK policy is broad `catch (Throwable)`, so a new throw outside a catch can crash the host.
- Kotlin stdlib is not Java: `roundToLong()` throws on NaN (`Math.round` returns 0); `isBlank()` is Unicode whitespace (Java `trim()` is chars <= U+0020); `String` params reject null at the boundary (`hasIdentity(null)` NPE dropped a whole login). the migration review fixes fixes these three (M2, m3, m1).
- Platform type to non-null parameter: a Java or wrapper caller passing null now gets an exception. Keep nullable where wrappers pass null.

## Consumer R8 rules (`*/consumer-rules.pro`)
- On the Kotlin migration: `@Variable` fields and `@JavascriptInterface` methods are kept automatically. Rules are narrow, no global options.
- A name read by reflection or string must be kept: the migration review fixes (P1) adds `-keep class ...AdvertisingIdClient$Info{*;}` because `DeviceInfo` reads `isLimitAdTrackingEnabled()` and `getId()` by name; without it minified apps never sent the ad id (already true in the Java code).
- `-keepattributes JavascriptInterface` is not a real attribute; `*Annotation*` already covers it (the migration review fixes m6).
- Verify only with a minified, shrunk sample build; otherwise say Not verified.

## Known latent bugs kept on purpose in the Kotlin migration (do not report as new; report if a PR makes them worse)
`LocalDataStore.EXECUTOR_THREAD_ID` not volatile; `ControllerManager._initializeInbox` reads `deviceID` three times; `synchronized(this)` inside anonymous Callables locks nothing; `LoginController` logs `cachedGUID` not `cacheGuid`; `ValidationResultStack.getPendingValidationResults` returns the live list; `CTInboxMessageContent.writeToParcel` NPE without "action"; `CTInboxMessage.getCarouselImagesData()` throws without media/alt text; unguarded `Color.parseColor` in inbox holders and `dots[0]`; pushtemplates `PendingIntentFactory` throws without a launch intent; `CTGeofenceSettings.hashCode()` identity-based; `CTInboxMessage.getTitle/getBody/getImageUrl/getActionUrl` always null on SDK-built messages; `SyncListener.profileDataUpdated` never called. Full list: `docs/KotlinMigrationPublicSurface.md`, section "Possible latent bugs".

## Review checklist after the merge
1. Run `apiCheck apiInteropCheck consumerLinkCheck detektRelease ktfmtCheck`; paste the one-line result of each, or `ABSENT`/`Not run`.
2. Public change in the diff means a `.api` diff in the PR; read every removed line.
3. New `internal` has `@RestrictTo(LIBRARY_GROUP)`; new public has explicit visibility, KDoc, `@JvmStatic`/`@JvmOverloads` where Java calls it.
4. No `internal` move of a member a wrapper or `consumers.txt` artifact calls (name mangling).
5. Changed public parameter or return type has a hidden bridge with the old descriptor and a test.
6. `baseline.txt`, `consumer_link_baseline.txt`, `detekt-baseline-release.xml`: no growth.
7. Port equivalence: Java stdlib semantics (round, trim, null) and the behaviour list above.
8. New reflection/by-name use has a consumer R8 rule.
9. Changelog (`templates/`, not only `docs/`) names Kotlin-visible changes: nullability, removed internals, moved constants.
