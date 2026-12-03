# Phase 7 checklist: are the tests proper and useful

## Can it fail?
- Fails on the old code? Example trap: `KeyStore.class.classLoader` is null on the JVM, so `?.` yields null and `assertNull` always passes. [1116 #4]
- Asserts the outcome (state, queue contents, return value), not just that a mock was called.
- Uses the real production path, not a hand-built object that bypasses the faulty code.

## Wiring
- Removing the call in `instanceWithConfig`/`CleverTapFactory`/`PushProviders` turns something red. [1115 #4]
- Interface/default-method behaviour tested via a real implementer (`INotificationRenderer.setActionButtons`), including `onNewToken(token, null)`-style null paths. [1162 #4, 1163]

## Risk match
- Race: latch + N threads + exact assertion, repeated; or an instrumentation test (an `androidTest` class, see the androidTest section below).
- Lifecycle: `ActivityScenario.recreate()`, activity started with no extras (negative test: `CTInboxActivity` without `configBundle`), restore after missing in-memory data. Robolectric cannot do real process death/Binder limits: require a device recipe.
- Persistence: failure injection (decrypt fails, SQLite throws) leaves data consistent; round-trip `toJSONString()` -> constructor; migration idempotent.
- Compat: API-level branches (`@Config(sdk = [23])`), absent optional class, old WorkManager path.
- Analytics: assert exact events queued once (rotation, restore, second delivery path), no event when nothing shown.
- Boundary: empty, null, huge, wrong type, duplicate, concurrent.

## Determinism and isolation
- `MockCTExecutors` (or inline executors) for logic tests; no `Thread.sleep` for sync (use latch/`advanceUntilIdle`); coroutine tests with `runTest` and injected dispatchers.
- Static/shared state reset in `@After` (`CoreMetaData` statics, singletons, `mockStatic` closed, `CleverTapAPI` instance maps). [1115 #9]
- No order dependence; no real clock/network; no file leftovers.

## Quality
- Test name states condition and expectation; one reason to fail; arrange-act-assert visible.
- Over-mocking that mirrors the implementation line by line is a MINOR: prefer fakes or real small objects (small fakes/helpers, shared ones go to `test_shared`).
- Setup duplicated across files: move to `test_shared`.
- Test code compiles for both debug/release unit-test variants (`onlyEnableUnitTestForTheTestedBuildType=false` is set so CI runs release too).

## Coverage of the diff
- Each new branch has a test or an explicit "not covered because ...". Jacoco/Sonar numbers are context, not proof.
- New public API has a test from the Java side if wrappers call it.

## CI
- Workflow files: `.github/workflows/on_pr_from_task_to_develop.yml`, `.github/mini_flows`. Confirm the PR's base triggers them; detekt `ignoreFailures = true`; lint `abortOnError false`.
- State exactly which tests were run by whom (CI / reviewer / not run).

## Added from web best practices (2026-12-02)
Counts below were re-measured on the SDK source at this date. Re-count if the repo moved on.

### Race and flaky tests
- [ ] New race or concurrency test that uses `Thread.sleep` as the barrier = MEDIUM (a sleep only hopes the other thread is done). Use `CountDownLatch`/`CyclicBarrier` with a timeout, or Awaitility. Check: `git diff <base>...<head> -- '*/src/test/*' '*/src/androidTest/*' | grep -n 'Thread.sleep'`. Today: 5 in `src/test` (`ActivityLifeCycleManagerTest`, `InAppStoreTest`, `CtApiTest`, `SessionManagerTest`, `DatabaseAccessBenchmarkTest`) and 5 in `src/androidTest` (`WorkManagerAccessorInstrumentationTest`, `AndroidInstrumentedDatabaseBenchmarkTest`). Sleep that only waits out a fake clock is fine. Source: https://testing.googleblog.com/2016/05/flaky-tests-at-google-and-how-we.html (page body did not load; low confidence).
- [ ] Race test that runs the racy section once, with no loop and no real second thread, is the "no-op detector" case = MEDIUM. Look for `repeat(N)`/a loop plus a latch that releases N threads together. `MockCTExecutors` (`clevertap-core/src/test/java/com/clevertap/android/sdk/task/MockCTExecutors.kt`) runs tasks inline, so it cannot prove a race.
- [ ] New `@Ignore` = MEDIUM when it has no reason string or no ticket id. Today: 15 `@Ignore` in the repo, all with a reason text, only one with an `SDK-` id, so judge only NEW ones. Count: `git grep -c '@Ignore' <base>` vs `<head>`. Phase 10 prints the same count; do not report it twice.
- [ ] Soak new concurrency tests: run the new class 20 times (`for i in $(seq 20); do ./gradlew :clevertap-core:testDebugUnitTest --tests '*<Name>*' --offline -q || break; done`). A pass on the first run says little. Report as "soaked 20x" or "not soaked".

### Static and global mock state
- [ ] Every `mockkStatic`/`mockkObject` must be undone: `unmockkStatic`/`unmockkObject`/`unmockkAll` in `@After`, or the block form `mockkStatic(X::class) { ... }`. Check: `grep -c mockkStatic <file>` vs `grep -cE 'unmockk(Static|All|Object)' <file>`. Today: 385 `mockkStatic` calls in 59 files; 30 of those files have no `unmockk*` at all (for example `AnalyticsManagerTest`, `InAppFCManagerTest`, `CleverTapFactoryTest`). Those 30 are PRE-EXISTING. Raise MEDIUM only for a NEW or CHANGED test file that adds one without cleanup. Source: https://developer.android.com/training/testing/fundamentals/test-doubles .
- [ ] Order-dependence symptom: the new test passes alone and fails in the full module run. Re-run the whole class list once (`--tests '*.sdk.*'`) when the PR adds `mockkStatic`.

### Robolectric and API levels
- [ ] Robolectric is `4.9` (`gradle/libs.versions.toml`), compileSdk is 37. API 34-37 behaviour is not unit-tested. List it under Not verified when the PR touches API-dependent code; do not demand a bump in an unrelated PR (MINOR QUESTION at most). Source: https://robolectric.org/ .
- [ ] New test pins one high `@Config(sdk = [33])` (or `TIRAMISU`) for an API-dependent branch: MEDIUM unless a low-API case (23-29) also exists for the same branch. Today `sdk = [33]` is in 5 files (`InboxDeleteCoordinatorTest`, `InboxFetchCallTest`, `InboxDeleteCallTest`, `CtApiTest`, `CtApiInboxFetchTest`). `test_shared/robolectric.properties` sets `sdk=29` as the default and one file pins `sdk = [23]` (`NetworkMonitorTest`), so a high pin alone is not wrong. `commons.gradle` sets `testOptions.targetSdk = 23`.
- [ ] Robolectric cannot prove: `WebView` (`CTInAppWebView`), edge-to-edge and window insets, PiP/PIP views, real process death, Binder size limits. A fix for one of these with only a Robolectric test = MEDIUM; ask for a device recipe or an `androidTest` and put the claim under Not verified. Layout-qualifier tests (`qualifiers = "sw400dp"`) are fine for size classes. Source: https://developer.android.com/training/testing/local-tests/robolectric .

### androidTest reality
- [ ] `src/androidTest` has 4 tracked Kotlin test files (`WorkManagerAccessorInstrumentationTest`, `PIFlushWorkInstrumentationTest`, `AndroidInstrumentedDatabaseBenchmarkTest`, `CTPushAmpWorkerInstrumentationTest`). `grep -rnE 'connected|androidTest|emulator' .github` finds nothing, so no workflow runs them. A fix whose only guard is an `androidTest` (for example a new `*InstrumentationTest` added by the PR) must say who ran it and on which API level. Otherwise it is documentation, not a guard = MEDIUM. Label the missing CI job PRE-EXISTING.
- [ ] Rotation/lifecycle: `ActivityScenario.recreate()` works in Robolectric and on device, but real process death needs a device (`adb shell am kill <pkg>`).

### R8 and release behaviour
- [ ] PR changes `consumer-rules.pro` or adds reflection/serialisation code, and no minified sample run is recorded = MEDIUM. The library AAR has `minifyEnabled false`, so unit tests never run R8. Accept: a note that the sample app was built with `isMinifyEnabled = true` and the feature ran. Source: https://developer.android.com/training/testing/fundamentals/strategies (release-candidate tests on a minified build).

### Mutation evidence
- [ ] For a fix PR, record red/green of one real revert of the production hunk (Method step 2). For a class with more than about 150 changed lines, a one-off PIT run may be suggested as a QUESTION (never a defect, never blocking). Android plugin: `pl.droidsonroids.pitest`; Kotlin noise needs Arcmutate and its Android support is unconfirmed. No mutation tooling exists in the repo. Source: https://pitest.org/quickstart/basic_concepts/ .

### Test doubles, deps, accessibility
- [ ] Prefer a fake over a mock for storage and network ports (`DBAdapter`, `NetworkManager`) when the test asserts final state. MINOR. Shared helpers live in `test_shared`.
- [ ] Test dependency far behind the compiler: `kotlin_test = "1.7.20"` and `awaitility = "4.1.0"` vs Kotlin plugin `2.2.10`; `commons.gradle` still passes `-noverify` (deprecated since JDK 13). Report only if the PR touches that line, MINOR, build-owner decision.
- [ ] New actionable SDK view (button, tab, close) with no `AccessibilityChecks.enable()` Espresso test and no `fontScale` test. Today there is none in the repo (`grep -rn 'AccessibilityChecks\|fontScale' */src/*test*` is empty). MINOR QUESTION only; do not demand a harness the repo does not have. Source: https://developer.android.com/training/testing/espresso/accessibility-checking .
- [ ] Test fixtures: a new reusable fake that sits in one test class should go to `test_shared`. MINOR QUESTION.
