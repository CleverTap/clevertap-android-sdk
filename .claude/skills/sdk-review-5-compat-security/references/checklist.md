# Phase 5 checklist: compatibility, R8, public API, build policy

## Platform and library versions
- minSdk 23 vs platform SQLite 3.8-3.22 (API 23-29): no `UPSERT` (needs 3.24), no window functions/`RETURNING`; error swallowed at verbose log hides it. Use UPDATE-then-INSERT. [SDK-5955]
- Java 8 `default` interface methods and newer framework APIs on API 23: `AbstractMethodError` when an implementer lacks the method (Media3 `Player.Listener`). Add explicit overrides. [SDK-5951, SDK-1429]
- Kotlin call compiling to a class that exists only in newer libs (`WorkManager.getInstance` -> `WorkManager$Companion`, 2.10+): use a Java accessor when hosts pin older versions; catch `Throwable`, not `Exception`. [SDK-6153]
- Bumped runtime dependency: minCompileSdk, minSdk, Kotlin metadata (consumer Kotlin 2.1+ vs language/api 2.0 pin), AGP, Java target. Using a library class that is not declared (kotlinx.coroutines arrives transitively today).
- Android-version behaviour: 12 PendingIntent mutability and trampolines, 13 POST_NOTIFICATIONS, 14 foreground-service/sticky rules, 15 edge-to-edge, 16 ProgressStyle promotion limits, 17 `static final` field changes and portrait lock on large screens. Guard with `SDK_INT`; say what you tested.
- OEM limits (Vivo/Xiaomi/Samsung/Huawei): background delivery, HMS vs FCM provider selection. [#948, #239]

## Optional dependencies and module skew
- Code reachable when an optional class is absent (Glide, Media3/ExoPlayer, Firebase, Mipush, WorkManager): `NoClassDefFoundError`. Guard and catch `Throwable`/`LinkageError`. [#648, #456, #345]
- New type in Core required by a `compileOnly` module (push-templates/HMS/geofence implement it): crashes at class load on older Core; try/catch cannot help. Use a Java 8 `default` method on an existing interface or document a hard minimum Core. [1115 CustomSdkVersionProvider]
- Module registers via manifest vs constructor: ordering assumptions (HMS version registration race).

## R8 / AGP 9 / resource shrinking
- Reflection, `Class.forName`, `javaClass.name` as keys, enum `valueOf`, JSON keys derived from class names: breaks when obfuscated. [#385, #654 `ti` Integer vs String only when minified]
- Parcelable `CREATOR` stripped: `BadParcelableException`. [#421]
- Room generated `*_Impl.<init>` stripped by AGP 9 R8: keep rule. [SDK-6284]
- `getIdentifier("ct_close")`: invisible to strict shrinking; use static `R.` reference + `tools:keep` raw xml. [SDK-5897]
- New library with its own keep needs: ship `consumer-rules.pro` entries; check they exist on the branch that ships (fix on develop but not on the feature branch). [1121]
- Kotlin `object`/companion accessed by reflection; Gson/Moshi models; native libs.

## Public API and wrappers
- Signature, nullability, default args, `@JvmOverloads/@JvmStatic`, thrown exceptions, callback thread changed. [Phase 1 covers Kotlin mechanics; here judge the impact on integrators and hybrids]
- Return value changed from live to copy, or never-null (`getInstances()`); setter rejecting null (ConcurrentHashMap). Needs a changelog line. [1137 #2]
- Lookup method with side effects (`getGlobalInstance` creating the default instance). [1138 #3]
- Hybrid SDKs (RN, Flutter, Cordova, Unity, .NET): same call must behave the same on Android and iOS; check Java signature, thread of callbacks, nested Map/array handling.
- `@RestrictTo(LIBRARY)` type used in a public callback; Kotlin `internal` leaking to Java. [#816, #499]

## S. Security and privacy: moved
PendingIntent, `exported`, FileProvider, crypto, logging/PII, consent, WebView, payload-driven intents, fail-open security features, permissions: see phase 18 (`sdk-review-18-security-privacy`).

## Added from web best practices (2026-12-02)
Each line: what to check - how - severity - source - SDK evidence (release/core_9.0.0 tree). Unconfirmed items say "check whether".

### Consumer rules hygiene (top-10 item 1)
1. **No broad or package-wide keeps.** Flag any added or changed line in a `consumer-rules.pro` that keeps a package (`**`) or a third-party class with `{*;}`. Ask which exact member the SDK reflects on and replace with `-keepclassmembers`, `-keepnames` or `-if`. Severity MEDIUM; MAJOR if it keeps classes of a library the SDK does not own and that ships its own rules. PRE-EXISTING lines: label so. Source: https://developer.android.com/topic/performance/app-optimization/library-optimization and https://developer.android.com/topic/performance/app-optimization/keep-rules-best-practices (the second one was only listed, not read).
   Evidence: `clevertap-hms/consumer-rules.pro` has `-keep class com.huawei.**{*;}` and `-keep class com.hianalytics.android.**{*;}`. Core keeps whole `ExoPlayer`, `HlsMediaSource`, `PlayerView`, `AdvertisingIdClient`, `GooglePlayServicesUtil`, `ReviewManagerFactory`, `FirebaseMessagingService` with `{*;}`; geofence keeps `GooglePlayServicesUtil` and `FusedLocationProviderClient`. Check whether HMS needs the package keep because `HmsPushProvider` reflects into the Huawei SDK; the `Class.forName` probes alone need only `-keepnames`. Do not suggest a change without the owner.
2. **No global options in consumer rules.** Reject `-dontobfuscate`, `-allowaccessmodification`, `-repackageclasses`, `-ignorewarnings`, `-printmapping`, `-obfuscationdictionary`, `-injars`, `-libraryjars`. AGP 9.0 fails publishing on them (`android.r8.globalOptionsInConsumerRules.disallowed`); check whether that flag is turned off in `gradle.properties` (it is not set there today). MAJOR. Same source. Evidence: none of these in the four `consumer-rules.pro` files today; `-keepattributes` and `-dontwarn` are not on the Google "do not use" list, judge them in items 3 and 4.
3. **`-keepattributes` placement.** Attributes the SDK needs for its own code (`Signature`, `InnerClasses`, `EnclosingMethod`, `Exceptions`) belong in the library build rules, not in the consumer file; keep `*Annotation*`/`RuntimeVisibleAnnotations` in consumer rules only if annotations are read at runtime. MINOR, QUESTION. Evidence: core consumer rules carry `Exceptions,InnerClasses,Signature,Deprecated,SourceFile,LineNumberTable,*Annotation*,EnclosingMethod`. Do not suggest removing `SourceFile,LineNumberTable` (host stack traces get worse).
4. **Do not widen `-dontwarn`.** Use a specific `-dontwarn <missing optional class>` for optional deps (Glide, Media3, Firebase). MINOR. Evidence: `-dontwarn com.clevertap.android.sdk.**` (core) and `-dontwarn com.huawei.**` (HMS) already hide warnings of whole packages.
5. **Reflection must be targeted and covered.** For each new `Class.forName`, `getMethod`, `getIdentifier`, point to the exact consumer-rule line that keeps that member and note a minified sample run. MAJOR if missing. Reflection on platform classes needs no rule. Evidence: push-templates `consumer-rules.pro` keeps `NotificationCompat$ProgressStyle` classes and two `Builder` methods (a good targeted example), while it also uses `{ *; }` on those classes.
6. **R8 full mode.** State which R8 mode the sample run used (AGP 8.0+ default is full mode). MINOR.
7. **Verify with a sample release build.** When consumer rules change, build `sample/` with `isMinifyEnabled` and `isShrinkResources`, compare `usage.txt`/`seeds.txt`, and try the R8 Configuration Analyzer if the AGP supports it (check whether AGP 9.3 is needed). MEDIUM when unverified. Source: https://developer.android.com/build/shrink-code
8. **Version-targeted rules.** Rules that depend on a library version can ship as `META-INF/com.android.tools/r8-from-X-upto-Y` in `classes.jar`. Question only; consider it for the Room rule (SDK-6284).

### Public API tooling (top-10 item 3)
9. **Do not assume `apiCheck` exists.** Detect with `./gradlew tasks --all`. On develop today none exists (no BCV, no `abiValidation`, no japicmp). Use skill 15 `scripts/public_api_diff.sh`. Proposal: BCV (https://github.com/Kotlin/binary-compatibility-validator, maintenance mode) or Kotlin Gradle plugin `abiValidation` (https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html, experimental; dumps come from compilation output, not the final AAR, so check Java classes are included and use `binariesSource` for the AAR). MEDIUM process gap, a recommendation not a PR finding. After the Kotlin migration merges, BCV (`apiCheck`/`apiDump`) exists: run it instead (see `sdk-pr-review/references/kotlin-migration.md`).
10. **`api` vs `implementation` leak.** If a public signature exposes a type from an `implementation` or `compileOnly` dependency, hosts need it on their compile classpath. New exposure MEDIUM; name the types. Evidence: core uses `implementation` for appcompat/work/recyclerview and `compileOnly` for Firebase, Glide, Media3, material, fragment. Types used only in internal classes do not matter.
11. **Explicit visibility and Java-friendly API.** New public Kotlin API needs explicit visibility, `@JvmOverloads`, `@JvmStatic` where Java callers exist. MINOR. Phase 1 owns the mechanics.

### Build policy (top-10 item 2)
12. **Version-bump policy.** A change to `minSdk`, `aarMetadata.minCompileSdk`, Kotlin language/api pin, `sourceCompatibility`, or a transitive dependency major bump must (a) be in a major release or have a written exception, (b) have a changelog line under Improvements or Breaking, (c) keep `aarMetadata.minCompileSdk` at the oldest compileSdk the SDK wants to support. MAJOR in a patch or minor release; MEDIUM with no changelog line. Source: AndroidX versioning rule https://android.googlesource.com/platform/frameworks/support/+/androidx-main/docs/versioning.md (listed, rule text from a search summary) and https://developer.android.com/build/version-upgrade-strategies . AGP takes the highest minSdk of all libraries, so one library raises it for every app.
   Evidence: `gradle-scripts/commons.gradle` sets `aarMetadata { minCompileSdk = 35 }` while compileSdk is 37 (kept below on purpose); Kotlin language/api pinned 2.0; the 9.0.0 changelog states host requirements (compileSdk 35+, AGP 8.1.1+, minSdk 23, Kotlin 1.9+). Raising the AGP or Gradle used only to build the SDK is not a host change.
13. **Deprecation with notice and replacement.** Every removal in a major must have been `@Deprecated` (with `ReplaceWith`) or announced in an earlier release; otherwise MEDIUM "removed without notice". Evidence: the ExoPlayer removal was announced in 8.1.0 and done in 9.0.0 (good model). Items marked accepted breaks in the changelog are fine.
14. **Optional-class guards.** A guard around an optional library class must catch `Throwable` (or `LinkageError`), not only `ClassNotFoundException`: see phase 14 section 9 additions.
