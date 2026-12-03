# False positives for Phase 10 (build and static checks)

Check these before reporting. Each item was refuted, narrowed or is a known trap in this repo. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a re-check of the SDK source.

## Do not report (build and static tools)
- Lint exit code 0 as "clean", and a flat lint or detekt total as "no new issues". Lint cannot fail the build here (`abortOnError false`, `checkReleaseBuilds false`, `checkDependencies false`), and a detekt zero can be a reporting gap (2026-12-02: the old script counted console lines and always showed 0; the real list is `detekt.md`). Only per-rule deltas against the base count.
- Missing `lint-baseline.xml`: referenced in `commons.gradle`, absent in every module, hidden by `missingBaselineIsEmptyBaseline=true`. PRE-EXISTING MINOR. Report only a baseline the PR adds or edits.
- Noisy detekt rules from `allRules = true` (style, naming, magic numbers, line length). A rise is MINOR. Existing findings (for example `NewLineAtEndOfFile` in `clevertap-hms` tests) are PRE-EXISTING.
- Style or format complaints: there is no `ktlint`, `ktfmt` or `spotless`. Do not write "not formatted" and do not run an external formatter.
- `apiCheck`/`apiDump`/`apiInteropCheck`/`consumerLinkCheck`/`ktfmtCheck` shown as `ABSENT` on develop today: correct. Never write "apiCheck passed" unless it ran. After the Kotlin migration merges they are present: `ABSENT` then is a finding.
- `kotlinOptions {}`, `libraryVariants.all`, `buildDir`, `android.builtInKotlin=false`, `android.newDsl=false`: already in `gradle-scripts/commons.gradle`, the module `build.gradle` files, `jacoco_root.gradle`, `detekt.gradle`, `checkstyle.gradle` and `gradle.properties`; `TODO(SDK-6331)` marks only `commons.gradle` and `gradle.properties`. PRE-EXISTING. Only NEW uses are findings.
- `-noverify` and `-Xmx4g` test JVM flags: existing, build-owner decision.
- `ContentDescription` lint hits on decorative images: the fix is `importantForAccessibility="no"`, a Phase 13 call.
- `NewApi` quiet on JDK 9+ calls: lint does not cover JDK APIs. Use the diff grep in the checklist; hits in `src/test` are fine, and Kotlin stdlib calls with the same names are not JDK calls.
- Build failures from the environment: missing `google-services.json` (script marks `ENV`), missing SDK platform, no network with `--offline`, wrong JDK, out of memory. Not findings; they go under Not verified.
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.
- Cached task output: warning counts from `UP-TO-DATE`/`FROM-CACHE` tasks are 0 by caching, not by being clean; re-run the single task with `--rerun-tasks`.
- README AGP classpath `8.9.3` vs generated `9.1.1`: known drift, PRE-EXISTING unless touched.
- `androidTest` files (the four `*InstrumentationTest`/benchmark classes) are not run by this phase (needs a device): Not verified, not a failure.

## Process lessons
- Run the same step on the base clone before calling a result a regression; same result on base = PRE-EXISTING.
- Quote the real log line; the exit code is not evidence. Never edit tracked files, never use a worktree.
