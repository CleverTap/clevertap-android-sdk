# Phase 10 checklist: build, static tools, tests

## Before running
- [ ] Clean clone or clean main repo. Not a worktree. `git status --untracked-files=no` empty. Head SHA recorded.
- [ ] `ANDROID_HOME` set; JDK 17+ (CI uses 17, local 21 works). Wrapper is Gradle 9.3.1 with AGP 9.
- [ ] Changed modules known (`core`, `geofence`, `hms`, `pushtemplates`). `test_shared` change = test all modules.
- [ ] Base clone available for compare (same commands, same machine).

## copyTemplates and generated docs
- [ ] `./gradlew copyTemplates`, then `git diff --exit-code docs README.md` (the script does it and restores the files).
- [ ] `templates/` is the source of truth; `docs/*.md` and the root `README.md` are generated. Hand edits only in `docs/` are lost (RC `RL-01`).
- [ ] Known drift: README AGP classpath `8.9.3` vs template placeholder `9.1.1` (from `com_android_tools_build_gradle` in `libs.versions.toml`). Not a PR bug unless the PR touched either side.
- [ ] Versions: `libs.versions.toml` bump and the changelog in `templates/` and `CHANGELOG.md` agree (Phase 9 owns the text; here only check generation).
- [ ] `copyTemplates` has `upToDateWhen { false }`: it always runs. A failure here is a Groovy/properties error, usually a missing `libs.*` alias.

## Which tools exist (detect, never assume)
- [ ] Run `./gradlew :clevertap-<m>:tasks --all`; if a name is missing, run `./gradlew :clevertap-<m>:help --task <name>`.
- [ ] Present here: `lint`, `lintDebug/Release`, `detekt`, `detektRelease`, `checkstyle`, `testDebugUnitTest`, `assembleRelease`, `jacocoTestReportDebug/Release`.
- [ ] Absent on develop today (they arrive with the Kotlin migration, the Kotlin migration, see `../sdk-pr-review/references/kotlin-migration.md`; run them when `tasks --all` lists them): `apiCheck`, `apiDump` (Binary Compatibility Validator), `apiInteropCheck`, `consumerLinkCheck`, `ktfmtCheck`. Public-API drift must be checked by Phase 5 and the public-API list in `docs/KotlinMigrationPublicSurface.md` (on branch `feat/kotlin-migration`, not on `develop`), not by this phase.
- [ ] `gradle-scripts/detekt.gradle`: `ignoreFailures = true`, `allRules = true`: output is noisy; only compare counts with base.
- [ ] `gradle-scripts/checkstyle.gradle`: the plugin block has `ignoreFailures false`, but the custom `Checkstyle` task (the one CI reaches with `:clevertap-<m>:checkstyle`, hooked into `check`) has `ignoreFailures true`; toolVersion 7.8.1, config in `config/checkstyle`. Java files only. A new Java file in a Kotlin-migration PR deserves a look.
- [ ] Detekt/lint reports: `<module>/build/reports/detekt/detekt-<module>.html`, `<module>/build/reports/lint-results-debug.xml`.

## Lint (module `lint`, CI uses it)
- [ ] New `Error`: `NewApi` (minSdk 23), `MissingPermission`, `ProtectedPermissions`, `UnspecifiedImmutableFlag`/`MutableImplicitPendingIntent` (RC `SC-01`), `ExportedReceiver`/`ExportedService` (RC `SC-02`), `MissingClass` in manifests (RC `JD-1`).
- [ ] New `Warning` groups worth reading: `UnusedResources`, `Overdraw`, `ObsoleteSdkInt`, `ScopedStorage`, `InlinedApi`, `DiscouragedApi` (resources looked up by name, RC `CP-04`), `StaticFieldLeak`/`HandlerLeak` (RC `LC-08`).
- [ ] Lint baseline file edited in the PR? Adding to a baseline hides new issues: ask why.

## Unit tests (`testDebugUnitTest`)
- [ ] `commons.gradle` sets `testOptions.targetSdk = 23` (AGP 9 would default to compileSdk). If the PR removes or changes that line, Robolectric behaviour changes for 100+ test files (103 use `RobolectricTestRunner`): MAJOR to ask about, check the whole suite.
- [ ] `includeAndroidResources = true`, `returnDefaultValues = true`, `-Xmx4g`, `-noverify`. A PR that lowers heap or drops `returnDefaultValues` can break many tests at once.
- [ ] Robolectric runner usage: `@RunWith(RobolectricTestRunner::class)` plus `@Config(sdk=...)`. A new `@Config(sdk = [34+])` hides API 23-29 behaviour (RC `PS-09`, SQLite UPSERT < 3.24).
- [ ] `MockCTExecutors` (`clevertap-core/src/test/.../task/MockCTExecutors.kt`) makes the executor synchronous. A new test that uses it for a race fix proves nothing about the race (Phase 7 owns this; here only check it ran).
- [ ] Skipped tests: parse `skipped` from the XML. A jump in skipped or `@Ignore` count vs base (the script prints both) needs a reason in the PR text. `git grep -c '@Ignore'` per module.
- [ ] Failures that mention `Robolectric`, `ClassNotFoundException`, `NoSuchMethodError` right after a dependency bump: version catalog change, not test change.
- [ ] Order-dependent tests: static state not reset (`CleverTapAPI.instances`, `CoreMetaData`, `Singleton` objects). Symptom: passes alone, fails in the full run. Re-run the failing class alone and the module again.
- [ ] Flaky: a test that fails once then passes. Name it. Common causes: real `Thread.sleep`, `Handler`/`Looper` idle, wall clock (RC `JR-4`, use injected `Clock`), `Dispatchers` not injected.
- [ ] Slow tests: a new test over 10 s (the script prints the 3 slowest).
- [ ] New test files in the right source set (`src/test`), not `src/androidTest` (instrumentation tests are not run by this phase; say so in Not verified). Example: an `*InstrumentationTest` needs a device.
- [ ] Coverage: `jacocoTestReportDebug` only if the PR claims coverage. Do not gate on a percentage.

