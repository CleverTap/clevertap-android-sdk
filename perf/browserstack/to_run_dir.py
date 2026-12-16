#!/usr/bin/env python3
"""Turns a collected BrowserStack session into a folder that analysis/analyze.py understands.

Usage:
    python3 perf/browserstack/to_run_dir.py <collect output dir> <session id> <run dir> --prev 9.0.0 --cand 9.0.1

It takes:
- the benchmark JSON from the session's files (ctperf-benchmarkData.json, inside assets-*.zip);
- the phone facts FarmSetupTest wrote into the instrumentation log (lines "ctperf=device.*").

and writes:
    <run dir>/environment.txt
    <run dir>/round1/farm/com.clevertap.perf.macro-benchmarkData.json
"""
import json
import re
import sys
import zipfile
from pathlib import Path


CLASS_OF_TEST = {
    "coldStart": "com.clevertap.perf.macro.StartupBenchmark",
    "apiCall": "com.clevertap.perf.macro.ApiCallBenchmark",
    "goToBackground": "com.clevertap.perf.macro.BackgroundBenchmark",
    "pushEventFlood": "com.clevertap.perf.macro.FloodBenchmark",
}


def from_log(log: str) -> dict:
    """Rebuilds benchmarkData JSON from ExportTest's log lines, e.g.

    ctperf=result.coldStart[r1,com.clevertap.perf.host.cand].timeToInitialDisplayMs | median=154.2 runs=[162.8,154.2]
    """
    benchmarks: dict[str, dict] = {}
    pattern = r"ctperf=result\.(\w+\[[^\]]*\])\.([^ |]+) \| median=[^ ]+ runs=\[([^\]]*)\]"
    for name, metric, runs in set(re.findall(pattern, log)):
        b = benchmarks.setdefault(name, {
            "name": name,
            "className": CLASS_OF_TEST.get(name.split("[")[0], ""),
            "metrics": {},
        })
        values = [float(v) for v in runs.split(",") if v.strip()]
        b["metrics"][metric] = {"runs": values}
    return {"context": {"source": "instrumentation log"}, "benchmarks": list(benchmarks.values())}


def main() -> int:
    import argparse
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("collected")
    ap.add_argument("session")
    ap.add_argument("run_dir")
    ap.add_argument("--prev", required=True, help="previous SDK version in this run, e.g. 9.0.0")
    ap.add_argument("--cand", required=True, help="candidate SDK version in this run, e.g. 9.0.1")
    a = ap.parse_args()
    collected, session, run_dir = Path(a.collected), a.session, Path(a.run_dir)
    target = run_dir / "round1" / "farm"
    target.mkdir(parents=True, exist_ok=True)

    log = (collected / "full.log").read_text(errors="replace")
    out_json = target / "com.clevertap.perf.macro-benchmarkData.json"
    with zipfile.ZipFile(collected / f"assets-{session}.zip") as z:
        name = next((n for n in z.namelist() if n.endswith("ctperf-benchmarkData.json")), None)
        if name:
            out_json.write_bytes(z.read(name))
        else:
            # The farm returned no JSON (e.g. BrowserStack rejects ALL files when they exceed
            # 500 MB). ExportTest also logs every metric's individual runs, so rebuild from that.
            errors = [n for n in z.namelist() if n.endswith("bstack_error.txt")]
            if errors:
                print("Farm error:", z.read(errors[0]).decode().strip())
            out_json.write_text(json.dumps(from_log(log)))
            print("Results rebuilt from the instrumentation log")
    facts = dict(re.findall(r"ctperf=(device\.\w+|arg\.ctperf\.\w+) \| (.*)", log))
    session_json = json.loads((collected / f"session-{session}.json").read_text())
    env = {
        "serial": facts.get("device.serial", "unknown"),
        "model": facts.get("device.model", session_json.get("device", "")),
        "fingerprint": facts.get("device.fingerprint", ""),
        "sdk_int": session_json.get("os_version", ""),
        "is_emulator": "false",
        "rounds": facts.get("arg.ctperf.rounds", "1"),
        "iterations": facts.get("arg.ctperf.iterations", ""),
        "battery": facts.get("device.battery", ""),
        "load": facts.get("device.uptime", ""),
        "farm": "BrowserStack App Automate",
        "farm_session": session,
        "previous_version": a.prev,
        "candidate_version": a.cand,
        "kit_git_sha": "unknown",
    }
    (run_dir / "environment.txt").write_text("".join(f"{k}={v}\n" for k, v in env.items()))
    print(f"Run dir ready: {run_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
