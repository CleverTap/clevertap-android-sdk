# Phase 1 checklist: Kotlin

## P. Port equivalence (Java -> Kotlin)  [compare old and new side by side]
| Look at | Java had | Kotlin port risk |
|---|---|---|
| Nullability | no annotations, null tolerated | non-null type now throws NPE/IAE at the boundary (`Intrinsics.checkNotNullParameter`) when a Java/wrapper caller passes null |
| `synchronized` / `volatile` | `synchronized` method, `volatile` field | dropped silently; need `@Synchronized` / `@Volatile` |
| static init | `static {}` order, static final constants | `companion object` / top-level init order; `const val` vs `val`; init cost on the startup path |
| default args | overloads | a Kotlin default parameter has no Java overloads unless `@JvmOverloads` (Java ergonomics only). `@JvmOverloads` does NOT protect already-compiled Kotlin callers: the JVM signature changed. Not allowed on abstract/interface methods |
| statics | `public static` | `companion` needs `@JvmStatic` or Java must call `Companion.x()` |
| getters/setters | `getX()` with side effects | property getter or `val` computed once; a "dead" discarded call may set state |
| equality | `.equals`, `==` on boxed Integer/Long | `==` is structural in Kotlin; `===` identity; boxed-compare semantics changed |
| exceptions | checked exceptions, `throws` | Kotlin has none; add `@Throws` if Java callers catch them |
| string/format | `String.format(Locale...)` | `"$x"` templates change number/locale formatting; `toString()` of Double (`2` vs `2.0`) |
| collections | `ArrayList` + manual sync | `mutableListOf` is an unsynchronized ArrayList; `.toList()` copies, `Collections.unmodifiableList` is a live view |
| `instanceof` / casts | `instanceof` then cast | `as` throws, `as?` returns null; smart-cast on `var` property is not allowed or racy |
| `finally` / try-catch | catch `Throwable` | Kotlin code that catches only `Exception` lets `Error` (OOM, NoClassDefFound) through |
| inner/anonymous classes | captures `this` | lambdas capture `this` implicitly: Activity leak risk |
| logging | `Logger.d` calls | removed/added logs change behaviour in a "cleanup" PR |
Also confirm: every Java call site of the ported class still compiles unchanged (`grep -rn ClassName --include=*.java`); wrappers pass nullable values.

## N. Null safety
- `!!` on anything from server JSON, push extras, Intent/Bundle, SharedPreferences, `getSystemService`: crash. Use `?:` with a safe default or return.
- `lateinit var` on anything an Activity/Fragment can observe after process death, or set on one thread and read on another.
- `as` on external data (use `as?`); `.first()`, `.single()`, `[0]` on a possibly empty list; `toInt()`/`toLong()` on a string from the server (use `toIntOrNull`).
- `JSONObject.getX` throws, `optX` returns defaults: which one does the old code use and what does the caller expect?
- Platform types from Java returned and assigned to non-null Kotlin types.
- `?.let { }` chains that hide a missing `else` branch (silent skip where a log or fallback was needed).

## C. Coroutines
- `GlobalScope.launch`, or `CoroutineScope(Dispatchers.IO)` created per call instead of an SDK scope (`NetworkScope`, content-fetch scope). Unbounded, uncancelled.
- `catch (e: Exception)` around a `suspend` call swallows `CancellationException`: rethrow it or catch narrower types.
- `runBlocking` on main, the serial queue, or inside a receiver: deadlock/ANR.
- `launch` without a `SupervisorJob`/exception handler in a long-lived scope: one failure cancels siblings or crashes the process.
- Blocking IO inside a coroutine on `Dispatchers.Default`; missing `withContext(Dispatchers.IO)`.
- `async` never awaited; results ignored; exceptions lost until `await`.
- `withTimeout` throwing `TimeoutCancellationException` caught by a generic catch.
- Flow collected in the wrong scope/lifecycle; `stateIn`/`shareIn` without a scope owner.
- Shared state touched from several coroutines without a `Mutex`/confinement (details in the race-condition phase).
- `Dispatchers.IO` + `limitedParallelism` assumptions; `delay` used as synchronisation.

## L. Collections and state
- Public `var` or mutable collection inside a `data class` that crosses threads; `copy()` shares the same mutable list.
- `lazy { }` default is synchronized (fine); `lazy(LazyThreadSafetyMode.NONE)` on shared state is a bug.
- Mutable `companion object`/top-level state: process-global where the SDK is per-account (multi-instance).
- `mutableMapOf/ListOf` returned from a function exposed publicly; return read-only types or copies.
- Per-call allocations in hot paths: `Regex(...)`, `String.format`, building `JSONObject` just to read one key, `.map{}.filter{}` chains on large lists (use `asSequence`).