## assembleRelease, warnings, size
- [ ] `:clevertap-<m>:assembleRelease --warning-mode all`. Count `^w: ` (Kotlin), `warning:` (javac), "deprecated" (Gradle/AGP). Compare with base.
- [ ] AGP 9 deprecation themes to look for: `android.defaults.buildfeatures.*`, `kotlinOptions {}` (use `compilerOptions`), `buildDir` (use `layout.buildDirectory`), `sonarqube` plugin config, `android.enableJetifier`, old `packagingOptions`, DSL replaced by `android.newDsl`. Say whether each is in changed files or pre-existing.
- [ ] New `@Suppress("DEPRECATION")` or `@SuppressLint` in the diff: read why.
- [ ] Release-only failures: R8 `Missing class` (optional deps: Glide, Mipush, ExoPlayer/Media3, RC `CP-06`), strict resource shrinking (RC `CP-04`), Room constructor stripped (RC `CP-03`).
- [ ] AAR naming/output: `clevertap-<m>/build/outputs/aar/*release*.aar`. `size_delta.sh <base.aar> <head.aar>`: AAR bytes, `classes.jar`, class count, dex methods (needs `ANDROID_HOME`).
- [ ] New `implementation` dependency: the dex-method jump will show it; Phase 8 judges the dependency itself.

## Sample app
- [ ] `./gradlew :sample:assembleLocalDebug` when consumer-facing code changed. `sample` uses `targetSdkVersion 37`, `minSdkVersion 23`, MultiDex.
- [ ] `google-services.json` and Huawei `agconnect` files may be missing in a fresh clone: environment, not a PR bug.
- [ ] A change that adds a manifest entry (service/receiver/provider): check the merged manifest `sample/build/intermediates/merged_manifests/` for `exported` and duplicates.

## After the run
- [ ] Tree still clean (`tree-clean` row). If not, a task wrote into tracked files: report as a finding about the build (RC `RL-04`, build tooling hazards).
- [ ] Every FAIL has: first real error line, base comparison, env-or-PR verdict.
- [ ] Not verified lists every step and module not run.

## Added from web best practices (2026-12-02)
Evidence was re-checked on the SDK source at this date. Re-check before quoting.

### Never trust a tool exit code
- [ ] Lint cannot fail the build here: `gradle-scripts/commons.gradle` sets `abortOnError false`, `checkReleaseBuilds false`, `checkDependencies false`. `baseline = file("lint-baseline.xml")` points to a file that exists in NO module, and `android.experimental.lint.missingBaselineIsEmptyBaseline=true` in `gradle.properties` hides that. So lint exit 0 means nothing. Say "no new issue ids vs base", never "lint clean".
- [ ] Compare per-rule counts, base vs head. `run_checks.sh` now writes `<out>.logs/lint-ids-<module>.tsv` (`severity<TAB>id<TAB>count`) and, with `--base-out <base results file>`, adds a `lint-delta` row that lists every id whose count went up. Same for detekt (`detekt-ids-<module>.tsv`, `detekt-delta`). Run the script once in a base clone and once in the head clone, same machine and toolchain.
- [ ] detekt prints no findings to the console in this repo (only reports are on). The real list is `<module>/build/reports/detekt/detekt.md` (headings `### <set>, <Rule> (<n>)`). The script reads that file; an older version counted console lines and always showed 0 (tested on the hms module: 5 real findings, `NewLineAtEndOfFile`).
- [ ] A new `lint-baseline.xml` or a baseline entry added in the PR = MEDIUM (it hides new issues); the missing file itself is PRE-EXISTING MINOR.
- [ ] Source for lint in CI practice (medium confidence, no single authoritative page): baseline for old issues plus `abortOnError true` for new ones. Do not ask the repo to switch in an unrelated PR; list it as a follow-up QUESTION.

