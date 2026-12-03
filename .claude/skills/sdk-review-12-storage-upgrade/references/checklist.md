# Phase 12 checklist: storage, DB migration, upgrade

Ids in `[...]` are from `sdk-review-0-regression-catalog` (`PS-`, `RC-`, `AD-`, `JD-`, `JR-`, `JO-`, `AN-`, `CP-` ...) or PR/ticket numbers.
Class names are real classes in `clevertap-core` (path root `clevertap-core/src/main/java/com/clevertap/android/sdk/`).
Facts below were read from the code at `release/core_9.0.0`. Re-read the PR head before you quote them.

## 0. Know the baseline

### Database
- File: `DBAdapter.getDatabaseName(config)` -> `clevertap` for the default instance, `clevertap_<accountId>` for every other account. One `DatabaseHelper` (an `SQLiteOpenHelper`) per `DBAdapter`, one `DBAdapter` per `DBManager` (`loadDBAdapter` is `@Synchronized`).
- `DatabaseHelper.DATABASE_VERSION = 8` (in `db/CtDatabase.kt`). `onCreate` builds all tables; `onUpgrade` is a ladder:
  - `when (oldVersion) { 1 -> ..., 2 -> ..., 3 -> ... }` for the very old steps (drop and re-create tables, `migrateUserProfilesTable`).
  - then `if (oldVersion < 5)` user event logs, `< 6` delayed legacy in-apps, `< 7` inbox pending deletes/reads + `ALTER TABLE inboxMessages ADD COLUMN source / index_state` (Inbox v2, about 8.2.0), `< 8` `displayedInApp` and `pushPreviews` tables (8.6.0).
- There is no `onDowngrade`. `SQLiteOpenHelper` throws `SQLiteException` when the file version is higher than `DATABASE_VERSION`.
- Tables (enum `Table`): `events`, `profileEvents`, `userProfiles`, `inboxMessages`, `pushNotifications`, `uninstallTimestamp`, `notificationViewed`, `userEventLogs`, `delayedLegacyInApps`, `inbox_pending_deletes`, `inbox_pending_reads`, `displayedInApp`, `pushPreviews`.
- Bounds that exist: `EventDAOImpl.DATA_EXPIRATION` = 5 days, applied by `cleanupStaleEvents` for `events`, `profileEvents`, `notificationViewed` when `DBManager.loadDBAdapter` first builds the adapter; `cleanUpPushNotifications` (TTL); `UserEventLogDAOImpl.cleanUpExtraEvents` (threshold 5 x 2304 rows); `PushPreviewDAOImpl.MAX_ROWS = 50` + `expires`; `delayedLegacyInAppDAO().clearAll()` at load; `DatabaseHelper.belowMemThreshold()` size guard on writes. No bound found for `inboxMessages` (server driven, deleted by expiry/TTL logic), `userProfiles` (one row per account and device id).
- Encryption of DB values: `DBEncryptionHandler.wrapDbData` (encrypts only at `EncryptionLevel.FULL_DATA`; on encrypt failure it returns the plain text) and `unwrapDbData` (always tries `decryptSafe`; returns null on failure).
- Many DAOs catch `Exception`/`SQLiteException` on write and call `dbHelper.deleteDatabase()` ("Recreating DB"): `EventDAOImpl` (store, cleanup, remove, migrate), `UserProfileDAOImpl.storeUserProfile`, `PushNotificationDAOImpl`, `UninstallTimestampDAOImpl`, `UserEventLogDAOImpl`. That is a destructive reaction to any error. [PS-03]

