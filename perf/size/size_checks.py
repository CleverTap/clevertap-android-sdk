#!/usr/bin/env python3
"""Size checks for an SDK release: exact counts from the built files, so there is no noise.

Usage (on the build machine, from the kit folder perf/):
    $PERF_VENV/bin/python size/size_checks.py --prev 9.0.0 --cand 9.0.1 --out out/run-901
        [--cand-repo out/candidate-repo]          # only for an unreleased candidate
        [--module push-templates:2.7.0:2.8.0 ...] # extra modules: AAR-level checks only

Writes <out>/size-summary.json (read by analysis/analyze.py) and <out>/size-report.md.

What is checked (candidate vs previous):
  download size  Our typical host app (AppCompat, Material, RecyclerView, WorkManager) built with
                 R8 + resource shrinking, once per SDK version. `apkanalyzer apk download-size`.
                 WARN from +20 KB, FAIL from +100 KB. Example: 9.0.0 added +13.4 KB -> PASS.
  libraries      Dependencies the SDK publishes (POM and Gradle .module). Any added, removed or
                 changed library -> WARN: every app pulls these in, so a named reviewer signs off.
  manifest       Permissions, components (provider/receiver/service/activity) and minSdk in the
                 AAR manifest. Anything new -> WARN. A new provider runs at EVERY app start.
  R8 rules       The proguard.txt shipped to apps. Any change -> WARN: a broad rule stops apps
                 from shrinking their own code.
  INFO only      Dex classes/methods in the app, SDK cost vs an app with no SDK, raw AAR size,
                 R.txt size.

Versions: a released version always comes from Maven Central. --cand-repo is used only for a
candidate version that is not on Maven Central yet (same rule as the kit's settings.gradle).
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

CENTRAL = "https://repo1.maven.org/maven2/com/clevertap/android"
CORE = "clevertap-android-sdk"
KB = 1024
DOWNLOAD_WARN = 20 * KB
DOWNLOAD_FAIL = 100 * KB
KIT = Path(__file__).resolve().parent.parent
SDK = Path.home() / "Android/Sdk"
APKANALYZER = SDK / "cmdline-tools/latest/bin/apkanalyzer"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


def run(cmd: list[str], cwd: Path | None = None) -> str:
    out = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"Command failed ({out.returncode}): {' '.join(cmd)}\n{out.stdout[-2000:]}\n{out.stderr[-2000:]}")
    return out.stdout


def fetch(artifact: str, version: str, ext: str, cand_repo: Path | None, dest: Path) -> Path:
    """Maven Central first; the kit's candidate folder only if Central does not have it."""
    dest.parent.mkdir(parents=True, exist_ok=True)
    url = f"{CENTRAL}/{artifact}/{version}/{artifact}-{version}.{ext}"
    try:
        with urllib.request.urlopen(url, timeout=60) as r:
            dest.write_bytes(r.read())
        return dest
    except urllib.error.HTTPError as e:
        if e.code != 404 or cand_repo is None:
            raise SystemExit(f"{artifact} {version}: not on Maven Central ({e.code}) and no --cand-repo given")
    local = cand_repo / "com/clevertap/android" / artifact / version / f"{artifact}-{version}.{ext}"
    if not local.exists():
        raise SystemExit(f"{artifact} {version}: not on Maven Central and not in {cand_repo}")
    shutil.copy(local, dest)
    return dest


# ---------- AAR-level facts ----------

