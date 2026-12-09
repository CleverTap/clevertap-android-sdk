# Phase 9 checklist: release hygiene

## Changelog and docs
- Edit `templates/<NAME>CHANGELOG.md` (source) and keep `docs/` in sync; `docs/` alone is overwritten by `copyTemplates` in the root `build.gradle`.
- Entry per change: bold title, one or two plain sentences, what the developer must do; behaviour changes explicit ("now enforced", "now never null", "removed").
- Breaking/deprecation notes: removed APIs, changed nullability, `@Variable` fields not `final` for Android 17 targets, portrait lock on large screens, SSL pinning enforcement, proxy/custom-domain implications.
- Minimum versions: module needs Core >= X (push-templates/HMS/geofence); Kotlin/AGP/compileSdk requirements; min SDK.
- Links resolve (anchors), headings consistent, unreleased section vs version number correct.
- Sample app/docs updated when API usage changed.

## Build and gates
- On `develop` use `lint`, `detekt`, `checkstyle` and the unit tests. On the `feat/kotlin-migration` line only (these tasks are not on `develop`): `./gradlew apiCheck apiInteropCheck consumerLinkCheck detektRelease ktfmtCheck`. Baselines (`consumer_link_baseline.txt`, detekt baseline) only shrink; a key without the consumer version hides the same defect in newer versions.
- CI: `.github/workflows/on_pr_from_task_to_develop.yml` runs for PRs into develop only; stacked PRs need a manual run or note.
- Config-time `providers.exec { git }` must not fail when git is absent; pre-commit hook behaviour with partial staging; `core.hooksPath` not overwritten.
- Gradle properties introduced/removed are described in the PR and docs.

## Branch correctness
- Cherry-picks and reverts: confirm each promised fix exists in the diff of the branch that ships (R8 keep rule `WorkDatabase_Impl`; items reverted by 0d6b513ed).
- Version bump and tag naming per module; ordering of module releases (Core before dependents).

## Repo hygiene
- No local absolute paths, scratch/test payloads, screenshots, `.claude/`, `.kotlin/`, `local.properties`, keystores, tokens in tracked changes.
- Commit messages: one subject line, repo convention (`fix(SDK-xxxx): ...`), no attribution lines; author is the intended person.
- PR description: intent, risk, test evidence, properties; link to ticket.

## Hybrids and docs outside this repo
- Needs an RN/Flutter/Cordova/Unity/.NET note or minimum Android SDK bump; docs site pages impacted; Confluence/TAN notes.

## Added from web best practices (2026-12-02)
Evidence was re-checked on the SDK source at this date. Re-check before quoting.

### Public API change with no API dump (on `develop` today; after the Kotlin migration the dump exists, see "Build and gates")
- [ ] On `develop` today the repo has NO API dump (no `api/*.api` file, no `apiCheck`, no Binary Compatibility Validator). After the Kotlin migration the dump is `<module>/api/<module>.api` and `apiCheck` checks it: then the PR must update and the reviewer must read the `.api` diff, and the "binary compatible" line still states the verdict. For every changed `public`/`protected` signature in a module (removed method, changed type or nullability, changed default argument, class made `final`/`sealed`, `@JvmOverloads` or `@JvmStatic` removed) the report MUST carry two things: a list of the changed signatures, and one line "binary compatible: yes/no/unknown". Missing = MEDIUM. Never write "apiCheck passed" unless that task ran in this state. The `public-api-check` skill owns the surface diff; this phase owns the written statement and the changelog line. `@RestrictTo` (104 uses today) and `internal` are not public API. Sources: https://github.com/Kotlin/binary-compatibility-validator (maintenance mode; the Kotlin Gradle plugin has an experimental built-in validation) and https://android.googlesource.com/platform/developers/docs/+/refs/heads/main/api-guidelines/evolution.md .
- [ ] Optional follow-up as QUESTION (MINOR), only while `develop` has no dump: adopt BCV or KGP API validation (the Kotlin migration does it). Not a PR defect.

### Deprecation quality
- [ ] A new `@Deprecated` needs a message that names the replacement, plus a changelog line (today the changelog puts it in a bullet like "ExoPlayer Deprecated" under Improvements; there is no `Deprecated` heading, so do not demand one). Missing message or changelog line = MEDIUM. Deprecating in a patch release = MEDIUM (do it in a minor or major). Sources: https://semver.org/ , https://android.googlesource.com/platform/frameworks/support/+/androidx-main/docs/api_guidelines/deprecation.md .
- [ ] Kotlin: `@Deprecated("...", ReplaceWith("new(...)"))`. Java: Javadoc `@deprecated Use {@link X#y} instead` plus `@Deprecated`. Do NOT ask Java files for `ReplaceWith`. Today: 101 `@Deprecated` in `src/main` (all in core), of which 93 are Java (in 16 files) and 8 are Kotlin; 0 `ReplaceWith`; only 3 Java files (`ControllerManager`, `CleverTapAPI`, `LocalDataStore`) have a Javadoc `@deprecated` tag. The Kotlin ones in `Media3PlayerListener.kt` and `InAppWebViewClient.kt` are `override` of a deprecated Media3/Android method ("Deprecated in Java"), not an SDK deprecation: ignore them. `CoreState.kt` has two `@Deprecated("")` with an empty message (PRE-EXISTING).
- [ ] Removal of a public API needs an earlier release that deprecated it (keep at least one minor), and goes only in a major. Good pattern here: ExoPlayer deprecated in 8.1.0, removed in 9.0.0, changelog says "as announced in 8.1.0". Removal with no prior deprecation = MAJOR; the exception (security or legal) needs a changelog sentence saying why.
- [ ] Removal or change also needs the "what to do" sentence (Phase 9 changelog rule) and a migration link (for example `EXAMPLES.md#migrating-from-exoplayer-to-androidx-media3`).

