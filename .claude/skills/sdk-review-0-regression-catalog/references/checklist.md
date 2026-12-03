# Phase 0 checklist (extra checks on top of the catalog)

The catalog itself is `references/catalog.md` (generated from `catalog.json`, 126 entries in 29 families). This file only holds the extra review rules W0-1 to W0-10 that apply to every family hit.

## Added from web best practices (2026-12-02)
Each line: what to check | how | severity | source | SDK evidence. "Check whether" means not yet confirmed in the code; confirm before you report.

**W0-1 Family sweep covers the whole module, not only the diff.** [https://www.skills.sh/trailofbits/skills/variant-analysis]
 For a family with a fixed member, list EVERY `get(...)` then `put(...)` on a non-concurrent map in `src/main`: `grep -rn "\.get(" -A3 --include=*.java --include=*.kt clevertap-*/src/main | grep -n "put("`.
 For each hit say which threads can reach it. Two reachable threads = MEDIUM (MAJOR if it breaks ordering or creates two owners). One thread only = drop.
 Evidence (verified): `CTExecutors.postAsyncSafelyTask(featureTag)` does `postAsyncSafelyTasks.get(tag)` then `put(...)` on a plain `HashMap`, no lock (`CTExecutors.java` lines 31, 96-100). The same shape was fixed in `CleverTapInstanceStore.getOrCreate`. Callers use `CTExecutorFactory.executors(config).postAsyncSafelyTask()` from the serial queue and elsewhere: check whether two threads can make the first call for one tag.
**W0-2 Write the family as a rule, then an exact and a widened pattern.** [https://www.skills.sh/trailofbits/skills/variant-analysis]
 For every family hit, write: (1) the root cause as a rule ("state X must be created once"), (2) the exact regex, (3) the widened regex. In Scope checked write `hits / real` per family. MINOR (process). Do not widen outside the touched module unless the exact pattern already found a real case.
**W0-3 Every catalog fix needs a test that fails on the base.** [https://groups.google.com/g/golang-dev/c/74YDGx_sZF4] (community practice, one thread)
 Fix PR for a catalog entry with no test that fails on the base = MEDIUM. With a written reason (too hard to test) = MINOR. Read the test: does it call the old code path and assert the bad outcome? If you did not run it say "not run" under Not verified. Pure refactor or docs: no test needed.
 Check that a test file the PR adds is really part of the diff (`git diff --name-only`), not left untracked.
**W0-4 A fix is incomplete if it guards writers but leaves readers or sibling entry points open.** (team practice; general background on crash-fix patterns: https://arxiv.org/abs/1311.1895)
 For every fix in the diff, list the other entry points of the same state (public setters, `setInstances`, factory paths, readers) and say which got the same protection.
 Writers guarded, reader can see a half-built or empty state = MEDIUM. If only tests call the open entry point (`grep -rn`), MINOR.
 Evidence (verified): `CleverTapInstanceStore.replaceAll` does `instances.clear()` then `putAll()` under `synchronized(this)`, but `all()`, `get()`, `isEmpty()` (lines 40-47) are lock-free. A reader between the two calls sees an empty registry. Check who calls `replaceAll` (`grep -rn replaceAll`).
**W0-5 Tool-existence check before any Gradle gate.** [https://github.com/Kotlin/binary-compatibility-validator]
 Run `./gradlew tasks --all | grep -i "apiCheck\|apiDump"` first. In the 9.0.0 checkout there is no `explicitApi`, no binary-compatibility-validator and no `.api` file (grep of `*.gradle`, `*.kts`, `*.toml` found none). `apiCheck`, `apiInteropCheck`, `consumerLinkCheck` do not exist here.
 No task: do a manual public-signature diff, see skill `sdk-review-15-hybrid-wrappers` `scripts/public_api_diff.sh` (compares two AARs), plus `git diff` on `public`/`protected`/`@RestrictTo` declarations. Write "no API snapshot in this branch" under Not verified. Never write "apiCheck passed".
 Team proposal (not a PR finding): add `apiDump`/`apiCheck` or the KGP 2.2 built-in validation (the repo is on Kotlin 2.2.10).
**W0-6 Behaviour compatibility: changed defaults.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 A changed default argument, default dispatcher, timeout, retry count or cap on a public or `@RestrictTo(LIBRARY_GROUP)` signature changes behaviour for every existing caller at runtime, with no source change on their side (Kotlin default arguments run inside the library). Values of `const val` and Java `static final` constants are inlined into the caller's bytecode, so a changed constant may NOT reach an already-compiled hybrid wrapper. MEDIUM in a cleanup PR (SDK-6327 rule), MINOR otherwise. `internal` classes always rebuilt with the SDK are exempt.
 How: `git diff <base>...<head> | grep -n "^[-+].*= .*[,)]"` on constructor and function signatures, then read the callers.
**W0-7 Deprecation hygiene.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 New `@Deprecated` with no message naming the replacement and no `ReplaceWith` = MINOR. Removing an API that is still `@Deprecated(level = WARNING)` in a minor release = MAJOR (public break). `@RestrictTo` APIs are not covered by this promise. The SDK has many `@Deprecated` uses (for example `CTFeatureFlagsListener`, `ControllerManager`): check whether each states a replacement.
**W0-8 Runtime detector for main-thread and DB-leak families.** [https://developer.android.com/reference/android/os/StrictMode]
 For `F-MAIN-THREAD-INIT` and DB-leak entries ask for a debug run with StrictMode thread policy (`detectDiskReads`, `detectNetwork`) and VM policy (`detectLeakedSqlLiteObjects`, `detectLeakedClosableObjects`). If not run, write "Not verified". MINOR. StrictMode is debug-only and not complete.
**W0-9 Baseline edits are reviewable events.** (team practice, no external source)
 If the diff touches a lint baseline file or `config/detekt/detekt.yml` to hide a warning, ask why. MEDIUM when a baseline entry is added for code the same PR wrote. Regenerating after a tool upgrade is fine. Note: detekt runs with `ignoreFailures = true` (see `config/detekt/detekt.yml` comment), so a clean exit proves nothing; read the report.
**W0-10 Catalog candidates from the research.** The unapproved entries are listed at the end of `references/catalog.md` under "CATALOG-ADD candidates (not yet approved)". In a review, if the diff touches `CTExecutors`, `Task`, `PostAsyncSafelyExecutor`, `LocalDataStore` thread-id code or a coroutine scope owner, run those candidates as extra hunts and say they are candidates, not catalog facts.
