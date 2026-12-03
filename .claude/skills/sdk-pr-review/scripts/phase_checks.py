#!/usr/bin/env python3
"""Per-phase checklist report with colour marks.
GREEN = checked, fine (dropped after verification / checked and fine / passed)
YELLOW = needs a human check (QUESTION, NARROWED, PRE-EXISTING, not verified)
RED = looks like a real bug (CONFIRMED finding)
usage: phase_checks.py <run_dir> --pr N --title T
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
R, Y, G = "🔴 RED", "🟡 YELLOW", "🟢 GREEN"
hdr = re.compile(r"^### \[(P(\d+)-\d+)\] (MAJOR|MEDIUM|MINOR) \| (.+?) \| (.+)$")
rows = {n: [] for n in NAMES}
def c(t): return (t or "-").replace("|","\\|").replace("\n"," ").strip()
def short(t, n=330): t = c(t); return t if len(t) <= n else t[:n].rsplit(" ",1)[0] + " ..."
for f in sorted(glob.glob(os.path.join(a.run_dir, "phase-*.md"))):
    n = int(re.search(r"phase-(\d+)-", f)[1]); cur = None; sec = None
    for line in open(f, encoding="utf-8"):
        line = line.rstrip("\n")
        m = hdr.match(line)
        if m:
            cur = {"id":m[1],"label":m[3],"loc":m[4],"title":m[5],"status":"","fix":""}
            rows[n].append(("find", cur)); sec = None; continue
        if line.startswith("## "):
            cur = None
            h = line.lower()
            sec = ("fine" if ("checked and fine" in h or "checks that passed" in h) else
                   "nv" if "not verified" in h else "drop" if "dropped" in h else None); continue
        if cur:
            s = re.match(r"- \*\*Status:\*\* (\S+)", line)
            if s: cur["status"] = s[1]
            fx = re.match(r"- \*\*Fix:\*\* (.*)", line)
            if fx: cur["fix"] = fx[1]
        elif sec and line.startswith("- ") and not re.match(r"(none|nothing)( reported)?\.?$", line[2:].strip(), re.I):
            rows[n].append((sec, line[2:]))
out = [f"# PR #{a.pr} phase checklist: {a.title}", "",
       "What every phase checked and how it came out.", "",
       "- 🟢 GREEN = checked, fine (verified OK or dropped as a false alarm)",
       "- 🟡 YELLOW = needs a human check (question, narrowed, pre-existing, or not verified)",
       "- 🔴 RED = looks like a real bug (confirmed finding)", ""]
tot = {R:0,Y:0,G:0}
body = []
for n in sorted(NAMES, key=lambda x:(x!=17, x)):
    items = []
    for kind, v in rows[n]:
        if kind == "find":
            st = v["status"]
            mark = R if st == "CONFIRMED" else Y
            items.append((mark, v["id"]+" "+v["label"], f"{c(v['title'])} (`{c(v['loc'])}`) [{st or 'n/a'}]", short(v["fix"])))
        elif kind == "fine":
            items.append((G, "check", short(v, 300), "-"))
        elif kind == "drop":
            low = v.lower()
            mark = Y if ("pre-existing" in low or "narrowed" in low and "harmless" not in low) else G
            items.append((mark, "check", short(v, 300), "-" if mark == G else "Pre-existing or reduced, confirm if it matters."))
        elif kind == "nv":
            items.append((Y, "not verified", short(v, 300), "Run or confirm this by hand."))
    items.sort(key=lambda i: [R,Y,G].index(i[0]))
    k = {m: sum(1 for i in items if i[0]==m) for m in (R,Y,G)}
    for m in k: tot[m] += k[m]
    body += [f"## Phase {n}: {NAMES[n]}", f"{R} {k[R]} | {Y} {k[Y]} | {G} {k[G]}", "",
             "| Mark | ID | What was checked / found | Fix or next step |", "|---|---|---|---|"]
    body += [f"| {m} | {i} | {t} | {f} |" for m,i,t,f in items] or ["| - | - | nothing recorded | - |"]
    body.append("")
out += [f"**Totals:** {R} {tot[R]} | {Y} {tot[Y]} | {G} {tot[G]}", ""] + body
dest = os.path.join(a.run_dir, f"PR-{a.pr}-phase-checks.technical.md")
open(dest,"w",encoding="utf-8").write("\n".join(out))
print("wrote", dest, tot)
