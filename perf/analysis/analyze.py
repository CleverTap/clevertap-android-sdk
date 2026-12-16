#!/usr/bin/env python3
"""Turns the raw benchmark results of one gate run into a verdict and a report.

Usage:
    $PERF_VENV/bin/python perf/analysis/analyze.py <run output dir>

Writes <dir>/report.md (for people) and <dir>/summary.json (for CI, the release skill and history).
If <dir>/size-summary.json exists (written by the size checks), it is included in the verdict.

Every metric has exactly one role (see POLICY below, confirmed by the SDK team on 2026-11-26):

  BLOCK  Can stop a release. Verdict per metric:
         - INVALID if the run cannot be trusted for it: every run is 0 (nothing recorded), fewer
           than MIN_RUNS runs per build, or NOT SENSITIVE ENOUGH: half the width of the 95% range
           of the change is more than half the FAIL limit, so a FAIL-sized regression could have
           been missed. Example: memory range +0.04..+0.07 MB vs a 2 MB limit -> sensitive enough.
         - FAIL / WARN if the change is real (Mann-Whitney p < 0.01) and at least the FAIL / WARN
           limit. Example: heap +2.3 MB, p = 0.0001 -> FAIL.
         - PASS otherwise (no real change, or a real change below the WARN limit).
  INFO   Shown with its numbers and the smallest change the run could see, but NEVER passes or
         fails a release; the report says why (usually: too noisy on a device farm).
  CHECK  Sanity checks (e.g. a scenario that makes 100 calls must show 100 calls). If one fails,
         the run measured the wrong thing and the whole verdict is INVALID.

Overall verdict = the worst of all BLOCK rows, size checks and CHECK rows, in this order:
FAIL > INVALID > WARN > PASS. A run on an emulator, or with no BLOCK metric at all, is INVALID.
"""
from __future__ import annotations

import json
import math
import re
import sys
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np
from scipy.stats import mannwhitneyu

P_REAL = 0.01  # below this, a difference counts as real
# Fewest runs per build that can detect a change at all. With 3 runs against 3, the smallest
# p-value Mann-Whitney can ever give is 0.1, so nothing could fail, however large: a +50 ms
# regression would PASS. 5 against 5 is the smallest that can reach p < 0.01; 8 leaves a margin.
MIN_RUNS = 8
BOOTSTRAP_ROUNDS = 5000
RNG = np.random.default_rng(seed=20261125)  # fixed seed: the same data always gives the same report

LABELS = {
    "com.clevertap.perf.host.nosdk": "noSdk",
    "com.clevertap.perf.host.prev": "previous",
    "com.clevertap.perf.host.cand": "candidate",
}


@dataclass
class Rule:
    """The role of one metric, and its limits (candidate minus previous, in the metric's unit)."""

    role: str  # "BLOCK" | "INFO" | "CHECK"
    warn: float = 0.0
    fail: float = 0.0
    why: str = ""  # for INFO: why it does not block


MB = 1024.0  # memory metrics are in KB

# Matched against "<suite>/<metric>" in order; the first match wins.
POLICY: list[tuple[str, Rule]] = [
    (r".*/.*Count", Rule("CHECK")),
    (r"startup/memoryHeapSizeLastKb", Rule("BLOCK", warn=0.5 * MB, fail=2 * MB)),
    (r"startup/memoryRssAnonLastKb", Rule("BLOCK", warn=0.5 * MB, fail=2 * MB)),
    (r"startup/memoryRssFileLastKb", Rule("INFO", why="depends on the phone's file cache; two phones disagreed")),
    (r"startup/timeTo.*", Rule("INFO", why="too noisy on a device farm: a planted ~10 ms regression was missed")),
    (r".*/processCpuMs", Rule("INFO", why="CPU time spreads 5-15% on a farm phone; a 20 ms change could go unseen")),
    (r"startup/CT#initSumMs", Rule("INFO", why="sub-20 ms main-thread time spreads ~30% on a farm phone")),
    (r"api/CT#.*SumMs", Rule("INFO", why="sub-millisecond call times spread 15-136% in a full-app run")),
    (r"micro/.*", Rule("INFO", why="microbenchmark noise not measured yet")),
    (r"flood/.*", Rule("INFO", why="information only until a limit is agreed")),
]
DEFAULT_RULE = Rule("INFO", why="no policy for this metric yet")


def rule_for(suite: str, metric: str) -> Rule:
    key = f"{suite}/{metric}"
    for pattern, rule in POLICY:
        if re.fullmatch(pattern, key):
            return rule
    return DEFAULT_RULE


@dataclass
class Series:
    runs: dict[str, list[float]] = field(default_factory=lambda: defaultdict(list))


