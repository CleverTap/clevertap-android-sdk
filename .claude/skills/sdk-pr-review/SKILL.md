---
name: sdk-pr-review
description: Main orchestrator for reviewing a CleverTap Android SDK pull request or diff. FIRST asks the user which phases to run (all, recommended for this PR, quick, or pick specific numbers), then runs the chosen phase skills (17 general baseline, 0 known-bug regression, 1 Kotlin, 2 races, 3 main-thread/ANR, 4 lifecycle/memory, 5 compat/R8/security, 6 analytics/data, 7 unit tests, 8 size/deps, 9 release hygiene, 10 build and static tools, 11 network/battery, 12 storage/upgrade, 13 UI/accessibility, 14 device/OS compat, 15 hybrid wrappers, 16 runtime performance, 18 security and privacy, 19 code conventions, 20 docs and API design, 21 architecture, 22 code formatting), double-checks every MAJOR, and merges everything into report files with MAJOR/MEDIUM/MINOR labels. Use whenever the user says review a PR, "/sdk-pr-review 1234", is this PR safe to merge, check this branch/diff, or wants a full review report to paste into a PR, even if they only give a PR number. For a single concern call that phase skill directly.
---

# SDK PR Review (main skill)

This skill does not review code itself. The phase skills do, each one deep on a single concern.
This skill asks what to run, keeps the run consistent, checks the results and writes the reports.

**Usage:** `/sdk-pr-review <PR# | branch | base..head> [--phases 1,2,5 | all | recommended | quick]`
If `--phases` is not given, ALWAYS show the phase menu (Step 0b) and let the user choose. Never silently run everything.

## The phase skills (each also works alone)
| # | Skill | Looks for | Needs |
|---|---|---|---|
| 17 | `sdk-review-17-general-baseline` | basics on every PR: intent vs diff, leftovers, error handling, logging/PII, hygiene; recommends phases | code only |
| 0 | `sdk-review-0-regression-catalog` | every known bug/race (149 entries, 33 families): reintroduced, or a related sibling | code only |
| 1 | `sdk-review-1-kotlin` | Kotlin/Java quality, port equivalence, coroutines, null safety, interop | code only |
| 2 | `sdk-review-2-concurrency` | races, shared state, locks, executors | code only |
| 3 | `sdk-review-3-mainthread-perf` | main-thread work, ANR, startup, hot paths (by reading) | code only |
| 4 | `sdk-review-4-lifecycle-memory` | rotation, process death, leaks, bad input crashes | code only |
| 5 | `sdk-review-5-compat-security` | minSdk, R8, public API, security | code only |
| 6 | `sdk-review-6-analytics-data` | event truth, `af` header, caps, identity, caches | code only |
| 7 | `sdk-review-7-unit-tests` | are tests proper: can they fail, wiring, race tests | code only |
| 8 | `sdk-review-8-size-deps` | AAR/dex growth, new dependencies | build (size_delta.sh) |
| 9 | `sdk-review-9-release-hygiene` | changelog/templates trap, docs, versions, CI | code only |
| 10 | `sdk-review-10-build-static-checks` | RUNS copyTemplates, lint, detekt, checkstyle, unit tests, assembleRelease | clean clone + build |
| 11 | `sdk-review-11-network-battery` | retries, backoff, batching, WorkManager, alarms, downloads | code only |
| 12 | `sdk-review-12-storage-upgrade` | DB migration, prefs keys, encryption, backup, upgrade from old SDK | code (+ device for matrix) |
| 13 | `sdk-review-13-ui-accessibility` | TalkBack, RTL, dark mode, font scale, RemoteViews, foldables | code (+ device) |
| 14 | `sdk-review-14-device-compat` | OS-gated APIs, OEM, multi-process, no-GMS, WebView | code (+ emulators) |
| 15 | `sdk-review-15-hybrid-wrappers` | break for Flutter/RN/Cordova/.NET; public API diff of two AARs | built AARs |
| 16 | `sdk-review-16-runtime-performance` | MEASURED startup, memory, jank, battery, StrictMode | device or emulator |
| 18 | `sdk-review-18-security-privacy` | exported components, PendingIntent, WebView, crypto, data at rest, consent, PII, secrets, supply chain (OWASP MASVS) | code only |
| 19 | `sdk-review-19-code-conventions` | naming of classes/methods/files/packages/constants/resources/tests, logging style, Kotlin-vs-Java policy of THIS SDK (new code only) | code only |
| 20 | `sdk-review-20-docs-api-design` | Javadoc/KDoc, thread notes, deprecation, API ergonomics, docs and samples match the code | code only |
| 21 | `sdk-review-21-architecture-maintainability` | package cycles, wrong-direction imports, god classes, static state, wiring, duplication | code only |
| 22 | `sdk-review-22-code-formatting` | indent, line length, braces, imports, whitespace, EOF newline on ADDED lines only | code (+ clean clone for tools) |

