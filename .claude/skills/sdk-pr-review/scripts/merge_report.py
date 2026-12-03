#!/usr/bin/env python3
"""Merge phase-*.md findings files into one report. Usage:
merge_report.py <run-dir> --pr N --title T --sha S [--base B] [--type TYPE]
Writes <run-dir>/PR-<N>-review.md. Exits 1 and lists problems if a file breaks the finding format."""
import argparse, datetime, re, sys
from pathlib import Path

PHASES = {17: "General baseline (every PR)", 0: "Known-issue regression sweep", 1: "Kotlin", 2: "Race conditions and concurrency",
          3: "Main thread, ANR and performance", 4: "Lifecycle, memory and crash on input",
          5: "Compatibility, R8 and security", 6: "Analytics, data and identity", 7: "Unit tests",
          8: "Size and dependencies", 9: "Release hygiene", 10: "Build and static tools (run)",
          11: "Network and battery", 12: "Storage and upgrade", 13: "UI and accessibility",
          14: "Device and OS compatibility", 15: "Hybrid wrapper impact", 16: "Runtime performance (measured)", 18: "Security and privacy", 19: "Code conventions (naming, files)", 20: "Docs and public API design", 21: "Architecture and maintainability", 22: "Code formatting"}
HEAD = re.compile(r"^### \[P(\d+)-(\d+)\] (MAJOR|MEDIUM|MINOR) \| (.+?) \| (.+)$")
RANK = {"MAJOR": 0, "MEDIUM": 1, "MINOR": 2}

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("run_dir"); ap.add_argument("--pr", required=True); ap.add_argument("--title", default="")
    ap.add_argument("--sha", default="?"); ap.add_argument("--base", default="?"); ap.add_argument("--type", default="?")
    a = ap.parse_args()
    run = Path(a.run_dir)
    findings, problems, sections, notver, dropped, ran = [], [], {}, [], [], []
    for n in PHASES:
        files = sorted(run.glob(f"phase-{n}-*.md"))
        if not files:
            continue
        ran.append(n)
        text = files[0].read_text()
        lines = text.splitlines()
        body, cur_sec = [], None
        for i, ln in enumerate(lines, 1):
            if ln.startswith("# Phase"):
                continue
            if ln.startswith("### ["):
                m = HEAD.match(ln)
                if not m or int(m.group(1)) != n:
                    problems.append(f"{files[0].name}:{i}: bad finding heading: {ln[:80]}")
                else:
                    st = ""
                    for nxt in lines[i:i + 3]:
                        s = re.match(r"- \*\*Status:\*\* (\w[\w-]*)", nxt)
                        if s: st = s.group(1)
                    findings.append(dict(phase=n, id=f"P{n}-{m.group(2)}", label=m.group(3), loc=m.group(4), title=m.group(5), status=st or "?"))
            if ln.startswith("## Not verified"): cur_sec = notver; continue
            if ln.startswith("## Dropped"): cur_sec = dropped; continue
            if ln.startswith("## ") or ln.startswith("### ["):
                cur_sec = None  # any other heading ends the Not verified / Dropped list
            if cur_sec is not None and ln.strip().startswith("- "):
                item = ln.strip()[2:]
                if not re.match(r"(none|nothing)( reported)?\.?$", item.strip(), re.I):
                    cur_sec.append(f"P{n}: {item}")
                continue
            if cur_sec is None or ln.startswith("###"):
                body.append(ln)
        sections[n] = "\n".join(body).strip()
    if problems:
        print("FORMAT PROBLEMS:\n" + "\n".join(problems)); sys.exit(1)
    findings.sort(key=lambda f: (RANK[f["label"]], f["phase"], f["id"]))
    cnt = {k: sum(1 for f in findings if f["label"] == k and f["status"] != "PRE-EXISTING") for k in RANK}
    pre = sum(1 for f in findings if f["status"] == "PRE-EXISTING")
    q = sum(1 for f in findings if f["status"] == "QUESTION")
    verdict = ("Needs rework" if cnt["MAJOR"] >= 3 else "Merge after fixing the MAJOR items" if cnt["MAJOR"]
               else "Ready to merge after the MEDIUM items are fixed or accepted" if cnt["MEDIUM"] else "Ready to merge")
    # overlaps: same location in different phases
    seen, overlaps = {}, []
    for f in findings:
        k = f["loc"]
        if k in seen and seen[k]["phase"] != f["phase"]:
            overlaps.append(f"{seen[k]['id']} and {f['id']} both cite {k}")
        seen.setdefault(k, f)
    out = [f"# Code Review: PR #{a.pr} - {a.title}",
           f"Base: {a.base} | Head @ {a.sha} | Type: {a.type} | Reviewed: {datetime.date.today()}", "",
           f"**Verdict (suggested, confirm before sending):** {verdict}",
           f"**Counts:** MAJOR {cnt['MAJOR']} | MEDIUM {cnt['MEDIUM']} | MINOR {cnt['MINOR']} | Pre-existing {pre} | Questions {q}",
           "**Highest-value fix:** " + (f"{findings[0]['id']} - {findings[0]['title']}" if findings else "none"), "",
           "## Summary table", "| ID | Label | Location | Issue | Status |", "|---|---|---|---|---|"]
    for f in findings:
        out.append(f"| {f['id']} | {f['label']} | `{f['loc']}` | {f['title'].replace('|', chr(92) + '|')} | {f['status']} |")
    if not findings: out.append("| - | - | - | No findings | - |")
    out.append("")
    for n, name in PHASES.items():
        out.append(f"## Phase {n} - {name}")
        out.append(sections[n] if n in sections else "_Not run for this review._")
        out.append("")
    out += ["## Not verified"] + ([f"- {x}" for x in notver] or ["- Nothing reported."]) + [""]
    out += ["## Dropped / narrowed"] + ([f"- {x}" for x in dropped] or ["- Nothing reported."]) + [""]
    out += ["## Footer", f"Phases run: {', '.join(map(str, ran)) or 'none'}. Commit reviewed: {a.sha}. "
            "Each MAJOR was re-verified by the orchestrator against the head source before this report."]
    if overlaps: out += ["Cross-phase overlaps to dedupe: " + "; ".join(overlaps)]
    dest = run / f"PR-{a.pr}-review.md"
    dest.write_text("\n".join(out) + "\n")
    print(f"wrote {dest}  MAJOR={cnt['MAJOR']} MEDIUM={cnt['MEDIUM']} MINOR={cnt['MINOR']} pre={pre} q={q}")
main()
