---
name: sdk-review-20-docs-api-design
description: Review a CleverTap Android SDK change for documentation and public API design: Javadoc/KDoc on new public methods, listeners and config options (thread, nullability, units, error behaviour), @since and deprecation docs with a named replacement, ergonomic and consistent naming (set vs add listener, callback vs return, nullable vs empty), Java and Kotlin friendliness (@JvmStatic, @JvmOverloads, defaults), no leaked internal or third-party types, safe defaults, opt-in for risky behaviour, names that cannot be changed later, docs/ and templates/ and README code samples that must compile against the real API, changelog wording for integrators, sample app updated, and error or log messages that tell the integrator what to do. Use when the user asks about docs, API design, naming, public surface, developer experience, samples, or as phase 20 of a full PR review, even when the PR only adds one public method or changes a markdown file.
---

# Phase 20 - Documentation and public API design

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-20-docs-api-design <PR# | base..head>`.

The `public-api-check` and `proguard-and-shrinking-check` skills own binary/source compatibility of signatures and R8. Phase 9 owns the changelog flow (`templates/` vs `docs/`) and release hygiene.
This phase owns: is the new public API well named, well documented and easy to use, and do the docs and samples tell the truth.
If a point belongs to those skills or to Phase 9, write one line and point there; do not duplicate the finding.

