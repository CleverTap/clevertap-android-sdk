# Phase 12 false positives and over-claims

Check these before reporting. Read the real file again; this list is a prompt to be careful, not an excuse to skip.
The shared list in `sdk-pr-review` also applies.

## Not a bug (do not report)
- "Race creating `DBAdapter`": `DBManager.loadDBAdapter` is `@Synchronized` and `DBAdapter` builds one `DatabaseHelper`. A duplicate DB handle needs two `CleverTapAPI` instances (RC-01), not two threads in `DBManager`.
- "No `onDowngrade`, so downgrade crashes": true for every SDK version so far and a host-app rollback case. Report only if the PR bumps `DATABASE_VERSION`, and as a QUESTION. Not a regression.
- "`DATABASE_VERSION` not bumped" when the diff only adds a DAO method, a query or an index-free read. Only schema statements need a bump.
- "New table is created only in `onCreate`" when the diff also adds the `if (oldVersion < N)` branch further down. Read the whole `onUpgrade`.
- "`when (oldVersion)` has no branch for 4": version 4 needed no change in that block; later `if (oldVersion < 5)` steps run for it.
- "Old `userProfiles` migration copies only one row": the `moveToFirst` in `migrateUserProfilesTable` is old (DB v1-3 era, one profile per file). PRE-EXISTING and out of support.
- "`wrapDbData` stores plain text on encrypt failure": deliberate fallback; `isInCorrectEncryptionFormat` and `CryptMigrator.migrateEventsData` repair it later.
- "`decryptSafe` returns the cipher text as is": it returns input that is not AES-GCM wrapped (plain or old AES). Old AES values go through `CryptMigrator`.
- "`StorageHelper` uses `apply()`, data can be lost on kill": true for any key where loss only means a refetch. Report only a flag that must be durable (use the `*Immediate` variant) or a "done" flag written before the work.
- "Prefs key without account suffix": some keys are global on purpose (for example the plain `deviceId` fallback read for the default instance). Read `DeviceInfo._getDeviceID` for the one real fallback to a plain key (`StorageHelper.getStringFromPrefs` reads only the suffixed key).
- "`InAppStore.readClientSideInApps` swallows the exception": it returns an empty list and does not delete the stored text. The delete happens only in `storeClientSideInApps` (encrypt failure branch) and in the explicit remove paths.
- "Trim runs only at DB load": by design (`DBManager.loadDBAdapter`). Report only for a new table that can grow a lot inside one process lifetime.
- "`AUTOINCREMENT` ids reset": `events` use `INTEGER PRIMARY KEY AUTOINCREMENT`; ids never repeat, but each event id is local only.
- Debug-only or sample-app storage (`sample/`, `allowBackup="false"` there): not shipped to integrators.

## Pre-existing (label PRE-EXISTING, never above MEDIUM)
- DAO `catch` blocks that call `dbHelper.deleteDatabase()` after any exception (`EventDAOImpl`, `UserProfileDAOImpl`, `PushNotificationDAOImpl`, `UninstallTimestampDAOImpl`, `UserEventLogDAOImpl`). Report only if the PR adds a new one, or widens an existing catch. [PS-03]
- Ladder trap: `onUpgrade` from DB version 1 re-creates `inboxMessages` with the current columns and then `ALTER ... ADD COLUMN` runs again (duplicate column). Read from code, never run; only affects DB v1 (very old SDKs).
- No backup rules shipped by the SDK; the host decides `allowBackup`.
- No row cap on `inboxMessages` and the offline event tables (time based only).

## Narrow before reporting
- "Data lost on upgrade": say which table, which version, and show the code path with a real old schema. Without a run, mark it "read only".
- "Crash on upgrade": check the exception type and whether a `try/catch` in the DAO returns an error code. The `SQLiteOpenHelper` calls `onUpgrade` outside those catches, so a failure there does crash.
- "Auto Backup copies the device id": true when the host allows backup and has no rules; whether the id actually collides depends on the restore case (same device after reinstall vs a second device). Needs the `bmgr` test in `scripts/upgrade_matrix.md`.
- "Encryption failure deletes data": show that the delete runs on a failure that can be transient or permanent, and what the user sees next. In-memory caches may hide it for the session.
- Hybrid wrappers (Flutter, RN, Cordova) keep extra state: not visible in the core diff; Not verified.

## Process lessons
- A claim like "prefs persist so process kill needs no handling" or "close the DB in finally" is a hypothesis. Read the code and the helper's life cycle (`SQLiteOpenHelper` caches the connection; closing it under another thread breaks that thread).
- Re-read the PR head after the author pushes.
- A migration that works for the previous release only is not enough: test 2 to 5 releases back.

## Phase 12 specifics (added 2026-12-02, checked in code at `release/core_9.0.0`)
- "12 `deleteDatabase()` calls in DAO catch blocks": real and PRE-EXISTING (`EventDAOImpl`, `UserProfileDAOImpl`, `PushNotificationDAOImpl`, `UninstallTimestampDAOImpl`, `UserEventLogDAOImpl`, `DBAdapter`). MAJOR only for a NEW catch or a widened one. Do not re-file the old ones.
- "`cleanupStaleEvents` can delete the queue after a clock jump": true by reading (`clock.currentTimeMillis() - 5 days`, run at DB load), but only rows older than 5 days by the new clock go. Say "check whether"; do not claim the whole queue is lost without a device-date test.
- "No backup rules in the SDK": PRE-EXISTING; the host owns `allowBackup`. A library `res/xml` rule only works if the host references it.
- "Keystore key lost after restore": platform behaviour, not an SDK bug. Report only a reader that crashes or deletes on a null decrypt (`generateOrGetKey` returns null by design).
- "GCM IV may be reused": no. `AESGCMCrypt` takes the IV that the Keystore cipher generates for each encryption and stores it with the cipher text. Report only a PR that sets its own IV.
- "Uses deprecated `EncryptedSharedPreferences`": the SDK does not (no `security-crypto` in the checkout). Own `CryptHandler` with Keystore is the recommended direction.
- "GAID cached as device id": the `__g<adId>` id is generated once and stored; zero or limited ids fall back to a random UUID (`DeviceInfo.fetchGoogleAdID`). Only a new read of GAID, or a new key built from it, is in scope.
- "`DATABASE_VERSION = 8` has no schema JSON per version": the repo is raw SQLite, not Room. Frozen `CREATE` text and `DatabaseHelperMigrationTest` are the equivalent; do not ask for Room.
- "No `SQLiteDatabaseCorruptException` handling": true and PRE-EXISTING (see the first item).
