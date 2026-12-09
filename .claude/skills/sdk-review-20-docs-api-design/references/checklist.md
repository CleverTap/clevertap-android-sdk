# Phase 20 checklist: documentation and public API design

Evidence was mined on the SDK source of `release/core_9.0.0` (2026-12-02) and re-counted on the `develop` tree on 2026-12-03 (grep patterns, so +/- a few). The listener-interface numbers were not re-counted. Re-check before quoting. `CleverTapAPI.java` = the main public class.

## Mined state (baseline for judging a new change)
| Fact | Count today |
|---|---|
| Public methods in `CleverTapAPI.java` | 202; 175 have a doc comment (87%), 27 do not |
| Public methods in `CleverTapInstanceConfig.java` | 43; only 1 has a doc comment (2%) |
| Public top-level listener/callback interfaces checked (core) | 21; 13 documented, 8 not |
| `@since` tags in all four modules `src/main` | 1 (`setDisplayUnitCache`, `@since 8.3.0`) |
| Thread annotations (`@WorkerThread`/`@MainThread`/`@AnyThread`/`@UiThread`) in `src/main` | 350; 12 in `CleverTapAPI.java` |
| Prose thread notes in `CleverTapAPI.java` ("main thread", "background thread", ...) | 21 lines |
| `@Deprecated` in `src/main` | 101 (93 Java, 8 Kotlin); 14 in `CleverTapAPI.java` |
| `ReplaceWith` | 0 |
| Javadoc `@deprecated` tag | 17 across the modules; 7 in `CleverTapAPI.java` |
| `@RestrictTo` | 104 |
| `@JvmStatic` / `@JvmOverloads` in Kotlin `src/main` | 98 / 12 |
| Core source files | 346 Kotlin, 168 Java |
| `@Nullable` / `@NonNull` in `CleverTapAPI.java` | 15 / 18 (most of 202 methods have no nullability annotation) |
| `set...Listener` / `setCT...Listener` in `CleverTapAPI` (replace one listener) | about 14 (non-deprecated) |
| `add`/`register`/subscribe style (many listeners) | `addNotificationRenderedListener`, `registerPushPermissionNotificationResponseListener`, `addVariablesChangedCallback`, `addOneTimeVariablesChangedCallback`, `getCleverTapID(listener)` |
| Public API taking `Map<String, Object>` | `pushEvent`, `pushProfile`, `onUserLogin` (x2), `pushChargedEvent(HashMap<String,Object>, ...)`, `variants()` |
| Docs code blocks | `docs/EXAMPLES.md` 140 fences (70 snippets), `Variables.md` 60, `InAppFrequencyCapsAndServing.md` 36 |

Example run of `scripts/docs_scan.sh origin/develop~40 origin/develop` (2026-12-03): 26 new public declarations without a doc comment (several are `@RestrictTo`/internal-by-use or interface members: open each), 0 new `@Deprecated` without replacement, 4 `Object`/`Any` additions (2 are anonymous Glide listener overrides = false positives), 6 doc calls not found in source (2 `getCountOfEvents`/`getFirstTs` are Kotlin property getters = false positives; `setPushPermissionResponseListener` is the real wrong call in issue 1 below, counted in `docs/` and `templates/`). Counts change with the range.

