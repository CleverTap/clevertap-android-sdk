#!/usr/bin/env bash
# Runs the SDK performance gate on BrowserStack's real phones.
#
# The APKs are built on the build machine; the BrowserStack key lives only on the developer's
# Mac (BROWSERSTACK_USERNAME / BROWSERSTACK_ACCESS_KEY in the environment; never printed).
#
#   build         (build machine)  PREV=9.0.0 CAND=9.0.1 [CAND_REPO=<dir>] [PLANTED=1] farm.sh build
#                 Builds the noSdk host app, plus a Macrobenchmark APK carrying the previous and
#                 candidate host apps (BrowserStack's Espresso API installs only one app).
#                 PLANTED=1 also packs the test-only planted-regression build (research runs).
#                 Output: out/farm-apks/host-nosdk.apk, out/farm-apks/macro.apk, versions.txt
#
#   submit-gate   (Mac)  farm.sh submit-gate <apk dir> "<device>"   -> prints the build id
#                 The release gate: GateSuite = FarmSetupTest, start-up, API calls, background,
#                 ExportTest. Size with ROUNDS (default 5) x ITERATIONS (default 4) runs per build
#                 and SCENARIOS (API scenarios), so it fits BrowserStack's 2-hour session limit.
#   submit-probe  (Mac)  farm.sh submit-probe <apk dir> "<device>"  (research: instruction counts)
#   submit-micro  (Mac)  farm.sh submit-micro <apk dir> "<device>"  (needs micro-cand.apk in the dir)
#   wait          (Mac)  farm.sh wait <build id>        -> waits until the build finishes, prints status
#   collect       (Mac)  farm.sh collect <build id> <out dir>
#                 Downloads session files (JSON, manifest, traces), the JUnit report and the full
#                 instrumentation log (full.log). Then: browserstack/to_run_dir.py, analysis/analyze.py.
#
# Device name used for the gate: "Google Pixel 8-14.0" (the device the gate was validated on).
set -euo pipefail

API=https://api-cloud.browserstack.com/app-automate
KIT="$(cd "$(dirname "$0")/.." && pwd)"

auth() {
  : "${BROWSERSTACK_USERNAME:?set BROWSERSTACK_USERNAME}" "${BROWSERSTACK_ACCESS_KEY:?set BROWSERSTACK_ACCESS_KEY}"
  echo "$BROWSERSTACK_USERNAME:$BROWSERSTACK_ACCESS_KEY"
}

upload() {  # upload <kind: app|test-suite> <file> <custom id> -> bs:// url
  local creds; creds=$(auth)
  curl -s -u "$creds" -X POST "$API/espresso/v2/$1" -F "file=@$2" -F "custom_id=$3" \
    | python3 -c 'import json,sys; d=json.load(sys.stdin); u=d.get("app_url") or d.get("test_suite_url"); print(u) if u else sys.exit(f"upload failed: {d}")'
}

submit() {  # submit <apk dir> <device> <test apk> <suite class> <build tag> <single runner: true|false> [options json]
  local dir=$1 device=$2 testapk=$3 cls=$4 tag=$5 single=$6 options=${7:-"{}"} creds app suite body
  creds=$(auth)
  app=$(upload app "$dir/host-nosdk.apk" ctperf_host_nosdk)
  suite=$(upload test-suite "$dir/$testapk" "ctperf_${tag}")
  body=$(python3 - "$app" "$suite" "$device" "$cls" "$tag" "$single" "$options" <<'PY'
import json, sys
app, suite, device, cls, tag, single, options = sys.argv[1:8]
print(json.dumps({
    "app": app, "testSuite": suite, "devices": [device], "class": [cls],
    "instrumentationOptions": json.loads(options),
    "singleRunnerInvocation": single == "true",
    "sessionData": True, "deviceLogs": True, "idleTimeout": 900,
    "buildTag": tag, "customBuildName": f"CleverTap SDK perf gate: {tag}",
}))
PY
)
  curl -s -u "$creds" -X POST "$API/espresso/v2/build" -H "Content-Type: application/json" -d "$body" \
    | python3 -c 'import json,sys; d=json.load(sys.stdin); b=d.get("build_id"); print(b) if b else sys.exit(f"submit failed: {d}")'
}

