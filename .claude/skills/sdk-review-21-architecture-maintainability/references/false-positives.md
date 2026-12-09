# Phase 21 (architecture and maintainability) false positives and over-claims

Check these before reporting. The rule of the phase is "judge the diff, not the legacy". If a structure is old, say `PRE-EXISTING` (MINOR at most) or drop it. No cost to a maintainer or integrator, no finding.

## Accepted legacy structure (do not report as new problems)
- The big import cycle: 24 of 29 package nodes are in one strongly connected set, held together by the `(root)` package (`CleverTapAPI`, `Constants`, `Utils`, `CoreMetaData`...). Reporting "there is a cycle" is noise. Report only a NEW edge, a NEW two-way pair, or a new plumbing -> feature edge. `import_graph.py` prints "new link inside the big cycle" for any new edge; that line alone is not a finding, the direction rule is.
- `response` package importing `inapp`, `inbox`, `variables`, `displayunits`, `pushnotification`, `product_config`: each `*Response` handler parses a server field for its feature. It is the dispatcher layer, so these edges are by design. Same for `login` (resets every feature on user switch) and `profile`.
- `CleverTapAPI.java` at 4,000+ lines and 200+ public methods is the public facade. Adding ONE public method that mirrors a new feature is expected; flag it only if the method contains logic instead of delegating.
- `CleverTapFactory.getCoreState` is one long function by design (a flat wiring list: 73 constructions, low complexity cc about 6). Length alone is not a finding; logic inside it (branches, parsing) or a second order-dependent block is.
- `CoreState` with 35 properties is the service locator that features read from. New property for a new manager: fine. Flag only wiring that bypasses it.
- Process-global statics that really are global: `CleverTapAPI` handlers and debug level, `ManifestInfo` manifest values, `CoreMetaData` foreground state, `CleverTapInstanceStore` (an `internal object` with its own lock). Do not report them again; report NEW per-account state added next to them.
- `Constants.java` and `Utils.java` as shared buckets: only a finding when a feature-specific constant is added to the shared file while the feature already has its own constants object.
- pushtemplates importing `sdk.Constants`, `CleverTapInstanceConfig`, `CleverTapAPI`, `Logger`, `Task`, `CTExecutorFactory`, `pushnotification.*`, `bitmap.*`, `network.DownloadedBitmap*` (38 + 18 + 8 + 6 + 4 imports today). The add-on uses core by design. Only a NEW import of a class that is clearly internal (db, inapp, inbox, variables, response) is a finding.
- Many Kotlin `object`s (about 70): stateless helpers (`InAppActionParser`, `EvalRules`, `JsonFlattener`, `UrlHashGenerator`, `ToBitmap`...) are fine. The finding is an `object` with `var` state or a mutable collection, or an `object` that fetches per-account services itself.
- `CTInAppBase*Fragment` family and the 20 in-app fragments: a base-class hierarchy already exists. Similar `onCreateView` bodies across Native/Html variants are known; flag only a NEW copy that skips an existing base-class hook.
- `catch (Throwable)` at SDK entry points: the strategy is "never crash the host app" (437 catches). Flag only a catch that hides a failure with no log on a data path.
- `Exception`-swallowing and wide `try` blocks in ported Java code: port-first.

## Port-first Kotlin migration (SDK-5701): code that mirrors Java on purpose
- Kotlin that looks like Java (explicit getters, `!!`, `if (x != null)`, `lateinit`, `companion object` constants, `@JvmStatic`, `@Synchronized`, big `when`, same method order and same long methods) in a PR that is a port: do NOT ask to refactor, split, or rename. The goal of the PR is equivalence. The scan section 0 lists ported pairs (Java deleted, Kotlin added); on those files only judge equivalence (Phase 1) and the new-state rules in section B.
- Size growth reported for a ported file compares the Kotlin file with its Java twin (the script does this). A port that is 10 to 20 percent longer is normal.
- `@JvmStatic`, `@JvmField`, `@JvmOverloads`, `internal` with `@RestrictTo`, and `object` replacing a Java static class: needed for binary compatibility with hybrids. Not duplication, not "unneeded".
- A port that keeps a `static` mutable field as an `object` property: unchanged behaviour; list it under PRE-EXISTING only.
- Do not demand DI, coroutines, sealed classes, or data classes in a port PR. Offer them as a follow-up in Dropped / narrowed.

## Generated, vendored and non-product code
- `gif/GifDecoder.java` (937 lines, long methods `setPixels`, `decodeBitmapData`): vendored decoder; skip complexity.
- `PushPreviewKey.of()` (233 lines, cc about 98) is a flat lookup table; complexity is a counting artifact of the `when`/`->` branches. Only a finding if logic is added inside the branches.
- Files under `build/`, `generated`, Room/ViewBinding output, `BuildConfig`, `R.java`, `docs/`, `templates/`, `sample/`, `instantapp/`, and anything under `src/test` or `src/androidTest`: not reviewed by this phase (test structure is Phase 7).
- Large string/JSON constant blocks and `Constants` growth in a new feature's first PR.

## Script false positives (the scripts are text heuristics)
- `arch_scan.sh` "Kotlin `var` inside an `object`..." looks only at the nearest enclosing block by indentation; confirm it is really an `object`/`companion` and not a nested class or a local function.
- "Static access to instances" also matches Activities and Fragments, which have no other way to find the instance (the Android framework creates them). Report only when the class could have received the controller by constructor.
- "Android framework imports added to non-UI classes" lists every `import android.content.Context`; a `Context` parameter in a stores/factory class is normal. Report when logic needs `Context` for something a value could replace.
- "New public Kotlin classes" includes classes with an `internal constructor` and `*Receiver`/`*Worker` classes that the manifest must reach (they must be public). Check the manifest.
- "Copy-paste hints" matches 6 normalized lines; boilerplate (builders, `when` arms, JSON key lists) matches often. Open both places and compare behaviour before reporting.
- Method length/complexity: braces inside raw strings or comments can confuse the counter, expression-bodied Kotlin functions are skipped, and complexity counts every `if`, `&&`, `->`. Treat as a pointer; confirm by reading.
- `import_graph.py` reads only `import` lines. Same-package use, fully qualified names in code, reflection, and Kotlin type aliases are invisible; wildcard imports count once.
- Package names under `com.clevertap.android.sdk` are the nodes; a class that moves between packages shows as a "new edge" even if the logic did not change. Check for a rename/move PR before reporting a burst of new edges.

## Over-claims to avoid
- "Violates SOLID" with no concrete cost. Name the next change that gets harder.
- "Should be an interface" for a class with one implementation and no test need. Ask only where tests or the add-on boundary need the seam.
- "Make it internal" for a class that hybrid wrappers or add-ons call. Check `clevertap-pushtemplates`, `clevertap-hms`, `clevertap-geofence` and the `hybrid-sdk-impact` wrapper table first.
- "Static state" for a `private static final` constant or an immutable `Set`. Only mutable state counts.
- Demanding a refactor of an old method that the PR touched by one line.
- Comparing line counts across a file that was split or moved in the same diff; compare the sum.
