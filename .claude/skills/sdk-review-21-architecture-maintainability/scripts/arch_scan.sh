#!/usr/bin/env bash
# Phase 21 (architecture and maintainability) mechanical pass. Diff-oriented and read-only.
# Usage: arch_scan.sh <base-ref> [head-ref=HEAD]     (run from the repo root)
# Prints: new imports going the wrong way, size growth of big files, new static mutable state,
# new singletons, hidden-dependency calls, long or complex methods the diff touched, copy-paste
# hints, TODO/Deprecated debt, and a change-amplification count. All hits are hypotheses.
set -euo pipefail
base="${1:?usage: arch_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(git rev-parse --show-toplevel)"

echo "# Architecture scan: $base...$head"; echo
echo "## 1. Import graph (new edges, wrong direction, add-on modules)"
python3 -I "$here/import_graph.py" --repo "$repo" --diff "$base" "$head"
echo
python3 -I - "$repo" "$base" "$head" <<'PY'
import re, subprocess, sys, collections
repo, base, head = sys.argv[1:4]
def git(*a, check=True):
    r = subprocess.run(["git", "-C", repo, *a], capture_output=True)
    return r.stdout.decode("utf-8", "replace") if r.returncode == 0 or not check else ""
_cache = {}
def preload(rev, paths):
    paths = [p for p in paths if (rev, p) not in _cache]
    if not paths: return
    raw = subprocess.run(["git", "-C", repo, "cat-file", "--batch"], input="".join(f"{rev}:{p}\n" for p in paths).encode(), capture_output=True).stdout
    i = 0
    for p in paths:
        nl = raw.index(b"\n", i); h = raw[i:nl].split()
        if len(h) < 3: _cache[(rev, p)] = ""; i = nl + 1; continue
        n = int(h[2]); _cache[(rev, p)] = raw[nl+1:nl+1+n].decode("utf-8", "replace"); i = nl + 1 + n + 1
def show(rev, path):
    if (rev, path) not in _cache: preload(rev, [path])
    return _cache[(rev, path)]
MAIN = ("clevertap-core/src/main/", "clevertap-pushtemplates/src/main/", "clevertap-geofence/src/main/", "clevertap-hms/src/main/")
def is_main(p): return p.endswith((".kt", ".java")) and p.startswith(MAIN)

# changed files and added lines
changed, added = [], collections.defaultdict(list)   # path -> [(lineno, text)]
cur, ln = None, 0
for l in git("diff", "-M", "-U0", f"{base}...{head}", "--", "*.kt", "*.java").splitlines():
    if l.startswith("+++ b/"): cur = l[6:]; continue
    if l.startswith("@@"):
        m = re.search(r"\+(\d+)", l); ln = int(m.group(1)); continue
    if l.startswith("+") and not l.startswith("+++") and cur:
        added[cur].append((ln, l[1:])); ln += 1
status = git("diff", "-M", "--name-status", f"{base}...{head}").splitlines()
changed = [s.split("\t")[-1] for s in status if s[0] in "AMR" and is_main(s.split("\t")[-1])]
oldpath = {s.split("\t")[2]: s.split("\t")[1] for s in status if s[0] == "R"}
deleted_java = {p.rsplit("/", 1)[-1][:-5]: p for p in (s.split("\t")[-1] for s in status if s[0] == "D") if p.endswith(".java")}
ported = {}
for s_ in status:
    if s_[0] == "A":
        p = s_.split("\t")[-1]
        if p.endswith(".kt") and p.rsplit("/", 1)[-1][:-3] in deleted_java:
            ported[p] = deleted_java[p.rsplit("/", 1)[-1][:-3]]
oldpath.update(ported)
preload(head, changed); preload(base, [oldpath.get(p, p) for p in changed])
print("## 0. Ported files (Java deleted, Kotlin added): %d" % len(ported))
for k, v in list(ported.items())[:15]: print(f"  {v.rsplit('/',1)[-1]} -> {k.rsplit('/',1)[-1]}   (port-first rule: judge equivalence, not style)")
print()
main_added = {p: v for p, v in added.items() if is_main(p)}

def hits(title, rx, only_core=False, skip=None):
    out = []
    for p, ls in main_added.items():
        if title.startswith("Imports of other module") and p.startswith("clevertap-core/"): continue
        if title.startswith("Static access") and p.endswith(("CleverTapAPI.java", "CleverTapInstanceStore.kt")): continue
        for n, t in ls:
            if re.search(rx, t) and not (skip and re.search(skip, t)):
                out.append(f"{p}:{n}: {t.strip()[:150]}")
    print(f"## {title}: {len(out)}")
    for o in out[:25]: print("  " + o)
    if len(out) > 25: print(f"  ... {len(out)-25} more")
    print()

