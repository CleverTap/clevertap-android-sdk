#!/usr/bin/env bash
# Phase 16: cold-start benchmark with `adb shell am start -W`.
#
# Measure:  startup_bench.sh -p <package> -a <activity> [-n 10] [-s <serial>] [-w 3] [-u 1] [-o <csv>] [-l <label>]
# Compare:  startup_bench.sh --compare <base.csv> <head.csv>
#
#   -p  package id (sample app: com.clevertap.demo)
#   -a  launcher activity, short or full (sample app: .HomeScreenActivity)
#   -n  measured runs (default 10)      -u  warm-up runs that are thrown away (default 1)
#   -w  seconds to wait between runs (default 3)   -s  adb serial (needed if >1 device)
#   -o  write one CSV line per run: label,run,total_ms,wait_ms,this_ms,state
# Each run: `am force-stop` (cold process), then `am start -W`. Prints median / min / max / spread.
# Compare verdict (median of TotalTime, head minus base): <+50 ms OK, +50..+149 WARN, >=+150 MAJOR.
# Needs: adb, awk. Read-only toward the repo. Does not install or clear app data.
set -uo pipefail

median() { sort -n | awk '{a[NR]=$1} END{ if(NR==0){print "NA"; exit} if(NR%2){print a[(NR+1)/2]} else {printf "%.1f\n",(a[NR/2]+a[NR/2+1])/2} }'; }

if [ "${1:-}" = "--compare" ]; then
  b="${2:?base csv}"; h="${3:?head csv}"
  mb=$(awk -F, '$6=="COLD"{print $3}' "$b" | median); mh=$(awk -F, '$6=="COLD"{print $3}' "$h" | median)
  [ "$mb" = NA ] || [ "$mh" = NA ] && { echo "NO_COLD_RUNS in one of the files (check that the state column says COLD)"; exit 2; }
  awk -v b="$mb" -v h="$mh" 'BEGIN{d=h-b; v=(d>=150)?"MAJOR":(d>=50)?"WARN":"OK";
     printf "TotalTime median base=%.1f ms head=%.1f ms delta=%+.1f ms (%+.1f%%) verdict=%s\n", b,h,d,(b>0?d*100/b:0),v}'
  echo "Note: compare spread too; if head and base ranges overlap strongly, call it noise (see references/false-positives.md)."
  exit 0
fi

PKG="" ACT="" N=10 SER="" WAIT=3 WARM=1 CSV="" LABEL="run"
while getopts "p:a:n:s:w:u:o:l:h" o; do
  case $o in
    p) PKG=$OPTARG;; a) ACT=$OPTARG;; n) N=$OPTARG;; s) SER=$OPTARG;; w) WAIT=$OPTARG;;
    u) WARM=$OPTARG;; o) CSV=$OPTARG;; l) LABEL=$OPTARG;; h) sed -n '2,14p' "$0"; exit 0;;
    *) exit 64;;
  esac
done
[ -n "$PKG" ] && [ -n "$ACT" ] || { echo "need -p <package> -a <activity> (see -h)" >&2; exit 64; }
command -v adb >/dev/null || { echo "adb not found (set PATH to <ANDROID_HOME>/platform-tools)" >&2; exit 69; }
ADB=(adb); [ -n "$SER" ] && ADB=(adb -s "$SER")
state=$("${ADB[@]}" get-state 2>/dev/null || true)
[ "$state" = device ] || { echo "NO_DEVICE: no ready device/emulator ('adb devices'). Report 'Not measured'." >&2; exit 69; }
"${ADB[@]}" shell pm path "$PKG" 2>/dev/null | grep -q package: || { echo "package $PKG is not installed" >&2; exit 66; }

[ -n "$CSV" ] && : > "$CSV"
totals=(); waits=()
total_runs=$((N + WARM))
for ((i=1; i<=total_runs; i++)); do
  "${ADB[@]}" shell am force-stop "$PKG" >/dev/null 2>&1
  "${ADB[@]}" shell input keyevent KEYCODE_HOME >/dev/null 2>&1
  sleep 1
  out=$("${ADB[@]}" shell am start -W -n "$PKG/$ACT" 2>&1 | tr -d '\r')
  st=$(echo "$out" | awk -F': ' '/LaunchState/{print $2}')
  tt=$(echo "$out" | awk -F': ' '/^TotalTime/{print $2}')
  wt=$(echo "$out" | awk -F': ' '/^WaitTime/{print $2}')
  th=$(echo "$out" | awk -F': ' '/^ThisTime/{print $2}')
  if [ -z "$tt" ]; then echo "run $i: no TotalTime in output:"; echo "$out" | head -5; sleep "$WAIT"; continue; fi
  if [ "$i" -le "$WARM" ]; then
    echo "warm-up $i: TotalTime=$tt ms (discarded)"
  else
    echo "run $((i-WARM)): TotalTime=$tt ms WaitTime=${wt:-NA} ms ThisTime=${th:-NA} ms state=${st:-NA}"
    [ "$st" = COLD ] && { totals+=("$tt"); waits+=("${wt:-0}"); }
    [ -n "$CSV" ] && echo "$LABEL,$((i-WARM)),$tt,${wt:-NA},${th:-NA},${st:-NA}" >> "$CSV"
  fi
  sleep "$WAIT"
done
"${ADB[@]}" shell am force-stop "$PKG" >/dev/null 2>&1

if [ ${#totals[@]} -eq 0 ]; then echo "NO_COLD_RUNS: no run reported LaunchState COLD. Not measured."; exit 2; fi
printf '%s\n' "${totals[@]}" | awk -v n="${#totals[@]}" -v med="$(printf '%s\n' "${totals[@]}" | median)" \
  -v wmed="$(printf '%s\n' "${waits[@]}" | median)" '
  {v[NR]=$1; s+=$1; if(NR==1||$1<mn)mn=$1; if($1>mx)mx=$1}
  END{m=s/n; for(i=1;i<=n;i++)q+=(v[i]-m)^2; sd=(n>1)?sqrt(q/(n-1)):0;
      printf "RESULT cold_runs=%d TotalTime median=%s ms min=%d max=%d mean=%.1f stdev=%.1f | WaitTime median=%s ms\n", n,med,mn,mx,m,sd,wmed}'
echo "Device: $("${ADB[@]}" shell getprop ro.product.model | tr -d '\r') API $("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r') ($("${ADB[@]}" shell getprop ro.kernel.qemu | tr -d '\r' | sed 's/^1$/emulator/;s/^$/device/'))"
