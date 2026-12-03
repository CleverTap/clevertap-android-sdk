#!/usr/bin/env bash
# Compare the public (and protected) API of two AARs: added / removed / changed classes and members.
# The repo has no binary-compatibility-validator, so this is the proof tool for "no break for wrappers".
# Usage: public_api_diff.sh <old.aar> <new.aar> [--out <dir>] [--keep-internal] [--prefix <package-prefix>]
#   --out <dir>        keep the extracted files and normalised API dumps there (default: a temp dir, removed at the end)
#   --keep-internal    keep Kotlin-internal mangled members (name$module_release) in the dump. Default: dropped,
#                      because Kotlin `internal` is public in bytecode but not API for Kotlin callers.
#   --prefix <pkg>     only classes whose name starts with this prefix (default: com.clevertap.)
# Needs: unzip, javap (JDK), awk, sort, comm. Read-only on the AARs.
# Limits: javap shows signatures, not annotations or Kotlin visibility; see references/wrapper-matrix.md.
set -euo pipefail

old="${1:-}"; new="${2:-}"
[ -f "$old" ] && [ -f "$new" ] || { echo "usage: public_api_diff.sh <old.aar> <new.aar> [--out dir] [--keep-internal] [--prefix pkg]" >&2; exit 2; }
shift 2
out=""; keep_internal=0; prefix="com.clevertap."
while [ $# -gt 0 ]; do
  case "$1" in
    --out) out="$2"; shift 2;;
    --keep-internal) keep_internal=1; shift;;
    --prefix) prefix="$2"; shift 2;;
    *) echo "unknown arg $1" >&2; exit 2;;
  esac
done
command -v javap >/dev/null || { echo "javap not found (install a JDK)" >&2; exit 1; }

if [ -z "$out" ]; then work=$(mktemp -d); cleanup=1; else mkdir -p "$out"; work="$out"; cleanup=0; fi
[ "$cleanup" = 1 ] && trap 'rm -rf "$work"' EXIT

