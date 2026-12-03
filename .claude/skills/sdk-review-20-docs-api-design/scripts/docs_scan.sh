#!/usr/bin/env bash
# Mechanical first pass for Phase 20 (docs and public API design). Read-only.
# Usage: docs_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root)
# Uses a two-dot diff so it also works on `HEAD~40 HEAD`. Hits are hypotheses: verify each in the source.
set -euo pipefail
base="${1:?usage: docs_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT

git diff --name-only --diff-filter=AM "$base" "$head" -- 'clevertap-*/src/main/*.java' 'clevertap-*/src/main/*.kt' > "$tmp/src.txt" || true
echo "# Phase 20 docs/API scan: $base..$head"; echo

# 1. Added public declarations with no doc comment right above (annotations are skipped when looking up).
# Skips: @Override, private/internal/protected, files whose top-level type is internal/package-private/@RestrictTo,
# Kotlin constructor properties, and nested anonymous classes. Still a hypothesis list.
echo "## 1. New/changed public declarations without a doc comment"
export BASE="$base" HEAD="$head"
python3 -I - "$tmp/src.txt" <<'PY' | tee "$tmp/u.txt"
import re, subprocess, sys, os
base, head = os.environ["BASE"], os.environ["HEAD"]
files = [l.strip() for l in open(sys.argv[1]) if l.strip()]
def added_lines(f):
    d = subprocess.run(["git","diff","-U0",base,head,"--",f],capture_output=True,text=True).stdout
    out=set()
    for m in re.finditer(r"^@@ .*\+(\d+)(?:,(\d+))? @@",d,re.M):
        st=int(m.group(1)); c=int(m.group(2)) if m.group(2) is not None else 1
        out.update(range(st,st+c))
    return out
def top_type_hidden(L, java):
    for i,t in enumerate(L):
        if re.match(r"(public |internal |private |abstract |final |open |data |sealed |enum )*(class|interface|object|enum|@interface)\b",t) or re.match(r"(class|interface|object)\b",t):
            j=i-1; ann=[]
            while j>=0 and (L[j].startswith("@") or L[j].strip().startswith("@")): ann.append(L[j]); j-=1
            head=" ".join(ann)+" "+t
            if "RestrictTo" in head: return True
            if java: return not t.startswith("public")
            return bool(re.match(r"(internal|private)\b",t))
    return False
n=0
for f in files:
    if not os.path.isfile(f): continue
    L=open(f,errors="ignore").read().split("\n")
    java=f.endswith(".java")
    if top_type_hidden(L,java): continue
    add=added_lines(f)
    for ln in sorted(add):
        if ln>len(L): continue
        t=L[ln-1]
        if java:
            ok = re.match(r"^(    |\t)public\s",t) and not re.search(r"\bstatic\s+final\s",t) and "=" not in t.split("(")[0]
        else:
            ok = re.match(r"^(    |\t)?(public\s+)?(open\s+|abstract\s+|data\s+|sealed\s+|enum\s+|suspend\s+|inline\s+)*(fun|class|interface|object)\s",t) and not re.search(r"\b(private|internal|protected|override)\b",t)
        if not ok: continue
        j=ln-2
        ann=[]
        while j>=0 and L[j].strip().startswith("@"): ann.append(L[j].strip()); j-=1
        if any(a.startswith(("@Override","@RestrictTo","@VisibleForTesting")) for a in ann): continue
        if j>=0 and L[j].rstrip().endswith("*/"): continue
        print(f"{f}:{ln}: {t.strip()[:110]}"); n+=1
print(f"count: {n}")
PY
echo

