#!/usr/bin/env bash
# Runs the SDK performance gate on one connected phone and collects every result file.
#
# Usage:
#   perf/scripts/run.sh --serial <adb serial> --prev 9.0.0 --cand 9.0.1 [--cand-repo <dir>]
#                       [--rounds 5] [--iterations 10] [--emulator]
#                       [--suite startup,api,background,flood,micro] [--out <dir>] [--skip-build]
#
# For a phone connected over adb (local runs, or our own phones). Device-farm runs use
# browserstack/farm.sh instead.
#
# What it does, step by step:
#   1. Builds the three host apps (noSdk, previous, candidate), the Macrobenchmark APK and the
#      two Microbenchmark APKs.
#   2. Installs them on the phone given by --serial.
#   3. Runs every suite in ROUNDS. Each round runs all builds, but in a rotated order:
#        round 1: nosdk, prev, cand    round 2: prev, cand, nosdk    round 3: cand, nosdk, prev ...
#      Why: a phone warms up while it works, and a warm phone is slower. If "cand" always ran
#      last it would always run on the warmest phone and look slower than it is.
#   4. After each instrumentation run, pulls the JSON results and Perfetto traces into --out.
#
# --emulator turns Macrobenchmark's "EMULATOR" error into a warning. Use it ONLY for dry runs:
# emulator numbers are not valid, and the analysis marks the whole report INVALID.
set -euo pipefail

SERIAL=""
PREV_V=""
CAND_V=""
CAND_REPO=""
ROUNDS=5
ITERATIONS=10
EMULATOR=false
SUITES="startup,api,background,flood,micro"
OUT=""
SKIP_BUILD=false

while [[ $# -gt 0 ]]; do
  case "$1" in
    --serial) SERIAL="$2"; shift 2 ;;
    --prev) PREV_V="$2"; shift 2 ;;
    --cand) CAND_V="$2"; shift 2 ;;
    --cand-repo) CAND_REPO="$2"; shift 2 ;;
    --rounds) ROUNDS="$2"; shift 2 ;;
    --iterations) ITERATIONS="$2"; shift 2 ;;
    --emulator) EMULATOR=true; shift ;;
    --suite) SUITES="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    --skip-build) SKIP_BUILD=true; shift ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
done
[[ -n "$SERIAL" ]] || { echo "--serial is required (see: adb devices)" >&2; exit 2; }
[[ -n "$PREV_V" && -n "$CAND_V" ]] || { echo "--prev and --cand are required (SDK versions to compare)" >&2; exit 2; }
GRADLE_VERSIONS=(-PpreviousVersion="$PREV_V" -PcandidateVersion="$CAND_V")
[[ -n "$CAND_REPO" ]] && GRADLE_VERSIONS+=(-PcandidateRepo="$CAND_REPO")

KIT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${OUT:-$KIT/out/$(date +%Y%m%d-%H%M%S)}"
mkdir -p "$OUT"
ADB=(adb -s "$SERIAL")

NOSDK=com.clevertap.perf.host.nosdk
PREV=com.clevertap.perf.host.prev
CAND=com.clevertap.perf.host.cand
MACRO_PKG=com.clevertap.perf.macro
MICRO_PKG=com.clevertap.perf.micro.test
DEVICE_DIR="/sdcard/Android/media"

log() { echo "[$(date +%H:%M:%S)] $*" | tee -a "$OUT/run.log"; }

# ---------- 1. Build ----------
if [[ "$SKIP_BUILD" == false ]]; then
  log "Building APKs"
  (cd "$KIT" && ./gradlew -q --console=plain "${GRADLE_VERSIONS[@]}" \
    :host-app:assembleNoSdkBenchmark :host-app:assemblePreviousBenchmark :host-app:assembleCandidateBenchmark \
    :macrobenchmark:assembleBenchmark \
    :microbenchmark:assemblePreviousReleaseAndroidTest :microbenchmark:assembleCandidateReleaseAndroidTest)
fi
apk() { find "$KIT/$1/build/outputs/apk" -name "$2" | head -1; }
HOST_NOSDK=$(apk host-app "*noSdk-benchmark.apk")
HOST_PREV=$(apk host-app "*previous-benchmark.apk")
HOST_CAND=$(apk host-app "*candidate-benchmark.apk")
MACRO_APK=$(apk macrobenchmark "*benchmark.apk")
MICRO_PREV=$(apk microbenchmark "*previous-release-androidTest.apk")
MICRO_CAND=$(apk microbenchmark "*candidate-release-androidTest.apk")

# ---------- 2. Record the setup, then install ----------
{
  echo "serial=$SERIAL"
  echo "model=$("${ADB[@]}" shell getprop ro.product.model | tr -d '\r')"
  echo "fingerprint=$("${ADB[@]}" shell getprop ro.build.fingerprint | tr -d '\r')"
  echo "sdk_int=$("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
  echo "is_emulator=$EMULATOR"
  echo "rounds=$ROUNDS"
  echo "iterations=$ITERATIONS"
  echo "kit_git_sha=$(git -C "$KIT" rev-parse --short HEAD 2>/dev/null || echo unknown)"
  echo "previous_version=$PREV_V"
  echo "candidate_version=$CAND_V"
  echo "battery=$("${ADB[@]}" shell dumpsys battery | grep -E 'level|temperature' | tr -d '\r' | tr '\n' ' ')"
} > "$OUT/environment.txt"
log "Environment: $(tr '\n' ' ' < "$OUT/environment.txt")"