### SharedPreferences
- `StorageHelper.getPreferences(context, namespace)` opens file `WizRocket` (`Constants.CLEVERTAP_STORAGE_TAG`) or `WizRocket_<namespace>`. Namespaces in use include ARP (`ArpRepo`, old key `ARP:<account>` and a new namespaced key), IJ (`IJRepo.NAMESPACE_IJ`), triggers (`TriggerManager`), local data store (`LocalDataStore`).
- Keys are often suffixed with the account id: `StorageHelper.storageKeyWithSuffix(accountID, key)` = `key:accountId`. `StorageHelper.getStringFromPrefs` reads only `key:account`: its KDoc describes a fallback to the plain `key` for the default instance, but the code has no such fallback (checked at this branch). The only fallback to a plain key that was found is `DeviceInfo._getDeviceID` for `deviceId`. A new key with a suffix needs its own fallback read, or old default-instance data is not found.
- `StorageHelper.persist` uses `apply()`; `*Immediate` variants use `commit()`.
- Wrappers: `CTPreference` (weak reference to context), `InAppStore`, `ImpressionStore` (`__impressions_<campaignId>` string of longs, removed by `clear(campaignId)`), `NdCountsStore`, `FileStore`, `InAppAssetsStore`.
- In-app prefs keys in `InAppStore`: `PREFS_INAPP_KEY_CS` (client-side list, encrypted by `CryptHandler.encrypt`), `PREFS_INAPP_KEY_SS` (server-side metadata, plain), `INAPP_KEY` (legacy SS list, encrypted), `PREFS_DELAYED_INAPP_KEY_CS`, `PREFS_INACTION_INAPP_META_KEY_SS`.

### Device id and identity
- Keys `deviceId:<accountId>` and `fallbackId:<accountId>` (`DeviceInfo.getDeviceIdStorageKey`, `getFallbackIdStorageKey`); default instance also reads old plain `deviceId` (`_getDeviceID`). Stored in the `WizRocket` prefs file. Guid cache: `cachedGUIDsKey`, `cachedGUIDsLengthKey` (`Constants.CACHED_GUIDS_KEY`).
- `DatabaseHelper.getDeviceIdForAccountIdFromPrefs` reads the same keys during the user-profile migration (old step 1-3).

### Encryption
- `CryptHandler` default algorithm `AES_GCM` (`DEFAULT_ALGORITHM`); old `AES`. `isTextAESEncrypted` / `isTextAESGCMEncrypted` use prefix/suffix markers (`Constants.AES_PREFIX`, `AES_GCM_PREFIX`...). `decryptSafe` returns the input when it is not GCM-wrapped.
- `CryptMigrator.migrateEncryption` runs at init. It compares stored level (`CryptRepository`) with config level, a failure count (`encryptionMigrationFailureCount`, -1 = first upgrade to v2), and `ssInAppMigrated`. On success it stores the new level; on failure it keeps the failure count and retries next start. `migrateCachedGuidsKeyPref` (via `convertCachedGuidsToPlainText`) drops keys it cannot decrypt ("dropped forever").

### Backup
- The core library manifest declares no `android:allowBackup`, `fullBackupContent` or `dataExtractionRules`, and the SDK ships no backup rules (searched core `AndroidManifest.xml` and `res/xml`: only `clevertap_notification_file_paths.xml`). The host app decides. With the default `allowBackup="true"`, Auto Backup copies `shared_prefs/WizRocket*.xml` and `databases/clevertap*`. The SDK does not use `noBackupFilesDir`. The sample app sets `allowBackup="false"`; `instantapp` sets `true`.

### Files
- Core: `utils/FileUtils` (`context.filesDir`), push image dir `Constants.PUSH_DIRECTORY_NAME` (`context.getDir`), in-app files via `FileResourceProvider` (+ `FileStore`/`InAppAssetsStore` prefs for URL -> file). Geofence: `geofence/FileUtils` (`filesDir`), `GeofenceStorageHelper` (prefs).

