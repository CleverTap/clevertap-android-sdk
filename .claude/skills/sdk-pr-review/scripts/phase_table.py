#!/usr/bin/env python3
"""Phase-wise deep-review tables: one section per phase (0..22), one row per finding.
Columns: ID | Label | Location | Issue | Why / Scenario | Recommended fix | Status.
usage: phase_table.py <run_dir> --pr N --title T
"""
import re, glob, os, argparse
ap = argparse.ArgumentParser()
ap.add_argument("run_dir"); ap.add_argument("--pr", required=True); ap.add_argument("--title", default="")
a = ap.parse_args()
NAMES = {
 17: "General baseline (every PR)", 0: "Regression catalog (known bugs and siblings)", 1: "Kotlin / Java quality",
 2: "Race conditions and concurrency", 3: "Main thread, ANR, performance", 4: "Lifecycle, memory, crashes",
 5: "Compatibility, R8, security, public API", 6: "Analytics and data correctness", 7: "Unit tests",
 8: "Size and dependencies", 9: "Release hygiene (changelog, docs, CI)", 10: "Build and static tools (run)",
 11: "Network and battery", 12: "Storage, DB migration, upgrade", 13: "UI, accessibility, RTL, dark mode",
 14: "Device and OS compatibility", 15: "Hybrid wrapper impact", 16: "Runtime performance (measured)", 18: "Security and privacy", 19: "Code conventions (naming, files)", 20: "Docs and public API design", 21: "Architecture and maintainability", 22: "Code formatting"}
hdr = re.compile(r"^### \[(P(\d+)-\d+)\] (MAJOR|MEDIUM|MINOR) \| (.+?) \| (.+)$")
order = {"MAJOR":0,"MEDIUM":1,"MINOR":2}
phases = {n: [] for n in NAMES}
notver = {n: [] for n in NAMES}
for f in sorted(glob.glob(os.path.join(a.run_dir, "phase-*.md"))):
    cur = None; sec = None; n0 = None
    for line in open(f, encoding="utf-8"):
        line = line.rstrip("\n")
        m = hdr.match(line)
        if m:
            cur = {"id":m[1],"label":m[3],"loc":m[4],"title":m[5],"status":"","why":"","scn":"","fix":""}
            phases[int(m[2])].append(cur); n0 = int(m[2]); sec = None; continue
        if line.startswith("## "):
            cur = None; sec = "nv" if "Not verified" in line else None; continue
        if sec == "nv" and n0 is not None and line.startswith("- ") and not re.match(r"(none|nothing)( reported)?\.?$", line[2:].strip(), re.I): notver[n0].append(line[2:])
        if not cur: continue
        for key, pat in (("status","Status"),("why","Why[^:]*"),("scn","Scenario"),("fix","Fix")):
            mm = re.match(r"- \*\*(%s):\*\* (.*)" % pat, line)
            if mm: cur[key] = mm[2]
def c(t): return (t or "-").replace("|","\\|").replace("\n"," ").strip()
out = [f"# PR #{a.pr} phase-wise deep review: {a.title}", "",
       "One section per review phase. Each row: what, where, why it matters, how to fix. Full evidence is in PR-%s-review.md." % a.pr, ""]
for n in sorted(NAMES, key=lambda x:(x!=17, x)):
    rows = sorted(phases[n], key=lambda i:(order[i["label"]], i["id"]))
    k = {l: sum(1 for r in rows if r["label"]==l) for l in order}
    out += [f"## Phase {n}: {NAMES[n]}", f"MAJOR {k['MAJOR']} | MEDIUM {k['MEDIUM']} | MINOR {k['MINOR']}", ""]
    if rows:
        out += ["| ID | Label | Location | Issue | Why / scenario | Recommended fix | Status |","|---|---|---|---|---|---|---|"]
        for r in rows:
            ws = c(r["why"]) + ((" Scenario: " + c(r["scn"])) if r["scn"] else "")
            out.append(f"| {r['id']} | {r['label']} | `{c(r['loc'])}` | {c(r['title'])} | {ws} | {c(r['fix'])} | {c(r['status'])} |")
    else:
        out.append("No findings.")
    if notver[n]:
        out += ["", "Not verified: " + "; ".join(notver[n])]
    out.append("")
dest = os.path.join(a.run_dir, f"PR-{a.pr}-phase-wise.technical.md")
open(dest,"w",encoding="utf-8").write("\n".join(out))
print("wrote", dest)
