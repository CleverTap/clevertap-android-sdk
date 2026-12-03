---
name: sdk-review-21-architecture-maintainability
description: Architecture, design and maintainability review of a CleverTap Android SDK change. Judges only what the DIFF adds - new package-to-package imports that go the wrong way or form cycles, add-on modules (pushtemplates, geofence, hms) reaching into core internals, god-class and long-method growth (CleverTapAPI, AnalyticsManager, InAppController, CleverTapFactory.getCoreState), new static or singleton mutable state in per-account code, hidden dependencies that block testing (static instance lookups, wall clock, new threads), public surface leaking internals, copy-paste, dead code, deprecation and TODO debt, Java-to-Kotlin port-first consistency, and change amplification. Runs arch_scan.sh and import_graph.py for real numbers. Use when the user asks about design, layering, 'is this the right place for this code', coupling, god class, refactor, singleton, testability, tech debt, maintainability, or as phase 21 of a full PR review, even if they only say 'check the structure of PR 1234'.
---

# Phase 21 - Architecture, design and maintainability

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-21-architecture-maintainability <PR# | base..head>`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting and `references/false-positives.md` before reporting.**

## Two states: develop today and after the Kotlin migration
The size numbers in this skill (`CleverTapAPI.java` 4,000+ lines, 168 Java files in core main) describe `develop` today. the Kotlin migration (Kotlin migration, not merged yet) turns them into Kotlin (`CleverTapAPI.kt`) and keeps only a small set of Java files in main (listener interfaces, receivers, `CTWorkManagerAccessor.java`). Detect the state (`clevertap-core/api/clevertap-core.api` exists, or `explicitApi` in `gradle-scripts/commons.gradle`) and re-run the scripts for numbers. On the migration line:
- Kotlin `internal` is per module, so a member that another module (pushtemplates, geofence, hms) calls must be `public` + `@RestrictTo(LIBRARY_GROUP)`. Every other `internal` also carries `@RestrictTo(LIBRARY_GROUP)` (checked by `apiInteropCheck`).
- New public surface shows up in `<module>/api/<module>.api`; a new line there needs a reason (Phase 20).
- A port PR stays language-only (H1 below); the layout rules are in `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## The one rule: judge the DIFF, not the legacy
This SDK has old, big, tangled parts (`CleverTapAPI.java` 4,000+ lines on `develop` today, `CleverTapAPI.kt` after the Kotlin migration; one big import cycle). Reporting that is noise. Report only:
1. What the PR **adds or worsens** (a new edge, a bigger method, a new static field, a new copy of existing code).
2. A design choice that makes a **known bug class** easier to repeat (cite the Phase 0 family id, for example `F-CHECK-THEN-CREATE`, `F-SHARED-COLLECTION`, `F-PERSIST-ORDER`, `F-ROUNDTRIP`).
3. What the PR **could easily have done better** in the same place (a clean seam was available) and the cost of fixing it later.
Existing problems that the diff only touches go under `PRE-EXISTING` (never above MINOR here) or in `## Dropped / narrowed`.
Ask first "is this worth a reviewer's time on this PR?". A style opinion with no cost to integrators or maintainers is not a finding.

## Method (five passes)
1. **Run the scripts** from the repo root (read-only; around 10-20 s):
   `bash <skill>/scripts/arch_scan.sh <base> <head>` and, for just the graph, `python3 -I <skill>/scripts/import_graph.py --diff <base> <head>`
   (`--full` prints the whole-repo graph). Treat every hit as a hypothesis; open the code.
2. **Layering and dependency direction.** For each new package edge: is it allowed by the direction rules in `references/checklist.md` section A?
   Plumbing (`db`, `network`, `validation`, `utils`, `cryption`, `task`, `events`) must not import feature packages (`inapp`, `inbox`, `variables`, `product_config`, `displayunits`, `pushnotification`).
   Add-on modules must use the narrow, public part of core. Ask: could an interface or a value type in a lower package remove the edge?
3. **Wiring and state ownership.** New collaborators must be built in `CleverTapFactory.getCoreState` and passed by constructor (`CoreState` holds them),
   not fetched with `CleverTapAPI.instanceWithConfig(...)`, `CleverTapInstanceStore`, or a new `object`. For each new field or `object` property:
   who owns it, per account or per process, who writes, who reads (the thread table lives in Phase 2; here the question is "is this the right owner").
4. **Size and responsibility.** Compare big files and touched methods before and after (section 2 and 6 of the scan). A method that crosses about 60 lines or cyclomatic complexity 15 because of this PR,
   or a god class (`CleverTapAPI`, `AnalyticsManager`, `InAppController`, `PushProviders`, `CleverTapFactory`) that grows by a new responsibility, is a finding.
   A small pure addition to a big file is not; the question is whether a new class would have been the natural home.
