---
name: sdk-review-5-compat-security
description: Review a CleverTap Android SDK change for backward compatibility, public API and build policy: minSdk 23 platform gaps, older WorkManager/Media3/Firebase versions, optional-dependency NoClassDefFoundError, older Core with newer push-templates/HMS/geofence, R8/AGP 9 and resource-shrinker breaks, consumer ProGuard rules (narrow keeps, no global options), public API signature and behaviour changes, version-bump policy (minSdk, minCompileSdk, Kotlin, Java only in a major, changelog line), api vs implementation leaks, deprecation notice. Use when the user asks about compatibility, R8/proguard, consumer rules, API surface, semver, Android version behaviour, or as phase 5 of a full PR review. Security and privacy items (PendingIntent, exported, FileProvider, crypto, consent) are phase 18.
---

# Phase 5 - Compatibility, R8, public API and build policy

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-5-compat-security <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Support matrix.** Write down what the change must work on: minSdk 23 .. compile/target (35+), older and newer host library versions (WorkManager 2.9.x vs 2.10, Media3/ExoPlayer present or absent, Firebase, Glide, Kotlin 2.0 metadata consumers),
   older Core with the newer `compileOnly` modules (push-templates, HMS, geofence), minified+shrunk release builds, AGP 9.
2. **For every new API call/class/library use**, answer: introduced in which API level / library version? Guarded by `Build.VERSION.SDK_INT` or by a `try/catch (Throwable)`? What does the compiler generate (Kotlin `Companion`, `DefaultImpls`, `Intrinsics`)?
3. **Release-build pass.** Does anything rely on names surviving shrinking: reflection, `Class.forName`, JSON/enum names via `valueOf`, Parcelable `CREATOR`, Room `_Impl.<init>`, `getIdentifier("name")` (invisible to strict resource shrinking)? Is a keep rule shipped in `consumer-rules.pro`, and is it on the branch that ships? (Names read by reflection or by string, such as `AdvertisingIdClient$Info`, need a narrow keep.)
   Verify with a minified+shrinkResources sample build when the change touches any of these; otherwise say not verified.
4. **Public surface pass.** Any change to public/`@RestrictTo` signatures, nullability, copy-vs-live return, side effects, exceptions, thread of callbacks: who calls it (integrators, RN/Flutter/Cordova/Unity wrappers)?
   Detect API-check tasks first: `./gradlew tasks --all | grep -iE 'apiCheck|apiDump|checkKotlinAbi|japicmp'`. On develop today there is no such task (no BCV, no `abiValidation`); never quote `apiCheck`, `apiInteropCheck` or `consumerLinkCheck` unless it is listed and you ran it. If none exists, say so and use the manual signature diff: skill 15 `scripts/public_api_diff.sh <old.aar> <new.aar>`. Once the Kotlin migration (PR #1152, open when written) is merged: run `apiCheck`, `apiInteropCheck`, `consumerLinkCheck`; a public change without a `.api` diff is suspect; removed `.api` lines are breaks; a moved-to-`internal` member is name-mangled (`name$clevertap_core_release`) and breaks wrappers and released add-ons; changed parameter types need a hidden `@Deprecated(level = HIDDEN)` bridge with the old descriptor. Details: `../sdk-pr-review/references/kotlin-migration.md`. Proposal for the team (not a finding): adopt Kotlin binary-compatibility-validator (maintenance mode) or the Kotlin Gradle plugin `abiValidation {}` (experimental in 2.2) with `RestrictTo` as a non-public marker.
5. **Build-policy pass.** Did the diff touch `minSdk`, `aarMetadata.minCompileSdk`, Kotlin language/api version, `sourceCompatibility`, AGP or a transitive major bump? See checklist section "Build policy". Quote the value before and after.
6. **Security and privacy** items (PendingIntent, `exported`, FileProvider, crypto, logging, consent, WebView, payload-driven intents) belong to phase 18 (`sdk-review-18-security-privacy`). If the diff has any, add one line "see phase 18" and do not review them here.
7. Compare with a released AAR (Maven Central) via `javap` when you need the truth about what shipped.

## Severity for this phase
- MAJOR: `NoClassDefFoundError`/`AbstractMethodError`/`NoSuchMethodError` on a supported older version or API 23; release-build crash or missing UI from R8/shrinker; global option in consumer rules (AGP 9 fails publishing); minSdk/`minCompileSdk`/Kotlin/Java raise in a non-major release; public API removed with no notice.
- MEDIUM: public behaviour change without a changelog line; fix present on develop but absent on the shipping branch; new `compileOnly` contract without docs/guard; behaviour diverging per OS version; permission-dependent API without a guard; package-wide or third-party `{*;}` keep added; build-policy change with no changelog line.
- MINOR: annotation/visibility hygiene, defensive guards, doc gaps with no break.

## Do not report
- Compatibility problems that also exist on the released tag (pre-existing, label so). Breaks that the release changelog names as intended (`docs/KotlinMigrationPublicSurface.md` is not on this branch; if it exists on yours, it also counts).

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code.
   Read the whole function, and the callers (`grep -rn`), not just the hunk.
2. **Name the condition.** A finding needs the exact situation that triggers it. If you cannot state it, it is not a finding.
3. **Base check.** If the same code exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Try to break your own claim: is there a `@Synchronized`, a null guard, a caller that already runs on the right thread,
   a test that covers it? Several plausible claims in this repo were wrong (`references/false-positives.md`). Narrow or drop.
6. **Severity** follows user impact (below). Unsure between two labels: take the lower and say what evidence would raise it.
7. **Be honest about limits.** Anything you could not run (device, hybrid, full suite) goes under Not verified. Never claim it.

## Output: findings file
Write `phase-5-compat-security.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). The file starts with a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.
Use exactly this layout, because the main skill merges it by machine:

```markdown
# Phase 5 - Compatibility, R8, public API and build policy
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P5-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** user/app action -> internal steps -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, a hybrid app, the full suite ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
