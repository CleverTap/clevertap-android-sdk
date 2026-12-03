---
name: proguard-and-shrinking-check
description: Check that an SDK change survives R8, ProGuard and resource shrinking in a customer's release build. Use when code adds reflection, Class.forName, getIdentifier, an optional dependency, a new drawable or layout, or when editing consumer-rules.pro or keep.xml.
---

# Check R8, ProGuard and resource shrinking

The SDK modules do not minify themselves (`minifyEnabled false` in `gradle-scripts/commons.gradle`). The
customer's app minifies the SDK, using each module's `consumer-rules.pro` (`consumerProguardFiles`).
A missing rule shows up only in a customer's release build, so check it here.

## 1. Does the change need a rule?

Search the diff for these. Each one can break after R8 renames, removes or inlines code.

| In the diff | Risk | Where the rule goes |
|---|---|---|
| `Class.forName`, `getDeclaredMethod`, `getMethod`, `Field.set` | Class or member renamed or removed | `consumer-rules.pro` of that module |
| A class used only if an optional library is present (Media3, Play Review, Firebase, Play Services) | Class stripped, the feature silently turns off | `-keep class ...` for the entry class. Core already does this for Media3 (`ExoPlayer`, `HlsMediaSource`, `PlayerView`), Play Review, Ads ID, `GooglePlayServicesUtil`, `FcmPushProvider`, `FirebaseMessagingService` and `CTNotificationIntentService`. |
| `Parcelable` classes read by name | `CREATOR` renamed | Core already has `-keepnames class * implements android.os.Parcelable` |
| `getIdentifier(name, "drawable", packageName)` | See section 3 | |
| A library whose own rule keeps a class but not its constructor | App crashes at start | Add the constructor to the rule. Example already in core: `RoomDatabase` subclasses `void <init>()`. |
| Reflection on a platform or AndroidX API (the `pt_progress` code reads `NotificationCompat.ProgressStyle` by reflection) | Falls back silently to a worse path | `clevertap-pushtemplates/consumer-rules.pro` already lists these classes and methods. Extend it when you reflect on more. |

Put the rule in `<module>/consumer-rules.pro` of the module that owns the code: `clevertap-core`,
`clevertap-pushtemplates`, `clevertap-geofence` or `clevertap-hms`. Add a comment that says why, and the ticket.
Do not use `proguard-rules.pro` in the module: it is for the module's own build and is not shipped. Core already has
`-dontwarn com.clevertap.android.sdk.**` and `-keepattributes`.

In the built AAR the file is `proguard.txt`. A quick check without building the sample:
`unzip -p <module>/build/outputs/aar/<aar> proguard.txt`.

Reflection by name needs the nested class too. `DeviceInfo` reads the ad id by reflection from
`AdvertisingIdClient` and then calls `isLimitAdTrackingEnabled()` and `getId()` on the returned
`AdvertisingIdClient$Info`. `consumer-rules.pro` on `develop` today keeps only `AdvertisingIdClient`, so R8 can rename `Info`
and a minified app then never sends the ad id. the migration review fixes (not merged yet) adds `-keep class
com.google.android.gms.ads.identifier.AdvertisingIdClient$Info{*;}`. A keep rule for the outer class does not cover its nested classes.

Kotlin migration (the Kotlin migration, not merged yet): `explicitApi()` and `internal` do not change what R8 sees, but a class that
is read by reflection or by name still needs a keep rule after it is ported. The migration branch adds consumer rules that keep `@Variable`
fields and `@JavascriptInterface` methods (not on `develop` today). `-keepattributes JavascriptInterface` is not a real attribute,
so do not add it (`*Annotation*` is already kept). See `sdk-pr-review/references/kotlin-migration.md`.

## 2. Test it for real

Reading a rule file proves nothing. Build the sample as a minified release:

1. The sample needs `sample/google-services.json`. It is gitignored, so a fresh clone or worktree does not have it.
   Copy your own. Never commit it.
2. The sample's `release` build type already has `minifyEnabled true`. Build it:
   `./gradlew :sample:assembleLocalRelease`. Use the `local` flavor: it builds the SDK from this repo. The `remote`
   flavor pulls the published SDK and ignores your change.
3. Open `sample/build/outputs/mapping/localRelease/`. It has `configuration.txt` (the merged rules, including each
   module's `consumer-rules.pro`: check your rule is there), `seeds.txt` (kept), `usage.txt` (removed) and `mapping.txt`
   (renamed). Search them for your class or member.
4. Install `sample/build/outputs/apk/local/release/sample-local-release-unsigned.apk` (sign it or use a debug-signed
   build to install; a `signed` build type exists, it needs the `com.clevertap.signing.*` properties in
   `local.properties`) and run the changed feature on a device. A rule can be present and still wrong.
5. For a resource problem, section 3.

Do not commit any temporary change you make to the sample's `build.gradle` for this check.

## 3. Resources looked up by name

`getIdentifier` finds a resource by a string, so shrinking cannot see the use and may remove it.

- Resources of the SDK itself: reference them with a static `R.` constant where you can. `CloseImageView`
  does this for `ct_close`. Otherwise list them in
  `clevertap-core/src/main/res/raw/com_clevertap_android_sdk_keep.xml` (`tools:keep`). It lists
  `ct_close`, `ct_video_1` and `ct_image` today.
- `getIdentifier` calls that read the **customer's** resources by name (notification small icon, push
  icons in `Utils.java`, `INotificationRenderer.java`, `PushProviders.kt`, the push template classes) cannot
  be kept by the SDK. The customer's own keep rules cover those. Do not add an SDK keep rule for them. Tell the
  customer in the changelog if a new lookup needs a keep rule on their side.
- A layout that exists only in a qualified folder (for example `layout-sw600dp`) has no fallback on other
  screens. Check that the code loads it only where it exists.

To check shrinking, temporarily add `shrinkResources true` to the sample's `release` build type (it is not set
there), build the release, and revert the edit. Without it there is no `resources.txt`. The file is
`sample/build/outputs/mapping/localRelease/resources.txt`. It is a reachability log ("Marking drawable:... reachable:
referenced from ..."), not a list of removed resources. To know whether a resource survived, ask the APK:

```
<android-sdk>/build-tools/<version>/aapt2 dump resources sample/build/outputs/apk/local/release/sample-local-release-unsigned.apk | grep "drawable/ct_close"
```

A resource that is missing from this output was removed. Checked on the current sample: `ct_close`, `ct_image` and
`ct_video_1` are all present in a shrunk release.

## Report

Say what you searched for, which rules you added or confirmed, the release build you ran, and what you saw on the
device. Say what you did not test (other AGP or R8 versions, a customer app with its own rules).
