# Upgrade matrix: install an older release with data, upgrade to the PR head, check data and crashes

Use this for any change that touches a table, a column, a pref key, an encrypted value, a file cache or the device id.
Everything here is manual. Nothing in this file was run by the skill author against a PR; the commands are standard `adb` and `sqlite3` calls. Mark what you really ran.

Placeholders (set once in your shell, never write real paths into the repo):
```
PKG=com.clevertap.demo                # sample app id (sample/build.gradle applicationId)
OLD_APK=<path to the old build>.apk   # sample built against the OLD core version
NEW_APK=<path to the PR head build>.apk
WORK=<scratch folder outside the repo>
ACCT=<account id used by the sample>  # for key names like deviceId:$ACCT
```

## A. Build the two APKs
1. Old build: sample app on the previous release. Either
   - check out the release tag or release branch of the old core version in a separate checkout (`git tag -l 'core-v*' | sort -V | tail`; if recent tags are missing, `git fetch origin --tags`, or use the `release/core_<version>` branch), then `./gradlew :sample:assembleLocalDebug`; or
   - use the `remote` flavor and set `clevertap_android_sdk` in `gradle/libs.versions.toml` to the old version (local, uncommitted edit), then `./gradlew :sample:assembleRemoteDebug`.
2. New build: check out the PR head, `./gradlew :sample:assembleLocalDebug`.
3. Both builds must be signed with the same key (debug key is fine) so `adb install -r` keeps data. The new `versionCode` must be higher; if not, use `adb install -r -d`.
4. Keep the encryption level the same in both builds (manifest meta-data `CLEVERTAP_ENCRYPTION_LEVEL`: 0, 1 or 2) unless that is the test.

## B. The procedure for one old version (repeat per row in section C)
```
adb uninstall $PKG                              # start clean
adb install -t $OLD_APK
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
```
Create data in the old app (use the sample screens): push events, set profile properties, log in a user (`onUserLogin`), fetch app inbox messages, show an in-app, enable airplane mode and fire 20+ events so the `events` table has rows, receive a push so `pushNotifications` has a row.

Capture the "before" state (debug build, `run-as` works). Copy the DB with its WAL files:
```
mkdir -p $WORK/before $WORK/after
for f in clevertap clevertap-wal clevertap-shm; do adb exec-out run-as $PKG cat databases/$f > $WORK/before/$f 2>/dev/null; done
adb exec-out run-as $PKG cat shared_prefs/WizRocket.xml > $WORK/before/WizRocket.xml
adb shell run-as $PKG ls shared_prefs databases files > $WORK/before/ls.txt
sqlite3 $WORK/before/clevertap "PRAGMA user_version;"
sqlite3 $WORK/before/clevertap ".schema" > $WORK/before/schema.txt
for t in events profileEvents userProfiles inboxMessages pushNotifications notificationViewed userEventLogs delayedLegacyInApps displayedInApp pushPreviews inbox_pending_deletes inbox_pending_reads; do
  echo -n "$t "; sqlite3 $WORK/before/clevertap "select count(*) from $t;" 2>&1; done > $WORK/before/counts.txt
```
(A table that does not exist in the old schema prints an error: that is expected for new tables. For a non-default account the file is `clevertap_<accountId>`; prefs files are `WizRocket_<namespace>.xml`.)
Also note the device id: `grep "deviceId:$ACCT" $WORK/before/WizRocket.xml`.

Upgrade in place (data is kept):
```
adb shell am force-stop $PKG
adb install -r -t $NEW_APK
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 10
adb logcat -d | grep -E "FATAL EXCEPTION|SQLite|CleverTap" > $WORK/after/log.txt
adb logcat -d -b crash > $WORK/after/crash.txt
```
Capture the "after" state with the same commands into `$WORK/after`, then compare:
```
diff $WORK/before/counts.txt $WORK/after/counts.txt
sqlite3 $WORK/after/clevertap "PRAGMA user_version;"
diff $WORK/before/schema.txt $WORK/after/schema.txt        # expected: only the PR's schema change
grep "deviceId:$ACCT" $WORK/after/WizRocket.xml            # must equal the "before" value
```
Fresh-install comparison (same schema as an upgraded DB): uninstall, install `$NEW_APK`, launch once, pull `clevertap`, and `diff` its `.schema` with the upgraded DB's `.schema`. Differences in column order are fine; differences in columns, defaults or indexes are findings.

Then in the app: open the App Inbox (rows still there? read state kept?), trigger an in-app, check a profile property, go online and check the queued events are sent (logcat shows "Queue sent successfully"), check the `Notification Viewed` queue, kill the process (`adb shell am kill $PKG`) and reopen.

## C. Which versions to walk
Pick the last 5 minor releases before the PR's version, plus one older release if the PR touches an old table. Current line (2026-12): DB version 8 since core 8.6.0.

