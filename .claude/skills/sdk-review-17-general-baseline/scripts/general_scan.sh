#!/usr/bin/env bash
# Mechanical scan of ADDED lines in a diff. Usage: general_scan.sh <base> <head>
# Prints "pattern | file:line | text". Hits are leads, not findings.
set -u
BASE="${1:?base ref}"; HEAD="${2:-HEAD}"
git rev-parse --verify -q "$BASE" >/dev/null || { echo "unknown base ref: $BASE" >&2; exit 2; }
git rev-parse --verify -q "$HEAD" >/dev/null || { echo "unknown head ref: $HEAD" >&2; exit 2; }
TMP="$(mktemp)"; trap 'rm -f "$TMP"' EXIT
# file<TAB>line<TAB>kind(main|other)<TAB>text  for every added line
git diff -U0 "$BASE...$HEAD" -- . ':!*/build/*' | awk '
/^\+\+\+ b\//{f=substr($0,7);k=(f ~ /\.md$|\.json$|^docs\//)?"doc":(f ~ /\/test\/|\/androidTest\/|\/test_shared\/|^sample\/|\.gradle$|\.kts$/)?"other":"main";next}
/^@@/{match($0,/\+[0-9]+/);n=substr($0,RSTART+1,RLENGTH-1)+0;next}
/^\+/{ if (f!="") {print f "\t" n "\t" k "\t" substr($0,2)}; n++}' > "$TMP"
hit(){ # label kind regex
  RE="$3" awk -F'\t' -v L="$1" -v K="$2" '($3==K||(K=="any"&&$3!="doc")||K=="all") && $4 ~ ENVIRON["RE"] && !($4 ~ /xmlns|schemas\.android\.com|www\.w3\.org|apache\.org\/licenses/) {t=$4; sub(/^[ \t]+/,"",t); print L " | " $1 ":" $2 " | " substr(t,1,140)}' "$TMP"; }
{
hit debug-log main 'Log\.(d|v)\(|println\(|System\.out'
hit printStackTrace main 'printStackTrace\(\)'
hit non-null-assert main '[A-Za-z_)\]]!!([.[:space:])]|$)'
hit catch-throwable main 'catch \((e: )?Throwable|catch \(Throwable'
hit exit-kill main 'System\.exit|killProcess'
hit todo any '(TODO|FIXME|HACK|XXX)'
hit empty-catch any 'catch *\([^)]*\) *\{ *\}'
hit suppress any '@Suppress|@SuppressLint|@Ignore|noinspection'
hit hardcoded-url main 'https?://[A-Za-z0-9.-]+\.[a-z]+'
hit secret-like all '(api[_-]?key|secret|passw(or)?d|token|account[_-]?id)[ \t]*[=:][ \t]*"[A-Za-z0-9_-]{8,}"'
hit local-path all '/Users/[a-z]+|/home/[a-z]+|/private/tmp|scratchpad'
hit commented-code main '^[ \t]*//[ \t]*(val |var |fun |if \(|for \(|while \(|return[ ;]|[a-z][A-Za-z0-9]*\.[a-zA-Z][A-Za-z0-9]*\(.*\)[ \t]*;?[ \t]*$)'
} | sort -u
echo "--- commits with attribution trailers ---"
git log --format='%h %s%n%b' "$BASE..$HEAD" 2>/dev/null | grep -iE 'co-authored-by|generated with' | head
echo "--- changed files per top folder ---"
git diff --name-only "$BASE...$HEAD" | awk -F/ '{print $1}' | sort | uniq -c | sort -rn | head
