#!/usr/bin/env bash
# Loops font scale x dark mode x RTL on ONE attached device/emulator and captures a screenshot
# and a uiautomator dump for each combination. Open the SDK surface (inbox, in-app, notification shade)
# BEFORE you run it. The script never launches the app; it only changes settings and captures the current screen.
# With RTL on it force-stops the package first, so use --prompt there and re-open the surface before each capture.
# Usage: device_ui_matrix.sh <out-dir> <package> [--scales "1.0 1.3 2.0"] [--serial <adb-serial>] [--prompt]
#   --prompt   pause for Enter before each capture (use when a setting change closes the surface)
# Restores font_scale, night mode, RTL on exit. Never edits the repo. Needs `adb`.
set -uo pipefail

out="${1:?usage: device_ui_matrix.sh <out-dir> <package> [--scales \"1.0 1.3 2.0\"] [--serial S] [--prompt]}"
pkg="${2:?package name required (force-stopped when RTL is on)}"
shift 2
scales="1.0 1.3 2.0"; serial=""; prompt=0
while [ $# -gt 0 ]; do
  case "$1" in
    --scales) scales="$2"; shift 2;;
    --serial) serial="$2"; shift 2;;
    --prompt) prompt=1; shift;;
    *) echo "unknown arg $1" >&2; exit 2;;
  esac
done

command -v adb >/dev/null || { echo "adb not found"; exit 1; }
A=(adb); [ -n "$serial" ] && A=(adb -s "$serial")
n=$(adb devices | awk 'NR>1 && $2=="device"' | wc -l | tr -d ' ')
if [ "$n" -eq 0 ]; then echo "No device attached (adb devices shows none). Not run."; exit 3; fi
if [ "$n" -gt 1 ] && [ -z "$serial" ]; then echo "More than one device; pass --serial."; exit 3; fi

mkdir -p "$out"
sdk=$("${A[@]}" shell getprop ro.build.version.sdk | tr -d '\r')
orig_scale=$("${A[@]}" shell settings get system font_scale | tr -d '\r')
orig_rtl=$("${A[@]}" shell settings get global debug.force_rtl | tr -d '\r')
orig_night=$("${A[@]}" shell cmd uimode night | tr -d '\r' | sed 's/.*: *//')
[ "$orig_scale" = "null" ] && orig_scale=1.0
[ "$orig_rtl" = "null" ] && orig_rtl=0

restore() {
  echo "Restoring settings..."
  "${A[@]}" shell settings put system font_scale "$orig_scale" >/dev/null
  "${A[@]}" shell settings put global debug.force_rtl "$orig_rtl" >/dev/null
  case "$orig_night" in
    *yes*) "${A[@]}" shell cmd uimode night yes >/dev/null;;
    *no*)  "${A[@]}" shell cmd uimode night no >/dev/null;;
    *)     "${A[@]}" shell cmd uimode night auto >/dev/null;;
  esac
}
trap restore EXIT

density=$("${A[@]}" shell wm density | tr -d '\r' | grep -o '[0-9]*$' | tail -1)
{ echo "api=$sdk density=$density model=$("${A[@]}" shell getprop ro.product.model | tr -d '\r') manufacturer=$("${A[@]}" shell getprop ro.product.manufacturer | tr -d '\r')"
  echo "orig: font_scale=$orig_scale force_rtl=$orig_rtl night=$orig_night"; } > "$out/device.txt"

count=0
for rtl in 0 1; do
  "${A[@]}" shell settings put global debug.force_rtl "$rtl" >/dev/null
  for night in no yes; do
    "${A[@]}" shell cmd uimode night "$night" >/dev/null
    for fs in $scales; do
      "${A[@]}" shell settings put system font_scale "$fs" >/dev/null
      # RTL needs a process restart to take effect; the activity is recreated by the font/night change.
      [ "$rtl" = "1" ] && "${A[@]}" shell am force-stop "$pkg" >/dev/null 2>&1
      sleep 2
      if [ "$prompt" -eq 1 ]; then read -r -p "[rtl=$rtl night=$night fs=$fs] open the surface, press Enter: " _; fi
      tag="fs${fs}_$([ "$night" = yes ] && echo dark || echo light)_$([ "$rtl" = 1 ] && echo rtl || echo ltr)"
      "${A[@]}" exec-out screencap -p > "$out/$tag.png"
      "${A[@]}" shell uiautomator dump /sdcard/_ui.xml >/dev/null 2>&1
      "${A[@]}" exec-out cat /sdcard/_ui.xml > "$out/$tag.xml" 2>/dev/null
      "${A[@]}" shell rm -f /sdcard/_ui.xml >/dev/null 2>&1
      echo "captured $tag ($(wc -c < "$out/$tag.png" | tr -d ' ') bytes png)"
      count=$((count+1))
    done
  done
done
echo "Done: $count combinations in $out. Settings will be restored."
echo "Next: compare bounds in the .xml dumps (see references/device-test-procedure.md section 6) and look at the PNGs."
