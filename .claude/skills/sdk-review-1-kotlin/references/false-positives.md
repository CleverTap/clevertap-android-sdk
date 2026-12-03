# Phase 1 (Kotlin) false positives and over-claims already seen

Check these before reporting. Source: past reviews, where each was refuted or narrowed after reading the code. Read the real file again; this list is a prompt to be careful, not an excuse to skip.

## Refuted (do not report)
- "Discarded `getTitle()` call is dead code": it sets `notifTitle` used by `setContentTitle`. A result-discarded call may still set state. Check before calling anything dead.
- Nullability-annotation comments after the author removed the annotations in a later commit: re-read the head.
- RN: number `2` becomes `2.0` (it does not, `numberToString` writes `2`); undefined props crash on new arch (JSI maps to null).
- "`getCoreState()` became final / `Var(CTVariables)` removed": the old list said this is documented in `docs/KotlinMigrationPublicSurface.md`. That file is absent in the 9.0.0 checkout. Look for it on the branch; if absent, compare the changelog and the old tag.
- Build warnings (`sonarqube` deprecation, `kotlinOptions {}` on KGP 2.2) that do not appear with `--warning-mode all`.
- "`apiCheck` failed / passed": on develop today those Gradle tasks do not exist. Never quote them unless the task is listed (`live_facts.sh`: `Kotlin migration merged: yes`) and you ran it.

## Looks wrong, is fine here (phase 1)
- `@JvmOverloads` on an `internal` class is not a public API question. 7 of the 11 uses in `clevertap-core/src/main` are on `internal` classes (`FileCleanupStrategyCoroutine`, `ImpressionManager`, `EventSuppressor`, `PushPermissionHandler`, `FilePreloaderCoroutine`, `FilePreloaderExecutors`, `FileCleanupStrategyExecutors`).
- Java in the same module calling members of an `internal object` (`CleverTapInstanceStore` has all members `@JvmStatic`). Name mangling applies to `internal` members of PUBLIC classes, not to members of an `internal` class.
- A default dispatcher as a constructor default (`InboxFetchCall`, `InboxDeleteCall`, `NetworkScope`) matches the Android coroutine guidance. Only `Dispatchers.X` hard-coded in a class body is worth a MINOR.
- `GlobalScope`: it is not used in `src/main`. A `CoroutineScope(...)` stored once as a field with `SupervisorJob` (`AppLaunchInAppArbitrator`, `NetworkScope`) is the good pattern, not a leak.
- `catch (e: Exception)` around a blocking-only body (for example `InboxFetchCall`, where `sendInboxFetch` is a plain non-suspend call): no suspension point, so cancellation is not swallowed today. Report at most MINOR "currently harmless".
- `catch (t: Throwable)` inside a coroutine after `catch (c: CancellationException) { throw c }` (`AppLaunchInAppArbitrator`, `ContentFetchManager`) is correct.
- `lazy { }` default mode is synchronized; only `lazy(LazyThreadSafetyMode.NONE)` on shared state is a bug.
- Style the formatter already enforces (on develop today there is none; after the Kotlin migration merges, ktfmt does: do not report what `ktfmtCheck` accepts). detekt has `ignoreFailures`, so a clean exit proves nothing, but its report is the source.

## Narrowed (report only the narrowed form)
- `Task` listener parameters without `@Nullable`: MINOR annotation truth; changing an annotation is a source-compat change, so do not call it a free fix.
- Missing `@JvmStatic` used only by Java in the same module (`InboxV2Merger.INSTANCE`): MINOR, not a wrapper break.
- Cap items (ND) that mirror in-app behaviour are by design; list as a team question.

## Process lessons
- Re-read the PR head after author pushes.
- Check existing bot and human comments first (a past PR had 3 of 4 findings already commented).
- Findings that also exist on the released tag are PRE-EXISTING, not regressions.
- Do not claim device behaviour without a device run; write it under "Not verified".
- A claim from an AI ticket suggestion or a teammate is a hypothesis; several were wrong.