### Known issues found in the current state (PRE-EXISTING unless a PR touches them)
1. **Wrong sample (does not compile):** `docs/EXAMPLES.md` and `templates/EXAMPLES.md` (two snippets, around "Push Permission Response Callback") call `cleverTapDefaultInstance.ct.setPushPermissionResponseListener(this)`. There is no `ct` field and no such method; the real API is `registerPushPermissionNotificationResponseListener(PushPermissionResponseListener)` and `unregister...`. The same snippets also put `private CleverTapAPI x = ...` inside `onCreate`, which is not legal Java. MEDIUM if a PR touches it, otherwise PRE-EXISTING.
2. **Misleading name:** `CleverTapAPI.getCleverTapID(OnInitCleverTapIDListener)` is named `get` but subscribes and keeps calling the listener on every ID change until `removeCleverTapIDListener`. The Javadoc is good ("Subscribe to receive ..."); the name is the trap. PRE-EXISTING; do not copy this style for new methods.
3. **Config is mostly undocumented:** 42 of 43 public `CleverTapInstanceConfig` methods have no Javadoc (`setProxyDomain`, `setEncryptionLevel`, `setIdentityKeys`, `setDisableAppLaunchedEvent`, `useGoogleAdId`, `setBackgroundSync`, ...). A PR that adds a new config option must document it, even if the old ones are not.
4. **Silent null on bad input:** `CleverTapInstanceConfig.createInstance(...)` is annotated `@NonNull` for `accountId`/`accountToken` but returns `null` after `Logger.i("CleverTap accountId and accountToken cannot be null")`. `getDefaultInstance` logs at info level when the manifest keys are missing. The log tells what is missing but not what to do. Config creation later feeds `instanceWithConfig`, which can then return `null`.
5. **Asymmetric config getters/setters:** `setEncryptionLevel(EncryptionLevel)` but `getEncryptionLevel()` returns `int`; `getPushTypes()` returns a mutable `ArrayList<PushType>`; `CleverTapAPI.getInstances()`/`setInstances(HashMap)` are public static (`setInstances` replaces the global instance store from outside).
6. **Javadoc sample in Java uses Kotlin property syntax:** `getUserEventLog` Javadoc shows `log.firstTs`; Java needs `log.getFirstTs()`. MINOR.
7. **Deprecation with no replacement:** `featureFlag()` and `productConfig()` say "deprecated since v5.0.0 and will be removed" with no replacement or `{@link}`. `pushSignedCallEvent`, `setCTFeatureFlagsListener`, `setCTProductConfigListener`, `fcmTokenRefresh` carry bare `@Deprecated` with no `@deprecated` text. Good pattern to copy: `getCount`, `getDetails`, ... use `@Deprecated(since = "7.1.0")` plus `@deprecated since v7.1.0. Use {@link #getUserEventLogCount(String)} instead`.
8. **Docs sample that teaches the wrong thing:** `docs/EXAMPLES.md` encryption Kotlin sample calls `setEncryptionLevel(MEDIUM)` and then `setEncryptionLevel(FULL_DATA)` in one block: the second call wins; the sample reads as if both apply. MINOR.
9. **Nullable return not shown in README:** README initialization shows `CleverTapAPI.getDefaultInstance(getApplicationContext())` and uses the result with no null check, while `EXAMPLES.md` null-checks it. `getDefaultInstance` can return `null`. MINOR.

## A. In-code documentation
- [ ] Every new public method/class/interface/enum value/constant has a doc comment with a summary sentence. Missing on a non-obvious method = MEDIUM; on an obvious accessor = MINOR. Google Java style: the summary is a full sentence or fragment, not just `@return`. Sources below.
- [ ] Thread: says which thread it may be called on and which thread the callback comes on. Use the annotation (`@WorkerThread`, `@MainThread`, `@AnyThread`) or a sentence. Good example today: `getCleverTapID` ("listener is called on the main thread"), `getUserEventLog` ("involves a database query ... call from a background thread"). A method that touches DB/disk/network and says nothing = MEDIUM.
- [ ] Nullability: `@Nullable`/`@NonNull` on params and returns, plus a sentence for "null means ...". Kotlin types count. A new method returning `null` on failure with no note = MEDIUM.
- [ ] Units and ranges: ms vs seconds, dp vs px, bytes, valid range (`timeout must be in range of 1 - 20000 millis` is the good pattern in `getNotificationBitmapWithTimeout`).
- [ ] Error behaviour: what happens on bad input (silent no-op, log, callback error, exception). Hybrid wrappers need this to map errors.
- [ ] `@since X.Y.Z` on a new public member in a minor release. Only 1 exists today, so absence is MINOR and never a reason to block; do ask for it on a new public method (`setDisplayUnitCache` is the model).
- [ ] Deprecation: `@Deprecated` (Java also `since = "x.y.z"`), Javadoc `@deprecated Use {@link ...}`; Kotlin `@Deprecated("msg", ReplaceWith("..."))`; mention in changelog; minor or major only. Removal only after one release with the deprecation (SemVer; Kotlin guide "deprecate, do not remove"). Missing replacement = MEDIUM.
- [ ] Javadoc samples use `<pre>{@code ...}</pre>` or `<code>`, call real methods with real arity, and Java samples use Java getter syntax.
- [ ] Listener interfaces: each callback method says when it fires, on which thread, and whether it may be called more than once. 8 of 21 core listener interfaces have no interface doc today.
- [ ] Javadoc that stays correct: when a PR changes behaviour (new thread, new null case, new default) the doc comment is updated in the same PR. A comment that contradicts the new code = MEDIUM.

