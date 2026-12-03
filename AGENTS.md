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

Reports are in `<module>/build/reports/`. The `build-test-verify` skill has the details.

## Kotlin migration (the Kotlin migration, not merged yet)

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
  enforces it. See the `conventional-commits` skill.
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
| `conventional-commits` | Writing a commit message or PR title |
| `pr-prepare` | Opening a PR or getting a branch ready for review |
| `sdk-pr-review` | Reviewing a PR or a diff. Asks which phases to run (all, recommended, quick, or pick), then writes one report per phase |
| `sdk-review-0-…` to `sdk-review-22-…` | One review phase each (regression catalog, Kotlin, races, main thread, lifecycle, compat/R8, analytics, tests, size, release, build, network, storage, UI, device, hybrid, performance, general, security, conventions, docs/API, architecture, formatting). `sdk-pr-review` runs them; each can also be used alone |
| `build-test-verify` | Running tests, lint, detekt, checkstyle, builds |
| `write-unit-tests` | Adding or fixing tests |
| `changelog` | Adding changelog entries, or preparing release files |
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
