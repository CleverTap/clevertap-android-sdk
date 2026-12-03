# False positives and over-claims already seen

Check these before reporting. Source: past reviews, where each was refuted or narrowed after
reading the code. Read the real file again; this list is a prompt to be careful, not an excuse to skip.

## Refuted (do not report)
- "Discarded `getTitle()` call is dead code": it sets `notifTitle` used by `setContentTitle`. A result-discarded call may still set state.
- "Race creating DBAdapter": `DBManager.loadDBAdapter` is `@Synchronized`.
- "Concurrent mutation of `_jsonDescription`": only writer runs on a freshly created instance.
- "`initDeviceID` can return null": every branch returns non-null.
- "CME in `setNotificationHandler` loop": any missed instance registers itself in `instanceWithConfig`.
- "Break in push-templates / missing Signed Call versions": same on released 8.6.0 or already baselined. Not a regression.
- "`getCoreState()` became final / `Var(CTVariables)` removed": documented in `docs/KotlinMigrationPublicSurface.md` (that file is on branch `feat/kotlin-migration`, not on `develop`).
- Nullability-annotation comments after the author removed the annotations in a later commit: re-read the head.
- RN: number `2` becomes `2.0` (it does not, `numberToString` writes `2`); undefined props crash on new arch (JSI maps to null).
- Cordova: `CDVAppDelegate` collisions with cordova-ios 8 (none implemented); cold-start URL swizzle outside `autoIntegrate`.
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.

## Narrowed (report only the narrowed form)
- Live Update analytics when `notify()` is dropped: `isNotificationChannelEnabled` already returns false for a missing channel; only the null-channelId edge remains.
- Duplicate Viewed on merge: code-true but depends on host re-bind; it is a contract decision.
- "Re-parses three fields": only `progress` was re-parsed.
- `customSdkVersions` HashMap "crash": only the first insert of a key can race and the CME is swallowed by `catch (Throwable)`.
- GAID on serial queue: only first launch with `useGoogleAdId=true`.
- Global lock deadlock: no re-entrant lookup found in construction. Main-thread build: old code also built on main.
- Cap items (ND) that mirror in-app behaviour are by design; list as a team question.

## Process lessons
- Re-read the PR head after author pushes (1163's comments became obsolete).
- Check existing bot/human comments first (1166: 3 of 4 findings were already commented).
- Findings that also exist on the released tag are pre-existing, not regressions.
- Do not claim device behaviour without a device run; write it under "Not verified".
- A claim from an AI ticket suggestion or a teammate ("close DB in finally", "prefs persist so kill needs no handling") is a hypothesis; several were wrong.

## Phase 6 specifics (added 2026-12-02, checked in code at `release/core_9.0.0`)
- "Session timeout is fixed at 20 minutes": by design (`Constants.SESSION_LENGTH_MINS = 20`, used in `SessionManager.checkTimeoutSession`). Do not file "make it configurable". Report only a PR that changes what a session resets.
- "Offline events older than 5 days are dropped": by design (`EventDAOImpl.DATA_EXPIRATION`, `cleanupStaleEvents` at DB load). Report only a PR that changes the rule, or a new timestamp that feeds it.
- "Events have no unique id, so retries double count": true in the client (`ep` only, no uuid) and the queue is at-least-once by design. Report only a NEW count-sensitive event path, and label it QUESTION "server dedup not verified".
- "`Int` epoch seconds will overflow in 2038" for `SessionManager` session id and `NetworkRepo.getFirstRequestTs()`: PRE-EXISTING. Report only new code that copies it.
- "Opted-out user still sends": handshake, `FETCH_EVENT` and `DEFINE_VARS_EVENT` skip `EventMediator.shouldDropEvent` on purpose. Ask product, do not assert.
- "GAID used for the device id": `DeviceInfo.fetchGoogleAdID` already falls back to a random UUID for limited tracking or an all-zero id. Only a change to that logic, or a new use of the id, is in scope. The `__g` prefix id is existing design.
- "Header is built at send time, so user B's header can go with user A's events": true in the code (`QueueHeaderBuilder.buildHeader` inside `NetworkManager.sendQueue`), but `LoginController.asyncProfileSwitchUser` flushes both groups synchronously (`isUserSwitchFlush = true`) before the reset. The gap is rows that fail to send in that flush (offline, non-200): not verified. Report only if the PR bypasses or reorders that flush.
- "Ad-hoc fingerprinting by a new header field": QUESTION for product, never a defect.
