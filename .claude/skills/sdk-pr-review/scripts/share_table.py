#!/usr/bin/env python3
"""Build ONE shareable table (MAJOR -> MEDIUM -> MINOR) from the phase files.
Columns: # | Label | Review point | Recommended fix.
usage: share_table.py <run_dir> --pr N --title T [--merge PRIMARY=ID,ID ...]
"""
import re, sys, glob, argparse, os
ap = argparse.ArgumentParser()
ap.add_argument("run_dir"); ap.add_argument("--pr", required=True); ap.add_argument("--title", default="")
ap.add_argument("--merge", action="append", default=[])
a = ap.parse_args()
merge = {}
for m in a.merge:
    p, rest = m.split("=", 1); merge[p] = rest.split(",")
dups = {d for v in merge.values() for d in v}
hdr = re.compile(r"^### \[(P\d+-\d+)\] (MAJOR|MEDIUM|MINOR) \| (.+?) \| (.+)$")
items = {}
for f in sorted(glob.glob(os.path.join(a.run_dir, "phase-*.md"))):
    cur = None
    for line in open(f, encoding="utf-8"):
        line = line.rstrip("\n")
        m = hdr.match(line)
        if m:
            cur = {"id": m[1], "label": m[2], "loc": m[3], "title": m[4], "status": "", "fix": ""}
            items[m[1]] = cur; continue
        if line.startswith("## "): cur = None
        if not cur: continue
        s = re.match(r"- \*\*Status:\*\* (\w[\w-]*)", line)
        if s: cur["status"] = s[1]
        pl = re.match(r"- \*\*In simple words:\*\* (.*)", line)
        if pl: cur["plain"] = pl[1]
        fx = re.match(r"- \*\*Fix:\*\* (.*)", line)
        if fx: cur["fix"] = fx[1]
def cell(t): return t.replace("|", "\\|").replace("\n", " ").strip()
order = {"MAJOR": 0, "MEDIUM": 1, "MINOR": 2}
rows = sorted((i for i in items.values() if i["id"] not in dups),
              key=lambda i: (order[i["label"]], i["id"]))
out = [f"# PR #{a.pr} review points: {a.title}", "",
       "Ordered MAJOR, then MEDIUM, then MINOR. Details per ID are in the full report (PR-%s-review.md)." % a.pr, "",
       "| # | Label | Review point | Recommended fix |", "|---|---|---|---|"]
for n, i in enumerate(rows, 1):
    tag = f" ({i['status']})" if i["status"] in ("PRE-EXISTING", "QUESTION", "NARROWED") else ""
    also = f" Also: {', '.join(merge[i['id']])}." if i["id"] in merge else ""
    pt = f"**{cell(i.get('plain') or i['title']).rstrip('.')}**{tag}. `{cell(i['loc'])}` [{i['id']}]{also}"
    out.append(f"| {n} | {i['label']} | {pt} | {cell(i['fix']) or 'Confirm with the team.'} |")
c = {k: sum(1 for r in rows if r["label"] == k) for k in order}
out += ["", f"Totals: MAJOR {c['MAJOR']}, MEDIUM {c['MEDIUM']}, MINOR {c['MINOR']}. Not run: build, tests, device."]
dest = os.path.join(a.run_dir, f"PR-{a.pr}-review-points.technical.md")
open(dest, "w", encoding="utf-8").write("\n".join(out) + "\n")
print("wrote", dest, c)