SUITE_OF_CLASS = {
    "StartupBenchmark": "startup",
    "ApiCallBenchmark": "api",
    "BackgroundBenchmark": "background",
    "FloodBenchmark": "flood",
}


def parse_case(name: str) -> tuple[str, str]:
    """Test name -> (package, case).

    "coldStart[r2,com.clevertap.perf.host.cand]"             -> (cand package, "coldStart")
    "apiCall[r1,com.clevertap.perf.host.prev,pushEvent_x100]" -> (prev package, "pushEvent_x100")
    The round (r1, r2, ...) is dropped: runs from all rounds belong to one sample.
    """
    m = re.search(r"\[([^\]]+)\]", name)
    params = m.group(1).split(",") if m else []
    pkg = next((p for p in params if p.startswith("com.clevertap.perf.host")), "")
    rest = [p for p in params if p != pkg and not re.fullmatch(r"r\d+", p)]
    return pkg, rest[0] if rest else name.split("[")[0]


def load(run_dir: Path) -> tuple[dict[tuple[str, str, str], Series], dict]:
    """Collects every run of every metric. Key: (suite, case, metric) -> build label -> values.

    Local runs keep one folder per suite (round*/startup/...). A device-farm run puts all
    suites in one JSON, so the suite then comes from the test class name.
    """
    data: dict[tuple[str, str, str], Series] = defaultdict(Series)
    contexts = []
    for path in sorted(run_dir.glob("round*/*/*benchmarkData.json")):
        suite_dir = path.parent.name  # startup | api | background | flood | micro-* | farm
        doc = json.loads(path.read_text())
        contexts.append(doc.get("context", {}))
        for bench in doc.get("benchmarks", []):
            name = bench["name"]
            if suite_dir.startswith("micro-"):
                suite, build, case = "micro", suite_dir.removeprefix("micro-"), name
            else:
                pkg, case = parse_case(name)
                build = LABELS.get(pkg, pkg)
                cls = bench.get("className", "").rsplit(".", 1)[-1]
                suite = SUITE_OF_CLASS.get(cls, suite_dir)
            for metric, values in bench.get("metrics", {}).items():
                data[(suite, case, metric)].runs[build].extend(float(v) for v in values.get("runs", []))
    return data, contexts[0] if contexts else {}


def cv(values: list[float]) -> float:
    a = np.asarray(values)
    return float(a.std(ddof=1) / a.mean()) if len(a) > 1 and a.mean() != 0 else 0.0


def median_diff_ci(a: list[float], b: list[float]) -> tuple[float, float, float]:
    """Median of b minus median of a, with a 95% bootstrap range."""
    a, b = np.asarray(a), np.asarray(b)
    diffs = [
        np.median(RNG.choice(b, len(b))) - np.median(RNG.choice(a, len(a)))
        for _ in range(BOOTSTRAP_ROUNDS)
    ]
    return float(np.median(b) - np.median(a)), float(np.percentile(diffs, 2.5)), float(np.percentile(diffs, 97.5))


FLOOD_CALLS = 10_000  # FloodBenchmark runs scenario pushEvent_x10000


def calls_in(case: str) -> int:
    """Calls one run makes: "pushEvent_x100" -> 100; the flood test -> 10,000; otherwise 1."""
    if case == "pushEventFlood":
        return FLOOD_CALLS
    m = re.search(r"_x(\d+)$", case)
    return int(m.group(1)) if m else 1


