# False positives for Phase 8 (size and dependencies)

Check these before reporting. Each item was refuted, narrowed or is a known trap in this repo. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a re-check of the SDK source.

## Do not report (size and dependencies)
- Size noise under 2 KB, or AAR differences from a different AGP/Gradle toolchain. Compare with the same toolchain.
- "AAR is bigger" stated as app-size impact. The library AAR is not shrunk (`minifyEnabled false`); say "pre-R8". Post-R8 impact is Not measured.
- `compileOnly` for Glide, Media3/ExoPlayer, Firebase, `androidx.core`, viewpager, material, fragment, play-review. These are deliberate optional integrations (core `build.gradle`), not "undeclared dependencies" (2026-12-02). The cost moves to integrators: that is a docs point, not a bug.
- Existing broad keeps in `consumer-rules.pro`: core keeps `FirebaseMessagingService`, `ExoPlayer`, `HlsMediaSource`, `PlayerView`, `AdvertisingIdClient`, `GooglePlayServicesUtil`, `ReviewManagerFactory` with `{*;}`; hms keeps `com.huawei.**` and `com.hianalytics.android.**` (2026-12-02). PRE-EXISTING: report only a NEW or WIDENED rule.
- `-keepattributes` in consumer rules: it is not on Google's list of disallowed global options. Do not flag it.
- Single-class keep with a comment naming the reason (for example the `RoomDatabase` constructor rule, SDK-6284): normal.
- Unprefixed resource names that already exist (`inapp_*`, `inbox_*`, `tab_*`, most push-template layouts): PRE-EXISTING. Do not ask to rename; integrators may override public names. Only NEW names need `ct_`/`pt_`.
- Existing manifest entries: core `POST_NOTIFICATIONS` and one exported receiver, push templates `POST_PROMOTED_NOTIFICATIONS`, geofence location/boot/wake-lock permissions. Report only new ones.
- Growth that is fully the documented feature of the PR and below the feature thresholds. dex method refs include external references: use them as a delta only.
- A `minCompileSdk`/Kotlin-level value that matches what the 9.0.0 changelog already says.
- "Public signature leaks a `compileOnly` type" for internal handle interfaces (`InboxVideoPlayerHandle`, `InAppVideoPlayerHandle`) that integrators do not call. Check that the class is public API first (2026-12-02: not confirmed for any class).

## Refuted before
- "Break in push-templates / missing Signed Call versions": same on released 8.6.0 or already baselined. Not a regression.
- "`getCoreState()` became final / `Var(CTVariables)` removed": documented in `docs/KotlinMigrationPublicSurface.md` (that file is on branch `feat/kotlin-migration`, not on `develop`).
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.

## Process lessons
- Base check every size and dependency claim against the base AAR or the last release.
- Anything needing network (OSV, Maven Central) that you could not reach is Not verified.
- Re-read the PR head after the author pushes.
