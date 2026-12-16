# SDK performance gate

Answers one question before every release: **what does this SDK version cost an app, compared
with the last release?** It builds one small "typical" app three ways (no SDK, previous SDK,
candidate SDK), runs them side by side on a real phone, and turns the results into a verdict:
**PASS**, **WARN**, **FAIL** or **INVALID**.

Example (9.0.0 -> 9.0.1, 15 Dec 2026): Java heap after start-up +0.05 MB, download size +0.3 KB,
libraries, manifest and R8 rules unchanged -> **PASS**.

## What blocks a release

Policy confirmed by the SDK team on 26 Nov 2026. Only proven-steady measurements may block.

| Check | Blocks? | Limits (candidate minus previous) | Why |
|---|---|---|---|
| Download size added to a typical app | Yes | WARN +20 KB, FAIL +100 KB | Exact count, no noise |
| New/changed libraries, manifest parts, R8 rules shipped to apps | Yes | Any change = WARN (a named reviewer signs off) | Reaches every app |
| Java heap after start-up | Yes | WARN +0.5 MB, FAIL +2 MB | Spread 0-6%; same answer on two phones |
| RSS anon memory after start-up | Yes | WARN +0.5 MB, FAIL +2 MB | Spread ~0%; same answer on two phones |
| Call counts (e.g. 100 `pushEvent` calls must show 100) | Run is INVALID if wrong | must match exactly | Proves the test measured the right thing |
| Start-up time, CPU time, RSS file, `CT#init` time, per-call API time, microbenchmark | **No, INFO only** | shown with the smallest change the run could see | Too noisy on farm phones: a planted ~10 ms start-up regression was missed (p = 0.27) |

A blocking metric is **INVALID** (not PASS) when the run could not have seen a change of the FAIL
size, had fewer than 8 runs per build, or recorded nothing. Information-only rows can never pass
or fail a release.

## Running it

Two machines: the **build machine** (`ws1`: Android SDK, `$PERF_VENV` Python with numpy, scipy,
perfetto) and the **Mac** (holds `BROWSERSTACK_USERNAME` / `BROWSERSTACK_ACCESS_KEY`).

### Compare two released versions (e.g. 9.0.0 -> 9.0.1)

```bash
# build machine, in perf/
PREV=9.0.0 CAND=9.0.1 browserstack/farm.sh build            # -> out/farm-apks/
$PERF_VENV/bin/python size/size_checks.py --prev 9.0.0 --cand 9.0.1 --out out/run-901

# Mac (copy out/farm-apks/ over first)
B=$(browserstack/farm.sh submit-gate ./farm-apks "Google Pixel 8-14.0")
browserstack/farm.sh wait "$B"                               # ~30 min
browserstack/farm.sh collect "$B" ./collected
python3 browserstack/to_run_dir.py ./collected <session id from collected/sessions.txt> ./run-901 --prev 9.0.0 --cand 9.0.1

# build machine (copy run-901/ into out/, next to size-summary.json)
$PERF_VENV/bin/python analysis/analyze.py out/run-901       # -> report.md, summary.json, exit 0 = PASS/WARN
```

### Candidate that is not on Maven Central yet

```bash
scripts/publish_candidate.sh ~/codebases/clevertap/clevertap-android-sdk   # prints CAND and CAND_REPO
PREV=9.0.1 CAND=9.0.2 CAND_REPO=$PWD/out/candidate-repo browserstack/farm.sh build
$PERF_VENV/bin/python size/size_checks.py --prev 9.0.1 --cand 9.0.2 --cand-repo out/candidate-repo --out out/run-902
```

Always measure **the exact commit being released**. Phase 0 measured a branch snapshot from
25 Nov; the 9.0.0 that shipped on 3 Dec had more code merged, and two findings changed.

### A phone connected over adb (local runs, or our own phones later)

```bash
scripts/run.sh --serial <adb serial> --prev 9.0.0 --cand 9.0.1 [--emulator]   # emulator = dry run only
```