def judge(suite: str, case: str, metric: str, s: Series) -> dict:
    prev, cand, nosdk = s.runs.get("previous", []), s.runs.get("candidate", []), s.runs.get("noSdk", [])
    rule = rule_for(suite, metric)
    row: dict = {"suite": suite, "case": case, "metric": metric, "role": rule.role}
    for label, vals in (("noSdk", nosdk), ("previous", prev), ("candidate", cand)):
        if vals:
            row[label] = {"n": len(vals), "median": float(np.median(vals)), "p90": float(np.percentile(vals, 90)), "cv": cv(vals)}
    if nosdk and cand:
        d, lo, hi = median_diff_ci(nosdk, cand)
        row["sdk_cost"] = {"delta": d, "ci_low": lo, "ci_high": hi}
    if prev and cand:
        d, lo, hi = median_diff_ci(prev, cand)
        p = float(mannwhitneyu(prev, cand, alternative="two-sided").pvalue) if len(set(prev + cand)) > 1 else 1.0
        # Smallest change this run could reliably show: about the full width of the 95% range.
        row["regression"] = {"delta": d, "ci_low": lo, "ci_high": hi, "p": p, "detectable": hi - lo}

    if rule.role == "CHECK":
        # api/flood: the scenario's call count (noSdk is not run there). startup: CT#init is
        # entered exactly once per launch in every build (in noSdk it wraps an empty call).
        expected = calls_in(case) if suite in ("api", "flood") else 1
        bad = sorted({v for v in prev + cand + nosdk if v != expected})
        row["verdict"] = "INVALID" if bad else "PASS"
        if bad:
            row["reason"] = f"expected {expected} per run, saw {bad}: the run measured the wrong thing"
        return row

    if rule.role == "INFO":
        row["verdict"], row["reason"] = "INFO", rule.why
        return row

    # BLOCK
    row["limits"] = {"warn": rule.warn, "fail": rule.fail}
    reg = row.get("regression")
    if not reg:
        row["verdict"], row["reason"] = "INVALID", "previous or candidate has no runs"
    elif not any(prev) and not any(cand):
        row["verdict"], row["reason"] = "INVALID", "metric recorded no data (every run is 0)"
    elif min(len(prev), len(cand)) < MIN_RUNS:
        row["verdict"], row["reason"] = "INVALID", f"too few runs to detect a change ({min(len(prev), len(cand))} < {MIN_RUNS} per build)"
    elif (reg["ci_high"] - reg["ci_low"]) / 2 > rule.fail / 2:
        row["verdict"], row["reason"] = "INVALID", (
            f"not sensitive enough: the 95% range is +/-{fmt((reg['ci_high'] - reg['ci_low']) / 2, metric)}, "
            f"so a change of the FAIL size ({fmt(rule.fail, metric)}) could have been missed"
        )
    elif reg["p"] < P_REAL and reg["delta"] >= rule.fail:
        row["verdict"] = "FAIL"
    elif reg["p"] < P_REAL and reg["delta"] >= rule.warn:
        row["verdict"] = "WARN"
    else:
        row["verdict"] = "PASS"
    return row


ORDER = {"FAIL": 0, "INVALID": 1, "WARN": 2, "PASS": 3, "INFO": 4}


def fmt(v: float, metric: str) -> str:
    if metric == "timeNs":
        return f"{v / 1000:.2f} µs"
    if metric.endswith("Ms"):
        return f"{v:.2f} ms"
    if metric.endswith("Kb"):
        return f"{v / 1024:.2f} MB"
    return f"{v:.2f}"


def fmt_delta(x: dict | None, metric: str) -> str:
    if not x:
        return ""
    sign = "+" if x["delta"] >= 0 else ""
    return f"{sign}{fmt(x['delta'], metric)} ({fmt(x['ci_low'], metric)}..{fmt(x['ci_high'], metric)})"


def load_size_checks(run_dir: Path) -> list[dict]:
    """Rows from the size checks (size-summary.json), if they ran: [{check, verdict, detail}, ...]."""
    path = run_dir / "size-summary.json"
    return json.loads(path.read_text()).get("checks", []) if path.exists() else []


def overall_verdict(rows: list[dict], size_checks: list[dict], emulator: bool) -> tuple[str, str]:
    """(verdict, one-line reason). Only BLOCK rows, size checks and CHECK rows count."""
    if emulator:
        return "INVALID", "Dry run on an emulator; numbers are not valid"
    counted = [r["verdict"] for r in rows if r["role"] in ("BLOCK", "CHECK")] + [c["verdict"] for c in size_checks]
    if not any(r["role"] == "BLOCK" for r in rows):
        return "INVALID", "No blocking metric was measured"
    worst = min(counted, key=ORDER.get)
    reasons = {
        "FAIL": "At least one blocking check found a regression above its FAIL limit",
        "INVALID": "At least one blocking or sanity check could not be trusted; rerun",
        "WARN": "A real change above a WARN limit; review before releasing",
        "PASS": "No blocking check found a regression",
    }
    return worst, reasons[worst]


