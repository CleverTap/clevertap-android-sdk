#!/usr/bin/env bash
# Mechanical first pass for the storage checklist: lists ADDED lines in a diff that touch schema, versions,
# SharedPreferences keys, encryption, deletes, trimming, files, device id and backup.
# Usage: storage_scan.sh <base-ref> [head-ref=HEAD]   (run from the repo root; read-only)
# Hits are hypotheses only: verify each one against the real code (see references/checklist.md).
set -eu
base="${1:?usage: storage_scan.sh <base-ref> [head-ref]}"
head="${2:-HEAD}"

if ! git rev-parse --verify --quiet "$base^{commit}" >/dev/null; then
  echo "error: base ref '$base' not found" >&2; exit 2
fi
if ! git rev-parse --verify --quiet "$head^{commit}" >/dev/null; then
  echo "error: head ref '$head' not found" >&2; exit 2
fi

SRC=('*.kt' '*.java' '*.xml' '*.gradle' '*.pro')

diff_lines() { # $1 = "+" for added lines, "-" for removed lines; prints "file:line: text"
  git diff -U0 "$base...$head" -- "${SRC[@]}" 2>/dev/null \
    | SIGN="$1" awk '
        /^\+\+\+ b\// { f=substr($0,7); skip=(f ~ /\/(test|androidTest)\//); next }
        /^--- / { next }
        /^@@/ { match($0,/\+[0-9]+/); ln=substr($0,RSTART+1,RLENGTH-1)+0; next }
        /^\+/ { if (ENVIRON["SIGN"]=="+") { t=substr($0,2); sub(/^[ \t]+/,"",t)
                  if (!skip && t !~ /^(\/\/|\/\*|\*|import )/) printf "%s:%d: %s\n", f, ln, substr($0,2) }
                ln++; next }
        /^-/ { if (ENVIRON["SIGN"]=="-" && !skip) printf "%s: %s\n", f, substr($0,2) }
      '
}

added="$(diff_lines + || true)"
removed="$(diff_lines - || true)"

scan() { # label, extended regex
  local out
  out=$(printf '%s\n' "$added" | grep -E -- ":[0-9]+: .*($2)" 2>/dev/null | head -40 || true)
  if [ -n "$out" ]; then echo "## $1"; echo "$out"; echo; fi
}

echo "# Storage and upgrade scan: $base...$head"; echo
if [ -z "$added" ] && [ -z "$removed" ]; then echo "No source changes in this diff."; echo; fi

