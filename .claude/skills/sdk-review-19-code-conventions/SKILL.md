---
name: sdk-review-19-code-conventions
description: Check that NEW code in a CleverTap Android SDK change follows the code style, naming and file conventions of THIS SDK (not generic rules) - Kotlin for new files, file name equals main type, no `I`/`Pt`/`m` prefixes, UPPER_SNAKE constants, SDK Logger instead of `Log.*`, `internal` by default, `ct_`/`pt_` resource prefixes, backtick test names in `FooTest.kt`, no wildcard imports, KDoc on new public API, Java/Kotlin interop names (`@JvmStatic`, `@file:JvmName`), `type(SDK-1234): text` commit and PR titles. Use as phase 19 of a full PR review, or when the user asks about style, naming, conventions, "does this match our code", file or package layout, or a Java-to-Kotlin port, even if the PR looks fine.
---

# Phase 19 - Code style, naming and file conventions of THIS SDK

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). Also works alone:
`/sdk-review-19-code-conventions <PR# | base..head>`.

Goal: new code must look like the code around it and like the dominant SDK convention. This phase is about consistency and about public names that are hard to change later. It is NOT about taste, and NOT about old code.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and
`gh pr view <N> --comments`, then `git fetch origin <headRefName>` and `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read with `git show <sha>:path`.

**Read `references/conventions.md` (the mined numbers) and `references/checklist.md` before starting, and `references/false-positives.md` before reporting.**

## Method
1. **Learn the neighbours first.** For every touched package open 2 sibling files (and the touched file on the base). Write down: language, type and test naming, logger, visibility, comment style. The neighbours decide ties.
2. **Run `bash .claude/skills/sdk-review-19-code-conventions/scripts/conventions_scan.sh <base> <head>`** from the SDK repo root. It scans only ADDED lines and ADDED files and prints `label | file:line | text`. A hit is a lead. Open every hit and judge it.
3. **New code must match the dominant SDK convention** (`conventions.md`, column "New code should"). Highlights:
   Kotlin for new files; file name = main type; no `CT`/`Pt`/`I` prefix on internal types; no `m` prefix; `UPPER_SNAKE` constants; SDK logger with account id, never `Log.*`;
   `internal` by default; `@WorkerThread` on disk/DB/network; `ct_`/`pt_` on new drawables and strings; `FooTest.kt` with backtick sentence names; no wildcard imports; KDoc on new public API.
4. **Do NOT flag untouched legacy code.** Only lines the PR adds or changes. A new member in a legacy file that matches that file is correct. A Java-to-Kotlin port keeps names on purpose. See `false-positives.md`.
5. **Public names and interop (the only place for MEDIUM).** For every new or changed public/protected signature in a module, check the name now: spelling, tense, prefix like the neighbours, `@JvmStatic`/`@JvmOverloads`/`@file:JvmName`, `isX` property accessors for Java, `@RestrictTo` or `internal` when the type is not API. Released names cannot be fixed later without a break. Phase 5 owns the binary-compatibility verdict; Phase 9 owns changelog and deprecation rules. Point to them, do not repeat.
6. **Commit and PR title.** `type(SDK-1234): sentence`, usually one line (recommended in `AGENTS.md`; no CI enforces it; `conventions.md` section 15). Check by hand; the scan does not judge commits.
7. Apply the verification protocol below. For each finding give the measured SDK share from `conventions.md` as evidence ("12 of 702 Java fields use `m`").

## Two states: develop today and after the Kotlin migration
the Kotlin migration (Kotlin migration, not merged yet) changes the rules below. Detect the state first: does `clevertap-core/api/clevertap-core.api` exist, or does `explicitApi` appear in `gradle-scripts/commons.gradle`? Say which state you judged against.
- **On `develop` today:** Kotlin is the choice for new files, no `explicitApi`, `public` is the Kotlin default, no `ktfmt`, no API dump.
- **After the Kotlin migration (or on a branch based on it):** `explicitApi()` is on (every public declaration needs an explicit visibility and return type); `internal` is also `@RestrictTo(LIBRARY_GROUP)` (`apiInteropCheck` fails otherwise); tests use `kotlin.test` (Hamcrest only for `samePropertyValuesAs`); `ktfmt` formats Kotlin (Phase 22). Do not add new Java files: the branch keeps a small set of Java files (public listener interfaces, receivers, `CTWorkManagerAccessor.java`).
- A PR based on the migration branch is judged against the branch conventions. Read `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.

