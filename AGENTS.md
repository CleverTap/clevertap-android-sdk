# AGENTS.md

CleverTap Android SDK. This is a public library that runs inside customer apps, so a mistake here
reaches every app that uses it. These rules are for AI coding agents and for people.
`CLAUDE.md` imports this file.

## Modules

| Module | What it is |
|---|---|
| `clevertap-core` | The SDK: events, user profile, in-app, inbox, push, network, database |
| `clevertap-pushtemplates` | Push templates (rating, timer, carousel and others) |
| `clevertap-geofence` | Geofence SDK |
| `clevertap-hms` | Huawei push |
| `sample` | Sample app. Flavor `local` uses the modules above, `remote` uses published artifacts, `staging` uses published artifacts from the Sonatype staging repo (pre-release check) |
| `instantapp`, `test_shared` | Instant app sample, shared test helpers (`BaseTestCase`) |

minSdk 23. compileSdk and the build tool versions (AGP, Gradle, Kotlin plugin) are in `gradle/libs.versions.toml`
and `gradle/wrapper/gradle-wrapper.properties`, so read them there. Apps that use the SDK only need compileSdk 35
(`aarMetadata.minCompileSdk` in `gradle-scripts/commons.gradle`). Java and Kotlin are mixed.
`CleverTapAPI.java` is the public entry point.

Module versions are the `clevertap_*_sdk` keys in `gradle/libs.versions.toml`. The sample `remote` and `staging`
flavors hard-code the published versions in `sample/build.gradle`; the release owner bumps them.

## Commands

Use JDK 17 (CI uses it). Run from the repo root, for the module you changed, not the whole project.

| Task | Command |
|---|---|
| Unit tests | `./gradlew :clevertap-core:testDebugUnitTest` |
| One test class | `./gradlew :clevertap-core:testDebugUnitTest --tests "*SomeTest"` |
| Lint | `./gradlew :clevertap-core:lint` |
| Detekt (Kotlin) | `./gradlew :clevertap-core:detekt` |
| Checkstyle (Java) | `./gradlew :clevertap-core:checkstyle` |
| Release AAR | `./gradlew :clevertap-core:assembleRelease` |
| Install the sample | `./gradlew :sample:installLocalDebug` |

Reports are in `<module>/build/reports/`. See "Reading build results" under Reference at the end of this file.

## Kotlin migration