## Two states: develop today and after the Kotlin migration
the Kotlin migration changes how the public surface is found. Detect the state (`clevertap-core/api/clevertap-core.api` exists, or `explicitApi` in `gradle-scripts/commons.gradle`).
- **On `develop` today:** no API dump. Find the public surface by reading the diff (step 2). `@RestrictTo` counts below are a `develop` snapshot.
- **After the Kotlin migration (or a PR based on it):** `<module>/api/<module>.api` is the public surface. Read its diff first: every added line is new API to review for name, docs and Java friendliness, every removed line is a break (Phase 9 owns the verdict). `explicitApi()` makes the modifier and return type explicit, but it does not write KDoc: still check new public members. `@RestrictTo` members are not in the dump but stay callable (lint-only), so a new one is still a design decision.
- **Parameter types:** a public method that takes `ArrayList`/`HashMap` should take `List`/`Map`; the old signature stays as `@Deprecated(level = DeprecationLevel.HIDDEN)` bridge with the old descriptor (the collection-parameter change). Check the dump keeps both lines, and that the new type is documented (is the argument copied or kept?).
- Docs and `docs/UPGRADING_TO_9.0.0.md` (source `templates/UPGRADING_TO_9.0.0.md`, the migration review fixes) must list public API changes; see `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files`
and `gh pr view <N> --comments`, then `git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`.
Read-only: never post to the PR, never edit tracked files, never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Run the scan first.** `bash .claude/skills/sdk-review-20-docs-api-design/scripts/docs_scan.sh <base> <head>` from the repo root lists: new public declarations with no doc comment, new `@Deprecated` with no replacement, `Object` / `Map<String, Object>` additions, doc code blocks that call methods which do not exist, TODO in docs, and the docs/templates flow. Hits are hypotheses. Open each one.
2. **Find the public surface of the diff.** A declaration is public API only if a developer outside the SDK can call it: `public`/`protected` Java, Kotlin without `internal`/`private`, not `@RestrictTo`, not in a package-private class (after the Kotlin migration: listed in `<module>/api/<module>.api`). `@RestrictTo` (about 100 uses) and `internal` are not public API (see false positives). Hybrid wrappers (RN, Flutter, Cordova, Unity) also call these methods; treat them as real users.
3. **Docs on each new public member (A).** Needs: one-sentence summary, `@param` for non-obvious params (units: ms, seconds, dp, bytes), `@return` meaning including when it is null or empty, thread note ("any thread", "main thread", "returns on main thread", "do not call on main thread"), error behaviour (silent, logged, callback error, throws), `@since` for a new member in a minor release, `{@link}` to the related method. Annotation `@WorkerThread`/`@MainThread`/`@AnyThread` counts as a thread note (350 uses today).
4. **Design of each new public name or signature (B).** Ask: can this name or default be changed later without breaking developers? If not, it needs the most care (MEDIUM/MAJOR). Compare with the existing pattern for the same job (`checklist.md` section B lists today's patterns). A new pattern is allowed only with a reason.
5. **Deprecations.** Java: `@Deprecated` plus Javadoc `@deprecated Use {@link X#y} instead`. Kotlin: `@Deprecated("...", ReplaceWith("..."))`. Minor or major release only, and a changelog line. Do not demand `ReplaceWith` in Java files.
6. **Defaults and risk.** A new default that changes what an existing app does is a behaviour change: it needs an opt-in or a changelog "Behavior Changes" line, and a documented way back.
7. **Project docs (C).** For every touched `docs/*.md`, `templates/*.md`, README: do code blocks compile against the real signatures (names, argument count, nullability, Java vs Kotlin property access), do versions and Gradle lines match, are removed or renamed APIs still shown. Source of truth is `templates/`; `docs/` is generated by `copyTemplates` (Phase 9 handles the overwrite trap). New user feature: docs line plus sample usage in `sample/`.
8. **Developer experience (D).** For each new failure path: does the log or error say what is wrong and what to do ("AccountID missing in AndroidManifest.xml: add `CLEVERTAP_ACCOUNT_ID`")? Is misconfiguration found at init, not minutes later? Silent `return null` after only an `info` log on a `@NonNull`-annotated input is a DX problem.
9. **Refutation pass.** Is the declaration really public? Is the doc on the interface or the super class (Javadoc inherits)? Is the class `@RestrictTo`? Is the thing legacy and untouched? Did the author put the doc in the changelog or in `docs/` instead of Javadoc (then say so, MINOR)?

## Severity for this phase
- MAJOR: a new public name, enum value, constant, payload key or default that clearly cannot be changed later and is wrong or ambiguous (for example a `get...` method that subscribes, a boolean with inverted meaning); a public API that exposes an internal or third-party type (Glide, Media3, WorkManager, Firebase) in its signature; a new default that silently changes behaviour for every integrator with no opt-in and no changelog.
- MEDIUM: new public API with no doc comment and no thread/nullability note (when the behaviour is not obvious); a new pattern that contradicts the existing one for the same job (second callback style, `set` listener that silently replaces when siblings use `add`); docs that mislead integrators or contradict the code; sample code in docs or Javadoc that does not compile; `@Deprecated` with no replacement named; removal of docs for a still-supported API; log or error that gives the integrator no way to fix the problem for a likely misconfiguration; risky behaviour with no opt-in flag.
- MINOR: missing `@since`, missing `@param`/`@return` where obvious, wording, naming style that is only slightly off, Kotlin default arguments without `@JvmOverloads` where Java callers exist (MEDIUM if the public Java overload set shrinks), docs example that compiles but teaches a bad habit, stale version number in a doc table, missing sample update.
- Unsure between two labels: take the lower and write what evidence would raise it. New undocumented public method whose behaviour is obvious from its name = MINOR.

## Do not report
See `references/false-positives.md`. Short list: legacy undocumented API that the diff does not touch; internal/`@RestrictTo`/`internal` members; `docs/` differing from `templates/` only because of placeholders; Kotlin property getters shown as `getX()` in Java samples; ISO dates or `Unreleased` in the changelog.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code. Read the whole class and the callers (`grep -rn`), not just the hunk.
2. **Name the condition.** A finding needs the exact situation: which integrator, which call, what they will think or do wrong. If you cannot state it, it is not a finding.
3. **Base check.** If the same API or doc exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Try to break your own claim (inherited Javadoc, `@RestrictTo`, annotation instead of prose, doc in another file). Narrow or drop.
6. **Compile the sample.** For a doc or Javadoc snippet claimed wrong, check each call against the real signature with `grep -n` (name, arity, types). Say "not compiled" if you did not build it.
7. **Be honest about limits.** Anything you could not run (sample app build, Dokka output, hybrid wrapper) goes under Not verified.

## Output: findings file
Write `phase-20-docs-api-design.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. Right after the `Ref:` line put a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 20 - Documentation and public API design
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P20-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** integrator action -> what they read or call -> wrong result or confusion
- **Fix:** smallest correct change, code (the exact Javadoc text or the renamed signature)
- **Test:** how to prove it (a doc snippet compiled in `sample/`, a unit test of the default, a Javadoc build)
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a sample build, Dokka/Javadoc run, a hybrid wrapper, ...>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat (counts per label, top finding, what was not verified). Reply in the user's language, short.

## Questions, not findings
Naming taste, adopting an API dump tool (on `develop` today; the Kotlin migration adds one), adding `@since` everywhere, a Kotlin-first redesign: phrase as a QUESTION to the author with MINOR at most.
