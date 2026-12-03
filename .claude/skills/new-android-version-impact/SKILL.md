---
name: new-android-version-impact
description: Work out what a new Android version (a new API level, compileSdk or targetSdk bump) means for the CleverTap Android SDK, and test it. Use when asked to support a new Android version, bump compileSdk or targetSdk, or analyse behaviour changes.
---

# Impact analysis for a new Android version

The goal is a list of what the SDK must change, what to test, and what does not apply, each backed by the SDK code
and an official source. Do not copy a blog's list. Past analyses found that blogs repeat each other's mistakes.

## 1. Collect the changes from official sources

Use the Android developer pages for that version. Read all of them, and keep the two groups apart:

- **Behaviour changes for all apps.** They hit customers as soon as the OS ships, whatever their `targetSdk`.
- **Behaviour changes for apps targeting the new version.** They hit customers only when they raise `targetSdk`.
- **New features** the SDK could use, and **deprecated or removed APIs**. Compare the API diff of the old and the new
  platform (the API diff report on the Android developer site for that level), and compile with
  `-Xlint:deprecation` before and after to see new deprecation warnings.
- **Permissions**, and changes to notifications, broadcasts, foreground services, background work, networking, and
  loading code or native libraries.
- The same for the previous version if it was never analysed. Behaviour often starts one version earlier than the
  "targeting" page says.

For every item write the source link and the exact heading.

## 2. Check each item against the SDK code

For each change, search the modules and write the file and line, or "not used":

- Notifications and push: `NotificationManager`, channels, `PendingIntent`, `RemoteViews` (size limits),
  notification permission, full-screen or ongoing notifications.
- Background work: `WorkManager`, `JobScheduler`, alarms, services, broadcast receivers, `FirebaseMessagingService`.
- Screens: orientation locking, resizability and aspect ratio in in-apps, App Inbox and Display activities.
- Networking: cleartext HTTP (image downloads accept `http://`), certificates, local network.
- Reflection and dynamic code: reflection on final fields or platform APIs, `System.load`, native libraries (GIF
  support uses one), class loading.
- Storage and memory: SQLite, files, large bitmaps.
- Permissions the SDK or its sample declares.

Verdict per item:

| Verdict | Meaning |
|---|---|
| ACTION | The SDK code must change. Name the file. |
| TEST | The code looks fine, but the behaviour needs a device check. |
| NA | The SDK does not use it. Say how you know (search terms and modules). |

## 3. Toolchain

A new `compileSdk` can need a newer AGP, Gradle and Kotlin. Check this on a spike branch and record exact results,
not what the docs say. In the Android 17 work, for example, AGP 8.9.3 could not find the platform, AGP 8.13.2
built with a "tested up to" warning, and AGP 9.1.1 with Gradle 9.3.1 built clean. Re-measure for the new version.

Where a platform bump touches this repo:

- `android_compileSdk` in `gradle/libs.versions.toml`. The modules (`gradle-scripts/commons.gradle`) and `test_shared`
  read it.
- `sample/build.gradle` hardcodes `compileSdk` and `targetSdkVersion`. Raise them by hand.
- Library modules set no `targetSdk`. Only `testOptions.targetSdk = 23` in `commons.gradle`, for Robolectric.
- `instantapp/build.gradle.kts` also hardcodes `compileSdk` and `targetSdk`.
- `gradle.properties` has AGP 9 opt-outs (`android.builtInKotlin=false`, `android.newDsl=false`). Check whether
  the new AGP still honours them.
Also check what the new AGP writes into the AAR (see `dependency-upgrade`, section 3), because that decides whether
customers and the hybrid wrappers can still build.

## 4. Test

1. Raise `compileSdk` first, and run the unit tests. Robolectric and `targetSdk` for unit tests can break on a new AGP.
2. Raise the sample's `targetSdk` and run it on an emulator of the new version, and on the oldest version the SDK
   supports. A new-version emulator may not start on every machine. Ask the user to start it.
3. Test by area: push (`push-template-test`), in-apps and App Inbox (`verify-on-device`), permissions and the push
   primer, geofence if used, Live Updates, GIF and video.
4. Run with `StrictMode` on to catch main-thread work and leaks.
5. Hybrids: build an example app of each wrapper against the new SDK (`hybrid-sdk-impact`).
6. Failures that are old rules of the system, not the new version (for example the RemoteViews size warnings that
   have been in Android for years) are not blockers. Say which they are.

## 5. Output

One table: item, source link, SDK evidence (file and line or search), verdict, test result, owner. Keep the ACTION rows
at the top. Say what you could not verify (for example, a device you did not have). Do not publish to the wiki or
create tickets without asking the user.

## Principle

Change SDK code only when a real test fails at the sizes and settings the docs recommend. A behaviour that is only a
warning is a note, not a task.