# 2. New @Deprecated without a replacement hint.
echo "## 2. New @Deprecated without replacement (Java: {@link}/@deprecated text; Kotlin: ReplaceWith or message)"
n2=0
git diff -U6 "$base" "$head" -- 'clevertap-*/src/main/*.java' 'clevertap-*/src/main/*.kt' | awk '
  /^\+\+\+ b\//{f=substr($0,7); next}
  /^@@/{ctx=""; next}
  { ctx=ctx "\n" $0 }
  /^\+[ \t]*@Deprecated/ {
    if (f ~ /\.kt$/) { if ($0 !~ /ReplaceWith/ && $0 !~ /Deprecated\("/ ) print f ": Kotlin @Deprecated has no message/ReplaceWith: " $0 }
    else { want=1; file=f; line=$0; seen=0; n=split(ctx,a,"\n"); for(i=n;i>0&&i>n-12;i--){ if (a[i] ~ /(\{@link|@deprecated[^\n]*(Use|use|Replace|replace|Instead|instead))/) seen=1 } if(!seen) print f ": Java @Deprecated with no Javadoc @deprecated/{@link} above: " line }
  }' | sort -u | head -20 | tee "$tmp/d.txt"
n2=$(wc -l < "$tmp/d.txt" | tr -d ' '); echo "count: $n2"; echo

# 3. Loosely typed public API: Object / Map<String,Object> params added.
echo "## 3. Added public signatures using Object / Map<String, Object> / Any"
git diff -U0 "$base" "$head" -- 'clevertap-*/src/main/*.java' 'clevertap-*/src/main/*.kt' | awk '
  /^\+\+\+ b\//{f=substr($0,7); next}
  /^@@/{match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next}
  /^\+/{ t=substr($0,2); if (t ~ /(public[ \t]|fun[ \t])/ && t !~ /private|internal/ && t ~ /(\(|, )[^)]*(Object[ \t]+[a-z]|Object\.\.\.|Map<String, ?Object>|Map<String, ?Any\??>|: Any\??[,)])/) printf "%s:%d: %s\n", f, ln, substr(t,1,120); ln++ }' | head -20 | tee "$tmp/o.txt"
echo "count: $(wc -l < "$tmp/o.txt" | tr -d ' ')"; echo

# 4. docs/*.md, templates/*.md, README: code-block method calls on SDK types that do not exist in source.
echo "## 4. Doc code blocks calling methods not found in SDK source (simple check; Kotlin property getters are false positives)"
git ls-files 'clevertap-*/src/main/*.java' 'clevertap-*/src/main/*.kt' | xargs cat > "$tmp/all_src.txt" 2>/dev/null || true
n4=0
for f in $(git ls-files 'docs/*.md' 'templates/*.md' README.md EXAMPLES.md 2>/dev/null | grep -v CHANGELOG); do
  [ -f "$f" ] || continue
  awk '/^```/{ if(inb){inb=0} else {inb=1; lang=substr($0,4)}; next } inb && (lang=="java" || lang=="kotlin" || lang=="kt" || lang=="") { print $0 }' "$f" \
   | { grep -oE '(\b[A-Za-z_][A-Za-z0-9_]*\??)\.[a-zA-Z_][A-Za-z0-9_]*\(' || true; } | sed -E 's/.*\.([A-Za-z0-9_]+)\($/\1/' | sort -u \
   | while read -r m; do
      case "$m" in put|get|add|set|apply|build|toString|equals|show|start|init|create|let|also|printStackTrace|println|d|i|e|w|v|getString|putString|putExtra|getApplicationContext|getSystemService|startActivity|findViewById|setContentView|setOnClickListener|onCreate|forEach|map|filter|listOf|mapOf|arrayListOf|hashMapOf|launch|isEmpty|size|contains|equalsIgnoreCase|format|valueOf|parse|setText|getText|toJson|optString|optInt|optBoolean|getJSONObject|put*) continue;; esac
      grep -qw -- "$m" "$tmp/all_src.txt" || echo "$f: calls .$m(...) not found in SDK source"
    done
done > "$tmp/m.txt" || true
head -40 "$tmp/m.txt"
echo "count: $(wc -l < "$tmp/m.txt" | tr -d ' ')"; echo

# 5. TODO / FIXME / placeholder text added to docs.
echo "## 5. TODO / FIXME / TBD added in docs, templates, README, changelog"
git diff -U0 "$base" "$head" -- 'docs/*.md' 'templates/*.md' README.md CHANGELOG.md | awk '
  /^\+\+\+ b\//{f=substr($0,7); next}
  /^@@/{match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next}
  /^\+/{ if (substr($0,2) ~ /TODO|FIXME|TBD|XXX|lorem|coming soon/) printf "%s:%d: %s\n", f, ln, substr($0,2,110); ln++ }' | head -20 | tee "$tmp/t.txt"
echo "count: $(wc -l < "$tmp/t.txt" | tr -d ' ')"; echo

# 6. templates/ vs docs/ trap, sample app, changelog.
echo "## 6. Docs flow and sample"
changed=$(git diff --name-only "$base" "$head")
echo "$changed" | grep -q '^docs/.*\.md' && ! echo "$changed" | grep -q '^templates/' && echo "WARN: docs/*.md changed but templates/ not touched (copyTemplates overwrites docs/ for files that exist in templates/; docs-only files like NativeDisplay*.md are fine)" || echo "OK: no docs-only change of a templated file"
pub_changed=$(echo "$changed" | grep -cE '^clevertap-core/src/main/java/com/clevertap/android/sdk/(CleverTapAPI|CleverTapInstanceConfig)\.(java|kt)$' || true)
echo "CleverTapAPI/CleverTapInstanceConfig touched: $pub_changed; sample/ files touched: $(echo "$changed" | grep -c '^sample/' || true); changelog touched: $(echo "$changed" | grep -c 'CHANGELOG' || true)"