def write_report(run_dir: Path, rows: list[dict], env: dict, context: dict) -> str:
    emulator = env.get("is_emulator") == "true"
    size_checks = load_size_checks(run_dir)
    overall, why = overall_verdict(rows, size_checks, emulator)
    prev_v, cand_v = env.get("previous_version"), env.get("candidate_version")
    lines = [f"# SDK performance gate: {prev_v} -> {cand_v}", "", f"## Verdict: {overall}", "", f"{why}.", ""]
    if emulator:
        lines += ["> **DRY RUN ON AN EMULATOR. These numbers are not valid and must not be reported.**", ""]
    lines += [
        "**How to read this.** *Change* = candidate minus previous: what this release changes. "
        "*SDK cost* = candidate minus an app with no SDK: what an app pays for adding the SDK. "
        "Brackets show the 95% range (the true value almost certainly lies inside). *p* below 0.01 "
        "means the change is real, not luck. *Smallest visible change* = roughly the smallest change "
        "this run could have shown; anything smaller is invisible here. Raw numbers differ between "
        "phones, so only compare builds measured in the same run.",
        "",
        "## Blocks the release",
        "",
        "| Verdict | Metric | previous | candidate | Change (95% range) | p | Warn / Fail at | Smallest visible change |",
        "|---|---|---|---|---|---|---|---|",
    ]
    block = sorted((r for r in rows if r["role"] == "BLOCK"), key=lambda r: (ORDER[r["verdict"]], r["suite"], r["metric"]))
    for r in block:
        m, reg, lim = r["metric"], r.get("regression"), r.get("limits", {})
        med = lambda b: fmt(r[b]["median"], m) if b in r else ""
        lines.append(
            f"| {r['verdict']} | {r['suite']} / {m} | {med('previous')} | {med('candidate')} | {fmt_delta(reg, m)} | "
            f"{'' if not reg else f'{reg[chr(112)]:.2g}'} | +{fmt(lim.get('warn', 0), m)} / +{fmt(lim.get('fail', 0), m)} | "
            f"{'' if not reg else fmt(reg['detectable'], m)} |"
        )
    if size_checks:
        lines += ["", "## Size checks (exact counts, no noise)", "", "| Verdict | Check | Detail |", "|---|---|---|"]
        for c in sorted(size_checks, key=lambda c: ORDER.get(c["verdict"], 9)):
            lines.append(f"| {c['verdict']} | {c['check']} | {c.get('detail', '')} |")
    checks = [r for r in rows if r["role"] == "CHECK"]
    bad_checks = [r for r in checks if r["verdict"] != "PASS"]
    lines += ["", "## Sanity checks", "", f"{len(checks) - len(bad_checks)} of {len(checks)} passed."]
    lines += [f"- **INVALID** {r['suite']} / {r['case']} / {r['metric']}: {r['reason']}" for r in bad_checks]
    lines += [
        "",
        "## Information only (never blocks a release)",
        "",
        "| Metric | Case | no SDK | previous | candidate | SDK cost (95% range) | Change (95% range) | p | Smallest visible change | Why it does not block |",
        "|---|---|---|---|---|---|---|---|---|---|",
    ]
    for r in sorted((r for r in rows if r["role"] == "INFO"), key=lambda r: (r["suite"], r["case"], r["metric"])):
        m, reg = r["metric"], r.get("regression")
        med = lambda b: fmt(r[b]["median"], m) if b in r else ""
        lines.append(
            f"| {r['suite']} / {m} | {r['case']} | {med('noSdk')} | {med('previous')} | {med('candidate')} | "
            f"{fmt_delta(r.get('sdk_cost'), m)} | {fmt_delta(reg, m)} | {'' if not reg else f'{reg[chr(112)]:.2g}'} | "
            f"{'' if not reg else fmt(reg['detectable'], m)} | {r.get('reason', '')} |"
        )
    invalid_block = [r for r in block if r["verdict"] == "INVALID"]
    if invalid_block:
        lines += ["", "## Why some blocking rows are INVALID", ""]
        lines += [f"- **{r['suite']} / {r['metric']}**: {r['reason']}" for r in invalid_block]
    lines += [
        "",
        "## Setup",
        "",
        "| Setting | Value |",
        "|---|---|",
        f"| Phone | {env.get('model')} (serial {env.get('serial', 'n/a')}, Android API {env.get('sdk_int')}) |",
        f"| Build fingerprint | `{env.get('fingerprint')}` |",
        f"| Where | {env.get('farm', 'local adb')} {env.get('farm_session', '')} |",
        f"| CPU clocks locked | {context.get('cpuLocked', 'unknown')} |",
        f"| Rounds x runs per round | {env.get('rounds')} x {env.get('iterations')} |",
        f"| Battery / load at start | {env.get('battery')} / {env.get('load', '')} |",
        f"| Kit commit | {env.get('kit_git_sha')} |",
    ]
    (run_dir / "report.md").write_text("\n".join(lines) + "\n")
    (run_dir / "summary.json").write_text(json.dumps(
        {"verdict": overall, "reason": why, "environment": env, "size_checks": size_checks, "rows": rows}, indent=2))
    return overall


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    run_dir = Path(sys.argv[1])
    env = dict(
        line.split("=", 1) for line in (run_dir / "environment.txt").read_text().splitlines() if "=" in line
    )
    data, context = load(run_dir)
    if not data:
        print(f"No benchmark results found under {run_dir}")
        return 1
    rows = [judge(suite, case, metric, s) for (suite, case, metric), s in data.items()]
    overall = write_report(run_dir, rows, env, context)
    print(f"Verdict: {overall}. Report: {run_dir / 'report.md'}")
    return 0 if overall in ("PASS", "WARN") else 1


if __name__ == "__main__":
    sys.exit(main())
