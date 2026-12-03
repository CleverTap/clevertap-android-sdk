# The SDK's real formatting rules (mined, with evidence)

Source: clean clone of the release branch `release/core_9.0.0` (3204 commits), tracked files outside `docs/` and `static/`: 784 `.kt` and 213 `.java` (together 635 main, 329 test, 33 sample files), 188 `.xml`, 12 `.gradle`, 28 `.md`.
Measured by counting text patterns (not a parser), so treat percentages as +/- a few points. File, tab, trailing-space, EOF-newline, double-blank, brace and line-length counts were re-counted on the `develop` tree on 2026-12-03; detekt/checkstyle per-rule counts, commit-based "recent" figures and the ktfmt sample need Gradle or history runs and were not re-counted. "Recent" = added lines of the last 100 non-merge commits (2026-07 to 2026-12): 39,093 added Kotlin/Java lines.

## Config that exists
| Item | Fact |
|---|---|
| `.editorconfig` | **absent** |
| `.gitattributes` | **absent** (no line-ending normalization) |
| `.idea/codeStyles` | **not tracked** |
| ktfmt / spotless / ktlint | **absent on `develop` today** (no plugin, no task, no version-catalog entry). `ktfmtCheck`, `spotlessCheck`, `ktlintCheck` do not exist there. After the Kotlin migration (not merged): ktfmt via `gradle-scripts/ktfmt.gradle` (`kotlinLangStyle()`, `maxWidth = 120`), `ktfmtCheck`/`ktfmtFormat`, CI step, opt-in `.githooks/pre-commit`; still no spotless, ktlint or `.editorconfig` |
| `detekt-formatting` (ktlint wrapper) | **absent** (no `detektPlugins` dependency). So `TrailingWhitespace`, `NoTabs`, `Indentation` do not run: detekt reported 0 trailing-space findings while 707 such lines exist in `.kt` files |
| detekt | 1.23.4, `config/detekt/detekt.yml`, `allRules = true`, `ignoreFailures = true`, `maxIssues: 0` overridden, no baseline. `core` run: 2054 findings. Format-related counts: `MaxLineLength` 524, `NewLineAtEndOfFile` 204, `MultilineRawStringIndentation` 123, `BracesOnIfStatements` 73 (default policy, unreliable), `CascadingCallWrapping` 62, `BracesOnWhenStatements` 29, `WildcardImport` 2, `TrimMultilineRawString` 42, `StringShouldBeRawString` 75 |
| detekt `MaxLineLength` | on `develop` today `maxLineLength: 120` (on the Kotlin migration branch 150, because ktfmt owns the 120), excludes package and import lines, does NOT exclude comments |
| checkstyle | 7.8.1, `config/checkstyle/checkstyle.xml`; custom task `Checkstyle` on `src/main/java` only, `ignoreFailures true`. `core` run: 5986 violations (5082 final parameter/variable, 646 missing Javadoc, 71 `WhitespaceAfter`, 4 unused import), build still green. The plugin-level `ignoreFailures false` does not apply to this task |
| CI | `.github/mini_flows/codechecks_*` run `detekt` and `checkstyle` per module and upload reports; neither can fail |

