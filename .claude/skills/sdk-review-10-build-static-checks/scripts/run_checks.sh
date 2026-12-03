#!/usr/bin/env bash
# Phase 10: run the real build and static tools on a CLEAN checkout of the PR head.
#
# Usage:
#   run_checks.sh --repo <clean-clone-or-clean-main-repo> --out <results.md>
#                 [--base <ref>]            base ref for changed-file detection (default origin/master or master)
#                 [--modules "core geofence hms pushtemplates"]   default: derived from the diff
#                 [--steps "copyTemplates,detectTasks,lint,detekt,checkstyle,test,assemble,sample"]
#                 [--base-repo <clean clone at base>]  enables the size delta (needs its assembleRelease output)
#                 [--base-out <results.md of this script run in the base clone>]  adds lint-delta / detekt-delta rows
#                                  (per-rule counts that went up vs base; lint/detekt totals alone prove nothing here)
#                 [--sample auto|yes|no]    default auto (build sample only if consumer-facing code changed)
#                 [--background]            re-run itself under nohup; prints the PID and log path
#
# Safety rules (the script enforces them):
#   - refuses a git worktree, refuses a dirty tracked tree (exit 3), never edits tracked files.
#     copyTemplates rewrites docs/ and README.md on purpose; the diff is saved and then
#     restored with `git checkout -- .` (safe because the tree was clean at the start).
#   - never uses --no-daemon. Needs ANDROID_HOME (or local.properties) and JDK 17+.
# Output: <out> (markdown table), <out>.tsv (same data for diffing base vs head),
#         <out>.logs/<step>.log (full gradle logs), and a final line `EXIT=<n>` on stdout / in <out>.log.
set -uo pipefail

REPO="" OUT="" BASE="" MODULES="" STEPS="" BASE_REPO="" BASE_OUT="" SAMPLE="auto" BG=0
STEPS_DEFAULT="copyTemplates,detectTasks,lint,detekt,checkstyle,test,assemble,sample"
ORIG_ARGS=("$@")
while [ $# -gt 0 ]; do
  case "$1" in
    --repo) REPO="$2"; shift 2;; --out) OUT="$2"; shift 2;; --base) BASE="$2"; shift 2;;
    --modules) MODULES="$2"; shift 2;; --steps) STEPS="$2"; shift 2;;
    --base-repo) BASE_REPO="$2"; shift 2;; --base-out) BASE_OUT="$2"; shift 2;; --sample) SAMPLE="$2"; shift 2;;
    --background) BG=1; shift;;
    -h|--help) awk 'NR>1 && /^#/{sub(/^# ?/,""); print; next} NR>1{exit}' "$0"; exit 0;;
    *) echo "unknown arg: $1" >&2; exit 64;;
  esac
done
[ -n "$REPO" ] && [ -n "$OUT" ] || { echo "need --repo and --out (see --help)" >&2; exit 64; }
STEPS="${STEPS:-$STEPS_DEFAULT}"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$(dirname "$OUT")"; OUT="$(cd "$(dirname "$OUT")" && pwd)/$(basename "$OUT")"
REPO="$(cd "$REPO" && pwd)" || exit 64
if [ -n "$BASE_OUT" ]; then BASE_OUT="$(cd "$(dirname "$BASE_OUT")" 2>/dev/null && pwd)/$(basename "$BASE_OUT")" || exit 64; fi

if [ "$BG" = 1 ]; then
  args=(); skip=0
  for a in "${ORIG_ARGS[@]}"; do [ "$a" = "--background" ] || args+=("$a"); done
  nohup "$0" "${args[@]}" >"$OUT.log" 2>&1 &
  echo "started PID=$! log=$OUT.log (wait for a line starting with EXIT=)"; exit 0
fi
trap 'rc=$?; echo "EXIT=$rc"' EXIT

