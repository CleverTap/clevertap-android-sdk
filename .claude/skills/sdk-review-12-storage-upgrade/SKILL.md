---
name: sdk-review-12-storage-upgrade
description: Review a CleverTap Android SDK change for storage, database migration and upgrade safety from older SDK versions: SQLite schema and DATABASE_VERSION/onUpgrade, SharedPreferences keys and StorageHelper, encrypted storage and CryptMigrator, failed decrypt behaviour, InAppStore/ImpressionStore, inbox tables, file caches, device-id storage, multi-account (getInstances) naming, backup and restore (allowBackup, auto-backup copying the device id), uninstall/reinstall, downgrade, process death, unbounded table growth, cursor leaks, SQLite locked/closed errors. Use whenever a PR touches clevertap-core db/, store/, cryption/, StorageHelper, DeviceInfo id code, any persisted key or file, or when the user asks "is it safe to upgrade from 8.x", "does it need a migration", "what happens to old data", or as phase 12 of a full PR review.
---

# Phase 12 - Storage, DB migration and upgrade from older SDK versions

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-12-storage-upgrade <PR# | base..head>`.

The question for every change: **what does a phone that already has older SDK data do when this code runs for the first time?** Real users upgrade from any of the last several releases, and some never open the app for months. A new SDK that cannot read old data, or that deletes it, is a MAJOR bug.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**
Run `scripts/storage_scan.sh <base> <head>` first. It lists added lines that touch schema, keys, encryption, deletes and backup. Hits are hypotheses only.
For any change that touches persisted data, also follow `scripts/upgrade_matrix.md` (device test) or list it under Not verified.

## Method
1. **List every persisted thing the diff creates, changes, renames, reads or deletes.** Tables and columns (`CtDatabase.kt`, `Table`, `Column`), SharedPreferences files and keys (`StorageHelper`, `CTPreference`, `InAppStore`, `ImpressionStore`, `NdCountsStore`, `ArpRepo`, `IJRepo`), files (`FileUtils`, `FileResourceProvider`, geofence `FileUtils`), device-id keys (`DeviceInfo`), encrypted values (`CryptHandler`, `DBEncryptionHandler`).
2. **Write the "old state" for each.** Which SDK versions wrote it? In what format (plain, AES, AES-GCM, old JSON shape)? Use `git log -S'<key or column>'` and the release changelogs to find the first version.
3. **Write the "new state"** and the code that moves old to new. Is there one? Is it run once, in the right place (`onUpgrade`, `CryptMigrator`, a lazy read), and is it safe to run twice?
4. **Upgrade pass.** Walk the upgrade from each of the last 5 minor versions (for example 8.2, 8.3, 8.4, 8.5, 8.6 into 9.0) plus one old one (DB version 4 or earlier if the change touches old tables). Include "app not opened for months", "upgrade then downgrade", "upgrade with a full disk".
5. **Schema pass.** `DATABASE_VERSION` bumped? New branch in `onUpgrade` with `if (oldVersion < N)`? `onCreate` and `onUpgrade` produce the same final schema? `ALTER TABLE ... ADD COLUMN` with a `DEFAULT` for `NOT NULL`? No `DROP` of user data? Index changes? Does the `when (oldVersion)` ladder still make sense (see checklist section 1)?
6. **Failure pass.** For each read: what is returned for "no row", "bad JSON", "cannot decrypt", "too big", "SQLite locked/closed"? Does the caller delete the row or the file on that answer? (`DBEncryptionHandler.unwrapDbData`, `InAppStore.readClientSideInApps`, the `deleteDatabase()` calls in the `catch` blocks of the DAOs). [PS-03, PS-07]
7. **Growth pass.** Every new table, key family or file: what bounds it? What trims it? When? (`cleanupStaleEvents`, `cleanUpExtraEvents`, `PushPreviewDAOImpl.trimToCap`, `FileCleanupStrategy`, `ImpressionStore.clear`).
8. **Thread and transaction pass.** Writes on main? Multi-row writes in one transaction? Cursor closed (`.use {}`)? One `DBAdapter` per account (`DBManager.loadDBAdapter` is `@Synchronized`); no second helper on the same file. [RC-01, SUC-137395]
9. **Backup and identity pass.** Does the change store an id, token, guid or flag that must not be copied by Auto Backup or a device transfer? (`deviceId:<account>`, `fallbackId:<account>`, `cachedGUIDsKey`, push tokens.)
10. **Web best practices pass** (see the last section of `references/checklist.md`): is any new `catch` deleting the DB? Does a version bump come with per-version tests and a fresh-vs-upgraded schema test? Where does each new id, token or marker live, and what do Auto Backup and device transfer do to it? Is a resettable id (GAID, App Set ID) cached as a stable key? Is there a restore test with an empty Keystore? Does a Keystore or `AESGCMCrypt` change keep old data readable and a fresh IV per message?
11. Cross-check with the catalog ids in `references/checklist.md`.