## Reading the report

- **Change** = candidate minus previous: what this release changes.
- **SDK cost** = candidate minus no SDK: what an app pays for adding the SDK.
- **95% range** in brackets: the true value almost certainly lies inside.
- **p** below 0.01: the change is real, not luck.
- **Smallest visible change**: roughly the smallest change this run could show. Example: 0.03 MB
  for heap, against a 2 MB FAIL limit, so a PASS there can be trusted.
- Raw numbers differ between phones (two Pixel 8 units: 186 vs 146 ms cold start with identical
  code). **Only compare builds measured in the same run.**

## How noise is kept out

- All builds run on **one phone in one session**, in **rotated order** every round
  (no SDK, previous, candidate; then previous, candidate, no SDK; ...), so heat and background
  work hit every build equally. See `Args.rotated()`.
- Release builds only (R8 on, not debuggable), `CompilationMode.Partial()`, cold starts.
- Real phones only. An emulator run is always INVALID.

## Folder layout

| Path | What |
|---|---|
| `host-app/` | The typical app, flavors `noSdk`, `previous`, `candidate`, and test-only `candidateSlow` (planted regression). Every SDK call is wrapped in a `CT#<api>` trace section |
| `macrobenchmark/` | Start-up, API-call, background, flood benchmarks; `farm/` = device-farm setup, export, `GateSuite`; `research/` = instruction-count probe |
| `microbenchmark/` | Per-call timing of read APIs (info only) |
| `size/size_checks.py` | Size checks -> `size-summary.json` |
| `analysis/analyze.py` | Policy + verdict -> `report.md`, `summary.json`; `test_analyze.py` proves it on known answers |
| `browserstack/` | `farm.sh` (build, submit, wait, collect), `to_run_dir.py` |
| `scripts/` | `run.sh` (adb phones), `publish_candidate.sh` |
| `analysis/research/` | Method-trace comparison and R8 name translation, for investigations |

## Pitfalls we hit (each one would have produced wrong numbers or no numbers)

| Pitfall | Fix in the kit |
|---|---|
| A stale local build in `~/.m2` had the same version as a real release | `~/.m2` is never used; Central first, candidate only from `out/candidate-repo` |
| BrowserStack drops ALL returned files above 500 MB / 100 files | `ExportTest`: JSON always, 1 trace per test case, caps, manifest; values also in the log |
| BrowserStack's phone proxy broke Macrobenchmark's on-phone trace server (`503 ... localhost:9001`) | `PerfRunner` skips the proxy for `localhost` |
| A freshly installed app is "stopped" and ignores broadcasts | `FarmSetupTest` opens each app once |
| `StartupMode.COLD` kills the app between setup and measurement | Background test kills and reopens the app itself |
| R8 deleted the planted-regression loop (result never read) | Keep rule for `Planted` in `proguard-rules.pro` |
| Without the SDK's keep rule, WorkManager's database constructor is removed and the app crashes | `noSdk` carries the same `RoomDatabase` keep rule |
| Perfetto sometimes records only the last 15 characters of a process name | `ProcessCpuTimeMetric` matches that form too |
| A tight-loop `pushEvent` microbenchmark ran the 8.6.0 SDK out of memory | Write APIs are measured in the full app (1 and 100 calls) and a 10,000-call flood test |

## Research (not part of the gate yet)

- **Instruction counts** (`research/InstructionCountProbe`, `farm.sh submit-probe` with a
  `PLANTED=1` build): counts CPU instructions per cold start with `simpleperf`. It caught a planted
  regression 20/20 times. It becomes a blocking check for start-up CPU work only after validation:
  declared warm-up launch, an identical-build (A/A) comparison showing no difference, and the
  planted build caught every time on two phones.
- **Method traces** (`analysis/research/method_trace_diff.py`): exact call counts between two
  versions, from ART method tracing on a rootable emulator (`google_apis` image, `--streaming`).
  Build with `-PctperfReadableNames` for real names.
