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
- "`getCoreState()` became final / `Var(CTVariables)` removed": documented in `docs/KotlinMigrationPublicSurface.md` (that file is NOT in the 9.0.0 checkout: if it is absent on the PR head, treat this as unverified and check the changelog instead).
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
