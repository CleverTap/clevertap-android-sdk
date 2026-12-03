#!/usr/bin/env python3
"""Package and module import graph for the CleverTap Android SDK (Phase 21, architecture).

Read-only: reads files through `git cat-file`, never touches the working tree.

Modes
  import_graph.py --full [--rev REV]          whole-repo graph: edges, cycles (SCC), module edges
  import_graph.py --diff BASE [HEAD]          what the change adds: new package->package edges,
                                              edges that close a cycle, wrong-direction edges,
                                              new module->module edges
Options
  --repo DIR   repo root (default: current directory)
  --json       machine-readable output

A "package" here is the first folder under com/clevertap/android/sdk (for example `inapp`,
`network`, `db`); classes that sit directly in that folder belong to the package `(root)`.
Other modules are their own node: `pushtemplates`, `geofence`, `hms`.
Edges come from `import` lines only (Java/Kotlin same-package use is not an edge).
Hits are hypotheses: open the code and judge them.
"""
import argparse, json, re, subprocess, sys
from collections import defaultdict

SDK = "com.clevertap.android.sdk"
MODULE_PREFIX = {  # package prefix -> module node
    "com.clevertap.android.pushtemplates": "pushtemplates",
    "com.clevertap.android.geofence": "geofence",
    "com.clevertap.android.hms": "hms",
}
SRC_DIRS = {  # path prefix -> module
    "clevertap-core/src/main/": "core",
    "clevertap-pushtemplates/src/main/": "pushtemplates",
    "clevertap-geofence/src/main/": "geofence",
    "clevertap-hms/src/main/": "hms",
}
# Direction rules. LOW packages are plumbing: they should not import FEATURE packages.
LOW = {"db", "validation", "utils", "network", "cryption", "task", "events"}
FEATURE = {"inapp", "inbox", "variables", "product_config", "displayunits", "pushnotification", "featureFlags", "leanplum"}
# Feature packages should not import each other directly (they should talk through core/CoreState).
IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+?)(?:\.\*)?\s*;?\s*$")


def git(repo, *args, inp=None):
    return subprocess.run(["git", "-C", repo, *args], input=inp, capture_output=True, check=True).stdout


def list_files(repo, rev):
    out = git(repo, "ls-tree", "-r", "--name-only", rev).decode().splitlines()
    return [f for f in out if f.endswith((".kt", ".java")) and any(f.startswith(p) for p in SRC_DIRS)]


def read_many(repo, rev, paths):
    """Batch-read files at rev; returns {path: text}."""
    if not paths:
        return {}
    inp = "".join(f"{rev}:{p}\n" for p in paths).encode()
    raw = git(repo, "cat-file", "--batch", inp=inp)
    res, i = {}, 0
    for p in paths:
        nl = raw.index(b"\n", i)
        hdr = raw[i:nl].split()
        if len(hdr) < 3:  # missing
            i = nl + 1
            continue
        size = int(hdr[2])
        res[p] = raw[nl + 1: nl + 1 + size].decode("utf-8", "replace")
        i = nl + 1 + size + 1
    return res


def node_of_path(path):
    mod = next(m for pre, m in SRC_DIRS.items() if path.startswith(pre))
    if mod != "core":
        return mod
    m = re.search(r"/com/clevertap/android/sdk/(.*)$", path)
    if not m:
        return "core"
    parts = m.group(1).split("/")
    return parts[0] if len(parts) > 1 else "(root)"


def node_of_import(imp):
    for pre, m in MODULE_PREFIX.items():
        if imp.startswith(pre):
            return m
    if imp == SDK or imp.startswith(SDK + "."):
        rest = imp[len(SDK) + 1:].split(".") if imp != SDK else []
        if rest and rest[0][:1].islower() and len(rest) > 1:
            return rest[0]
        return "(root)"
    return None  # third-party / android