5. **Public surface, duplication, debt.** New public classes or methods in core without `internal` or `@RestrictTo` (after the Kotlin migration `explicitApi()` forces the modifier to be written, and `internal` also needs `@RestrictTo`); a second copy of existing logic (scan section 7, then `grep` the repo);
   added `@Deprecated`, `TODO`, dead parameters; a Java-to-Kotlin port that also refactors (mixed diff, cannot be checked for equivalence).

## Testability probes (ask for each new class)
Can a unit test build it with plain constructor arguments? Does it need `Context`, a static call, `System.currentTimeMillis()`, `new Thread`, or the real executors?
The SDK has the seams: `Clock` (`clevertap-core/.../utils/Clock`), `CTExecutors` (with `MockCTExecutors` in the core unit tests), `StoreRegistry`, `ICTPreference`, `DispatcherProvider`. New code that bypasses them is a finding (MINOR, MEDIUM if it hides a race or clock bug).

## Severity for this phase (design is judged by cost to integrators and maintainers)
- MEDIUM: new circular or two-way package dependency; a new edge from plumbing into a feature package; an add-on module importing core internals that are not meant to be public; new static or `object` mutable state in a per-account class (two accounts share it);
  new god-class growth (a new responsibility, or a method pushed past the limits); new public surface that leaks internals (hybrid wrappers and apps can now depend on it, and removing it later is a breaking change);
  a design choice that makes a known bug class easier, labelled with the family id (a new `lazy` default plus setter = `F-CHECK-THEN-CREATE`).
- MINOR: duplication or a long method added; a hidden dependency that only hurts tests; new `TODO` or `@Deprecated` with no plan; dead code; naming of an abstraction; Kotlin `object` for stateless helpers that could be injected.
- MAJOR: not used by this phase. If a design problem is a live bug (data loss, crash), report it under the specialist phase and cross-reference.
- Pre-existing structure found on the way: `PRE-EXISTING` and at most MINOR.
- Product or roadmap choices ("should this live in a new module?"): `QUESTION`, not a finding.

## Do not report
Read `references/false-positives.md`: accepted legacy structure, port-first Kotlin that mirrors Java on purpose, generated code, tests and sample app, `internal object` stateless helpers.

## Verification protocol (every candidate)
1. **Read, do not infer.** Open the file at the head commit around the cited lines and quote the real code. A scan hit is a hint, not proof.
2. **Name the cost.** Finish the sentence "Because of this, a maintainer or integrator will ..." (copy the same bug into a second place, need two files changed for one rule, be unable to test X, be broken by a rename). No cost, no finding.
3. **Base check.** If the same structure exists on the base, label it `PRE-EXISTING`.
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Is there already an interface, a factory entry, an `internal` modifier, a `@RestrictTo`, or a test that makes the worry moot? Is the "duplicate" really identical (same edge cases)?
6. **Smallest fix.** Offer the smallest change that removes the cost (move one method, pass one parameter, add `internal`). Do not demand a redesign in a bug-fix PR; say "follow-up ticket" when the cleanup is large.
7. **Be honest about limits.** The scripts are text-based heuristics (see Not verified in the output file).

## Output: findings file
Write `phase-21-architecture-maintainability.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout,
because the main skill merges it by machine. Right after the `Ref:` line put a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 21 - Architecture, design and maintainability
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, scripts run, files read>

### [P21-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines; for a graph finding quote the import line and the rule it breaks)
- **Why it is a problem:** plain words, with the numbers (lines before -> after, edge counts) and the cost to a maintainer or integrator
- **Scenario:** the concrete next change or bug this structure invites: "the next person adding X must touch A, B and C" or "two accounts share this field"
- **Fix:** smallest correct change, code (an interface, a constructor parameter, `internal`, moving a method)
- **Test:** sketch naming real classes (for a seam: the unit test that becomes possible); for a graph rule, the `import_graph.py --diff` line that must be gone
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <the scripts are text heuristics; what needs a Kotlin-aware tool (detekt, an IDE call graph), a full build (R8 and `internal` visibility from other modules) ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
Finding ids are `P21-1`, `P21-2`, ... No findings still gets a file: "No findings", plus Scope checked and Not verified.
After writing, print a 5-line summary in chat (counts per label, top finding, key numbers from the scan, what was not verified). Reply in the user's language, short.

## Files in this skill
- `references/checklist.md`: layering rules, wiring rules, size limits, testability, surface, Java-to-Kotlin, debt; current SDK numbers and web sources.
- `references/false-positives.md`: what looks wrong but is accepted here.
- `scripts/arch_scan.sh <base> [head]`: the mechanical pass (imports, size growth, statics, singletons, hidden dependencies, public surface, long methods, copy-paste hints, change amplification).
- `scripts/import_graph.py --full | --diff <base> [head]`: package and module import graph, cycles (strongly connected sets), direction rules, add-on module edges; `--json` for machines.
