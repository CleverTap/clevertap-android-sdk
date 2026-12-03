---
name: sdk-review-15-hybrid-wrappers
description: Review a CleverTap Android SDK change for its effect on the hybrid wrapper SDKs that embed it (Flutter, React Native, Cordova, .NET MAUI/Xamarin bindings, Unity). Checks removed/renamed/internal public API, changed return types and nullability, callback threading, JSON/Bundle payload shapes, manifest meta-data and version registration, consumer ProGuard rules, minimum native versions pinned by wrappers, compileSdk/AGP/Kotlin/Java target bumps, transitive dependency changes (ExoPlayer to Media3), new permissions, init order and multi-instance use. Includes a script that diffs the public API of two AARs with javap. Use whenever a PR changes public or protected signatures, Kotlin visibility, manifest, consumer rules, build tooling or dependencies, or when the user asks "will this break Flutter/RN/Cordova/MAUI/Unity". Also phase 15 of a full PR review.
---

# Phase 15 - Effect on hybrid wrapper SDKs

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-15-hybrid-wrappers <PR# | base..head>`.

Wrappers (Flutter, React Native, Cordova, .NET MAUI/Xamarin, Unity) embed this native SDK. They call it by Java signature, by reflection or by generated bindings, read its manifest meta-data, and take their Gradle needs from it. One public change here becomes a broken wrapper release. The wrapper repos are not in this repo, so most of the proof is a **public API diff plus reasoning**, and the rest goes under Not verified.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number:
`gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting, `references/wrapper-matrix.md` for the wrapper table, and `references/false-positives.md` before reporting.**

## Method
1. **Get the two AARs.** New: build the PR head (`./gradlew :clevertap-core:assembleRelease`, output under `clevertap-core/build/outputs/aar/`) or take the staged one. Old: the last released AAR from Maven Central, for example
   `curl -sfLO https://repo1.maven.org/maven2/com/clevertap/android/clevertap-android-sdk/<ver>/clevertap-android-sdk-<ver>.aar`. Do the same for each touched module (`clevertap-pushtemplates`, `clevertap-hms`, `clevertap-geofence`). If you cannot build, say so under Not verified and review the source diff only.
2. **Run the API diff.** `bash scripts/public_api_diff.sh <old.aar> <new.aar> --out <dir>`. On develop today there is no `apiCheck`/BCV/`abiValidation` task, so this script is the proof tool; phase 5 uses it too. After the Kotlin migration merges, the quickest API diff is the `git diff` of `<module>/api/<module>.api` (removed line = break; `synthetic` = hidden bridge), and `./gradlew consumerLinkCheck` links the shipped artifacts (Signed Call, push-templates, hms, geofence, Leanplum; `config/api-interop/consumers.txt`) against the build. Wrappers (Flutter, React Native, Cordova, MAUI, Unity) are NOT in that list: still check them by reasoning. Rules: `../sdk-pr-review/references/kotlin-migration.md`. The script prints `aar-metadata.properties` (`minCompileSdk`) of both AARs; compare them. Read all four lists: classes removed, classes added, members changed, members removed. Added members are usually safe; check abstract/interface additions (they break implementers).
3. **Classify each removed or changed item.** Is it wrapper-visible? Use `references/wrapper-matrix.md` (what each wrapper calls). Is it a documented break (the changelog Breaking Changes, `docs/CTCORECHANGELOG.md`)? Is the item really internal (Kotlin `internal`, `@RestrictTo`, class in an `internal` package)? **javap cannot see Kotlin `internal` or `@RestrictTo`, and `internal` class members are name-mangled (`isInitialized$clevertap_core_release`), so a wrapper calling the old name breaks. Known case in the migration review fixes: the Cordova plugin calls `CTFeatureFlagsController.isInitialized()`, which the Kotlin migration made `internal`.** Also check `@JvmStatic` (a Companion member without it is `X.Companion.f()` for Java), `@JvmOverloads` (default args) and hidden `@Deprecated(level = HIDDEN)` bridges (old 8.x descriptors that must stay). Read the source before calling something public API, but remember that .NET binding generators and reflection see the bytecode, not the Kotlin rule.
4. **Check what javap cannot see.** Behaviour with the same signature: live vs copy return, never-null, thread of callbacks, side effects, exceptions, JSON/Bundle key names, defaults. Read the source diff for each changed public method body that wrappers call.
5. **Check build and packaging.** Manifest diff and `proguard.txt`/consumer rules diff (the script writes `manifest.diff` and `proguard.diff` with `--out`), `gradle/libs.versions.toml` (compileSdk, AGP, Kotlin, Java target), `api` vs `implementation` dependencies, new `uses-permission`, new components, minimum host requirements in the changelog.
6. **Walk the checklist** sections that match, including "Added from web best practices" (dependency-change table, listener shape, meta-data keys). Then fill the wrapper table for this PR: wrapper x affected call x risk x what to re-test.
7. **Refute** with `references/false-positives.md`.

