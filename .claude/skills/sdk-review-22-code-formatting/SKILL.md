---
name: sdk-review-22-code-formatting
description: Phase 22 of a CleverTap Android SDK PR review - pure FORMATTING of the lines a PR adds, kept separate from naming. Checks indentation, line length (120), braces and spacing, blank lines, import order and wildcard imports, annotation placement, trailing commas, string templates, line wrapping, KDoc/Javadoc layout, trailing whitespace, tabs, end-of-file newline, line endings, Kotlin vs Java layout, XML/gradle indentation and markdown/changelog table layout. Compares against the style the SDK really uses (mined with counts), runs the repo's detekt and checkstyle on a clean clone and diffs per-rule counts, scans added lines with a script, and can write an optional suggestion patch. Use when the user says "format", "style", "indent", "line length", "ktlint", "spotless", "import order", "trailing whitespace", "is the formatting ok", or as phase 22 of a full PR review. Names and file/package conventions belong to Phase 19 (sdk-review-19-code-conventions), not here.
---

# Phase 22 - Code formatting of changed lines

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite. Works alone: `/sdk-review-22-code-formatting <PR# | branch | base..head>`.
**Scope:** how added lines LOOK. Not what they are called. For names, file names, package layout and other conventions use Phase 19 (`sdk-review-19-code-conventions`). For "formatting-only noise mixed with logic" Phase 17 gives the first hint; this phase measures it.

