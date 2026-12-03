---
name: write-unit-tests
description: Write unit tests for the CleverTap Android SDK in the style this repo uses. Use when adding or fixing tests, when a PR needs tests, or when a test is flaky or passes without testing anything.
---

# Write unit tests

Tests live in `<module>/src/test`. Most of them are Kotlin. Run them with the `build-test-verify` skill.

## Pick the base

- Needs an Android `Context`, `Application` or resources, in `clevertap-core` or `clevertap-hms`: extend
  `BaseTestCase` (in `test_shared`, both modules depend on it). It sets up Robolectric (SDK 28, override with
  `@Config(sdk = [...])`), a test `Application`, a relaxed mock `CleverTapAPI` and a `CleverTapInstanceConfig`.
  Call `super.setUp()` if you override `setUp`.
- `clevertap-pushtemplates`: no `test_shared`. Use `@RunWith(RobolectricTestRunner::class)` and
  `@Config(sdk = [...])` (for example `Build.VERSION_CODES.S` for API 31 styling).
- `clevertap-geofence`: extend its own `com.clevertap.android.geofence.BaseTestCase` (Robolectric SDK 28).
- Pure logic with no Android classes: a plain JUnit class is faster, and about 40% of the core test files
  are written that way. Prefer it.
- Needs a real device or real SQLite behaviour: use `src/androidTest` (instrumentation). Only `clevertap-core`
  has one (files in `clevertap-core/src/androidTest/kotlin`).

## Naming

- Class: `<ClassUnderTest>Test.kt`.
- Method: both styles exist in `clevertap-core`. Backtick sentences are the most common
  (``fun `when config is null should throw`()``), and the style documented in `BaseTestCase` is
  `test_<method>_<condition>_<expectedBehavior>`. Follow the style of the file you are editing; use
  backtick sentences in a new file. `clevertap-geofence` tests use neither style consistently.

## Libraries

JUnit 4 (4.13.2), MockK (1.14.2), Robolectric (4.9), kotlinx-coroutines-test (1.7.3, core), Hamcrest (3.0),
kotlin-test, JSONassert, work-testing, and Awaitility (4.1.0, geofence only); versions are in
`gradle/libs.versions.toml`. Do not add Mockito, Truth, Turbine, AssertJ or JUnit 5.
For assertions in new tests use `kotlin.test` (`assertEquals`, `assertNull`, `assertFailsWith`). Use Hamcrest only for
`samePropertyValuesAs` (the only matcher the unit tests need from it). Tests stay Kotlin. Same on `develop` today and
after the Kotlin migration (the Kotlin migration, not merged yet); there, ktfmt formats test files too (`ktfmtCheck`).

## Rules

1. Use MockK for mocks. Use `relaxed = true` only when the result does not matter to the test.
2. Do not use `Thread.sleep`. Use a `CountDownLatch` or Awaitility (used in the geofence tests) with a timeout.
3. A mocked executor never runs the task. If the test is about what the task does, use a real executor
   (and shut it down in `finally`).
4. No real network and no real account values.
5. Check the test can fail: break the code under test, or revert your fix, and see the test go red.
6. Do not leave `@Ignore` without a reason in a comment.
7. Test the changed behaviour, then the edge cases (null, empty, boundary, second call).

## Threading tests

For a race or duplicate-instance bug, start several threads behind one `CountDownLatch` so they run
together, then assert on the result. Run the test many times before trusting it.