- On `develop` today there is no `apiCheck`, `ktfmt` or API dump. `./gradlew tasks` shows what your branch has: once the Kotlin migration is merged, also run what it lists (for example `apiCheck`, `apiInteropCheck`, `detektRelease`, `ktfmtCheck`).
- New code is Kotlin: do not add new Java files. Tests use `kotlin.test`; Hamcrest only for `samePropertyValuesAs`.
- For a PR based on the migration branch, read `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## Before you finish

1. Run the unit tests of every module you changed.
2. Run lint, detekt and checkstyle for those modules. Detekt and checkstyle only report, they never
   fail the build, so open the report and check that the files you touched have no new warnings.
   Checkstyle reads Java files in `src/main` only. Detekt runs with `allRules`, so expect old findings and
   compare only the files you touched. Lint is set to a `lint-baseline.xml` per module, but no baseline file is committed, so it reports everything: compare only the files you touched.
3. Add a changelog entry for changes that SDK users can see: edit `templates/CT<MODULE>CHANGELOG.md`, then
   run `./gradlew copyTemplates` to regenerate `docs/` (never hand-edit `docs/`). The task also rewrites the
   root `README.md` and other `docs/` files, so check `git status` first and keep any edits you already
   have there; afterwards revert only the unrelated hunks the task produced. The `develop` to `master` PR fails unless `CHANGELOG.md`, `gradle/libs.versions.toml`, at least one of
   the four module changelogs in `docs/` and at least one in `templates/` changed whenever the `src/` folder of
   `clevertap-core`, `-pushtemplates`, `-geofence` or `-hms` changed. This is one check for the whole PR, not per module.
   `CTRENDERMAXCHANGELOG.md` and `CTXIAOMIPUSHCHANGELOG.md` exist but do not count. Do not write `${...}`
   in `templates/`: `copyTemplates` treats it as a placeholder.
4. Do not commit real values in `sample/src/main/AndroidManifest.xml` (account id, token, region, handshake domain).
   The file holds placeholders. The sample can also read real values from `local.properties`; keep them there.
5. Do not commit `local.properties`, signing files or tokens.

## Branches, commits and PRs

- Branch from `develop`: `task/SDK-1234/short-name` or `bug/SDK-1234/short-name`. The other accepted
  prefixes (`feat/`, `fix/`, `chore/`, `docs/`, `refactor/`, `test/`, `ci/` and more) are listed in
  `.github/workflows/on_pr_from_task_to_develop.yml`.
- **CI runs only for PRs into `develop` or `master`. For `develop` the branch name must start with an
  accepted prefix (`SDK-` is one). For `master` the head branch must be `develop`.** Other PRs get no lint, detekt, checkstyle, tests or build. For those, run the
  "Manually validate any branch" workflow.
- Recommended format for commit messages and PR titles: `type(SDK-1234): short description`, for example
  `fix(SDK-1234): short description`. History also has `task(SDK-1234):`, `SDK-1234:` and plain text. No CI
  enforces it. The types are listed under Reference at the end of this file.
- One logical change per PR. PRs are often squash-merged, so the PR title becomes the commit message.
- Release prep (version bump, changelogs, root `CHANGELOG.md`) usually lands on a `release/<module>_<version>`
  branch merged into `develop`. The release files check runs only later, on `develop` to `master`, so do those files first.
- No PR template or CODEOWNERS exists. A bot reviews PRs, and a PR comment containing `run test automation`
  starts UI automation, so do not put that phrase in a draft comment.

## Ask the user first

Do not do these without the user saying so in this session:

- Post comments or reviews on a PR or issue, or resolve review threads.
- Merge a PR, push to `develop` or `master`, force-push, or delete a branch.
- Release steps: version bumps, tags, publishing to Maven Central, GitHub releases (the `release` skill
  asks at every step).
- Commit or push the user's own uncommitted changes. Stage only what you changed.
- Commit `sample/src/main/AndroidManifest.xml` with real account values, `local.properties`, signing files or tokens.
- Change public API, licenses or dependencies' versions as a side effect of another task.

## Skills

Project skills are in `.claude/skills/`. Use the one that matches the task.

| Skill | Use when |
|---|---|
| `sdk-pr-review` | Reviewing a PR or a diff. Asks which phases to run (all, recommended, quick, or pick), then writes one report per phase |
| `sdk-review-<N>-…` | One review phase each (regression catalog, Kotlin, races, main thread, lifecycle, analytics, tests, size, release hygiene, network, storage, UI, device, performance, general, security, docs/API, architecture). `sdk-pr-review` runs them; each can also be used alone |
| `verify-on-device` | Checking UI, push or screen-size changes on an emulator or phone |
| `verify-no-behaviour-change` | Proving a cleanup or refactor changed nothing |
| `crash-repro-ticket` | Investigating a crash report and writing the ticket |
| `release` | Releasing a module (manual only, asks before each step) |
| `proguard-and-shrinking-check` | Reflection, optional dependencies, `getIdentifier`, new resources, or `consumer-rules.pro` and `keep.xml` changes |
| `public-api-check` | A change to a public class, a removed or renamed member, or a "no API change" claim |
| `hybrid-sdk-impact` | A change that Flutter, React Native, Cordova or .NET may feel (API, listeners, class names, minSdk, Kotlin, AGP) |
| `push-template-test` | Changing `clevertap-pushtemplates` or a notification layout, and firing a payload on a device |
| `dependency-upgrade` | Bumping a library, AGP, Gradle, Kotlin, compileSdk or minSdk |
| `new-android-version-impact` | Supporting a new Android version or bumping compileSdk or targetSdk |

## SDK rules

- Public API: `CleverTapAPI.java` and the public classes, listeners and config documented in `docs/` are used by
  customers. Do not change signatures, behaviour or defaults without discussion. `@RestrictTo(LIBRARY)` or
  `internal` means SDK-only. `@RestrictTo(LIBRARY_GROUP)` means our other modules (pushtemplates, geofence, hms)
  use it, so a change can break them. Hybrid SDKs also import some unannotated classes. If unsure, treat it as public and ask.
- Language level: code is built with Kotlin `languageVersion` and `apiVersion` 2.0, a Java 8 target, and
  `kotlin-stdlib` 2.0.10 for core (`gradle-scripts/commons.gradle`). Do not use newer Kotlin APIs or Java 9+ APIs.
  They compile locally but break customer apps.
- Threading: never do database, file or network work on the main thread. Background work goes through
  `CTExecutors` (`clevertap-core/src/main/java/com/clevertap/android/sdk/task/CTExecutors.java`;
  `postAsyncSafelyTask(tag)` runs tasks of one feature one after another). Database code is annotated
  `@WorkerThread`.
- Resources that code looks up by name (`getIdentifier`) are removed by strict resource shrinking unless
  they are referenced elsewhere or listed in `clevertap-core/src/main/res/raw/com_clevertap_android_sdk_keep.xml`.
- A layout that exists only in a qualified folder (for example `layout-sw600dp`) has no fallback on
  other screens. Check that the code only loads it on screens where it exists.

## What CI runs

| When | What |
|---|---|
| PR into `develop` (accepted branch name) | lint, detekt and checkstyle, then unit tests with JaCoCo, then the release AAR build |
| PR `develop` to `master` | The release files check first, then the same chain |
| After a merge into `master` | The same chain again |
| Manual: "Manually validate any branch" | Any of the above on any branch |

Lint, detekt and checkstyle report only. A green job does not mean zero warnings. Coverage is posted
as a PR comment with a 65% target.

## Known gotchas

- Lint sometimes crashes with an internal error (seen locally). Run it once more before assuming
  your change broke it.
- `sample` needs your own CleverTap account values in its manifest to run against a real account.
  Never commit them.
- A branch based on an old `develop` has older compileSdk, AGP and Gradle versions. Merge `develop` before building.

## Reference

### Reading build results

- A failing test is a failure. Fix it.
- Lint sometimes crashes with an internal error. Run it once more before treating it as a real failure.
- Do not clear old warnings in files you did not touch.
- One test method: `./gradlew :clevertap-core:testDebugUnitTest --tests "com.clevertap.android.sdk.SomeTest.methodName"`.
- Coverage target is 65% (overall and for changed files), shown in the PR comment:
  `./gradlew :clevertap-core:jacocoTestReportDebug -Pcoverage=true` (report in `reports/jacoco/`).

### Commit types

Format `type(SDK-1234): description`: imperative, no full stop, aim for 72 characters or fewer. One logical change per
commit; the PR title uses the same format.

Types: `feat`, `fix`, `refactor` (behaviour stays the same), `perf`, `test`, `docs`, `style` (formatting only),
`build` (Gradle, dependencies, versions), `ci` (workflows), `chore`, `revert`. `task` also appears in history. For a
`task/` branch use `feat`, `refactor` or `chore`; for a `bug/` branch use `fix`. Breaking change: put `!` after the type
or scope (`feat(SDK-1234)!: ...`) and say what breaks in the PR description. Revert: `revert(SDK-1234): ...`.

### PR description

Use the headings **Problem**, **Change**, **Testing**, **Ticket**, short and in plain English. Give exact results
(counts, versions), not just "tests pass". Check what will be pushed, not only the working tree:
`git diff origin/develop...HEAD` and `git log -p origin/develop..HEAD` (a secret removed in a later commit is still in
history). If CI will not run for the PR, say so and run the "Manually validate any branch" workflow (lint, detekt,
checkstyle and coverage tests are on by default; turn on `build_debug` and `build_release` for builds, and
`check_mandatory` for a release PR).

### Changelog format

Edit only `templates/`, then run `./gradlew copyTemplates`.

| Module | File you edit |
|---|---|
| Core | `templates/CTCORECHANGELOG.md` |
| Push Templates | `templates/CTPUSHTEMPLATESCHANGELOG.md` |
| Geofence | `templates/CTGEOFENCECHANGELOG.md` |
| HMS | `templates/CTHUAWEIPUSHCHANGELOG.md` |

- Core: newest version at the top under `## CleverTap Android SDK CHANGE LOG`, as `### Version 8.6.0 (November 10, 2026)`.
  Sections: `#### New Features`, `#### Improvements`, `#### Bug Fixes`, `#### Breaking Changes` (say what apps must do
  first; announce a removal in an earlier version), and an optional `#### Notes`. Entry:
  `* **Short Title:** What changed, in plain words, and what the app developer must do (if anything).`