Report order = General (17) first, then phases 0-16 and 18-22 in number order.

## Ground rules
- Read-only on the repo. Never post, comment, approve or push on a PR; the user posts text themselves.
- No local paths or scratch files in tracked files. Run output goes to `~/Desktop/pr-<N>/`.
- Chat replies in the user's language, short: problem, fix, file. Report files are simple English with technical names kept in backticks.
- Phases that run things (8, 10, 12 matrix, 13, 16) use a CLEAN CLONE in the scratchpad, never the user's dirty tree and never a git worktree.
  If a phase needs a device and none is attached, it must say "Not measured" and continue.
- Re-check the PR head SHA before reporting: `gh pr view <N> --json headRefOid`. If it moved since recon, say so and review the new head (a fix commit may already exist).

## Output folder
By default everything for a PR goes in ONE folder on the Desktop: `~/Desktop/pr-<N>/` (create it; for a branch or `base..head` use `pr-<branch-name>`). Inside: `recon.md`, one `phase-<N>-<slug>.md` per selected phase (each starts with its Summary table), then the merged files.
If the folder already exists, never overwrite a finished plain-English file; ask or add a numeric suffix.

## Step 0 - Recon (you do this)
1. `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files,additions,deletions` and `gh pr view <N> --comments`.
2. Create `~/Desktop/pr-<N>/` and write `recon.md`: title, intent, base, head SHA, PR type (fix / feature / cleanup / release / tooling / docs),
   files grouped by module and area, existing reviewer/bot comments (so phases mark "already raised"), and a "PR touches" line
   (threads? UI? storage? network? gradle? manifest? public API?).
3. Count the live numbers once: `bash scripts/live_facts.sh <base-sha> > ~/Desktop/pr-<N>/facts.md` (in this skill). It counts files, API surface, tests, versions and which tools exist, now, on the base. Phases use it instead of the dated numbers written in the skills.
   Its `## Kotlin migration state` section ends with `Kotlin migration merged: yes/no`. If yes, or if the PR touches `*/api/*.api`, `config/api-interop`, `config/detekt`, detekt baselines, ktfmt, `.githooks` or `explicitApi`, read `references/kotlin-migration.md` (gates, visibility rules, name mangling) and tell the phase agents to read it. If no, the new gates are ABSENT: never write that `apiCheck`, `apiInteropCheck`, `consumerLinkCheck` or `ktfmtCheck` passed.
4. Run `sdk-review-17-general-baseline`'s `scripts/general_scan.sh <base> <head>` for a quick look; its phase-recommendation table decides the "recommended" set.
   Optional: `scripts/risky_diff_scan.sh <base> <head>` (in this skill) lists added lines that match risky patterns (threads, main-thread, locks, `!!`, PendingIntent, dependencies) and checks the changelog/templates pair. Its hits are leads, not findings.