## Severity for this phase
- MAJOR: a public/protected class, method, field or enum value that wrappers call is removed, renamed, made non-public, or its signature changed incompatibly with no replacement and no documented break; a new abstract method on a public interface or abstract class wrappers implement; Gradle/AGP/compileSdk/Kotlin/Java requirement raised for hosts and wrappers without notice; transitive dependency removed that a wrapper's feature needs (video inbox); manifest merge conflict for hosts; a callback thread change that makes wrapper bridges crash.
- MEDIUM: return type or nullability changed in a way that breaks Java/Kotlin/Dart/JS bridges only in some usages; behaviour change with same signature (copy vs live, never-null) with no changelog line; payload key or shape changed; new permission or component added to every host; meta-data key or version registration changed; documented break that still needs wrapper release notes.
- MINOR: added public API that was not intended (leaked internal class), mangled Kotlin names visible to bindings, doc or changelog gaps with no break, signature widening that is binary-compatible.
- Question: product/policy items (drop an old wrapper version, raise the minimum native version).

## Do not report
- Documented intended breaks (the 9.0.0 changelog `Breaking Changes`: ExoPlayer v2 removal; `VideoLibraryIntegrated.EXOPLAYER` removed), unless the changelog or docs do not tell wrappers what to do (then report the missing note, MEDIUM or MINOR).
- Changes in classes in `internal` packages or marked `@RestrictTo` that no wrapper reaches. Say you checked the wrapper matrix.
- Anything that is also in the released baseline (label `PRE-EXISTING`).
- Wrapper-repo bugs. This phase reports only the SDK side.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Quote the diff lines or the javap lines on the head commit. For behaviour changes, read the body, not only the signature.
2. **Name the condition.** Which wrapper, which call, which version combination triggers it (wrapper X pins native Y).
3. **Prove with the diff.** A "removed/renamed" claim needs the `public_api_diff.sh` lines. A "changed behaviour" claim needs the source diff.
4. **Base check.** Compare against the last released tag, not the previous commit. A change that was already in the previous release is `PRE-EXISTING`.
5. **Existing comments.** "Already raised by".
6. **Refutation pass.** Is the item internal, deprecated with replacement, kept as a bridge, covered by the changelog, or never reached by any wrapper in `wrapper-matrix.md`? Narrow or drop.
7. **Severity** follows wrapper user impact. Unsure: take the lower and say what evidence (a wrapper repo grep) would raise it.
8. **Be honest about limits.** See next section.

## Not verified rules
- The wrapper repos are not part of this repo. Every statement about what a wrapper calls comes from `references/wrapper-matrix.md`, which is a map to confirm in the wrapper repo. Never write "Flutter does not use X" without a grep of the Flutter plugin repo; write "to confirm in the wrapper repo: grep `<symbol>`".
- A wrapper build against the new AAR (Flutter, RN, Cordova, MAUI, Unity) was not run unless you ran it. List each wrapper not built.
- Wrapper runtime behaviour (JS bridge threading, Dart isolates, Unity main thread, .NET binding generation) is Not verified without a sample app run.
- The AAR diff proves signatures only. Say so. Behaviour, annotations, Kotlin visibility and thread are separate checks.
- The minimum native version each wrapper pins is read from the wrapper repos' Gradle files; unless you looked, it is Not verified.
- Never claim "no break for wrappers" from a clean diff alone. Write "no public signature break found by `javap` diff of <old> vs <new>; behaviour and wrapper builds not verified".

## Output: findings file
Write `phase-15-hybrid-wrappers.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Exactly this layout,
because the main skill merges it by machine. After the `Ref:` line add a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 15 - Effect on hybrid wrapper SDKs
**Ref:** PR #<N> @ <sha> | **Scope checked:** <AARs compared (old vs new), modules, passes done, files read>

### [P15-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted javap line(s) or source, from the head commit)
- **Why it is a problem:** plain words
- **Scenario:** wrapper + version -> call -> what breaks (build, startup, runtime)
- **Fix:** smallest correct change (keep a bridge, restore the signature, add a note), code
- **Test:** the `public_api_diff.sh` line that must disappear, or a unit/compat test sketch naming real classes
- **Already raised by:** <reviewer/bot> (only if true)

## Wrapper impact table
| Wrapper | Affected call or build setting | Risk | Re-test |
|---|---|---|---|

## API diff summary
classes removed / added, members changed / removed / added (counts), and which are documented.

## Not verified
- <wrapper builds, wrapper repo greps, device runs ... and how to check them>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked, API diff summary and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