- Push Templates: heading `## CleverTap Push Templates SDK CHANGE LOG`, sections `#### New Features`,
  `#### Enhancements`, `#### Bug Fixes`.
- Geofence and HMS: flat `* ` bullets under the `### Version x.y.z (date)` header, no sections, no bold title.
- Write for an app developer, not the SDK team. Name the exception or symptom for a crash fix. Say if apps must change
  something, and which apps are not affected. If the version header for the release already exists, add to it.
- Release PR (`develop` to `master`): root `CHANGELOG.md` gets a new `### <Month D, YYYY>` block with one link line per
  module released that day, such as `* [CleverTap Android SDK v8.6.0](docs/CTCORECHANGELOG.md).`, and the module version in
  `gradle/libs.versions.toml` changes. If the changes are only internal, add one honest line such as
  `Internal refactoring, no change for apps`. Do not invent a user-visible change.

### Unit tests

- Needs an Android `Context`, `Application` or resources, in `clevertap-core` or `clevertap-hms`: extend `BaseTestCase`
  (in `test_shared`). It sets up Robolectric (SDK 28, override with `@Config(sdk = [...])`), a test `Application`, a
  relaxed mock `CleverTapAPI` and a `CleverTapInstanceConfig`. Call `super.setUp()` if you override `setUp`.
