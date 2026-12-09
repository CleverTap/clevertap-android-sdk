#!/usr/bin/env bash
# live_facts.sh [ref]  - run from the repo root.
# Counts the numbers the review skills quote (sizes, counts, versions), LIVE, on the given ref
# (default HEAD; use the PR base to describe "before the PR"). Read-only: it only runs git grep / git ls-files.
# The numbers written inside the skills are a dated snapshot. When they differ from this output, trust this output.
# Usage: bash .claude/skills/sdk-pr-review/scripts/live_facts.sh [ref] > <run folder>/facts.md
set -u
REF="${1:-HEAD}"
git rev-parse --verify -q "$REF^{commit}" >/dev/null || { echo "error: unknown ref '$REF'" >&2; exit 2; }
git rev-parse --show-toplevel >/dev/null 2>&1 || { echo "error: run inside the repo" >&2; exit 2; }
cd "$(git rev-parse --show-toplevel)" || exit 2

files() { git ls-tree -r --name-only "$REF" -- "$@" 2>/dev/null; }          # file list under paths
# count lines matching a regex (-E) in files under paths, restricted by a name regex
cnt() {  # cnt <regex> <name-regex> <path>...
  local re="$1" nm="$2"; shift 2
  git grep -hE -e "$re" "$REF" -- "$@" 2>/dev/null | wc -l | tr -d ' '
}
filecnt() { # filecnt <name-regex> <path>...
  local nm="$1"; shift
  files "$@" | grep -E "$nm" | wc -l | tr -d ' '
}
filesmatching() { # number of files that contain regex
  local re="$1"; shift
  git grep -lE -e "$re" "$REF" -- "$@" 2>/dev/null | wc -l | tr -d ' '
}
toml() { git show "$REF:gradle/libs.versions.toml" 2>/dev/null | sed -n "s/^$1 *= *\"\\([^\"]*\\)\".*/\\1/p" | head -1; }
has() { git grep -qiE -e "$1" "$REF" -- "$2" 2>/dev/null && echo yes || echo no; }

SHA=$(git rev-parse --short "$REF")
echo "# Live facts (counted now, ref $REF = $SHA, $(date +%Y-%m-%d))"
echo
echo "Use these instead of any number written in the skills. Counted with git grep on the ref; test files are separate."
echo
echo "## Build"
echo "- minSdk: $(toml android_minSdk)"
echo "- compileSdk: $(toml android_compileSdk)"
echo "- AGP: $(toml android_gradle_plugin)"
echo "- Kotlin plugin: $(toml kotlin_plugin)"
echo "- Gradle wrapper: $(git show "$REF:gradle/wrapper/gradle-wrapper.properties" 2>/dev/null | sed -n 's#.*gradle-\([0-9.]*\)-.*#\1#p' | head -1)"
echo "- Module versions: $(git show "$REF:gradle/libs.versions.toml" 2>/dev/null | grep -E '^clevertap_[a-z_]*_sdk *=' | tr -d ' ' | tr '\n' ' ')"
echo
echo "## Tools that exist (yes/no)"
echo "- BCV / apiCheck / abiValidation: $(has 'apiCheck|binary-compatibility-validator|abiValidation' '*.gradle')"
echo "- spotless: $(has 'spotless' '*.gradle')"
echo "- ktlint: $(has 'ktlint' '*.gradle')"
echo "- ktfmt: $(has 'ktfmt' '*.gradle')"
echo "- detekt config: $(files config 2>/dev/null | grep -c detekt)  file(s); ignoreFailures true: $(has 'ignoreFailures *(=)? *true' 'gradle-scripts/detekt.gradle')"
echo "- lint-baseline.xml committed: $(files . | grep -c 'lint-baseline.xml')"
echo "- .editorconfig: $(files . | grep -c '^\.editorconfig$')"
echo
echo "## Kotlin migration state (the Kotlin migration and follow-ups; see references/kotlin-migration.md)"
M_API=0; for m in clevertap-core clevertap-geofence clevertap-hms clevertap-pushtemplates; do
  if [ -n "$(files "$m/api" | grep -E '\.api$')" ]; then M_API=$((M_API+1)); fi
done
M_INTEROP=$(files config/api-interop | wc -l | tr -d ' ')
M_DETEKT_BL=$(files . | grep -c 'detekt-baseline.*\.xml$')
M_DETEKT_CFG=$(files config/detekt | wc -l | tr -d ' ')
M_KTFMT=$([ -n "$(files gradle-scripts/ktfmt.gradle)" ] && echo yes || echo no)
M_HOOKS=$(files .githooks | wc -l | tr -d ' ')
M_EXPL=$(git grep -lE 'explicitApi\(' "$REF" -- '*.gradle' '*.kts' 2>/dev/null | wc -l | tr -d ' ')
echo "- modules with <module>/api/*.api: $M_API of 4"
echo "- config/api-interop files: $M_INTEROP (apiInteropCheck baseline, consumerLinkCheck script and consumers.txt)"
echo "- detekt baselines (detekt-baseline*.xml): $M_DETEKT_BL; config/detekt files: $M_DETEKT_CFG"
echo "- gradle-scripts/ktfmt.gradle: $M_KTFMT; .githooks files: $M_HOOKS"
echo "- explicitApi() in build files: $M_EXPL file(s)"
for m in clevertap-core clevertap-geofence clevertap-hms clevertap-pushtemplates; do
  echo "- $m src/main: Kotlin $(filecnt '\.kt$' $m/src/main), Java $(filecnt '\.java$' $m/src/main)"