def build(repo, rev, only=None):
    files = list_files(repo, rev)
    texts = read_many(repo, rev, files)
    edges = defaultdict(lambda: defaultdict(set))  # a -> b -> {(file, imported)}
    sizes = {}
    for f, t in texts.items():
        a = node_of_path(f)
        sizes[f] = t.count("\n") + 1
        for line in t.splitlines():
            m = IMPORT_RE.match(line)
            if not m:
                continue
            b = node_of_import(m.group(1))
            if b and b != a:
                edges[a][b].add((f, m.group(1)))
    return edges, sizes


def scc(graph):
    idx, low, on, st, out, c = {}, {}, set(), [], [], [0]
    sys.setrecursionlimit(10000)

    def go(v):
        idx[v] = low[v] = c[0]; c[0] += 1; st.append(v); on.add(v)
        for w in graph.get(v, ()):
            if w not in idx:
                go(w); low[v] = min(low[v], low[w])
            elif w in on:
                low[v] = min(low[v], idx[w])
        if low[v] == idx[v]:
            comp = []
            while True:
                w = st.pop(); on.discard(w); comp.append(w)
                if w == v:
                    break
            out.append(sorted(comp))

    nodes = set(graph) | {w for v in graph for w in graph[v]}
    for v in sorted(nodes):
        if v not in idx:
            go(v)
    return [c for c in out if len(c) > 1]


def reachable(graph, src, dst):
    seen, todo = set(), [src]
    while todo:
        v = todo.pop()
        if v == dst:
            return True
        if v in seen:
            continue
        seen.add(v); todo.extend(graph.get(v, ()))
    return False


def bad_direction(a, b):
    if a in ("core", "(root)") and b in ("pushtemplates", "geofence", "hms"):
        return "core must not depend on an add-on module"
    if a in ("pushtemplates", "geofence", "hms") and b in ("pushtemplates", "geofence", "hms") and a != b:
        return "add-on modules must not depend on each other"
    if a in LOW and b in FEATURE:
        return f"plumbing package `{a}` imports feature package `{b}`"
    if a in FEATURE and b in FEATURE and a != b:
        return f"feature package `{a}` imports feature package `{b}` (go through CoreState/interfaces)"
    return None


def pkg_graph(edges):
    return {a: set(bs) for a, bs in edges.items()}


def full(repo, rev, as_json):
    edges, sizes = build(repo, rev)
    g = pkg_graph(edges)
    comps = scc(g)
    module_edges = {(a, b): len(ev) for a, bs in edges.items() for b, ev in bs.items()
                    if a in ("pushtemplates", "geofence", "hms") or b in ("pushtemplates", "geofence", "hms")}
    rows = sorted(((sum(len(e) for e in [ev]), a, b) for a, bs in edges.items() for b, ev in bs.items()), reverse=True)
    wrong = [(a, b, len(ev), bad_direction(a, b)) for a, bs in edges.items() for b, ev in bs.items() if bad_direction(a, b)]
    if as_json:
        print(json.dumps({"files": len(sizes), "edges": len(rows), "scc": comps,
                          "module_edges": {f"{a}->{b}": n for (a, b), n in module_edges.items()},
                          "wrong_direction": [{"from": a, "to": b, "imports": n, "rule": r} for a, b, n, r in wrong]}, indent=1))
        return
    print(f"# Import graph @ {rev}: {len(sizes)} files, {len(rows)} package->package edges")
    print("\n## Biggest edges (imports)")
    for n, a, b in rows[:15]:
        print(f"{n:4d}  {a} -> {b}")
    print("\n## Cycles (strongly connected sets of packages)")
    for c in comps:
        print(f"{len(c)} packages: {', '.join(c)}")
    if not comps:
        print("none")
    sub = {a: {b for b in bs if b != "(root)"} for a, bs in g.items() if a != "(root)"}
    print("\n## Cycles when the `(root)` hub is left out")
    sc = scc(sub)
    for c in sc:
        print(f"{len(c)} packages: {', '.join(c)}")
    if not sc:
        print("none")
    print("\n## Module -> module / add-on edges (import counts)")
    for (a, b), n in sorted(module_edges.items()):
        print(f"{n:4d}  {a} -> {b}")
    print("\n## Wrong-direction edges by rule")
    for a, b, n, r in sorted(wrong, key=lambda x: -x[2]):
        print(f"{n:4d}  {a} -> {b}: {r}")
    if not wrong:
        print("none")


