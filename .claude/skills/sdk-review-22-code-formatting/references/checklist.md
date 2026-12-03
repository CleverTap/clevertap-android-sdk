# Phase 22 checklist (formatting of ADDED lines only)

Names, file names, package layout, constants naming: not here, see Phase 19 (`sdk-review-19-code-conventions`).
Match the file you are in first, then the SDK habit (`formatting-rules.md`). Open the head file, not only the diff.

## A. Whitespace and file hygiene (script: `format_scan.sh`)
- [ ] No tab characters in `.kt`, `.java`, `.xml`, `.gradle` (repo has 2 files with tabs, all legacy).
- [ ] No trailing spaces on added lines; no whitespace-only lines (indent-only blank lines).
- [ ] No CR (`\r\n`) endings (repo has 0 CRLF files).
- [ ] NEW files end with exactly one newline (legacy files often do not: do not flag untouched ends).
- [ ] No double blank lines, no blank line right before a closing brace, no blank lines at end of file.
- [ ] Markdown: trailing double space only where a line break is meant; table rows have the same column count as the header (escaped `\|` does not count).

## B. Indentation and braces
- [ ] 4 spaces per level (Kotlin, Java, XML, Gradle). Continuation lines +4. Vector drawables may be 2-space.
- [ ] K&R braces: `{` at the end of the line, `}` alone, `} else {` cuddled, `else` never on its own line in Java.
- [ ] Java `if/else/for/while` have braces. A braceless body is allowed only as a single line `if (x) return;` that matches the file; a braceless header followed by two same-indent lines is misleading (MEDIUM candidate).
- [ ] Kotlin `if (x) return y` on one line is fine; a body on the next line without braces is flagged only if it could be misread.
- [ ] `when` branches aligned one per line; `else ->` last.
- [ ] Closing `)` / `]` of a wrapped call or parameter list on its own line, at the indent of the line that opened it.

## C. Spacing
- [ ] Space after `if`, `for`, `while`, `when`, `catch`, `switch`; space before `{`; spaces around binary operators, `->`, `:` in declarations, `=` in assignments.
- [ ] Space after every comma and semicolon (checkstyle `WhitespaceAfter`); no space before `,`.
- [ ] `//` followed by a space (96% habit); KDoc text starts with a capital letter or a verb as in neighbours.
- [ ] No `;` at the end of Kotlin statements or imports.

## D. Line length and wrapping
- [ ] No added line over 120 columns (detekt `MaxLineLength`; imports, package and unbreakable URLs excepted). Count comments too: the rule includes them.
- [ ] Wrap before an operator only if the file does; the SDK habit in Kotlin is operator at line end (`&&`, `||`, `+`), `?:` and `.call()` at the start of the continuation line.
- [ ] A chain with one wrapped call has all calls wrapped (detekt `CascadingCallWrapping`).
- [ ] Long string messages: split with `+`/templates only when over 120 columns, never inside a template expression.
- [ ] Parameter lists: all on one line, or one per line with the closing `)` alone. Not a mix.

## E. Imports
- [ ] No wildcard imports in main code (tests may use `org.junit.*`, `io.mockk.*`, `kotlin.test.*`).
- [ ] Kotlin imports ASCII sorted with `java.`, `javax.`, `kotlin.` last (IntelliJ default, 90% of files); Java: static first, then sorted.
- [ ] No unused imports, no duplicate imports, no import of a class in the same package.
- [ ] A new import is inserted in its sorted place (not pasted at the top or bottom).

## F. Annotations, declarations, lambdas
- [ ] Member annotations on their own line (99.6% Kotlin, 97.5% Java). Parameter/field annotations may sit in line.
- [ ] Modifier order as the Kotlin/Java convention (`public static final`, `private val`, `override`, `internal`); detekt `ModifierOrder` is on.
- [ ] Lambda: `{ x ->` on the call line, body indented 4; nested multiline lambdas do not use the implicit `it` if the file avoids it.
- [ ] Trailing commas: do NOT demand them (7% habit); do not flag their absence. Flag only if a half of the list has them and half not.
- [ ] String templates: `$name` not `${name}` for a plain identifier; no `"" + x` when a template fits.

## G. Documentation layout
- [ ] KDoc/Javadoc: `/**` on its own line, ` * ` aligned with the stars, one blank ` *` line before block tags, `/** short text */` only for one short sentence.
- [ ] No long lines inside KDoc over 120; no tab or trailing space in `*` lines.
- [ ] Changelog and doc tables: separator row present, same number of columns on every row, edited in `templates/` (not only in generated `docs/`; that is Phase 9).

## H. XML and Gradle
- [ ] XML attributes one per line, 4 spaces under the tag, `/>` on the last attribute line; `xmlns` first, then `android:id`, size, rest as the file does.
- [ ] Gradle: 4 spaces, one dependency per line, no tabs, no trailing spaces; version bumps edit the catalog line only.

## I. Diff-level
- [ ] `git diff -w --stat` is clearly smaller than `git diff --stat` only in pure-format commits. Otherwise formatting noise inside a logic PR (MINOR, advise to split).
- [ ] Reformat of a whole file by the IDE ("Reformat Code") in a logic PR: ask for a separate commit.
- [ ] The whitespace-ignoring diff (`git diff -w`) still shows every logic change: a reformat must not hide one.
- [ ] Tool counts: no new `MaxLineLength`, `NewLineAtEndOfFile`, `WildcardImport`, `CascadingCallWrapping` at added lines (detekt); no new `WhitespaceAfter`/`AvoidStarImport`/`UnusedImports` (checkstyle).
