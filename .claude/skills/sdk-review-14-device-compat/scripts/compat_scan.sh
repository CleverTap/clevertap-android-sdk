#!/usr/bin/env bash
# Mechanical first pass for Phase 14: lists ADDED lines in a diff that match device/OS compatibility patterns.
# Usage: compat_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: verify each on the head commit and against the Android docs.
set -euo pipefail
base="${1:?usage: compat_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"
for r in "$base" "$head"; do
  git rev-parse --verify --quiet "$r^{commit}" >/dev/null || { echo "error: ref '$r' not found" >&2; exit 2; }
done

# scan <label> <regex> <pathspec...>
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

echo "# Compat scan: $base...$head"; echo

scan "Version checks" 'Build\.VERSION|SDK_INT|VERSION_CODES|isPackageAndOsTargetsAbove|targetSdkVersion|minSdk|compileSdk|targetSdk' '*.kt' '*.java' '*.gradle' '*.kts' '*.toml'
scan "Lint/annotation escape hatches" '@RequiresApi|@TargetApi|@SuppressLint|@ChecksSdkIntAtLeast|tools:targetApi|tools:ignore' '*.kt' '*.java' '*.xml'
scan "Receivers and broadcasts" 'registerReceiver|unregisterReceiver|RECEIVER_(NOT_)?EXPORTED|sendBroadcast|sendOrderedBroadcast|BroadcastReceiver|ContextCompat\.registerReceiver|ACTION_CLOSE_SYSTEM_DIALOGS|LocalBroadcast' '*.kt' '*.java'
scan "PendingIntent / intents" 'PendingIntent|FLAG_(MUTABLE|IMMUTABLE|UPDATE_CURRENT|ONE_SHOT|CANCEL_CURRENT)|setPendingIntentBackgroundActivityStartMode|startActivity\(|startService\(|startForegroundService|getActivities\(|FLAG_ACTIVITY_NEW_TASK' '*.kt' '*.java'
scan "Foreground service, alarms, jobs, work" 'startForeground|foregroundServiceType|FOREGROUND_SERVICE|canScheduleExactAlarms|SCHEDULE_EXACT_ALARM|USE_EXACT_ALARM|AlarmManager|setExact|setAlarmClock|JobScheduler|JobInfo|JobService|WorkManager|OneTimeWorkRequest|PeriodicWorkRequest|WAKE_LOCK|USE_FULL_SCREEN_INTENT|setFullScreenIntent' '*.kt' '*.java' '*.xml'
scan "Notification APIs and permission" 'NotificationChannel|NotificationManager|NotificationManagerCompat|areNotificationsEnabled|POST_NOTIFICATIONS|POST_PROMOTED|ProgressStyle|setOngoing|shouldShowRequestPermissionRationale|requestPermissions|checkSelfPermission|importance' '*.kt' '*.java' '*.xml'
scan "WebView / HTML" 'WebView|WebSettings|WebViewCompat|WebViewFeature|loadData|loadUrl|addJavascriptInterface|setAllowFileAccess|JavascriptInterface' '*.kt' '*.java'
scan "Optional libraries (Media3, Glide, Firebase, HMS, Play)" 'androidx\.media3|exoplayer2|com\.bumptech\.glide|com\.google\.firebase|com\.huawei|com\.google\.android\.gms|com\.google\.android\.play|Class\.forName|NoClassDefFoundError|LinkageError|VideoLibChecker|installreferrer' '*.kt' '*.java' '*.gradle' '*.kts' '*.toml'
scan "System services and device features" 'getSystemService|Context\.[A-Z_]+_SERVICE|hasSystemFeature|PackageManager\.FEATURE|TelephonyManager|ConnectivityManager|WifiManager|UserManager|ActivityManager|isLowRamDevice|DisplayManager|WindowManager|BatteryManager|PowerManager|isIgnoringBatteryOptimizations' '*.kt' '*.java'
scan "Package visibility / other apps" 'queryIntentActivities|queryIntentServices|resolveActivity|getLaunchIntentForPackage|getPackageInfo|getInstalledPackages|getInstalledApplications|<queries|<package android:name' '*.kt' '*.java' '*.xml'
scan "Process / user / storage" 'android:process|getProcessName|isMainProcess|myPid|MODE_MULTI_PROCESS|MODE_PRIVATE|createDeviceProtectedStorageContext|isUserUnlocked|directBootAware|UserHandle|getExternalFilesDir|getExternalCacheDir|getFilesDir|getCacheDir|getDatabasePath|moveSharedPreferencesFrom' '*.kt' '*.java' '*.xml'
scan "Time / locale" 'System\.currentTimeMillis|SystemClock|Calendar\.getInstance|TimeZone|SimpleDateFormat|DateFormat|Locale\.|toLowerCase\(\)|toUpperCase\(\)|String\.format\(' '*.kt' '*.java'
scan "Manifest components and permissions" 'android:exported|<receiver|<service|<activity|<provider|<uses-permission|<uses-feature|<meta-data|<intent-filter|taskAffinity|launchMode|screenOrientation|resizeableActivity|configChanges|enableOnBackInvokedCallback|supportsRtl|usesCleartextTraffic|networkSecurityConfig' '*/AndroidManifest.xml'
scan "Native libs / packaging / ABI" 'jniLibs|abiFilters|externalNativeBuild|ndk|useLegacyPackaging|packagingOptions|packaging \{|\.so\b|System\.loadLibrary' '*.gradle' '*.kts' '*.kt' '*.java' '*.toml'
scan "Plain http URLs / cleartext" 'http://[^"]*[A-Za-z0-9]' '*.kt' '*.java'
scan "Plain http URLs in manifests and network config" 'http://|cleartextTrafficPermitted' '*/AndroidManifest.xml' '*/res/xml/*.xml'

echo "## Changed manifests and build files"
git diff --name-only "$base...$head" | grep -E 'AndroidManifest\.xml|build\.gradle|\.toml$|consumer-rules|proguard' || echo "(none)"
echo
echo "Reminder: this scan cannot see OS or OEM behaviour. Fill the matrix (references/compat-matrix.md) and list unrun rows under Not verified."