## B. Public API design
Existing patterns (follow them unless there is a reason):
- **Entry points:** static `getDefaultInstance(context)` (nullable), `instanceWithConfig(context, config)`; config object `CleverTapInstanceConfig.createInstance(context, id, token[, region])` then setters. Mutable config with setters is the established style; a new option = a new setter plus a manifest key if the option can be set in the manifest.
- **Listeners:** two styles exist. `setXListener(l)` replaces the one listener (about 14 methods, matched by `getXListener()`), and `add/register/remove` for many listeners (variables callbacks, push permission, notification rendered). A new listener API should say clearly "replaces the previous one" or use add/remove with a matching remove. Mixed or unclear = MEDIUM. Prefer a `remove` partner for every `add`.
- **Async:** results by callback (`fetchInbox(FetchInboxCallback)`, `fetchInApps`, `fetchVariables`, `getCleverTapID(listener)`), sometimes `Future<?>` for fire-and-forget (`pushGeofenceEnteredEvent`), sometimes a blocking return that must be called off the main thread (`getUserEventLog`, `getUserEventLogCount`, `getNotificationBitmapWithTimeout`). A new API must say which of these it is. A blocking call with no `@WorkerThread` = MEDIUM.
- **Nullable vs empty:** mixed today (`getDefaultInstance` null, `getInstances` empty map, `getUserEventLog` null when never performed, `getCount` returns -1 when unknown). New collection returns should be empty, not null; new single values should be `@Nullable` with the meaning stated.
- **Loosely typed input:** events, profile and charged-event details are `Map<String, Object>`/`HashMap<String, Object>`. Do not add more `Object`/`Any` parameters; a typed class or builder lets the compiler help. Existing ones are PRE-EXISTING.
- **Java and Kotlin:** Kotlin members meant for Java need `@JvmStatic` on companion functions and `@JvmOverloads` on functions with default values (98 and 12 today). Kotlin `data class` in public API: any added field changes `copy`/`componentN`/constructor (Kotlin guide advises against). Kotlin `Result` as a public return type is awkward from Java; use a callback or a sealed type with a Java-friendly accessor. `sealed`/`enum` additions break exhaustive `when` in callers: say so in the changelog.
- **No leaks:** public signatures must not use Glide, Media3/ExoPlayer, WorkManager, Firebase or Huawei types. `import com.google.firebase.messaging.FirebaseMessaging` in `CleverTapAPI.java` is used inside a method body, not in a signature: fine. New `api` dependency = Phase 8 and the `public-api-check` skill.
- **Internal types:** `getCoreState()` is public but `@RestrictTo(LIBRARY)`; that is the accepted way to hide it. A new internal helper that must be `public` for cross-module use needs `@RestrictTo`. Missing `@RestrictTo` on a new internal-but-public class = MEDIUM (it becomes API forever).
- **Immutability and thread-safety:** returned collections should be copies or unmodifiable; config objects should say whether they may be changed after `instanceWithConfig`. A new shared mutable state must state its thread-safety.
- **Safe defaults:** new options default to off unless the product says otherwise. A changed default is a behaviour change: opt-in flag or changelog "Behavior Changes" with how to get the old behaviour. Risky behaviour (SSL pinning enforcement, background work, new permissions, new network call) needs an opt-in or opt-out switch.
- **Names that cannot change:** public method and parameter names (Kotlin named arguments), enum entries, constants, payload keys (`pt_*`, `wzrk_*`), manifest meta-data keys, intent actions, broadcast names. Check spelling, tense (`set` vs `enable`), boolean polarity (no `disableX(false)`), and that the name says what it does (`get...` must not subscribe). Wrong or ambiguous = MAJOR if it ships; QUESTION if still on a feature branch.
- **Additive only in minor:** new method/overload/optional param = OK; removing, renaming, tightening nullability, adding an abstract method to a public interface (breaks implementers), adding an enum/sealed entry = breaking or risky; see the `public-api-check` skill for the binary check. Interfaces: prefer a default method or a new interface over an extra abstract method.
- **Error style:** the SDK mostly never throws and logs instead (so a host app does not crash). Keep that. Do not add a new public method that throws unchecked exceptions on bad input without saying so in Javadoc; prefer a logged no-op or a callback with an error. Silent failure with no log = MEDIUM.
- **Hybrid wrappers:** a new public API usually needs a wrapper change (RN, Flutter, Cordova, Unity, .NET). Check the signature is easy to bridge (simple types, callbacks, no generics or Kotlin lambdas with receivers). The `hybrid-sdk-impact` skill owns the wrapper review; here only the shape.

