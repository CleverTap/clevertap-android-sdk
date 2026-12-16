#!/usr/bin/env python3
"""RESEARCH tool: exact method-call comparison of two SDK versions from ART method traces.

Usage:
    python3 perf/analysis/research/method_trace_diff.py <dir> <prev mapping.txt> <cand mapping.txt> [thread]

<dir> holds mt_prev_<N>.trace and mt_cand_<N>.trace, recorded with
    am start -W -n <pkg>/<activity> --start-profiler <file> --streaming
on a rootable emulator (method tracing of a release build needs ro.debuggable=1).

Unlike CPU sampling, method tracing records EVERY call, so call counts are exact. Timings are
inflated by the tracing itself and are only used to rank where extra work goes.

For the chosen thread ("main" by default, or "all"):
  calls      = how many times each method was entered (exact)
  incl_ms    = thread-CPU time inside the method including what it calls (outermost calls only,
               so recursion is not counted twice)
Methods are named via each build's R8 mapping before comparing (builds are obfuscated
differently). Output: methods whose average calls / inclusive time grew most from prev to cand.
"""
import re
import struct
import sys
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from r8_mapping import load_mapping  # noqa: E402


def parse(path: Path):
    """Returns (methods {id: (cls, name, sig)}, threads {tid: name}, events [(tid, mid, action, tcpu)])."""
    data = path.read_bytes()
    assert data[:4] == b"SLOW", f"{path}: not an ART binary trace"
    version, offset = struct.unpack_from("<HH", data, 4)
    rec = struct.unpack_from("<H", data, 16)[0] if (version & 0x0F) >= 3 else 10
    methods, threads, events = {}, {}, []
    pos = offset
    n = len(data)
    while pos + 2 <= n:
        tid = struct.unpack_from("<H", data, pos)[0]
        if tid == 0:  # special record
            op = data[pos + 2]
            pos += 3
            if op == 1:  # new method: u16 length + "0xID\tclass\tname\tsig\tsource\n"
                ln = struct.unpack_from("<H", data, pos)[0]
                for line in data[pos + 2: pos + 2 + ln].decode(errors="replace").splitlines():
                    parts = line.split("\t")
                    if len(parts) >= 4:
                        methods[int(parts[0], 16)] = (parts[1], parts[2], parts[3])
                pos += 2 + ln
            elif op == 2:  # new thread: u16 tid + u16 length + name
                t, ln = struct.unpack_from("<HH", data, pos)
                threads[t] = data[pos + 4: pos + 4 + ln].decode(errors="replace")
                pos += 4 + ln
            elif op == 3:  # trace summary: u32 length + text
                ln = struct.unpack_from("<I", data, pos)[0]
                summary = data[pos + 4: pos + 4 + ln].decode(errors="replace")
                for line in summary.split("*methods", 1)[-1].splitlines():
                    parts = line.split("\t")
                    if len(parts) >= 4 and parts[0].startswith("0x"):
                        methods.setdefault(int(parts[0], 16), (parts[1], parts[2], parts[3]))
                for line in summary.split("*threads", 1)[-1].split("*methods", 1)[0].splitlines():
                    m = re.match(r"(\d+)\t(.*)", line)
                    if m:
                        threads.setdefault(int(m.group(1)), m.group(2))
                pos += 4 + ln
            else:
                break
        else:
            if pos + rec > n:
                break
            mv = struct.unpack_from("<I", data, pos + 2)[0]
            tcpu = struct.unpack_from("<I", data, pos + 6)[0]
            events.append((tid, mv & ~0x3, mv & 0x3, tcpu))
            pos += rec
    return methods, threads, events


def name_of(meth, mapping) -> str:
    cls, name, _sig = meth
    key = f"{cls}.{name}"
    if key in mapping:
        return mapping[key]
    if cls in mapping and " | " not in mapping[cls]:
        return f"{mapping[cls]}.{name}"
    return key


def analyse(path: Path, mapping: dict, thread: str):
    methods, threads, events = parse(path)
    main_tids = {t for t, nm in threads.items() if nm == "main"}
    calls = defaultdict(int)
    incl = defaultdict(float)
    stacks: dict[int, list] = defaultdict(list)
    depth: dict[tuple, int] = defaultdict(int)
    total_calls = 0
    for tid, mid, action, tcpu in events:
        if thread == "main" and tid not in main_tids:
            continue
        st = stacks[tid]
        if action == 0:  # enter
            calls[mid] += 1
            total_calls += 1
            depth[(tid, mid)] += 1
            st.append((mid, tcpu))
        else:  # exit or unwind: pop until this method
            while st:
                m, t0 = st.pop()
                depth[(tid, m)] -= 1
                if depth[(tid, m)] == 0:
                    incl[m] += (tcpu - t0) / 1000.0
                if m == mid:
                    break
    named_calls, named_incl = defaultdict(int), defaultdict(float)
    for mid, c in calls.items():
        nm = name_of(methods.get(mid, ("?", hex(mid), "")), mapping)
        named_calls[nm] += c
        named_incl[nm] += incl.get(mid, 0.0)
    return total_calls, named_calls, named_incl


def main() -> int:
    folder = Path(sys.argv[1])
    maps = {"prev": load_mapping(Path(sys.argv[2])), "cand": load_mapping(Path(sys.argv[3]))}
    thread = sys.argv[4] if len(sys.argv) > 4 else "main"
    avg = {}
    for b in ("prev", "cand"):
        files = sorted(folder.glob(f"mt_{b}_*.trace"))
        c_acc, i_acc, totals = defaultdict(float), defaultdict(float), []
        for f in files:
            tot, c, i = analyse(f, maps[b], thread)
            totals.append(tot)
            for k, v in c.items():
                c_acc[k] += v
            for k, v in i.items():
                i_acc[k] += v
        k = max(len(files), 1)
        avg[b] = ({x: v / k for x, v in c_acc.items()}, {x: v / k for x, v in i_acc.items()})
        print(f"{b}: {len(files)} traces, {thread}-thread method calls per launch: {totals}")
    p_c, p_i = avg["prev"]
    c_c, c_i = avg["cand"]
    keys = set(p_c) | set(c_c)

    def show(title, rows, fmt):
        print(f"\n{title}")
        for d, k in rows:
            print("  " + fmt(d, k))

    by_calls = sorted(((c_c.get(k, 0) - p_c.get(k, 0), k) for k in keys), reverse=True)[:30]
    show("Most EXTRA CALLS per launch (cand - prev):", by_calls,
         lambda d, k: f"{d:+9.0f}   {p_c.get(k, 0):9.0f} -> {c_c.get(k, 0):9.0f}   {k[:150]}")
    new = sorted(((c_i.get(k, 0), k) for k in keys if p_c.get(k, 0) == 0 and c_c.get(k, 0) > 0), reverse=True)[:30]
    show("Methods called ONLY in cand, by inclusive CPU ms (incl. callees; traced, inflated):", new,
         lambda d, k: f"{d:8.2f} ms   calls {c_c.get(k, 0):7.0f}   {k[:150]}")
    ct = sorted(((c_i.get(k, 0) - p_i.get(k, 0), k) for k in keys if k.startswith("com.clevertap")), reverse=True)[:30]
    show("CleverTap methods with most EXTRA inclusive CPU ms (traced, inflated):", ct,
         lambda d, k: f"{d:+8.2f} ms   {p_i.get(k, 0):8.2f} -> {c_i.get(k, 0):8.2f}   calls {p_c.get(k, 0):.0f} -> {c_c.get(k, 0):.0f}   {k[:140]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