def aar_facts(aar: Path, pom: Path, module: Path) -> dict:
    with zipfile.ZipFile(aar) as z:
        manifest = ET.fromstring(z.read("AndroidManifest.xml"))
        rules = z.read("proguard.txt").decode() if "proguard.txt" in z.namelist() else ""
        rtxt = z.read("R.txt").decode() if "R.txt" in z.namelist() else ""
    parts = set()
    for el in manifest.iter():
        name = el.get(f"{ANDROID_NS}name")
        if el.tag in ("uses-permission", "uses-permission-sdk-23", "permission", "provider", "receiver",
                      "service", "activity", "activity-alias", "meta-data") and name:
            parts.add(f"{el.tag} {name}")
        if el.tag == "uses-sdk":
            parts.add(f"minSdk {el.get(f'{ANDROID_NS}minSdkVersion')}")
    pom_ns = {"m": "http://maven.apache.org/POM/4.0.0"}
    deps = set()
    for d in ET.parse(pom).getroot().findall(".//m:dependencies/m:dependency", pom_ns):
        g = lambda t: (d.find(f"m:{t}", pom_ns).text if d.find(f"m:{t}", pom_ns) is not None else "")
        deps.add(f"pom {g('groupId')}:{g('artifactId')}:{g('version')} ({g('scope') or 'compile'})")
    meta = json.loads(module.read_text())
    for v in meta.get("variants", []):
        if "Runtime" not in v.get("name", ""):
            continue  # what apps get at runtime; variant names differ between AGP versions
        for d in v.get("dependencies", []):
            ver = d.get("version", {})
            ver = ver.get("strictly") or ver.get("requires") or ver.get("prefers") or ""
            deps.add(f"module {d['group']}:{d['module']}:{ver}")
    norm_rules = {re.sub(r"\s+", " ", l).strip() for l in rules.splitlines() if l.strip() and not l.strip().startswith("#")}
    return {
        "aar_bytes": aar.stat().st_size,
        "manifest": parts,
        "deps": deps,
        "rules": norm_rules,
        "rtxt_lines": len(rtxt.splitlines()),
    }


def compare_aar(artifact: str, prev_v: str, cand_v: str, cand_repo: Path | None, work: Path) -> list[dict]:
    facts = {}
    for label, ver in (("prev", prev_v), ("cand", cand_v)):
        files = {ext: fetch(artifact, ver, ext, cand_repo, work / label / f"{artifact}.{ext}") for ext in ("aar", "pom", "module")}
        facts[label] = aar_facts(files["aar"], files["pom"], files["module"])
    p, c = facts["prev"], facts["cand"]
    checks = []

    def diff_check(name: str, key: str, why: str):
        added, removed = sorted(c[key] - p[key]), sorted(p[key] - c[key])
        if added or removed:
            detail = "; ".join([f"+ {x}" for x in added] + [f"- {x}" for x in removed])
            checks.append({"check": f"{artifact}: {name}", "verdict": "WARN", "detail": f"{why}. {detail}"})
        else:
            checks.append({"check": f"{artifact}: {name}", "verdict": "PASS", "detail": "unchanged"})

    diff_check("libraries", "deps", "Every app pulls these in; a named reviewer must sign off")
    diff_check("manifest", "manifest", "New parts reach every app (a provider runs at every app start); sign-off needed")
    diff_check("R8 rules for apps", "rules", "A broad rule stops apps from shrinking their own code; review it")
    checks.append({
        "check": f"{artifact}: raw AAR size",
        "verdict": "INFO",
        "detail": f"{p['aar_bytes']:,} -> {c['aar_bytes']:,} bytes ({c['aar_bytes'] - p['aar_bytes']:+,}); "
                  f"R.txt {p['rtxt_lines']:,} -> {c['rtxt_lines']:,} lines. The AAR file is not what users download; see download size.",
    })
    return checks


# ---------- App-level facts ----------

def build_host_apps(prev_v: str, cand_v: str, cand_repo: Path | None) -> dict[str, Path]:
    props = [f"-PpreviousVersion={prev_v}", f"-PcandidateVersion={cand_v}"]
    if cand_repo:
        props.append(f"-PcandidateRepo={cand_repo}")
    run(["./gradlew", "-q", "--console=plain", *props,
         ":host-app:assembleNoSdkBenchmark", ":host-app:assemblePreviousBenchmark", ":host-app:assembleCandidateBenchmark"], cwd=KIT)
    apks = {}
    for label, flavor in (("noSdk", "noSdk"), ("previous", "previous"), ("candidate", "candidate")):
        found = sorted((KIT / f"host-app/build/outputs/apk/{flavor}/benchmark").glob("*.apk"))
        if not found:
            raise SystemExit(f"host app APK for {flavor} not found")
        apks[label] = found[0]
    return apks


