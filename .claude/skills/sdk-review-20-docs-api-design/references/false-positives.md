# False positives for Phase 20 (docs and public API design)

Check these before reporting. Read the real file again; this list is a prompt to be careful, not an excuse to skip. Entries marked (2026-12-02) come from a check of the SDK source on that date.

## Do not report
- **Legacy undocumented public API that the diff does not touch.** 27 of 202 `CleverTapAPI` methods and 42 of 43 `CleverTapInstanceConfig` methods have no Javadoc today. Report only members the PR adds or changes. At most one QUESTION line: "can the touched class get docs while you are here?" (2026-12-02).
- **`@RestrictTo`, `internal`, `private`, package-private or `@VisibleForTesting` members.** They are not public API (104 `@RestrictTo` today). A `public` Kotlin/Java member inside an `internal` or `@RestrictTo` class is also not public API. The scan script already skips these top-level cases; check nested classes by hand.
- **`@Override` methods with no doc.** Javadoc is inherited from the interface or super class; check the interface instead.
- **Thread note given by an annotation** (`@WorkerThread`, `@MainThread`, `@AnyThread`) instead of prose: it counts (350 uses).
- **Missing `@since`.** Only one exists today. Ask for it on a new public method as MINOR at most; never MEDIUM alone.
- **No `ReplaceWith` in a Java file.** Java uses Javadoc `@deprecated` plus `{@link}`. 93 of 101 `@Deprecated` are Java. Do not report `@Deprecated` on a Kotlin `override` of a deprecated Media3/Android method ("Deprecated in Java").
- **`getX()` calls in Java docs for Kotlin properties** (`getFirstTs()`, `getCountOfEvents()` from `UserEventLog`): correct. The scan lists them; they are false positives. The other direction (Java Javadoc showing `log.firstTs`) is a real MINOR.
- **`docs/` differs from `templates/`** because placeholders (`${ext.x}`) are replaced and `\$` is unescaped. Judge `templates/`. A `docs/`-only file in the four hand-written pages is fine.
- **Changelog format**: month-name dates, headings `New Features`, `Improvements`, `Bug Fixes`, `Breaking Changes`, `API Changes`, `Behavior Changes`, `Notes`. Keep a Changelog wants ISO dates and `Unreleased`; the repo does not use them (Phase 9).
- **`Map<String, Object>` in `pushEvent`, `pushProfile`, `onUserLogin`, `pushChargedEvent`**: established API, PRE-EXISTING. Report only a NEW loosely typed method when a typed alternative is obvious.
- **`set...Listener` that replaces the listener.** About 14 existing methods do this. A new `setXListener` is fine if the Javadoc says it replaces; report only when it is silent about that or contradicts a sibling that supports many listeners.
- **Mutable config with setters** (`CleverTapInstanceConfig`): the established pattern. Do not ask for a builder for one more option.
- **No exceptions thrown by the SDK / errors only logged**: by design so the host app does not crash. Do not ask for exceptions.
- **Blocking public call without a callback** when it has `@WorkerThread` and a Javadoc line (`getUserEventLog`): documented style.
- **Public API in `sample/`, `test_shared`, `androidTest`**: not SDK API.
- **Log message wording taste** where the message already says what is wrong; only report when the integrator has no way to know what to do.
- **Hybrid wrapper naming** differences: the wrapper owns its names (`hybrid-sdk-impact` skill).
- **Kotlin `data class` in internal code or `@RestrictTo`**: the "avoid public data classes" advice applies to public API only. `UserEventLog` is public and is a `data class`; it is PRE-EXISTING, report only a changed field list.
- **Dokka/Javadoc HTML formatting** (extra `<p>`, `<br>`, inline `style=` as in the 5.0.0 deprecation notes): style only, MINOR at most.

## Refuted or narrowed before
- "`getCleverTapID` has no thread or nullability doc": it does state the main-thread callback and a non-null listener. Only the name `get...` is misleading (PRE-EXISTING).
- "Deprecated `getCount`/`getDetails`/`getFirstTime`/... have no replacement": they do (`@deprecated since v7.1.0. Use {@link ...}`). The ones without are `featureFlag()`, `productConfig()` (no replacement named) and the bare `@Deprecated` setters.
- "docs sample calls a missing method" for `getFirstTs`, `getCountOfEvents`, `getDeviceID`: these are Kotlin property getters on a public `data class`; they exist.
- "`CleverTapAPI` leaks Firebase": `FirebaseMessaging` is only imported for use inside a method body, not exposed in a signature.

## Process lessons
- Re-read the PR head after pushes; check existing comments first.
- A finding about a name or default needs the sentence "this cannot be changed later because ..."; without it, it is MINOR or a QUESTION.
- Findings that also exist on the released tag are PRE-EXISTING.
