# Phase 15 false positives and over-claims

Read the real source and the diff again. This list is a prompt to be careful, not an excuse to skip.

## Do not report (usually wrong)
- Anything in the "removed" list that is a compiler artifact: `Foo$WhenMappings`, `Foo$onCreateView$1`, `Foo$$inlined$...`, `$Companion` additions. Not API.
- Items in `BuildConfig` (`VERSION_NAME`, `VERSION_CODE`, `SDK_VERSION_STRING`) changing: every release does this.
- A removed or changed member of a Kotlin `internal` class or an `@RestrictTo(LIBRARY...)` class (for example `InAppStore`, the inbox `Media3Handle`, `InboxVideoPlayerHandle`, `MediaPlayerRecyclerView`, `CTInAppNative*Fragment` helpers): not wrapper API. Confirm in the source and in `wrapper-matrix.md`. (Still note the .NET binding point from the checklist only if a binding references the class.)
- `synchronized` appearing on a method signature in javap: a modifier, not a signature break.
- "Method `onPause` removed from a Fragment subclass": the method is inherited from `Fragment`; the signature is still callable. Check the parent.
- `VideoLibraryIntegrated.EXOPLAYER` removed, ExoPlayer keep rules removed from `proguard.txt`, Media3 needed for video: documented 9.0.0 breaking change. Report only missing wrapper guidance, not the break itself.
- `CleverTapAPI.getInstances()` returning a copy and never null: documented in the 9.0.0 notes. Report only if a wrapper is known to mutate the returned map (grep the wrapper repo).
- AGP 9.1.1 / Gradle 9.3.1 / compileSdk 37 used to build the SDK: the 9.0.0 changelog states host requirements did not change. Report only if the AAR metadata (`aar-metadata.properties`) or Kotlin metadata raises a host requirement above the stated one.
- "Wrapper X will break" with no symbol: name the exact call in the wrapper repo or write a QUESTION.
- `@JvmOverloads` missing on a method that has no default args.
- Added public API (new classes or members): safe for callers. Only abstract/interface additions matter.
- Wrapper repo style or bug findings: out of scope.

- "`implementation` dependency should be `api`" or the reverse: judge by what the public signatures expose. Types only in internal classes do not matter. Optional `compileOnly` libraries (Media3, Glide, Firebase) are the host's choice.
- "Wrapper needs a new `<framework>` or NuGet for an optional `compileOnly` library": wrappers may already ship it. Say "to confirm in the wrapper repo".
- "Default method on a public interface breaks .NET bindings": a question, not a break, until the binding repo is checked.
- "New listener setter leaks the first engine": the wrapper decides engine lifecycle. Report only the SDK-side shape (last-writer-wins or additive) when it changed.
- "`aarMetadata.minCompileSdk` is lower than compileSdk 37": intended (`gradle-scripts/commons.gradle`: 35 vs 37). Report only a change of this value.

## Narrowed (report only the narrowed form)
- "Return type changed `HashMap` -> `Map`": binary-incompatible only for callers compiled against the old descriptor (Java/Kotlin wrappers compiled against 8.x that are run with a 9.x AAR without recompiling). Wrappers that are rebuilt against the new AAR are source-compatible unless they assign to `HashMap`. State which case applies.
- "Callback thread changed": only matters for wrappers that touch UI or non-thread-safe state in the callback; name which.
- Meta-data key changes: only breaking if a wrapper reads or sets that key.
- Transitive dependency change: only breaking if the wrapper's feature uses it; check `api` vs `implementation` in the POM/Gradle first.
- Minimum native versions: wrappers pin versions, so a break only reaches users when the wrapper updates. Severity is for the next wrapper release, say so.

## Process lessons
- Compare against the last released AAR, not the previous commit.
- javap proves signatures. Say clearly what it does not prove (behaviour, annotations, Kotlin visibility, wrapper builds).
- Earlier hybrid reviews had several plausible claims refuted after reading the real code (RN number `2` becomes `2.0`; RN undefined props on new arch; Cordova `CDVAppDelegate` collisions). Verify in source before reporting a wrapper-side effect.
- Cross-platform divergence (Android vs iOS for the same JS/Dart call) is a finding on its own (MEDIUM), but needs a device run: put it in Not verified if not run.
