# Web sources (best practice, used for judgement only; the SDK's own habit wins)

| Topic | Source | Note |
|---|---|---|
| Kotlin conventions | https://kotlinlang.org/docs/coding-conventions.html | 4-space indent, no tabs, K&R braces; trailing commas encouraged at declarations, optional at call sites (the SDK does not use them: 7%) |
| Android Kotlin style | https://developer.android.com/kotlin/style-guide | 100-column limit, break after operators/infix names, one parameter per line. The SDK limit is 120 |
| Kotlin in the IDE | https://www.jetbrains.com/help/idea/code-style-kotlin.html | IntelliJ "Kotlin style guide" preset; explains the import layout (`java`, `javax`, `kotlin` last) the SDK follows in 90% of files |
| Google Java Style | https://google.github.io/styleguide/javaguide.html | braces always, K&R, 100 columns, 2-space indent (SDK uses 4); column limit does not apply to imports/package/long URLs |
| AOSP Java style | https://source.android.com/docs/setup/contribute/code-style | 4-space indent, 100 columns, explicit imports; closest published match to the SDK's Java habit |
| ktfmt | https://github.com/facebook/ktfmt | `--kotlinlang-style` = 4 spaces; `--enable-editorconfig` reads `max_line_length` and `indent_size` (used by `suggest_format_patch.sh` with 120) |
| ktlint config | https://pinterest.github.io/ktlint/latest/rules/configuration-ktlint/ | `ktlint_code_style = android_studio` is 100 columns; `max_line_length` can be set; `.editorconfig` section `[*.{kt,kts}]` |
| detekt formatting | https://detekt.dev/docs/rules/formatting | ktlint wrapper; needs the `detekt-formatting` plugin on `detektPlugins`; not present in this repo, so `TrailingWhitespace`/`NoTabs`/`Indentation` never run |
| Spotless ratchet | https://github.com/diffplug/spotless/tree/main/plugin-gradle | `ratchetFrom 'origin/<branch>'` formats/checks only files changed since a ref: the way large codebases adopt a formatter without a mass reformat (idea for a later team decision, not for a review) |

How big SDKs enforce format: a formatter (ktfmt/google-java-format/ktlint through Spotless) plus an `.editorconfig`, a `spotlessCheck` CI step and `ratchetFrom` so only changed files are checked. On `develop` today this repo has none of it; the Kotlin migration (not merged) adds ktfmt with a CI check and a pre-commit hook. For State A Phase 22 therefore compares to the observed habit and never calls the missing tool a PR defect. If asked "what should the SDK adopt": suggest `.editorconfig` (indent 4, max 120, LF, final newline) and Spotless with `ratchetFrom`, as a team decision.