# ---------- guards ----------
cd "$REPO" || exit 64
[ -x ./gradlew ] || { echo "no ./gradlew in $REPO" >&2; exit 64; }
gd="$(git rev-parse --git-dir 2>/dev/null)" || { echo "not a git repo" >&2; exit 64; }
gc="$(git rev-parse --git-common-dir)"
if [ "$(cd "$gd" && pwd -P)" != "$(cd "$gc" && pwd -P)" ]; then
  echo "REFUSED: $REPO is a git worktree. Use a clean clone (git clone <url> <dir>)." >&2; exit 3
fi
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
  echo "REFUSED: tracked files are modified. Ask the user, or use a clean clone:" >&2
  git status --short --untracked-files=no >&2; exit 3
fi
if [ -z "${ANDROID_HOME:-}" ] && ! grep -q '^sdk.dir=' local.properties 2>/dev/null; then
  echo "WARN: ANDROID_HOME not set and no sdk.dir in local.properties; gradle will fail" >&2
fi
HEAD_SHA="$(git rev-parse --short HEAD)"
if [ -z "$BASE" ]; then
  for c in origin/master master origin/develop; do git rev-parse -q --verify "$c" >/dev/null && { BASE="$c"; break; }; done
fi
LOGS="$OUT.logs"; mkdir -p "$LOGS"; TSV="$OUT.tsv"; : > "$TSV"
CHANGED=""; [ -n "$BASE" ] && CHANGED="$(git diff --name-only "$BASE"...HEAD 2>/dev/null || true)"

# ---------- modules ----------
if [ -z "$MODULES" ]; then
  for m in core geofence hms pushtemplates; do
    echo "$CHANGED" | grep -q "^clevertap-$m/" && MODULES="$MODULES $m"
  done
  echo "$CHANGED" | grep -q '^test_shared/' && MODULES="$MODULES core"
  MODULES="$(echo "$MODULES" | tr ' ' '\n' | awk 'NF && !s[$0]++' | tr '\n' ' ')"
  [ -n "$MODULES" ] || MODULES="core"
fi

# ---------- helpers ----------
want() { case ",$STEPS," in *",$1,"*) return 0;; *) return 1;; esac; }
row() { # step module result detail log
  printf '| %s | %s | %s | %s | %s |\n' "$1" "$2" "$3" "$4" "${5:--}" >> "$OUT.rows"
  printf '%s\t%s\t%s\t%s\n' "$1" "$2" "$3" "$4" >> "$TSV"
}
g() { ./gradlew --console=plain "$@"; }   # daemon stays on (no --no-daemon)
# `tasks --all` hides lazily registered tasks (checkstyle in this repo), so fall back to `help --task`.
has_task() {
  grep -qE "^$2( |$)" "$LOGS/tasks-$1.txt" 2>/dev/null && return 0
  g ":clevertap-$1:help" --task "$2" -q >/dev/null 2>&1
}
count() { if [ "$1" = -E ] || [ "$1" = -i ]; then grep -c "$1" "$2" "$3" 2>/dev/null || true; else grep -c "$1" "$2" 2>/dev/null || true; fi; }
# Per-rule counts (a total can be 0 or flat while one rule gets worse; lint cannot fail the build here).
# lint xml -> "severity<TAB>id<TAB>count"
lint_ids() {
  awk '/<issue([ \t]|$)/{ins=1;id="";sev=""}
       ins && /(^|[ \t])id="/ {match($0,/(^|[ \t])id="[^"]*"/); t=substr($0,RSTART,RLENGTH); sub(/^[ \t]*id="/,"",t); sub(/"$/,"",t); id=t}
       ins && /(^|[ \t])severity="/ {match($0,/(^|[ \t])severity="[^"]*"/); t=substr($0,RSTART,RLENGTH); sub(/^[ \t]*severity="/,"",t); sub(/"$/,"",t); sev=t}
       ins && id!="" && sev!="" {c[sev "\t" id]++; ins=0}
       END{for(k in c) print k "\t" c[k]}' "$1" | sort
}
# detekt md report ("### <set>, <Rule> (<n>)") -> "rule<TAB>count"
detekt_ids() {
  grep -E '^### [^,]+, *[A-Za-z0-9]+ \([0-9]+\)$' "$1" 2>/dev/null \
    | sed -E 's/^### [^,]+, *([A-Za-z0-9]+) \(([0-9]+)\)$/\1\t\2/' | sort
}
top_ids() { awk -F'\t' '{n=$(NF-1); v=$NF; print v"\t"n}' "$1" | sort -rn | head -5 | awk -F'\t' '{printf "%s=%s ", $2, $1}'; }
# compare head vs base per-rule files; key = all columns but the last
delta_ids() { # step module
  [ -n "$BASE_OUT" ] || return 0
  local h="$LOGS/$1-ids-$2.tsv" b="$BASE_OUT.logs/$1-ids-$2.tsv"
  if [ ! -f "$h" ]; then row "$1-delta" "$2" SKIP "no head per-rule file (report missing)" "-"; return 0; fi
  if [ ! -f "$b" ]; then row "$1-delta" "$2" SKIP "no base per-rule file at $(basename "$BASE_OUT").logs (run this script with the same steps in the base clone)" "-"; return 0; fi
  local up
  up="$(awk -F'\t' 'NR==FNR{k=$0; sub(/\t[^\t]*$/,"",k); b[k]=$NF; next}
       {k=$0; sub(/\t[^\t]*$/,"",k); o=(k in b)?b[k]:0; d=$NF-o; gsub(/\t/,":",k); if(d>0) printf "%s +%d (%d->%d); ", k, d, o, $NF}' "$b" "$h")"
  if [ -n "$up" ]; then row "$1-delta" "$2" NEW "rule counts that rose vs base: $up" "$1-ids-$2.tsv"
  else row "$1-delta" "$2" INFO "no rule count rose vs base (totals alone are not proof)" "$1-ids-$2.tsv"; fi
}
: > "$OUT.rows"

