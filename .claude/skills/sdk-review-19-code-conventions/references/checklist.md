# Phase 19 checklist: code style, naming and file conventions

Use with `conventions.md` (the numbers) and `false-positives.md`. Only ADDED or CHANGED lines can be findings. Section numbers point to `conventions.md`.

## Step 0: learn the neighbours first
- [ ] For each touched package, open 2 sibling files and note: language, naming of types and tests, logger, visibility, comment style.
- [ ] Is the touched file legacy (Java, `m` fields, `test_` names)? If yes, matching it is right (see false-positives).
- [ ] Run `scripts/conventions_scan.sh <base> <head>`. Open every hit. A hit is a lead.

## A. Language and files (sections 1, 3)
- [ ] New source file is Kotlin; a new Java file has a reason (public Java-facing API) and is not in a Kotlin-only package.
- [ ] Kotlin file lives under `src/main/java/...` (not `src/main/kotlin`), tests under `src/test/java/...`.
- [ ] File name equals the main top-level type; extension/function files use a plural, `*Ext` or `*Utils` name; `@file:JvmName` only when Java calls the file functions.
- [ ] Java: one top-level class per file (checkstyle `OneTopLevelClass`).

## B. Names (sections 2, 4, 5, 6, 7)
- [ ] Types PascalCase; role suffix from the dominant list (`Manager`, `Handler`, `Provider`, `Store`, `Factory`, `Validator`, `Parser`, `Renderer`, `Listener`, `Callback`, `Repo`/`Repository`, `DAO` + `DAOImpl`).
- [ ] No new `I` prefix on interfaces, no new `Pt`/`PT` or `CT` prefix on internal types.
- [ ] No `Abstract*`, `*Interface`, `*Impl` without an interface to implement; the public API does not expose `*Impl`.
- [ ] Package: lowercase, one word per segment, in an existing feature package; no `_` or camelCase.
- [ ] Methods: lowerCamelCase verb phrases; booleans `is/has/should/can`; callbacks `on<Event>`; no leading `_`.
- [ ] Fields: no `m`/`s` prefix (Java or Kotlin); `_x` only for a real backing property.
- [ ] Constants: `UPPER_SNAKE`; shared keys in the module `Constants`, private ones in `companion object` or file-level `private const val`.
- [ ] Enum entries `UPPER_SNAKE` unless they mirror server strings.

## C. Interop names (public API only) - MEDIUM possible
- [ ] New Kotlin API called from Java or hybrids: companion functions have `@JvmStatic`, default-argument functions have `@JvmOverloads`, constants are `const val` or `@JvmField`.
- [ ] Top-level Kotlin functions in a public file have `@file:JvmName("...")` so the Java class name is not `FooKt` (existing example `CTXtensions.kt`).
- [ ] A Kotlin property named `isX` gives Java `isX()` and `setX()` (not `setIsX`); check the Java callers and the hybrids.
- [ ] No JVM signature clash between two overloads (needs `@JvmName`); a property and a function with the same JVM name (`getX` property vs `fun getX()`).
- [ ] A public name that is released cannot be renamed later without a break: check the name now (spelling, tense, `CT` prefix like the neighbours).

## D. Visibility and annotations (sections 8, 9)
- [ ] New Kotlin type/function is `internal` unless it is real API. A `public` that only another module needs has `@RestrictTo(LIBRARY)` or `LIBRARY_GROUP`.
- [ ] `@WorkerThread` on new disk/DB/network functions; `@MainThread` on UI-only ones.
- [ ] Java: `@NonNull`/`@Nullable` from `androidx.annotation` on public methods; `@Override` always.
- [ ] Kotlin: `?` types, no `@Nullable`/`@NonNull`.
- [ ] `@Deprecated` has a message that names the replacement (Phase 9 owns the changelog and release rules).

## E. Logging and comments (sections 10, 14)
- [ ] Module logger used with the account id as tag; no `Log.*`, `println`, `printStackTrace` (Phase 17 and 18 own PII and leftovers).
- [ ] New public type/function has KDoc/Javadoc with a summary sentence; non-obvious internal class has a short comment on why.
- [ ] No license header added; no `@author`.
- [ ] A new TODO names what is left (and ideally a ticket id).

## F. Resources (section 11)
- [ ] New drawable, anim, raw, string: `ct_` (core) or `pt_` (pushtemplates) prefix.
- [ ] New layout/id: feature naming of the folder, snake_case; new dimens/colors/styles follow the file they are added to.
- [ ] A resource a host app can override or collide with is prefixed.

## G. Tests (section 12)
- [ ] `FooTest.kt` in the mirrored package; helpers named `Test*`/`Mock*`/`Fake*`/`*Fixtures`; shared helper only in `test_shared` if used by 2+ modules.
- [ ] New test names: backtick sentence (`` `subject does X when Y` ``); a camel/`test_` name is fine only inside a file that already uses it.
- [ ] MockK, `kotlin.test` or JUnit4 asserts; Robolectric via `BaseTestCase`; no Mockito/JUnit5/Truth introduced.

## H. Formatting (section 13) - Phase 22 owns the details; write findings there, not here
- [ ] No wildcard imports in `src/main`; imports in the Android Studio order; no unused imports.
- [ ] Lines 120 or shorter in Kotlin; 4-space indent; no tabs; no trailing spaces on added lines.
- [ ] Formatting-only churn in lines the PR does not otherwise change is NOT requested (and if the PR itself reformats files, note it as noise for Phase 17).

## I. Commits and PR (section 15)
- [ ] PR title and squash subject: `type(SDK-1234): sentence` (types seen: `fix`, `feat`, `task`, `chore`, `docs`, `refactor`, `test`, `revert`), one line is the habit. Branch `task|fix|bug|feat|chore|docs/SDK-1234/slug`.
- [ ] Phase 9 owns the release side (changelog, version); do not repeat it here.

## Severity for this phase
- MINOR: all of A, B, D (non-API), E, F, G, H, I.
- MEDIUM: a PUBLIC name or interop shape that is hard to change after release (spelling, wrong prefix on public API, missing `@JvmStatic`/`@file:JvmName`/`@JvmOverloads` that makes the Java call site ugly or hybrid code break, `isX` property that gives a wrong Java accessor, `@RestrictTo`/`internal` missing so an internal class becomes public API).
- MAJOR: only a rename or interop change that BREAKS an already released public API (removed/renamed public class or method, changed JVM name of an existing method, changed `@file:JvmName` of an existing file).