scan "Schema statements (need a version bump and an onUpgrade branch)" 'CREATE TABLE|ALTER TABLE|DROP TABLE|CREATE (UNIQUE )?INDEX|DROP INDEX|ADD COLUMN|RENAME (TO|COLUMN)|PRIMARY KEY|NOT NULL|DEFAULT +(.[A-Za-z]|[0-9]|NULL)'
scan "DB version and upgrade hooks" 'DATABASE_VERSION|DB_VERSION|onUpgrade|onDowngrade|onCreate\(.*SQLiteDatabase|onOpen\(|oldVersion|newVersion|SQLiteOpenHelper'
scan "Tables and columns (enum Table / object Column)" 'enum class Table|Table\.[A-Z_]+|object Column|tableName'
scan "Raw SQL and queries" 'execSQL|rawQuery|compileStatement|\.query\(|\.insert\(|insertWithOnConflict|\.update\(|\.replace\(|UPSERT|ON CONFLICT|CONFLICT_'
scan "Destructive calls" 'deleteDatabase|deleteDB|\.delete\(|DELETE FROM|DROP |removeAll|clearAll|\.clear\(\)|\.remove\(|removeImmediate|deleteFile|deleteRecursively|clearFileAssets'
scan "SharedPreferences and StorageHelper" 'getSharedPreferences|SharedPreferences|StorageHelper\.|CTPreference|readString|writeString|readInt|writeInt|readBoolean|writeBoolean|putString|putInt|putLong|putBoolean|\.apply\(\)|\.commit\(\)|getPreferences|edit\('
scan "Key names and namespaces" '[A-Z_]*(KEY|_TAG|PREFS|PREF_|NAMESPACE)[A-Z_]* *=|"__[a-z]|storageKeyWithSuffix|nameSpace|namespace'
scan "Encryption and crypt migration" 'encrypt|decrypt|Crypt|AES|EncryptionLevel|migrateEncryption|isTextEncrypted|wrapDbData|unwrapDbData|encryptSafe|decryptSafe|CTKeyGenerator|AndroidKeyStore|Cipher|KeyStore'
scan "Trim, caps, expiry" 'LIMIT|cleanUp|cleanup|trim|MAX_ROWS|THRESHOLD|belowMemThreshold|EXPIRATION|expires|ttl|TTL|DATA_EXPIRATION|clearAll'
scan "Transactions and cursors" 'beginTransaction|setTransactionSuccessful|endTransaction|Cursor|\.use \{|\.close\(\)|moveToFirst|moveToNext|getColumnIndex'
scan "DB access and threads" 'writableDatabase|readableDatabase|DBAdapter\(|DatabaseHelper\(|loadDBAdapter|@WorkerThread|Looper\.getMainLooper|runOnUiThread'
scan "Device id, guid and identity storage" 'DEVICE_ID_TAG|FALLBACK_ID_TAG|deviceId|deviceID|getDeviceID|cachedGUIDs|CACHED_GUIDS|fallbackId|initDeviceID|forceUpdateDeviceId'
scan "Backup and restore" 'allowBackup|fullBackupContent|dataExtractionRules|backup_rules|data_extraction|noBackupFilesDir|getNoBackupFilesDir|BackupAgent|bmgr|cloud-backup|device-transfer'
scan "Resettable ids (GAID, App Set ID) and hardware ids" 'getAdvertisingIdInfo|AdvertisingIdClient|AppSet|appSetId|googleAdID|GoogleAdID|GUID_PREFIX_GOOGLE_AD_ID|ANDROID_ID|getSerial|getImei|getMacAddress|Settings\.Secure'
scan "Deprecated or risky secure storage" 'EncryptedSharedPreferences|MasterKey|security-crypto|setUserAuthenticationRequired|setInvalidatedByBiometricEnrollment|setIsStrongBoxBacked|GCMParameterSpec|IvParameterSpec|SecureRandom|nextBytes'
scan "Corruption and storage errors (catch types)" 'SQLiteDatabaseCorruptException|SQLiteFullException|SQLiteDatabaseLockedException|SQLiteDiskIOException|catch \((e|ex): ?(Exception|SQLiteException)\)|catch \(Exception|catch \(e: Exception'
scan "Files and caches" 'getFilesDir|filesDir|getCacheDir|cacheDir|getDir\(|FileOutputStream|openFileOutput|openFileInput|FileResourceProvider|FileStore|InAppAssetsStore|FileCleanupStrategy'
scan "Serialization of stored objects" 'toJSONString|toJSON\(|JSONObject\(|JSONArray\(|optInt|optLong|optString|Parcelable|Serializable|CREATOR'
scan "Multi-account naming" 'getInstances|instanceWithConfig|isDefaultInstance|accountId|getDatabaseName|clevertap_'

echo "## Migration consistency checks"
schema_added=$(printf '%s\n' "$added" | grep -E ':[0-9]+: .*(CREATE TABLE|ALTER TABLE|ADD COLUMN|CREATE (UNIQUE )?INDEX|DROP TABLE|DROP INDEX)' | grep -vE '/(test|androidTest)/' || true)
version_added=$(printf '%s\n' "$added" | grep -E ':[0-9]+: .*(DATABASE_VERSION|DB_VERSION) *=' || true)
upgrade_added=$(printf '%s\n' "$added" | grep -E ':[0-9]+: .*(oldVersion *<|oldVersion *==|onUpgrade)' || true)
if [ -n "$schema_added" ] && [ -z "$version_added" ]; then
  echo "WARN: schema statements added but DATABASE_VERSION is not changed in the added lines. Existing databases will not run them (unless they are inside an existing onUpgrade branch for a not-yet-released version)."
