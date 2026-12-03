#!/usr/bin/env bash
# Mechanical first pass for Phase 2 (concurrency): lists ADDED lines in a diff that match risky SDK patterns.
# Usage: risky_diff_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: verify each one by reading the code.
set -euo pipefail
base="${1:?usage: risky_diff_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"
for r in "$base" "$head"; do
  git rev-parse --verify -q "$r^{commit}" >/dev/null || { echo "error: unknown ref: $r" >&2; exit 2; }
done

scan() { # label, regex
  local out
  out=$(git diff -U0 "$base...$head" -- '*.kt' '*.java' '*.gradle' '*.pro' '*.xml' ':!*/src/test/*' ':!*/src/androidTest/*' 2>/dev/null \
    | RE="$2" awk '
        /^\+\+\+ b\// { f=substr($0,7); next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { line=substr($0,2); if (line ~ ENVIRON["RE"]) printf "%s:%d: %s\n", f, ln, line; ln++ }
      ' | head -40) || true  # head closes the pipe early: SIGPIPE must not abort the script under pipefail
  if [ -n "$out" ]; then echo "## $1"; echo "$out"; echo; fi
}

echo "# Risky-pattern scan: $base...$head"; echo
scan "New threads / executors (use CTExecutors instead)" 'Thread\(|Executors\.new|HandlerThread|CoroutineScope\(|GlobalScope|newSingleThreadExecutor|newFixedThreadPool'
scan "Main-thread touchpoints" 'Looper\.getMainLooper|runOnUiThread|MAIN_EXECUTOR|mainTask|(^|[^A-Za-z])Handler\('
scan "Blocking calls" 'Thread\.sleep|\.get\([ \t]*[0-9]|\.await\(|runBlocking|\.join\(\)'
scan "Disk / DB / network / prefs" 'getSharedPreferences|\.commit\(\)|SQLiteDatabase|HttpURLConnection|openFileInput|openFileOutput|StorageHelper\.(put|get)'
scan "Locks and visibility (check for races)" 'synchronized|@Synchronized|@Volatile|ReentrantLock|AtomicInteger|ConcurrentHashMap|Collections\.synchronized'
scan "Shared mutable collections" 'ArrayList<|HashMap<|mutableListOf|mutableMapOf|HashSet<|mutableSetOf'
scan "Catches that miss Errors or hide failures" 'catch \((e|ex|t): ?(Exception|Throwable)\)|catch \(Exception|catch \(Throwable|catch \(e: Exception\) \{[ \t]*\}'
scan "Atomicity and scope traps" 'getOrPut\(|lazy\(LazyThreadSafetyMode\.NONE|lazy\(NONE|runCatching|ThreadPoolExecutor\(|public synchronized|Thread\.currentThread\(\)\.getId|var .*(Job|CoroutineScope)|parentJob|\.cancel\('
scan "Hard-coded dispatchers" 'Dispatchers\.(IO|Default|Main)'
scan "Null-unsafe Kotlin" '!!|lateinit var'
scan "Context retention (should be applicationContext)" 'static .*Context|companion.*Context|var .*: (Activity|Context)|WeakReference'
scan "Logging that should not ship" 'printStackTrace|println\(|Log\.(d|v|i|e|w)\('
scan "Intent / PendingIntent / exported" 'PendingIntent\.|FLAG_MUTABLE|FLAG_IMMUTABLE|exported|putExtra\(|Bundle\('
scan "Reflection / obfuscation hazards" 'Class\.forName|getIdentifier|javaClass|::class\.java\.name|valueOf\('
scan "Build, deps, keep rules" '^[^/]*(implementation|api|compileOnly|runtimeOnly)[ (]|minSdk|compileSdk|-keep'
scan "TODO / FIXME / HACK added" 'TODO|FIXME|HACK'

echo "## Changed files by area"
git diff --name-only "$base...$head" | awk -F/ '{print $1}' | sort | uniq -c | sort -rn
echo
echo "## Docs hygiene"
if git diff --name-only "$base...$head" | grep -q '^docs/.*CHANGELOG'; then
  git diff --name-only "$base...$head" | grep -q '^templates/.*CHANGELOG' \
    && echo "OK: docs and templates changelog both touched" \
    || echo "WARN: docs/*CHANGELOG.md changed without templates/*CHANGELOG.md (copyTemplates overwrites docs/)"
else
  echo "No changelog change in this diff."
fi
echo "Tests touched: $(git diff --name-only "$base...$head" | grep -cE '/(test|androidTest)/' || true) file(s)"