## R. Resources
- `Cursor`, `InputStream`, `OutputStream`, `HttpURLConnection`, `ParcelFileDescriptor` without `use {}` / `finally`: leak, DB locked, file handle exhaustion.
- `SQLiteDatabase` opened/closed per call instead of through `DBManager`/`DBAdapter`.
- Bitmaps not recycled/downsampled in code that loads images.

## T. Time, format, locale
- `System.currentTimeMillis()` used for durations (use `SystemClock.elapsedRealtime()`); wall-clock windows must name the timezone (calendar-window off-by-one was a real bug, SDK-6157).
- `SimpleDateFormat`/`DateFormat` shared (not thread-safe) or created without `Locale`.
- `toLowerCase()`/`toUpperCase()` without `Locale.ROOT` (Turkish locale bug), `String.format` without Locale for machine formats.

## J. Interop and binary compatibility (public or `@RestrictTo` API)
- Adding or reordering a parameter on a public function changes the JVM signature and breaks already-compiled callers (`NoSuchMethodError`). `@JvmOverloads` only gives Java callers the shorter overloads; it does not keep the old signature for Kotlin callers. Keep the old signature as a real overload (see W1-1).
- `internal` *members of a public class* get mangled names (`foo$clevertap_core_release`) and are public in bytecode; Java must not depend on them. Members of an `internal` class (for example `CleverTapInstanceStore`, an `internal object`) are NOT mangled, so Java in the same module can call them, and apps cannot see the class.
- `@JvmStatic`, `@JvmField`, `@JvmName` (clash on same JVM signature), `@Throws`; `Unit` vs `void`; `Companion` access from Java.
- Changing an `enum`/`sealed` hierarchy (new entry breaks an exhaustive `when` in consumers).
- Nullability annotation changes on public callbacks break overriding code in Kotlin K1/K2.
- Moving a public class between packages/modules; changing `open`/`final` (a final class breaks mocking by wrappers).
- `@RestrictTo(LIBRARY)` type exposed in a public callback signature.
- Detect tasks first (`./gradlew tasks --all`). On develop today `apiCheck`, `apiInteropCheck`, `consumerLinkCheck` do not exist (they arrive with the Kotlin migration, `../sdk-pr-review/references/kotlin-migration.md`); fall back to a manual public-signature diff (skill `sdk-review-15-hybrid-wrappers` `scripts/public_api_diff.sh`). `docs/KotlinMigrationPublicSurface.md` is absent in the 9.0.0 checkout: use it only if it exists on the branch.

## X. Style, duplication, dead code
- Copy-pasted blocks (Clicked/Viewed pairs, Utils blocks repeated 4x): extract or note drift risk.
- Unused locals/params/imports, commented-out code, stale comments or log text, compute-before-null-check.
- Logging through `Logger` only; no `println`/`printStackTrace`; no new log lines in a no-visible-change cleanup.
- `TODO` without a ticket; magic numbers/strings that should be constants; `when` without exhaustive `else` on enums.
- Scope-function abuse: nested `let`/`apply`; `apply { javaClass }` refers to the receiver class (SDK-6256).
- Extensions belong in `CTXtensions.kt`/existing util files, not a new Utils copy.
- Naming: Kotlin conventions, boolean `is/has`, no Hungarian prefixes in new code.
- KDoc for new public API with thread expectations (`@WorkerThread`, `@MainThread`).

## Added from web best practices (2026-12-02)
"Check whether" means not yet confirmed in the code; confirm before you report. Evidence paths are under `clevertap-core/src/main/java/com/clevertap/android/sdk/`.

