---
name: sdk-review-8-size-deps
description: Measure and judge the SDK size impact of a CleverTap Android SDK change: release AAR bytes, classes.jar, dex method and class counts, resources and native libs, new or bumped dependencies (implementation vs compileOnly), per-module thresholds by PR type, and growth against historical Maven Central sizes. Use when the user asks about SDK size, AAR size, method count, new dependency, 'did this bloat the SDK', or as phase 8 of a full PR review. There is no CI size gate, so this phase is the guard.
---

# Phase 8 - Size and dependencies

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-8-size-deps <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. Standalone use is fine; the main skill `sdk-pr-review` calls this skill for each full review.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**

## Baseline (measured 2026-12-02 on local release builds of the 9.0.0 line; re-measure after each release)
core 9.0.0 AAR 2,220,075 B (2.12 MiB), 10,841 dex method refs, 997 classes in `classes.jar` | pushtemplates 2.8.0 456,793 B / 1,904 | geofence 1.5.0 116,929 B / 404 | hms 1.6.0 57,186 B / 71.
History (Maven Central): core 832 KB (5.0.0) -> 2,157 KB (8.6.0), about +80 KB per minor release; feature releases +80..240 KB (8.1.0 +236 KB biggest); patches under ~35 KB, usually under 12 KB.
Maven artifacts differ from module names: core = `clevertap-android-sdk`, pushtemplates = `push-templates`, geofence = `clevertap-geofence-sdk`, hms = `clevertap-hms-sdk`.

## Method
1. **Classify the PR** (bug fix / cleanup / feature) because thresholds differ, and list changed modules.
2. **Dependency diff first** (cheap and highest impact): `git diff <base>...<head> -- '*.gradle' gradle/libs.versions.toml`. New `implementation`/`api` = every integrator inherits it. New `compileOnly` = integrator contract change. Bumped runtime dependency. Library class used but not declared.
3. **Build both sides** (clean tree only, via checkout in the main repo; if dirty, ask or say not measured):
   `./gradlew :clevertap-core:assembleRelease :clevertap-pushtemplates:assembleRelease :clevertap-geofence:assembleRelease :clevertap-hms:assembleRelease --offline`
   Copy each non-debug AAR aside for base, rebuild at head, then
   `scripts/size_delta.sh <base.aar> <head.aar>` (set `ANDROID_HOME` for dex counts). Under 2 KB is tool noise.
   If the PR base equals a release, you may download that release AAR from Maven Central instead of building base:
   `https://repo1.maven.org/maven2/com/clevertap/android/<artifact>/<ver>/<artifact>-<ver>.aar`.
4. **Explain the delta** when it is above OK: `unzip -l` the head AAR sorted by size, compare entries; check new layouts/drawables/anims, new Kotlin classes (lambdas, sealed hierarchies, `when` mappings add synthetic classes), duplicated code.
5. **Consumer rules, resources, manifest** (added 2026-12-02): `git diff <base>...<head> -- '*/consumer-rules.pro' '*/AndroidManifest.xml' '*/res/*'`, then the matching checklist section: package-wildcard keep = MAJOR, broad third-party `{*;}` = MEDIUM, global options denylist = MAJOR, new resource without `ct_`/`pt_` = MEDIUM, new permission/exported component = MEDIUM.
6. **Runtime dependency tree**: `./gradlew :clevertap-core:dependencies --configuration releaseRuntimeClasspath --offline` before/after.
7. Report what was measured with the command, and what was not (post-R8 app size, HMS transitive weight).

## Thresholds (release AAR delta of the changed module vs base)
| PR type | OK | MINOR | MEDIUM | MAJOR |
|---|---|---|---|---|
| Bug fix / refactor / cleanup | <= 5 KB (cleanup ~0 +/- 3 KB) | > 5 KB | > 20 KB | > 50 KB |
| Feature | < 30 KB | 30-100 KB | 100-200 KB | > 200 KB (needs product sign-off) |
Dex method refs (core): +150 MINOR, +500 MEDIUM, +1,500 MAJOR. Classes: +20 in a bug fix = look for synthetics.
pushtemplates: MEDIUM > 30 KB, MAJOR > 80 KB. geofence/hms: MEDIUM > 10 KB, MAJOR > 25 KB.
Resources: each new drawable/layout/anim noted; PNG/WebP > 20 KB MEDIUM (prefer vector); bundled native libs/assets MAJOR unless justified.
Consumer rules: package-wildcard keep or a global option (`-repackageclasses`, `-dontobfuscate` ...) MAJOR; broad `{*;}` on a third-party class MEDIUM. Manifest: new permission or exported component MEDIUM. New resource name without `ct_`/`pt_` MEDIUM. `minCompileSdk`/`minSdk` raise MAJOR.
Dependencies: new `implementation`/`api` MAJOR unless justified in the PR; new `compileOnly` MEDIUM (needs docs, consumer rules and an absence guard); runtime version bump MEDIUM; undeclared library use MEDIUM.

## Do not report
- Size noise under 2 KB; growth that is entirely a documented feature the PR is about and is below the feature thresholds.
- Post-R8 claims without a minified build.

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
Write `phase-8-size-deps.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. The file starts with a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 8 - Size and dependencies
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P8-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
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