log "Installing APKs"
for a in "$HOST_NOSDK" "$HOST_PREV" "$HOST_CAND" "$MACRO_APK"; do "${ADB[@]}" install -r -t "$a" >/dev/null; done

# A freshly installed app sits in Android's "stopped" state until it is opened once, and while
# stopped it receives no broadcasts. Macrobenchmark talks to the app's ProfileInstaller through a
# broadcast, so without this step the first run fails with "The baseline profile install broadcast
# was not received". Opening each app once (then closing it) clears the state.
for p in "$NOSDK" "$PREV" "$CAND"; do
  "${ADB[@]}" shell am start -W -n "$p/com.clevertap.perf.host.MainActivity" >/dev/null
  "${ADB[@]}" shell am force-stop "$p"
done

# Instrumentation arguments shared by every run.
COMMON=(-e ctperf.iterations "$ITERATIONS" -e androidx.benchmark.output.enable true)
if [[ "$EMULATOR" == true ]]; then
  COMMON+=(-e androidx.benchmark.suppressErrors EMULATOR)
fi

rotate() {  # rotate <round> <item...>: round 1 keeps order, round 2 starts at item 2, ...
  local r=$1; shift; local items=("$@"); local n=${#items[@]}; local out=()
  for ((i = 0; i < n; i++)); do out+=("${items[$(((i + r - 1) % n))]}"); done
  local IFS=,; echo "${out[*]}"
}

pull_results() {  # pull_results <test package> <destination dir>
  local pkg=$1 dest=$2
  mkdir -p "$dest"
  "${ADB[@]}" pull "$DEVICE_DIR/$pkg/." "$dest/" >/dev/null 2>&1 || true
  "${ADB[@]}" shell rm -rf "$DEVICE_DIR/$pkg/*" >/dev/null 2>&1 || true
}

run_macro() {  # run_macro <round> <suite> <test class> <package csv>
  local round=$1 suite=$2 cls=$3 pkgs=$4
  local dest="$OUT/round$round/$suite"
  log "Round $round/$ROUNDS: $suite on $pkgs"
  "${ADB[@]}" shell am instrument -w -r "${COMMON[@]}" -e ctperf.packages "$pkgs" \
    -e class "com.clevertap.perf.macro.$cls" \
    "$MACRO_PKG/com.clevertap.perf.macro.PerfRunner" > "$OUT/round$round-$suite.instrument.txt"
  if grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed" "$OUT/round$round-$suite.instrument.txt"; then
    log "  FAILED, see round$round-$suite.instrument.txt"
  fi
  pull_results "$MACRO_PKG" "$dest"
}

run_micro() {  # run_micro <round> <flavor> <apk>
  local round=$1 flavor=$2 apkfile=$3
  local dest="$OUT/round$round/micro-$flavor"
  log "Round $round/$ROUNDS: micro on $flavor"
  "${ADB[@]}" install -r -t "$apkfile" >/dev/null
  # Microbenchmark refuses to time code that is not fully compiled ahead of time
  # ("NOT-AOT-COMPILED"), because half-compiled code gives noisy timings. Gradle's
  # connectedCheck does this step for you; installing with adb does not, so do it here.
  "${ADB[@]}" shell cmd package compile -m speed -f "$MICRO_PKG" >/dev/null
  "${ADB[@]}" shell am instrument -w -r "${COMMON[@]}" \
    "$MICRO_PKG/androidx.benchmark.junit4.AndroidBenchmarkRunner" > "$OUT/round$round-micro-$flavor.instrument.txt"
  pull_results "$MICRO_PKG" "$dest"
  "${ADB[@]}" uninstall "$MICRO_PKG" >/dev/null 2>&1 || true
}

# ---------- 3. Rounds ----------
for ((r = 1; r <= ROUNDS; r++)); do
  [[ ",$SUITES," == *",startup,"* ]] && run_macro "$r" startup StartupBenchmark "$(rotate "$r" $NOSDK $PREV $CAND)"
  [[ ",$SUITES," == *",api,"* ]] && run_macro "$r" api ApiCallBenchmark "$(rotate "$r" $PREV $CAND)"
  [[ ",$SUITES," == *",background,"* ]] && run_macro "$r" background BackgroundBenchmark "$(rotate "$r" $NOSDK $PREV $CAND)"
  [[ ",$SUITES," == *",flood,"* ]] && run_macro "$r" flood FloodBenchmark "$(rotate "$r" $PREV $CAND)"
  if [[ ",$SUITES," == *",micro,"* ]]; then
    if ((r % 2 == 1)); then
      run_micro "$r" previous "$MICRO_PREV"; run_micro "$r" candidate "$MICRO_CAND"
    else
      run_micro "$r" candidate "$MICRO_CAND"; run_micro "$r" previous "$MICRO_PREV"
    fi
  fi
done

log "Done. Results in $OUT"
log "Analyse with: \$PERF_VENV/bin/python $KIT/analysis/analyze.py $OUT"
