---
name: sdk-review-17-general-baseline
description: The always-on general review for EVERY CleverTap Android SDK pull request or diff, whatever its type (fix, feature, cleanup, release, tooling, docs). Checks the basics no specialist phase owns - does the diff match the PR intent, unrelated or leftover changes, error handling and "SDK must never crash the host app", logging and PII, TODO/debug leftovers, secrets and local paths, tests and changelog for visible changes, commit and PR hygiene - and recommends which specialist phases (0-22) to run. Use as the first step of any review, when the user says "review this PR", "general check", "basic review", or when unsure which phases apply, even if no specialist concern is named.
---

# Phase 17 - General baseline (runs on every PR)

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Goal: make sure nothing basic is wrong, and decide which specialist phases matter for this PR.
Specialist phases go deep on one concern. This phase goes wide and shallow on all of them.
If a check here finds a deep problem, report it briefly and point to the phase that owns it (do not duplicate its analysis).

## Inputs
PR number or `base..head`, head SHA, run folder `~/Desktop/pr-<N>/`, `recon.md` (title, body, files, comments).

## Method
1. **Classify the PR**: fix / feature / cleanup / release / tooling / docs. Write it in the first lines of your output.
   Also write the **base state**: a PR into `develop` is judged against `develop` today (no `apiCheck`, no `ktfmt`, detekt without baselines). A PR based on `feat/kotlin-migration`, or a PR after the Kotlin migration is merged, is judged against the migration line (`apiCheck`, `apiInteropCheck`, `consumerLinkCheck`, `detektRelease` with baselines, `ktfmtCheck`, `explicitApi()`, `kotlin.test`). Detect it: `clevertap-core/api/clevertap-core.api` exists, or `./gradlew tasks --all` lists `apiCheck`. Read `.claude/skills/sdk-pr-review/references/kotlin-migration.md` for the second state. A stacked PR may have no CI at all (`AGENTS.md`): say so.
2. **Intent vs diff.** Read the PR title and body, then the file list. Flag: behaviour changes the body does not mention
   (example: a release PR body that lists only version and changelog work while the diff touches dozens of `clevertap-core` files), unrelated files, drive-by refactors,
   formatting-only noise mixed with logic, generated files edited by hand (`docs/` and root `README.md` are generated from `templates/`).
3. **Run `scripts/general_scan.sh <base> <head>`** for mechanical hits, then open every hit and judge it. A hit is not a finding.
   On the migration line also check the basics: a public signature change without the updated `<module>/api/*.api`; a detekt or `config/api-interop` baseline that grew; new Java files; a behaviour change inside a port PR (Java semantics: `Math.round` of NaN is 0, `trim()` strips chars up to U+0020, platform-type nulls).
4. **Read the diff once end to end** with the checklist in `references/checklist.md` (correctness basics, error handling,
   logging, resources, naming, API surface, tests, docs, hygiene).
5. **Recommend phases** (see table below) and write the list at the end under `## Recommended phases`.
6. Apply the verification protocol: real source, exact condition, base check (PRE-EXISTING), refutation, honest not-verified list.

## Phase recommendation table (output this at the end)
| If the diff touches | Run phase |
|---|---|
| files or topics listed in the regression catalog (`catalog_scan.py`) | 0 |
| Kotlin files, Java-to-Kotlin ports | 1 |
| executors, locks, shared maps/state, coroutines, callbacks | 2 |
| main-thread code, Application/init path, UI thread work, prefs/DB access | 3, 16 |
| Activities, Fragments, Services, receivers, Bundles, saved state | 4 |
| public API, manifest, consumer rules, permissions, crypto, minSdk/AGP/compileSdk | 14, 18, and the `public-api-check` and `proguard-and-shrinking-check` skills |
| events, identity, device id, session, caches, `af` payload | 6 |
| tests or new behaviour without tests | 7 |
| gradle files, dependencies, resources, assets | 8 |
| changelog, docs, templates, versions, CI files | 9 |
| any code change (to run build, lint, tests) | none: run the commands in AGENTS.md |
| HTTP, retries, WorkManager, alarms, downloads | 11 |
| DB schema, SharedPreferences keys, encryption, backup | 12 |
| layouts, drawables, strings, colors, RemoteViews, inbox/in-app UI | 13 |
| OS-gated APIs, `Build.VERSION`, foreground services, receivers, WebView | 14 |
| public API, Gradle/AGP/Kotlin bumps, removed dependencies | the `hybrid-sdk-impact` skill |
| new/renamed classes, methods, files, resources, tests | none: follow AGENTS.md and the style of the file |
| new or changed public API, docs, samples, deprecations | 20 |
| new packages/imports, big classes, static state, new wiring | 21 |
| any Kotlin/Java/XML change (format of added lines) | none: ktfmt, detekt and checkstyle cover it |
| base is `feat/kotlin-migration`, or the diff touches `api/*.api`, `config/api-interop/`, `config/detekt/` baselines, `ktfmt.gradle`, `consumer-rules.pro` | 1, 9, 20, and the `public-api-check` and `hybrid-sdk-impact` skills |
| manifest exported/permissions, PendingIntent, WebView, crypto, identifiers, consent, secrets, new dependency | 18 |

## Severity
Use `references/severity.md`. Typical: leaked secret or local path in a tracked file = MAJOR; swallowed exception that hides data loss = MEDIUM;
stale TODO or unused import = MINOR. A PR description that contradicts the diff = MEDIUM for a release, MINOR otherwise.

## Output
File `phase-17-general-baseline.md` in the run folder, finding format from `references/finding-format.md`
(`### [P17-k] LABEL | path:line | title`, each finding with an `In simple words:` line).
Top of the file: a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings.
Then the findings, then `## Recommended phases`, `## Not verified`, `## Dropped / narrowed`.
Language: plain simple English, technical names in backticks.