def diff(repo, base, head, as_json):
    be, _ = build(repo, base)
    he, sizes = build(repo, head)
    bg, hg = pkg_graph(be), pkg_graph(he)
    changed = set(git(repo, "diff", "--name-only", f"{base}...{head}").decode().splitlines())
    new_edges, new_imports = [], []
    for a, bs in he.items():
        for b, ev in bs.items():
            old = be.get(a, {}).get(b, set())
            fresh = {(f, i) for f, i in ev if f in changed and (f, i) not in old}
            if fresh:
                is_new_pkg_edge = b not in bg.get(a, set())
                new_imports.append((a, b, sorted(fresh), is_new_pkg_edge))
    base_scc, head_scc = scc(bg), scc(hg)
    res = {"new_package_edges": [], "new_imports_on_existing_edges": 0, "closes_cycle": [], "wrong_direction": [],
           "scc_base": base_scc, "scc_head": head_scc}
    for a, b, fresh, is_new in new_imports:
        if is_new:
            res["new_package_edges"].append({"edge": f"{a} -> {b}", "evidence": [f"{f} imports {i}" for f, i in fresh[:3]]})
            if a in hg.get(b, set()):
                res["closes_cycle"].append(f"{a} -> {b} is new and {b} -> {a} already exists (two-way dependency)")
            elif reachable(hg, b, a):
                res["closes_cycle"].append(f"{a} -> {b} is new; a longer path {b} -> ... -> {a} exists (new link inside the big cycle)")
        r = bad_direction(a, b)
        if r:
            res["wrong_direction"].append({"edge": f"{a} -> {b}", "rule": r, "new_package_edge": is_new,
                                           "evidence": [f"{f} imports {i}" for f, i in fresh[:3]]})
        if not is_new:
            res["new_imports_on_existing_edges"] += len(fresh)
    if as_json:
        print(json.dumps(res, indent=1)); return
    print(f"# Import graph diff: {base}...{head}")
    print(f"\n## New package->package edges: {len(res['new_package_edges'])}")
    for e in res["new_package_edges"]:
        print(f"- {e['edge']}   e.g. {e['evidence'][0]}")
    print(f"\n## New imports on edges that already existed: {res['new_imports_on_existing_edges']}")
    print(f"\n## New edges that make a two-way dependency or add a link inside an existing cycle: {len(res['closes_cycle'])}")
    for c in res["closes_cycle"]:
        print(f"- {c}")
    print(f"\n## Wrong-direction imports in changed files: {len(res['wrong_direction'])}")
    for w in res["wrong_direction"]:
        print(f"- {w['edge']}{' [NEW EDGE]' if w['new_package_edge'] else ''}: {w['rule']}  e.g. {w['evidence'][0]}")
    print(f"\n## Cycle sets: base {len(base_scc)} set(s) of sizes {[len(c) for c in base_scc]}, head {len(head_scc)} of sizes {[len(c) for c in head_scc]}")
    if [len(c) for c in head_scc] != [len(c) for c in base_scc]:
        print("CHANGED: the cycle set grew or merged. Judge it.")
    mod = [e for e in res["new_package_edges"] + res["wrong_direction"] if any(m in e["edge"] for m in ("pushtemplates", "geofence", "hms"))]
    print(f"\n## New add-on module edges: {len(mod)}")
    for e in mod:
        print(f"- {e['edge']}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=".")
    ap.add_argument("--full", action="store_true")
    ap.add_argument("--rev", default="HEAD")
    ap.add_argument("--diff", nargs="+", metavar=("BASE", "HEAD"))
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()
    if a.diff:
        diff(a.repo, a.diff[0], a.diff[1] if len(a.diff) > 1 else "HEAD", a.json)
    else:
        full(a.repo, a.rev, a.json)


if __name__ == "__main__":
    main()
