# SDK conventions mined from the code (empirical)

Measured on 2026-12-02 on the `release/core_9.0.0` clone and re-counted on the `develop` tree on 2026-12-03 (all modules, `src/main` unless noted). Numbers are counts of files or declarations found with grep patterns, not a parser, so treat them as +/- a few. Sections 2, 4, 5 (type, package and method-name shares) and the history-based numbers ("trend", section 15) were not re-counted.
Re-run the counts before you quote one in a finding if the PR is old. "New code should" is the rule this phase enforces. Legacy that differs is NOT a finding (see `false-positives.md`).
Trend = files first added in the last 150 non-merge commits (since 2026-03-31) that still exist.

## 0. Tools that exist, and what they enforce
| Tool | Setting | Reality |
|---|---|---|
| detekt `config/detekt/detekt.yml` | `maxLineLength 120`, `ClassNaming [A-Z][a-zA-Z0-9]*`, `FunctionNaming [a-z][a-zA-Z0-9]*`, `TopLevelPropertyNaming` const `[A-Z][_A-Z0-9]*`, `PackageNaming [a-z]+(\.[a-z][A-Za-z0-9]*)*`, `EnumNaming [A-Z][_a-zA-Z0-9]*`, `MatchingDeclarationName`, `WildcardImport` (not in tests), `MagicNumber`, `LongMethod 60`, `TooManyFunctions 11` | `ignoreFailures = true` in `gradle-scripts/detekt.gradle`: nothing blocks a merge. `UndocumentedPublicClass/Function` are OFF. |
| checkstyle `config/checkstyle/checkstyle.xml` (Java, v7.8.1) | `AvoidStarImport`, `UnusedImports`, `OneTopLevelClass`, `OuterTypeFilename`, `FinalParameters`, `MemberName [a-z][A-Za-z0-9]*$` for private fields (so no `m` prefix by the rule, but see 6), `JavadocMethod` public | task `Checkstyle` has `ignoreFailures true`. No line-length rule. |
| `.editorconfig`, ktlint, ktfmt, spotless, `.idea/` code style, license-header plugin | NONE on `develop` today | Formatting is by habit (Android Studio default). Do not ask for a tool that is not there. After the Kotlin migration (not merged) the branch has `ktfmt` (`ktfmtCheck`, kotlinlang style, 120 columns, optional pre-commit hook), still no `.editorconfig`: see Phase 22. |
| Lint (`gradle-scripts/commons.gradle`) | `abortOnError false`, `warningsAsErrors = false`, no `resourcePrefix` | Nothing enforces resource prefixes. |
| PR template | only `ISSUE_TEMPLATE/` (bug, feature) | no PR template, no CONTRIBUTING file |

## 1. Kotlin vs Java, and the policy for new code
| Module | main Kotlin / Java | tests Kotlin / Java |
|---|---|---|
| `clevertap-core` | 346 / 168 (67% Kotlin) | 269 / 2 |
| `clevertap-pushtemplates` | 75 / 6 (93%) | 22 / 0 |
| `clevertap-geofence` | 0 / 28 | 21 / 0 |
| `clevertap-hms` | 0 / 8 | 6 / 0 |
| `test_shared` | 5 / 0 | - |
- ALL Kotlin sits under `src/main/java` (459 `.kt`) and `src/test/java` (318); 0 under `src/main/kotlin`/`src/test/kotlin`. Only 4 files in `src/androidTest/kotlin`.
- Trend: 109 new Kotlin vs 3 new Java files in `src/main` (97% Kotlin); tests 86 Kotlin vs 1 Java. The 3 Java ones are public callback or Java-facing types (`FetchInboxCallback.java`, `PushType.java`, `CTWorkManagerAccessor.java`).
- Packages that are still Java-only: `interfaces`, `gif`, `variables`, `product_config`, `featureFlags`, `displayunits/model`. Java→Kotlin migration (SDK-5701) is in progress: 187 renames to `.kt` in the last 200 commits.
- **New code should:** be Kotlin. A new Java file needs a reason in the PR (public Java-facing API shape). Never add Java to a package that is already Kotlin-only.