## C. Project docs accuracy
- [ ] `templates/*.md` is the source; `docs/*.md` and root `README.md` are generated by the root `copyTemplates` task (`docs/` gets placeholders like `${ext.clevertap_android_sdk}` replaced; `README.md` comes from `templates/README.md`). Four `docs/` files exist only in `docs/` (`InAppFrequencyCapsAndServing.md`, `InAppNotificationsJavascriptInterface.md`, `NativeDisplayFrequencyCaps.md`, `NativeDisplayServing.md`); those are edited directly and are not overwritten. A change to a templated file made only in `docs/` is lost (Phase 9 reports the trap; this phase checks the text is right).
- [ ] Placeholder escaping: `templates/` uses `\$D_...` where `docs/` shows `$D_...` (Groovy `expand` eats the `$`). A new `$` in a template needs `\$`; otherwise the generated docs lose or break text. This is expected, not drift.
- [ ] Each new or changed code block: the class, method, arity, types and nullability match source (use `grep -n "name(" <file>`). Count mismatches. Java and Kotlin tabs both present when the page shows both.
- [ ] Version numbers in snippets come from placeholders in `templates/` (so they cannot rot). A hard-coded version in a template = MINOR.
- [ ] Removed or renamed API still shown in docs = MEDIUM. New API with no docs line = MINOR (Phase 9 item). A "Migrating from X" section with working before/after code for any breaking change (ExoPlayer to Media3 is the model).
- [ ] Changelog entry (`templates/CTCORECHANGELOG.md`): bold title, what changed, who is affected, what to do, and a migration link for breaking changes. Format and dates follow the last 5 entries (Phase 9). Keep a Changelog principles (written for humans, group by type, latest first) are the guide, not the format to copy.
- [ ] `sample/` shows every new user-facing API (the sample is what many integrators copy). Missing = MINOR; a sample that no longer compiles = MEDIUM (`./gradlew :sample:installLocalDebug` builds it).
- [ ] Links and anchors in markdown resolve (`EXAMPLES.md#migrating-from-exoplayer-to-androidx-media3`). Broken anchor = MINOR.

## D. Developer experience
- [ ] A new failure path logs through the SDK `Logger` with the account id, says what is wrong and what to do ("add X to AndroidManifest.xml"), at a level the integrator sees by default (`info` and above; `debug` is hidden at the default level). A hint hidden at `verbose` = MINOR.
- [ ] Misconfiguration is detected at init: missing manifest keys, mismatched module versions (for example push-templates needing a newer Core), a required optional dependency missing (Media3, Glide). Failure far from the cause (a crash later, `NoClassDefFoundError`) = MEDIUM; prefer a clear log at init.
- [ ] Error messages do not contain secrets or personal data (Phase 18) and do not tell the user something is fine when it is not.
- [ ] A new public exception or error code has a documented meaning and a stable name.
- [ ] Deprecated paths log once, not on every call.

## Sources (web; the Kotlin page was re-checked 2026-12-03, the other links were not re-opened)
- Library API guidelines (Jetpack, androidx): https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-master-release/docs/api_guidelines.md - every API must be documented, run API Lint, Kotlin-friendly extras go in separate artifacts, platform parity wins.
- Android platform API guidelines, docs chapter: https://android.googlesource.com/platform/developers/docs/+/refs/heads/main/api-guidelines/docs.md - Javadoc rules for `@param`/`@return` (short lowercase fragment) and what to document.
- Jetpack deprecation policy: https://android.googlesource.com/platform/frameworks/support/+/androidx-main/docs/api_guidelines/deprecation.md - deprecate with a replacement and documentation before removal.
- Jetpack API evolution: https://android.googlesource.com/platform/developers/docs/+/refs/heads/main/api-guidelines/evolution.md - what counts as a compatible change.
- Kotlin library authors, backward compatibility: https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html - binary, source and behavioural compatibility; deprecate instead of delete; avoid public data classes.
- Kotlin library authors, JVM guide: https://kotlinlang.org/docs/jvm-api-guidelines-backward-compatibility.html - `@JvmOverloads`, `@PublishedApi` counts as public.
- Kotlin library authors, readability: https://kotlinlang.org/docs/api-guidelines-readability.html - builder/DSL easier to evolve than long parameter lists.
- Kotlin API guidelines repo: https://github.com/Kotlin/api-guidelines - source of the pages above.
- Google Java Style Guide, section 7 Javadoc: https://google.github.io/styleguide/javaguide.html - summary fragment rule, no `@return`-only comments.
- Effective Java 3rd ed. (Bloch): items 15 (minimize accessibility), 17 (minimize mutability), 51 (design method signatures carefully); chapter overview https://www.oreilly.com/library/view/effective-java/9780134686097/ch4.xhtml - public names and signatures are forever.
- Firebase versioning and maintenance policy: https://firebase.google.com/policies/changes-to-firebase/versioning-and-maintenance - deprecated parts are removed only in major releases.
- Firebase Android Remote Config changelog: https://github.com/firebase/firebase-android-sdk/blob/main/firebase-config/CHANGELOG.md - model for deprecation lines that name the async replacement.
- Sentry JavaScript SDK v8 retrospective: https://sentry.engineering/blog/js-sdk-v8-retrospective - public API stable within a major; fewer breaking changes per major.
- Semantic Versioning 2.0.0: https://semver.org/ - document a deprecation and ship it in a minor before removal in a major.
- Keep a Changelog 1.1.0: https://keepachangelog.com/en/1.1.0/ - changelogs are for humans, grouped by type, newest first.
- Not searched (no usable result): Stripe and Segment SDK docs. Treat claims about them as unverified.
