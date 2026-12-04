# SDK Time Control for Tests (debug builds only)

Debug builds of `clevertap-core` let a test move the SDK's clock. Moving it also re-checks running in-app **delay** (`delayAfterTrigger`) and **in-action** (`inactionDuration`) timers. A 20-minute campaign can be tested by raising the trigger and shifting the clock 20 minutes. This works on a stock BrowserStack device: no root, no adb shell, no proxy.

**Not in the published SDK.** The controls live in `clevertap-core/src/debug`. Maven Central gets only the release variant, which contains two things: an `SdkTimeSource` that returns real time and never reports a clock change, and the small `SdkClockChangeListener` interface.
- `verifyReleaseHasNoDebugTimeControl` fails the build if anything else from the controls, or their Activity or provider, appears in the release AAR.
- It runs before every `publish*` task and as part of `check`.

## Getting it into the test app
Any app that depends on `project(":clevertap-core")` and is built as **debug** gets the controls automatically, through the core module's debug manifest and classes. For the sample app that means the **`localDebug`** build. Upload that APK to BrowserStack.

An app using the Maven artifact never has the controls.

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

**Deliberately unchanged:**
- the event timestamp `ep` sent to the server
- the request timestamp in the API header

Changing these would send events dated in the future or past to the backend.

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

**Shifting from the foreground.** If you shift by more than 20 min while the app is in the foreground, the app's next resume can start a new session. The link briefly pauses the current screen, and the shifted time then counts as time away. If a test must stay in one session, either keep each shift under 20 min (several shifts are fine) or shift while the app is backgrounded.