## Step 0b - Phase menu (ALWAYS, unless `--phases` was given)
The user must be able to TICK phases. `AskUserQuestion` allows at most 4 questions per call and 4 options per question
(`multiSelect: true` gives checkboxes; "Other" lets the user type numbers like `1 2 5 10`, ranges `1-4`, or "all except 16"). So use two steps.

**Always show this block first (plain text, before any dialog), so the user knows what always runs:**
```
ALWAYS ON - Phase 17 General baseline (runs on every PR, you cannot untick it):
  1. PR title/description matches what the diff really does (unmentioned behaviour changes, unrelated files)
  2. Leftovers: new TODO/FIXME, debug logs, commented-out code, @Suppress/@Ignore added
  3. Error handling and "SDK must never crash the host app" (empty catch, !!, unchecked cast, System.exit)
  4. Logging and privacy: PII in logs, hard-coded secrets, local paths or scratch files in tracked files
  5. Tests and docs for visible changes (regression test, changelog line in templates/, not only docs/)
  6. Commit and PR hygiene (ticket id, `type(SDK-1234):` title, sample manifest placeholders, author identity, size of the diff)
  7. Quick look at public API changes, and a recommendation of which other phases to run
```
Keep this list in sync with `sdk-review-17-general-baseline/references/checklist.md`.

**Step A - preset (one question, single select).** Before asking, say in one line what you found in recon (PR type, what it touches).
Every preset description ends with "(+ Phase 17 always)".
1. **Recommended for this PR (default)** - the phases the general baseline table picks, with a one-line reason each. 17 and 0 always included.
2. **All phases (0-22)** - slowest, most complete.
3. **Quick** = 17, 0, 1, 2, 3 (code only, fast, chat summary).
4. **Choose phases myself** - go to Step B.

**Step B - tick boxes (only for "Choose phases myself").** Call `AskUserQuestion` with these questions, all `multiSelect: true`
(label = `<number> <short name>`, description = what it looks for and what it needs). Phase 17 (general) is always on and already shown in the block above; do not offer it as a checkbox, and put "Phase 17 General baseline is already included" in the first question's text so it is visible in the dialog too.
- Call 1 (4 questions):
  - Q1 "Core correctness": 0 Regression catalog, 1 Kotlin, 2 Races, 3 Main-thread/ANR
  - Q2 "Stability and tests": 4 Lifecycle/memory, 5 Compat/R8/API, 6 Analytics/data, 7 Unit tests
  - Q3 "Release and data": 8 Size/deps (build), 9 Release hygiene, 11 Network/battery, 12 Storage/upgrade
  - Q4 "Platform and UI": 13 UI/accessibility, 14 Device/OS compat, 15 Hybrid wrappers, 18 Security/privacy
- Call 2 (2 questions):
  - Q1 "Code quality": 19 Conventions, 20 Docs/API design, 21 Architecture, 22 Formatting
  - Q2 "Run and measure": 10 Build/lint/tests (clean clone), 16 Runtime performance (device)
If a question comes back with nothing ticked, that group is skipped. If the user typed numbers under "Other", parse them.
If the user ticked nothing at all, fall back to the Recommended set and say so.

**Step C - run-or-skip for heavy phases.** If the final list contains 8, 10, 12 (matrix), 13 (device), 15, or 16, ask one more question:
"These need a build or a device: run them, or skip and mark Not measured?" (single select). Echo the final phase list in one line before starting.
If the user already said "all" or named phases earlier in this conversation, do not ask again.

## Step 1 - Run the chosen phases (parallel)
Launch one subagent per selected phase in a single message. Each prompt contains: PR/ref, base and head SHA, run folder path, the contents of
`recon.md`, the path of `facts.md` (live numbers; they win over any number written in a skill), the clean-clone path (for running phases), and: "Invoke the skill `<phase-skill-name>` with these inputs and write its findings
file into the run folder (`phase-<N>-<slug>.md`). Plain simple English; every finding has an `In simple words:` line. Return only the counts
per label and anything you could not verify." Agents must not edit the repo. If a phase skill is not installed, say so and stop that phase; do not improvise its checklist.
Running phases (10, 16) must not use the same device or clone at the same time; run them after the code-only phases or on separate clones.