print(f"## 2. Size growth of big files (>=500 lines at head; main source only)")
rows = []
for p in changed:
    h = show(head, p).count("\n") + 1
    bt = show(base, oldpath.get(p, p)); b = bt.count("\n") + 1 if bt else 0
    if h >= 500: rows.append((h - b, h, b, p))
for d, h, b, p in sorted(rows, reverse=True):
    print(f"  {'+' if d>=0 else ''}{d:5d}  {b} -> {h}  {p}")
if not rows: print("  none")
print()

print("## 3. New static mutable state and singletons")
hits("Java static non-final fields added", r"^\s*(public |private |protected )?static (volatile )?(?!final)[\w<>\[\], ?]+ \w+( = [^;(]*(\(\))?)?;\s*$", skip=r"\bfinal\b|\(|class |interface ")
def static_kt_vars():
    out = []
    for p, ls in main_added.items():
        if not p.endswith(".kt"): continue
        src = show(head, p).split("\n")
        for n, t in ls:
            if not re.match(r"^\s*(@Volatile\s+)?(@JvmStatic\s+)?(internal |private |public )?(lateinit )?var \w+", t): continue
            ind = len(t) - len(t.lstrip()); owner = None
            if ind == 0: owner = "top level"
            else:
                for k in range(n - 2, -1, -1):
                    l = src[k]
                    if l.strip() and len(l) - len(l.lstrip()) < ind and re.search(r"(class|object|interface|fun|companion object)\b", l):
                        owner = l.strip()[:60]; break
            if owner and (owner == "top level" or re.match(r"(internal |private |public )?(companion )?object\b", owner)):
                out.append(f"{p}:{n}: [{owner}] {t.strip()[:110]}")
    print(f"## Kotlin `var` inside an `object`, companion or at top level (process-wide state): {len(out)}")
    for o in out[:25]: print("  " + o)
    print()
static_kt_vars()
hits("New `object` singletons / companion state holders", r"^\s*(internal |private |public )?object \w+")
hits("Mutable collections in a singleton or static (verify scope)", r"(static|companion|object).*(mutableListOf|mutableMapOf|HashMap|ArrayList|HashSet)", skip=r"^\s*(\*|//|/\*)|\w+\([^)]*\)\s*\{|unmodifiable")

print("## 4. Hidden dependencies (hard to test or inject)")
hits("Static access to instances from inside logic classes (the API class and the store themselves are skipped)", r"CleverTapAPI\.(getDefaultInstance|getGlobalInstance|instanceWithConfig|getInstances|getInstance)\(|CleverTapInstanceStore\.", skip=r"^$")
hits("Wall-clock calls (inject `Clock` instead)", r"System\.currentTimeMillis\(|Calendar\.getInstance\(|(?<![A-Za-z0-9_])Date\(\)|Instant\.now\(")
hits("New threads / executors outside `CTExecutors`", r"Executors\.new|\bnew Thread\(|\bThread\(|HandlerThread|GlobalScope|CoroutineScope\(")
hits("Direct SharedPreferences / Context-bound IO in logic (use stores)", r"getSharedPreferences\(|PreferenceManager\.")
hits("Android framework imports added to non-UI classes (review)", r"^import android\.(content\.Context|app\.Activity|os\.Looper)\b")
hits("Catch-all that hides failures", r"catch \((final )?(Exception|Throwable) |catch \(\w+: (Exception|Throwable)\) \{\s*\}")

print("## 5. Public surface")
hits("New public Kotlin classes/objects/interfaces in core (should usually be `internal` or `@RestrictTo`)",
     r"^(public )?(open |abstract |data |sealed |enum |fun )?(class|object|interface) \w+", skip=r"^\s*(internal|private)")
hits("New public Java classes in core", r"^public (final |abstract )?(class|interface|enum) \w+")
hits("Added @Deprecated (compat debt grows)", r"@Deprecated")
hits("Added TODO / FIXME / HACK", r"\b(TODO|FIXME|HACK)\b")
hits("Imports of other module internals from an add-on (core internals)", r"^import com\.clevertap\.android\.sdk\.(db|inapp|inbox|variables|product_config|network|response|login|validation)\.")