**W1-1 Parameter added or reordered on a public or `@RestrictTo` function or constructor.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html] [https://kotlinlang.org/docs/java-to-kotlin-interop.html]
 Keep the old signature as a real overload (manual, plus `@JvmOverloads` for Java callers). MAJOR if the type is documented public API and wrappers (RN, Flutter, Cordova, Unity) call it; MEDIUM if only `@RestrictTo(LIBRARY_GROUP)`.
 Exempt: `internal` classes. Evidence (confirmed): of the 11 `@JvmOverloads` in `clevertap-core/src/main`, 7 are on `internal` classes (for example `FileCleanupStrategyCoroutine`, `ImpressionManager`): not a public API question. Not exempt: `bitmap/HttpUrlConnectionParams.kt` and `bitmap/BitmapDownloadRequest.kt` are public `data class` types with `@JvmOverloads constructor`, so adding a parameter there also changes `copy` and `componentN` (see W1-4).
**W1-2 Inferred or changed return type on public API.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html] [https://kotlinlang.org/docs/api-guidelines-simplicity.html]
 New or changed public or `@RestrictTo` Kotlin function with an expression body and no declared type, or a widened/narrowed return type (`List` to `Collection`, `Number` to `Int`) = MEDIUM (binary break). `internal`, `private` and tests are exempt. Do not ask for explicit API mode in a PR; raise it once as a team proposal (the repo has no `explicitApi()`).
**W1-3 Visibility of new declarations.** [https://kotlinlang.org/docs/api-guidelines-simplicity.html]
 New Kotlin top-level or class declaration used only inside the SDK and left public = MINOR (make it `internal`). New public one in an `@RestrictTo(LIBRARY_GROUP)` area: check the annotation is present.
**W1-4 `data class`, enum or sealed in public API.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 Property added or reordered in a public `data class`, or an enum/sealed entry added = MEDIUM (breaks `copy`, `componentN`, exhaustive `when`). New public `data class` in public API = MINOR (suggest a normal class). Wrappers that map an enum with `valueOf(...)` or `when`: MEDIUM. Exempt: `@RestrictTo` or SDK-internal use.
**W1-5 Missing `@JvmStatic` shows up as `Companion.` or `INSTANCE.` in Java.** [https://kotlinlang.org/docs/java-to-kotlin-interop.html]
 `grep -rn "Companion\.\|\.INSTANCE\." --include=*.java clevertap-*/src/main`. MEDIUM when the caller is a wrapper; MINOR in-module.
 Evidence (confirmed): `CTInboxController.java:383` calls `InboxV2Merger.INSTANCE.preWriteFilter(...)`; `Utils.java:560` calls `DownloadedBitmapFactory.INSTANCE.successBitmap(...)`. In-module, so MINOR.
**W1-6 New non-null parameter reachable from hybrid or Java callers.** [https://kotlinlang.org/docs/java-interop.html] [https://kotlinlang.org/docs/java-to-kotlin-interop.html]
 Kotlin adds `Intrinsics.checkNotNullParameter` to public non-null parameters. A wrapper passing a value built from JSON or a bridge can pass null = NPE in the host app. MAJOR if null is reachable; MEDIUM if only a mistyped call can do it. Calls from SDK-built values are safe.
**W1-7 Nullability truth on Java methods.** [https://developer.android.com/studio/write/annotations] [https://source.android.com/docs/setup/contribute/api-guidelines]
 A parameter that the body null-checks but is not `@Nullable` (or the reverse) = MINOR; Kotlin callers see a platform type. Changing an existing annotation is a source-compat change, not a free fix. Command-line lint does not enforce nullness annotations.
 Evidence (confirmed): `task/Task.java` lines 84-87 `addOnSuccessListener(@NonNull Executor, final OnSuccessListener<TResult> listener)` has no annotation on `listener` and the body does `if (listener != null)`. Same for `addOnFailureListener` (lines 57-59).
**W1-8 Coroutine scope ownership.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices] [https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-global-scope/]
 New `CoroutineScope(...)` expression inside a function body (not a stored field), or a stored scope with no `SupervisorJob`, name or cancel hook = MEDIUM. A queue of `Job`s that only grows (no `invokeOnCompletion { remove }`) = MEDIUM on a long-lived instance, MINOR if small and per-session. Scopes in tests, or children of an injected scope, are fine. `GlobalScope` is not used anywhere in `src/main` (keep it that way).
 Evidence (confirmed): `inapp/images/cleanup/FileCleanupStrategyCoroutine.kt` `clearFileAssets` builds `CoroutineScope(dispatchers.io()).launch` per call and adds each `Job` to a `ConcurrentLinkedQueue`; `stop()` only cancels, nothing removes finished jobs. Good pattern to compare: `inapp/AppLaunchInAppArbitrator.kt` line 40 `CoroutineScope(SupervisorJob() + dispatchers.io())` stored once.
**W1-9 A scope or `Job` held in a `var` and replaced at runtime.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 It must be private, `@Volatile` (or `AtomicReference`), and `launch` must use a captured local. MEDIUM if a stale read can launch into a cancelled scope and drop work; MINOR otherwise. A public `var` job is MINOR (encapsulation). If all access is on one thread, drop it.
 Evidence (confirmed): `network/ContentFetchManager.kt` line 48 `var parentJob = SupervisorJob()` is public and mutable; line 50 `private var scope` has no `@Volatile` and `resetScope()` (lines 187-190) reassigns both. Check whether `handleContentFetch` (line 55, reads `scope`) can run on a different thread than `cancelAllResponseJobs()` (called from `LoginController.asyncProfileSwitchUser`, which runs on the serial queue).
**W1-10 `CancellationException` must not be swallowed.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices] [https://kotlinlang.org/docs/exception-handling.html] [https://detekt.dev/docs/rules/coroutines]
 `catch (e: Exception|Throwable)` or `runCatching` whose body has a suspension point, or that runs in `launch`/`withContext`, needs a `catch (e: CancellationException) { throw e }` first = MEDIUM. No suspension point in the body = MINOR, say "currently harmless". A suspend call in `finally` needs `NonCancellable`. Mechanical check: detekt `SuspendFunSwallowedCancellation` (inactive by default in detekt; `allRules = true` in `gradle-scripts/detekt.gradle` turns it on) and `GlobalCoroutineUsage` (set `active: false` in `config/detekt/detekt.yml`; suggest, do not demand).
 Evidence (confirmed): good pattern in `network/ContentFetchManager.kt` lines 68-70 (`catch (_: CancellationException)` before `catch (e: Exception)`) and `AppLaunchInAppArbitrator.kt` lines 66-68 (rethrow, then `catch (t: Throwable)`).
 Check whether: `network/fetch/InboxFetchCall.kt` line 76 `catch (e: Exception)` inside `withContext` turns cancellation into `NetworkFailure`. The body calls `ctApiProvider().sendInboxFetch(body)`, which is a plain non-suspend function (`network/api/CtApi.kt:109`), so it is currently harmless (MINOR). `InboxDeleteCall.kt` (`catch (e: Exception)` at lines 45 and 64) and `AppBackgroundObserver.kt` (catches `Throwable` at lines 30, 34, 43): check whether any suspend call sits inside those try blocks.
**W1-11 Long loops in a coroutine need `ensureActive()` or `yield()`.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 A loop doing blocking file, network or DB work with no cancellation check cannot be cancelled = MINOR; MEDIUM when the scope is cancelled on user switch and the loop writes state. Check whether `FileCleanupStrategyCoroutine` per-URL `deleteData` work needs it (it uses `async` per URL, so only the launch is cancellable).
**W1-12 Hard-coded dispatchers.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices] [https://detekt.dev/docs/rules/coroutines]
 `Dispatchers.X` inside a class body (not as a default constructor parameter) makes the class hard to test = MINOR. Default constructor parameters are the recommended form. Evidence (confirmed): `inapp/delay/InAppSchedulerFactory.kt` lines 26 and 55 and `inapp/delay/InAppTimerManager.kt` line 40 use `Dispatchers.Default.limitedParallelism(...)` directly.
**W1-13 Mutable types and live views in public API.** [https://developer.android.com/kotlin/coroutines/coroutines-best-practices]
 Do not return `MutableStateFlow` or `MutableList` from public API. A returned live view (for example `CleverTapInstanceStore.all()` returns `instances.values`) that is later cleared is surprising = MINOR; ask for a doc line or a copy.
**W1-14 Annotation `@Target` and use-site targets.** [https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html]
 `@Target` change on a published annotation = MINOR. An annotation on a Kotlin property that Java reflection or R8 rules read, without `@field:` or `@get:` (`@Keep`) = MEDIUM. Low frequency (`@JvmName` has 0 uses here).
**W1-15 Thread annotations must match the real caller.** [https://developer.android.com/studio/write/annotations]
 New or changed `@WorkerThread`/`@MainThread` that disagrees with the caller: follow the call chain one level up = MEDIUM. A new public method doing I/O with no thread annotation = MINOR. Lint `WrongThread` is only a warning here (`abortOnError false`).
**W1-16 `catch Throwable` at SDK boundaries.** [https://proandroiddev.com/your-android-sdk-just-crashed-in-someone-elses-app-now-what-3586fc9f84af]
 Catch `Throwable` (not `Exception`) at executor threads, receivers and host callbacks so an `Error` never crashes the host; never inside a coroutine without rethrowing cancellation. Port rule: a Java `catch (Throwable)` turned into `catch (e: Exception)` is MEDIUM. Evidence (confirmed): `task/Task.java` `newRunnableForTask` catches only `Exception` (line 245).
