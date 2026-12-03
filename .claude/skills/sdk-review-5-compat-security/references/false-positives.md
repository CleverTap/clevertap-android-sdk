# Phase 5 false positives and over-claims (compatibility, R8, public API, build policy)

Read the real file again. This list is a prompt to be careful, not an excuse to skip. Security and privacy false positives are in phase 18.

## Refuted (do not report)
- "`apiCheck` or `consumerLinkCheck` failed or is missing, so the API gate is broken": on develop today no such task exists (no BCV, no `abiValidation`, no japicmp). Report the missing gate once as a process proposal, never per PR. After the Kotlin migration merges these tasks exist; see `sdk-pr-review/references/kotlin-migration.md`.
- "Break in push-templates or missing Signed Call versions": same on released 8.6.0 or already baselined. Not a regression.
- "`getCoreState()` became final" or "`Var(CTVariables)` removed": listed in `docs/KotlinMigrationPublicSurface.md` on some branches (the file is not on this branch: check the changelog and the base tag).
- "ExoPlayer v2 keep rules removed from `consumer-rules.pro`" or "`VideoLibraryIntegrated.EXOPLAYER` removed": documented 9.0.0 break (changelog). Report only a missing wrapper note.
- "AGP 9.1.1, Gradle 9.3.1, compileSdk 37 or Kotlin 2.2.10 raise host requirements": the 9.0.0 changelog says host requirements stay compileSdk 35+, AGP 8.1.1+, minSdk 23, Kotlin 1.9+. `aarMetadata.minCompileSdk` is 35 and the Kotlin language/api pin is 2.0 on purpose (`gradle-scripts/commons.gradle`). Report only if `minCompileSdk`, the pin, `minSdk` or `sourceCompatibility` changed.
- "`-keep ...{*;}` of `AdvertisingIdClient`, `GooglePlayServicesUtil`, `FusedLocationProviderClient`, `ExoPlayer`, `PlayerView` is wrong": these are existing lines used by `Class.forName` probes and reflection. Report only a NEW or WIDER keep (see checklist, consumer rules item 1).
- "`-keepattributes` or `-dontwarn` in consumer rules is a global option": they are not on the Google list of banned global options. Judge them separately (MINOR at most).
- "Room `_Impl` keep rule is too broad": `-keep class * extends androidx.room.RoomDatabase { void <init>(); }` is a narrow fix for SDK-6284 (Room 2.6.1 rule keeps subclasses but not the constructor). Keep it.
- "`getIdentifier("ct_close")` breaks shrinking": the SDK-5897 fix is a static `R.` reference plus `tools:keep`. Grep the head for `getIdentifier` first; report only a call that is still there.
- "Discarded `getTitle()` call is dead code": it sets `notifTitle` used by `setContentTitle`.
- "`initDeviceID` can return null": every branch returns non-null.
- Nullability-annotation comments after the author removed the annotations in a later commit: re-read the head.
- RN: number `2` becomes `2.0` (it does not, `numberToString` writes `2`); undefined props crash on new arch (JSI maps to null). Cordova: `CDVAppDelegate` collisions with cordova-ios 8 (none implemented).
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.
- "Compat problem" that also exists on the released tag: pre-existing, label so.

## Narrowed (report only the narrowed form)
- Optional-class guard with `catch (ClassNotFoundException)` only (`PackageUtils.isGooglePlayServicesAvailable`): the risk is stubs-only or partial Play services (old GMS, microG), where the class exists but its dependencies do not. Report only that case, with the missing `LinkageError`/`Throwable`.
- Optional `compileOnly` dependency needing `-dontwarn`: legitimate when the class is missing at host build time. Report only a package-wide `-dontwarn` that hides SDK-owned warnings.
- `HashMap` -> `Map` return type change: binary break only for callers compiled against the old descriptor; see phase 15.
- `customSdkVersions` HashMap "crash": only the first insert of a key can race and the CME is swallowed by `catch (Throwable)`.
- Pure Gradle/AGP bump used to build the SDK only: not a host change; report only what reaches `aar-metadata.properties` or `proguard.txt`.
- Cap items (ND) that mirror in-app behaviour are by design; list as a team question.

## Process lessons
- Re-read the PR head after author pushes. Check existing bot and human comments first.
- A claim from an AI ticket suggestion or a teammate ("close DB in finally") is a hypothesis; several were wrong.
- Do not claim R8 or device behaviour without a minified sample run; write it under Not verified.
- When a diff is "fix on develop but missing on the shipping branch", compare the `consumer-rules.pro` on both before reporting.
