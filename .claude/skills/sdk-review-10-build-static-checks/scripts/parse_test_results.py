#!/usr/bin/env python3
"""Count tests / skipped / failures / errors from JUnit XML written by Gradle.

Usage:
  parse_test_results.py <results-dir> [<results-dir> ...] [--slow N] [--list-skipped] [--compare <other-dir>] [--json]

<results-dir> is usually <module>/build/test-results/testDebugUnitTest.
--compare: list tests whose outcome differs between the first dir and <other-dir>
           (use it on two runs of the same commit to spot flaky tests, or base vs head).
Exit code: 0 = all tests passed, 1 = failures or errors, 2 = no XML found.
Read-only. Standard library only.
"""
import glob
import json
import os
import sys
import xml.etree.ElementTree as ET


def load(dirs):
    cases = {}  # "class.name" -> (outcome, seconds, message)
    suites = 0
    for d in dirs:
        for path in sorted(glob.glob(os.path.join(d, "TEST-*.xml"))):
            try:
                root = ET.parse(path).getroot()
            except ET.ParseError:
                print(f"WARN: cannot parse {os.path.basename(path)}", file=sys.stderr)
                continue
            suites += 1
            for tc in root.iter("testcase"):
                key = f"{tc.get('classname', '?')}.{tc.get('name', '?')}"
                outcome, msg = "passed", ""
                for child in tc:
                    if child.tag in ("failure", "error", "skipped"):
                        outcome = "failed" if child.tag == "failure" else (
                            "error" if child.tag == "error" else "skipped")
                        msg = (child.get("message") or "").strip().splitlines()[:1]
                        msg = msg[0][:160] if msg else ""
                        break
                cases[key] = (outcome, float(tc.get("time") or 0), msg)
    return cases, suites


def main(argv):
    dirs, slow, list_skipped, compare, as_json = [], 5, False, None, False
    i = 0
    while i < len(argv):
        a = argv[i]
        if a == "--slow":
            slow = int(argv[i + 1]); i += 1
        elif a == "--list-skipped":
            list_skipped = True
        elif a == "--compare":
            compare = argv[i + 1]; i += 1
        elif a == "--json":
            as_json = True
        elif a in ("-h", "--help"):
            print(__doc__); return 0
        else:
            dirs.append(a)
        i += 1
    if not dirs:
        print(__doc__); return 2
    cases, suites = load(dirs)
    if not cases:
        print("NO_RESULTS: no TEST-*.xml found in " + ", ".join(dirs))
        return 2
    count = lambda o: sum(1 for v in cases.values() if v[0] == o)
    summary = {
        "suites": suites,
        "tests": len(cases),
        "passed": count("passed"),
        "skipped": count("skipped"),
        "failures": count("failed"),
        "errors": count("error"),
    }
    bad = sorted(k for k, v in cases.items() if v[0] in ("failed", "error"))
    out = {"summary": summary, "failed": [(k, cases[k][2]) for k in bad]}
    if list_skipped:
        out["skipped"] = sorted(k for k, v in cases.items() if v[0] == "skipped")
    out["slowest"] = [(k, round(v[1], 2)) for k, v in
                      sorted(cases.items(), key=lambda kv: -kv[1][1])[:slow]]
    if compare:
        other, _ = load([compare])
        diff = []
        for k in sorted(set(cases) | set(other)):
            a = cases.get(k, ("missing",))[0]
            b = other.get(k, ("missing",))[0]
            if a != b:
                diff.append((k, a, b))
        out["differs"] = diff
    if as_json:
        print(json.dumps(out, indent=2))
    else:
        s = summary
        print(f"TESTS={s['tests']} PASSED={s['passed']} SKIPPED={s['skipped']} "
              f"FAILURES={s['failures']} ERRORS={s['errors']} SUITES={s['suites']}")
        for k, m in out["failed"][:50]:
            print(f"  FAIL {k}  {m}")
        if len(bad) > 50:
            print(f"  ... {len(bad) - 50} more")
        for k in out.get("skipped", [])[:100]:
            print(f"  SKIP {k}")
        print("SLOWEST " + "; ".join(f"{k.split('.')[-2]}.{k.split('.')[-1]}={t}s" for k, t in out["slowest"]))
        for k, a, b in out.get("differs", [])[:100]:
            print(f"  DIFF {k}: {a} vs {b}")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