# ---------- step: copyTemplates ----------
if want copyTemplates; then
  if g copyTemplates > "$LOGS/copyTemplates.log" 2>&1; then
    if git diff --quiet -- . ; then
      row copyTemplates root PASS "docs/ and README.md match templates/" "copyTemplates.log"
    else
      git diff -- . > "$LOGS/copyTemplates-drift.diff"
      files="$(git diff --name-only | tr '\n' ' ')"
      row copyTemplates root DRIFT "generated files differ from committed: ${files}(see copyTemplates-drift.diff)" "copyTemplates-drift.diff"
      git checkout -- .   # restore: tree was clean at start, so this only undoes generated output
    fi
  else
    row copyTemplates root FAIL "gradle failed" "copyTemplates.log"
  fi
fi

# ---------- step: detectTasks ----------
for m in $MODULES; do
  p=":clevertap-$m"
  if want detectTasks || want lint || want detekt || want checkstyle || want test || want assemble; then
    if g "$p:tasks" --all -q > "$LOGS/tasks-$m.txt" 2>&1; then
      found=""; missing=""
      for t in lint detekt detektRelease checkstyle testDebugUnitTest assembleRelease apiCheck ktfmtCheck; do
        if has_task "$m" "$t"; then found="$found $t"; else missing="$missing $t"; fi
      done
      want detectTasks && row detectTasks "$m" INFO "present:${found:- none}; absent:${missing:- none}" "tasks-$m.txt"
    else
      want detectTasks && row detectTasks "$m" FAIL "gradle tasks failed" "tasks-$m.txt"
    fi
  fi
done