def apk_facts(apk: Path) -> dict:
    download = int(run([str(APKANALYZER), "apk", "download-size", str(apk)]).strip())
    packages = run([str(APKANALYZER), "dex", "packages", "--defined-only", str(apk)]).splitlines()
    return {
        "download_bytes": download,
        "apk_bytes": apk.stat().st_size,
        "classes": sum(1 for l in packages if l.startswith("C ")),
        "methods": sum(1 for l in packages if l.startswith("M ")),
    }


def compare_app(prev_v: str, cand_v: str, cand_repo: Path | None) -> tuple[list[dict], dict]:
    apks = build_host_apps(prev_v, cand_v, cand_repo)
    f = {label: apk_facts(apk) for label, apk in apks.items()}
    delta = f["candidate"]["download_bytes"] - f["previous"]["download_bytes"]
    verdict = "FAIL" if delta >= DOWNLOAD_FAIL else "WARN" if delta >= DOWNLOAD_WARN else "PASS"
    checks = [{
        "check": "download size added to a typical app",
        "verdict": verdict,
        "detail": f"{f['previous']['download_bytes']:,} -> {f['candidate']['download_bytes']:,} bytes "
                  f"({delta / KB:+.1f} KB; WARN from +{DOWNLOAD_WARN // KB} KB, FAIL from +{DOWNLOAD_FAIL // KB} KB)",
    }, {
        "check": "SDK cost: download size vs an app with no SDK",
        "verdict": "INFO",
        "detail": f"{(f['candidate']['download_bytes'] - f['noSdk']['download_bytes']) / KB:+.1f} KB for {cand_v} "
                  f"(was {(f['previous']['download_bytes'] - f['noSdk']['download_bytes']) / KB:+.1f} KB for {prev_v})",
    }, {
        "check": "code in the app (dex)",
        "verdict": "INFO",
        "detail": f"classes {f['previous']['classes']:,} -> {f['candidate']['classes']:,} "
                  f"({f['candidate']['classes'] - f['previous']['classes']:+,}), methods {f['previous']['methods']:,} -> "
                  f"{f['candidate']['methods']:,} ({f['candidate']['methods'] - f['previous']['methods']:+,})",
    }]
    return checks, f


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--prev", required=True, help="released SDK version to compare against, e.g. 9.0.0")
    ap.add_argument("--cand", required=True, help="SDK version under test, e.g. 9.0.1")
    ap.add_argument("--out", required=True, help="run folder; size-summary.json is written here")
    ap.add_argument("--cand-repo", help="kit-owned folder holding an unreleased candidate")
    ap.add_argument("--module", action="append", default=[], help="extra module artifact:prev:cand (AAR checks only)")
    a = ap.parse_args()
    out = Path(a.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    cand_repo = Path(a.cand_repo).resolve() if a.cand_repo else None
    work = out / "size-work"
    shutil.rmtree(work, ignore_errors=True)

    checks, app = compare_app(a.prev, a.cand, cand_repo)
    checks += compare_aar(CORE, a.prev, a.cand, cand_repo, work / CORE)
    for spec in a.module:
        artifact, pv, cv = spec.split(":")
        checks += compare_aar(artifact, pv, cv, cand_repo, work / artifact)

    (out / "size-summary.json").write_text(json.dumps(
        {"previous": a.prev, "candidate": a.cand, "checks": checks, "app": app}, indent=2))
    order = {"FAIL": 0, "WARN": 1, "PASS": 2, "INFO": 3}
    lines = [f"# Size checks: {a.prev} -> {a.cand}", "", "| Verdict | Check | Detail |", "|---|---|---|"]
    lines += [f"| {c['verdict']} | {c['check']} | {c['detail']} |" for c in sorted(checks, key=lambda c: order[c["verdict"]])]
    (out / "size-report.md").write_text("\n".join(lines) + "\n")
    print("\n".join(lines))
    worst = min((c["verdict"] for c in checks if c["verdict"] != "INFO"), key=order.get, default="PASS")
    print(f"\nSize checks: {worst}")
    return 1 if worst == "FAIL" else 0


if __name__ == "__main__":
    sys.exit(main())