## Dominant style (what to hold added lines to)
| # | Rule | Dominant habit and share | Files / lines that deviate | Recent changes conform? | Enforced by |
|---|---|---|---|---|---|
| 1 | Indent width, Kotlin | 4 spaces, about 93% of files (rest are tiny files / comment-only misreads) | 1 file with tabs | yes, 0 tabs in recent added lines | nothing |
| 2 | Indent width, Java | 4 spaces, about 78% of files by detection (rest misdetect continuation) | 0 files with tabs | yes | nothing |
| 3 | Indent width, XML | 4 spaces, 99% (186 of 188); only vector drawables are 2-space | 2 drawables | 62 lines in recent commits were 2-space, all in new drawables | nothing |
| 4 | Indent width, Gradle | 4 spaces, 12 of 12 files | 0 | yes | nothing |
| 5 | Tabs | none: Kotlin 1 file, Java 0, XML 0, markdown 1 | 2 files | 0 recent | nothing (`NoTabs` inactive) |
| 6 | Max line length | configured 120. Kotlin p50 34, p90 80, p95 92, p99 111; Java p99 117. Over 120: Kotlin 0.43% of lines, Java 0.67%. Main code: 230 Kotlin and 253 Java lines in 158 files. Over 100: Kotlin main 3.0%, Java main 4.3% | about 470 main lines | recent: 163 of 39,093 added lines (0.42%) over 120 in 23 of 100 commits | detekt `MaxLineLength` (report only) |
| 7 | Brace style | K&R, opening brace at end of line: Kotlin 99.3% (14,926 vs 105 on own line), Java 99.9% (5,639 vs 4) | 109 lines | recent: 11 own-line braces, mostly tests | nothing |
| 8 | `else` placement | cuddled `} else {`: Kotlin 468, Java 387; Java `else` on its own line 7 | 7 Java | yes | nothing |
| 9 | `if` without braces | Java: 32 occurrences in 212 files (rare). Kotlin: single-line `if (x) return` is accepted: 324 one-line vs 1,270 braced (20%); next-line braceless Kotlin body is rare | Java 32 | recent Java: 10 added | detekt `BracesOnIfStatements` (noisy) |
| 10 | Space after `if/for/while/when/catch` | Kotlin 95% (2,481 vs 127 without), Java 99.7% | 133 | recent: 4 | nothing |
| 11 | Space after comma | yes; checkstyle `WhitespaceAfter` found 71 misses in Java main | 71 | recent: 4 in main code | checkstyle (report only) |
| 12 | Blank lines | no blank line before closing brace (80 Kotlin, 89 Java exceptions); a blank line after the class/object opening brace is common (868 Kotlin, 354 Java), so do not flag it. Double blank lines: Kotlin 98 files (12.5%), Java 41 files (19%) | 139 files | recent: 90 added double blanks across 100 commits | nothing |
| 13 | Import: wildcards | main code: 4 Kotlin files in the SDK modules (7 with `sample/`), 0 Java. Tests: 95 Kotlin files use `org.junit.*`, `org.junit.Assert.*`, `io.mockk.*`, `kotlin.test.*` freely | main 4 | recent: 0 in main, 2 in total across 100 commits | detekt `WildcardImport` (test paths excluded), checkstyle `AvoidStarImport` |
| 14 | Import order, Kotlin | IntelliJ default (ASCII sorted, `java.`, `javax.`, `kotlin.` last): 606 of 671 files (90%); ASCII only 65% | 65 files | recent: 50 files in the last 100 commits had an import placed out of order in a sorted file, mostly tests | nothing |
| 15 | Import order, Java | `static` imports first, then ASCII sorted; `java.*` sometimes last, sometimes in place: 63% of files fully ASCII sorted (102 of 162); 83 files have blank-line groups | about 60 | mixed | nothing |
| 16 | Unused / semicolon imports | semicolons on Kotlin imports: 0; unused imports: 4 (checkstyle) | 4 | - | checkstyle `UnusedImports` |
| 17 | Annotation placement | on its own line above the member: Kotlin 6,148 vs 25 same-line (99.6%), Java 1,113 vs 28 (97.5%). Same-line is used for short parameter/field annotations | 53 | yes | nothing |
| 18 | Trailing commas, Kotlin | **mostly absent**: only 7% of multi-line argument/parameter closers have one (280 of 3,832) | about 280 | recent code mixes | nothing. Do not demand them |
| 19 | String templates | short `$name` when the expression is a plain name: 97% (2,070 vs 72 with `${name}`); concatenation `"..." + x` in 59 places | 72+59 | yes | nothing |
| 20 | Line wrapping | operators `&&`, `||`, `+` at line end in Kotlin 75% (150 vs 51); Java split about 35/65 end/start. Elvis `?:` at the start of the continuation line: 38 of 38. `.call()` chains break before the dot (leading dot) | few | yes | detekt `CascadingCallWrapping` (report only) |
| 21 | Continuation indent | +4 (same as a block); argument lists wrapped one per line with the closing `)` on its own line | - | yes | nothing |
| 22 | Lambda layout | `{ x ->` on the same line, body indented 4; single short lambdas inline | - | yes | nothing |
| 23 | KDoc / Javadoc | `/**` block with ` * ` lines: Kotlin 1,374 blocks (18% one-liners `/** text */`), Java 854 blocks (3% one-liners). Javadoc/KDoc text lines are wrapped at about 120 | - | yes | nothing (checkstyle only checks tags) |
| 24 | `//` comment spacing | one space after `//`: 96% in Kotlin (330 of 8,796 without), 84% in Java (138 of 876) | 468 | yes | nothing |
| 25 | License header | none in Kotlin (0 of 784), 4 of 213 Java files | - | none expected | nothing. Do not demand headers |
| 26 | End-of-file newline | **36% of Kotlin files, 33% of Java files and 68% of XML files do not end with a newline**; 15 of 28 `.md` files too. Recent: 78 added files/hunks ending without one in 100 commits | 282 kt / 69 java / 128 xml | not reliably | detekt `NewLineAtEndOfFile` (204 findings in `core`, report only) |
| 27 | Trailing whitespace | Kotlin 68 files (707 lines), Java 3 files (3 lines), XML 5 files, `.md` 14 of 28 files (164 lines; two trailing spaces mean a line break in markdown) | 90 files | recent: 65 lines in `.kt`/`.java` over 100 commits, plus 416 whitespace-only (indent-only) lines in a few files | nothing |
| 28 | Line endings | LF everywhere; 0 files with CRLF | 0 | yes | nothing (no `.gitattributes`) |
| 29 | Markdown tables | pipe tables with a header and a separator row; column counts equal per table; changelog files in `templates/` are the source (`docs/` and root `README.md` are generated) | few | 4 breaks in recent sample docs (escaped pipes are fine) | nothing |
| 30 | `when` / `object` / `data class` layout | `when` branch `cond -> expr` one per line; multi-line `data class` parameters one per line with closing `)` on own line | - | yes | nothing |

## How to use the table
- A rule with a share above about 90% and a recent-conformance "yes" is a **habit** a new line must follow.
- Rules 18, 25 and 26 are **not** habits to enforce: trailing commas (7%) and license headers (0%) are absent; missing EOF newline is common in legacy files, so only flag it on NEW files and on lines the PR touched last (detekt `NewLineAtEndOfFile` supports it).
- The configured limit (120) is the one number with a tool behind it. Everything else is judged against the file you are in.
- Re-run the mining on the base before trusting a % for a rare rule: `git ls-files '*.kt'` plus the patterns in this table.
