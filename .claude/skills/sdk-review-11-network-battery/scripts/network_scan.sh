#!/usr/bin/env bash
# Mechanical first pass for Phase 11: lists ADDED lines in a diff that touch network, retry,
# timeout, scheduling, wake-up and download code.
# Usage: network_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: verify each one against the real code (see references/checklist.md).
set -eu
base="${1:?usage: network_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"

if ! git rev-parse --verify --quiet "$base^{commit}" >/dev/null; then
  echo "error: base ref '$base' not found" >&2; exit 2
fi
if ! git rev-parse --verify --quiet "$head^{commit}" >/dev/null; then
  echo "error: head ref '$head' not found" >&2; exit 2
fi

diff_added() { # prints "file:line: text" for each added line (tests are skipped)
  git diff -U0 "$base...$head" -- '*.kt' '*.java' '*.xml' '*.gradle' '*.pro' 2>/dev/null \
    | awk '
        /^\+\+\+ b\// { f=substr($0,7); skip=(f ~ /\/(test|androidTest)\//); next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { t=substr($0,2); sub(/^[ \t]+/,"",t)
                if (!skip && t !~ /^(\/\/|\/\*|\*|import )/) printf "%s:%d: %s\n", f, ln, substr($0,2)
                ln++ }
      '
}

added="$(diff_added || true)"

scan() { # label, extended regex
  local out
  out=$(printf '%s\n' "$added" | grep -E -- ":[0-9]+: .*($2)" 2>/dev/null | head -40 || true)
  if [ -n "$out" ]; then echo "## $1"; echo "$out"; echo; fi
}

echo "# Network and battery scan: $base...$head"; echo
if [ -z "$added" ]; then echo "No added source lines in this diff."; echo; fi

