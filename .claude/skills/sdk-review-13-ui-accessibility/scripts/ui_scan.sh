#!/usr/bin/env bash
# Mechanical first pass for Phase 13: lists ADDED lines in a diff that match UI risk patterns.
# Usage: ui_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: verify each one on the head commit and on a device.
set -euo pipefail
base="${1:?usage: ui_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"
for r in "$base" "$head"; do
  git rev-parse --verify --quiet "$r^{commit}" >/dev/null || { echo "error: ref '$r' not found" >&2; exit 2; }
done

# scan <label> <regex> <pathspec...>   prints "file:line: text" for added lines matching regex
scan() {
  local label="$1" re="$2"; shift 2
  local out
  out=$(git diff -U0 "$base...$head" -- "$@" ':(exclude)sample' ':(exclude)*/src/test/*' ':(exclude)*/src/androidTest/*' 2>/dev/null \
    | RE="$re" awk '
        /^\+\+\+ b\// { f=substr($0,7); next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { line=substr($0,2); if (line ~ ENVIRON["RE"]) printf "%s:%d: %s\n", f, ln, line; ln++ }
      ' | head -40) || true
  if [ -n "$out" ]; then echo "## $label"; echo "$out"; echo; fi
}

# Sample app and tests are excluded from the scans (noise); tests are counted at the end.

echo "# UI scan: $base...$head"; echo

echo "## Changed UI resource files"
git diff --name-status "$base...$head" -- '*/res/*' ':(exclude)sample' | head -60 || true
echo

echo "## Layout variants touched (check sibling folders for the same name)"
git diff --name-only "$base...$head" -- '*/res/layout*/*.xml' ':(exclude)sample' \
  | while read -r f; do n=$(basename "$f"); echo "$n: $(git ls-tree -r --name-only "$head" | grep "/res/layout[^/]*/$n\$" | sed 's#.*/res/##; s#/.*##' | sort -u | tr '\n' ' ')"; done | sort -u
echo

scan "Left/right instead of start/end (RTL)" 'layout_(margin|alignParent|toLeftOf|toRightOf|alignLeft|alignRight)(Left|Right)|android:(padding|drawable)(Left|Right)|gravity="[^"]*(left|right)|Gravity\.(LEFT|RIGHT)' '*/res/*.xml' '*.kt' '*.java'
scan "Hard-coded colors" '(#[0-9A-Fa-f]{6,8}\b)|Color\.parseColor\("#|Color\.(WHITE|BLACK|RED|GRAY)|0x[fF][fF][0-9A-Fa-f]{6}' '*/res/layout*/*.xml' '*/res/drawable*/*.xml' '*.kt' '*.java'
scan "colors.xml / night / theme changes" '<color |<style |parent="|DayNight|forceDark|forceDarkAllowed|isLightTheme' '*/res/values*/*.xml'
scan "Dimens, fixed heights, text sizes" 'layout_height="[0-9.]+(dp|px)"|textSize="[0-9.]+(dp|px)"|<dimen |setTextSize|COMPLEX_UNIT_(PX|DIP)|minHeight|minWidth' '*/res/*.xml' '*.kt' '*.java'
scan "Accessibility: labels, importance, announcements" 'contentDescription|importantForAccessibility|announceForAccessibility|stateDescription|AccessibilityDelegate|accessibilityLiveRegion|labelFor|TouchDelegate|setAccessibility' '*/res/*.xml' '*.kt' '*.java'
scan "Clickable views to check for label and 48dp" 'android:clickable="true"|android:focusable|setOnClickListener|ImageButton|android:onClick' '*/res/layout*/*.xml' '*.kt' '*.java'
scan "Hard-coded user-visible text in layouts" 'android:text="[^@?]|android:hint="[^@?]|android:contentDescription="[^@?]|android:title="[^@?]' '*/res/*.xml'
scan "Hard-coded user-visible text in code" 'setText\("|\.text = "|setContentDescription\("|contentDescription = "|Toast\.makeText\([^,]*, *"|setTitle\("' '*.kt' '*.java'
scan "Strings, plurals, translations" '<string |<plurals |<item quantity|translatable|getQuantityString|String\.format|Locale\.(US|ENGLISH)' '*/res/values*/*.xml' '*.kt' '*.java'
scan "Insets, cutouts, system bars, back handling" 'WindowInsets|setOnApplyWindowInsetsListener|fitsSystemWindows|enableEdgeToEdge|setDecorFitsSystemWindows|displayCutout|layoutInDisplayCutoutMode|statusBarColor|navigationBarColor|OnBackPressedCallback|onBackPressed|OnBackInvokedCallback|windowSoftInputMode|systemBarsBehavior' '*/res/*.xml' '*.kt' '*.java' '*/AndroidManifest.xml'
scan "Orientation / size / configChanges" 'screenOrientation|configChanges|requestedOrientation|resizeableActivity|sw[0-9]+dp|getResources\(\)\.getConfiguration|displayMetrics|DisplayMetrics|WindowMetrics|isTablet|Configuration\.ORIENTATION' '*/res/*.xml' '*.kt' '*.java' '*/AndroidManifest.xml'
scan "Animation / motion" 'Animator|ObjectAnimator|ValueAnimator|startAnimation|AnimationUtils|animate\(\)|autoPlay|auto_play|ANIMATOR_DURATION_SCALE|scheduleAtFixedRate|postDelayed' '*/res/*.xml' '*.kt' '*.java'
scan "RemoteViews and push-template views" 'RemoteViews|setTextViewText|setImageViewBitmap|setOnClickPendingIntent|setViewVisibility|setChronometer|setProgressBar|ConstraintLayout|CardView|MaterialButton|RecyclerView|androidx\.|app:' '*/pushtemplates/*' '*/clevertap-pushtemplates/*'
scan "Media / PIP / video UI" 'PlayerView|Media3|ExoPlayer|PIP[A-Z][A-Za-z]*View|ct_media3|CtVideoControls|play_button|mute' '*/res/*.xml' '*.kt' '*.java'

echo "## Tests touching UI in this diff"
echo "UI tests changed: $(git diff --name-only "$base...$head" | grep -ciE '(androidTest|test)/.*(inbox|inapp|fragment|layout|view|activity|template)' || true) file(s)"
echo "Reminder: this scan cannot see rendering. Run scripts/device_ui_matrix.sh on a device and list anything not run under Not verified."