## 2. Type names
- 718 top-level types: 542 class, 113 interface, 57 object, 41+6 enum, 2 typealias. 0 names break PascalCase.
- Suffix (share of all types): none 41%, Handler 5%, Listener 5%, Data 5%, Manager 4%, Result 3%, Fragment 3%, Factory 3%, Validator 2%, Provider 2%, Impl 2%, Adapter 2%, Store 2%, Utils 11 vs Util 3, Repo 8 vs Repository 5, Helper 4.
- Prefix: `CT*` 103 and `CleverTap*` 11 (mostly public API and Android components, in `clevertap-core`); `Pt*`/`PT*` only 5 types in pushtemplates (`PTConstants`, `PTLog`, `PTHttpBitmapLoader` ...). 106 of 111 push-template types have NO prefix.
- Trend: of 117 new Kotlin types only 5 (4%) use `CT`/`CleverTap`; 0 new `Pt*`.
- Interfaces: `I` prefix about 16 of 123 (nested ones included) (`ILogger`, `ICryptHandler`, `IFcmMessageHandler` ...), one new in the last 150 commits (`ICleverTapLiveUpdateNotificationFactory`). Listener/Callback suffix 44.
- Interface + implementation: `Foo` + `FooImpl` (DAO pairs: `EventDAO` + `EventDAOImpl`, 8 pairs) is the DAO convention; 14 `*Impl` classes in total.
- **New code should:** no `CT`/`Pt` prefix for internal types (prefix only for public API that sits next to other `CT*` API); `Manager`/`Handler`/`Provider`/`Store`/`Factory`/`Validator`/`Parser` as the role word; interface name without `I` (use `Foo` + `FooImpl` or `DefaultFoo`); callbacks end in `Listener` or `Callback`.

## 3. File names vs class names (Kotlin)
- 369 of 369 Kotlin files with ONE top-level type are named exactly like it (100%).
- 42 files have 2+ top-level types; 38 (90%) of them contain a type named like the file (the main type plus its small helper types, e.g. `CryptHandler.kt` has `ICryptHandler` + `CryptHandler`; `CTInAppAction.kt` has `CTInAppAction` + `InAppActionType`).
- 10 files have only functions/properties: extension files are `CTXtensions.kt` (core, has `@file:JvmName`), `PTXtensions.kt`, `CryptExtensions.kt`, `CustomTemplatesExt.kt`, `Extensions.kt` (x2) and `*Utils.kt` (`ColorUtils.kt`, `JsonUtils.kt`, `ArrayMergeUtils.kt`).
- Java: `OuterTypeFilename` (checkstyle) and the compiler enforce file == class.
- **New code should:** name the file after the main type; one main type per file, small closely related helper types may share it; for functions/properties use a plural noun or `*Ext`/`*Utils` name, not a class-like name.

## 4. Packages
- Root `com.clevertap.android.sdk` (core), `...pushtemplates`, `...geofence`, `...hms`. Core sub-packages by feature: `inapp` (30 files + `fragment`, `evaluation`, `customtemplates`, `images`, `pipsdk`...), `inbox`, `response`, `pushnotification`, `network`, `db` + `db/dao`, `utils`, `validation`, `variables`, `login`, `task`, `cryption`, `bitmap`.
- Pushtemplates: `content` 24, `styles` 17, `validators` 12, `checkers` 8, `media` 5, `handlers` 2.
- Names are lowercase except 2 legacy: `product_config` (underscore, 13 declarations) and `featureFlags` (camelCase, 6). Internal helpers sit in an `internal` sub-package only inside `inapp/pipsdk/internal` (the rest uses Kotlin `internal` or `@RestrictTo`).
- Dedicated DAO files moved to `db/dao` recently (`DisplayedInAppDAO`), so new DAOs go there.
- **New code should:** lowercase package, one word per segment, in the feature package that already exists; no new underscore/camelCase packages.

## 5. Method and property names
- 4,108 methods. First word: `get` 15.7%, `on` 8.0%, `set` 7.3%, `is` 3.6%, `create` 3.1%, `add` 2.5%, `remove` 2.5%, `read` 1.8%, `handle` 1.6%, `fetch` 1.5%, `to` 1.2%, `write`, `update`, `process`, `clear`, `save`, `run`, `has`, `init` (0.7%), `load`, `from`, `store`, `parse`, `validate`, `build`, `check`, `delete`. 26.7% start with another verb.
- All lowerCamelCase, except 16 methods with a leading underscore (`_pushEvent`, `_getDeviceID`, ... in `CleverTapAPI`/`AnalyticsManager`, plus one new `_processInboxMessages` in `InboxV2Response.kt`). Legacy public-internal bridge pattern; do not copy it.
- `on*` = callback (328). `handle*` = process an incoming thing. `init*` = one-time setup. `create*` = factory-like. `build*` = builder step.
- Boolean Kotlin properties: 61 of 97 use `is/has/are/should/can/was`; the rest are config flags (`saveBytes`, `showCloseButton`). Java getters `get*`/`is*`: 783.
- **New code should:** verb + noun method names; `is/has/should/can` for booleans; `on<Event>` for callbacks; no leading underscore.