scan "Retry, backoff, failure counters" 'retry|Retry|backoff|Backoff|networkRetryCount|responseFailureCount|getMinDelayFrequency|MAX_DELAY|PUSH_DELAY|failureFlush|generateRandomDelay|[Aa]ttempts?[A-Z_ =:]'
scan "Loops that may not end" 'while \((true|isActive|[a-zA-Z]*[Mm]ore|[a-zA-Z]*[Rr]etry)|for \(;;\)|do \{|repeat\(|\.retry\('
scan "Timeouts" 'connectTimeout|readTimeout|setConnectTimeout|setReadTimeout|callTimeout|CONNECT_TIMEOUT|READ_TIMEOUT|TIMEOUT|withTimeout|submitAndGetResult|setTimeout'
scan "HTTP client and URLs" 'HttpURLConnection|HttpsURLConnection|openConnection|[^A-Za-z]URL\(|OkHttp|instanceFollowRedirects|followRedirects|CtHttpClient|UrlConnectionHttpClient|CtApi\b|HttpBitmapLoader|BitmapDownloader'
scan "Sleep, blocking waits, delays" 'Thread\.sleep|SystemClock\.sleep|delay\(|\.await\(|\.get\([ \t]*[0-9]+[ \t]*,|runBlocking|\.join\(\)|CountDownLatch'
scan "Alarms (exact alarms need a permission on Android 12+)" 'AlarmManager|setExact|setAndAllowWhileIdle|setExactAndAllowWhileIdle|SCHEDULE_EXACT_ALARM|USE_EXACT_ALARM|setRepeating|setInexactRepeating|setAlarmClock'
scan "WorkManager and JobScheduler" 'WorkManager|PeriodicWorkRequest|OneTimeWorkRequest|setBackoffCriteria|setRequiredNetworkType|setRequiresCharging|setRequiresBatteryNotLow|JobScheduler|JobInfo|JobService|setPeriodic|setMinimumLatency|setExpedited|enqueueUnique|ExistingPeriodicWorkPolicy|ExistingWorkPolicy|CTWorkManager'
scan "Wake locks, services, boot" 'WakeLock|WAKE_LOCK|newWakeLock|\.acquire\(|startForeground|ForegroundService|foregroundServiceType|RECEIVE_BOOT_COMPLETED|BOOT_COMPLETED|startService|bindService'
scan "Flush triggers and timers" 'flushQueue|scheduleQueueFlush|flushOnAppBackground|flushDBQueue|flushQueueAsync|flushQueueSync|BATCH_SIZE|postDelayed|commsRunnable|FailureFlushListener'
scan "Domain, handshake, mute, redirects" 'handshake|Handshake|setDomain|saveDomainChanges|abortDueToDomainChange|spiky|Spiky|HEADER_DOMAIN|HEADER_MUTE|shouldMuteSdk|redirect|Redirect|"Location"'
scan "Offline and network state" 'isNetworkOnline|isOffline|setOffline|NetworkMonitor|ConnectivityManager|NetworkCallback|NetworkCapabilities|isActiveNetworkMetered|NetworkType\.|isWifiConnected|ACCESS_NETWORK_STATE'
scan "Payload size, compression, caps" 'GZIP|Gzip|gzip|Accept-Encoding|Content-Encoding|contentLength|downloadSizeLimit|SizeLimit|SIZE_LIMIT|MAX_(SIZE|BYTES|RETRIES|RETRY|ATTEMPTS|BATCH|ROWS|DELAY|DOWNLOAD)[A-Z_]*|parallelDownloads|limitedParallelism|Preload|preload|saveBytes'
scan "TLS, pinning, cleartext" 'http://|cleartext|usesCleartextTraffic|networkSecurityConfig|SSLSocketFactory|SSLContext|TrustManager|HostnameVerifier|isSslPinningEnabled|sslPinning|PINNED|Certificate'
scan "Status code handling" 'responseCode|\.code ==|\.code in|HTTP_[A-Z_]+|isSuccess\(\)|[^0-9]4[0-9][0-9][^0-9] *->|[^0-9]50[0-9][^0-9] *->|CallResult\.'
scan "Rate limit and server-told delay (Retry-After, 429, 503)" 'Retry-After|retryAfter|RETRY_AFTER|HTTP_UNAVAILABLE|[^0-9](429|503|413|408)[^0-9]|TooManyRequests|X-WZRK-MUTE'
scan "Expedited work and quota" 'setExpedited|OutOfQuotaPolicy|getForegroundInfo|ForegroundInfo|setForeground|STOP_REASON|getStopReason|onStopped|Result\.retry'
scan "Queue deletes on error (poison batch / destructive reaction)" 'deleteDatabase|deleteDB|removeAllEvents|cleanupSentEvents|cleanupStaleEvents|cleanupPushNotificationEvents'
scan "Push token refresh and providers" 'onNewToken|getToken|FirebaseMessaging|HmsInstanceId|deleteToken|refreshToken|alreadyHaveToken|registerToken'
scan "Network on main thread risk (check the thread by hand)" 'Looper\.getMainLooper|runOnUiThread|Dispatchers\.Main|MAIN_EXECUTOR|mainTask'
scan "Logging of bodies or tokens" 'requestBody|queueHeader|\$body|printStackTrace|token'

echo "## Manifest permission and component changes"
manifest=$(git diff -U0 "$base...$head" -- '*AndroidManifest.xml' 2>/dev/null | grep -E '^\+.*(uses-permission|<service|<receiver|foregroundServiceType|usesCleartext|networkSecurityConfig)' | head -20 || true)
if [ -n "$manifest" ]; then echo "$manifest"; else echo "None."; fi
echo

echo "## Network-related files changed"
git diff --name-only "$base...$head" 2>/dev/null \
  | grep -vE '/(test|androidTest)/' \
  | grep -E '/network/|/events/|/bitmap/|/pushnotification/|/geofence/|Work|Worker|Job|Alarm|NetworkManager|CtApi|EventQueue|Preload|Video|AndroidManifest' || echo "None."
echo