# ---------- step: lint / detekt / checkstyle ----------
run_static() { # step module task...
  local step="$1" m="$2"; shift 2
  local tasks=() t
  for t in "$@"; do has_task "$m" "$t" && tasks+=("$t"); done
  if [ ${#tasks[@]} -eq 0 ]; then row "$step" "$m" ABSENT "task not found in this repo (not assumed)" "tasks-$m.txt"; return; fi
  local args=(); for t in "${tasks[@]}"; do args+=(":clevertap-$m:$t"); done
  g "${args[@]}" --continue > "$LOGS/$step-$m.log" 2>&1; local rc=$?
  local detail="${tasks[*]}"
  case "$step" in
    lint) f="clevertap-$m/build/reports/lint-results-debug.xml"
          if [ -f "$f" ]; then
            lint_ids "$f" > "$LOGS/lint-ids-$m.tsv"
            detail="$detail; fatal=$(grep -c 'severity="Fatal"' "$f") errors=$(grep -c 'severity="Error"' "$f") warnings=$(grep -c 'severity="Warning"' "$f"); top: $(top_ids "$LOGS/lint-ids-$m.tsv"); lint exit code is not a gate here (abortOnError false)"
          else detail="$detail; lint xml missing (no per-rule counts)"; fi;;
    detekt) # detekt prints no findings to the console here; the real list is in build/reports/detekt/detekt.md
          f="clevertap-$m/build/reports/detekt/detekt.md"
          if [ -f "$f" ]; then
            detekt_ids "$f" > "$LOGS/detekt-ids-$m.tsv"
            detail="$detail; findings=$(awk -F'\t' '{s+=$2} END{print s+0}' "$LOGS/detekt-ids-$m.tsv"); top: $(top_ids "$LOGS/detekt-ids-$m.tsv"); a zero count is not proof (detekt 1.23.x on Kotlin 2.2)"
          else detail="$detail; detekt.md missing (count unknown, not zero)"; fi;;
    checkstyle) detail="$detail; warnings=$(cat clevertap-$m/build/reports/checkstyle/*.xml 2>/dev/null | grep -c '<error ')";;
  esac
  [ $rc -eq 0 ] && row "$step" "$m" PASS "$detail" "$step-$m.log" || row "$step" "$m" FAIL "exit=$rc; $detail" "$step-$m.log"
  case "$step" in lint|detekt) delta_ids "$step" "$m";; esac
}
for m in $MODULES; do
  want lint && run_static lint "$m" lint
  want detekt && run_static detekt "$m" detekt detektRelease
  want checkstyle && run_static checkstyle "$m" checkstyle
done

# ---------- step: unit tests ----------
if want test; then
  for m in $MODULES; do
    if ! has_task "$m" testDebugUnitTest; then row test "$m" ABSENT "testDebugUnitTest not found" "tasks-$m.txt"; continue; fi
    g ":clevertap-$m:testDebugUnitTest" --continue > "$LOGS/test-$m.log" 2>&1; rc=$?
    summary="$(python3 -I "$SCRIPT_DIR/parse_test_results.py" "clevertap-$m/build/test-results/testDebugUnitTest" --slow 3 2>&1 | head -1)"
    ign_head="$(git grep -c '@Ignore' HEAD -- "clevertap-$m" 2>/dev/null | awk -F: '{s+=$NF} END{print s+0}')"
    ign_base="n/a"; [ -n "$BASE" ] && ign_base="$(git grep -c '@Ignore' "$BASE" -- "clevertap-$m" 2>/dev/null | awk -F: '{s+=$NF} END{print s+0}')"
    cached="$(count -E 'UP-TO-DATE|FROM-CACHE' "$LOGS/test-$m.log")"
    detail="$summary$([ "${cached:-0}" -gt 0 ] && echo " (cached task lines: $cached; --rerun-tasks for fresh numbers)"); @Ignore base=$ign_base head=$ign_head; warnings=$(count '^w: ' "$LOGS/test-$m.log")"
    [ $rc -eq 0 ] && row test "$m" PASS "$detail" "test-$m.log" || row test "$m" FAIL "exit=$rc; $detail" "test-$m.log"
  done
fi