| # | Old core version | DB `user_version` when it was written | Why this row | Must check after upgrade |
|---|---|---|---|---|
| 1 | 8.6.x (previous minor, latest patch) | 8 | The most common upgrade | `displayedInApp`, `pushPreviews` rows kept; no crash; no schema diff unless the PR changes it |
| 2 | 8.5.x | 7 | Before the restore-in-app tables | `onUpgrade(7, N)` creates `displayedInApp` and `pushPreviews`; inbox rows kept |
| 3 | 8.2.x to 8.4.x | 7 | Inbox v2 era | `source` and `index_state` columns present with defaults; pending delete/read tables exist |
| 4 | 8.1.x or older 8.0.x | 6 | Before Inbox v2 | `onUpgrade(6, N)` adds pending tables and the two `inboxMessages` columns; old inbox rows get `source='V1'`, `index_state='PENDING_INDEXING'` |
| 5 | 7.x (latest 7.x) | 5 or 6 | Encryption-at-rest and delayed in-apps era | `CryptMigrator` runs; encrypted values still readable; delayed legacy in-apps table created |
| 6 | 6.x or 5.x (only if the PR touches `userProfiles`, `userEventLogs`, or the old DB ladder) | 4 or lower | Old ladder (`when (oldVersion)`) | `userProfiles` migrated with `deviceId`; no duplicate-column crash on `inboxMessages` |

(The version-to-DB mapping comes from the code comments and history of `CtDatabase.kt`: v7 = Inbox v2 about 8.2.0, v8 = 8.6.0, and a repo test `DatabaseHelperMigrationTest` that seeds a v6 DB for "SDK 8.1.0 or older". Confirm each row with `git log -S'DATABASE_VERSION = <n>' -- clevertap-core/src/main/java/com/clevertap/android/sdk/db/CtDatabase.kt` before you rely on it.)

For every row also run the variants that apply:

| Variant | How | Expect |
|---|---|---|
| Encryption level 0 -> 0 | default manifest | data readable |
| Encryption level 1 or 2 on the old build, same level on new | set `CLEVERTAP_ENCRYPTION_LEVEL` in both | values readable after upgrade; `encryptionMigrationFailureCount` not growing in `WizRocket.xml` |
| Old build level 0, new build level 2 | change only the new build's meta-data | `CryptMigrator` converts; events and inbox rows still readable; log "Starting migration" |
| Two accounts (default + second via `getInstances` / `instanceWithConfig`, sample flag `ENABLE_MULTI_INSTANCE` in `local.properties`) | seed both in the old build | both DB files (`clevertap`, `clevertap_<accountId>`) upgrade; ids and caps stay per account |
| App not opened for months | seed old data, upgrade, skip a day | no stale-data crash; trimming works (`cleanupStaleEvents` removes events older than 5 days) |
| Upgrade with low disk space | fill storage so the DB cannot grow (for example push a large file to `/sdcard`) | no crash; data not deleted on a "disk full" error |
| Process killed during first launch after upgrade | `adb shell am kill $PKG` right after launch | second launch completes; no half-migrated state |
| Downgrade | `adb install -r -d $OLD_APK` after the upgrade | document the result (expect the older SDK to fail on a newer DB version if the PR bumped it); QUESTION, not a bug by itself |

## D. Backup and restore (device id risk). Not run by the skill author.
Only if the PR touches the device id, a stored guid, or backup rules. The host app must allow backup for this test (the sample sets `allowBackup="false"`; use a test build with `allowBackup="true"`).
```
adb shell bmgr enabled
adb shell bmgr list transports                  # pick the local transport
adb shell bmgr backupnow $PKG
adb shell dumpsys backup | grep -A3 $PKG
adb uninstall $PKG
adb install -t $NEW_APK                          # restore at install may run if auto restore is on
adb shell settings get secure backup_auto_restore
```
If the data came back, compare `deviceId:$ACCT` in `shared_prefs/WizRocket.xml` and the DB row counts with the "before" state. A restored id on a clean install means the old and new install share one CleverTap profile. Also check what happens to encrypted values (the Keystore key is not restored): no crash, no deletion of good plain data.
Restore with an empty Keystore: after the restore, prefs and DB are back but the Keystore key is not (keys are not part of backups; verify, do not assume). Expected: no crash, in-app caches rebuilt from the next server answer, no delete of unrelated data, a clear rule for `deviceId`. Check the log for "Error generating or retrieving key". For a device-to-device test use `adb shell bmgr` with a second device or an emulator image, and check the `device-transfer` rules separately from `cloud-backup`.
Clock-jump test (read-only claim until run): with events queued offline, set the device date forward by more than 5 days (`adb shell settings put global auto_time 0`, then set the date), restart the app, and count rows in `events` before and after (`cleanupStaleEvents` runs at DB load). Restore the date and `auto_time 1` afterwards.
Android 12 and newer use `dataExtractionRules`; Android 11 and older use `fullBackupContent`. Test the one that matches the device.

## E. Record the result
For each row and variant write: old version, build used, steps run, expected, actual, log excerpt. Anything not run goes under "Not verified" in the findings file.
