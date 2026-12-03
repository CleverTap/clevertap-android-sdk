#!/usr/bin/env bash
# OPTIONAL. Writes a SUGGESTION patch for lines ADDED in <base>..<head>, formatted by ktfmt (Kotlin) or
# google-java-format (Java). It never touches the repo: files are copied to a temp dir, formatted there,
# and only hunks that overlap added lines are kept. Review every hunk by hand: these tools are not the repo's
# own style (about 17% of existing Kotlin lines would change). Label the output "suggestion, style: ...".
# Usage: suggest_format_patch.sh <base> <head> <out.patch> [--tools-dir <dir with the two jars>]
# Jars (Maven Central only, verify SHA-256 against the .sha256 file next to each jar):
#   <tools-dir>/ktfmt/ktfmt-0.64-with-dependencies.jar
#   <tools-dir>/gjf/google-java-format-1.28.0-all-deps.jar
set -u
BASE="${1:?base}"; HEAD="${2:?head}"; OUT="${3:?out.patch}"; shift 3
TOOLS="${FMT_TOOLS_DIR:-}"
while [ $# -gt 0 ]; do case "$1" in --tools-dir) TOOLS="$2"; shift 2;; *) shift;; esac; done
KT="$TOOLS/ktfmt/ktfmt-0.64-with-dependencies.jar"; GJ="$TOOLS/gjf/google-java-format-1.28.0-all-deps.jar"
[ -f "$KT" ] || [ -f "$GJ" ] || { echo "no jars under '$TOOLS' (see header)" >&2; exit 64; }
command -v java >/dev/null || { echo "java not found" >&2; exit 64; }
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
printf 'root = true\n[*.{kt,kts}]\nindent_size = 4\nmax_line_length = 120\n' > "$W/.editorconfig"
: > "$OUT"
for f in $(git diff --name-only --diff-filter=AM "$BASE...$HEAD" -- '*.kt' '*.java' ':!*/build/*' ':!docs'); do
  ranges="$(git diff -U0 "$BASE...$HEAD" -- "$f" | awk '/^@@/{match($0,/\+[0-9]+(,[0-9]+)?/);s=substr($0,RSTART+1,RLENGTH-1);split(s,a,",");c=(a[2]==""?1:a[2]);if(c>0)printf "%d:%d ",a[1],a[1]+c-1}')"
  [ -n "$ranges" ] || continue
  mkdir -p "$W/in/$(dirname "$f")" "$W/out/$(dirname "$f")"
  git show "$HEAD:$f" > "$W/in/$f"; cp "$W/in/$f" "$W/out/$f"
  case "$f" in
    *.kt) [ -f "$KT" ] || continue
      cp "$W/.editorconfig" "$W/out/.editorconfig"
      (cd "$W/out" && java -jar "$KT" --kotlinlang-style --enable-editorconfig --do-not-remove-unused-imports --quiet "$f") >/dev/null 2>&1;;
    *.java) [ -f "$GJ" ] || continue
      args=(); for r in $ranges; do args+=(--lines "$r"); done   # range mode: untouched lines are never reformatted
      java --add-exports=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED --add-exports=jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED \
        --add-exports=jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED --add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED \
        --add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED --add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED \
        -jar "$GJ" --aosp --skip-sorting-imports --skip-removing-unused-imports "${args[@]}" "$W/in/$f" > "$W/out/$f" 2>/dev/null || cp "$W/in/$f" "$W/out/$f";;
  esac
  diff -U0 "$W/in/$f" "$W/out/$f" | awk -v R="$ranges" -v F="$f" '
    BEGIN{n=split(R,rs," ")}
    /^---|^\+\+\+/{next}
    /^@@/{ if(buf!="" && keep) printf "%s",hdr buf; buf=""; keep=0
           match($0,/-[0-9]+(,[0-9]+)?/);o=substr($0,RSTART+1,RLENGTH-1);split(o,a,",");s=a[1];c=(a[2]==""?1:a[2]);e=s+(c>0?c-1:0)
           for(i=1;i<=n;i++){split(rs[i],b,":"); if(s<=b[2]&&e>=b[1]) keep=1}
           hdr="--- a/" F "\n+++ b/" F "\n" $0 "\n"; hdr0=hdr; next}
    {buf=buf $0 "\n"}
    END{if(buf!="" && keep) printf "%s",hdr buf}' >> "$OUT"
done
echo "suggestion patch: $OUT ($(grep -c '^@@' "$OUT") hunks). NOT applied. Style: ktfmt --kotlinlang-style 120 cols (Kotlin), google-java-format --aosp (Java, 100 cols)."
