#!/usr/bin/env bash
# Phase 19 mechanical scan of ADDED lines and ADDED files. Usage: conventions_scan.sh <base> [head]
# Run it from the SDK repo root. Output: "label | file:line | text". Hits are LEADS, not findings.
# Read the neighbouring file before you report one (see references/false-positives.md).
set -u
BASE="${1:?base ref}"; HEAD="${2:-HEAD}"
git rev-parse --verify -q "$BASE" >/dev/null || { echo "unknown base ref: $BASE" >&2; exit 2; }
git rev-parse --verify -q "$HEAD" >/dev/null || { echo "unknown head ref: $HEAD" >&2; exit 2; }
command -v python3 >/dev/null || { echo "python3 is needed" >&2; exit 2; }
export BASE HEAD
python3 -I - <<'PY'
import os, re, subprocess, collections

BASE, HEAD = os.environ["BASE"], os.environ["HEAD"]
def git(*a):
    return subprocess.run(["git", *a], capture_output=True, text=True, errors="replace").stdout
def show(ref, path):
    r = subprocess.run(["git", "show", f"{ref}:{path}"], capture_output=True, text=True, errors="replace")
    return r.stdout if r.returncode == 0 else None

MAIN = re.compile(r'^(clevertap-[a-z]+|sample)/src/main/.*\.(kt|java)$')
SDK_MAIN = re.compile(r'^clevertap-[a-z]+/src/main/.*\.(kt|java)$')   # not the sample app
TEST = re.compile(r'^(clevertap-[a-z]+|test_shared)/src/(test|androidTest)/.*\.(kt|java)$')
RES = re.compile(r'^clevertap-[a-z]+/src/main/res/(drawable[^/]*|values[^/]*)/[^/]+\.(xml|png|webp|jpg)$')

# ---- changed files and added lines ----
status = {}
for l in git("diff", "--name-status", "-M30%", f"{BASE}...{HEAD}").splitlines():
    p = l.split("\t")
    if p[0][0] in "AM": status[p[1]] = p[0][0]
    elif p[0][0] == "R": status[p[2]] = "R"
added = collections.defaultdict(list)   # file -> [(lineno, text)]
cur = None; n = 0
for l in git("diff", "-U0", "-M30%", f"{BASE}...{HEAD}").splitlines():
    if l.startswith("+++ b/"): cur = l[6:]
    elif l.startswith("+++ "): cur = None
    elif l.startswith("@@"):
        n = int(re.search(r'\+(\d+)', l).group(1))
    elif l.startswith("+") and cur:
        added[cur].append((n, l[1:])); n += 1

hits = []
def migrated(f):
    # a move/rename or a Java<->Kotlin port: the code is old, so style hits would be legacy, not new code
    if status.get(f) == "R": return True
    if status.get(f) == "A":
        stem = f.rsplit(".", 1)[0]
        for ext in (".java", ".kt"):
            if stem + ext != f and show(BASE, stem + ext) is not None: return True
    return False
def hit(label, f, ln, text): hits.append((label, f, ln, text.strip()[:140]))

