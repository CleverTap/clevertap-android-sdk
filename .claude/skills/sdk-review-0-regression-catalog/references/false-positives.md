# Phase 0 (regression catalog) false positives and over-claims already seen

Check these before reporting. Source: past reviews, where each was refuted or narrowed after reading the code. Read the real file again; this list is a prompt to be careful, not an excuse to skip.

## Refuted (do not report)
- A regex hit alone. A pattern in `catalog_scan.py` section A proves nothing until you read the code and the guard around it.
- "Race creating DBAdapter": `DBManager.loadDBAdapter` is `@Synchronized`.
- "Concurrent mutation of `_jsonDescription`": only writer runs on a freshly created instance.
- "`initDeviceID` can return null": every branch returns non-null.
- "CME in `setNotificationHandler` loop": any missed instance registers itself in `instanceWithConfig`.
- "Break in push-templates / missing Signed Call versions": same on released 8.6.0 or already baselined. Not a regression.
- "`getCoreState()` became final / `Var(CTVariables)` removed": the old list said this is documented in `docs/KotlinMigrationPublicSurface.md`, which is absent in the 9.0.0 checkout. Compare the changelog and the old tag instead.
- Cordova: `CDVAppDelegate` collisions with cordova-ios 8 (none implemented); cold-start URL swizzle outside `autoIntegrate`.
- A tool result you did not run. `apiCheck`, `apiInteropCheck`, `consumerLinkCheck` do not exist on develop today (they come with the Kotlin migration); never write that they passed unless you ran them.

## Looks like a regression, is fine here (phase 0)
- A fix that is "missing" in a sibling class when every caller of the sibling runs on one thread (verify each caller). Example: first calls to `CTExecutors.postAsyncSafelyTask(tag)` for the default tag happen during construction; treat it as a candidate (see `catalog.md` CAND-1), not a regression.
- `CleverTapInstanceStore.getOrCreate` is the FIXED shape of F-CHECK-THEN-CREATE (ConcurrentHashMap fast path plus `synchronized` create). Do not report it as an open check-then-create.
- `CleverTapInstanceStore.replaceAll` (`clear()` then `putAll()` under `synchronized(this)`) with lock-free readers: a real half-open fix (checklist W0-4) but the store is an `internal object` and `replaceAll` is a test/internal entry. MINOR if only tests call it (check with `grep`).
- A "reintroduced" bug that is identical on the released tag: label PRE-EXISTING, not "Regression of <ID>".
- A changed `lint-baseline` or detekt config after a tool upgrade (a regenerated baseline) is fine; only a new entry for code the PR itself wrote is a finding.
- Missing guard test for a pure refactor, docs or build-config change: no behaviour to test.

## Narrowed (report only the narrowed form)
- Live Update analytics when `notify()` is dropped: `isNotificationChannelEnabled` already returns false for a missing channel; only the null-channelId edge remains.
- Duplicate Viewed on merge: code-true but depends on host re-bind; it is a contract decision.
- `customSdkVersions` HashMap "crash": only the first insert of a key can race and the CME is swallowed by `catch (Throwable)`.
- Global lock deadlock: no re-entrant lookup found in construction. Main-thread build: old code also built on main.
- Cap items (ND) that mirror in-app behaviour are by design; list as a team question.

## Process lessons
- Re-read the PR head after author pushes (1163's comments became obsolete).
- Check existing bot/human comments first (1166: 3 of 4 findings were already commented).
- Findings that also exist on the released tag are pre-existing, not regressions.
- Do not claim device behaviour without a device run; write it under "Not verified".
- A claim from an AI ticket suggestion or a teammate ("close DB in finally", "prefs persist so kill needs no handling") is a hypothesis; several were wrong.
- Candidates in `catalog.md` "CATALOG-ADD candidates" are not approved facts. Say "candidate" in the report.
