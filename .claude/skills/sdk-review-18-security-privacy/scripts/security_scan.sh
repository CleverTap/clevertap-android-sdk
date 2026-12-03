#!/usr/bin/env bash
# Mechanical first pass for Phase 18: lists ADDED lines in a diff that match security and privacy patterns.
# Usage: security_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: read each one in context before reporting. A quiet scan is not a clean bill.
set -euo pipefail
base="${1:?usage: security_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"

git rev-parse --verify -q "$base^{commit}" >/dev/null || { echo "unknown base ref: $base" >&2; exit 2; }
git rev-parse --verify -q "$head^{commit}" >/dev/null || { echo "unknown head ref: $head" >&2; exit 2; }
# Use two dots when base is an ancestor-style range like HEAD~40, three dots otherwise: both work with git diff.
range="$base...$head"
git diff -U0 "$range" >/dev/null 2>&1 || range="$base..$head"

total=0
scan() { # label, regex [, path globs...]
  local label="$1" re="$2"; shift 2
  local globs=("$@")
  [ ${#globs[@]} -eq 0 ] && globs=('*.kt' '*.java' '*.gradle' '*.pro' '*.xml' '*.properties' '*.json')
  local out
  # skip tests and the .claude folder: hits there are noise for a security scan
  out=$(git diff -U0 "$range" -- "${globs[@]}" ':(exclude).claude' ':(exclude)*/src/test/*' ':(exclude)*/src/androidTest/*' 2>/dev/null \
    | RE="$re" awk '
        /^\+\+\+ b\// { f=substr($0,7); next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { line=substr($0,2); if (line ~ ENVIRON["RE"]) printf "%s:%d: %s\n", f, ln, line; ln++ }
      ' | head -40 || true)
  if [ -n "$out" ]; then
    echo "## $label"; echo "$out"; echo
    total=$((total + $(printf '%s\n' "$out" | wc -l)))
  fi
}

echo "# Security and privacy scan: $range"; echo

# Platform
scan "Exported components" 'android:exported="true"|exported *= *true'
scan "Intent filters (new reachability)" '<intent-filter|<action android:name|<data android:scheme|<category android:name'
scan "Manifest: components added" '<(activity|service|receiver|provider)[ >]' '*.xml'
scan "PendingIntent and flags" 'PendingIntent\.|FLAG_MUTABLE|FLAG_IMMUTABLE|FLAG_ONE_SHOT|FLAG_UPDATE_CURRENT|PendingIntentCompat'
scan "FileProvider and shared paths" 'FileProvider|FILE_PROVIDER_PATHS|grantUriPermissions|root-path|external-path|files-path|cache-path|FLAG_GRANT_(READ|WRITE)_URI_PERMISSION'
scan "Intents built from data / launches (check source of the string)" 'startActivity\(|startActivities\(|sendBroadcast\(|startService\(|sendOrderedBroadcast\(|Intent\.parseUri|Intent\(Intent\.ACTION_VIEW|Uri\.parse\(|getParcelableExtra|getParcelable\(.*Intent|registerReceiver\('
scan "New permissions" 'uses-permission|<permission |android\.permission\.' '*.xml' '*.kt' '*.java'

# WebView
scan "WebView settings and JS bridge" 'setJavaScriptEnabled|javaScriptEnabled|allowFileAccess|allowContentAccess|allowFileAccessFromFileURLs|allowUniversalAccessFromFileURLs|addJavascriptInterface|@JavascriptInterface|loadUrl\(|loadData|evaluateJavascript|setMixedContentMode|WebViewClient|onReceivedSslError'

# Crypto
scan "Weak or risky crypto" 'MessageDigest\.getInstance\("?(MD5|SHA-?1)|"(MD5|SHA-?1)"|AES/ECB|/ECB/|DES|RC4|PBEWithMD5|PKCS5Padding|NoPadding|Cipher\.getInstance'
scan "Hard-coded key, IV, salt, secret" '(^|[^A-Za-z])(secret|password|passwd|salt|iv|apiKey|api_key|privateKey|encryptionKey)[A-Za-z_]* *[:=] *"[A-Za-z0-9+/=_<>#-]{8,}"|(^|[^A-Z])(SECRET|PASSWORD|SALT|IV|API_KEY|PRIVATE_KEY|ENCRYPTION_KEY|CRYPTION_[A-Z]+)[A-Z_]* *= *"[^"]{4,}"'
scan "Random vs SecureRandom" 'java\.util\.Random|[^a-zA-Z]Random\(\)|Math\.random|SecureRandom'
scan "Keystore and keys" 'AndroidKeyStore|KeyStore\.getInstance|KeyGenParameterSpec|KeyGenerator|ENCRYPTION_KEY|containsAlias|setUserAuthenticationRequired|generateOrGetKey|AESCrypt|AESGCMCrypt|CryptHandler|CryptMigrator'

# Network
scan "Cleartext http and network config" 'http://|usesCleartextTraffic|networkSecurityConfig|cleartextTrafficPermitted'
scan "TLS / trust overrides" 'TrustManager|X509TrustManager|HostnameVerifier|setHostnameVerifier|SSLSocketFactory|SSLContext|HttpsURLConnection|CertificatePinner|checkServerTrusted|ALLOW_ALL_HOSTNAME_VERIFIER'

# Storage and backup
scan "Storage, backup, world access" 'MODE_WORLD|getExternalStorage|getExternalFilesDir|getExternalCacheDir|allowBackup|dataExtractionRules|fullBackupContent|getSharedPreferences|openFileOutput|Environment\.'

# Privacy
scan "Logging of ids / secrets (check what is logged)" '(Logger|Log)\.[a-z]\(.*(token|deviceId|device_id|guid|identity|email|phone|gaid|advertis|accountId|accountToken|payload|fcm|push_?token)|printStackTrace'
scan "New identifiers" 'AdvertisingIdClient|getAdvertisingIdInfo|AD_ID|ANDROID_ID|Settings\.Secure|getImei|getDeviceId\(|Build\.SERIAL|Build\.getSerial|getMacAddress|getSubscriberId|getLine1Number|TelephonyManager|READ_PHONE_STATE|WifiInfo|getInstalledPackages|getInstalledApplications|queryIntentActivities|LocationManager|getLastKnownLocation|FusedLocation'
scan "Consent / opt-out gates (check new send paths use them)" 'isCurrentUserOptedOut|setOptOut|optOut|OptOut|isOffline|setOffline|isAnalyticsOnly|isPersonalizationEnabled|enableDeviceNetworkInfoReporting|useGoogleAdId|consent|Consent'

# Secrets in diff
scan "Possible secrets in the diff" 'AKIA[0-9A-Z]{16}|-----BEGIN [A-Z ]*PRIVATE KEY|storePassword|keyPassword|api[_-]?key *[:=] *"[^"]{8,}"|Bearer [A-Za-z0-9._-]{16,}|local\.properties'

echo "## Files that matter for security (changed)"
git diff --name-only "$range" | grep -E 'AndroidManifest\.xml$|consumer-rules\.pro$|file_paths.*\.xml$|network_security|backup_rules|data_extraction|/cryption/|PendingIntent|FileProvider|WebView|InAppActionHandler|Receiver|Activity|\.gradle$|libs\.versions\.toml$' || echo "(none)"
echo
echo "## Dependency lines added or changed (check licence and CVE)"
git diff -U0 "$range" -- '*.gradle' '*.toml' '*.kts' 2>/dev/null | grep -E '^\+[^+]' | grep -vE '^\+ *//' | grep -E 'implementation|api[ (]|compileOnly|runtimeOnly|^\+[a-zA-Z0-9_.-]+ *= *"' || echo "(none)"
echo
echo "Total hits: $total (hypotheses, read each in context)"