## Severity for this phase
- MAJOR: crash on upgrade or on first launch after upgrade (`SQLiteException`, `NoSuchColumn`, `ClassCastException` on an old pref type); user data lost on upgrade (profile, inbox, events, caps, saved in-apps); schema change with no version bump or no `onUpgrade` branch; destructive migration (`DROP`, `deleteDatabase`) on an ordinary path or on a transient error (any NEW `catch` that deletes the DB for a non-corruption error); a fixed or reused GCM IV; a decrypt/encrypt failure that deletes the only copy of data; "done" flag saved before the migration finished [PS-01, PS-07]; DB or table with no bound that can grow without limit; a stale or copied device id after restore that merges two devices into one profile; crash on downgrade of the host app.
- MEDIUM: version bump with no per-version test or no fresh-vs-upgraded schema test; a new id, token or install marker in the default backup scope; GAID/App Set ID cached as a stable key; key renamed or moved with no fallback read of the old key (settings reset once); old format read with `getString` on an `int` pref; new column without a safe default; missing transaction around a multi-row write; cursor not closed; write on the main thread; trim missing for a new, small table; migration that works for the last release but not for 2-3 releases back; behaviour differs between a fresh install and an upgrade.
- MINOR: key naming, constants repeated, comment drift, a latent path with no current reader, missing log line.
- QUESTION: product choice on what a backup/restore should keep, retention time for a new table, whether a reset on upgrade is acceptable.

## Do not report
- Old, known data limits on DB versions no longer supported (for example `migrateUserProfilesTable` only copies the first row: PRE-EXISTING, see false-positives).
- Anything already answered in PR comments; check them first.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code.
   Read the whole function, the `onCreate`/`onUpgrade` pair, and the callers (`grep -rn`), not just the hunk.
2. **Name the old version and the state.** "A user on 8.3 with N inbox rows ...". A finding without a version and a state is a guess.
3. **Run it when you can.** A JVM/Robolectric test with a hand-made old DB, or the device procedure in `scripts/upgrade_matrix.md`. If you did not run it, write "read only" under Not verified.
4. **Base check.** If the same code exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
5. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
6. **Refutation pass.** Try to break your claim: does a `try/catch` return a safe default, does `onCreate` already contain the column, does the lazy read handle the old format, does the reader fall back to the old key (`StorageHelper.getStringFromPrefs` does not)?
7. **Severity** follows user impact (above). Unsure between two labels: take the lower and say what evidence would raise it.
8. **Be honest about limits.** OEM backup behaviour, real Auto Backup restore, real old APKs, full upgrade matrix: not verified unless you ran them.

## "Not verified" rules
Always list, each with how to check it:
- Versions you did not install and upgrade (name them).
- Backup/restore and device-to-device transfer (`adb shell bmgr`, see matrix).
- Encrypted-storage upgrade for each encryption level (0 none, 1 medium, 2 full).
- Multi-account (`getInstances`, `CleverTapAPI.instanceWithConfig`) upgrade with more than one account.
- Low-space and killed-during-migration cases.
- Hybrid SDK wrappers that carry their own storage.
Each item is one short plain sentence plus the check.

## Output: findings file
Write `phase-12-storage-upgrade.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Exactly this layout,
because the main skill merges it by machine. After the `Ref:` line add a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 12 - Storage, DB migration and upgrade
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read, versions walked>

### [P12-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words, name the old SDK version and the data state
- **Scenario:** user/app action -> internal steps -> visible damage (for example: user on 8.3 updates the app -> `onUpgrade(4, 9)` -> ... -> inbox is empty)
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes (a Robolectric `DatabaseHelperTest` with a hand-made old schema, `StorageHelper` with an old-format pref, `CryptMigratorTest`); fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <versions not installed, backup not run, hybrids ... and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