fi
if [ -n "$version_added" ] && [ -z "$upgrade_added" ]; then
  echo "WARN: DATABASE_VERSION changed but no new 'oldVersion <' branch or onUpgrade change in the added lines."
fi
if [ -n "$version_added" ]; then
  echo "NOTE: DATABASE_VERSION changed. Run the upgrade matrix (scripts/upgrade_matrix.md) and check onCreate vs onUpgrade give the same schema."
fi
if printf '%s\n' "$removed" | grep -qE '(const val|String|val|var) +[A-Z_]*(KEY|_TAG|PREFS|PREF_)[A-Z_]* *=' ; then
  echo "WARN: a key or tag constant was removed or changed. Check that old stored values are still read (fallback read of the old key)."
  printf '%s\n' "$removed" | grep -E '(const val|String|val|var) +[A-Z_]*(KEY|_TAG|PREFS|PREF_)[A-Z_]* *=' | head -10
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(deleteDatabase|deleteDB)'; then
  echo "WARN: new deleteDatabase/deleteDB call. Is it only for a corrupt file, not for a transient error? (PS-03)"
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(\.commit\(\))' ; then
  echo "NOTE: commit() added. It writes to disk at once; make sure it does not run on the main thread."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(allowBackup *= *\"true\"|allowBackup *= *true)'; then
  echo "WARN: allowBackup=true added. Auto Backup may copy the device id and DB to a new install (checklist section 7)."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(allowBackup *= *"false"|allowBackup *= *false)'; then
  echo "NOTE: allowBackup=false added. On Android 12+ device-to-device transfer may still copy data unless dataExtractionRules has a device-transfer block."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(dataExtractionRules|data_extraction_rules|cloud-backup|device-transfer)'; then
  if ! printf '%s\n' "$added" | grep -qE ':[0-9]+: .*device-transfer' || ! printf '%s\n' "$added" | grep -qE ':[0-9]+: .*cloud-backup'; then
    echo "WARN: backup extraction rules touched but one of cloud-backup / device-transfer is not in the added lines. A missing device-transfer block means everything is transferred."
  fi
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*fullBackupContent' && ! printf '%s\n' "$added" | grep -qE ':[0-9]+: .*dataExtractionRules'; then
  echo "WARN: fullBackupContent changed without dataExtractionRules. apps targeting 31+ read dataExtractionRules on Android 12+, so the other path stays open."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(getAdvertisingIdInfo|AdvertisingIdClient|AppSet)' && printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(putString|writeString|persist|StorageHelper)'; then
  echo "WARN: advertising or app-set id code and a prefs write in the same diff. Check the id is not cached as a stable key (Play services can reset it)."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(EncryptedSharedPreferences|MasterKey|security-crypto)'; then
  echo "WARN: deprecated androidx.security:security-crypto added. Use the Keystore directly (see CryptHandler)."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(setUserAuthenticationRequired|setInvalidatedByBiometricEnrollment)'; then
  echo "WARN: Keystore key now needs user auth or biometric invalidation. The key can vanish and old data become unreadable."
fi
if printf '%s\n' "$added" | grep -qE ':[0-9]+: .*(deleteDatabase|deleteDB)' && ! printf '%s\n' "$added" | grep -qE ':[0-9]+: .*SQLiteDatabaseCorruptException'; then
  echo "WARN: deleteDatabase added and no SQLiteDatabaseCorruptException in the added lines. Delete only for proven corruption."
fi
echo "Done."
echo

echo "## Storage-related files changed"
git diff --name-only "$base...$head" 2>/dev/null \
  | grep -E '/db/|/store/|/cryption/|StorageHelper|CtDatabase|DBAdapter|DBManager|DeviceInfo|LocalDataStore|/inapp/store|FileUtils|FileResourceProvider|AndroidManifest|/res/xml/|usereventlogs|ArpRepo|IJRepo' || echo "None."
echo
echo "Tests touched: $(git diff --name-only "$base...$head" 2>/dev/null | grep -cE '/(test|androidTest)/' || true) file(s)"