### SemVer level and versions
- [ ] Bump level matches content: a breaking change in a minor, or a new public API in a patch = MEDIUM. Check `libs.versions.toml`/`gradle.properties` version against the diff. Source: https://semver.org/ .
- [ ] `versionCode "${major}0${minor}0${patch}"` in `gradle-scripts/commons.gradle`: only look at it if the PR touches versioning. A brute-force check over major 1-11, minor 0-24, patch 0-24 found no collision, so do not report it as a bug; at most a MINOR QUESTION for 3-digit parts.
- [ ] Never edit a released version's changelog entry (a released version never changes). Fix goes in the next version. Source: https://semver.org/ .

### Changelog format (consistency beats the external standard)
- [ ] Compare the new entry with the last 5 in `templates/CTCORECHANGELOG.md`: header `### Version X.Y.Z (Month D, YYYY)`, headings from the set used there (`New Features`, `Improvements`, `Bug Fixes`, `Breaking Changes`, `API Changes`, `Behavior Changes`, `Notes`). Today dates are month-name style (one odd entry: `8.3.0 (June 2026)`). A different date style or a new heading name = MINOR. Do NOT ask for ISO dates, `Unreleased` or `Yanked` (Keep a Changelog) unless the team adopts them. Source: https://keepachangelog.com/en/1.1.0/ .
- [ ] A dependency bump or fix for a vulnerability gets a plain line that says Security (bold prefix, as other entries use). Missing = MINOR.
- [ ] New public API, setting or gradle property has a docs line in `templates/*.md` and, where it is a user feature, a sample usage in `sample/`. Missing = MINOR. Internal APIs and bug fixes are exempt.

### Publishing block and release workflow
- [ ] PR touches the `mavenPublishing {}` block in `gradle-scripts/commons.gradle` or `.github/mini_flows/maven_release`: check `publishToMavenCentral()` and `signAllPublications()` are still there, the POM still sets name, description, url, license, developers and scm, and no secret value, key id or keystore path is in the diff. Secret or keystore added = MAJOR; signing or a POM field dropped = MEDIUM. Do NOT ask for `-sources.jar`, `-javadoc.jar` or checksums by hand: the vanniktech plugin creates them. Today `.github/mini_flows/maven_release/action.yml` has its publish step commented out. Source: https://central.sonatype.org/publish/requirements/ .

### CI supply chain (`.github/workflows`, `.github/mini_flows`)
- [ ] New third-party action pinned by tag or `@latest` instead of a full commit SHA = MEDIUM; first-party `actions/*` by tag = MINOR at most (many teams accept it). Today actions are all by tag: `actions/checkout@v4` (18x) and `@v3`, `actions/github-script@v3` (old Node runtime), `actions/cache@v3`, `dorny/paths-filter@v2`, `madrapps/jacoco-report@v1.7.1`, `slackapi/slack-github-action@v1.18.0`, `peter-evans/repository-dispatch@v3`, `gsactions/commit-message-checker@v1`, and `marvinpinto/action-automatic-releases@latest`. Existing ones are PRE-EXISTING; flag only new or changed `uses:` lines. Check: `git diff <base>...<head> -- .github | grep -nE '^\+.*uses:'`.
- [ ] Workflow with no `permissions:` block, or `write-all`, = MEDIUM. Today `trigger-automation-from-comment.yml` has no `permissions:` and runs on `issue_comment` with secrets; check whether a job-level block exists before reporting (it sanitises the comment text, which is good).
- [ ] `pull_request_target` together with a checkout of the PR head = MAJOR (runs PR code with secrets). Today no workflow uses `pull_request_target`.
- [ ] `${{ github.event.* }}` text (comment body, PR title) used straight inside `run:` = MEDIUM (script injection); it should go through `env:`. The existing comment workflow does this correctly.
- [ ] Secret value printed, or `secrets.*` passed to a step of an untrusted fork PR = MAJOR.
- [ ] Gradle wrapper or AGP bump: `distributionSha256Sum` is not set in `gradle-wrapper.properties` today. Optional MINOR QUESTION.

### CI really ran for this PR
- [ ] `on_pr_from_task_to_develop.yml` runs only for base `develop` and head branches starting `feat/ feature/ fix/ docs/ style/ refactor/ perf/ test/ build/ ci/ chore/ task/ release/ revert/ bug/ SDK-`. `on_pr_from_develop_to_master.yml` runs only when base is `master` and the head is `develop` (the mandatory-checks job). So a stacked PR, a PR into another base, a head with another prefix, or a `release/*` PR into `master` gets no task CI. Say "CI not run" for every gate in that case = MEDIUM if the PR claims it is green. `androidTest` is never run by any workflow (Phase 7).