## Step 2 - Check the results (you do this, do not skip)
1. Read every `phase-*.md`. Confirm each follows the finding format (`scripts/merge_report.py` complains otherwise).
2. **Re-verify every MAJOR yourself** on the head source: open the cited lines, confirm the code and the interleaving/condition.
   A MAJOR you cannot reproduce on paper is downgraded or dropped, and noted in the footer.
3. **Overlaps:** the same file:line in two phases is kept once under the phase where the root cause lives, with a cross-reference. Record them for `--merge`.
4. **Family follow-through:** a Phase 0 family hit must be answered by the matching specialist phase; if that phase found nothing, say why.
   New catalog entries proposed by Phase 0 (`CATALOG-ADD`) are added to `catalog.json` only after the user agrees.
5. **Contradictions:** resolve by reading the code, not by voting.
6. Check `references/false-positives.md` once more against the final list.
7. Pre-existing items are labelled `PRE-EXISTING`, never block, and never exceed MEDIUM.
8. Findings that a later commit already fixed are marked FIXED with the commit SHA, not deleted.

## Step 3 - Merge (files written)
- FIRST `python3 scripts/phase_summary.py ~/Desktop/pr-<N>` - puts a Summary table (No. | Severity | Review | Example | Recommended solution) at the top of every phase file.
- `python3 scripts/merge_report.py ~/Desktop/pr-<N> --pr <N> --title "<title>" --sha <sha> --base <base> --type <type>` -> `~/Desktop/pr-<N>/PR-<N>-review.md` (full reference, written into the run folder).
- `python3 scripts/share_table.py ~/Desktop/pr-<N> --pr <N> --title "<title>" --merge "P5-1=P1-1,P0-5" ...` -> one table MAJOR > MEDIUM > MINOR with a Recommended fix column. One `--merge PRIMARY=DUP,DUP` per overlap.
- `python3 scripts/phase_table.py ...` -> phase-wise table with why/scenario/fix/status.
- `python3 scripts/phase_checks.py ...` -> every check per phase with 🟢 fine / 🟡 needs a human check / 🔴 bug.

The three table scripts write `*.technical.md` (raw agent wording). They never overwrite a finished plain-English file.
After they run, rewrite each `.technical.md` into its final name (without `.technical`) in simple English with technical understanding:
short sentences, class/method/thread names in backticks, the exact condition, the concrete fix, `FileName.kt:line` locations;
rows, IDs, marks and order identical; verify row counts match. Read the merged report once as the author would and make sure the
verdict matches Step 2 (the script's verdict is only a suggestion).

## Step 4 - Hand-off
Tell the user (in their language, short): the file paths (review-points table first), counts per label, the single highest-value fix, what was not verified or not measured.
Offer (do not do): PR comment text for them to post, or starting fixes.

## Severity and forma
Labels `MAJOR`, `MEDIUM`, `MINOR` as in `references/severity.md`. Finding block format: `references/finding-format.md`. Layout: `references/report-template.md`.

## References
- `references/kotlin-migration.md`: Kotlin migration (PR #1152, #1174, #1175; open when written): gates and commands, visibility and compatibility rules, review checklist after the merge. Read per Step 0.
- `references/severity.md`, `finding-format.md`, `report-template.md`, `false-positives.md`, `known-open-risks.md`: see their use above.

## Keeping the suite curren
A review that teaches something new (bug class, false positive, threshold) goes into the matching phase skill's `references/` with its PR or ticket as evidence.
`references/known-open-risks.md` is dated; re-verify in code before use.
