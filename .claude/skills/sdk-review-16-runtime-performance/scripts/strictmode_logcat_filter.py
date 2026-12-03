#!/usr/bin/env python3
"""Parse StrictMode violations from `adb logcat -v threadtime` output and attribute them to the SDK.

Usage:
  adb logcat -d -v threadtime > head.log
  strictmode_logcat_filter.py head.log [--base base.log] [--prefix com.clevertap.android.] [--pid <pid>] [--json]
  ... | strictmode_logcat_filter.py -            (read stdin)

What it does:
  - groups each StrictMode report (header + `at ...` stack lines) into one violation
  - type  = android.os.strictmode.<Type>Violation (DiskRead, DiskWrite, Network, LeakedClosable,
            LeakedSqlLiteObject, InstanceCount, UnbufferedIo, Custom (slow call), ...)
  - SDK   = the first stack frame that starts with --prefix (default com.clevertap.android.; the sample app
            package com.clevertap.demo is NOT counted as SDK)
  - main  = the thread id equals the process id (threadtime format)
  - with --base: marks signatures (type + top SDK frame, without the line number) that are NOT in the base log as NEW
Exit code: 0 = no SDK violation on main, 1 = SDK violation(s) on main found (or NEW ones when --base given), 2 = no StrictMode lines at all.
Read-only. Standard library only. Run with `python3 -I`.
"""
import json
import re
import sys
from collections import OrderedDict

LINE = re.compile(r'^\s*(\d\d-\d\d\s+[\d:.]+)\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+([^:]+?)\s*:\s?(.*)$')
TYPE = re.compile(r'android\.os\.strictmode\.(\w+Violation)')
DUR = re.compile(r'~duration=(\d+)\s*ms')
LINE_NO = re.compile(r':\d+\)$')
FRAME = re.compile(r'^\s*at\s+([\w.$<>]+)\(([^)]*)\)')


def parse(stream, prefix, pid_filter=None):
    cur = None
    out = []

    def flush():
        nonlocal cur
        if cur and cur["type"]:
            out.append(cur)
        cur = None

    saw = False
    for raw in stream:
        m = LINE.match(raw.rstrip("\n"))
        if not m:
            continue
        ts, pid, tid, lvl, tag, msg = m.groups()
        if pid_filter and pid != pid_filter:
            continue
        if tag.strip() != "StrictMode":
            if cur and tag.strip() != "StrictMode":
                flush()
            continue
        saw = True
        t = TYPE.search(msg)
        header = ("StrictMode policy violation" in msg or "VmPolicy violation" in msg
                  or t is not None or "never released" in msg or "Explicit termination" in msg)
        f = FRAME.match(msg)
        continuation = bool(cur) and cur["pid"] == pid and cur["tid"] == tid and not cur["frames"]
        if f is None and header and not (continuation and "policy violation" not in msg
                                         and "never released" not in msg):
            flush()
            cur = {"ts": ts, "pid": pid, "tid": tid, "type": None, "duration_ms": None,
                   "frames": [], "headline": msg.strip()[:160]}
        if cur is None:
            continue
        if t and cur["type"] is None:
            cur["type"] = t.group(1).replace("Violation", "")
        d = DUR.search(msg)
        if d and cur["duration_ms"] is None:
            cur["duration_ms"] = int(d.group(1))
        if cur["type"] is None and ("never released" in msg or "Explicit termination" in msg):
            cur["type"] = "LeakedClosable"
        if f:
            cur["frames"].append(f.group(1) + "(" + f.group(2) + ")")
    flush()
    for v in out:
        v["main"] = v["pid"] == v["tid"]
        v["sdk_frame"] = next((fr for fr in v["frames"] if fr.startswith(prefix)), None)
        # the line number is left out of the signature: it moves with every code change, so base and head would never match
        top = v["sdk_frame"] or (v["frames"][0] if v["frames"] else "no-stack")
        v["signature"] = f'{v["type"]} @ {LINE_NO.sub(")", top)}'
    return out, saw


def main(argv):
    path, base, prefix, pid, as_json = None, None, "com.clevertap.android.", None, False
    i = 0
    while i < len(argv):
        a = argv[i]
        if a == "--base": base = argv[i + 1]; i += 1
        elif a == "--prefix": prefix = argv[i + 1]; i += 1
        elif a == "--pid": pid = argv[i + 1]; i += 1
        elif a == "--json": as_json = True
        elif a in ("-h", "--help"): print(__doc__); return 0
        else: path = a
        i += 1
    if path is None:
        print(__doc__); return 2
    opener = (lambda p: sys.stdin if p == "-" else open(p, errors="replace"))
    viol, saw = parse(opener(path), prefix, pid)
    if not saw:
        print("NO_STRICTMODE_LINES: StrictMode was not enabled, or logcat was cleared. Not measured.")
        return 2
    base_sigs = set()
    if base:
        bv, _ = parse(opener(base), prefix, pid)
        base_sigs = {v["signature"] for v in bv}
    groups = OrderedDict()
    for v in viol:
        g = groups.setdefault(v["signature"], {"type": v["type"], "sdk_frame": v["sdk_frame"], "count": 0,
                                               "main": 0, "max_ms": 0, "new": bool(base) and v["signature"] not in base_sigs})
        g["count"] += 1
        g["main"] += 1 if v["main"] else 0
        g["max_ms"] = max(g["max_ms"], v["duration_ms"] or 0)
    sdk = {k: g for k, g in groups.items() if g["sdk_frame"]}
    if as_json:
        print(json.dumps({"total": len(viol), "sdk_signatures": sdk, "other_signatures": len(groups) - len(sdk)}, indent=2))
    else:
        print(f"TOTAL violations={len(viol)} distinct={len(groups)} from_SDK={len(sdk)} (prefix {prefix})")
        print(f"{'type':<20}{'count':>6}{'main':>6}{'max_ms':>8}  {'new':<4} top SDK frame")
        for k, g in sorted(sdk.items(), key=lambda kv: (-kv[1]["main"], -kv[1]["count"])):
            print(f"{g['type']:<20}{g['count']:>6}{g['main']:>6}{g['max_ms']:>8}  {'NEW' if g['new'] else '-':<4} {g['sdk_frame']}")
        others = [g for k, g in groups.items() if not g["sdk_frame"]]
        if others:
            print(f"(not from SDK: {sum(g['count'] for g in others)} reports in {len(others)} signatures; host app or framework)")
    bad = [g for g in sdk.values() if g["main"] and (g["new"] if base else True)]
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