# ---- method length / complexity for touched methods
print("## 6. Long or complex methods that the diff touched (hint metrics, not exact)")
KT = re.compile(r'^\s*(?:(?:public|private|protected|internal|override|open|abstract|suspend|inline|static|final|synchronized|@\w+(?:\([^)]*\))?)\s+)*fun\s+(?:<[^>]+>\s*)?(?:[\w.<>?]+\.)?(\w+)\s*\(')
JV = re.compile(r'^\s*(?:(?:public|private|protected|static|final|synchronized|abstract|@\w+(?:\([^)]*\))?)\s+)+[\w<>\[\],.? ]+\s+(\w+)\s*\([^;]*$')
KEY = re.compile(r'\b(if|for|while|when|catch|case)\b|&&|\|\||\?:|->')
STR = re.compile(r'"(\\.|[^"\\])*"')
def methods(text, kt):
    L = text.split("\n"); rx = KT if kt else JV; res = []
    for i, line in enumerate(L):
        m = rx.match(line)
        if not m or re.match(r'\s*(if|for|while|switch|return|else|new)\b', line): continue
        j, depth, started = i, 0, False
        while j < len(L) and j - i < 1500:
            if j > i and not started and (not L[j].strip() or rx.match(L[j])): break   # expression body
            for ch in STR.sub('', L[j].split('//')[0]):
                if ch == '{': depth += 1; started = True
                elif ch == '}': depth -= 1
            if started and depth == 0: break
            if not started and L[j].rstrip().endswith(';'): break
            j += 1
        if started:
            cc = 1 + sum(len(KEY.findall(STR.sub('', x.split('//')[0]))) for x in L[i:j+1])
            res.append((m.group(1), i + 1, j + 1, j - i + 1, cc))
    return res
rowsm = []
for p in changed:
    kt = p.endswith(".kt"); hl = {n for n, _ in main_added.get(p, [])}
    if not hl: continue
    hm = methods(show(head, p), kt)
    bm = {}
    for name, s, e, ln_, cc in methods(show(base, oldpath.get(p, p)), kt): bm[name] = (ln_, cc)
    for name, s, e, ln_, cc in hm:
        if any(s <= n <= e for n in hl) and (ln_ > 60 or cc >= 15):
            b = bm.get(name)
            rowsm.append((ln_, cc, p, name, s, b))
for ln_, cc, p, name, s, b in sorted(rowsm, reverse=True)[:25]:
    prev = f"was {b[0]} lines / cc {b[1]}" if b else "NEW method"
    flag = "GREW" if b and (ln_ > b[0] or cc > b[1]) else ("NEW" if not b else "same/shrunk")
    print(f"  {ln_:4d} lines, cc~{cc:3d}  {p}:{s} {name}()  [{prev}] {flag}")
if not rowsm: print("  none")
print(f"  (limits used: >60 lines or cc>=15; detekt LongMethod/CyclomaticComplexMethod defaults are about 60 and 15)")
print()

# ---- duplicate hints: 6-line windows of added code that already exist elsewhere in main source
print("## 7. Copy-paste hints (6 added lines that also appear in another main file)")
def norm(t): return re.sub(r"\s+", " ", t.strip())
def windows(lines, k=6):
    ls = [norm(x) for x in lines]
    for i in range(len(ls) - k + 1):
        w = ls[i:i+k]
        if all(len(x) > 12 and not x.startswith(("import ", "//", "*", "/*", "@", "}", "package ")) for x in w):
            yield i, "\n".join(w)
idx = collections.defaultdict(set)
files = [f for f in git("ls-tree", "-r", "--name-only", head).splitlines() if is_main(f) and f not in main_added]
for f in files:
    for _, w in windows(show(head, f).split("\n")): idx[w].add(f)
seen = set(); dups = []
for p in main_added:
    hl = show(head, p).split("\n"); addn = {n for n, _ in main_added[p]}
    for i, w in windows(hl):
        if w in idx and {i + 1 + k for k in range(6)} <= addn and (p, tuple(sorted(idx[w]))[0]) not in seen:
            seen.add((p, tuple(sorted(idx[w]))[0])); dups.append(f"{p}:{i+1} repeats code in {sorted(idx[w])[0]}")
for d in dups[:15]: print("  " + d)
print(f"  total: {len(dups)}"); print()

# ---- change amplification
print("## 8. Change amplification")
allc = [s.split("\t")[-1] for s in status]
mods = collections.Counter(re.match(r"(clevertap-\w+|sample|docs|templates|test_shared)", f).group(1) for f in allc if re.match(r"(clevertap-\w+|sample|docs|templates|test_shared)", f))
tests = sum(1 for f in allc if "/test/" in f or "/androidTest/" in f)
mainf = [f for f in allc if is_main(f)]
pk = collections.Counter(re.sub(r".*/com/clevertap/android/(sdk/)?", "", f).split("/")[0] if "/" in re.sub(r".*/com/clevertap/android/(sdk/)?", "", f) else "(root)" for f in mainf)
print(f"  files changed: {len(allc)}  main source: {len(mainf)}  tests: {tests}  modules: {dict(mods)}")
print(f"  main-source files per package: {dict(pk.most_common(8))}")
if len(pk) >= 6: print("  WARN: touches 6+ packages; ask whether the change should be one seam instead")
PY
