---
name: hybrid-sdk-impact
description: Find out how a change in the CleverTap Android SDK affects the Flutter, React Native, Cordova, .NET and Expo wrappers, and which combinations to test. Use when a PR changes public API, a listener interface, a class name, the manifest, minSdk, compileSdk, Kotlin or AGP versions, or before a release.
---

# Impact on the hybrid wrappers

The wrappers embed the Android SDK. A change that is safe for an Android app can break a wrapper at compile time,
at run time, or when its native dependency is bumped. The wrappers live in their own repos
(`clevertap-flutter`, `clevertap-react-native`, `clevertap-cordova`, `clevertap-xamarin`, and the Expo plugin
`clevertap-expo-plugin`). Ask the user for the local
clone paths if you cannot find them. Read the current code there. Do not rely on versions or class lists from memory.

## Where to look in each wrapper repo

All paths are inside that wrapper's repo.

| Wrapper | Android SDK version | Bridge code | Example app |
|---|---|---|---|
| Flutter | `android/build.gradle`, the `clevertap-android-sdk` line | `android/src/main/java/com/clevertap/clevertap_plugin/` | `example/` |
| React Native | `android/build.gradle`, the same line (also quoted in `docs/install.md`) | `android/src/main/java/com/clevertap/react/` | `Example/` |
| Cordova | `plugin.xml`, `<framework src="com.clevertap.android:clevertap-android-sdk:...">` (also in `README.md`) | `src/android/` | `Samples/Cordova/ExampleProject` |
| .NET | A vendored `.aar` in the `Jars` folder of each of its two bindings, `XamarinBinding` and `DotNetBinding` (not a dependency line). The pins differ per binding. | None. They are generated bindings, each with its own `Transforms/Metadata.xml`. | `clevertap-component/sample/android/XamarinDemo` |
| Expo | `android/build.gradle` of the plugin. It wraps the React Native module (`implementation(project(':clevertap-react-native'))`) and pins push templates `compileOnly`. | `android/src/main/java/` (lifecycle listeners, small), `src/` (config plugin, writes manifest and gradle setup). It adds no SDK methods. | `CTExample/` |

The bridges are separate code and can be on different SDK versions. Check the pin before saying what a wrapper is
running. An Expo app gets its core SDK version from the React Native module.

## Find what a wrapper uses

For every name the PR changes (class, method, constant, interface, manifest entry, package), search each repo:
`git grep -n "<Name>"`. Also search `plugin.xml` (Cordova) and `Transforms/Metadata.xml` (.NET binding). Write the file
and line, or "not used", for each wrapper.

The bridges call most of `CleverTapAPI`, so a signature change in a method is likely to hit them. Also check these
places, which break more easily than plain public API:

- **Internal or semi-internal classes.** The bridges use a few classes that are not plain customer API. Search for the
  imports of `com.clevertap.android.sdk` in the bridge code, and compare them with what the PR changes. Start with
  these, which wrappers import today: `CTVariableUtils`, `CTProductConfigController`, `CTFeatureFlagsController`,
  `Logger`, `PushNotificationHandler`, `PushConstants`, `PushType`, `EventDetail`, `UTMDetail`, `CTInAppNotification`,
  `CustomTemplateContext.TemplateContext` and `.FunctionContext`, `ActivityLifecycleCallback`, `Application`, and the
  Kotlin top-level function `isNotNullAndBlank`.
- **Listener interfaces.** The bridges implement the SDK listeners (sync, in-app, inbox, display unit, product
  config, feature flags, push, push permission) and register them on the instance. Adding an abstract method to one
  breaks them at compile time. Use a Java or Kotlin default method, or a new interface.
- **Reflection (Cordova).** `src/android/CleverTapPlugin.java` loads the push templates handler by class name
  (`Class.forName`) inside a try and catch. Renaming that class or the interface it is cast to fails **silently**:
  push templates just stop working.
- **Manifest class names (Cordova).** `plugin.xml` and its install script write SDK class names into the app manifest
  (the FCM service, the notification intent service, the push receiver, the SDK `Application`). Renaming or moving
  any of them breaks the plugin.