# dump <aar> <label>  -> $work/<label>.api (sorted lines "class | member")
dump() {
  local aar="$1" label="$2" d="$work/$2"
  mkdir -p "$d/aar" "$d/classes"
  unzip -oq "$aar" classes.jar -d "$d/aar"
  # each of these may be absent in an AAR, so extract them one by one
  for f in AndroidManifest.xml proguard.txt META-INF/com/android/build/gradle/aar-metadata.properties; do
    unzip -oq "$aar" "$f" -d "$d/aar" 2>/dev/null || true
  done
  # libs/*.jar inside some AARs hold extra classes; include them
  unzip -oq "$aar" 'libs/*.jar' -d "$d/aar" 2>/dev/null || true
  for j in "$d"/aar/classes.jar "$d"/aar/libs/*.jar; do [ -f "$j" ] && unzip -oq "$j" '*.class' -d "$d/classes" 2>/dev/null || true; done
  ( cd "$d/classes" && find . -name '*.class' ! -name 'module-info.class' ! -name 'package-info.class' | sed 's#^\./##; s#\.class$##; s#/#.#g' | grep -F "$prefix" | LC_ALL=C sort ) > "$d/classnames.txt"
  # javap in batches; -protected shows public+protected members; -constants shows constant values
  : > "$d/javap.txt"
  split -l 400 "$d/classnames.txt" "$d/batch_"
  for b in "$d"/batch_*; do
    javap -protected -constants -cp "$d/classes" $(cat "$b") >> "$d/javap.txt" 2>>"$d/javap.err" || true
  done
  rm -f "$d"/batch_*
  # normalise: keep only classes whose header starts with public/protected; one line per member
  awk -v keepint="$keep_internal" '
    /^Compiled from/ { next }
    /^[^ ].*\{$/ || /^[^ ].* \{ *$/ {
      hdr=$0; sub(/ *\{ *$/, "", hdr); cls=""; pub=0
      if (hdr ~ /^(public|protected) /) pub=1
      # class name: word after class/interface/enum/@interface
      n=split(hdr, w, " "); for (i=1;i<=n;i++) if (w[i]=="class"||w[i]=="interface"||w[i]=="enum") { cls=w[i+1]; break }
      if (pub) print cls " | <header> " hdr
      next }
    /^}/ { cls=""; pub=0; next }
    /^  / { if (pub) { m=$0; sub(/^ +/, "", m);
              if (!keepint && m ~ /\$[A-Za-z0-9_]+(_release|_debug)?\(/ && m ~ /clevertap/) next;   # Kotlin internal mangling
              print cls " | " m } }
  ' "$d/javap.txt" | LC_ALL=C sort -u > "$work/$label.api"
}

echo "# Public API diff"
echo "old: $(basename "$old")"; echo "new: $(basename "$new")"; echo "prefix: $prefix  keep-internal: $keep_internal"
dump "$old" old; dump "$new" new
no=$(wc -l < "$work/old.api" | tr -d ' '); nn=$(wc -l < "$work/new.api" | tr -d ' ')
echo "members dumped: old=$no new=$nn  (classes: old=$(wc -l < "$work/old/classnames.txt" | tr -d ' ') new=$(wc -l < "$work/new/classnames.txt" | tr -d ' '))"
echo

LC_ALL=C comm -23 "$work/old.api" "$work/new.api" > "$work/removed.txt"   # only in old
LC_ALL=C comm -13 "$work/old.api" "$work/new.api" > "$work/added.txt"     # only in new

old_classes=$(awk -F' \\| ' '{print $1}' "$work/old.api" | LC_ALL=C sort -u)
new_classes=$(awk -F' \\| ' '{print $1}' "$work/new.api" | LC_ALL=C sort -u)
echo "$old_classes" > "$work/old.classes"; echo "$new_classes" > "$work/new.classes"
LC_ALL=C comm -23 "$work/old.classes" "$work/new.classes" > "$work/classes_removed.txt"
LC_ALL=C comm -13 "$work/old.classes" "$work/new.classes" > "$work/classes_added.txt"

echo "## Classes REMOVED from the public API (breaking for callers): $(wc -l < "$work/classes_removed.txt" | tr -d ' ')"
sed 's/^/  - /' "$work/classes_removed.txt"; echo
echo "## Classes ADDED: $(wc -l < "$work/classes_added.txt" | tr -d ' ')"
sed 's/^/  + /' "$work/classes_added.txt"; echo

# Members of classes that exist in both versions. A "key" is class + member name (methods end with "()"), so
# CHANGED = same key on both sides with a different signature (return type, params, modifiers, constant value).
# Overloads share a key, so an added overload next to an unchanged one is reported as ADDED only when the key is new.
awk -F' \\| ' '
  function key(c, m,   t, n, a) {
    t=m
    if (t ~ /^<header>/) return c " | <header>"
    sub(/ *=.*/, "", t); sub(/;$/, "", t)
    if (t ~ /\(/) { sub(/\(.*/, "", t); n=split(t, a, " "); return c " | " a[n] "()" }
    n=split(t, a, " "); return c " | " a[n]
  }
  FILENAME==ARGV[1] { gone[$1]=1; next }
  FILENAME==ARGV[2] { born[$1]=1; next }
  FILENAME==ARGV[3] { k=key($1,$2); rem[k]=rem[k] "\n      - " $2; rk[k]=1; next }
  FILENAME==ARGV[4] { k=key($1,$2); add[k]=add[k] "\n      + " $2; ak[k]=1; next }
  END {
    nch=0; nrm=0; nad=0
    for (k in rk) { c=substr(k,1,index(k," | ")-1); if (c in gone) continue
      if (k in ak) { ch[nch++]=k } else { rm[nrm++]=k } }
    for (k in ak) { c=substr(k,1,index(k," | ")-1); if (c in born) continue
      if (!(k in rk)) { ad[nad++]=k } }
    print "## CHANGED members (same class and name, different signature): " nch
    for (i=0;i<nch;i++) print "  " ch[i] rem[ch[i]] add[ch[i]]
    print ""
    print "## REMOVED members from classes that still exist (breaking): " nrm
    for (i=0;i<nrm;i++) print "  " rm[i] rem[rm[i]]
    print ""
    print "## ADDED members in classes that already existed: " nad
    for (i=0;i<nad;i++) print "  " ad[i] add[ad[i]]
  }
' "$work/classes_removed.txt" "$work/classes_added.txt" "$work/removed.txt" "$work/added.txt" | tee "$work/members_report.txt"
echo
echo "## Summary"
echo "classes removed: $(wc -l < "$work/classes_removed.txt" | tr -d ' ') | classes added: $(wc -l < "$work/classes_added.txt" | tr -d ' ') | member lines only in old: $(wc -l < "$work/removed.txt" | tr -d ' ') | only in new: $(wc -l < "$work/added.txt" | tr -d ' ')"
for v in old new; do
  m="$work/$v/aar/META-INF/com/android/build/gradle/aar-metadata.properties"
  echo "$v aar-metadata: $( [ -f "$m" ] && grep -E 'minCompileSdk|minAgpVersion|minCompileSdkExtension' "$m" | tr '\n' ' ' || echo 'not found in the AAR' )"
done
echo "Next: for each removed/changed item decide: documented break (changelog Breaking Changes, docs) or unintended. Manifest and proguard diffs: see the extracted files with --out."
if [ "$cleanup" = 0 ]; then
  diff -u "$work/old/aar/AndroidManifest.xml" "$work/new/aar/AndroidManifest.xml" > "$work/manifest.diff" || true
  diff -u "$work/old/aar/proguard.txt" "$work/new/aar/proguard.txt" > "$work/proguard.diff" || true
  echo "Files kept in: $work (old.api, new.api, removed.txt, added.txt, members_report.txt, manifest.diff, proguard.diff)"
fi
