# Phase 15 checklist: hybrid wrapper SDKs

Ids in `[]` are catalog ids (`skills/sdk-review-0-regression-catalog`) or PR numbers. Wrappers: Flutter, React Native (RN), Cordova, .NET MAUI/Xamarin (Android binding), Unity. Every "wrapper calls X" statement is a map to confirm in the wrapper repo (see `wrapper-matrix.md`).

## A. Public API surface (the AAR diff)
Run `scripts/public_api_diff.sh <old.aar> <new.aar> --out <dir>` first. Then for every item:
- **Removed class / method / field / enum value.** Binary break for anything compiled against it. Java wrappers fail at compile time or at runtime with `NoSuchMethodError`/`NoClassDefFoundError`; Unity (reflection by string) and Cordova/RN plugins that call by name fail at runtime on first use. Needs a replacement and a changelog Breaking Changes line. Example in the real 8.6.0 -> 9.0.0 diff: `VideoLibraryIntegrated.EXOPLAYER` removed (documented in the 9.0.0 changelog).
- **Renamed / moved package.** Same as removal; add the old name as a deprecated bridge when wrappers are known to call it.
- **Made non-public** (Kotlin `internal`, package-private, `@RestrictTo`). Source-compatible for Java only if no one called it. Note that Kotlin `internal` stays `public` in bytecode, so `javap` and .NET binding generators still see it; a rename of such a class still changes the generated binding surface and can break a binding Metadata.xml that references it. Check `Metadata.xml`/`Transforms` references in the MAUI/Xamarin binding repo.
- **Return type changed**, even to a supertype (`HashMap` -> `Map`, `ArrayList` -> `List`): a binary break for callers compiled against the old descriptor, and a source break for callers that assign to the old type. Real example in the diff: `CoreMetaData.getAllCustomSdkVersions()` `HashMap<String,Integer>` -> `Map<String,Integer>`. `CleverTapAPI.getInstances()` still returns `HashMap` (no signature change), but its behaviour changed (copy, never null; 9.0.0 note). [CP-09, 1137 #2]
- **Parameter list changed / default args.** Kotlin default args need `@JvmOverloads` or the Java overload disappears; a new required parameter breaks every Java caller. Real example: `startPlaying(Context, String, boolean, boolean)` gained a `long` parameter on the internal inbox video handle.
- **New abstract method on a public interface / abstract class** or a new method on a public interface without `default`: breaks every implementer (wrappers implement `InAppNotificationListener`, `CTInboxListener`, `DisplayUnitListener`, `SyncListener`, `NotificationHandler`, `CTPushNotificationListener`, `InboxMessageListener`, `CTProductConfigListener`, `CTFeatureFlagsListener` and friends). Use a Java 8 `default` method (works on API 23 only if desugared; check how existing interfaces do it). [CP-07]
- **Added `final`/`sealed`/`synchronized`**: `final` on a method or class wrappers subclass or mock breaks them (`getCoreState()` became final, documented). `synchronized` is not a signature break.
- **Generic signature changes** (`List<? extends JSONObject>`): Java erasure hides it, Kotlin and bindings see it.
- **Nullability** (`@NonNull`/`@Nullable`, Kotlin `?`): Kotlin callers and bindings (MAUI generates `[NonNull]`/nullable reference types from annotations) break on a change. Dart/JS bridges do not see annotations but see null results: a method that now returns null or throws where it returned a value is a runtime break. Reverting nullability annotations on public callbacks was a decision in [CP-10].
- **Constructor visibility or new required args** on classes wrappers instantiate (`CleverTapInstanceConfig`, `CTInboxStyleConfig`, `CTLocalInApp.builder`, `DisplayUnit`).
- **Static `getInstance`-style lookups with side effects** (`getGlobalInstance` creating an instance): wrappers call them early. [1138 #3]
- **Companion / `@JvmStatic`:** a Kotlin `object` or `companion` accessed from Java as `Foo.Companion.bar()` vs `Foo.bar()`. Removing `@JvmStatic` breaks Java and reflection callers.
- **Enum changes:** removing a value breaks `valueOf` by name, and `when`/switch; adding a value can break exhaustive wrappers. Check `ordinal` use.
- **Constants moved** (`Constants.*`, `BuildConfig`): `BuildConfig.VERSION_NAME`/`VERSION_CODE`/`SDK_VERSION_STRING` change every release by design. Not a finding.
- **Anonymous/synthetic classes** (`Foo$onCreateView$1`, `$WhenMappings`) in the removed/added lists are compiler output. Ignore.

## B. Behaviour with the same signature
- Live view vs copy; never-null vs nullable; empty vs null; mutable vs immutable collection returned. A wrapper that mutates the returned map expecting live effect now has no effect. [CP-09]
- Side effects added or removed in a getter or lookup.
- Exceptions: a method that used to swallow and now throws (or the reverse) changes a bridge's error path. Bridges usually have no `try/catch` per call.
- Default values and defaults of config flags (`CleverTapInstanceConfig` setters: debug level, `useGoogleAdId`, encryption, `setNotificationButtons`).
- Idempotency of `register`, `setApplication`, `setNotificationHandler`, `setInAppNotificationButtonListener`: wrappers call them from `onCreate`, plugin attach and again at hot restart.

## C. Callback threading
- Which thread does each callback arrive on today? Wrappers bridge to Dart (Flutter: platform thread/main), JS (RN: native modules queue; Cordova: callbacks must be posted to the CordovaInterface thread pool or the webview thread), Unity (must be marshalled to the Unity main thread via `UnitySendMessage`), .NET (any thread, UI needs `RunOnUiThread`). A change from main to background (or the reverse) can crash or freeze them.
- Known issue class: framework UI calls (`startActivity`, `requestPermissions`, `FragmentManager.commit`) from a non-main thread, as RN does. [JR-1, F-OS-GATED-API]
- Callbacks invoked while the wrapper bridge is not ready (cold start, before JS bundle loaded): in-app/inbox/push-click listeners fire early. Wrappers queue them. A new earlier or later firing time changes that.
- Listener registration lifetime: a listener held by the SDK keeps the wrapper bridge alive (leak) or fires after the bridge died.
- Variables/Product Config callbacks: first-time call semantics. [JO-14]

## D. Payload shapes (JSON / Bundle / Map)
- Push payload `Bundle` keys (`wzrk_*`, `pt_*`, `nm`, `nt`, `wzrk_acts`) that wrappers forward to JS/Dart/C#. Added or renamed keys, type changes (Int vs String vs Long, e.g. `ti`), and values that stop being strings. [CR-03, #654]
- In-app / inbox / display unit JSON given to listeners (`CTInAppNotification.jsonDescription`, `CTInboxMessage.getData()`, `DisplayUnit.getJsonObject()`): keys wrappers read must stay. Enum objects in JSON instead of strings break `toString`/serialisers. [JO-8]
- Event/profile property values accepted from wrappers: nested `Map`/`List`, numbers (`Integer` vs `Long` vs `Double`: JS numbers arrive as `Double`), dates (`$D_<epoch>`), arrays. Local profile cache shape must match what the wrapper reads back (`getProperty`). [JD-6]
- Charged event items list, `Map<String,Object>` with `null` values.
- Dates and big numbers through Dart/JS bridges lose precision.
- Do not log or return PII differently per platform. Android vs iOS: same call, same result. (cross-platform divergence is MEDIUM)

## E. Manifest, meta-data and SDK version registration
- `com.clevertap.sdk.version.*` meta-data: Core's `ManifestInfo` reads the prefix `com.clevertap.sdk.version.` for module versions (push templates `PushTemplates`, HMS `HMS`, geofence `gfSDKVersion`), sent in the `af` header. A new module key, a renamed key or a different value type (string vs int) must not break a wrapper that registers its own version. [AD-04, 9.0.0 "Module Versions Reported"]
- Wrapper version registration: wrappers call `CleverTapAPI.setLibrary("<Name>")` and `setCustomSdkVersion("<Name>", <int>)` (also `CoreMetaData.setCustomSdkVersion`). `getAllCustomSdkVersions()` return type is `Map` now (see A). Check that the `af` header still includes them, and that they cannot overwrite core fields (`CTJsonConverter.RESERVED_AF_KEYS`). [AD-03, AD-04]
- Manifest merge: new `<uses-permission>`, `<uses-feature>`, components or `<queries>` land in every wrapper's host app and plugin manifest; wrappers (Cordova `plugin.xml`, Flutter plugin manifest, Unity `AndroidManifest` templates) may already declare the same entry with different attributes: merge conflict. Core adds `POST_NOTIFICATIONS`. The push-templates module deliberately does not add `POST_PROMOTED_NOTIFICATIONS`.
- `android:exported`, `taskAffinity`, `launchMode` on `InAppNotificationActivity`/`CTInboxActivity`: Unity's single-activity model and Flutter's `FlutterActivity` are sensitive to them. [JD-12, JO-1: in-app fragments need `android:id/content`]
- Manifest placeholders resolved at the module's build (`${ctPushTemplatesSdkVersionCode}`). A wrapper that re-publishes the module sources must define them.

## F. ProGuard / R8 consumer rules
- `consumer-rules.pro` (shipped as `proguard.txt` in the AAR) is applied to every wrapper's app. Diff it: `public_api_diff.sh --out` writes `proguard.diff`. Real example: the three `com.google.android.exoplayer2` keep rules were removed in 9.0.0 (intended).
- Wrappers rely on keep rules for reflection into the SDK and for their own classes called by the SDK (RN `CleverTapModule`, Flutter `CleverTapPlugin`, Unity player classes). Removing a broad keep (`-keep class com.clevertap.** {*;}`) breaks name-based calls (Unity `AndroidJavaObject` strings) in minified builds. [F-R8-REFLECTION, CP-04, CP-05]
- Parcelable `CREATOR` and enum names used in JSON round trips. [CR-04]
- Room `_Impl` keep rule (SDK-6284) must stay. [CP-03]

## G. Build tooling and host requirements
- compileSdk / targetSdk / minSdk / AGP / Gradle / Kotlin / Java target of the SDK vs what wrappers build with. The 9.0.0 changelog states host requirements are unchanged (compileSdk 35+, AGP 8.1.1+, minSdk 23, Kotlin 1.9+), while the SDK itself builds with AGP 9.1.1, Gradle 9.3.1, compileSdk 37 and Kotlin 2.2.x. Checks:
  - Kotlin metadata version: an SDK compiled with Kotlin 2.2 produces metadata a Kotlin 1.9 consumer can read only with the language/API pin (the repo pins language/api 2.0 for this reason). A bump of the pin breaks wrappers on Kotlin 1.9.x/2.0.x (Flutter and RN templates often pin old Kotlin). [F-VERSION-SKEW]
  - Java target (`sourceCompatibility`): raising to 17 forces wrapper Gradle changes; Cordova-android and some Unity Gradle templates use older JDKs.
  - `compileSdk` raise: wrapper hosts need an SDK platform installed; Unity/Cordova CI images may not have it. AGP raise: `aar-metadata.properties` (`minCompileSdk`, `minAgpVersion`) makes AARs unusable on older AGP: read `META-INF/com/android/build/gradle/aar-metadata.properties` in both AARs.
  - Gradle plugin/`api` vs `implementation`: an `api` dependency leaks into the wrapper's compile classpath; changing it to `implementation` removes transitive classes the wrapper used.
- Binding libraries (.NET): the binding project compiles the AAR with its own toolchain and needs a NuGet package for every `api`/runtime dependency. A new or changed dependency means a new NuGet (e.g. AndroidX Media3). Check the dependency diff in the POM (`<module>.pom` on Maven Central or `gradle/libs.versions.toml`).

## H. Dependencies and optional libraries
- ExoPlayer v2 -> Media3 (9.0.0): Flutter/RN/Cordova/MAUI/Unity apps that used ExoPlayer for inbox/in-app video must add Media3 and re-test; without Media3, video/audio in-apps are not shown and inbox video/audio messages are deleted from the device (changelog). Wrapper pubspec/package.json/plugin.xml/NuGet metadata may still declare ExoPlayer. This is the main wrapper-facing change in 9.0.0.
- Dependency version floors: WorkManager 2.9 vs 2.10 [CP-01], Media3 old vs new [CP-02], Glide, Firebase, `androidx.core` 1.17 for native ProgressStyle. Wrappers pin these; check the SDK still works at the wrappers' pinned versions.
- `compileOnly` modules (push-templates, HMS, geofence, Play Review): older Core with newer module and the reverse. [CP-07]
- Duplicate classes: a dependency the wrapper already ships (e.g. an old `exoplayer2` aar vs Media3) can cause duplicate-class errors; do not add a new `implementation` dependency without a reason (Phase 8).

## I. Permissions and runtime requirements
- New `<uses-permission>` in any module (location, boot, foreground service, notifications). Wrappers surface permission prompts to users; privacy and Data safety review is phase 18.
- Permission request flows called by wrappers (`promptForPushPermission`, `isPushPermissionGranted`, `PushPermissionResponseListener`): the thread and Activity requirements. Unity/Flutter may not have a `FragmentActivity`. [SDK-5976/5977]

## J. Init order and multi-instance
- Wrappers call `CleverTapAPI.getDefaultInstance(context)` very early (plugin attach, `Application.onCreate`, sometimes from a non-main thread), `CleverTapAPI.setNotificationHandler(...)`, `CleverTapAPI.setInstances(...)`, and `ActivityLifecycleCallback.register(application)` before `Application.onCreate` of the app finishes (or call `setApplication`). Check any change in: lookup side effects, null returns before init, `instanceWithConfig` for multi-instance (accounts created in code, no default account), `ActivityLifecycleCallback.register` idempotency and ordering vs the first Activity resume. [RC-01, JO-6, JR-7, 9.0.0 fixes]
- First init from a background thread (RN, Flutter isolates, Unity): duplicate-instance race. [RC-01]
- Activity reference timing: wrapper tracks an event before App Launched. [JR-7]
- Multi-instance: methods taking an account id or `CleverTapInstanceConfig`; `getInstances()` copy semantics; `onUserLogin`/identity switch across instances. [F-IDENTITY-SWITCH]
- Hot restart / hot reload (Flutter), JS reload (RN), plugin re-attach: init code runs again; no double listeners, no leaks.

## K. Docs and release notes
- Every public break or behaviour change has a changelog line AND a note that wrappers can copy (what to change). The 9.0.0 notes cover ExoPlayer removal, `getInstances()` copy, `@Variable` fields not `final` on target 37, portrait-only in-apps on large screens.
- Wrapper minimum native version table updated in the release checklist (see `wrapper-matrix.md`).
- Docs/changelog both in `docs/` and `templates/` (Phase 9 owns this).

## Added from web best practices (2026-12-02)
Each line: what to check - how - severity - source - SDK evidence (release/core_9.0.0 tree). Wrapper statements are a map to confirm in the wrapper repo ("to confirm: grep <symbol>"). Unconfirmed = "check whether".

1. **Per-wrapper dependency-change action (top-10 item 10).** For every new, removed or re-scoped dependency fill: Flutter and React Native (Gradle resolves it: automatic, check version pins), Cordova (`<framework>` entry in `plugin.xml`; `<lib-file>` jars can duplicate), .NET (a NuGet or `AndroidMavenLibrary` entry plus `Metadata.xml`; AndroidX NuGet packages pin narrow ranges, so a new transitive version can fail resolution), Unity (Gradle template). Put the table in the finding. MEDIUM. Sources: https://cordova.apache.org/docs/en/latest/guide/platforms/android/plugin.html (read); https://learn.microsoft.com/en-us/dotnet/maui/migration/android-binding-projects (only listed). Evidence: 9.0.0 removed ExoPlayer; Media3 is `compileOnly`, so wrappers that show video must add it. Optional libraries are the host's choice.
2. **`aarMetadata.minCompileSdk` before and after (top-10 item 2).** Quote the value in `gradle-scripts/commons.gradle` and in `META-INF/com/android/build/gradle/aar-metadata.properties` of both AARs. RN libraries read compileSdk, minSdk and Kotlin from the host `rootProject.ext` (community convention, not an official doc), so a raise breaks a template that pins lower (AGP AAR-metadata error). List which wrapper templates pin which compileSdk (to confirm in the wrapper repos). MAJOR if raised. Evidence: `minCompileSdk = 35` while compileSdk is 37; Kotlin language/api pinned 2.0. Raising the compileSdk used to build the SDK is not a host change while `minCompileSdk` stays.
3. **Listener and callback registration shape (multi-engine hosts).** For every new or changed `setXListener` or callback registration say: last-writer-wins or additive, and what happens on a second engine. Flutter creates one plugin instance per engine (headless and background engines too); RN host recreate re-attaches. New static mutable state needs a justification. MEDIUM. Source: https://docs.flutter.dev/packages-and-plugins/developing-packages (read). Evidence: SDK is a static singleton per account (`CleverTapAPI` instance map); 9.0.0 fixed a duplicate-instance race on first init. Only the SDK-side shape is in scope.
4. **Required manifest meta-data keys.** A renamed or newly required key breaks every wrapper that injects it (Cordova `config-file`, Flutter plugin manifest). New required keys need a default and a changelog line. MAJOR if required with no default. Evidence: `com.clevertap.sdk.version.*` read by `ManifestInfo`; "Module Versions Reported" in 9.0.0.
5. **Java 8 default methods and Kotlin-isms for .NET bindings.** Bindings are generated from bytecode. For an interface that wrappers implement, a new default method needs confirmation that the generator supports it; also watch `DefaultImpls`, `Companion`, `@JvmSynthetic`, mangled internal names. MEDIUM, QUESTION. Evidence: wrappers implement `CTInboxListener`-style callbacks.
6. **API diff must run on the final AAR.** `javap` proves signatures only. Run it on the AAR built with the shipping `proguard.txt` and read `proguard.diff`. Kotlin `abiValidation` dumps come from compilation output, not the AAR (https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html, listed). Info.
7. **Wrapper sample builds not run.** Every report lists each wrapper sample (Flutter, RN, Cordova, MAUI, Unity) that was not built against the new AAR. Team proposal (not a finding): a small compatibility CI job per wrapper building its sample with a local AAR (`mavenLocal`). MEDIUM process gap.
8. **Notice for wrappers.** A removal needs an earlier deprecation line in the changelog and a "wrapper action" sentence. MEDIUM. Evidence: ExoPlayer announced in 8.1.0, removed in 9.0.0.
9. **New permission or component in every wrapper app.** A new `uses-permission` should be opt-in (`tools:node`) or documented; show the merged manifest of a wrapper sample. Evidence: push-templates leaves out `POST_PROMOTED_NOTIFICATIONS` with a comment (the model to copy). The safety and privacy review of the permission is phase 18.
10. **Version-bump policy for wrappers.** A bump of minSdk, `minCompileSdk`, Kotlin pin or Java target must be in a major with a changelog line (phase 5 build policy); here list the wrapper effect.