## 6. Field names
- Java: 12 of 702 private/protected instance fields start with `m` (8 of 210 Java files: `DeviceInfo`, `LocationManager`, `CTNotificationIntentService`, FCM/HMS handlers). 0 use `s` or trailing underscore. Dominant: plain lowerCamelCase (98%).
- Kotlin: 1 of 888 private properties uses `m` (`mNetworkHeadersListeners`). 9 private `_name` backing properties in 4 files (`CTInAppNotification.kt`, `NetworkMonitor.kt`, `VideoRenderer.kt`, `PIPVideoPlayerWrapper.kt`), always paired with a public read-only property (matches the Kotlin and Android style guides).
- **New code should:** no `m`/`s` prefix; `_x` only as a real backing property of a public `x`.

## 7. Constants
- Kotlin `const val`: 330 of 330 are `UPPER_SNAKE` (100%). Java `static final` constants: 323 of 330 (98%); the 7 others are not constants (loggers, locks, maps).
- Where they live: `Constants.java` (core), `PTConstants.java`, `PushConstants.java`, `LoginConstants.java`, `CTProductConfigConstants.java`, `CTFeatureFlagConstants.java`, `CTGeofenceConstants.java`, `HmsConstants.java`. In Kotlin: 102 of 421 files have a `companion object`; 54 file-level `private const val` lines; `private const val TAG` in 10 Kotlin and 12 Java files.
- Enum entries: 211 of 250 (84%) `UPPER_SNAKE`; exceptions are mapped to wire names (`CTInAppType.CTInAppTypeCover`, `LimitAdapter` `Ever`/`Session`/`Seconds`).
- **New code should:** `UPPER_SNAKE` for `const val` and constants; a key shared across classes goes in the module's `Constants` class, a key private to one class goes in its `companion object` or a file-level `private const val`; enum entries `UPPER_SNAKE` unless they are mapped to a server string.

## 8. Annotations
| Annotation | Kotlin | Java | Note |
|---|---|---|---|
| `@NonNull` / `@Nullable` | 0 | 232 / 120 | all `androidx.annotation` (70 files); 0 `android.support`. Kotlin uses `?`. |
| `@RestrictTo` | 33 | 71 | scopes: `LIBRARY` 44, `LIBRARY_GROUP` 17 (+ some static imports) |
| `@WorkerThread` | 235 | 83 | the main threading annotation |
| `@MainThread` | 9 | 3 | `@AnyThread` 20 (Java), `@UiThread` 0 |
| `@VisibleForTesting` | 40 | 8 | |
| `@JvmStatic` | 98 | - | on companion/object functions called from Java |
| `@JvmOverloads` / `@JvmField` | 12 / 10 | - | `@JvmName` 0; `@file:JvmName` 1 (`CTXtensions.kt`) |
| `@Deprecated` | 8 | 93 | no `ReplaceWith` anywhere (0); Java uses Javadoc `@deprecated` + `{@link}` |
| `@Synchronized` / `@Volatile` | 58 / 27 | - | |
| `@SuppressLint` | 30 | 27 | `@Suppress` 19 Kotlin, `@SuppressWarnings` 255 Java |
| `@Override` | - | 389 | always present in Java |
- **New code should:** Kotlin: `?` types (no `@Nullable`), `@WorkerThread` on any function that does disk/DB/network, `@RestrictTo(LIBRARY)` or `internal` for non-API code that must be `public` for another module, `@JvmStatic` on a companion function that Java or a hybrid calls, `@Deprecated` with a message naming the replacement.

