# Worked example: public API diff, core 8.6.0 (Maven Central) vs 9.0.0 (release/core_9.0.0 build)

Command: `bash scripts/public_api_diff.sh clevertap-android-sdk-8.6.0.aar clevertap-android-sdk-9.0.0.aar --out <dir>`
Scope: classes under `com.clevertap.`, public and protected members, Kotlin-internal mangled members dropped. About 6,600 members in each AAR (983 vs 992 classes). Runs in under 10 seconds.
Note: core 9.0.0 was not on Maven Central when this example was written (latest was 8.6.0), so the 9.0.0 side was a local build and the numbers below cannot be reproduced from Maven Central until 9.0.0 is published. Only the 8.6.0 side (983 classes, about 6,600 members) was re-checked later.

## Result
- Classes removed: 9. All are internal or compiler output: ExoPlayer v2 handles (`video.inapps.ExoplayerHandle`, `video.inbox.ExoplayerHandle`, `...$initExoplayer$1$1`, `ExoplayerPlayerListener`; documented 9.0.0 breaking change) and synthetic classes (`$WhenMappings`, `$onCreateView$1/2`).
- Classes added: 10 (`CleverTapInstanceStore`, `AppBackgroundObserver`, `customviews.InboxVideoStates` and its nested classes, `MediaPlayerRecyclerViewKt`, `$Companion` classes, listener lambdas). New, so not a break.
- Members changed: 11.
  - `BuildConfig` version constants: expected each release.
  - `CoreMetaData.getAllCustomSdkVersions()`: `HashMap<String,Integer>` -> `Map<String,Integer>`. Public method that wrappers' version registration is next to. A binary break for a wrapper compiled against 8.x that calls it; low risk because wrappers call `setCustomSdkVersion`, not the getter. To confirm in the wrapper repos: grep `getAllCustomSdkVersions`. Not in the changelog.
  - `InAppStore` methods became `synchronized`: modifier only, class is Kotlin `internal`.
  - Inbox `Media3Handle.startPlaying` and `InboxVideoPlayerHandle.startPlaying` gained a `long` parameter: both are Kotlin `internal` (the interface is `internal interface InboxVideoPlayerHandle`), but public in bytecode, so a binding generator sees them.
- Members removed from classes that still exist: 9. `VideoLibraryIntegrated.EXOPLAYER` (documented); `MediaPlayerRecyclerView.stop()/onPausePlayer()` (the class is `@RestrictTo(LIBRARY)`); inbox `Media3Handle` / `InboxVideoPlayerHandle` `pause()` and `handleMute()` (internal); `CTInboxListViewFragment.onPause()` (still inherited from `Fragment`); `CTInAppNativeHalfInterstitialFragment.isTabletFromDeviceType` (internal class).
- Members added to existing classes: 66, mostly the inbox video player rework and lifecycle callbacks on in-app media handlers. New abstract methods on `InboxVideoPlayerHandle` (`stop`, `release`, `setPlayerVolume`, `currentPositionMs`): interface is internal, so no wrapper implements it. `BaseEventQueueManager.flushOnAppBackground(Context)` is a new abstract method on a public abstract class: only matters for a subclass outside the SDK (none expected; confirm).
- `proguard.diff`: the three `com.google.android.exoplayer2` keep rules were removed. Intended.
- `manifest.diff`: no change in the core AAR manifest.
- Not visible in the diff but documented: `CleverTapAPI.getInstances()` still has the signature `HashMap<String, CleverTapAPI> getInstances()` but now returns a copy (`CleverTapInstanceStore.snapshot()`), never null. Behaviour change with the same signature (checklist B).

## Reading
No public signature break was found that a wrapper is known to call, except one return-type widening (`getAllCustomSdkVersions`) and the documented ExoPlayer removal. The honest summary sentence is: "javap diff of 8.6.0 vs 9.0.0: 9 classes removed (ExoPlayer v2 handles and synthetic classes), 11 members changed (version constants, one `HashMap` -> `Map` return type, internal signature changes), 9 members removed (internal or documented); wrapper builds and behaviour not verified."

## Second test pair (module)
`push-templates` 2.6.0 vs 2.7.0 (both from Maven Central): 0 classes removed, 18 added (Android 16 `ProgressStyle` and track renderer classes). Shows the script works on a module AAR and on a pure additive release.
