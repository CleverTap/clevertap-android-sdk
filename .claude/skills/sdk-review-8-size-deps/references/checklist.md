# Phase 8 checklist: size and dependencies

## What adds size
- New classes: Kotlin lambdas, `when` over enums (mapping classes), sealed hierarchies, data classes (generated members), companion objects, `inline` expansion, default-argument bridges.
- Duplicated logic or copied utilities; dead code left in; debug-only code in main source set; verbose string tables.
- Resources: layouts, drawables, animations, raw files, large PNGs, translated strings; `res/raw` keep xml; native `.so` (e.g. gif-drawable in pushtemplates).
- Dependencies: transitive weight (work-runtime brings room, sqlite, startup); `compileOnly` adds none to the AAR but shifts cost to integrators.
- Core currently declares only (besides the Kotlin plugin's own stdlib): appcompat, recyclerview, swiperefreshlayout, lifecycle-process, installreferrer, work-runtime. Anything beyond is a conversation.

## What changes cost without changing size
- Method count growth toward the 64k limit for non-multidex consumers (core alone is ~10.8k refs, minSdk 23 uses native multidex).
- Static initialisers and class-loading on startup (see main-thread phase).
- New background threads/executors (footprint), periodic work.

## Tool notes
- `size_delta.sh` prints AAR bytes, classes.jar bytes, `.class` files, dex methods/classes (needs `ANDROID_HOME` with build-tools d8/dexdump), res files, native libs, largest entries.
- dex method refs count external references too: use only as a delta.
- AAR varies a few KB with AGP/Gradle versions: compare with the same toolchain.

## Reporting
Table: metric | base | head | delta | threshold | label. Always include the command used. Add "Not measured" for post-R8 impact and startup time.

## Added from web best practices (2026-12-02)
Evidence was re-checked on the SDK source at this date. Re-check before quoting.

### Consumer rules (`clevertap-*/consumer-rules.pro`) - every integrator inherits these
- [ ] Read the diff of every `consumer-rules.pro`: `git diff <base>...<head> -- '*/consumer-rules.pro' '*/proguard*'`. Source: https://developer.android.com/topic/performance/app-optimization/library-optimization .
- [ ] A package wildcard keep (`-keep class some.pkg.** {*;}`) added or widened = MAJOR (blocks shrinking for the whole host app). Today `clevertap-hms/consumer-rules.pro` has `-keep class com.huawei.**{*;}` and `-keep class com.hianalytics.android.**{*;}`. Those are PRE-EXISTING; report only if the PR adds or widens one.
- [ ] Broad `{*;}` keep on ONE third-party class = MEDIUM, or MINOR when a comment names the reflection or manifest reason. Today `clevertap-core/consumer-rules.pro` keeps `FirebaseMessagingService`, `ExoPlayer`, `HlsMediaSource`, `PlayerView`, `AdvertisingIdClient`, `GooglePlayServicesUtil`, `ReviewManagerFactory` with `{*;}`. Narrow to the needed members when asked (`-keepclassmembers`), but a single-class keep needed by reflection is normal.
- [ ] Global options in consumer rules = MAJOR (AGP 9 can fail library publishing by default): `-dontobfuscate`, `-allowaccessmodification`, `-repackageclasses`, `-ignorewarnings`, `-printmapping`, `-obfuscationdictionary`, `-libraryjars`, `-dontshrink`, `-dontoptimize`. Check: `git diff <base>...<head> -- '*/consumer-rules.pro' | grep -nE '^\+-(dontobfuscate|allowaccessmodification|repackageclasses|ignorewarnings|printmapping|obfuscationdictionary|libraryjars|dontshrink|dontoptimize)'`. Source: https://developer.android.com/build/releases/agp-9-0-0-release-notes (exact option list: confirm against the page before quoting). `-keepattributes` is NOT on the list; the existing `-keepattributes` in core is fine, do not flag it.
- [ ] Blanket `-dontwarn` hides real missing-class errors. Today core has `-dontwarn com.clevertap.android.sdk.**` (MINOR, PRE-EXISTING) and hms has `-dontwarn com.huawei.**`. A NEW blanket `-dontwarn` = MINOR; prefer the exact optional class.
- [ ] Rules proven? A rules change needs a minified sample build (R8 full mode is the AGP default) and, if possible, the R8 Configuration Analyzer note. The library AAR itself has `minifyEnabled false`, so unit tests cannot prove it. Missing proof when the PR claims R8 safety = MEDIUM, else Not verified. Source: https://developer.android.com/topic/performance/app-optimization/r8-configuration-analyzer .
- [ ] Keep rule added to fix a crash: say which crash and which version (`WorkDatabase_Impl`/`RoomDatabase` rule cites SDK-6284). A keep with no reason in a comment = MINOR.

### Resource names (no `resourcePrefix` is set in any `build.gradle`)
- [ ] New layout, drawable, anim, string, dimen, color, style or id in a library module should start with `ct_` (core) or `pt_` (push templates). Check: `git diff --name-status <base>...<head> -- '*/res/*' | grep '^A'`. Today strings are mostly `ct_` (23 of 24 in core `values/strings.xml`), but core layout files (counted across all `layout*` folders, 49 files) are `inapp_*` (24), `inbox_*` (12), `tab_*` (8) and only 2 start with `ct_`; push templates have 1 of 29 files in `res/layout` with `pt_`. Old names are PRE-EXISTING. The repo data shows core layouts use FEATURE prefixes (`inapp_`, `inbox_`, `tab_`), not `ct_`: a new name with a feature prefix is accepted (MINOR at most, this convention is not enforced in review). A new GENERIC name (`title`, `button`, `container`, `icon`, `text`, `item`) with no SDK or feature prefix = MEDIUM (can clash with the host app's resource after resource merge); renaming an existing public name is NOT asked for (integrators may override it). Source: https://developer.android.com/studio/projects/android-library (standard guidance, page not re-read).

### Manifest footprint (merges into every host app)
- [ ] New `uses-permission`, new `android:exported="true"` component, `allowBackup`, `usesCleartextTraffic`, `supportsRtl` or `networkSecurityConfig` set by the SDK manifest = MEDIUM, MAJOR if it silently widens what the host app can do. Check: `git diff <base>...<head> -- '*/AndroidManifest.xml'`. Today: core has `POST_NOTIFICATIONS` and one exported receiver; push templates has `POST_PROMOTED_NOTIFICATIONS`; geofence has location, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`; none of the SDK manifests set `allowBackup`. Needs a changelog line (Phase 9).

### Dependency scope and hygiene
- [ ] Library class used in a module but not declared in that module's `build.gradle` (it arrives transitively) = MEDIUM. Check the new imports against the `dependencies {}` block. Today core declares `compileOnly` for firebase, glide, media3, `androidx.core`, viewpager, material, fragment, play-review and `implementation` for appcompat, recyclerview, swiperefreshlayout, lifecycle-process, installreferrer, work-runtime. The `compileOnly` items are deliberate optional integrations: do not flag them.
- [ ] Declared dependency with zero imports in the module = MINOR.
- [ ] Public or `protected` signature that exposes a type from a `compileOnly`/`implementation` dependency (Glide, Media3, WorkManager types) = MEDIUM when it is not a documented optional-integration point. Check whether the touched class is public API before reporting (many `initPlayerView`-style methods are internal handles). `api` is right only when the type is part of the public API. Source: https://developer.android.com/build/dependencies .
- [ ] Dynamic versions (`3.+`, `latest.release`) or a version not in `gradle/libs.versions.toml` = MEDIUM. Check: `git diff <base>...<head> -- '*.gradle' | grep -nE "[0-9]\+['\"]|latest\."`.
- [ ] QUESTION (report-only, never edit tracked files): run the Dependency Analysis plugin `buildHealth` through a temporary init script when dependencies changed. `compileOnly` optional integrations will show as "wrong configuration"; ignore them. Source: https://github.com/autonomousapps/dependency-analysis-gradle-plugin . The repo has none of: dependency locking, `gradle/verification-metadata.xml`, SBOM, license list.

### New or bumped third-party dependency: license and CVE
- [ ] PR text (or a reviewer note) records the license (Apache/MIT/BSD fine; GPL/AGPL/static LGPL = MAJOR) and a CVE check (OSV: https://github.com/google/osv-scanner , or OWASP dependency-check; see https://mas.owasp.org/MASTG/techniques/android/MASTG-TECH-0131.html). Missing = MINOR QUESTION. Needs network: otherwise Not verified. Current versions for context: `glide 4.12.0`, `work_runtime 2.10.2`, `play_services_ads 23.6.0`.
- [ ] A bump made to fix a CVE needs a `Security` line in the changelog (Phase 9 owns the text).
- [ ] Huawei/HMS dependencies have their own license; ask, do not guess.

### Build-level raises that change the integrator contract
- [ ] `aarMetadata.minCompileSdk` (today 35), `minSdk` (23), Kotlin `languageVersion`/`apiVersion` (today "2.0"), `coreLibrariesVersion` (today "2.0.10") in `gradle-scripts/commons.gradle`: any raise = MAJOR for `minCompileSdk`/`minSdk` (integrators with a lower compileSdk break), MEDIUM for Kotlin level. Needs a changelog "Build Tools" line. Already documented for 9.0.0, so no finding when it matches the changelog. Source: https://developer.android.com/build/publish-library/prep-lib-release .
- [ ] Size wording: the shipped AAR is NOT shrunk (`minifyEnabled false`). Never write "AAR got bigger for the app"; write "release AAR +N KB (pre-R8); post-R8 app impact not measured".
- [ ] Play SDK Index / outdated runtime dependency: a runtime dependency on an old or deprecated version is MINOR QUESTION (Play flags it for integrators). Source: https://developer.android.com/build/dependencies (SDK insights).