- **Binding metadata (.NET).** `Transforms/Metadata.xml` (one per binding) names SDK classes and members by hand
  (renames, visibility, type remaps), and makes some internal classes public. A rename, removal or signature change
  of those breaks the binding build when it is regenerated.
- **Pinned dependencies (Cordova).** `plugin.xml` pins the SDK's dependencies too (glide, appcompat, core, fragment,
  recyclerview, viewpager, material, installreferrer, media3). A core dependency bump needs the same change there.

## After the Kotlin migration

On `develop` today nothing checks wrappers automatically. Once the Kotlin migration is merged (or on a branch based on it):
- `./gradlew consumerLinkCheck` links shipped artifacts (Signed Call, push-templates, hms, geofence, Leanplum; list in
  `config/api-interop/consumers.txt`) against the new classes. Wrapper plugins are not in that list, so keep the wrapper grep above.
- `./gradlew apiInteropCheck` and `apiCheck` cover the public API shape. A Kotlin `internal` member gets a mangled JVM name
  (`isInitialized$clevertap_core_release`), so a wrapper that calls it by plain name fails at run time: the migration review fixes
  makes `CTFeatureFlagsController.isInitialized()` public again for the Cordova plugin.
- Classes used only by wrappers stay public with `@RestrictTo(LIBRARY_GROUP_PREFIX)`; `docs/KotlinMigrationPublicSurface.md` lists them.
- Details: `sdk-review/references/kotlin-migration.md`.

## Steps

1. List what the PR changes: public API (`scripts/public_api_diff.sh`, and `apiCheck` in CI), listener interfaces, class names and packages,
   manifest entries, minSdk, compileSdk, Kotlin version, AGP (`dependency-upgrade` skill), `consumer-rules.pro`.
2. Search each wrapper for every changed name (above). To diff the public API of two built AARs, run
   `scripts/public_api_diff.sh <old.aar> <new.aar>` (needs `unzip` and `javap`; read-only on the AARs).
3. For a build-tool, Kotlin or minSdk change, build one example app of each wrapper against the new SDK. A newer AAR
   can force a higher `compileSdk` or Kotlin on the wrapper app. Use the AAR check from `dependency-upgrade`.
4. Pick combinations to test (below) and run at least the Must set.
5. Say which wrapper needs a code change, which only needs a version bump, and which is not affected.

## Which combinations to test

For each wrapper, test the oldest, a middle and the newest supported framework version, on the oldest, a middle and
the newest Android version the SDK supports. The extremes are Must. Read the supported ranges from the wrapper repo:
`pubspec.yaml` (Flutter), the `react-native` peer dependency in `package.json` (React Native, and test both the old
and the new architecture, which have separate module shims), `engines.cordovaDependencies` in `package.json`
(Cordova), and the target framework of the binding project (.NET).

Test at least: init, push received and clicked (killed state and background), an in-app, App Inbox, and a push
template. Also build a **release** variant with R8 (`proguard-and-shrinking-check`).

## Try a local SDK build in a wrapper

Publish it to Maven Local (`./gradlew :clevertap-core:publishMavenPublicationToMavenLocal`), then in the wrapper's
**example app only** add `mavenLocal()` and the local version. For Cordova the SDK is a `<framework src>` line in
`plugin.xml`, so edit the version there. Do not commit that change. Run the example app with
the wrapper's own commands (Flutter: `flutter build apk --debug` in `example/`; React Native: `yarn android` in
`Example/`; Cordova: `cordova build android --debug` after adding the platform and the plugin; .NET: open the
sample solution in Visual Studio or Rider).

## What the wrapper team does after a release

Flutter, React Native, Cordova and Expo have a manual `native-release-sync` workflow that calls the shared
`clevertap-wrapper-tooling` repo. It diffs the native API (ignoring `@RestrictTo` members), bumps the pin and opens a PR.
For Expo the sync follows the React Native release. That diff **does not show internal API changes**, so check the internal classes above by hand. The .NET wrapper is
not covered by that workflow, and no update process is documented for it.

## Report

For each wrapper: what it uses that the PR touches (file and line), the verdict (needs change, version bump only,
not affected), what you built and ran, and what you did not test.
