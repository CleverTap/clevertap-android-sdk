#!/usr/bin/env bash
# Optional mechanical first pass for the orchestrator (Step 0): lists ADDED lines (main code, tests skipped)
# that match risky SDK patterns, grouped by concern.
# Usage: risky_diff_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: the phase skills verify each one.
set -euo pipefail
base="${1:?usage: risky_diff_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"

scan() { # label, regex
  local out
  out=$(git diff -U0 "$base...$head" -- '*.kt' '*.java' '*.gradle' '*.pro' '*.xml' 2>/dev/null \
    | RE="$2" awk '
        /^\+\+\+ b\// { f=substr($0,7); skip=(f ~ /\/(test|androidTest)\//); next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { line=substr($0,2); if (!skip && line ~ ENVIRON["RE"]) printf "%s:%d: %s\n", f, ln, line; ln++ }
      ' | head -40)
  if [ -n "$out" ]; then echo "## $1"; echo "$out"; echo; fi
}

echo "# Risky-pattern scan: $base...$head"; echo
scan "New threads / executors (use CTExecutors instead)" '(^|[^A-Za-z])Thread\(|Executors\.new|HandlerThread|CoroutineScope\(|GlobalScope|newSingleThreadExecutor|newFixedThreadPool'
scan "Main-thread touchpoints" 'Looper\.getMainLooper|runOnUiThread|MAIN_EXECUTOR|mainTask|(^|[^A-Za-z])Handler\('
scan "Blocking calls" 'Thread\.sleep|\.get\([ \t]*[0-9]|\.await\(|runBlocking|\.join\(\)'
scan "Disk / DB / network / prefs" 'getSharedPreferences|\.commit\(\)|SQLiteDatabase|HttpURLConnection|openFileInput|openFileOutput|StorageHelper\.(put|get)'
scan "Locks and visibility (check for races)" 'synchronized|@Synchronized|@Volatile|ReentrantLock|AtomicInteger|ConcurrentHashMap|Collections\.synchronized'
scan "Shared mutable collections" 'ArrayList<|HashMap<|mutableListOf|mutableMapOf|HashSet<|mutableSetOf'
scan "Catches that miss Errors or hide failures" 'catch \((e|ex|t): ?(Exception|Throwable)\)|catch \(Exception|catch \(Throwable|catch \(e: Exception\) \{[ \t]*\}'
scan "Null-unsafe Kotlin" '!!|lateinit var'
scan "Context retention (should be applicationContext)" 'static .*Context|companion.*Context|var .*: (Activity|Context)|WeakReference'
scan "Logging that should not ship" 'printStackTrace|println\(|Log\.(d|v|i|e|w)\('
scan "Intent / PendingIntent / exported" 'PendingIntent\.|FLAG_MUTABLE|FLAG_IMMUTABLE|exported|putExtra\(|(^|[^A-Za-z])Bundle\('
scan "Reflection / obfuscation hazards" 'Class\.forName|getIdentifier|javaClass\.name|::class\.java\.name'
scan "Build, deps, keep rules" '^[ \t]*(implementation|api|compileOnly|runtimeOnly)[ (]|minSdk|compileSdk|-keep'
scan "TODO / FIXME / HACK added" 'TODO|FIXME|HACK'

echo "## Changed files by area"
git diff --name-only "$base...$head" | awk -F/ '{print $1}' | sort | uniq -c | sort -rn
echo
echo "## Docs hygiene"
names=$(git diff --name-only "$base...$head")  # captured once: grep -q on a pipe can SIGPIPE under pipefail
if grep -q '^docs/.*CHANGELOG' <<<"$names"; then
  grep -q '^templates/.*CHANGELOG' <<<"$names" \
    && echo "OK: docs and templates changelog both touched" \
    || echo "WARN: docs/*CHANGELOG.md changed without templates/*CHANGELOG.md (copyTemplates overwrites docs/)"
else
  echo "No changelog change in this diff."
fi
echo "Tests touched: $(grep -cE '/(test|androidTest)/' <<<"$names" || true) file(s)"