# ---------- step: assembleRelease + size delta ----------
# release AAR is named like clevertap-android-sdk-<ver>.aar (debug ones contain "debug")
find_aar() { ls "$1"/clevertap-"$2"/build/outputs/aar/*.aar 2>/dev/null | grep -vi debug | head -1; }
if want assemble; then
  for m in $MODULES; do
    if ! has_task "$m" assembleRelease; then row assemble "$m" ABSENT "assembleRelease not found" "tasks-$m.txt"; continue; fi
    g ":clevertap-$m:assembleRelease" --warning-mode all > "$LOGS/assemble-$m.log" 2>&1; rc=$?
    cached="$(count -E 'UP-TO-DATE|FROM-CACHE' "$LOGS/assemble-$m.log")"
    detail="$([ "${cached:-0}" -gt 0 ] && echo "(cached task lines: $cached, warnings print only on a fresh compile) ")kotlin warnings=$(count '^w: ' "$LOGS/assemble-$m.log"); java warnings=$(count 'warning:' "$LOGS/assemble-$m.log"); gradle deprecations=$(count -i 'deprecated' "$LOGS/assemble-$m.log")"
    [ $rc -eq 0 ] && row assemble "$m" PASS "$detail" "assemble-$m.log" || row assemble "$m" FAIL "exit=$rc; $detail" "assemble-$m.log"
    if [ $rc -eq 0 ] && [ -n "$BASE_REPO" ]; then
      h="$(find_aar "$REPO" "$m")"; b="$(find_aar "$BASE_REPO" "$m")"
      if [ -n "$h" ] && [ -n "$b" ]; then
        ANDROID_HOME="${ANDROID_HOME:-}" bash "$SCRIPT_DIR/../../sdk-review-8-size-deps/scripts/size_delta.sh" "$b" "$h" > "$LOGS/size-$m.txt" 2>&1
        row size "$m" INFO "$(grep -E 'AAR bytes|dex method' "$LOGS/size-$m.txt" | awk '{printf "%s %s->%s (%s); ", $1" "$2, $(NF-2), $(NF-1), $NF}')" "size-$m.txt"
      else
        row size "$m" SKIP "base or head AAR missing (build base with --steps assemble first)" "-"
      fi
    fi
  done
fi

# ---------- step: sample app ----------
if want sample; then
  do_sample=0
  case "$SAMPLE" in
    yes) do_sample=1;;
    auto) echo "$CHANGED" | grep -qE 'clevertap-[a-z]+/src/main/(java|kotlin|res|AndroidManifest)|consumer-rules|proguard|\.pro$|gradle-scripts|libs.versions' && do_sample=1;;
  esac
  if [ $do_sample = 1 ]; then
    # flavor "local" builds against the project modules (remote/staging use published artifacts)
    g :sample:assembleLocalDebug > "$LOGS/sample.log" 2>&1; rc=$?
    if [ $rc -eq 0 ]; then row sample sample PASS "assembleLocalDebug ok" "sample.log"
    elif grep -q 'google-services.json is missing' "$LOGS/sample.log"; then
      row sample sample ENV "google-services.json missing: environment, not a PR bug (put the file in sample/ locally, untracked)" "sample.log"
    else row sample sample FAIL "assembleLocalDebug exit=$rc" "sample.log"; fi
  else
    row sample sample SKIP "no consumer-facing change detected (or --sample no)" "-"
  fi
fi

# ---------- tree must still be clean ----------
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then
  row tree-clean root FAIL "tracked files changed during the run: $(git status --short --untracked-files=no | tr '\n' ' ')" "-"
else
  row tree-clean root PASS "no tracked file was modified" "-"
fi

{
  echo "# Phase 10 results"
  echo "Repo head: $HEAD_SHA | base: ${BASE:-none} | modules:${MODULES} | steps: $STEPS | date: $(date -u +%Y-%m-%dT%H:%MZ)"
  echo
  echo "| Step | Module | Result | Detail | Log |"
  echo "|---|---|---|---|---|"
  cat "$OUT.rows"
} > "$OUT"
rm -f "$OUT.rows"
cat "$OUT"
if awk -F'\t' '$3=="FAIL"||$3=="DRIFT"{f=1} END{exit !f}' "$TSV"; then exit 1; fi
exit 0
