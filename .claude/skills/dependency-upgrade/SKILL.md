---
name: dependency-upgrade
description: Upgrade a dependency or a build tool (AGP, Gradle, Kotlin, compileSdk, minSdk, a library in libs.versions.toml) in the CleverTap Android SDK without breaking customers. Use when bumping any version in gradle/libs.versions.toml, the Gradle wrapper, or a module's build.gradle.
---

# Upgrade a dependency or a build tool

Library and tool versions live in `gradle/libs.versions.toml` (AGP, Kotlin, `android_compileSdk`, `android_minSdk`,
libraries). The sample app hardcodes some of its own (compileSdk, targetSdk, media3, glide, kotlin-stdlib, work, the
`remote` SDK versions): grep the old version string in `sample/build.gradle` too.
The Gradle wrapper is in `gradle/wrapper/gradle-wrapper.properties`. Shared module setup is in
`gradle-scripts/commons.gradle`. Customers see some of these changes, so treat each bump as a release risk.

The `clevertap_*_sdk` keys in the toml (`clevertap_android_sdk`, `clevertap_geofence_sdk`, `clevertap_hms_sdk`,
`clevertap_push_templates_sdk`, `clevertap_rendermax_sdk`) are the release versions of our own modules, not
libraries. Do not bump them in a dependency PR.

## 1. Who is affected?

Look at how the module declares it (`clevertap-core/build.gradle` and the others):

| Declared as | What customers get |
|---|---|
| `implementation` or `api` | A runtime dependency in the published POM. The customer's resolved version can change. **Customer-visible.** |
| `compileOnly` (Firebase, Media3, Glide, Material, Play Review and others) | Nothing. The customer brings it. The SDK must still work with the older versions customers use. |
| `testImplementation`, `androidTestImplementation` | Nobody outside the team. |
| Build tool (AGP, Gradle, Kotlin plugin, publish plugin) | Not in the POM, but the built AAR can change (see section 3). |

Customer-visible `implementation` dependencies today (verify in each `build.gradle` before relying on this):

- `clevertap-core`: appcompat, recyclerview, swiperefreshlayout, lifecycle-process, installreferrer, work-runtime.
- `clevertap-pushtemplates`: core-ktx, appcompat, android-gif-drawable.
- `clevertap-hms`: huawei push.
- `clevertap-geofence`: none. Everything else in the modules is `compileOnly`.

## 2. Check the new version before changing it

- `minSdk` of the new version. Libraries raise minSdk over time. If the new version needs a higher minSdk than
  `android_minSdk`, the bump is also a minSdk decision. Do not do it as a side effect.
- `compileSdk` it requires. A library can force a higher `compileSdk`.
- Kotlin metadata version. A newer Kotlin writes newer metadata, and a customer on an older Kotlin cannot compile
  against it. `gradle-scripts/commons.gradle` pins Kotlin `languageVersion`/`apiVersion` 2.0 and
  `coreLibrariesVersion` 2.0.10. Do not remove the pins.
- Its transitive dependencies: `./gradlew :clevertap-core:dependencies --configuration releaseRuntimeClasspath`, and
  `./gradlew :clevertap-core:dependencyInsight --dependency <name> --configuration releaseRuntimeClasspath`.
- Its release notes for removed or changed API and changed behaviour.
- Read the new library's own consumer rules for changes. A rule that drops a constructor has crashed apps before (see
  `proguard-and-shrinking-check`).

## 3. Build-tool bumps change the AAR

Compare the AAR before and after, not only that it builds.

- Unzip both release AARs from `<module>/build/outputs/aar/`. Compare `META-INF/com/android/build/gradle/aar-metadata.properties`
  (`minCompileSdk`, `minAndroidGradlePluginVersion`) and the Kotlin metadata version. A new AGP can write a
  higher `minCompileSdk` into the AAR. Then a customer or a hybrid wrapper on a lower `compileSdk` cannot build
  against the SDK, even though nothing in the code changed. `commons.gradle` already pins `minCompileSdk = 35`
  (`aarMetadata`). Confirm the AAR still shows it. To read the Kotlin metadata version of a class:
  `javap -v -cp <classes> <KotlinClass> | grep -A1 'mv='`.
- Compare the POM: `./gradlew :<module>:publishMavenPublicationToMavenLocal`, then the `.pom` in `~/.m2`. The
  dependency list and versions should only change on purpose.
- AGP needs a minimum Gradle and JDK, and a `compileSdk` can need a newer AGP than the one in use. Check the AGP release
  notes and move AGP, Gradle and Kotlin as a set.
- CI uses JDK 17. Do not raise the JDK as a side effect.

## 4. Verify

1. The commands in AGENTS.md for every changed module: unit tests, lint, detekt, checkstyle and `assembleRelease`.
2. Build the sample as a minified release (`proguard-and-shrinking-check`).
3. If an `implementation` dependency, minSdk, compileSdk or Kotlin version changed, build one example app of each
   wrapper against the new SDK. See `hybrid-sdk-impact`.
4. Run the changed feature on a device (`verify-on-device`).
5. A new warning count matters: the Kotlin compiler adds warnings when it is upgraded. Compare before and after and
   report the difference.

## 5. Release files

A change customers can see (new or changed runtime dependency, a higher minSdk or compileSdk requirement) needs a
changelog entry. Follow "Changelog format" under Reference in AGENTS.md. Name the dependency and the version, and say whether apps must change
anything. Do not change several unrelated versions in one PR.

- After editing the toml, run `./gradlew copyTemplates`. It expands the versions into `docs/` and `README.md`.
  Commit the regenerated files. Do not edit `docs/` by hand.
- CI (Mandatory File Changes) fails a PR that changes `src` of any module unless it also changes `CHANGELOG.md`,
  `gradle/libs.versions.toml`, a `docs/CT*CHANGELOG.md` and a `templates/CT*CHANGELOG.md`. A pure toml bump with no
  `src` change passes.

## Report

Say the old and new version, who is affected (section 1), what you compared (AAR, POM), what you ran, and what you did
not test.