case "${1:-}" in
  build)
    cd "$KIT"
    : "${PREV:?set PREV, the released SDK version to compare against (e.g. 9.0.0)}"
    : "${CAND:?set CAND, the SDK version under test (e.g. 9.0.1)}"
    VERSIONS=(-PpreviousVersion="$PREV" -PcandidateVersion="$CAND")
    [ -n "${CAND_REPO:-}" ] && VERSIONS+=(-PcandidateRepo="$CAND_REPO")
    echo "Comparing SDK $PREV (previous) with $CAND (candidate)${CAND_REPO:+ from $CAND_REPO}"
    TASKS=(:host-app:assembleNoSdkBenchmark :host-app:assemblePreviousBenchmark :host-app:assembleCandidateBenchmark)
    [ "${PLANTED:-0}" = 1 ] && TASKS+=(:host-app:assembleCandidateSlowBenchmark)
    ./gradlew -q --console=plain "${VERSIONS[@]}" "${TASKS[@]}"
    rm -rf macrobenchmark/build/farmAssets && mkdir -p macrobenchmark/build/farmAssets
    cp "$(find host-app/build/outputs/apk/previous -name '*-benchmark.apk')" macrobenchmark/build/farmAssets/prev.apk
    cp "$(find host-app/build/outputs/apk/candidate -name '*-benchmark.apk')" macrobenchmark/build/farmAssets/cand.apk
    if [ "${PLANTED:-0}" = 1 ]; then
      cp "$(find host-app/build/outputs/apk/candidateSlow -name '*-benchmark.apk')" macrobenchmark/build/farmAssets/cands.apk
    fi
    ./gradlew -q --console=plain "${VERSIONS[@]}" :macrobenchmark:assembleBenchmark
    rm -rf out/farm-apks && mkdir -p out/farm-apks
    cp "$(find host-app/build/outputs/apk/noSdk -name '*-benchmark.apk')" out/farm-apks/host-nosdk.apk
    cp "$(find macrobenchmark/build/outputs/apk -name '*benchmark.apk')" out/farm-apks/macro.apk
    printf "previous_version=%s\ncandidate_version=%s\n" "$PREV" "$CAND" > out/farm-apks/versions.txt
    ls -l out/farm-apks
    ;;

  submit-gate)
    scenarios=${SCENARIOS:-pushEvent_x1,pushEvent_x100,pushProfile_x1,onUserLogin_x1}
    options=$(printf '{"ctperf.rounds": "%s", "ctperf.iterations": "%s", "ctperf.scenarios": "%s"}' \
      "${ROUNDS:-5}" "${ITERATIONS:-4}" "$scenarios")
    submit "$2" "$3" macro.apk com.clevertap.perf.macro.farm.GateSuite "${BUILD_TAG:-ctperf_gate}" true "$options"
    ;;

  submit-probe)
    submit "$2" "$3" macro.apk com.clevertap.perf.macro.research.InstructionCountProbeSuite "${BUILD_TAG:-ctperf_probe}" true
    ;;

  submit-micro)
    # The microbenchmark APK instruments itself; BrowserStack still requires an app, so noSdk is
    # passed and not used. One process per test, so tests after a00_aotCompile run compiled code.
    submit "$2" "$3" micro-cand.apk com.clevertap.perf.micro.SdkCallMicrobenchmark "${BUILD_TAG:-ctperf_micro}" false
    ;;

  wait)
    creds=$(auth)
    while :; do
      s=$(curl -s -u "$creds" "$API/espresso/v2/builds/$2" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("status",""))')
      case "$s" in running|queued|"") sleep 60 ;; *) echo "$s"; break ;; esac
    done
    ;;

  collect)
    build=$2; out=$3; creds=$(auth); mkdir -p "$out"
    curl -s -u "$creds" "$API/espresso/v2/builds/$build" > "$out/build.json"
    python3 - "$out/build.json" > "$out/sessions.txt" <<'PY'
import json, sys
d = json.load(open(sys.argv[1]))
for dev in d.get("devices", []):
    for s in dev.get("sessions", []):
        print(s["id"], dev.get("device"), s.get("status"))
PY
    while read -r sid device status; do
      curl -s -u "$creds" "$API/espresso/v2/builds/$build/sessions/$sid" > "$out/session-$sid.json"
      curl -s -u "$creds" -o "$out/assets-$sid.zip" "$API/espresso/v2/builds/$build/sessions/$sid/assets" || true
      curl -s -u "$creds" -o "$out/report-$sid.xml" "$API/espresso/v2/builds/$build/sessions/$sid/report" || true
      # Every test's instrumentation log. With singleRunnerInvocation each holds the whole run;
      # without it each holds one test. Concatenated into full.log either way.
      python3 -c 'import json,sys; [print(t["name"]+"\t"+t.get("instrumentation_log","")) for c in json.load(open(sys.argv[1]))["testcases"]["data"] for t in c["testcases"]]' \
        "$out/session-$sid.json" > "$out/logs-$sid.tsv"
      : > "$out/full.log"
      while IFS=$'\t' read -r _ url; do
        [ -n "$url" ] && curl -s -u "$creds" "$url" >> "$out/full.log"
      done < "$out/logs-$sid.tsv"
      echo "$sid $device $status"
    done < "$out/sessions.txt"
    ;;

  *)
    sed -n '2,24p' "$0"; exit 2 ;;
esac
