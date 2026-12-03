# False positives for Phase 7 (unit tests)

Check these before reporting. Each item was refuted, narrowed or is a known trap in this repo. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a re-check of the SDK source.

## Do not report (tests)
- "Test calls the helper, not the real call site" when the call site is already covered by another test you can name. Show the test, then drop.
- "No test" for a pure refactor with unchanged behaviour, or for a branch that an existing test already reaches (grep the class name in `src/test`).
- `Thread.sleep` in a test that only waits out an injected fake clock or a UI idle loop with no second thread. It is a MINOR style point, not a race barrier (2026-12-02). Today 5 `Thread.sleep` calls sit in `src/test` (`ActivityLifeCycleManagerTest`, `InAppStoreTest`, `CtApiTest`, `SessionManagerTest`, `DatabaseAccessBenchmarkTest`): judge only NEW ones.
- `mockkStatic` with no `unmockk*` in a file the PR did not touch. 30 of 59 files that use `mockkStatic` have none today (2026-12-02): PRE-EXISTING, never above MEDIUM, never a blocker. Block-form `mockkStatic(X::class) { ... }` and `clearAllMocks`/`unmockkAll` in `@After` also count as cleanup.
- `@Ignore` that already exists. 15 exist, all with a reason string (2026-12-02). Judge only the added ones; compare the count head vs base.
- `@Config(sdk = [33])` in a test whose branch is not API-dependent. A high pin alone is not wrong; the default is API 29 (`test_shared/robolectric.properties`). Report only when the branch depends on the API level and the low case is missing.
- "Robolectric 4.9 is old" as a finding in an unrelated PR. It goes under Not verified (API 34-37 not unit-tested), at most as a QUESTION.
- "androidTest never runs in CI" as a defect of this PR. It is repo-wide and PRE-EXISTING; only ask who ran the test when it is the sole guard of a fix.
- `MockCTExecutors` in a plain logic test. It makes executors inline on purpose. It is only a problem when the test claims to prove a race.
- Coverage numbers (Jacoco/Sonar) as proof either way. Context only.

## Refuted before (tests and review claims)
- "Discarded `getTitle()` call is dead code": it sets `notifTitle`. A discarded call may still set state; so a test asserting on the state is right.
- "Race creating DBAdapter": `DBManager.loadDBAdapter` is `@Synchronized`. A race test aimed at it must target the real unsynchronised path, otherwise it proves nothing.
- "CME in `setNotificationHandler` loop": any missed instance registers itself in `instanceWithConfig`.
- "`getCoreState()` became final / `Var(CTVariables)` removed": documented in `docs/KotlinMigrationPublicSurface.md` (that file is on branch `feat/kotlin-migration`, not on `develop`); no test needed.
- Nullability-annotation comments after the author removed the annotations in a later commit: re-read the head.

## Narrowed (report only the narrowed form)
- "Test only checks a mock was called": narrow to the exact missing state assertion; some interface tests (`INotificationRenderer`) are legitimately interaction tests.
- "Race in a map or counter": check for a lock, a single writer or a swallowed exception first; test the real window, not the whole class.

## Process lessons
- Re-read the PR head after the author pushes; check existing bot and human comments first.
- Do not claim device behaviour without a device run; put it under Not verified.
- A claim from an AI ticket suggestion or a teammate is a hypothesis; several were wrong.
