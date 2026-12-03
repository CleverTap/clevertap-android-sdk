# Phase 4 false positives and over-claims

Check these before reporting. Source: past reviews, where each was refuted or narrowed after reading the code.
Read the real file again; this list is a prompt to be careful, not an excuse to skip.

## Refuted or narrowed in past reviews (kept because they touch lifecycle, state and bad input)
- "Concurrent mutation of `_jsonDescription`": the only writer runs on a freshly created instance.
- "`initDeviceID` can return null": every branch returns non-null.
- "CME in `setNotificationHandler` loop": any missed instance registers itself in `instanceWithConfig`.
- "`customSdkVersions` HashMap crash": only the first insert of a key can race, and the CME is swallowed by `catch (Throwable)`.
- Duplicate Viewed on merge: code-true but depends on host re-bind; it is a contract decision (list as a question).
- Live Update analytics when `notify()` is dropped: `isNotificationChannelEnabled` already returns false for a missing channel; only the null-channelId edge remains.
- Nullability-annotation comments after the author removed the annotations in a later commit: re-read the head.
- RN: number `2` becomes `2.0` (it does not, `numberToString` writes `2`); undefined props crash on the new arch (JSI maps to null).
- Cordova: `CDVAppDelegate` collisions with cordova-ios 8 (none implemented).

## Phase 4 specific (verified in the 9.0.0 era checkout unless marked)
- **A process-death test that used `am kill` with the app in the foreground proves nothing.** `am kill` does nothing to a foreground process (run on an emulator: same pid). A "no crash after kill" claim needs HOME first. Also `am force-stop` and "Don't keep activities" are not full process death.
- **Robolectric `recreate()` is not process death.** Do not claim a restore bug as "reproduced" from it; label it Not verified.
- **"The SDK should chain the host's `UncaughtExceptionHandler`" is not a finding here:** no `UncaughtExceptionHandler` exists in `clevertap-core/src/main`. Report only a PR that adds one.
- **"`Task` catches only `Exception`, so every `Error` kills the SDK" is too strong.** Many sites already catch `Throwable` (for example in `InAppController.kt`). Whether an `Error` in a `submit`-ed task is lost and wedges a flag is not confirmed: write it as a question tied to one named busy flag.
- **Inbox `Bundle` cloning is small today.** `CTInboxActivity` clones `config` and `styleConfig` per tab fragment; with small parcelables this is MEDIUM at most. It becomes MAJOR only if a list or HTML is added.
- **`ProcessLifecycleOwner` depends on `androidx.startup`:** it matters only if the host removes `InitializationProvider`. Keep it QUESTION/MEDIUM, never MAJOR.
- **Missing `onTrimMemory` is PRE-EXISTING (JO-7)** unless the PR adds a new unbounded cache or changes it.
- **A host callback without a local try/catch is not automatically a bug.** Check the caller up the stack first (`InAppController.kt` ~396 and ~1337 have no try/catch at the call line).
- **A leak claim needs the holder and its lifetime.** `Activities:` read without a GC can be garbage not yet collected; only growth over repeated cycles counts. LeakCanary reports for the sample app are not SDK leaks.
- **Items from a teammate or ticket suggestion** ("close the DB in finally", "prefs persist so kill needs no handling") are hypotheses; several were wrong.

## Process lessons
- Re-read the PR head after author pushes.
- Check existing bot/human comments first.
- Findings that also exist on the released tag are pre-existing, not regressions.
- Do not claim device behaviour without a device run; write it under "Not verified".