done
if [ "$M_API" -gt 0 ] && [ "$M_EXPL" -gt 0 ]; then
  echo "- Kotlin migration merged: yes"
else
  echo "- Kotlin migration merged: no (on this ref the gates above are absent: write ABSENT, never 'passed')"
fi
echo
echo "## Code size (clevertap-core/src/main)"
KT=$(filecnt '\.kt$' clevertap-core/src/main); JV=$(filecnt '\.java$' clevertap-core/src/main)
echo "- Kotlin files: $KT, Java files: $JV"
echo "- Kotlin lines: $(git grep -hc '' "$REF" -- 'clevertap-core/src/main/*.kt' 2>/dev/null | awk '{s+=$1} END{print s+0}'), Java lines: $(git grep -hc '' "$REF" -- 'clevertap-core/src/main/*.java' 2>/dev/null | awk '{s+=$1} END{print s+0}')"
echo "- CleverTapAPI.java lines: $(git show "$REF:clevertap-core/src/main/java/com/clevertap/android/sdk/CleverTapAPI.java" 2>/dev/null | wc -l | tr -d ' ')"
echo "- Layout files (core, all layout* folders): $(files clevertap-core/src/main/res | grep -cE '/layout[^/]*/')"
echo "- docs/ files: $(filecnt '.' docs), templates/ files: $(filecnt '.' templates)"
echo
echo "## API surface (clevertap-core/src/main)"
echo "- @RestrictTo: $(cnt '@RestrictTo' x clevertap-core/src/main)  (LIBRARY_GROUP: $(cnt 'RestrictTo\(.*LIBRARY_GROUP' x clevertap-core/src/main))"
echo "- @Deprecated: $(cnt '@Deprecated' x clevertap-core/src/main)  (files with it: $(filesmatching '@Deprecated' clevertap-core/src/main))"
echo "- @JvmStatic: $(cnt '@JvmStatic' x clevertap-core/src/main), @JvmOverloads: $(cnt '@JvmOverloads' x clevertap-core/src/main)"
echo "- public static methods on CleverTapAPI: $(git show "$REF:clevertap-core/src/main/java/com/clevertap/android/sdk/CleverTapAPI.java" 2>/dev/null | grep -cE '^[[:space:]]*public static ')"
echo
echo "## Threads and static state (clevertap-core/src/main)"
echo "- Thread.sleep: $(cnt 'Thread\.sleep' x clevertap-core/src/main)"
echo "- new Thread( / Executors.new*: $(cnt '(new Thread\(|Executors\.new)' x clevertap-core/src/main)"
echo "- CTExecutors usages: $(cnt 'CTExecutors' x clevertap-core/src/main)"
echo "- getDefaultInstance / getGlobalInstance / instanceWithConfig calls: $(cnt '(getDefaultInstance|getGlobalInstance|instanceWithConfig)\(' x clevertap-core/src/main)"
echo "- printStackTrace: $(cnt 'printStackTrace' x clevertap-core/src/main)"
echo "- !! (Kotlin non-null assertions): $(git grep -hE '!!' "$REF" -- 'clevertap-core/src/main/*.kt' 2>/dev/null | wc -l | tr -d ' ')"
echo
echo "## Tests"
echo "- core test files (.kt/.java): $(filecnt '\.(kt|java)$' clevertap-core/src/test), androidTest files: $(filecnt '\.(kt|java)$' clevertap-core/src/androidTest)"
echo "- @Test (core): $(cnt '^[[:space:]]*@Test' x clevertap-core/src/test)"
echo "- mockkStatic calls (all modules): $(cnt 'mockkStatic' x clevertap-core/src/test clevertap-pushtemplates/src/test clevertap-geofence/src/test clevertap-hms/src/test)"
echo "- @Ignore (core): $(cnt '@Ignore' x clevertap-core/src/test)"
echo "- tests using RobolectricTestRunner (core): $(filesmatching 'RobolectricTestRunner' clevertap-core/src/test)"
echo "- Thread.sleep in tests (core): $(cnt 'Thread\.sleep' x clevertap-core/src/test)"
echo "- pushtemplates test files: $(filecnt '\.(kt|java)$' clevertap-pushtemplates/src/test)"
echo
echo "## Package structure"
if [ -f .claude/skills/sdk-review-21-architecture-maintainability/scripts/import_graph.py ]; then
  echo '- import graph: run `python3 .claude/skills/sdk-review-21-architecture-maintainability/scripts/import_graph.py --full` for package edges and cycles'
fi
echo
echo "## Not counted here (needs a build)"
echo "- AAR size, method count, lint/detekt/checkstyle totals: run the build commands in AGENTS.md and Phase 8 (size_delta)."
