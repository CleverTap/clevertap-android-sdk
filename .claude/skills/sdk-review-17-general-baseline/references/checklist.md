# Phase 17 checklist (SDK-specific, general)

## A. Intent and scope
- PR title/body describe what the diff really does; every behaviour change is mentioned.
- No unrelated files; no mixed formatting-only + logic changes; size is reviewable (> ~800 changed lines: suggest a split).
- Generated files not hand-edited: `docs/*` and root `README.md` come from `templates/` via `copyTemplates`. The root `CHANGELOG.md` is NOT generated; the release owner edits it.
- Linked Jira ticket (SDK-NNNN) exists in title/body for fixes and features.

## B. Correctness basics
- Null and empty inputs from the host app (JSON, Bundle, Map, String) never crash; every public entry point tolerates bad input.
- Off-by-one, wrong operator, inverted condition, wrong default, unit mix (ms/s, dp/px), wrong constant.
- Resources closed (Cursor, streams, HttpURLConnection, MediaPlayer/Media3 player, TypedArray); `use {}` or finally.
- Exceptions: no empty `catch`, no `catch (Throwable)` that hides Errors without a log, no swallowed failure that loses user data silently.
- Return values checked (`Boolean` from DB/file ops, `Future`, `offer`).

## C. "SDK must never crash the host app"
- New public method or callback body is wrapped (or the caller path is): a bug in SDK code must not throw into the app thread.
- No `!!`, `lateinit` read before init, unchecked cast, `requireNotNull` on external input.
- No `System.exit`, `Process.killProcess`, uncaught exception handler replacement.
- Callbacks to the host are not invoked while holding SDK locks.

## D. Logging and privacy
- No PII (email, phone, identity, device id, push token, full payload) in logs; use the SDK logger with the right level, not `Log.d`/`println`/`printStackTrace`.
- No logging inside hot loops (per event, per frame, per scroll).
- No secrets, tokens, account ids or keys hard-coded; no real endpoints/accounts in tests or samples.

## E. Leftovers and hygiene
- No `TODO`/`FIXME`/`HACK` added without a ticket; no commented-out code; no debug flags or test hooks left in main.
- No local paths, scratch files, `.claude/`, `.kotlin/`, IDE files, `local.properties`, keystores, screenshots in tracked files.
- `@Suppress`, `@SuppressLint`, `@Ignore`, `// noinspection` additions are justified in the diff or PR.
- Commit messages and PR title follow `type(SDK-1234): short description` (recommended in `AGENTS.md`, not enforced by CI). Attribution trailers (`Co-Authored-By`, "Generated with"): note as MINOR only, there is no repo rule against them. Author identity looks right (not a placeholder such as `t@t`).
- `sample/src/main/AndroidManifest.xml` holds placeholders only (no real account id, token, region or handshake domain), see `AGENTS.md`.
- No merge commits of base into the branch unless the repo allows it.

## F. API surface and compatibility (quick look, deep checks in phase 14, phase 18 and the `public-api-check` and `hybrid-sdk-impact` skills)
- Public/`protected` signature added, removed, renamed, made internal, nullability or return type changed: list it and say which phase to run.
- New public class is meant to be public (`internal`/`@RestrictTo` otherwise); Kotlin `@JvmStatic`/`@JvmOverloads`/`@JvmField` present when Java callers exist.

## G. Tests and docs for visible changes
- Behaviour change has a test that fails before the fix (name the class); bug fix has a regression test.
- User-visible change has a changelog line in `templates/CT<MODULE>CHANGELOG.md` (for example `templates/CTCORECHANGELOG.md`; not only `docs/`) and docs if API changed.
- New dependency, permission, manifest entry, or meta-data is documented in the PR and changelog.

## H. Style (only what the repo enforces)
- Follows repo formatting (detekt/lint config); no new warnings; naming consistent with neighbours; no dead code or unused params.
