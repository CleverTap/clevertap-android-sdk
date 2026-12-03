#!/usr/bin/env python3
"""Insert (or refresh) a Summary table at the top of every phase-*.md in a run folder.
Columns: No. | Severity | Review (what is the issue) | Example (what could happen) | Recommended solution.
Idempotent: the table sits between <!-- summary-table:start --> and <!-- summary-table:end -->.
usage: phase_summary.py <run_dir>
"""
import re, sys, glob, os
S, E = "<!-- summary-table:start -->", "<!-- summary-table:end -->"
HEAD = re.compile(r"^### \[(P\d+-\d+)\] (MAJOR|MEDIUM|MINOR) \| (.+?) \| (.+)$")
RANK = {"MAJOR": 0, "MEDIUM": 1, "MINOR": 2}
ICON = {"MAJOR": "🔴 MAJOR", "MEDIUM": "🟠 MEDIUM", "MINOR": "🟡 MINOR"}
def cell(t, n=260):
    t = re.sub(r"\s+", " ", (t or "").replace("|", "\\|")).strip()
    return t if len(t) <= n else t[:n].rsplit(" ", 1)[0] + " ..."
def parse(lines):
    items, cur = [], None
    for ln in lines:
        m = HEAD.match(ln)
        if m:
            cur = dict(id=m[1], sev=m[2], loc=m[3], title=m[4], status="", plain="", scn="", fix="")
            items.append(cur); continue
        if ln.startswith("## "): cur = None
        if not cur: continue
        for k, pat in (("status", "Status"), ("plain", "In simple words"), ("scn", "Scenario"), ("fix", "Fix")):
            mm = re.match(r"- \*\*%s:\*\* (.*)" % pat, ln)
            if mm: cur[k] = mm[1]
    return items
for f in sorted(glob.glob(os.path.join(sys.argv[1], "phase-*.md"))):
    text = open(f, encoding="utf-8").read()
    text = re.sub(re.escape(S) + r".*?" + re.escape(E) + r"\n*", "", text, flags=re.S)
    lines = text.split("\n")
    items = sorted(parse(lines), key=lambda i: (RANK[i["sev"]], i["id"]))
    rows = [f"{S}", "## Summary table", ""]
    if items:
        rows += ["| No. | Severity | Review (what is the issue) | Example (what could happen) | Recommended solution |", "|---|---|---|---|---|"]
        for n, i in enumerate(items, 1):
            tag = f" [{i['status']}]" if i["status"] in ("PRE-EXISTING", "QUESTION", "NARROWED") else ""
            issue = f"**{cell(i['plain'] or i['title'], 200)}**{tag} `{cell(i['loc'], 90)}` ({i['id']})"
            rows.append(f"| {n} | {ICON[i['sev']]} | {issue} | {cell(i['scn'] or '-')} | {cell(i['fix'] or 'Confirm with the team.')} |")
    else:
        rows.append("No findings in this phase.")
    rows += ["", E, ""]
    # insert before the first finding or section heading
    k = next((x for x, l in enumerate(lines) if l.startswith("### [") or l.startswith("## ")), len(lines))
    lines[k:k] = rows
    open(f, "w", encoding="utf-8").write("\n".join(lines))
    print("table", os.path.basename(f), len(items), "rows")
