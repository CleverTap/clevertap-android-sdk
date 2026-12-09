#!/usr/bin/env python3
"""Regression catalog scanner.
  catalog_scan.py scan <base> [head=HEAD]   match a diff against every known bug and its family (run from the repo root)
  catalog_scan.py show <ID|FAMILY-ID>        print one entry or one family with all members
  catalog_scan.py list                       one line per entry
  catalog_scan.py render                     rewrite references/catalog.md from catalog.json
Hits are hypotheses: verify each one against the real code."""
import json, re, subprocess, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent
DATA = json.loads((HERE.parent / "references" / "catalog.json").read_text())
E = {e["id"]: e for e in DATA["entries"]}
F = {f["id"]: f for f in DATA["families"]}
FAM_OF = {}
for f in DATA["families"]:
    for m in f["members"]: FAM_OF.setdefault(m, []).append(f["id"])

def one(e):
    return f'{e["id"]} [{e["status"]}] {e["title"]}'

def render():
    out = ["# Regression catalog (generated from catalog.json; edit the JSON, then run `catalog_scan.py render`)", "",
           f"{len(E)} known bugs/races/risks in {len(F)} families. Each entry: symptom, root cause, what a reintroducing diff looks like (Signature), fix pattern, guard test, evidence.", ""]
    out.append("## Families (a hit on one member means: check ALL members and hunt for unreported siblings)")
    for f in DATA["families"]:
        out += [f'### {f["id"]} - {f["name"]}', f'- **Shared root cause:** {f["why"]}',
                f'- **Members:** ' + "; ".join(one(E[m]) for m in f["members"]),
                f'- **Hunt for unreported siblings:** {f["hunt"]}', ""]
    cats = {}
    for e in DATA["entries"]: cats.setdefault(e["cat"], []).append(e)
    out.append("## Entries by category")
    for c, es in cats.items():
        out += [f"### {c}", ""]
        for e in es:
            out += [f'#### {e["id"]} - {e["title"]}', f'- **Status:** {e["status"]}', f'- **Symptom:** {e["symptom"]}',
                    f'- **Root cause:** {e["cause"]}', f'- **Signature in a diff:** {e["sig"]}', f'- **Fix pattern:** {e["fix"]}',
                    f'- **Guard test:** {e["test"]}', f'- **Families:** {", ".join(FAM_OF.get(e["id"], [])) or "-"}',
                    f'- **Evidence:** {e["refs"]}', ""]
    dest = HERE.parent / "references" / "catalog.md"
    keep = ""  # hand-written CATALOG-ADD candidates at the end of catalog.md survive a render
    if dest.exists():
        old = dest.read_text(); mark = "\n---\n\n## CATALOG-ADD candidates"
        if mark in old: keep = old[old.index(mark):]
    dest.write_text("\n".join(out) + keep)
    print("wrote references/catalog.md")

def show(key):
    if key in F:
        f = F[key]; print(f'{f["id"]} - {f["name"]}\nwhy: {f["why"]}\nhunt: {f["hunt"]}\nmembers:')
        for m in f["members"]: print("  " + one(E[m]))
    elif key in E:
        e = E[key]
        for k in ("title", "status", "symptom", "cause", "sig", "fix", "test", "refs"): print(f"{k}: {e[k]}")
        print("families:", ", ".join(FAM_OF.get(key, [])))
    else: sys.exit(f"unknown id {key}")

def scan(base, head):
    diff = subprocess.run(["git", "diff", "-U0", f"{base}...{head}", "--", "*.kt", "*.java", "*.gradle", "*.pro", "*.xml", "*.md", "*.yml", "*.sh"],
                          capture_output=True, text=True, check=True).stdout
    files = subprocess.run(["git", "diff", "--name-only", f"{base}...{head}"], capture_output=True, text=True, check=True).stdout.split()
    added, cur, ln = [], None, 0
    for line in diff.splitlines():
        if line.startswith("+++ b/"): cur = line[6:]
        elif line.startswith("@@"):
            m = re.search(r"\+(\d+)", line); ln = int(m.group(1)) if m else 0
        elif line.startswith("+") and not line.startswith("+++"):
            added.append((cur, ln, line[1:])); ln += 1
    hits, touched = {}, {}
    for e in DATA["entries"]:
        for pat in e["patterns"]:
            rx = re.compile(pat)
            for f, n, txt in added:
                if re.search(r"/(src/test|src/androidTest)/|test_shared", f or ""): continue
                if rx.search(txt): hits.setdefault(e["id"], []).append((f, n, txt.strip()[:110]))
        for p in e["paths"]:
            for f in files:
                if p in f: touched.setdefault(e["id"], set()).add(f)
    print(f"# Regression sweep: {base}...{head} ({len(files)} files, {len(added)} added lines)\n")
    print("## A. Pattern hits (a known bug's signature appears in added lines)")
    if not hits: print("none")
    for i, hs in hits.items():
        print(f"- {one(E[i])}")
        for f, n, t in hs[:5]: print(f"    {f}:{n}: {t}")
        if len(hs) > 5: print(f"    ... {len(hs)-5} more")
    print("\n## B. Touched areas of known bugs (no pattern hit: check consciously)")
    for i, fs in touched.items():
        if i in hits: continue
        print(f"- {one(E[i])}  <- {', '.join(sorted(fs))[:150]}")
    if not [i for i in touched if i not in hits]: print("none")
    fam_hit = {}
    for i in set(hits) | set(touched):
        for fid in FAM_OF.get(i, []): fam_hit.setdefault(fid, set()).add(i)
    print("\n## C. Families triggered (check every member, then hunt for unreported siblings)")
    if not fam_hit: print("none")
    for fid, ids in sorted(fam_hit.items(), key=lambda kv: -len(kv[1])):
        f = F[fid]; print(f'- {fid} {f["name"]}  (triggered by: {", ".join(sorted(ids))})')
        print(f'    why: {f["why"]}'); print(f'    hunt: {f["hunt"]}')
        for m in f["members"]: print(f'    - {one(E[m])}')
    notable = [i for i in set(hits) | set(touched) if re.search(r"OPEN|REVERTED|IN PROGRESS", E[i]["status"])]
    print("\n## D. Open / reverted / in-progress items in touched areas")
    for i in notable: print(f"- {one(E[i])}")
    if not notable: print("none")

if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["scan"] and len(a) >= 2: scan(a[1], a[2] if len(a) > 2 else "HEAD")
    elif a[:1] == ["show"] and len(a) == 2: show(a[1])
    elif a[:1] == ["list"]: [print(one(e)) for e in DATA["entries"]]
    elif a[:1] == ["render"]: render()
    else: print(__doc__)
