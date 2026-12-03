#!/usr/bin/env bash
# Phase 3: compare two AARs (base vs head). Read-only; extracts only into a temp dir.
# Usage: size_delta.sh <base.aar> <head.aar>
# Optional env: ANDROID_HOME (for d8/dexdump method counts, uses latest build-tools and highest platform).
set -euo pipefail
base="${1:?usage: size_delta.sh <base.aar> <head.aar>}"; head="${2:?usage}"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
fsize() { stat -f%z "$1" 2>/dev/null || stat -c%s "$1"; }

metrics() { # aar tag
  local d="$tmp/$2"; mkdir -p "$d"; unzip -q -o "$1" -d "$d"
  local jar="$d/classes.jar" classes="-" methods="-" dexc="-"
  [ -f "$jar" ] && classes=$(unzip -l "$jar" | grep -c '\.class$' || true)
  if [ -n "${ANDROID_HOME:-}" ] && [ -f "$jar" ]; then
    local bt pl; bt=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)
    pl=$(ls -d "$ANDROID_HOME"/platforms/android-* 2>/dev/null | sort -V | tail -1)
    if [ -x "$bt/d8" ] && [ -f "$pl/android.jar" ]; then
      mkdir -p "$d/dex"; "$bt/d8" --release --min-api 23 --lib "$pl/android.jar" --output "$d/dex" "$jar" >/dev/null 2>&1 || true
      if [ -f "$d/dex/classes.dex" ] && [ -x "$bt/dexdump" ]; then
        methods=$("$bt/dexdump" -f "$d/dex/classes.dex" | awk '/method_ids_size/{print $3; exit}' | tr -d ',')
        dexc=$("$bt/dexdump" -f "$d/dex/classes.dex" | awk '/class_defs_size/{print $3; exit}' | tr -d ',')
      fi
    fi
  fi
  echo "$(fsize "$1") $( [ -f "$jar" ] && fsize "$jar" || echo 0) $classes $methods $dexc $(find "$d/res" -type f 2>/dev/null | wc -l | tr -d ' ') $(find "$d/jni" -type f 2>/dev/null | wc -l | tr -d ' ')"
}
read -r b_aar b_jar b_cls b_m b_dc b_res b_so <<<"$(metrics "$base" base)"
read -r h_aar h_jar h_cls h_m h_dc h_res h_so <<<"$(metrics "$head" head)"

row() { # name base head
  if [[ "$2" =~ ^[0-9]+$ && "$3" =~ ^[0-9]+$ ]]; then printf "%-22s %12s %12s %+12d\n" "$1" "$2" "$3" "$(( $3 - $2 ))"
  else printf "%-22s %12s %12s %12s\n" "$1" "$2" "$3" "n/a"; fi
}
printf "%-22s %12s %12s %12s\n" Metric Base Head Delta
row "AAR bytes" "$b_aar" "$h_aar"
row "classes.jar bytes" "$b_jar" "$h_jar"
row ".class files" "$b_cls" "$h_cls"
row "dex method refs" "$b_m" "$h_m"
row "dex classes" "$b_dc" "$h_dc"
row "res files" "$b_res" "$h_res"
row "native lib files" "$b_so" "$h_so"
d=$(( h_aar - b_aar ))
echo
echo "AAR delta: $d bytes (~$(( d / 1024 )) KB). Under 2 KB is tool noise."
echo "Compare with thresholds in references/size-perf.md (bug fix: >5/20/50 KB = MINOR/MEDIUM/MAJOR; feature: >30/100/200 KB)."
echo; echo "Largest entries in head AAR:"; unzip -l "$head" | sort -k1 -n -r | sed -n 1,8p