## 1. Schema change and migration
- New table, column, index or constraint with no `DATABASE_VERSION` bump. `storage_scan.sh` warns when the diff has schema statements and no version change. Existing devices never run `onCreate` again. [PS-09, SDK-5955]
- Version bumped but no `if (oldVersion < N)` branch, or the branch only in `onCreate`.
- `onCreate` and the upgrade path give different schemas (a column added to `CREATE_...` but not to an `ALTER`). Compare by creating the DB fresh and by upgrading from each old version, then diff `.schema`.
- `ALTER TABLE ADD COLUMN ... NOT NULL` without `DEFAULT` fails in SQLite. Existing code uses `DEFAULT 'V1'` / `DEFAULT 'PENDING_INDEXING'`; follow it.
- SQLite limits: `ADD COLUMN` cannot add `PRIMARY KEY`/`UNIQUE`; `DROP COLUMN` needs SQLite 3.35 and `RENAME COLUMN` needs 3.25 (look up the bundled SQLite version per API level before use; do not assume). minSdk 23 ships SQLite 3.8.x. Check the statement parses on the oldest supported API. [PS-09, `PushPreviewDAOImpl.trimToCap` comment: parses on 3.8.10.2]
- The ladder trap (real, read from code, not run): for `oldVersion == 1`, the `when` branch re-creates `inboxMessages` with the current `CREATE_INBOX_MESSAGES_TABLE`, which already has `source` and `index_state`; then `if (oldVersion < 7)` runs `ALTER TABLE ... ADD COLUMN source` and fails with a duplicate column. Same shape for any new column added to a `CREATE_...` that an old `when` branch re-uses. Rule: a `CREATE_` used in an old branch must be frozen to the schema of that version, or the new `ALTER` must be guarded. Report as MEDIUM/PRE-EXISTING unless the PR adds a similar case.
- `onUpgrade` runs inside a transaction opened by `SQLiteOpenHelper`; an exception rolls back and the app crashes at first DB access. Wrap risky data copies and make them safe to retry.
- Data copy during upgrade that reads a column with `getColumnIndexOrThrow` for a column the old schema lacks. `migrateUserProfilesTable` only migrates the first row (`moveToFirst`, not a loop): known, pre-existing, for DB v1-3 only.
- `DROP TABLE`/`DELETE FROM` of user data in `onUpgrade`: only for caches. `userProfiles`, `inboxMessages`, `userEventLogs`, pending inbox actions must be migrated, not recreated. [JR-5, SDK-6097]
- Index change: `CREATE INDEX IF NOT EXISTS`; `CREATE UNIQUE INDEX` on existing data fails if duplicates exist (`INBOX_MESSAGES_COMP_ID_USERID_INDEX`).
- Downgrade: no `onDowngrade`. A host app rollback to an older SDK with a newer DB file crashes the older SDK. Say so as a QUESTION if the PR bumps the version; adding `onDowngrade` is the fix only if product wants it.
- Interrupted upgrade (process killed, disk full): SQLite transaction protects the DB, but prefs-based "done" flags do not. [PS-01, 1106 #3]

## 2. Preference keys and formats
- Key renamed or moved to another file/namespace with no fallback read of the old key. Pattern to copy: `ArpRepo.getARP` (new namespace first; if empty, `migrateARPToNewNameSpace` from the old one) and `DeviceInfo._getDeviceID` (suffixed key, then plain key for the default instance). `StorageHelper.getStringFromPrefs` does not do this, despite its KDoc.
- Same key, different type or shape: `getString` on a key that older SDKs wrote as `int`/`long` throws `ClassCastException`. `StorageHelper` getters use `prefs.getString(key, default)` directly. Example of a shape migration: `InAppStore.migrateEvaluatedServerSideInAppIds`, `migrateInAppHeaderPrefsForEventType`.
- Reading a key written by any of the last 5 minor versions: find the first version that wrote the key with `git log -S'"keyname"' --oneline -- clevertap-core` and read the value format at that commit (`git show <sha>:path`).
- Default value that changes behaviour when the key is missing (a new boolean default `true` turns a feature on for every upgraded user). Compare fresh install and upgrade.
- Unbounded key families: `__impressions_<campaignId>`, `ARP:*`, per-account keys, `inapp` evaluated ids. Is there a cleanup when the campaign or account is gone? Large JSON blobs in one string rewritten on every event are a cost too (phase 3).
- Writes: `apply()` vs `commit()`. A flag that must survive an immediate process kill needs `commit()` (`*Immediate`). A flag set before the work it describes is a bug. [PS-01]
- Multi-process: prefs are not safe across processes in `MODE_PRIVATE` without care. The SDK checks `Utils.isMainProcess` for workers; a new writer in a `:remote` process must not share keys.
- Direct Boot: reading credential-protected prefs before unlock. [AN-02, SDK-5947]

## 3. Encryption and failed decrypt
- A read that returns null/empty on "cannot decrypt", and a caller that then deletes or overwrites the stored value. [PS-03, 1124 #4]
  - `InAppStore.readClientSideInApps` catches the failure and returns an empty list, caches it, and keeps the stored text. Safe until the next `storeClientSideInApps`.
  - `DBEncryptionHandler.unwrapDbData` returns null; every DAO caller must treat null as "unreadable", not as "empty". Check new callers.
- A write that deletes the old value when encryption fails. `InAppStore.storeClientSideInApps` removes `PREFS_INAPP_KEY_CS` when `cryptHandler.encrypt` returns null (lines about 119 and 128 on this branch; PR #1140 reviewed them). Trade-off: the in-memory cache still serves this session, but after a restart the list is empty until the next server response. Ask: is the failure permanent (key lost) or transient? Compare `storeServerSideInAppsMetaData` (no encryption at all).
- `DBEncryptionHandler.wrapDbData` stores plain text when encryption fails; `isInCorrectEncryptionFormat` later flags it, and `CryptMigrator.migrateEventsData` re-wraps. A change must keep that self-heal.
- Algorithm change (AES -> AES-GCM): both markers must stay readable for at least as many versions as the oldest supported upgrade. `decryptSafe` returns old-format text unchanged; `decrypt` does not check markers. Do not remove `AESCrypt` while old data can exist. [SC-03, #926, SDK-4185]
- Key loss: the AES key lives in Android Keystore (`CTKeyGenerator.fromAndroidKeystore`, `generateOrGetKey` returns null on error). Keystore keys are not part of Auto Backup or a device transfer, so after a restore the encrypted prefs/DB values cannot be decrypted (and a Keystore reset or a failed key read gives the same result). The reaction must be "drop cache and refetch", not a crash and not a delete of unrelated data. [PS-07, SDK-3510, SDK-5161]
- Migration flags: `cryptRepository.updateEncryptionLevel` only on success; `updateIsSSInAppDataMigrated(migrationSuccess)`; failure count kept. A new migration step must follow the same rule: flag after work, retry safe, partial progress not lost. [PS-01, PS-07]
- OOM on large values: encrypt + Base64 is 3-4x the size; the whole in-app queue as one string was a real OOM. [PS-08, SDK-6258, SDK-6121]
- Test each level: 0 (none), 1 (medium: PII keys only), 2 (full). Upgrade from level 0 to 2 and back.

## 4. Growth and trimming
- New table or key family: name the bound (row cap, TTL, per-account cap, size cap) and when it runs (at load, on write, on a schedule). Examples to copy: `PushPreviewDAOImpl` (`MAX_ROWS` + expiry), `UserEventLogDAOImpl.cleanUpExtraEvents`, `EventDAOImpl.cleanupStaleEvents`.
- Trim runs only at DB load (`DBManager.loadDBAdapter`): a long-running process never trims until restart. Is that acceptable for the new table?
- `belowMemThreshold()` is the only global size guard: it compares the DB size with `max(usableSpace, 24 MB)`. A new writer must call it, and must treat `DB_OUT_OF_MEMORY_ERROR` as "dropped", not as success.
- Offline queue (`events`, `profileEvents`, `notificationViewed`): 5-day expiry; no row cap. A change that keeps rows longer or stops cleanup grows the DB.
- File caches: every download path needs a cleanup path (`FileCleanupStrategy*`, `FileStore.clearFileUrl`, `InAppAssetsStore.clearAssetUrl`, push image dir). Files for removed campaigns must go. [JO-7, RC-03]

## 5. Threads, transactions, cursors, locks
- DB or prefs work on the main thread: `@WorkerThread` on DAO methods; callers from `onActivityResumed`, receivers, UI code. [AN-03, #679, #669]
- Multi-row write without a transaction (many `insert` in a loop). Pattern to copy: `InboxMessageDAOImpl.upsertMessages` and `DisplayedInAppDAOImpl.save` (`beginTransaction`, `setTransactionSuccessful`, `endTransaction` in `finally`). `UserEventLogDAOImpl` and `DelayedLegacyInAppDAO` also use transactions.
- Update-then-insert instead of `UPSERT`/`ON CONFLICT DO UPDATE` (UPSERT needs SQLite 3.24, API 30+). [PS-09, SDK-5955]
- Cursor not closed: use `.use { }` (as in `PushPreviewDAOImpl.find`, `DisplayedInAppDAOImpl.fetch`); `rawQuery` results also. `getColumnIndexOrThrow` inside a loop is fine; `getColumnIndex` returning -1 is not.
- "SQLiteDatabaseLockedException", "database is locked", "attempt to re-open an already-closed object": a second `DatabaseHelper` for the same file, `close()` called on a shared helper, or `deleteDatabase()` while another thread reads. `deleteDatabase()` closes the helper and deletes the file; other DAOs keep using the same helper object. [RC-01, SUC-137395, #1113, SDK-6254]
- A new `DBAdapter(...)` outside `DBManager.loadDBAdapter` (second connection). Instances must come from `CleverTapInstanceStore.getOrCreate`.
- Long transaction on the serial queue: blocks events. [RC-16]
- Catch-all `catch (e: Exception) { dbHelper.deleteDatabase() }` in a new DAO method. One transient lock error then deletes the whole DB, including profile, inbox and caps. Prefer returning an error and keeping the data; delete only for a corrupt file. [PS-03]
- Return values: `-1` (`DB_UPDATE_ERROR`) and `-2` (`DB_OUT_OF_MEMORY_ERROR`) must be handled by callers.

## 6. Device id, identity, multi-account
- Any change to `deviceId:<account>`, `fallbackId:<account>`, `cachedGUIDsKey`, or to `initDeviceID` order. Order today: stored id, then (default instance) plain `deviceId`, then fallback/custom id logic. A change that reads a different key first can create a new id for every upgraded user, which means a new profile and a new "App Launched" install. [SDK-6254, #666, JD-7, SDK-3899]
- Per-account naming: DB `clevertap_<accountId>`, prefs keys `:<accountId>`. A new key without the suffix is shared by all accounts (cross-account leak). The default instance is the only one allowed the plain-key fallback. `CleverTapAPI.getInstances` / `instanceWithConfig` with two accounts: do an upgrade test with both. [AD-06, #552]
- `onUserLogin` and profile switch must clear or re-key every per-user store the PR adds (inbox rows have `messageUser`; user logs have `deviceID`). [AD-06, SDK-6162]
- Uninstall and reinstall: no SDK data survives (unless backup restores it). `uninstallTimestamp` table is app data, wiped with the app. Check that a "first install" check does not rely on a key that backup can restore.

## 7. Backup, restore, device transfer
- With `allowBackup="true"` and no rules, Auto Backup copies the DB and `WizRocket*.xml` to the new install or new phone. The restored `deviceId:<account>` then equals the old phone's id: two phones (or an old and a new install) act as one CleverTap user; stale `cachedGUIDsKey`, caps, in-app lists and push token fields come back too. Push tokens are re-registered on start (`PushProviders`), but the id is not. This is the "auto-backup copies the device id" risk. Status: needs a real restore test; report as QUESTION or MEDIUM with the scenario unless you ran it.
- Fix directions (not for this phase to choose): ship `res/xml` backup rules in the SDK that exclude `WizRocket*` prefs and `clevertap*` DBs (host merges manifest attributes only if it opts in), or store the id in `noBackupFilesDir`, or detect a restore (`Settings`/install time changed) and regenerate. Any of these changes the id of existing users once: say so.
- Encrypted values restored without their Keystore key (section 3): plain keys such as `deviceId:<account>` come back, encrypted values do not. The mix (old id + empty caches) must not crash and must not delete good data.
- `dataExtractionRules` (Android 12+) and `fullBackupContent` (<= 11) are separate: a change that only edits one leaves the other path open.
- `android:allowBackup` is a host decision; the review can only warn and document.

## 8. Process death and restore
- State kept only in memory (flags, queues, `lateinit`) that the UI expects after a process restart. The displayed in-app is stored in `displayedInApp` for this reason (SDK-6301); a new "must survive kill" feature needs a store and a restore path that equals the normal path. [LC-01, LC-10, 1124 #1-#3]
- Intent extras for big data (TransactionTooLarge): store an id, not the payload. [LC-02, #1120, SDK-6299]
- Restored object with `CREATOR` stripped in release builds. [CR-04, #421]
- Rows written for a "pending" action (`inbox_pending_deletes`, `inbox_pending_reads`) must have an expiry and a cleaner (`removeExpiredAwaitingConfirm`, `removeExpiredPendingReads`), or they grow.

## 9. Serialization round trip
- JSON written by `toJSONString()` and read by a JSON constructor: every field written is read and the other way round. [PS-06, 1138 #7]
- Number types: ids that were `Int` and are `Long` now; `optInt` on a value stored as `Long`. [CR-03, SDK-4246, SDK-3328]
- Old JSON shape stored in the profile cache ($set wrappers, `$D_` date prefix): see `migrateDataString`. [JD-6, SDK-3806]
- TTL units: seconds vs ms; negative TTL; `expires` columns are seconds in inbox tables and ms in event tables. Mixing them keeps rows forever or deletes at once. [JO-12, SDK-1773]

## 10. Tests to ask for
- `DatabaseHelperMigrationTest` (Robolectric; exists in `clevertap-core/src/test/.../db/`, it seeds a v6 DB for an SDK 8.1.0 user: extend it). Create a DB at version N with the exact old schema (copy `CREATE_...` text from the old tag), insert rows, open with the new helper, assert rows, columns and defaults. One test per old version, including 4 and 7.
- A test that `onCreate` and "upgrade from 4" give the same `sqlite_master`.
- `StorageHelper` test with a pref written in the old key/shape; assert the new code reads it and the old value is kept or moved once.
- `CryptMigratorTest`: failure keeps the flag unset and the data readable; second run completes.
- `InAppStoreTest`: failed `encrypt` / failed `decrypt` do not lose the other lists.
- DAO test: a thrown `SQLiteException` does not delete the DB (if the PR changes that).
- Instrumentation: `LeakedDbInstanceRaceInstrumentationTest` pattern for single helper per file.

## Added from web best practices (2026-12-02)
Each item: what to check, how, severity, source, SDK evidence. Evidence was read in the code at `release/core_9.0.0`. Nothing here was run on a device. "Check whether" means not confirmed. Apply to NEW code; existing behaviour is PRE-EXISTING (never above MEDIUM).

### `deleteDatabase()` only for real corruption
- What: never delete the database for "locked", "full", "closed" or "unknown" errors. Only for proven corruption (`SQLiteDatabaseCorruptException`), after a backup attempt if possible.
- How: `grep -rn "deleteDatabase" clevertap-core/src/main`. Today there are 12 call sites in DAO catch blocks: `EventDAOImpl.kt` lines 46, 169, 181, 192, 261, `UserProfileDAOImpl.kt:46`, `PushNotificationDAOImpl.kt` lines 45, 109, 123, `UninstallTimestampDAOImpl.kt:35`, `UserEventLogDAOImpl.kt:54`, plus `DBAdapter.kt:359`. Several catch `Exception`, not only `SQLiteException`. `grep -rn "SQLiteDatabaseCorruptException" clevertap-core/src/main` finds nothing: no catch tests for corruption. Note `cleanupStaleEvents` runs at DB load: any exception there deletes the whole DB (profile, inbox, caps).
- Severity: MAJOR for any NEW `catch` that deletes (also a widened catch). PRE-EXISTING MEDIUM for the ones above. Fix: `catch (e: SQLiteDatabaseCorruptException)` for the delete; return an error code for every other exception.
- Source: https://developer.android.com/training/data-storage/room/migrating-db-versions (a destructive fallback deletes all user data).
- Test: a DAO test where `writableDatabase` throws `SQLiteDatabaseLockedException`: the DB file must still exist.

### Version bump gate: per-version tests and "fresh equals upgraded"
- What: a PR that raises `DATABASE_VERSION` must add (a) one test per old version it touches, from a hand-made old DB, and (b) one test that compares `sqlite_master` of a fresh DB and of an upgraded DB. Without them MEDIUM. With a destructive step MAJOR.
- How: `DATABASE_VERSION = 8` in `db/CtDatabase.kt`. `DatabaseHelperMigrationTest` exists in `clevertap-core/src/test/.../db/` and seeds a v6 DB. Check whether it covers every version and whether a fresh-vs-upgraded comparison exists (not confirmed). Check whether the repo keeps frozen `CREATE` text per released version (no schema JSON found; not confirmed). Room docs say: use full SQL text in migrations, not constants that change later (matches the ladder trap in section 1).
- Source: https://developer.android.com/training/data-storage/room/migrating-db-versions (export schema per version; test one step and all steps; compare with a fresh DB). Applies to raw SQLite by practice.

### `onDowngrade` platform fact
- Android docs show `onDowngrade` calling `onUpgrade` only for caches. For user data the choice must be conscious. Keep the existing QUESTION in section 1 and add this fact. No `onDowngrade` exists in `clevertap-core` (checked).
- Source: https://developer.android.com/training/data-storage/sqlite (MINOR/QUESTION).

### Auto Backup and device transfer: new ids, tokens and markers
- What: a new persisted id, token, install flag or "first run" marker must be written to a place excluded from backup (`getNoBackupFilesDir()`) or be re-validated at start. Name the restore result: same id on two phones, stale push token, a flag that says "already installed".
- How: `storage_scan.sh` lists `allowBackup`, `dataExtractionRules`, `fullBackupContent`, `noBackupFilesDir` in the diff. Confirmed today: core `AndroidManifest.xml` has none of them, and `res/xml` has only `clevertap_notification_file_paths.xml`; `sample` sets `allowBackup="false"`, `instantapp` sets `true`. So with the host default, `shared_prefs/WizRocket*.xml` and `databases/clevertap*` are in the default backup scope (Auto Backup also covers `getFilesDir`; it excludes `getCacheDir`, `getCodeCacheDir`, `getNoBackupFilesDir`; limit 25 MB; restore happens at install, before first launch).
- Rules to apply when a PR ships or changes backup rules: `dataExtractionRules` (target 31+) has separate `cloud-backup` and `device-transfer` blocks and a missing `device-transfer` means "everything is transferred"; `fullBackupContent` is for Android 11 and below, a separate file; `<exclude>` wins over `<include>`; a bare `<include>` turns the default include-all off; no wildcards. `allowBackup="false"` may not stop device-to-device transfer on Android 12+. Exclude device-specific and server-issued ids (device id, FCM token).
- A library can ship `res/xml` rules, but the host must reference them (manifest merge does not add them for the host). Say so in the finding; the host owns the manifest.
- Severity: MEDIUM when new code stores an id or marker in the default scope. QUESTION when the PR only reads. Existing `deviceId:<account>` in `WizRocket.xml` is PRE-EXISTING.
- Source: https://developer.android.com/identity/data/autobackup ; https://developer.android.com/privacy-and-security/risks/backup-best-practices .
- Test: `scripts/upgrade_matrix.md` section D (`bmgr`).

### Ids that Play services can reset are not stable keys
- What: do not cache GAID or App Set ID as if it were stable, and never use it as the only key of a profile. If the device id changes by design (clear data, reinstall, ad id reset), define what happens to the old profile. Prefer an app-scoped random `UUID` in internal storage (as the SDK does).
- How: `grep -n "getAdvertisingIdInfo\|googleAdID\|GUID_PREFIX_GOOGLE_AD_ID" clevertap-core/src/main` and read `DeviceInfo.fetchGoogleAdID` / `generateDeviceID`. Confirmed: a GAID-based id is built once (`__g<adId>`) and stored; limited tracking or an all-zero id falls back to a random UUID. The risk is only in new code that re-reads GAID later, or stores it in a new pref (`storage_scan.sh` flags `getAdvertisingIdInfo` and `AdvertisingIdClient` in added lines).
- Severity: MEDIUM. Source: https://developer.android.com/identity/app-set-id ; https://developer.android.com/identity/user-data-ids .

### Restore test with an empty Keystore
- What: prefs and DB come back, the Keystore key does not. Expected: no crash, caches rebuilt, no delete of unrelated data, `deviceId` rule decided.
- How: follow `scripts/upgrade_matrix.md` section D, then check the log for `generateOrGetKey` failure. Code facts: `CTKeyGenerator.generateOrGetKey` returns null on any exception; Keystore keys are not part of backups (platform behaviour, mark "verify with a restore test"); `CryptHandler.decryptSafe` returns its input unchanged when it is not GCM-wrapped, so plain values pass through.
- Severity: MEDIUM when a new reader crashes or deletes on a null decrypt. Source: autobackup page above; https://developer.android.com/training/articles/keystore (not opened here).

### Keystore key properties
- A change to `CTKeyGenerator` must not add `setUserAuthenticationRequired` or biometric-invalidation flags (the key would vanish on a screen-lock change and every decrypt would fail), and must not change the alias (`ENCRYPTION_KEY` in `cryption/CryptRepository.kt`) or the algorithm without a read-both migration. Today: AES, GCM, no padding, no user auth, no StrongBox flag (good). StrongBox is optional: do not demand it.
- Severity: MINOR/QUESTION; MAJOR if the change makes old data unreadable with no fallback.

### GCM IV and AEAD hygiene
- What: each message needs a fresh random 12-byte IV, stored with the cipher text.
- How: read `cryption/AESGCMCrypt.kt`. Confirmed: encryption takes `cipher.iv` generated by the Keystore cipher (comment says 12-byte) and writes `AES_GCM_PREFIX + base64(iv) + ":" + base64(cipher) + AES_GCM_SUFFIX`; decryption parses the IV from the text. A PR that sets its own `GCMParameterSpec` for encryption, or a fixed IV, is MAJOR (IV reuse breaks GCM). Reading the file is enough to confirm; no run needed.
- Source: https://devguide.owasp.org/03-requirements/06-mas (MASVS-CRYPTO).

### No new `EncryptedSharedPreferences` or `MasterKey`
- What: reject new use of `androidx.security:security-crypto` (deprecated). New secure storage should use the Keystore directly (as `CryptHandler`), or DataStore plus Tink only after a size and dependency review (phase 8).
- How: `grep -rn "security-crypto\|EncryptedSharedPreferences\|MasterKey" --include='*.kt' --include='*.java' --include='*.gradle' --include='*.kts' --include='*.toml' .` finds nothing in this checkout. `storage_scan.sh` flags it in added lines.
- Severity: MINOR. Re-check the deprecation status on the reference page before reporting (taken from the Android reference and blogs via search).
- Source: https://developer.android.com/reference/androidx/security/crypto/EncryptedSharedPreferences ; https://blog.includesecurity.com/2026/08/encryptedsharedpreferences-is-dead-heres-what-you-should-use-instead/ (blog).

### Low disk
- The size guard `DatabaseHelper.belowMemThreshold` compares the DB file with `max(usableSpace, 24 MB)`, not "room for this row plus journal". A new bulk writer must treat `SQLiteFullException` as "dropped, keep the DB", not recreate it, and must treat `DB_OUT_OF_MEMORY_ERROR` as not sent. PRE-EXISTING for old writers. Severity MINOR.

### SQLite helper basics
- Open `getWritableDatabase` off the main thread and keep one connection per file (see section 5). Bump the version on every schema change. The Android docs themselves recommend Room over raw SQLite: do not ask a review to migrate to Room.
- Source: https://developer.android.com/training/data-storage/sqlite .

### Units and parcels that outlive the process (catalog KM-14, KM-17)
- Expiry and ttl values are persisted as seconds (`wzrk_ttl`); a new fallback or conversion in milliseconds is a stored-data bug (see JO-12). Parcel write code that throws for a missing optional field (`CTInboxMessageContent.writeToParcel`) also breaks process-death restore: test the round trip with the field absent.
