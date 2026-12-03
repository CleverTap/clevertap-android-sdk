## CleverTap Android SDK CHANGE LOG
### Version 9.0.0 (December 3, 2026)

#### New Features
* **Android 17 Support:** Adds support for Android 17, making the SDK compliant with Android 17 requirements. Details [here](https://developer.android.com/about/versions/17/summary)

#### Breaking Changes
* **ExoPlayer Support Removed:** Removes ExoPlayer (`com.google.android.exoplayer2`) support, as announced in 8.1.0.
  Apps must use Media3 (`androidx.media3`). Without Media3, video and audio In-Apps are not shown, and App Inbox
  messages with video or audio are deleted from the device. Messages that the SDK fetches again come back when
  Media3 is added later; messages that arrive inside event responses may not come back. The SDK logs a message.
  **Add Media3 before updating to 9.0.0.** The enum value `VideoLibraryIntegrated.EXOPLAYER` is removed. See
  [Migrating from ExoPlayer to Media3](EXAMPLES.md#migrating-from-exoplayer-to-androidx-media3).

#### Improvements
* **Build Tools:** The SDK is now built with Android Gradle Plugin 9.1.1, Gradle 9.3.1 and compileSdk 37.
  App requirements do not change: compileSdk 35 or higher, Android Gradle Plugin 8.1.1 or higher,
  minSdk 23 and Kotlin 1.9 or higher, the same as 8.6.0.
* **App Inbox Videos:** A video now continues from where it was left when you scroll away and back, rotate the
  screen or return to the inbox. A video that was unmuted keeps its sound, and a new video starts muted from the
  beginning. The inbox now uses one video player for all rows instead of creating a new one for each row.
  A video keeps playing while a dialog is shown over the inbox, and the players of tabs that are not visible are released.
* **App Inbox Video Play Button:** A video row that is not playing now shows a play button. Pressing it plays that
  video and stops the one that was playing. If the video is cut off, the list scrolls just enough to show it first.
  The video you pressed keeps playing after a rotation or a tab change. Before, a video that did not autoplay, such
  as the second of two videos that both fit on the screen, could not be played.
* **App Inbox Video Placeholder:** A video row now shows a plain grey area instead of the video camera icon, until
  its poster loads or if the poster cannot load. A video without a poster shows it always.
* **App Inbox Video Start (Media3):** With Media3 older than 1.6.0, a video now starts after 1 second of data instead
  of 2.5 seconds, and after a stall at 2 seconds instead of 5. Media3 1.6.0 and newer already use these values.
  The buffer stays at 50 seconds.
* **Faster Event Delivery On Background:** The SDK now tries to send queued events as soon as the app moves to the background, instead of waiting for the next scheduled flush. If the device is offline, the events stay queued and are sent later.
* **Module Versions Reported:** The versions of the Push Templates, Huawei Push and Geofence SDKs are now read from
  their manifest meta-data and reported to CleverTap.
* **List And Map Parameters:** `addMultiValuesForKey`, `setMultiValuesForKey`, `removeMultiValuesForKey`,
  `deleteInboxMessagesForIDs`, `markReadInboxMessagesForIDs`, `pushChargedEvent`,
  `pushDisplayUnitElementClickedEventForID`, `pushDisplayUnitElementViewedEventForID` and
  `CTProductConfigController.setDefaults` now take a `List` or `Map` instead of an `ArrayList` or `HashMap`, so
  `listOf(...)`, `mapOf(...)` and `List.of(...)` work. Existing code that passes an `ArrayList` or `HashMap` compiles
  unchanged, and apps built against 8.x keep working. The SDK copies the collection, so changing it after the call
  has no effect.
* **Keep Rules For Variables And In-App JavaScript:** The SDK now ships consumer ProGuard/R8 rules that keep the
  names of `@Variable`-annotated fields and `@JavascriptInterface` methods (used by the In-App JavaScript bridge),
  so release builds no longer need their own keep rules for them. See [Variables](Variables.md).

#### Bug Fixes
* **In-Apps And App Launched For Accounts Created In Code:** Fixes In-Apps not showing and `App Launched` not being sent for an account created in code after the first screen is open.
* **Duplicate SDK Instances:** Fixes two SDK instances being created for the same account when it is first used from
  different threads at the same time, for example from a push receiver and the app. The Device ID is now resolved
  before the other first-launch work for the account starts.
* **Memory Leak On Instance Creation:** Fixes an Activity or Fragment being kept in memory by the SDK when the
  instance was first created from that Activity or Fragment.
* **Push Primer On Foldables:** Fixes the app closing when the push primer is shown after a fold.
* **Half-Interstitial In-App:** Fixes the In-App being cut off in portrait on unfolded foldables.
* **App Inbox Video Container:** Fixes an old video container showing next to another message in App Inbox after a video row was scrolled off screen.
* **Client-Side In-Apps Not Cleared:** Fixes an issue where client-side In-Apps were not removed when the server sent an empty list.

#### Behaviour Changes
The SDK is now written in Kotlin. Java callers and the binary API are unaffected, except for the
SDK-internal classes below and these calls that pass an explicit `null`:
* About 80 classes that were public only by accident are now SDK-internal, for example `AnalyticsManager`,
  `CallbackManager`, `DeviceInfo`, `InAppFCManager`, `LoginController`, `CTInboxController`,
  `CTProductConfigConstants`, `CTFeatureFlagConstants` and `LoginConstants`. They were never part of the
  documented API. Kotlin code can no longer use them, and Java code that does gets a lint `RestrictedApi`
  error. A few of them (`SCDomainListener`, `NotificationRenderedListener`, `MainThreadExecutor`,
  `CTWorkManagerAccessor` and the HMS `IHmsMessageHandler`) stay JVM-public with `@RestrictTo`: Kotlin code
  that uses them still compiles, but lint reports `RestrictedApi`. `com.clevertap.android.sdk.Utils` (its
  constructor is now private) and `task.Task` (its protected fields are now private) are narrowed too. Some
  members also changed shape: an app built against 8.x that reads
  `CTProductConfigConstants.DEFAULT_VALUE_FOR_BOOLEAN` now fails with `NoSuchFieldError`, and
  `BaseCallbackManager._notifyInboxMessagesDidUpdate()` (public abstract in 8.6.0) was removed, so code
  compiled against 8.x that calls it fails with `NoSuchMethodError`. The full list is in
  section F of [KotlinMigrationPublicSurface.md](KotlinMigrationPublicSurface.md).
* Undocumented SDK internals are no longer public API. Kotlin and Java apps that used them get compile
  errors, or `NoSuchMethodError` when code built against 8.x runs (constants still link, as they are inlined):
  * `CleverTapAPI`: `getInstances`, `setInstances`, `isDevelopmentMode`, `NOTIFICATION_TAG`, the Kotlin
    properties `geofenceCallback` and `isInboxFetchDisabledForSession`, and `messageDidClick`/`messageDidShow`
    (`CleverTapAPI` no longer implements `CTInboxActivity.InboxActivityListener`).
  * `CleverTapInstanceConfig`: `isBeta`, `isDefaultInstance`, `isCreatedPostAppLaunch`, `KEY_ENCRYPTION_LEVEL`,
    the protected statics `createDefaultInstance` and `createInstance(String)`, and the Kotlin properties
    `isBackgroundSync` and `isDisableAppLaunchedEvent` (call `setBackgroundSync(...)` and
    `setDisableAppLaunchedEvent(...)`).
  * `CTInAppNotification`: the caps, TTL and layout getters (`maxPerSession`, `totalDailyCount`,
    `totalLifetimeCount`, `isExcludeFromCaps`, `timeToLive`, `isLocalInApp`, `fallBackToNotificationSettings`,
    `isRequestForPushPermission`, `swipeToDismiss`, `isPortrait`, `isLandscape`, `landscapeImageUrl`),
    `HTML_DEFAULT_ASPECT_RATIO` and `defaultTtl()`.
  * Model and helper internals: `CTInAppType.fromString`, `InAppActionType`, `db.Table`,
    `PushType.toJSONObject`/`fromJSONObject`/
    `getTokenPrefKey`/`getCtProviderClassName`/`getMessagingSDKClassName` (its constructor and `getType` stay),
    `CTDisplayUnitType.type`, `CTInboxMessageContent.setPosterUrl`, the `CTLocalInApp` `Builder1`–`Builder6`
    constructors and its `IS_LOCAL_INAPP`/`FALLBACK_TO_NOTIFICATION_SETTINGS` keys, `Var.update`/
    `triggerFileIsReady`, `CustomTemplateContext.getArgumentValues`/`getLogger`, the
    `ActivityLifecycleCallback` constructor and the `video.VideoLibraryIntegrated` enum.
  * The SDK callbacks of the deprecated controllers: `CTFeatureFlagsController.updateFeatureFlags`,
    `setGuidAndInit`, `resetWithGuid`, `getGuid`, `isInitialized`, and `CTProductConfigController.onFetchSuccess`,
    `onFetchFailed`, `setArpValue`, `resetSettings`, `setGuidAndInit`.

  Members that CleverTap's own SDKs and wrappers call stay JVM-public but are marked `@RestrictTo` (lint
  `RestrictedApi` only): `CleverTapAPI.pushSignedCallEvent`, the geofence event methods and
  `setLocationForGeofences`, `CleverTapDisplayUnit.toDisplayUnit`,
  `PushNotificationHandler.isForPushTemplates`/`onActionButtonClick`, `VariableCallback.setVariable`,
  `CTFirebaseMessagingReceiver.onNotificationRendered`, `HttpBitmapLoader.HttpBitmapOperation` and
  `DownloadedBitmap.Status`. `CleverTapAPI.setLibrary`, `isAppForeground`, `setAppForeground`, `pushError` and
  `ActivityLifecycleCallback.registered` stay public API: integration partners outside CleverTap (Segment,
  Rudder, Leanplum) call them.
* These classes are now final, and so are their methods: `CleverTapAPI`, `CleverTapInstanceConfig`,
  `CTInboxMessage`, `CTInboxMessageContent`, `CTInboxStyleConfig`, `CleverTapDisplayUnit`,
  `CleverTapDisplayUnitContent`, `Var`, `PushType`, `PushNotificationHandler`, `UTMDetail`, `EventDetail`,
  `CTWebInterface` and the deprecated `CTFeatureFlagsController`, `CTProductConfigController` and
  `ProductConfigSettings` (the protected `Parcel` constructors of `CTInboxStyleConfig` and
  `CTInboxMessageContent` are now private). Nothing changes at runtime; tests that mock them need Mockito 5+
  or the `mockito-inline` mock maker.
* `CleverTapAPI.parseVariables((Object[]) null)` and `parseVariablesForClasses((Class[]) null)` now throw a
  `NullPointerException` (it was logged and ignored before). Passing classes or instances, including null
  elements, is unaffected.
* `CleverTapAPI.getUserEventLog(null)` and `getUserEventLogCount(null)` now throw `IllegalStateException`
  instead of `NullPointerException`.
* Kotlin subclasses of `CTFcmMessageHandler` or `CTHmsMessageHandler` that override
  `processPushAmp(context, message)` must declare `message` nullable (`RemoteMessage?`); a null message is
  ignored (FCM) or logged (HMS), as in earlier versions. Java subclasses are unaffected.
* A custom `CTPushProvider` that calls `onNewToken(token, null)` no longer reaches the app's
  `DevicePushTokenRefreshListener` (8.x called it with a `null` type). Pass the provider's push type. FCM and
  HMS are unaffected.

##### Kotlin source changes
These affect Kotlin code only. Java callers and implementers are unaffected.

**Unchanged.** Core calls (`pushEvent`, `onUserLogin`, `pushProfile`, ...), SAM lambdas, property syntax
(`cleverTapAPI.inboxMessageCount`), qualified statics (`CleverTapAPI.getDefaultInstance(context)`,
`CleverTapAPI.LogLevel.DEBUG`, `HmsConstants.HPS`, `PushConstants.FCM`), `import ...PTConstants.PT_ID` and
`import ...HmsConstants.HPS`, and callback overrides written either way (except
`DevicePushTokenRefreshListener`, below):
```kotlin
override fun onDisplayUnitsLoaded(units: ArrayList<CleverTapDisplayUnit>?) { }  // compiles
override fun onDisplayUnitsLoaded(units: ArrayList<CleverTapDisplayUnit>) { }   // also compiles
```

**`FetchInAppsCallback` takes a lambda.** It is now a `fun interface`, so `cleverTapAPI.fetchInApps { isSuccess -> }`
compiles; `object : FetchInAppsCallback` still works.

**`CleverTapAPI.DevicePushTokenRefreshListener` is now a Kotlin interface.** An override must declare both
parameters nullable, as Android Studio generated them for 8.x. A lambda is unaffected:
```kotlin
override fun devicePushTokenDidRefresh(token: String?, type: PushType?) { }  // compiles
override fun devicePushTokenDidRefresh(token: String, type: PushType) { }    // 9.0: "overrides nothing"
cleverTapAPI.setDevicePushTokenRefreshListener { token, type -> }            // compiles
```

**Display unit metadata is typed `HashMap<String, Any>`.** `CleverTapDisplayUnit.getMetaDataForContent` and
`CleverTapDisplayUnitContent.getMetaData` never contain `null` values. An inferred type compiles unchanged; a
variable declared as `HashMap<String, Any?>` must change:
```kotlin
val meta = unit.getMetaDataForContent(0)                         // compiles
val meta: HashMap<String, Any?> = unit.getMetaDataForContent(0)  // 9.0: declare HashMap<String, Any>
```

**Getters that can return `null` are now typed `T?`.** Add `?.`, `?:` or a null check:
```kotlin
// 8.x
val id: String = cleverTapAPI.cleverTapID
val title: String = inboxMessage.title
// 9.0
val id = cleverTapAPI.cleverTapID ?: ""
val title = inboxMessage.title.orEmpty()

// 8.x
val config = CleverTapInstanceConfig.createInstance(context, "ACCOUNT_ID", "ACCOUNT_TOKEN")
config.setDebugLevel(CleverTapAPI.LogLevel.DEBUG)
// 9.0: null only when accountId or accountToken is null
val config = CleverTapInstanceConfig.createInstance(context, "ACCOUNT_ID", "ACCOUNT_TOKEN") ?: return
config.setDebugLevel(CleverTapAPI.LogLevel.DEBUG)
```
This applies to `cleverTapID`, `CleverTapInstanceConfig.createInstance`, `getDefaultInstance(context, accountId)` and `instanceWithConfig`,
`getProperty` and `getProfile`, `getInboxMessageForId` and the inbox and display unit model getters
(`CTInboxMessage.title`, `CTInboxMessageContent.message`, `CleverTapDisplayUnit.contents`, ...),
`defineVariable`, `defineFileVariable` and `getVariable`, `productConfig()` and `featureFlag()`,
`Var.stringValue()`, `numberValue()` and `kind()`, and the `UTMDetail` getters. For a file variable,
`value()` is `null` until the file is downloaded, so read it as `String?`.

**Overrides of these parameters must be declared `T?`**, because the SDK does pass `null`:
```kotlin
// 8.x
override fun onLocationUpdates(location: Location) { }
// 9.0
override fun onLocationUpdates(location: Location?) { }
```
The others are the `actionExtras` of `InAppNotificationListener.onDismissed`, the `applicationContext`
and `pushType` of `NotificationHandler.onMessageReceived`, and `processPushAmp` (see Behaviour Changes).

**Static imports** of `CleverTapAPI`, `CleverTapInstanceConfig`, `Logger` and other companion members need
`.Companion` (`import com.clevertap.android.sdk.CleverTapAPI.Companion.getDefaultInstance`); qualified calls
such as `CleverTapAPI.getDefaultInstance(context)` are unchanged.

#### Notes
* **`@Variable` Fields:** Do not declare `@Variable` fields as `final`. Apps that target Android 17 cannot
  change `static final` fields, so their values are not updated. See [Variables](Variables.md).
* **Portrait-Only In-Apps On Tablets:** Apps that target Android 17 can no longer keep a portrait lock on
  large screens (600dp and up), so they run in landscape when the tablet is held that way. In-Apps created
  for portrait only are not shown in landscape, except header, footer and Picture-in-Picture (PIP) In-Apps, which
  can still appear in landscape. If your app runs only in portrait, select both Portrait and
  Landscape when creating the In-App campaign.
* **`CleverTapAPI.getInstances()`:** Now returns a copy of the registered instances and never returns `null`
  (an empty map before the first instance). Changes made to the returned map, such as `clear()`, `remove()` or
  `put()`, no longer change the SDK's own list of instances.

### Version 8.6.0 (November 10, 2026)

#### Improvements
* **Send Test Previews:** Hardens how Send Test previews (In-App, App Inbox, Display Unit) are opened.
  A preview is now shown only when the preview push actually reached the SDK; previews from any other
  launch Intent are ignored. Apps that render push themselves must keep calling
  `pushNotificationViewedEvent(extras)` after showing the notification, as already documented.
* **Large In-App Queue Handling:** Improves how the SDK handles a very large queue of In-Apps waiting to
  be shown. If the queue grows too large to save or read, the SDK now drops it instead of crashing with an
  `OutOfMemoryError`, and reports the drop to CleverTap on the next event.

#### Bug Fixes
* **Crash With Very Large Custom HTML In-Apps:** Fixes an app crash (`TransactionTooLargeException`)
  when a full-screen custom HTML In-App with a very large HTML payload is shown. Regular In-Apps were
  not affected. The In-App screen now receives only the In-App id and reads the In-App from memory,
  instead of receiving the whole In-App through the Intent.
* **Full-Screen In-App After The App Is Killed:** If Android kills the app while a full-screen In-App
  is on screen, the In-App is shown again when the user returns, as long as its time to live has not
  passed. It is not counted again (no second `Notification Viewed`).
* **App Crash At Start In R8 Release Builds With AGP 9:** Fixes a crash at app start
  (`NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init>`) in minified release builds made
  with AGP 9. The SDK now ships the Room constructor keep rule. No effect on AGP 8 apps.
* **SSL Pinning Not Applied:** Fixes SSL pinning (`CLEVERTAP_SSL_PINNING`) silently falling back to normal
  HTTPS because the bundled certificate could not be loaded. Pinning is now applied when enabled and
  trusts the five Amazon Trust Services root certificates. If you use pinning with a custom proxy or
  handshake domain, make sure that domain's certificate chains to an Amazon Trust Services root, or SDK
  requests will fail. If pinning cannot be set up on a device, the SDK logs an error and uses normal HTTPS.
* **WorkManager Compatibility:** The SDK now works with WorkManager 2.9.1 through 2.10.2 (the version the SDK
  ships with).

### Version 8.5.0 (October 15, 2026)

#### New Features
* **Live Updates:** The SDK can now power CleverTap-driven Live Updates — a single,
  continuously-updating notification that surfaces real-time information (for example a live score or a
  delivery's progress) and is refreshed remotely without the user reopening the app. On Android these
  are delivered as ordinary FCM pushes, rendered by the Push Templates `pt_progress` template (v2.7.0)
  or a custom `ICleverTapLiveUpdateNotificationFactory`, so there is no token or activity-registration
  step. Each update is keyed by `wzrk_activityId`, from which the SDK derives a deterministic
  notification id so successive `update` and `end` pushes refresh the same notification in place. A
  single `Live Activity` lifecycle event is raised with a `state` field (Started / Updated / Ended /
  Dismissed). See [Live Updates](CTLIVEUPDATES.md).
* **Native Display Frequency Caps:** Adds frequency-cap support for Native Display (Display Units). A
  campaign is only held back once your app has reported those impressions with
  `pushDisplayUnitViewedEventForID`. Supports server-side and legacy caps — session, daily,
  per-day / per-week, and lifetime — with per-channel state kept fully separate from In-App frequency
  caps. See [Native Display Frequency Caps](NativeDisplayFrequencyCaps.md).
* **Native Display Split-Click and View Attribution:** Adds per-element and per-slide (carousel) click
  and view attribution for Native Display units, aligned with iOS. The click action and data are
  derived from the item URL, so attribution works even for items without explicit metadata.

#### API Changes

* **New:** Adds the following public APIs:
  * `CleverTapAPI.setLiveUpdateNotificationFactory(ICleverTapLiveUpdateNotificationFactory)` / `getLiveUpdateNotificationFactory()`: Set or get the factory that builds Live Update notifications without a `pt_id`
  * `ICleverTapLiveUpdateNotificationFactory`: The interface to implement to build a Live Update notification yourself
  * `CleverTapAPI.handleLiveUpdateDismissed(Context, Bundle)`: Records the `Dismissed` event when your factory sets its own `deleteIntent`
  * `pushDisplayUnitElementViewedEventForID(String, HashMap)` / `pushDisplayUnitElementClickedEventForID(String, HashMap)`: Record views and clicks on a single slide or element of a Native Display unit
  * `CleverTapDisplayUnit.getMetaDataForContent(int)`: Returns the data to pass to the per-slide view and click APIs
  * `CleverTapAPI.fetchNativeDisplayMeta()`: Requests fresh Native Display frequency-cap rules mid-session

#### Behavior Changes
* `pushDisplayUnitViewedEventForID` now counts toward Native Display frequency caps, so call it once
  per real impression rather than on every bind or scroll.
* The App-Launch In-App can now wait up to 3 seconds for personalized (recommendations) content
  before it is shown.

#### Bug Fixes
* **App-Launch In-Apps with Recommendations:** Fixes App-Launch In-Apps personalized with
  recommendations sometimes showing twice, and Native Display units being lost after a
  recommendations fetch.
* **App Inbox Video Not Playing on Tab Switch:** Fixes App Inbox video not (re)playing when switching
  to a tab that contains a video message. Playback now triggers when the pager becomes idle, instead of
  mid-animation on `onResume`, with a retry after layout so a tab restored after rotation is also
  covered. Also fixes a blurry video placeholder shown for messages without a poster.
* **In-App Frequency Caps Reset One Period Late:** Fixes "N times in D days/weeks" In-App caps
  resetting a day (or week) later than on iOS. The day/week window now starts at the first midnight,
  matching iOS. This also fixes the same issue for Native Display day and week caps.

### Version 8.4.1 (August 7, 2026)

#### New Features
* **Spin-the-Wheel and Scratch Card Templates:** Adds Spin-the-Wheel and Scratch Card gamified
  template support to Advanced InApp Builder in-app notifications.
* **Dismiss PIP In-App API:** New `dismissPipInApp()` method on `CleverTapAPI` dismisses the
  currently visible Picture-in-Picture (PIP) In-App notification. Safe to call from any thread;
  a no-op when no PIP is visible, and other in-app types are never affected.
    * **Note:** Dismissing frees the in-app display slot, so the next queued in-app (if any) may
      show immediately. To keep a screen free of all in-apps, pair this with
      `suspendInAppNotifications()` on screen entry and `resumeInAppNotifications()` on exit.
* **HTML Header/Footer In-Apps Without FragmentActivity:** Custom-HTML header and footer in-app
  notifications can now render when the host Activity is not a `FragmentActivity` — for example
  Unity or Unreal game engines. Opt-in via the `CLEVERTAP_INAPP_FRAGMENTLESS_BANNERS` manifest
  flag; default off, so existing integrations are unaffected.

#### Bug Fixes
* **App Inbox Pull-to-Refresh:** Fixes an issue where the built-in App Inbox did not repaint the
  message list after a pull-to-refresh — newly fetched messages only appeared after closing and
  reopening the inbox.

### Version 8.4.0 (July 28, 2026)

#### New Features
* **Split of Clicks:**
    Adds per-element click attribution to In-Apps `Notification Clicked` event across all in-app templates. Also adds configurable 
    swipe-to-dismiss gesture for In-Apps, and tracks these dismissals as Notification Clicked events.
    
#### Improvements
* **Accessibility:**
    Enhances accessibility across In-App notifications and App Inbox with dynamic text scaling, screen-reader announcements and 
    content descriptions (close button, images, media controls), a larger 48dp dismiss-button tap area, and corrected carousel 
    TalkBack navigation — helping apps meet accessibility standards.
    
#### Bug Fixes
* **App Inbox on Android 6.0 – 10:** Fixes a critical issue where App Inbox messages were never saved on the device, leaving the inbox permanently empty on Android 6.0 through Android 10 (API 23 – 29). The SDK was using a SQLite statement (`UPSERT`) that needs SQLite 3.24.0 or newer, which Android only ships from Android 11 onwards, so every inbox write failed silently on older devices. Present in `v8.2.0` and `v8.3.0`.
    * **Note:** This affects **every account using App Inbox**, not only those enabled for App Inbox Cross-Device Sync. Messages delivered the classic way and messages delivered through Cross-Device Sync are saved by the same code, so both were affected.
    * **Note:** No code change or migration is required on your side. After updating, messages reappear automatically on the next inbox fetch.
* **Crash while playing video on Android 6.0:** Fixes an `AbstractMethodError` crash seen when a Picture-in-Picture (PIP) In-App notification played a video on Android 6.0 (API 23). Media3's `Player.Listener` interface relies on Java 8 default methods, which Android 6.0 does not support at runtime, so any callback the SDK had not explicitly overridden crashed the app. The SDK's shared `Media3PlayerListener` now implements all of them. Only affects apps whose `minSdkVersion` is below 24.
    * **Note:** This listener is shared by every Media3 video surface, so the fix also protects In-App video and App Inbox video playback on Android 6.0, not only PIP.

### Version 8.3.0 (June 2026)
> ‼️ **NOTE**
App Inbox messages are not saved on Android 6.0 – 10 (API 23 – 29) in this version, leaving the inbox empty on those devices. This affects every account using App Inbox, not only those enabled for App Inbox Cross-Device Sync. Please update to 8.4.0 or above.

#### New Features
* **Native Display Element Click:** New `pushDisplayUnitElementClickedEventForID(String unitID, HashMap<String, Object> additionalProperties)` on `CleverTapAPI` records a `Notification Clicked` event for a specific element within a Display Unit. Caller-supplied `additionalProperties` (including `wzrk_element_id` from the action's `metadata`) are merged first, then enriched with cached `wzrk_*` attribution fields from the unit — giving finer-grained click analytics for Native Display experiences.
* **Display Unit Cache API:** New public interface `DisplayUnitCache` and `setDisplayUnitCache(DisplayUnitCache)` on `CleverTapAPI` let external SDKs (e.g. the Native Display SDK) inject a custom display-unit store. `getAllDisplayUnits()` and `getDisplayUnitForID()` now route through this cache. The default implementation (`CTDisplayUnitController`) remains active when no override is installed.

### Version 8.2.0 (May 20, 2026)
> ‼️ **NOTE**
App Inbox messages are not saved on Android 6.0 – 10 (API 23 – 29) in this version, leaving the inbox empty on those devices. This affects every account using App Inbox, not only those enabled for App Inbox Cross-Device Sync. Please update to 8.4.0 or above.

#### New Features
* **App Inbox Cross-Device Sync:** App Inbox messages now sync across a user's devices. If a user deletes or reads a message on one device, it is automatically reflected on their other devices.
  * **New Inbox Fetch APIs:** The SDK already fetches inbox messages automatically on app launch and user login. Two new public methods have been added to `CleverTapAPI` to complement this with on-demand refresh support:
    * `fetchInbox()` — triggers an inbox refresh from the server (fire-and-forget).
    * `fetchInbox(FetchInboxCallback)` — same as above, but invokes the callback with a success/failure result when the fetch completes. The callback fires on the SDK's network thread, not the main thread.
    * **Note:** Both methods are throttled to once every 5 minutes between consecutive calls. This throttle is shared with the built-in pull-to-refresh gesture.
  * **Pull-to-Refresh in Built-in Inbox:** The built-in App Inbox (`showAppInbox()`) now includes a pull-to-refresh gesture. Manual inbox fetches — including those triggered by `fetchInbox()` — are throttled to once every 5 minutes between consecutive calls.
    * **Note:** Pull-to-refresh is automatically disabled for accounts that are not enabled for App Inbox Cross-Device Sync. The message list remains fully visible and scrollable; only the swipe gesture is disabled.
  * **Inbox Viewed and Clicked Event Deduplication:** Rapid duplicate `Notification Viewed` and `Notification Clicked` events for the same inbox message are now automatically suppressed to prevent analytics inflation. Additionally, a `Notification Viewed` event is not raised for messages that have already been read on another device.
    * **Note:** For custom inbox implementations, ensure `pushInboxNotificationViewedEvent(messageId)` is called when a message becomes visible to the user, before calling `markReadInboxMessage(messageId)` — calling them in reverse order will silently drop the Viewed event.
    * **Note:** The "already read" suppression applies only to accounts enabled for App Inbox Cross-Device Sync. For accounts not using this feature, `Notification Viewed` continues to be raised regardless of read state, preserving existing behaviour.

### Version 8.1.0 (April 17, 2026)

#### New Features
* **Picture-in-Picture (PIP) In-App Notifications:** Adds support for Picture-in-Picture in-app notifications — compact, draggable floating windows that overlay app content. Supports image, GIF, and video media with expand/collapse, drag-to-reposition (9-point snap grid), and configurable controls. Video playback requires AndroidX Media3 dependencies.
* **InApp Media Support:** Adds GIF and Video support for all InApp notification templates, enabling richer in-app experiences.

#### Breaking Changes
* **Minimum SDK Version Updated:** Bumps the minimum supported Android API level from 21 (Android 5.0) to 23 (Android 6.0). Apps targeting API levels below 23 will no longer be able to integrate this SDK version.

#### Improvements
* **App Inbox Default Media View:** Adds a fallback media view for App Inbox when the backend does not provide a media orientation, rendering images, GIFs, video posters, and audio thumbnails at their natural aspect ratio.
* **Network Monitoring:** Replaces deprecated network APIs with a modern `NetworkMonitor` for more accurate connectivity detection, including captive portal support.
* **ExoPlayer Deprecated:** Deprecates ExoPlayer (`com.google.android.exoplayer2`) support. Developers using ExoPlayer for video playback should migrate to Media3 (`androidx.media3`) before v9.0.0, when ExoPlayer support will be removed. IDE tooling provides automatic migration suggestions.
* **Unmute API:** Adds method to unmute network traffic from app with `CleverTapAPI#unmute()`, allowing the SDK to resume normal event tracking and network operations without waiting for the backend-set mute period to expire.

#### Bug Fixes
* Fixes an `IndexOutOfBoundsException` in file cleanup by using a thread-safe collection.

### Version 8.0.0 (February 20, 2026)
#### New Features
* **Android 16 Support:** Adds support for Android 16, making the SDK compliant with Android 16 requirements. Details [here](https://developer.android.com/about/versions/16/summary)
* **Enhanced Push Delivery Tracking:** Adds tracking for image download failure reasons along with `wzrk_bpds`, providing better insights into push notification delivery issues.
* **InApp Deep Link Attribution:** Adds deep link URL capture in InApp notification click events, providing consistent attribution with Push notifications. Supports button-level deep links for CTA clicks and template-level deep links for image-only and HTML templates.

#### Improvements
* Removes all `printStackTrace` calls across the SDK to address security vulnerability concerns.
* Moves Install Referrer processing off the main thread to prevent ANRs.

#### Bug Fixes
* Fixes a race condition that could cause an `Activity` `NullPointerException`.

### Version 7.8.0 (January 22, 2026)
#### New Features
* **Nested Objects Ingestion:** Adds support for ingestion of nested objects in both event and profile properties, enabling richer engagement through more structured analytics. Please contact the `CleverTap` team to enable it for your account.
* **Inaction In-App Notifications:** Adds support for triggering In-App messages based on user inaction. You can now configure an inaction duration (1-1200 seconds) to display In-App notifications when a user does NOT perform an expected action within the specified time window. This feature enables powerful re-engagement scenarios—for example, showing a cart abandonment reminder if a user adds items to cart but doesn't proceed to checkout within 60 seconds, or displaying a content recommendation if a user launches the app but doesn't start watching within 30 seconds.

#### Bug Fixes
* Fixes an `AbstractMethodError` related to `setTheme` for `InAppNotificationActivity`.

### Version 7.7.1 (December 2, 2025)

#### New Features
* Adds public method variants to fetch A/B experiment variants for the user, enabling easier access to experiment data for custom implementations.

#### Bug Fixes
* Fixes an issue where gradient backgrounds and other HTML send test flows were not rendering correctly.

### Version 7.7.0 (November 21, 2025)

#### New Features
*   **Complete Data Encryption:** Adds support for full encryption of all data stored by the SDK, enhancing security and privacy. For setup instructions, refer to the guide on [Data Encryption](EXAMPLES.md#encryption-of-data-stored-in-the-sdk).
*   **Delayed In-App Notifications:** Adds support for configuring a delay (1-1200 seconds) before displaying In-App messages after a trigger event. This feature enhances user experience by showing campaigns at the specified moment—for example, displaying a discount code 5 seconds after a user views a product, or showing an upgrade offer 15 seconds after content consumption begins.
*   **Universal In-App Previews:** Adds ability to preview all types of In-App notifications directly from the dashboard to ensure they look and behave as expected before launching a campaign.
*   **Non-Disruptive Foreground Push Notifications:** Adds support to control how push notifications are displayed when the app is in the foreground. By adding the custom key-value pair `wzrk_sif: true` to the push payload, the notification will be delivered silently to the tray instead of appearing as a heads-up notification (non-intrusive to user).
*   **Enhanced In-App Dismissal Control:** Updates the `discardInAppNotifications()` method with a new overloaded function: `discardInAppNotifications(dismissInAppIfVisible: Boolean)`. Calling this with `true` immediately dismisses any currently visible In-App notification in addition to clearing the queue of pending messages.

#### Bug Fixes
* Fixes [#888](https://github.com/CleverTap/clevertap-android-sdk/issues/888) - a `StringIndexOutOfBoundsException` triggered by invalid colour values in the InApp payload.

### Version 7.6.0 (October 17, 2025)

#### New Features
* Adds an option to configure a push notification as sticky on `Android 14+` devices using `wzrk_sticky: true/false`.
* Adds an option to configure automatic dismissal of the push notification after a set time on `Android 8+` devices using `wzrk_dismiss (value in seconds)`.

#### Bug Fixes
* Fixes [#873](https://github.com/CleverTap/clevertap-android-sdk/issues/873) - removes unintended padding around the Toolbar in `CTInboxActivity` for edge-to-edge layouts.

### Version 7.5.2 (September 11, 2025)

#### Improvements
* Optimises queuing behaviour of various type of clevertap events in a single batch.

#### Bug Fixes
* Fixes a bug where the updated values of variables were not fetched right after a profile push.

### Version 7.5.1 (August 28, 2025)

#### Bug Fixes
* Fixes an `OutOfMemoryError` that occurred when parsing large encrypted cipher text in `AESCrypt.parseCipherText()`. The issue was caused by using `Regex.split()` on large byte array string representations, which created excessive memory allocations. The data is recovered through apis eventually.

### Version 7.5.0 (July 11, 2025)

#### New Features
* Introduces support for linked content within `Native Display` units, enabling richer interactive experiences.
* Enhances security by implementing encryption in transit for all SDK network communications. Please refer [here](EXAMPLES.md#encryption-over-network) for further details.
* Improves `GDPR` opt-out functionality by adding an option to allow critical system events while respecting user privacy choices.
* Enables `GIF` display in Android Standard Push Notifications for devices running Android 14 (API 34) and higher.
* Introduces enhanced tracking for Push Primer local In-App button interactions, providing additional parameters in callbacks:
    * The `onDismissed` callback now includes `actionExtras` with `wzrk_c2a` (button text) and `wzrk_id` when a button is interacted with.
* Fires the `onPushPermissionResponse(false)` callback for negative button interactions (e.g., 'No Thanks', 'Later') within the Push Primer local In-App, allowing for more granular response handling.

#### Bug Fixes
* Resolves an issue where interactions with the Push Primer local In-App could mistakenly trigger a `Notification Clicked` event.
* Addresses a `ConcurrentModificationException` that could occur within the `notifyCleverTapIDChanged` method.
* Fixes a `TooManyRequestsException` (GitHub Issue [#810](https://github.com/CleverTap/clevertap-android-sdk/issues/810)) by upgrading the `androidx.work:work-runtime` dependency to version `2.10.2`.

### Version 7.4.1 (June 27, 2025)

#### New Features
* Adds [accessibility support](https://support.google.com/accessibility/android/answer/6006564?hl=en) for the `Push Notifications`, `App-Inbox` and `In-app messages` channels.
* Adds an overloaded API to support setting a contentDescription for the image in a PushPrimer.
  * `setImageUrl(imageUrl: String, contentDescription: String?)`: Sets the content description for the image to improve accessibility.

#### Bug Fixes
* Fixes the `PushPrimer` flow with `fallbackToSettings` enabled.

### Version 7.4.0 (May 8, 2025)

#### New Features
* Introduces System App Functions (Open Url, App Rating, Push Permission Request - as mentioned [here](SystemInAppFunctions.md)) which can be triggered either as a button action within an in-app message or as a standalone campaign action in CleverTap, enriching client workflows.
* Adds support for Advanced InApp Builder templates. This feature enables easy creation of visually appealing in-app messages that seamlessly integrate with your app's look and feel. It includes support for non-intrusive HTML banners with flexible configuration options, triggered via in-app event-based actions.
* Resolves the following Strict Mode Violations:
    * `#669` ([#669](https://github.com/CleverTap/clevertap-android-sdk/issues/669)), `#679` ([#679](https://github.com/CleverTap/clevertap-android-sdk/issues/679)): `DiskReadViolation` occurring on SDK initialisation.
    * `#673` ([#673](https://github.com/CleverTap/clevertap-android-sdk/issues/673)): `DiskReadViolation` occurring after an `InApp` message was shown.
    * `#674` ([#674](https://github.com/CleverTap/clevertap-android-sdk/issues/674)): `IncorrectContextUseViolation` occurring when the SDK was initialised with an application context.
    * `IncorrectContextUseViolation` occurring when an `AppInbox` message consisted of an audio/video message.
    * `UntaggedSocketViolation` occurring on network requests.

### Version 7.3.1 (March 27, 2025)

#### Bug Fixes
* Fixes an issue where InApps were not displayed after an app upgrade

### Version 7.3.0 (March 11, 2025)
> ‼️ **NOTE**
Please update to 7.3.1 or above if using InApps

#### Breaking API Changes
*   **Huawei Push Integration - Updated Setup Required:** The integration process for Huawei Push has been significantly updated. If you have previously integrated the CleverTap Huawei Push SDK, you **must** follow the new steps outlined [here](https://developer.clevertap.com/docs/clevertap-huawei-push-integration) to ensure continued functionality.
*   **Baidu Push Integration - Updated Setup Required:** The integration process for Baidu Push has been updated. If you are using Baidu Push Integration, please follow the revised instructions [here](https://developer.clevertap.com/docs/baidu-push-notifications) to maintain proper functionality.
*   **Removes Provider-Specific Push Registration:** The `pushBaiduRegistrationId()` and `pushHuaweiRegistrationId()` methods have been removed from `CleverTapAPI`. This change unifies push registration under a single method. You **must** now use the `pushRegistrationToken()` method, providing the correct `PushType` constant to identify the push provider (Huawei or Baidu). See the updated integration guides for Huawei and Baidu for the correct usage.

#### Bug Fixes
* Fixes an issue in CleverTapAPI.getCleverTapID method where the listener can be possibly null resulting in a NPE.
* Fixes an issue where device font size affect InApps text size causing it to not fit correctly in the container.

### Version 7.2.2 (January 21, 2025)
> ‼️ **NOTE**
Please update to 7.3.1 or above if using InApps

This hotfix release addresses a critical issue from `v7.1.0` onwards:

#### Bug Fixes
* Fixes an issue where `Notification Clicked` event was not being raised.
* Fixes an issue where InApp was not shown in a certain flow after clicking a notification.


### Version 7.2.1 (January 16, 2025)
> ‼️ **NOTE**
A critical issue was identified in 7.2.1, please update to 7.2.2 and above

#### Bug Fixes
* Fixes `ClassCastException` from `Integer` to `Long` for server side in-apps delivery. A bug occurs when the network is turned off, and the following steps are performed:
  * send event <event_name_1> (triggers campaign <campaign_id_1>)
  * stop the app
  * turn network on and then restart the app.

### Version 7.2.0 (January 7, 2025)
> ‼️ **NOTE**
A critical issue was identified in 7.2.0, please update to 7.2.2 and above

#### New Features

* Adds support for Android 15, making it compliant with Android 15 requirements. Details [here](https://developer.android.com/about/versions/15/summary)
* Upgrades the algorithm used for [encryption of PII data](EXAMPLES.md#encryption-of-pii-data-), making it compliant with [OWASP](https://mas.owasp.org/MASTG/0x04g-Testing-Cryptography/). Uses AndroidKeyStore for securely backing up encryption key on api levels 23+.
* Updates Minimum Android SDK version to API 21 (Android 5.0)

> ⚠️ **NOTE**
After upgrading the SDK to v7.2.0+, don't downgrade in subsequent app releases. If you encounter any issues, please contact the CleverTap support team for assistance.

### Version 7.1.2 (January 29, 2025)
#### Bug Fixes
* Avoids an R8 related issue by compiling with `JDK17` to support `Unity`, `ReactNative`, `Cordova` and `Flutter` hybrid SDKs of `CleverTap`
* Fixes an issue where `Notification Clicked` event was not being raised.
* Fixes an issue where InApp was not shown in a certain flow after clicking a notification.

### Version 7.1.0 (December 24, 2024)
> ‼️ **NOTE**
A critical issue has been identified in version 7.1.0. Please update to version 7.2.2 or above. This update should not introduce any build errors in most cases. However, if you encounter any issues during the update, consider updating to version 7.1.2 instead.

#### New Features

* Adds support for triggering InApps based on first-time event filtering in multiple triggers. Now you can create campaign triggers that combine recurring and first-time events. For example: Trigger a campaign when "Charged" occurs (every time) OR "App Launched" occurs (first time only).
* Adds new user-level event log tracking system to store and manage user event history. New APIs include:
  * `getUserEventLog()`: Get details about a specific event
  * `getUserEventLogCount()`: Get count of times an event occurred
  * `getUserLastVisitTs()`: Get timestamp of user's last app visit
  * `getUserAppLaunchCount()`: Get total number of times user has launched the app
  * `getUserEventLogHistory()`: Get full event history for current user
* Adds support to hide large icon in android notification by sending wzrk_hide_large_icon key in notification payload.
    
#### API Changes

* **Deprecated:**  The old event tracking APIs tracked events at the device level rather than the user level, making it difficult to maintain accurate user-specific event histories, especially in multi-user scenarios. The following methods have been deprecated in favor of new user-specific event tracking APIs that provide more accurate, user-level analytics. These deprecated methods will be removed in future versions with prior notice:
  * `getDetails()`: Use `getUserEventLog()` instead for user-specific event details
  * `getCount()`: Use `getUserEventLogCount()` instead for user-specific event counts
  * `getFirstTime()`: Use `getUserEventLog()` instead for user-specific first occurrence timestamp
  * `getLastTime()`: Use `getUserEventLog()` instead for user-specific last occurrence timestamp
  * `getPreviousVisitTime()`: Use `getUserLastVisitTs()` instead for user-specific last visit timestamp
  * `getTotalVisits()`: Use `getUserAppLaunchCount()` instead for user-specific app launch count
  * `getHistory()`: Use `getUserEventLogHistory()` instead for user-specific event history

#### Bug Fixes
* Fixes [#671](https://github.com/CleverTap/clevertap-android-sdk/issues/671) - an `AbstractMethodError` in the AppInbox feature when using audio/video.
* Fixes issues when File type variable changes from validValue -> null


### Version 7.0.3 (November 29, 2024)

#### New Features
* Changes campaign triggering evaluation of event names, event properties, and profile properties to ignore letter case and whitespace.
* Adds support for previewing in-apps created through the new dashboard advanced builder.

### Version 7.0.2 (October 10, 2024)

#### New Features
* Adds support for custom handshake domain configuration in android manifest
* Adds support for custom code in-app templates definitions through a json scheme. Please refer to the [CustomCodeTemplates.md](CustomCodeTemplates.md) for further details.


### Version 7.0.1 (September 2, 2024)

#### Bug Fixes
* Fixes an `ArrayIndexOutOfBoundsException` in a rare `race condition` scenario due to un-synchronised list
* Fixes an issue where the Android Permission popup is not triggered from `PushPrimer` when using `InAppType.HALF_INTERSTITIAL`

### Version 7.0.0 (August 5, 2024)

#### New Features

* Adds support for triggering InApps based on user attribute changes.
* Adds support for custom code templates for InApp notifications. Please refer to the [CustomCodeTemplates.md](CustomCodeTemplates.md) for further details.
* Removes character limit of maximum 3 lines from AppInbox messages.
* Adds support for File Types for Variables. Please refer to [Variables.md](Variables.md#define-file-variables) for further details.
* Adds new API 
  - `clearFileResources(boolean expiredOnly)`
      - This API allows you to delete all types of files which are preloaded for SDK features like Custom In-App Templates, App Functions, Variables etc.

#### Bug Fixes

* Fixes a race-condition bug where the App Launch event was triggered twice when using a custom CleverTap ID.
* Fixes an ANR caused by extremely old InApp campaigns.
* Fixes an issue where incorrect callbacks were sent for InApps when the phone was rotated.
* Fixes an issue where an InApp was displayed even after all the campaigns were stopped.
* Fixes an issue where the InApp image was not shown when the phone was rotated to landscape.
* Fixes an issue where certain URLs loaded incorrectly in custom HTML InApp templates.

#### Dependency Update

* Adds support for `AndroidX Media3` in lieu of the [deprecation](https://developer.android.com/media/media3/exoplayer/migration-guide) of `ExoPlayer`. While Clevertap continues to support `ExoPlayer`, migration is recommended. For migration refer [here](EXAMPLES.md#migrating-from-exoplayer-to-androidx-media3).


### Version 6.2.1 (April 11, 2024)
This hotfix release addresses the following issue in `v6.2.0`:

#### Bug Fixes
* Fixes a crash `IllegalArgumentException` caused by `allowedPushType` XPS enum.

### Version 6.2.0 (April 3, 2024)
> ⚠️ **NOTE**
6.2.0 produces a crash, please update to 6.2.1 and above.

#### Bug Fixes
* Extends the push primer callback to notify permission denial when cancel button is clicked on `PromptForSettings` alert dialog.
* Fixes [#576](https://github.com/CleverTap/clevertap-android-sdk/issues/576) - a crash due to `ClassNotFoundException` for `CTBackgroundJobService`. 
* Fixes a crash due to `NullPointerException` related to `deviceInfo.deviceId`.
* Fixes an ANR related to `isMainProcess` check.
* Fixes an ANR due to eager initialisation of `CtApi` triggered by DeviceId generation.

#### Breaking API Changes
* Removes all Xiaomi related public methods as the Xiaomi SDK has been discontinued. Details [here](https://developer.clevertap.com/docs/discontinuation-of-xiaomi-push-service).

### Version 6.1.1 (February 27, 2024)

#### Bug Fixes
* Fixes an issue of incorrect endpoint in the case of network handshake.
* Fixes a bug in Client Side InApps with regards to frequency limits.

For developers with [BACKGROUND_SYNC](https://developer.clevertap.com/docs/android-push#pull-notification) enabled in their previous app version and now upgrading to _clevertap-android-sdk v6.1.0_ or _clevertap-android-sdk v6.1.1_ , please add this to your `AndroidManifest.xml` to avoid `ClassNotFoundException` related crashes

```xml
<service 
    android:name="com.clevertap.android.sdk.pushnotification.amp.CTBackgroundJobService"
    android:exported="false"
    android:enabled="false"
    tools:ignore="MissingClass"/>
```

### Version 6.1.0 (February 21, 2024)
> ⚠️ **NOTE**
Please update to 6.1.1 and above

#### New Features

* Supports Android 14, made it compliant with Android 14 requirements. Details [here](https://developer.android.com/about/versions/14/summary)
* Upgrades AGP to 8.2.2 for building the SDK and adds related consumer proguard rules
* Deprecates Xiaomi public methods as we are sunsetting SDK. Details [here](https://dev.mi.com/distribute/doc/details?pId=1555).
* Adds Accessibility ids for UI components of SDK
* Migrates JobScheduler to WorkManager for Pull Notifications.

#### Breaking API Changes

* **CTPushAmpWorker breaks custom WorkerFactory implementation of an App**:
    * If you are using custom `WorkFactory` implementation of `WorkManager` then make sure that you
      correctly handle workers defined by CleverTap SDK and other third party dependencies.
    * You must return `null` from `createWorker()` for any unknown workerClassName. Please check
      implementation provided in the
      blog [here](https://medium.com/androiddevelopers/customizing-workmanager-fundamentals-fdaa17c46dd2)

#### Bug Fixes

* Fixes InApps crash in a rare activity destroyed race condition
* Fixes Potential ANR in a race condition of SDK initialisation in multithreaded setup
* Fixes [#456](https://github.com/CleverTap/clevertap-android-sdk/issues/428) - Build issues due to AGP 8

### Version 6.0.0 (January 15, 2024)

#### New Features

* Adds support for client-side in-apps.
* Adds new API
  - `clearInAppResources(boolean expiredOnly)`
      - This API allows you to delete images and gifs which are preloaded for InApps in `client-side` mode.


#### Bug Fixes

* Fixes no empty message for app inbox without tabs
* Removes onClickListener for Image of Cover InApp

#### Dependency Update

* Adds support for exoplayer `v2.19.1`

### Version 5.2.2 (December 22, 2023)

#### New Features

* Migrates SDK dependency management to Version Catalog

#### Bug Fixes

* Fixes a bug where JavaScript was not working for custom html InApp header/footer templates.
* Fixes an **NPE** related to AppInbox APIs.
* Fixes a **ClassCastException** in `defineVariable` API of Product Experiences.
* Fixes a resource name conflict with the firebase library in `fcm_fallback_notification_channel_label`
* Fixes the scope of `CTInboxMessageContent.java` to allow access to its methods.
* Fixes a StrictMode Violation spawning from `ctVariables.init()`.
* Removes use of lossy conversions leading to an issue in PushTemplates.
* Handles an edge case related to migration of encryption level when local db is out of memory

### Version 5.2.1 (October 12, 2023)

#### New Features

- Adds Custom Proxy Domain functionality for Push Impressions and Events raised from CleverTap SDK. Please refer to [EXAMPLES.md](EXAMPLES.md#integrate-custom-proxy-domain) file to read more on how to
  configure custom proxy domains.
- Adds new API,
  * `setLocale(String locale)`
      - This API allows you to set a custom locale for the required clevertap instance. Different instances can have different locales
- Adds support for Integration Debugger

### Version 5.2.0 (August 10, 2023)

#### New Features

* Adds support for encryption of PII data wiz. Email, Identity, Name and Phone. 
  Please refer to [EXAMPLES.md](EXAMPLES.md#encryption-of-pii-data-) file to read more on how to
  enable/disable encryption.
* Adds support for custom KV pairs common to all inbox messages in AppInbox.

#### Bug Fixes
* Fixes a bug where addMultiValueForKey and addMultiValuesForKey were overwriting the 
  current values of the user properties instead of appending it.
* Fixes [#393](https://github.com/CleverTap/clevertap-android-sdk/issues/393) - push permission flow 
  crash when context in CoreMetadata is null.

### Version 5.1.0 (June 28, 2023)

> ⚠️ **NOTE**

```
Please remove the integrated Rendermax SDK before you upgrade to Android SDK v5.1.0
```

#### New Features

* Adds new APIs,
    * `getNotificationBitmapWithTimeout(
      Context context, Bundle bundle, String bitmapSrcUrl,
      boolean fallbackToAppIcon, long timeoutInMillis)`
        - This API allows you to retrieve a notification bitmap from the specified `bitmapSrcUrl`
          with a specified timeout. In case the bitmap retrieval fails, you can choose to fallback
          to the app icon by setting the `fallbackToAppIcon` parameter. This API provides more
          control over the bitmap retrieval process for custom rendering.
    * `getNotificationBitmapWithTimeoutAndSize(
      Context context, Bundle bundle, String bitmapSrcUrl,
      boolean fallbackToAppIcon, long timeoutInMillis, int sizeInBytes)`
        - This API extends the functionality of the previous one by additionally allowing you to
          specify the desired size in bytes for the retrieved bitmap. This is useful when you need
          to limit the size of the bitmap to optimize memory usage.
          By utilizing these new APIs, you can enhance the push delivery experience for custom
          rendering and ensure efficient handling of notification bitmaps in your Android app.
* Adds support for developer defined default notification channel. Please refer to
  the [EXAMPLES.md](EXAMPLES.md#push-notifications) file to read more on how to setup default
  channel in your app.Also please note that this is only supported for clevertap core notifications.
  Support for push templates will be released soon.
* RenderMax Push SDK functionality is now supported directly within the CleverTap Core SDK.
* Adds interface for `Leanplum` APIs. This interface wraps `CleverTapAPI` methods inside `Leanplum`
  APIs to ensure a smoother migration experience.

#### API Changes

* Adds `SCCampaignOptOut` Event to Restricted Events Name List for **internal use**.
* Adds custom sdk versions to `af` field for **internal use**.

#### Breaking API Changes

* **CTFlushPushImpressionsWork breaks custom WorkerFactory implementation of an App**:
    * If you are using custom `WorkFactory` implementation of `WorkManager` then make sure that you
      correctly handle workers defined by CleverTap SDK and other third party dependencies.
    * You must return `null` from `createWorker()` for any unknown workerClassName. Please check
      implementation provided in the
      blog [here](https://medium.com/androiddevelopers/customizing-workmanager-fundamentals-fdaa17c46dd2)

* **Behavioral change of `createNotification` methods**:
    * The following APIs now run on the caller's thread. Make sure to call it
      in `onMessageReceive()` of messaging service:
        - `CTFcmMessageHandler().createNotification(getApplicationContext(), message)`
        - `CleverTapAPI.createNotification(getApplicationContext(), extras)`
        - `CTXiaomiMessageHandler().createNotification(getApplicationContext(), message)`
        - `CTHmsMessageHandler().createNotification(getApplicationContext(), message)` - **This API
          should always be called on a background thread.**

#### Bug Fixes

* Fixes [#428](https://github.com/CleverTap/clevertap-android-sdk/issues/428) - Race-condition when
  detecting if an in-app message should show.
* Fixes Push primer alert dialog freeze behavior, which became unresponsive when clicked outside the
  window.

### Version 5.0.0 (May 5, 2023)

#### New Features

* Adds support for Remote Config Variables. Please refer to the [Variables.md](Variables.md) file to
  read more on how to integrate this to your app.
* Adds new APIs, `markReadInboxMessagesForIDs(ArrayList<String> messageIDs)`
  and `deleteInboxMessagesForIDs(ArrayList<String> messageIDs)` to mark read and delete an array of
  Inbox Messages.

#### API Changes

* **Deprecated:** The following methods and classes related to Product Config and Feature Flags have
  been marked as deprecated in this release, instead use new remote config variables feature. These
  methods and classes will be removed in the future versions with prior notice.
    * Product config
        - `productConfig()`
        - `productConfig().setDefaults()`
        - `productConfig().fetch()`
        - `productConfig().fetch(intervalInSeconds)`
        - `productConfig().activate()`
        - `productConfig().fetchAndActivate()`
        - `setCTProductConfigListener()`
        - `onInit()`
        - `onFetched()`
        - `onActivated()`
        - `productConfig().setMinimumFetchIntervalInSeconds(seconds)`
        - `productConfig().getBoolean(key)`
        - `productConfig().getDouble(key)`
        - `productConfig().getLong(key)`
        - `productConfig().getString(key)`
        - `productConfig().reset()`
        - `productConfig().getLastFetchTimeStampInMillis()`
    * Feature flags
        - `featureFlag()`
        - `setCTFeatureFlagsListener()`
        - `featureFlagsUpdated()`
        - `featureFlag().get(key,defaultVal)`

#### Breaking API Changes
* **Signature change of `onInboxItemClicked` callback**:
  It is changed from `onInboxItemClicked(CTInboxMessage message)` to `onInboxItemClicked(CTInboxMessage message, int contentPageIndex, int buttonIndex)`. The `contentPageIndex` corresponds to the page index of the content, which ranges from 0 to the total number of pages for carousel templates. For non-carousel templates, the value is always 0, as they only have one page of content. The `buttonIndex` represents the index of the App Inbox button clicked (0, 1, or 2). A value of -1 indicates the App Inbox item is clicked.

* **Behavioral change of `onInboxItemClicked` callback**:
  - Previously, the callback was raised when the App Inbox Item is clicked.
  - Now, it is also raised when the App Inbox button and Item is clicked.

#### Bug Fixes
* Fixes a bug where App Inbox was not respecting the App Inbox background color when no tabs are provided.
* Fixes the non-EU retry mechanism bug

### Version 4.7.5 (March 6, 2023)
* Bug fixes and performance improvements.

### Version 4.7.4 (January 27, 2023)
* Bug fixes and performance improvements.

### Version 4.7.3 (January 25, 2023)
* Fixes message UI for footer in-app.
* Fixes NPE when clicked on body of InboxMessage with deep link in `CTInboxListFragment`
* Other bug fixes and performance improvements.

### Version 4.7.2 (December 16, 2022)
* Fixes a crash (`ClassCastException`) in header/footer InApp templates.

### Version 4.7.1 (December 5, 2022)
* Fixes ANR on main thread for static initialization of `SimpleDateFormat()`.
* Add Proguard rules to keep `CREATOR` instance for Parcelable classes to prevent `ClassNotFoundException` when unmarshalling: `androidx.fragment.app.FragmentManagerState`
* Made calls to `getInstallReferrer()` async to prevent ANR when called on main thread.
* Used `ConcurrentHashMap` instead of `HashMap` for storing `CleverTapAPI` instances to prevent ConcurrentModificationException when trying to access the instances concurrently.
* Made calls to `findCTPushProvider()` and `findCustomEnabledPushTypes()` async to prevent ANR when called on main thread.
* Renames `setPushPermissionNotificationResponseListener(PushPermissionResponseListener)` to `registerPushPermissionNotificationResponseListener(PushPermissionResponseListener)` . Each `PushPermissionResponseListener` instance passed in this method is now maintained in a list of the `PushPermissionResponseListener` type and the Push Primer result is notified to all the elements of this list.
* Adds `unregisterPushPermissionNotificationResponseListener(PushPermissionResponseListener)` method in `CleverTapAPI` class to unregister the  `PushPermissionResponseListener` instance to stop observing the  Push Primer result.
* Use v4.7.2, this version contains a bug which causes a crash (`ClassCastException`) in header/footer InApp templates.


### Version 4.7.0 (November 1, 2022)
* Adds below new public APIs for supporting [Android 13 notification runtime permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)
  * `isPushPermissionGranted()` [Usage can be found here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/EXAMPLES.md#check-the-status-of-notification-permission-whether-its-granted-or-denied)
  * `promptPushPrimer(JSONObject)` [Usage can be found here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/EXAMPLES.md#push-primer-android-13-notification-runtime-permission)
  * `promptForPushPermission(boolean showFallbackSettings)` [Usage can be found here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/EXAMPLES.md#call-android-os-runtime-notification-dialog-without-using-push-primer)
* New `CTLocalInApp` builder class available to create half-interstitial & alert local in-apps to request notification permission [Usage can be found here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/EXAMPLES.md#ctlocalinapp-builder-methods-description)
* New callback `PushPermissionResponseListener` available which returns after user Allows/Denies notification permission [Usage can be found here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/EXAMPLES.md#available-callbacks-for-push-primer)
* From 4.7.0+ existing callback `InAppNotificationListener` will now have `onShow(CTInAppNotification)` method which needs to implemented
* Minimum Android SDK version bumped to API 19 (Android 4.4)
* Use v4.7.2, this version contains a bug which causes a crash (`ClassCastException`) in header/footer InApp templates.

### Version 4.6.9 (March 31, 2023)
#### Changes
* Renames the `itemIndex` parameter of the `onInboxItemClicked` callback with the `contentPageIndex`. It's not a breaking change.
* **[Parity with CleverTap iOS SDK]**:
  The `onInboxItemClicked` callback now provides a different value for contentPageIndex(ex-`itemIndex`) compared to before. Previously, it used to indicate the position of the clicked item within the list container of the App Inbox. However, now it indicates the page index of the content, which ranges from 0 to the total number of pages for carousel templates. For non-carousel templates, the value is always 0, as they only have one page of content.

### Version 4.6.8 (March 22, 2023)
#### Breaking Changes
* **Signature change of `onInboxItemClicked` callback**:
  It is changed from  `onInboxItemClicked(CTInboxMessage message)` to `onInboxItemClicked(CTInboxMessage message, int itemIndex, int buttonIndex)`. The `itemIndex` corresponds the index of the item clicked in the list whereas the `buttonIndex` for the App Inbox button clicked (0, 1, or 2). A value of -1 indicates the App Inbox item is clicked.

* **Behavioral change of `onInboxItemClicked` callback**:
  - Previously, the callback was raised when the App Inbox Item is clicked.
  - Now, it is also raised when the App Inbox button and Item is clicked.

#### Added
* Adds the new public API `dismissAppInbox()` via `CleverTapAPI` class to dismiss the App Inbox.

### Version 4.6.7 (March 15, 2023)
* Bug fixes and performance improvements.
* **Note:** This release is being done for Android 12 targeted users, satisfying below points.
  * Targeting Android 12 and
  * Using RenderMax and/or using Push Templates

### Version 4.6.6 (October 31, 2022)
* Fixes App Inbox bug where an Inbox message's video would not play when new Inbox messages were available

### Version 4.6.5 (October 21, 2022)
* Allows more special characters when setting custom CleverTap ID

### Version 4.6.4 (October 11, 2022)
* Bug fixes and improvements

### Version 4.6.3 (September 20, 2022)
* Fix crash in App inbox when No additional tabs are used .

### Version 4.6.2 (September 13, 2022)
* Support for exoplayer [`v2.17.1`](https://github.com/google/ExoPlayer/releases/tag/r2.17.1) . Note : this upgrade will result in minor ui changes for interstitial in app and inbox notifications that uses exoplayer
* Note: Kindly upgrade to version CleverTap Android SDK v4.6.3 and above if you face any issues with app inbox

### Version 4.6.1 (September 6, 2022)
* App inbox blue dot fix :  This release fixes the bug where new entries in inbox would continue showing blue dot when scrolled up and down . expected behaviour is to stop showing blue dot after 2 seconds.
* App inbox onMessage Click Callback : user can now pass an `InboxMessageListener` in addition to `InboxMessageButtonListener` to receive inbox item click
* Note: Kindly upgrade to version CleverTap Android SDK v4.6.3 and above if you face any issues with app inbox

### Version 4.6.0 (August 4, 2022)
* Improved push synchronization for multiple push services

### Version 4.5.2 (July 22, 2022)
* Fixes a bug for notification CTA deeplink for Android 12 and above devices - On clicking notification CTA, deeplink launches third party app instead of X app even though X app is capable of handling deeplink. For example, if X app is capable of handling https://google.com(sample link) but deeplink launches browser instead of X app.

### Version 4.5.1 (July 12, 2022)
* New Feature : You can now call `onUserLogin`, `incrementValue` and `decrementValue` method via WebView Interface.
* Improvement : Updated SSL Pinning Certificates

### Version 4.5.0 (June 3, 2022)
* `removeValueForKey()` in `CleverTapAPI` can now remove PII data like Email, Phone and Date Of Birth.
* Improved the `ActivityLifecycleCallback`’s `onPaused` logic so that it runs on the background thread to avoid any runtime issues. Fixes #221.
* Adds support to change credentials for the CleverTap Xiaomi Push SDK using `changeXiaomiCredentials`. Contribution PR #269.
* Adds support to enable/disable the CleverTap Xiaomi Push SDK using `enableXiaomiPushOn` method. CleverTap Xiaomi Push SDK can now be enabled/disabled for `ALL_DEVICES`, `XIAOMI_MIUI_DEVICES` and `NO_DEVICES`.
* Adds analytics support for upcoming CleverTap Direct Call Android SDK.
* Sets up CI/CD using Github Actions.
Note : If you are facing `ClassNotFoundException` "org.jacoco.agent.rt.internal_28bab1d.Offline" after updating to 4.5.0, Please update the SDK to v4.5.1

### Version 4.4.0 (December 20, 2021)
* Adds below new public APIs for smooth and easy integration of Custom Android Push Notifications Handling(FCM),Custom Pull Notifications Handling and Push Templates
  * `CTFcmMessageHandler().createNotification(applicationContext, message)`
  * `CTFcmMessageHandler().processPushAmp(applicationContext, message)`
  * `CleverTapAPI.setNotificationHandler(notificationHandler)`
* Adds support for Firebase Cloud Messaging v21 and above

### Version 4.3.1 (November 25, 2021)
* Fixes a Strict Mode Read violation for low RAM devices

### Version 4.3.0 (November 2, 2021)
* Adds support for [apps targeting Android 12 (API 31)](https://developer.android.com/about/versions/12/behavior-changes-12)
  This version is compatible with all new Android 12 changes like Notification Trampolines, Pending Intents Mutability and Safer Component Exporting.
  For more information check out the [CleverTap documentation for Android 12 here](https://developer.clevertap.com/docs/android-push#android-12-changes)
* Deprecated `CTPushNotificationReceiver` and `CTNotificationIntentService` as a part of Notification Trampoline restrictions in Android 12 (API 31)
* Last version with support for custom FCM Sender ID for generating the FCM token
* Fixes a bug where `UTM Visited` event was not being raised on click of a direct deep link

### Version 4.2.0 (July 15, 2021)
* Adds public methods for suspending/discarding & resuming InApp Notifications
* Adds public methods to increment/decrement values set via User properties
* Adds a new public method `getCleverTapID(OnInitCleverTapIDListener)` to get CleverTap ID through `OnInitCleverTapIDListener` callback
* Deprecated `SyncListener` interface and will be removed in future versions, use `getCleverTapID(OnInitCleverTapIDListener)` instead
* Deprecated `getCleverTapAttributionIdentifier()` method and will be removed in future versions, use `getCleverTapID(OnInitCleverTapIDListener)` instead
* Adds new `CleverTapAPI.LogLevel.VERBOSE` level for debugging
* Fixes App Inbox UI for Android Tablets
* Fixes `recordScreen()` NPE crash
* Fixes a few Strict Mode Read violations that caused ANRs
* Other performance improvements and improved logging

### Version 4.1.1 (May 4, 2021)
* Adds `setFirstTabTitle` method to set the name of the first tab in App Inbox
* Adds `pushChargedEvent` to `CTWebInterface` class to allow raising Charged Event from JS
* Removes a `NoClassDefFoundError` raised in Android Kitkat (v4.4) - #168
* Removes a `NullPointerException` raised while handling `InstallReferrerClient` - #166
* Other bug fixes

### Version 4.1.0 (April 13, 2021)
* Adds support for Android 11
* Reduces the SDK size and added performance improvements
* Removes the deprecated Product Experiences (Screen AB/Dynamic Variables) related code
* Removes support for JCenter
* Fixes a bug where Xiaomi, Huawei, Baidu and other push service tokens were not switched to new profiles when using `onUserLogin`

### Version 4.0.4 (Mar 2, 2021)
* Fixed FCM token refresh issue when multiple Firebase Projects are integrated in the application.
If you're using multiple Firebase projects in your app, use this version instead of v4.0.0 ~ v4.0.3

### Version 4.0.3 (Feb 22, 2021)
* Fixed product config & other crashes ([#127](https://github.com/CleverTap/clevertap-android-sdk/issues/127) , [#132](https://github.com/CleverTap/clevertap-android-sdk/issues/132) , [#147](https://github.com/CleverTap/clevertap-android-sdk/issues/147)) 

### Version 4.0.2 (December 28, 2020)
* Fix for In-apps/Inbox not rendering in v4.0.1 on using configurable Clevertap Identities feature introduced in v4.0.1

### Version 4.0.1 (November 30, 2020)
* Adds support for configurable CleverTap identifiers.
* Adds deprecation warnings for Product A/B Tests public methods.
* Fix for multiple App Launched and App Installed events in the first session.
* Fixes crash which occurred due to wrong classification of some mobile devices as tablets #116.
* Optimized proguard rules for better obfuscation.

### Version 4.0.0 (October 1, 2020)

* Adds support for Android 10 and AndroidX support libraries.
* This is a major release, please find the list of all [changes here](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTV4CHANGES.md)