#!/usr/bin/env python3
"""Turns R8-obfuscated names back into real class and method names, using an R8 mapping.txt.

Used by research tools (method_trace_diff.py). Two builds are obfuscated differently, so names
must be translated with EACH build's own mapping before comparing them.

Example: mapping line "com.clevertap.android.sdk.ManifestInfo -> ug0:" plus a method line
"    void parseProfileKeys() -> a" turns the traced name "ug0.a" into
"com.clevertap.android.sdk.ManifestInfo.parseProfileKeys".
Where R8 inlined several methods into one, all candidates are listed, joined by " | ".
"""
import re
from collections import defaultdict
from pathlib import Path


def load_mapping(path: Path) -> dict[str, str]:
    """obfuscated 'cls.method' -> 'OrigClass.origMethod' (also 'cls' -> 'OrigClass')."""
    names: dict[str, set] = defaultdict(set)
    orig_cls = obf_cls = None
    for line in path.read_text(errors="replace").splitlines():
        if line.startswith("#") or not line.strip():
            continue
        if not line.startswith(" "):
            m = re.match(r"(\S+) -> (\S+):", line)
            if m:
                orig_cls, obf_cls = m.group(1), m.group(2)
                names[obf_cls].add(orig_cls)
            continue
        m = re.match(r"\s+(?:[\d:]+:)?\S+ ([^\s(]+)\(.*\)(?::[\d:]+)? -> (\S+)", line)
        if m and obf_cls:
            orig_method, obf_method = m.group(1), m.group(2)
            full = orig_method if "." in orig_method else f"{orig_cls}.{orig_method}"
            names[f"{obf_cls}.{obf_method}"].add(full)
    return {k: " | ".join(sorted(v)) for k, v in names.items()}


def deobfuscate(symbol: str, mapping: dict[str, str]) -> str:
    base = re.sub(r"\(.*$", "", symbol).strip()
    if base in mapping:
        return mapping[base]
    cls, _, method = base.rpartition(".")
    if cls in mapping and " | " not in mapping[cls]:
        return f"{mapping[cls]}.{method}"
    return symbol