### Lint ids worth reading first for a library
- [ ] Read these ids in the delta, newest first: `MissingClass`, `NewApi`, `InlinedApi`, `RestrictedApi`, `UnsafeOptInUsageError`, `ObsoleteSdkInt`, `ExpiredTargetSdkVersion`, `UnusedResources`, `ResourceCycle`, `DuplicateIds`, `Typos`, `MissingTranslation` (new strings only), `SetTextI18n`, `HardcodedText`, `RtlHardcoded`, `RtlSymmetry`, `ContentDescription`, `LabelFor`, `ClickableViewAccessibility`, `Overdraw`. A NEW `RtlHardcoded`, `ContentDescription` or `HardcodedText` hit in a changed file = MEDIUM; hand it to Phase 13 as tool evidence. `ContentDescription` can be noise on decorative images (the fix is `importantForAccessibility="no"`).
- [ ] `RestrictedApi` and `UnsafeOptInUsageError` on a Media3 `@UnstableApi` call: the SDK uses `@UnstableApi` in `Media3PlayerListener.kt`; a new hit in a new file is MINOR unless it is on a public path.
- [ ] Custom lint checks can be shipped in the AAR with `lintPublish`; the repo has none. Not a finding. Source: https://developer.android.com/build/dependencies .

### Java 8 source and JDK 9+ APIs
- [ ] `clevertap-core/build.gradle` compiles with `JavaVersion.VERSION_1_8` / `jvmTarget` 1.8. Android Lint `NewApi` checks Android APIs, and may MISS JDK 9+ library calls. Scan the diff: `git diff -U0 <base>...<head> -- '*.java' '*.kt' | grep -nE '^\+.*(List\.of\(|Set\.of\(|Map\.of\(|Optional\.[a-zA-Z]*\.orElseThrow\(\)|\.orElseThrow\(\)|\.isBlank\(\)|\.strip\(\)|\.lines\(\)|\.repeat\(|Stream\.toList\(\)|\.takeWhile\(|InputStream.*\.readAllBytes\(\)|\.transferTo\()'`. A hit in `src/main` = MEDIUM (works on a new JDK, crashes or does not compile on old runtimes; core-library desugaring is the host app's choice, so the SDK must not rely on it). Hits in `src/test` are fine. Kotlin stdlib equivalents (`listOf`, `repeat` on `String`) are not JDK calls: read the code before reporting.

### detekt
- [ ] detekt is `1.23.4` with Kotlin plugin `2.2.10`; `gradle-scripts/detekt.gradle` sets `ignoreFailures = true`, `allRules = true`, no baseline, and only the HTML report is on. A zero count is NOT proof of clean code (the tool may not parse newer Kotlin syntax). Use per-rule deltas only, and read new rule names in changed files.
- [ ] `allRules = true` includes opinionated rules; a rise in one noisy rule (for example `MagicNumber`, `MaxLineLength`) is MINOR; a rise in correctness rules (for example `UnsafeCallOnNullableType`, `TooGenericExceptionCaught`, `SwallowedException`) in changed lines is MEDIUM when bulk (more than about 10).

### Formatter, warnings, JVM flags
- [ ] There is no `ktlint`, `ktfmt` or `spotless`; Java has `checkstyle` 7.8.1 only. Style/format nits are NOT findings unless they hide a bug. Do not write "not formatted".
- [ ] `-noverify` in `gradle-scripts/commons.gradle` test JVM args is deprecated since JDK 13 and prints a warning on JDK 17/21. MINOR, build-owner decision, only if the PR touches it.
- [ ] Compiler warnings: count `w:` lines base vs head (script does). `allWarningsAsErrors` is not set; a new warning in changed lines = MINOR.

### AGP 10 removals
- [ ] A NEW use of a DSL that AGP 10 removes = MEDIUM: `kotlinOptions {}` (already in `gradle-scripts/commons.gradle` and in the `build.gradle` of core, geofence, hms, pushtemplates, sample and `test_shared`), `libraryVariants.all` (in `gradle-scripts/jacoco_root.gradle`), `buildDir`/`project.buildDir` (in `detekt.gradle`, `checkstyle.gradle`, `jacoco_root.gradle`), and the opt-outs `android.builtInKotlin=false` / `android.newDsl=false` in `gradle.properties`. The existing ones are PRE-EXISTING (`TODO(SDK-6331)` marks `commons.gradle` and `gradle.properties`). Check: `git diff -U0 <base>...<head> -- '*.gradle' gradle.properties | grep -nE '^\+.*(kotlinOptions|libraryVariants|buildDir|builtInKotlin|newDsl)'`.

### Dependency and API tools
- [ ] `apiCheck`/`apiDump` (Binary Compatibility Validator) are ABSENT: table says `ABSENT`; the manual surface diff of Phase 5 and the "binary compatible yes/no" line of Phase 9 replace them. Suggesting BCV or the Kotlin Gradle plugin API validation is a QUESTION, not a defect. Source: https://github.com/Kotlin/binary-compatibility-validator (maintenance mode).
- [ ] Optional when dependencies changed: Dependency Analysis `buildHealth` as a report-only run through a temporary init script; never edit tracked files. `compileOnly` optional integrations produce expected advice. Source: https://github.com/autonomousapps/dependency-analysis-gradle-plugin .
- [ ] Workflow action pinning and `permissions:` belong to Phase 9; here only note a tool/action version that is old (`actions/github-script@v3`).