**Read `references/formatting-rules.md` (the SDK's real rules) and `references/false-positives.md` before reporting. Use `references/checklist.md` while reading the diff. Web background: `references/web-sources.md`.**

## Hard rules (safety)
1. Run tools only in a **clean clone** (never the user's dirty tree, never a git worktree). If tracked files are modified: stop and ask.
2. **Never edit tracked files and never apply a format patch.** The optional patch is written to the run folder only.
3. **Never flag untouched lines.** Only lines ADDED in `base...head`. A legacy line that merely sits next to an added line is not a finding.
4. Read-only toward GitHub. No local paths or scratch folders in the report body (use `<repo>`, `<tools-dir>`).
5. Download tools only from Maven Central, only into the scratch folder, and check the SHA-256 against the `.sha256` file next to the jar.

## The honest picture (what this repo enforces)
Two states. Detect which one the PR is judged in (`gradle-scripts/ktfmt.gradle` exists, or `./gradlew tasks --all` lists `ktfmtCheck`) and write it at the top of the report. Never delete the `develop` facts: they stay true until the Kotlin migration is merged.

**State A - `develop` today.** There is **no formatter and no `.editorconfig`** in the repo. Nothing fails CI on formatting. So the SDK's style is a habit (IntelliJ defaults, 4 spaces, 120 columns), not a rule. Report what the habit and the configured limits say; do not invent a stricter style (for example do not demand `ktfmt`, 2-space or 100 columns).

**State B - after the Kotlin migration (Kotlin migration, not merged yet), or a PR based on `feat/kotlin-migration`.** `ktfmt` is the one Kotlin formatter (`gradle-scripts/ktfmt.gradle`: `kotlinLangStyle()`, `maxWidth = 120`, 4-space indent). `./gradlew ktfmtCheck` runs in CI and fails on an unformatted `.kt` file; `./gradlew ktfmtFormat` fixes it. An opt-in pre-commit hook (`.githooks/pre-commit`, installed with `./gradlew installGitHooks`) formats staged files. Still no `.editorconfig`. For a Kotlin file the rule is "`ktfmtCheck` is green", not habit: a hand-formatted line that ktfmt would change is a real CI failure, so report it (MINOR, it is auto-fixable; say "run `ktfmtFormat`"). Do not report a layout that ktfmt itself produces, even if it looks odd (it never splits string literals). Details: `.claude/skills/sdk-pr-review/references/kotlin-migration.md`.
- State A: `detekt` 1.23.4: `allRules = true`, `ignoreFailures = true`, no baseline, **no `detekt-formatting` plugin**. Format-related rules that really report: `MaxLineLength` (120), `NewLineAtEndOfFile`, `BracesOnIfStatements`, `BracesOnWhenStatements`, `CascadingCallWrapping`, `MultilineRawStringIndentation`, `WildcardImport`. It cannot fail the build.
- `checkstyle` 7.8.1 (task `Checkstyle`, Java under `src/main/java` only): `ignoreFailures true`, so it also cannot fail the build. Format-related: `AvoidStarImport`, `UnusedImports`, `WhitespaceAfter` (comma, semicolon), `OneStatementPerLine`.
- State A, absent: `ktfmtCheck`, `spotlessCheck`, `ktlintCheck`, any `.editorconfig`, `.gitattributes`, tracked `.idea/codeStyles`.
- State A: because tools cannot fail, "formatting breaks CI" is almost never true. Say so when you downgrade.
- State B: `detektRelease` fails on any finding that is not in `<module>/detekt-baseline-release.xml` (`ignoreFailures = false`, `allRules = false`); its `MaxLineLength` is 150, ktfmt's width is 120, so ktfmt is the stricter one. A line over 150 that ktfmt left alone is a long string literal. `checkstyle` still covers Java only.

## Inputs
`<PR number | branch | base..head>`, optional `--run-dir <dir>`. Needs `git`, `python3`, JDK 17+ (only for tools). For a PR number get `headRefOid` and `baseRefName` with `gh pr view` and check out `headRefOid` in a clean clone.

## Method

### Step 1 - Scan the added lines (fast, no Gradle)
```bash
bash <repo>/.claude/skills/sdk-review-22-code-formatting/scripts/format_scan.sh <base> <head> [--limit 120] [--summary] > <run-dir>/phase-22-scan.txt
```
It reads only `+` lines of `git diff -U0 base...head` and prints `check | file:line | text`. Checks: `tab`, `trailing-ws`, `whitespace-only-line`, `crlf`, `no-eof-newline`, `extra-eof-blank`, `line-length>N`, `wildcard-import` (main code only), `semicolon-import`, `import-order` (only if the file was sorted on base), `double-blank-line`, `no-space-after-keyword`, `no-space-after-comma` (main code), `brace-on-own-line`, `else-on-new-line` (Java), `no-braces-oneline` (Java), `no-braces-next-line` / `misleading-indent`, `xml-indent-not-4`, `gradle-indent-not-4`, `md-table-columns`.
A hit is a **lead, not a finding**. Open the file at the head commit and judge it (references/false-positives.md).
Tested on the 40 and 100 latest commits of the release branch: about 11 and 15 check kinds fire, and the remaining false positives are listed in `references/false-positives.md`.

### Step 2 - Run the repo's own tools, compare with base (only if the PR touches `.kt`/`.java`)
In a clean clone at head and another at base (or the same clone, one commit at a time):
```bash
./gradlew :clevertap-<m>:detekt :clevertap-<m>:Checkstyle --continue
```
Both are quick (about 10 s warm). Reports: `<module>/build/reports/detekt/detekt.md` (`### style, MaxLineLength (524)` headings carry the per-rule count; each bullet is `path:line:col`) and `<module>/build/reports/checkstyle/checkstyle-<module>.html`.
Method: per-rule count at base vs head. Then keep only findings whose `path:line` is an ADDED line (use the scan's line numbers or `git diff -U0`). Report the rule id and the count, never the total ("2054 findings" proves nothing).
State A: do not trust a green exit code (both tools are set to ignore failures). `lint` has no formatting rules worth reporting. Do not run `ktfmtCheck`/`spotlessCheck` - they do not exist on `develop` today.
State B: also run `./gradlew :clevertap-<m>:ktfmtCheck :clevertap-<m>:detektRelease` (a red exit code is real here) and list the files `ktfmtCheck` names that the PR touches.
`checkstyle` `FinalParameters`/`FinalLocalVariable` (5082 violations on base in `core`) and `JavadocMethod` (646) are not formatting findings here: ignore them (naming/doc phases own the rest).

### Step 3 - Read the diff for what no tool checks
Use `references/checklist.md`. Typical manual items: continuation indent, lambda layout, wrapped parameter lists, KDoc layout, annotation placement, trailing commas, `when` branch alignment, string templates, blank lines between members, a formatting-only hunk hiding a logic change.
Compare with the neighbouring code in the same file: **match the file**. A new function in a file that uses a different habit follows the file.

### Step 4 - Mixed noise check
Count added/removed lines that change only whitespace: `git diff -w --stat base...head` vs `git diff --stat base...head`. If a file's `-w` diff is far smaller (rule of thumb: over 30% of its changed lines are whitespace-only, and the file also has logic changes), report one MINOR "formatting noise inside a logic PR" and advise to split it into a separate commit. A pure-format PR that says so in its title is fine.
Also check that the formatting change did not hide logic: `git diff -w` must show the real change; review that smaller diff.

### Step 5 - Optional suggestion patch
```bash
bash <repo>/.claude/skills/sdk-review-22-code-formatting/scripts/suggest_format_patch.sh <base> <head> <run-dir>/phase-22-suggested-format.patch --tools-dir <tools-dir>
```
Needs the two jars (Maven Central, verified): `com.facebook:ktfmt:0.64` (`ktfmt-0.64-with-dependencies.jar`, sha256 `5b3d5286...01f2`) and `com.google.googlejavaformat:google-java-format:1.28.0` (`-all-deps.jar`, sha256 `32342e7c...c735`). Practical on macOS with JDK 21 (3 s for a 3-commit range). It formats a **temp copy**, keeps only hunks that overlap added lines, and writes a patch. Kotlin: `ktfmt --kotlinlang-style` with `max_line_length = 120`, `indent_size = 4` through a temp `.editorconfig`. Java: `--aosp` (4 spaces, but 100 columns, which cannot be changed) with `--lines` so only added ranges are touched.
State B: skip this step; `./gradlew ktfmtFormat` is the real fix, so suggest that instead of a patch. State A: **it is a suggestion in a style the repo does not use.** About 17% of existing Kotlin lines would change under ktfmt (13 files sampled), mostly KDoc re-wrapping and argument layout; Java `--aosp` re-wraps comments at 100 columns. Offer only hunks that fix a real finding. Label the patch "suggestion, style: ktfmt kotlinlang 120 / gjf aosp". Never apply it. If `java` or a jar is missing, say "suggestion patch not produced" in Not verified.

### Step 6 - Verify, then write
Verification protocol:
1. Real source: open each hit at the head commit; quote the line.
2. Name the rule: SDK habit with its % (from `formatting-rules.md`) or a configured tool rule.
3. Base check: was the same line/rule already like this on base or in the same file? Then `PRE-EXISTING` or drop.
4. Refutation: is it generated, a raw string, a URL, a test payload, or port-first Kotlin? Then drop.
5. Severity (below). Unsure: take the lower.
6. Honest Not verified list.

## Severity (formatting is not user impact)
- **MINOR** always, by default: tabs, trailing whitespace, line length over 120, wildcard imports in main code, import order, blank-line and spacing issues, missing EOF newline, XML/gradle/markdown layout, noise inside a logic PR.
- **MEDIUM** only when formatting breaks the build or hides logic: a misleading indent where a second statement looks like part of a braceless `if`/`else`/`for`/`while` (Java `if (x) a(); b();` on lines indented as one block), a mixed whitespace reformat that makes a logic change unreviewable, a markdown/changelog table that breaks rendering of a release note, a `\r\n` or tab that makes a script or properties file fail to parse. Name the exact failure.
- Never MAJOR. Never flag legacy lines. Never flag a style the repo does not use (2-space, 100 columns, `final` parameters, one-class-per-file) as a violation.
- State A: tools that report in CI are `ignoreFailures`, so "checkstyle/detekt fails the build" is wrong. State B: `ktfmtCheck` and `detektRelease` do fail the build; a Kotlin file that fails `ktfmtCheck` blocks merge (still MINOR for the reader, but say it is a CI failure).
- A PR that mass-reformats files with ktfmt is expected on the migration line; pure-format commits can be listed in `.git-blame-ignore-revs`.

## Output: findings file
Write `phase-22-code-formatting.md` into the run folder (default `~/Desktop/pr-<N>/`). Finding format is `references/finding-format.md`; ids `P22-<k>`. Right after the `Ref:` line put a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 22 - Code formatting
**Ref:** PR #<N> @ <sha> | **Scope checked:** <scan range, tools run (detekt, Checkstyle), clean clone, added lines only>

## Counts
<scan --summary table; detekt/Checkstyle per-rule base vs head for added lines>

### [P22-<k>] <MINOR|MEDIUM> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain sentence, max 30 words, no jargon
- **Code:** (the added lines, quoted from the head commit)
- **Why it is a problem:** plain words (what rule or habit, with the SDK % from formatting-rules.md)
- **Scenario:** who reads or builds this -> what goes wrong (usually "reviewer misreads", "diff noise", "detekt reports a new MaxLineLength")
- **Fix:** the reformatted lines (smallest change; match the file)
- **Test:** the command that no longer reports it (`scripts/format_scan.sh <base> <head>`, or `./gradlew :<m>:detekt`)
- **Already raised by:** detekt/CI/<reviewer> (only if true)

## Not verified
- <tools or jars not run, modules not scanned, suggestion patch not made> - and how to check

## Dropped / narrowed
- <hit> -> dropped because <reason> | narrowed from <x> to <y>
```
Group repeated hits of one kind in one finding (list the lines), for example "7 lines over 120 columns in `Foo.kt`". Do not write one finding per line. No findings still writes the file with Scope checked, Counts and Not verified.
After writing, print a 5-line chat summary (counts per label, top finding, what was not run). Reply in the user's language, short.

## Not verified rules
Always list: tools or modules not run, the suggestion patch if not produced, XML/Gradle files not scanned, and (State A) that `develop` has no formatter so "style" means habit, or (State B) whether `ktfmtCheck` was run. Never write "formatting clean" - write "no new hits from `format_scan.sh` and no new per-rule count in `detekt` for these modules".