## Severity for this phase
- MINOR: almost everything here: file/class name mismatch, prefix or suffix, constant case, `Log.*`, wildcard import, missing KDoc, test name style, resource prefix, `Java` file where Kotlin is expected, commit/PR title style.
- MEDIUM: ONLY a public API name or interop shape that is hard to change after release (wrong spelling or prefix on a public name, missing `@JvmStatic`/`@file:JvmName`/`@JvmOverloads` that makes Java or hybrid callers break or look wrong, an `isX` accessor that gives the wrong Java name, an internal class that becomes public API because `internal`/`@RestrictTo` is missing), or a JVM name clash.
- MAJOR: never, unless the change renames or removes an already released public class/method or changes an existing JVM name (that breaks integrators). Then say which released version had the old name.
- Unsure between two labels: take the lower one and say what evidence would raise it. A violation whose neighbours do the same is PRE-EXISTING or dropped.

## Do not report
- Anything in `references/false-positives.md`: legacy code, matching the neighbour, ports/renames, wire-format names, tooling that does not exist on `develop` today (ktlint, `.editorconfig`; `ktfmt` exists only after the Kotlin migration, see Phase 22), line length and other layout (Phase 22 owns it), `public` by Kotlin default, generated or copied code, `sample/`.
- Taste that no SDK convention backs (for example "I prefer `Repository` over `Repo`"; both exist).
- Anything another phase owns: threading (2, 3), size and dependencies (8), changelog and release (9), PII in logs (18). Mention and point to that phase.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path`) around the cited lines and quote the real code. Read the neighbours too.
2. **Name the condition.** State the exact convention and the measured SDK share that the new code breaks. No measured convention = no finding.
3. **Base check.** If the same pattern is on the base (or the file is a port/rename), label it `PRE-EXISTING` (never above MINOR, never blocks).
4. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
5. **Refutation pass.** Does the neighbour file do the same? Is the name fixed by a server key, an Android API or an override? Is the file in `sample/` or generated? Is the tool's own config relaxed (detekt `ignoreFailures`)? Narrow or drop.
6. **Severity** follows the table above. Unsure: lower.
7. **Be honest about limits.** What you could not run (detekt, checkstyle, a build, hybrid callers) goes under Not verified.

## Output: findings file
Write `phase-19-code-conventions.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. Right after the `Ref:` line put a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 19 - Code conventions
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read, neighbours read, scan run yes/no>

### [P19-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words; the SDK convention and its measured share (for example "constants are UPPER_SNAKE in 330 of 330 Kotlin cases")
- **Scenario:** who is hurt later (next reader, integrator calling from Java, host app resource clash) -> what breaks or confuses
- **Fix:** smallest correct change, code
- **Test:** how to check (scan label gone, Java call site compiles, `./gradlew detekt` or `Checkstyle` on the file); or "none needed" for style
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs detekt/checkstyle/build/hybrid check, and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. Every sentence in Not verified and Dropped is short plain English that says how to check it.
After writing, print a 5-line summary in chat (counts per label, top finding, what was not verified). Reply in the user's language, short.
Language: plain simple English, technical names in backticks, no local paths or personal data.

## Web best practices behind this phase (checked 2026-12-02)
The SDK convention wins over these when they differ; they decide only where the SDK has no convention.
- Kotlin coding conventions: https://kotlinlang.org/docs/coding-conventions.html (file = class name, lowercase packages, `UPPER_SNAKE` constants, `_backing` property, backtick test names allowed, explicit visibility and KDoc for library public API).
- Android Kotlin style guide: https://developer.android.com/kotlin/style-guide (100 columns, no wildcard imports, no `m`/`s` prefixes, ASCII-sorted imports, no spaces in function names; the SDK differs on line length and test names).
- Google Java Style Guide: https://google.github.io/styleguide/javaguide.html (no wildcard imports, `@Override` always, Javadoc on visible members, 100 columns).
- AOSP code style (the source of the `m`/`s` prefix, which the SDK mostly does not use): https://source.android.com/docs/setup/contribute/code-style
- Android API guidelines (no `Impl` in public names, acronyms as words, `@JvmField`/`@JvmStatic` on companion members): https://android.googlesource.com/platform/developers/docs/+/refs/heads/main/api-guidelines/index.md
- Kotlin from Java (`@JvmName`, `@file:JvmName`, `@JvmStatic`, `@JvmOverloads`, `isX` accessors): https://kotlinlang.org/docs/java-to-kotlin-interop.html
- detekt naming rules and defaults (the SDK config copies them): https://detekt.dev/docs/rules/naming/