- `clevertap-pushtemplates`: no `test_shared`. Use `@RunWith(RobolectricTestRunner::class)` and `@Config(sdk = [...])`.
- `clevertap-geofence`: extend its own `com.clevertap.android.geofence.BaseTestCase`.
- Pure logic with no Android classes: a plain JUnit class is faster, and about 40% of the core test files are written
  that way. Prefer it. Real device or real SQLite behaviour: `src/androidTest` (only `clevertap-core` has one).
- Name the class `<ClassUnderTest>Test.kt`. Follow the method-name style of the file you edit; use backtick sentences
  in a new file.
- Libraries (versions in `gradle/libs.versions.toml`): JUnit 4, MockK, Robolectric, kotlinx-coroutines-test, kotlin-test,
  Hamcrest (only `samePropertyValuesAs`), JSONassert, work-testing, and Awaitility (geofence only). Do not add Mockito,
  Truth, Turbine, AssertJ or JUnit 5.
- Rules: use `relaxed = true` only when the result does not matter to the test. No `Thread.sleep`: use a
  `CountDownLatch` or Awaitility with a timeout. A mocked executor never runs the task, so use a real executor (and shut
  it down in `finally`) when the test is about what the task does. No real network and no real account values. Check the
  test can fail: revert your fix and see it go red. No `@Ignore` without a reason in a comment. Test the changed
  behaviour, then the edge cases (null, empty, boundary, second call).
- Race or duplicate-instance bugs: start several threads behind one `CountDownLatch`, assert on the result, and run the
  test many times before trusting it.
