# SDK Time Control for Tests (debug builds only)

Debug builds of `clevertap-core` let a test move the SDK's clock. Moving it also re-checks running in-app **delay** (`delayAfterTrigger`) and **in-action** (`inactionDuration`) timers. A 20-minute campaign can be tested by raising the trigger and shifting the clock 20 minutes. This works on a stock BrowserStack device: no root, no adb shell, no proxy.

**Not in the published SDK.** The controls live in `clevertap-core/src/debug`. Maven Central gets only the release variant, which contains two things: an `SdkTimeSource` that returns real time and never reports a clock change, and the small `SdkClockChangeListener` interface.

## Shipping protections
Five layers stop this from reaching users. Any one of them is enough.

| Layer | What it does |
|---|---|
| Separate source sets | The controls exist only in `src/debug`. The release AAR is compiled from `src/release`, which has no control code at all. |
| Release AAR check | `verifyReleaseHasNoDebugTimeControl` opens the release AAR and fails if any control class, the Activity, the provider or the `clevertap-debug` link is inside. It runs after every `assembleRelease`, before every `publish*` task, in `check`, and as its own step in the CI release build (every PR to develop and master, and every master merge). |
| Publish guard | Any publish run that would also build the **debug** AAR stops before uploading, for example after someone switches to multi-variant publishing. |
| Runtime kill switch | Even if a debug SDK ended up in an app, the controls only work when the **app is debuggable**. Store builds never are, so there the saved clock is ignored, every link is refused, and errors are logged. |
| Loud warnings | Every debug-SDK app start logs a `!!! CleverTap SDK DEBUG BUILD ... must NEVER ship !!!` warning. While the clock is moved, each change logs an error, and the next app start shows a Toast. Building the debug AAR prints a Gradle warning. |

One consequence of the publish guard: a single Gradle run can't build everything and publish at the same time. `./gradlew build publish...` is refused because `build` includes the debug AAR. Publish in its own run.

## Getting it into the test app
Any app that depends on `project(":clevertap-core")` and is built as **debug** gets the controls automatically, through the core module's debug manifest and classes. For the sample app that means the **`localDebug`** build. Upload that APK to BrowserStack. The app must be debuggable (debug builds are), or the kill switch keeps the controls off.

An app using the Maven artifact never has the controls.

**A test app outside this repo.** Maven Central has only the release SDK, so take the debug AAR from a local build (`./gradlew :clevertap-core:bundleDebugAar` produces `clevertap-core/build/outputs/aar/clevertap-android-sdk-debug-<version>.aar`). Use it for the debug build only:
```kotlin
dependencies {
    debugImplementation(files("libs/clevertap-android-sdk-debug-<version>.aar"))
    releaseImplementation("com.clevertap.android:clevertap-android-sdk:<version>")

    // A local AAR brings none of the SDK's own dependencies, so the debug build has to add them. Without them the SDK
    // fails to start (for example, it needs ProcessLifecycleOwner from lifecycle-process). Use the versions listed in
    // the <dependencies> of the release POM for the same SDK version on Maven Central.
    debugImplementation("androidx.appcompat:appcompat:<version>")
    debugImplementation("androidx.recyclerview:recyclerview:<version>")
    debugImplementation("androidx.swiperefreshlayout:swiperefreshlayout:<version>")
    debugImplementation("androidx.lifecycle:lifecycle-process:<version>")
    debugImplementation("androidx.work:work-runtime:<version>")
    debugImplementation("com.android.installreferrer:installreferrer:<version>")
}
```

## Code API: `CleverTapDebugTime`
For the test app's own code. It does exactly what the links below do: saves the setting, re-checks running in-app timers, logs loudly, and respects the kill switch.

Call it **only from `src/debug` or `androidTest`**. The class doesn't exist in the release SDK, so a reference in `src/main` breaks the app's release build. That's deliberate, so no call can reach a store build.

| Method | Effect |
|---|---|
| `currentTimeMillis(): Long` | The SDK's current time (device time when nothing is moved) |
| `isClockMoved(): Boolean` | True while shifted or frozen |
| `setTime(epochMillis: Long)` | Jump to that time; it keeps running |
| `shift(millis: Long)` | Move forward, or back if negative |
| `shift(amount: Long, unit: TimeUnit)` | e.g. `shift(20, TimeUnit.MINUTES)` |
| `shift(duration: Duration)` | Kotlin only, e.g. `shift(20.minutes)` |
| `freeze()` / `freeze(atEpochMillis: Long)` | Stop the clock now, or at that time |
| `unfreeze()` | Run again from where it was frozen |
| `reset()` | Back to device time. Call it at the end of every test. |
| `describe(): String` | One line of state, for logs and assertion messages |

```kotlin
// src/debug/.../TimeTestHooks.kt in the test app
CleverTapDebugTime.shift(20.minutes)   // the delayed in-app fires now
// wait for the in-app to appear (for example with Espresso or UI Automator), then:
CleverTapDebugTime.reset()
```
```java
CleverTapDebugTime.shift(20, TimeUnit.MINUTES);
// wait for the in-app to appear, then:
CleverTapDebugTime.reset();
```
Don't call `reset()` straight after `shift(...)`. The timer re-check runs on a background thread after `shift` returns. If `reset()` gets there first, the re-check reads device time, and the in-app waits for the real remaining delay instead of firing.