## 9. Visibility and public API
- Public API entry is `CleverTapAPI.java` (4,038 lines, Java). Other public API: `CleverTapInstanceConfig`, listener interfaces, `CTInboxStyleConfig`, `Constants`, `variables/*` (Java).
- Java top-level types in core: 143 `public`, 24 package-private.
- Kotlin top-level types in core (column-0 declarations, approximate): 172 default (public), 225 `internal` (57%). New Kotlin files (last 150 commits): 97 `internal` vs 47 public (67% `internal`). 278 of 421 Kotlin files already use an `internal` declaration. Explicit `public` keyword: 0.
- On `develop` today: no explicit-API mode, no API dump (no `apiCheck`), no `-Werror`. After the Kotlin migration (not merged): `explicitApi()`, `<module>/api/*.api` and `apiCheck`, and every `internal` also `@RestrictTo(LIBRARY_GROUP)`; see `sdk-pr-review/references/kotlin-migration.md`.
- **New code should:** `internal` by default for new Kotlin classes and functions; public only for real API, and then say so in the PR and the changelog; use the class name `CT*` for public API only.

## 10. Logging
- SDK logger instance: `logger.verbose(accountId, "message")` (kt 545, java 77) and `config.getLogger().verbose/info/debug(...)` (java 277). Static `Logger.d(tag, msg)` / `Logger.i` / `Logger.v` (java 339, kt 117) with `Constants.CLEVERTAP_LOG_TAG`.
- Tag convention: first arg is the account id, or `accountId + ":sub_tag"` (`config.accountId + ":async_deviceID"`). Message: a plain sentence, no trailing period needed, error as the last (`Throwable`) argument.
- Raw `android.util.Log`: 56 calls, all inside the loggers themselves (`Logger.java`, `PTLog.java`) or old code (`GifHeaderParser`, `GifImageView`, `DefaultXmlParser`, `CTDisplayUnitType`, `CleverTapResponse`) and one in `UrlConnectionHttpClient.kt`. Push templates use `PTLog.debug/info/verbose(msg)`; geofence uses `CTGeofenceAPI.getLogger().debug(GEOFENCE_LOG_TAG, ...)`; HMS uses `Logger.d(LOG_TAG, ...)`. Timber 0; `println`/`System.out` 1.
- New Kotlin files (last 150 commits): 25 use the SDK logger, 1 uses `Log.`.
- **New code should:** use the module's logger (`logger.verbose(config.accountId, "...")`, `PTLog.*` in pushtemplates, the geofence/HMS logger in those modules); never `Log.*`, `println`, `printStackTrace`; no PII in the message (Phase 18).

## 11. Resources
- Prefix is used for drawables (38 of 38 `ct_`/`pt_`), anim (6 of 6), raw, and strings (34 of 45); NOT for layouts (core: 44 of 46 unprefixed, named by feature `inapp_cover`, `inbox_*`, `tab_inapp_*`; pushtemplates: 37 of 38 unprefixed, `content_view_small_*`, `cv_*`, `vertical_image_*`), dimens (137 of 153 unprefixed), colors (pushtemplates 22 unprefixed camelCase), styles (`CTInboxActivityTheme`, `CtVideoControls`, `PushTitle`), view ids (387 of 393 unprefixed).
- IDs are mostly snake_case (322 of 393 core) with 64 camelCase (`backgroundImage`, `gifImage`). `values` keys in pushtemplates colors/attrs are camelCase (`titleColor`, `aspectRatioWidth`). Booleans `ctIsTablet`. Configuration folders are standard (`layout-land`, `layout-sw600dp`, `values-night`, `layout-v31`).
- No `resourcePrefix` is configured, so a host app can collide with an unprefixed name from the SDK.
- **New code should:** `ct_`/`pt_` prefix for new drawables, strings, anims, raw files; layouts and ids follow the feature naming of the folder (`inapp_*`, `inbox_*`, `pt` layouts by template name) in snake_case; a new public-facing resource (one a host app might override) must be prefixed.

