#!/usr/bin/env python3
"""Proves analyze.py makes the right call on inputs with a KNOWN answer.

Run:  $PERF_VENV/bin/python perf/analysis/test_analyze.py
Every case prints PASS or FAIL; the script exits 1 if any case fails.

The runs are synthetic but realistic: memory in KB with a small spread (like the real farm runs),
start-up time in ms with a large spread.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import analyze  # noqa: E402

rng = np.random.default_rng(1)
MB = 1024.0
failures = 0


def series(prev, cand, nosdk=None):
    s = analyze.Series()
    s.runs["previous"].extend(prev)
    s.runs["candidate"].extend(cand)
    if nosdk is not None:
        s.runs["noSdk"].extend(nosdk)
    return s


def heap(mean_mb, n=20, spread_kb=10.0):
    return list(rng.normal(mean_mb * MB, spread_kb, n))


def check(name, got, want):
    global failures
    ok = got == want
    failures += 0 if ok else 1
    print(f"{'PASS' if ok else 'FAIL'}  {name}: got {got}, want {want}")


def verdict(prev, cand, suite="startup", metric="memoryHeapSizeLastKb", case="coldStart"):
    return analyze.judge(suite, case, metric, series(prev, cand))


# --- BLOCK metric (Java heap): limits warn +0.5 MB, fail +2 MB ---
check("heap +2.3 MB, real -> FAIL", verdict(heap(5.0), heap(7.3))["verdict"], "FAIL")
check("heap +0.8 MB, real -> WARN", verdict(heap(5.0), heap(5.8))["verdict"], "WARN")
check("heap +0.05 MB, real but tiny -> PASS", verdict(heap(5.0), heap(5.05))["verdict"], "PASS")
check("heap no change -> PASS", verdict(heap(5.0), heap(5.0))["verdict"], "PASS")
check("heap -1 MB (improvement) -> PASS", verdict(heap(5.0), heap(4.0))["verdict"], "PASS")
noisy = verdict(heap(5.0, spread_kb=3000), heap(5.0, spread_kb=3000))
check("heap with huge spread -> INVALID (not sensitive enough)", noisy["verdict"], "INVALID")
check("  ...and says why", "not sensitive enough" in noisy.get("reason", ""), True)
check("heap with only 5 runs -> INVALID (too few runs)", verdict(heap(5.0, n=5), heap(7.3, n=5))["verdict"], "INVALID")
check("heap all zeros -> INVALID (no data)", verdict([0.0] * 20, [0.0] * 20)["verdict"], "INVALID")
check("RSS anon +2.5 MB -> FAIL (also blocking)",
      verdict(heap(58.0), heap(60.5), metric="memoryRssAnonLastKb")["verdict"], "FAIL")

# --- INFO metrics never pass or fail ---
ttid = verdict(list(rng.normal(150, 15, 20)), list(rng.normal(250, 15, 20)), metric="timeToInitialDisplayMs")
check("start-up time +100 ms (huge) -> INFO, never FAIL", ttid["verdict"], "INFO")
check("  ...and says why it does not block", "noisy" in ttid.get("reason", ""), True)
check("RSS file -> INFO", verdict(heap(100.0), heap(110.0), metric="memoryRssFileLastKb")["verdict"], "INFO")
check("unknown metric -> INFO", verdict(heap(1.0), heap(2.0), metric="somethingNewMs")["verdict"], "INFO")

# --- CHECK rows (call counts) ---
ok_count = analyze.judge("api", "pushEvent_x100", "CT#pushEventCount", series([100.0] * 20, [100.0] * 20))
check("100 calls seen for pushEvent_x100 -> PASS", ok_count["verdict"], "PASS")
bad_count = analyze.judge("api", "pushEvent_x100", "CT#pushEventCount", series([100.0] * 20, [100.0] * 19 + [99.0]))
check("99 calls in one run -> INVALID", bad_count["verdict"], "INVALID")
init_count = analyze.judge("startup", "coldStart", "CT#initCount", series([1.0] * 20, [1.0] * 20, [1.0] * 20))
check("CT#init entered once in every build -> PASS", init_count["verdict"], "PASS")

# --- Overall verdict ---
block_pass = verdict(heap(5.0), heap(5.0))
block_fail = verdict(heap(5.0), heap(7.3))
info = ttid
check("overall: all blocking PASS -> PASS", analyze.overall_verdict([block_pass, info, ok_count], [], False)[0], "PASS")
check("overall: one blocking FAIL -> FAIL", analyze.overall_verdict([block_pass, block_fail, info], [], False)[0], "FAIL")
check("overall: a sanity check failed -> INVALID", analyze.overall_verdict([block_pass, bad_count], [], False)[0], "INVALID")
check("overall: FAIL beats INVALID", analyze.overall_verdict([block_fail, bad_count], [], False)[0], "FAIL")
check("overall: emulator -> INVALID", analyze.overall_verdict([block_pass], [], True)[0], "INVALID")
check("overall: only INFO rows -> INVALID", analyze.overall_verdict([info], [], False)[0], "INVALID")
check("overall: size check FAIL -> FAIL",
      analyze.overall_verdict([block_pass], [{"check": "download size", "verdict": "FAIL"}], False)[0], "FAIL")
check("overall: size check WARN, rest PASS -> WARN",
      analyze.overall_verdict([block_pass], [{"check": "download size", "verdict": "WARN"}], False)[0], "WARN")

print(f"\n{failures} failed")
sys.exit(1 if failures else 0)