- **Disabled app:** if the app isn't debuggable, every method that moves the clock throws `IllegalStateException`, so a test can never silently carry on with real time.
- **Timer re-check timing:** timers are re-checked on a background thread right after the call returns, so wait for the UI (for example, wait for the in-app view) rather than asserting instantly.

## Commands
Send a VIEW link: `clevertap-debug://time/<command>?<params>`

| Link | Effect |
|---|---|
| `clevertap-debug://time/status` | Show the current state (Toast + logcat) |
| `clevertap-debug://time/set?epochMs=1767225600000` (or `epochSec=`) | Jump the SDK clock to that time; it keeps running from there |
| `clevertap-debug://time/shift?ms=-60000` | Move the SDK clock back 60 s (positive = forward) |
| `clevertap-debug://time/shift?days=1&hours=2&min=30&sec=5` | Units add up: `ms`, `sec`, `min`, `hours`, `days` |
| `clevertap-debug://time/freeze` (optional `epochMs`/`epochSec`) | Stop the SDK clock now, or at that time |
| `clevertap-debug://time/unfreeze` | Clock runs again from where it was frozen |
| `clevertap-debug://time/reset` | Back to real time |

- **Persistence:** settings are saved and survive an app restart. Call `reset` at the end of each test. While a setting is active, startup logs a warning under the `CleverTapDebugTime` tag.
- **Errors** (unknown command, bad number) change nothing. They show `CleverTap time error: ...` instead.

### Appium (works on BrowserStack)
```java
driver.executeScript("mobile: deepLink", Map.of(
    "url", "clevertap-debug://time/shift?min=20",
    "package", "com.clevertap.demo"));
```
Local adb equivalent:
```
adb shell am start -a android.intent.action.VIEW -d "clevertap-debug://time/shift?min=20" com.clevertap.demo
```

The link is handled by a no-UI Activity that runs in its own task and closes at once:
- it doesn't bring a backgrounded app to the front
- it isn't tracked as a screen
- the link isn't sent to CleverTap as a deep-link event

The result appears as a Toast, which Appium can read with `//android.widget.Toast`.

## How in-app timers react
Timers wait on real elapsed time, so on every clock move (`set`, `shift`, `freeze`, `unfreeze`, `reset`) the SDK re-checks each **running** timer against the new clock:

| Situation | Result |
|---|---|
| App in foreground, clock moved past the timer's end | The in-app fires right away (delay: shown; in-action: fetched and shown) |
| App in foreground, clock moved but time is still left | The timer keeps going with the time left on the new clock |
| Clock moved back | The timer waits longer: the time already waited is recalculated on the new clock |
| App in background | Nothing fires. On return the SDK subtracts the time away (on the SDK clock); if none is left the in-app is **discarded**, not shown |

Freezing the clock doesn't pause timers that are already running; they keep counting real time. Use `shift` to end a wait.

## What moves with the SDK clock
**Follows the clock:** everything that reads the SDK's `Clock`, plus session and in-app timing:
- session timeout and last-seen time
- in-app TTL and the default TTL, daily caps and impression counts, and delayed in-app storage
- the background-return check above
- the user event log (first and last time an event happened), and the local cache sync check
- queue `created_at` and the 5-day stale purge; mute expiry
- inbox and fetch throttles

**Deliberately unchanged:** everything sent to the backend stays on device time (`Clock.REAL`):
- the event timestamp `ep`, on queued events and on content-fetch and inbox v2 fetch and delete requests
- the session id `s`, and the last session epoch behind `lsl`
- the request timestamp in the API header

So a clock shift never sends events dated in the future or past.

## Recipes
**Delayed in-app (20 min delay)**
1. Raise the trigger event
2. `shift?min=10`, then `shift?min=10` again (two shifts keep the session alive; see the note at the end)
3. Expect the in-app right after the second shift

**Part of the delay**
1. Raise the trigger event
2. `shift?min=19`
3. Expect the in-app about 1 min later

**In-action campaign (10 min of no action)**
1. Raise the trigger event and do nothing else
2. `shift?min=10`
3. Expect the in-app fetched and shown

**Discarded when the app was away too long**
1. Raise the trigger event
2. Background the app (Appium `background_app`)
3. `shift?min=25`. This doesn't open the app.
4. Reopen the app: expect no in-app

**Resumes with the time left**
1. Raise the trigger event
2. Background the app
3. `shift?min=15`
4. Reopen the app, then `shift?min=5`: expect the in-app now

**New session without waiting 20 min**
1. Background the app
2. `shift?min=21`
3. Reopen the app: expect a new session, so session-based caps reset and App Launched fires again

**Daily cap rollover**
1. Show the capped in-app until the cap is reached
2. `shift?days=1`
3. Trigger again: expect the in-app to show

**Expired TTL**
1. Load the in-apps
2. `shift?days=3` (the default TTL is 2 days)
3. Trigger: expect no in-app

Always finish with `reset`.

**Shifting from the foreground.** If you shift by more than 20 min while the app is in the foreground, the app's next resume can start a new session. The link briefly pauses the current screen, and the shifted time then counts as time away. If a test must stay in one session, keep each foreground shift under 20 min (several shifts are fine). Shifting while the app is backgrounded has the same limit: everything you shift while it is away counts as time away, so keep the total under 20 min (the "New session" recipe uses this on purpose, with 21 min).