TYPE_KT = re.compile(r'^(?:@\w+(?:\([^)]*\))?\s+)*((?:(?:public|internal|private|abstract|open|final|sealed|data|enum|annotation|value|fun)\s+)*)(class|interface|object)\s+(\w+)')
for f in sorted(set(status) | set(added)):
    if f.endswith((".md", ".json", ".txt", ".pro")): continue
    is_new = status.get(f) in ("A", "R")
    moved = migrated(f)
    head_txt = show(HEAD, f)
    lines = added.get(f, [])

    # ---- file name vs top-level type (Kotlin, added/renamed files) ----
    if is_new and SDK_MAIN.match(f) and f.endswith(".kt") and head_txt:
        stem = os.path.basename(f)[:-3]
        tops = []
        for l in head_txt.splitlines():
            m = TYPE_KT.match(l)
            if m: tops.append((m.group(2), m.group(3)))
        funs = len(re.findall(r'^(?:(?:public|internal|private|inline|suspend)\s+)*fun\s', head_txt, re.M))
        if len(tops) == 1 and tops[0][1] != stem:
            hit("file-name-mismatch", f, 1, f"one top-level type `{tops[0][1]}` but file is `{os.path.basename(f)}` (SDK: 100% match)")
        elif len(tops) > 1 and stem not in [t[1] for t in tops] and not re.search(r'(s|Ext|Extensions|Xtensions)$', stem):
            hit("file-name-mismatch", f, 1, f"{len(tops)} top-level types ({', '.join(t[1] for t in tops[:4])}) and none is named `{stem}`")
        if "/src/main/kotlin/" in f:
            hit("kotlin-dir", f, 1, "SDK keeps Kotlin under src/main/java (0 files under src/main/kotlin)")
    # ---- new Java file in a Kotlin-only package ----
    if is_new and not moved and SDK_MAIN.match(f) and f.endswith(".java"):
        d = os.path.dirname(f)
        sibs = [x for x in git("ls-tree", "--name-only", HEAD, d + "/").splitlines() if x.endswith((".kt", ".java")) and x != f]
        js = [x for x in sibs if x.endswith(".java")]
        ks = [x for x in sibs if x.endswith(".kt")]
        if ks and not js:
            hit("java-in-kotlin-package", f, 1, f"new Java file; package already has {len(ks)} Kotlin and 0 Java files")
        else:
            hit("new-java-file", f, 1, "new Java file (last 150 commits: 109 new Kotlin vs 3 Java in src/main); ok only for a public Java-facing type, say why")

    # old file content for the m-prefix neighbour check
    base_txt = show(BASE, f) if status.get(f) == "M" else None
    base_has_m = bool(base_txt and re.search(r'\bm[A-Z]\w*\s*(=|;)', base_txt))

    base_tests_backtick = None
    if TEST.match(f) and base_txt:
        nb = len(re.findall(r'@Test[^\n]*\n(?:\s*@\w+[^\n]*\n)*\s*(?:suspend\s+)?fun\s+`', base_txt))
        na = len(re.findall(r'@Test[^\n]*\n(?:\s*@\w+[^\n]*\n)*\s*(?:suspend\s+)?fun\s+[^`\s]', base_txt))
        base_tests_backtick = nb >= na   # False = the file is written in the camel/test_ style: match it
    for ln, t in ([] if moved else lines):
        s = t.strip()
        if not s: continue
        main = bool(SDK_MAIN.match(f)); test = bool(TEST.match(f))
        # ---- package name ----
        if re.match(r'package\s', s) and re.search(r'package\s+[\w.]*([A-Z_])', s) and (main or test):
            hit("package-name", f, ln, s)
        # ---- class names ----
        if main:
            m = re.match(r'(?:public |private |protected |internal |abstract |final |static |sealed |data |open |enum |annotation |value |fun )*(?:class|interface|object|enum|@interface)\s+(\w+)', s)
            if m:
                nm = m.group(1)
                if not re.fullmatch(r'[A-Z][A-Za-z0-9]*', nm):
                    hit("type-name-not-pascal", f, ln, s)
                elif re.fullmatch(r'I[A-Z][a-z]\w*', nm) and re.search(r'\binterface\b', s):
                    hit("i-prefix-interface", f, ln, s + "   (SDK: about 16 of 123 interfaces; new code uses no prefix)")
                elif re.search(r'(Interface|Abstract\w*|Base\w*Impl)$', nm):
                    hit("type-suffix", f, ln, s)
        # ---- constants ----
        if main:
            m = re.search(r'\bconst val\s+(\w+)', s)
            if m and not re.fullmatch(r'[A-Z][A-Z0-9_]*', m.group(1)):
                hit("const-not-upper-snake", f, ln, s)
            m = re.search(r'\bstatic final\s+(?:String|int|long|boolean|float|double|char|short|byte)\s+(\w+)\s*=', s)
            if m and not re.fullmatch(r'[A-Z][A-Z0-9_]*', m.group(1)):
                hit("const-not-upper-snake", f, ln, s)
            # ---- m-prefixed fields ----
            if not base_has_m:
                if re.match(r'(?:private|protected)\s+(?:final\s+)?(?:volatile\s+)?[\w<>\[\],.? ]+\s+m[A-Z]\w*\s*(=|;)', s) or \
                   re.match(r'(?:private|internal|protected)\s+(?:lateinit\s+)?(?:val|var)\s+m[A-Z]\w*', s):
                    hit("m-prefix-field", f, ln, s + "   (SDK: 12 of 702 Java fields, 1 of 888 Kotlin props)")
            # ---- direct android.util.Log ----
            if re.search(r'\bLog\.(d|v|i|w|e|wtf)\(', s) and not f.endswith(("/Logger.java", "/PTLog.java")):
                hit("raw-Log", f, ln, s + "   (use the SDK Logger; see references/conventions.md)")
            # ---- wildcard imports ----
            if re.match(r'import\s+[\w.]+\.\*;?$', s):
                hit("wildcard-import", f, ln, s)
            # ---- Kotlin: support annotations, java-style null annotations ----
            if f.endswith(".kt") and re.search(r'@(NonNull|Nullable)\b', s):
                hit("nullable-annotation-in-kotlin", f, ln, s + "   (0 in Kotlin today; use `?`)")
            if re.search(r'import android\.support\.', s):
                hit("old-support-import", f, ln, s)
            # ---- Kotlin function names with underscore ----
            m = re.match(r'(?:(?:override|private|internal|public|protected|open|suspend|inline|abstract)\s+)*fun\s+(?:<[^>]+>\s*)?(?:[\w.<>?, ]+\.)?(\w+)\s*\(', s)
            if m and f.endswith(".kt") and not re.fullmatch(r'[A-Za-z][A-Za-z0-9]*', m.group(1)):
                hit("fun-name-not-camel", f, ln, s)
            # ---- long lines (detekt MaxLineLength = 120) ----
            if f.endswith(".kt") and len(t) > 120 and not s.startswith(("import ", "package ", "//", "*", "/*", "http")) and '"' not in s[:3]:
                hit("line-over-120", f, ln, f"{len(t)} chars: " + s[:90])
        # ---- tests ----
        if test:
            m = re.search(r'fun\s+(`[^`]+`|\w+)\s*\(', s)
            if m and f.endswith(".kt"):
                nm = m.group(1)
                ctx = "".join(x for _, x in lines[max(0, lines.index((ln, t)) - 3):lines.index((ln, t))])
                prev_test = "@Test" in ctx or (head_txt and re.search(r'@Test[^\n]*\n(?:\s*@\w+[^\n]*\n)*\s*[^\n]*fun\s+' + re.escape(nm), head_txt))
                if prev_test and not s.startswith(("override", "private", "internal")) and base_tests_backtick is not False:
                    if not nm.startswith("`"):
                        hit("test-name-not-backtick", f, ln, s + "   (new tests: 95% backtick sentence; older camel/test_ names are legacy)")
                    elif re.match(r'`given\b', nm, re.I):
                        hit("test-name-given-when-then", f, ln, s + "   (0 uses of given/when/then prefix in the SDK)")
            if re.search(r'^import\s+[\w.]+\.\*$', s) and False:  # tests use wildcards in 30% of files; not flagged
                pass
    # ---- test file name ----
    if is_new and not moved and TEST.match(f) and f.endswith(".kt") and head_txt and "@Test" in head_txt:
        if not re.search(r'Tests?\.kt$', f):
            hit("test-file-name", f, 1, "file with @Test not named `*Test.kt`")
        elif f.endswith("Tests.kt"):
            hit("test-file-name", f, 1, "`*Tests.kt` (SDK: 0 of 287; use `*Test.kt`)")
        # mirror of package
        cls = re.sub(r'Tests?\.kt$', '', os.path.basename(f))
        mod = f.split("/")[0]
        tp = os.path.dirname(f).split("/com/")[-1] if "/com/" in f else ""
        cand = [x for x in git("ls-tree", "-r", "--name-only", HEAD, f"{mod}/src/main/").splitlines()
                if os.path.basename(x).rsplit(".", 1)[0] == cls]
        if len(cand) == 1 and "/com/" in cand[0]:
            mp = os.path.dirname(cand[0]).split("/com/")[-1]
            if mp != tp:
                hit("test-package-mirror", f, 1, f"test package `{tp}` but `{cls}` lives in `{mp}`")

    # ---- resources: drawable files and string names ----
    if is_new and RES.match(f):
        base = os.path.basename(f).rsplit(".", 1)[0]
        if "/drawable" in f and not re.match(r'(ct|pt)_', base):
            hit("res-name-prefix", f, 1, f"drawable `{base}` has no `ct_`/`pt_` prefix (SDK: 38 of 38 drawables)")
    if RES.match(f) and "/values" in f:
        for ln, t in lines:
            m = re.search(r'<string\s+name="([^"]+)"', t)
            if m and not re.match(r'(ct|pt|com_clevertap)_', m.group(1)):
                hit("res-name-prefix", f, ln, f"string `{m.group(1)}` has no `ct_`/`pt_` prefix (SDK: 34 of 45 strings carry a prefix)")

    # ---- public new API without KDoc/Javadoc (SDK main, added files only, top-level types) ----
    if is_new and not moved and SDK_MAIN.match(f) and head_txt and "/internal/" not in f:
        L = head_txt.splitlines()
        for i, l in enumerate(L):
            pub = None
            if f.endswith(".kt"):
                m = TYPE_KT.match(l)
                if m and not re.search(r'\b(internal|private)\b', m.group(1)): pub = m.group(3)
            else:
                m = re.match(r'public\s+(?:abstract |final )*(?:class|interface|enum)\s+(\w+)', l)
                if m: pub = m.group(1)
            if pub:
                j = i - 1
                while j >= 0 and (L[j].strip().startswith("@") or not L[j].strip()): j -= 1
                if j < 0 or not L[j].strip().endswith("*/"):
                    hit("public-type-no-doc", f, i + 1, f"public `{pub}` has no KDoc/Javadoc (SDK: ~54% documented; a lead only if the type is reachable from the public API)")

out = sorted(set(hits))
for label, f, ln, text in out:
    print(f"{label} | {f}:{ln} | {text}")
print("--- counts per label ---")
for k, v in collections.Counter(h[0] for h in out).most_common():
    print(f"{v:4d} {k}")
print(f"--- changed files: {len(status)} | added lines scanned: {sum(len(v) for v in added.values())} ---")
PY
echo "--- reminder: PR title / squash subject = type(SDK-1234): text  (see references/conventions.md section 15); check it by hand ---"