echo "## Checks"
if printf '%s\n' "$added" | grep -qE 'HttpURLConnection|openConnection'; then
  if ! printf '%s\n' "$added" | grep -qE 'connectTimeout|readTimeout|setConnectTimeout|setReadTimeout|HttpUrlConnectionParams'; then
    echo "WARN: new HttpURLConnection use with no timeout in the added lines. Read the code: the timeout may be set elsewhere."
  fi
fi
if printf '%s\n' "$added" | grep -qE 'setExact|SCHEDULE_EXACT_ALARM|AlarmManager'; then
  echo "WARN: alarms added. MAJOR unless justified; exact alarms need a permission on Android 12+."
fi
if printf '%s\n' "$added" | grep -qE 'newWakeLock|\.acquire\('; then
  echo "WARN: wake lock added. Check timeout and release in finally."
fi
if printf '%s\n' "$added" | grep -qE 'WorkManager\.getInstance' && ! printf '%s\n' "$added" | grep -qE 'CTWorkManagerAccessor'; then
  echo "WARN: direct WorkManager.getInstance in added lines. In Kotlin this breaks on WorkManager older than 2.10 (CP-01). Use CTWorkManagerAccessor."
fi
if printf '%s\n' "$added" | grep -qE 'PeriodicWorkRequest' && ! printf '%s\n' "$added" | grep -qE 'enqueueUniquePeriodicWork'; then
  echo "WARN: PeriodicWorkRequest without enqueueUniquePeriodicWork in added lines. Work may stack."
fi
if printf '%s\n' "$added" | grep -qE 'setExpedited'; then
  if ! printf '%s\n' "$added" | grep -qE 'getForegroundInfo|ForegroundInfo'; then
    echo "WARN: setExpedited added with no getForegroundInfo in the added lines. Android 11 and below need it. Also check OutOfQuotaPolicy."
  fi
  if ! printf '%s\n' "$added" | grep -qE 'OutOfQuotaPolicy'; then
    echo "WARN: setExpedited added with no OutOfQuotaPolicy in the added lines. Expedited work has a quota."
  fi
fi
if printf '%s\n' "$added" | grep -qE 'OneTimeWorkRequest|PeriodicWorkRequest|JobInfo'; then
  echo "NOTE: new scheduled job. The SDK already has push amp, push impressions flush and geofence jobs. Ask why it cannot reuse one (checklist: A new Worker must justify itself)."
fi
if printf '%s\n' "$added" | grep -qE 'responseCode|isSuccess\(\)|\.code ==|HTTP_[A-Z_]+' && ! printf '%s\n' "$added" | grep -qE 'Retry-After|retryAfter'; then
  echo "NOTE: new status-code handling and no Retry-After in the added lines. Fill the status table (checklist): 400/413/422 drop or split, 429/503 backoff and Retry-After. Server behaviour is not verified."
fi
if printf '%s\n' "$added" | grep -qE 'networkRetryCount *= *0|retryCount *= *0|attempts? *= *0'; then
  echo "NOTE: a retry counter is reset. Check it resets on a 200 only, not on any response."
fi
if printf '%s\n' "$added" | grep -qE 'FileFetchApi|BitmapDownloader|downloadFile|preload|Preload|openConnection' && ! printf '%s\n' "$added" | grep -qE 'isActiveNetworkMetered|UNMETERED|getRestrictBackgroundStatus|SizeLimit|SIZE_LIMIT'; then
  echo "NOTE: new download code with no size cap or metered/Data Saver check in the added lines (checklist: New bulk download needs a cap)."
fi
if printf '%s\n' "$added" | grep -qE 'deleteDatabase|deleteDB'; then
  echo "WARN: new deleteDatabase call. Only for proven corruption (see phase 12), never for a send or lock error."
fi
echo "Tests touched: $(git diff --name-only "$base...$head" 2>/dev/null | grep -cE '/(test|androidTest)/' || true) file(s)"