## 12. Tests
- 318 Kotlin test files; `*Test.kt` 287 (100% of the named test classes; 0 `*Tests.kt`); 33 helpers named `Test*`/`Mock*`/`Fake*`/`*Fixtures`/`*TestData`.
- Method names (5,000 `@Test`): backtick sentence 77% overall (3,744 of 4,894 re-counted); in files added in the last 150 commits 95% (894 of 939); older files 72%. Camel/`test_...` 23% overall; 1,033 of the 1,127 non-backtick names start with `test`. Given/when/then prefix: 0 uses. Common form: `` `subject verb expectation` `` or `` `method should do X when Y` `` ("should" 972, "when" 1,062 of 3,834).
- Package mirrors the class under test: 239 of 251 (95%); 12 exceptions (e.g. `StoreProviderTest`, `ConstantsTest`).
- Runner/libs: Robolectric 126 files, `@RunWith(AndroidJUnit4)` 4, JUnit4 `org.junit.Test` 237, `kotlin.test` 131, MockK 187 files, Mockito 0, JUnit5 0, Truth/AssertJ 0. `BaseTestCase` (from `test_shared`) 127 files.
- Helpers: `test_shared/src/main/java/com/clevertap/android/shared/test/` (`BaseTestCase`, `AndroidTest`, `TestApplication`, `Constant`); module-local fakes under `src/test/.../` (`MockCTExecutors`, `TestClock`, `MockHttpClient`, `InAppFixtures`).
- **New code should:** `FooTest.kt` next to a mirrored package; backtick sentence names; MockK + `kotlin.test`/JUnit4; `BaseTestCase` for Robolectric tests; reuse a fake before writing a new one.

## 13. Imports, line length, formatting
- Wildcard imports: main Kotlin 5 lines in 4 files, Java 0 (checkstyle `AvoidStarImport`). Tests: 95 of 318 Kotlin files (detekt excludes tests).
- Import order (Kotlin): 293 of 329 files (89%) follow the Android Studio default (all ASCII sorted, `java`/`javax`/`kotlin` last, aliases last); Java imports are sorted in 82 of 159 files only.
- Line length: Kotlin 99.56% of lines are 120 chars or less (3.2% over 100); Java 99.3% (4.5% over 100). 93 of 426 Kotlin files have a line over 120. detekt says 120. Google style says 100 (not used here).
- Indentation 4 spaces, 0 tabs. Trailing commas: 182 multi-line lists with, 1,475 without (11%). Files without a final newline: 167 of 426 Kotlin (not enforced).
- **New code should:** no wildcard imports in `src/main`; Android Studio default import order; keep lines at 120 or less; follow the trailing-comma habit of the surrounding file.

## 14. Comments, KDoc, license headers, TODO
- KDoc blocks: 1,190 Kotlin, 853 Java. Top-level Kotlin types with a doc comment 108 of 200 (54%); public Java types 87 of 172 (51%). `UndocumentedPublicClass` is off in detekt.
- License header: 4 of about 640 main files; 0 Kotlin. Do not add one. `@author`: 7.
- TODO: 2 in the whole code (`//TODO: ...`, `// TODO This method ...`), no ticket id, no owner.
- **New code should:** KDoc (one summary sentence) on every new public API type/function and on any non-obvious internal class; `// TODO(SDK-1234): ...` is not the habit here, but a TODO without a ticket is a MINOR note at most.

## 15. Commits, branches, PR titles
- Last 100 non-merge subjects: 43% `type(SDK-1234): text` (types `fix` 22, `feat` 7, `task` 5, `docs` 3, `chore` 2, `revert` 2, `refactor` 1, `test` 1), 3% `SDK-1234: text`, 50% free sentence (often follow-up commits inside a PR), 4% auto merge/revert. 38% end with `(#PR)` (squash merge). 44% mention an `SDK-` id. Average length 71 characters, one line, no attribution trailer.
- Last 1,000 subjects: 34% `type(scope): ...`, 70% mention an `SDK-` id.
- Branches (merge commits, last 400): `task/` 95, `fix/` 24, `chore/` 21, `feat/` 15, `docs/` 12, `bug/` 11, `release/core_x.y.z`. Form `task/SDK-6301/short-slug` or `fix/SDK-6301-short-slug`.
- PR title: same as the squash subject, `type(SDK-1234): sentence in plain words (#PR)`.
- **New code should:** one-line subject `type(SDK-1234): what changed` (recommended in `AGENTS.md`, not enforced); the PR title carries the ticket.


## Cross-phase note (resources)
Resource-name CLASH risk with the host app is owned by Phase 8 (generic names without an SDK or feature prefix = MEDIUM). This phase only checks that new names follow the dominant pattern (`ct_`/`pt_` for drawables, strings; feature prefixes `inapp_`/`inbox_`/`tab_` for layouts). Do not report the same name in both phases.
