## CleverTap Push Templates SDK CHANGE LOG
### Version X.Y.Z (Date to be set by the release owner)

#### Improvements
* Consumer rules now keep only the `ProgressStyle` members the SDK reads on Android 16, not whole classes.

### Version 2.8.1 (December 24, 2026)

#### Bug Fixes
* Fixes extra left padding in the `Image with CTA` template on Android 12 (API 31) and above.

### Version 2.8.0 (December 3, 2026)

#### New Features
* Adds support for Android 17, making it compliant with Android 17 requirements. Details [here](https://developer.android.com/about/versions/17/summary)
* Supports CleverTap Android SDK v9.0.0.
* Reports its version to the CleverTap Android SDK through manifest meta-data.

#### Enhancements
* Applies the image corner radius and border to the collapsed image of the `Image with CTA` template on Android 12 (API 31) and above.

#### Bug Fixes
* Fixes the `pt_imgN_name` and `pt_imgN_alt` payload keys being read as images, which logged `Invalid IMAGE URL` and `Skipping Image in Auto Carousel` for carousel templates.

#### API Changes
* `PTConstants` is now a Kotlin `object`. `PTConstants.PT_ID` and `import com.clevertap.android.pushtemplates.PTConstants.PT_ID` work as before for every `pt_*` payload key, but the class can no longer be instantiated or subclassed.
* Undocumented internals are no longer public API: the non-payload `PTConstants` members (log tag, intent extras, colours, timings; every `pt_*` payload key stays public), `TemplateRenderer.LogLevel` (`TemplateRenderer.debugLevel` still takes -1, 0, 2 or 3), and the SDK callbacks `TemplateRenderer.setSound` and `PushTemplateNotificationHandler.onActionButtonClick`. Kotlin code that uses them no longer compiles; Java code still compiles (the constants are inlined) but lint reports `RestrictedApi`.

### Version 2.7.0 (October 15, 2026)

#### New Features
* **Progress Template:** Adds a new `Progress` template (`pt_progress`) for Live Updates — a single, remotely-updated notification that shows real-time progress, for example a delivery's status or a live score. On Android 16 (API 36) it renders as a native `Notification.ProgressStyle` with a segmented track, milestone points, a tracker icon, a status-bar chip, and ongoing-notification promotion; on older versions it falls back to a custom layout that mirrors the same look. See [Progress Template](CTPUSHTEMPLATES.md#progress-template).
* Supports CleverTap Android SDK v8.5.0.

### Version 2.6.0 (October 1, 2026)

#### New Features
* **Icons Template:** Adds a new `Icons` template (`pt_icons`) that shows a row of up to 5 icons, with an optional title and message in the expanded view. The collapsed view shows only the icons.
* **Image Border and Rounded Corners:** Adds configurable corner radius (`pt_img_corner_radius`), border width (`pt_img_border_width`), and border color (`pt_img_border_clr`) for static images in the `Basic`, `Auto Carousel`, `Manual Carousel`, `Rating`, `Timer`, and `Image with CTA` templates. Available on Android 12 (API 31) and above.

#### Bug Fixes
* Fixes the `Manual Carousel` template not moving to the next image in a campaign that has no deep links configured.
* Fixes the `Image with CTA` template layout so the image is no longer flush against the notification edge.

### Version 2.5.0 (July 28, 2026)

#### New Features
* **Five Icons Template:** Adds title and message text support to the `Five Icons` template, and a text-only fallback notification when the template cannot be rendered.
* **Vertical Template:** Adds HTML formatting support for the `line1` and `line2` text fields of the `pt_vertical_image` template.

#### Enhancements
* Enhances accessibility for the `Manual Carousel` and `Rating` templates for BIS compliance.

#### Bug Fixes
* Fixes icon clipping in the collapsed view of the `Five Icons` template when a title or message is present, by using a shorter icon strip.
* Fixes the chronometer color format and border rendering in the `Timer` template.
* Fixes a crash (`SecurityException`) during the pre-download network check when the host app does not hold the `ACCESS_NETWORK_STATE` permission.

### Version 2.4.0 (April 13, 2026)

#### New Features
* **Image with CTA:** Adds a new `pt_vertical_image` push notification template with support for multiple images, action buttons, gradient backgrounds, and rounded corners. Button border radius (`pt_btn_border_radius`) and width (`pt_btn_border_width`) are also configurable.
* **Timer Template Enhancements:** Adds configurable border radius (`pt_chrono_border_radius`), border width (`pt_chrono_border_width`), border color (`pt_chrono_border_clr`), and gradient background support (`pt_chrono_style`, `pt_chrono_grad_clr1`, `pt_chrono_grad_clr2`, `pt_chrono_grad_dir`) for the chronometer display.

### Version 2.3.0 (March 6, 2026)

#### New features
* Enhances the `Timer` template to render the fallback (terminal) notification when the timer is already expired or below the minimum threshold (e.g., <10 seconds remaining).
* Adds support for displaying the large icon in the collapsed view of the `Zero Bezel` template, on top of the background image. The large icon is now positioned on the right.
* Enhances visual consistency of the collapsed notification view across all templates.

### Version 2.2.0 (October 17, 2025)

#### New features
* Adds support to display GIFs in `Basic`, `Timer`, `Zero Bezel` and `Rating` templates.
* Adds an option to configure a notification as sticky on `Android 14+` devices using `pt_sticky: true/false`.
* Adds an option to configure automatic dismissal of the notification after a set time on `Android 8+` devices using `pt_dismiss (value in seconds)`.
* Adds support to show different media in the expanded and collapsed views of the `Zero Bezel` template.
* Optimizes image downloading to avoid duplicate fetches.

#### Bug Fixes
* Fixes an issue to ensure the `chronometer` and the `title/message` don't overlap in the `Timer` template.
* Fixes an issue where `Zero Bezel` and `Carousel` templates did not correctly fall back to a text-only notification when media download failed.

### Version 2.1.0 (June 27, 2025)

#### New features
* Adds [accessibility support](https://support.google.com/accessibility/android/answer/6006564?hl=en) for all `Push Templates`.
* Improves readability of text inside the `Zero Bezel` template.

### Version 2.0.0 (June 5, 2025)

#### New features
* Adds comprehensive dark mode support for all push templates based on the device mode. 
* Adds support for Action Buttons on for `Basic`, `Timer`, `Zero Bezel`, `Manual-Carousel` and `Auto-Carousel` templates.
* Adds support for configurable image scaling for `Basic`, `Timer`, `Zero Bezel`, `Rating`, `Product Catalogue`, `Manual-Carousel` and `Auto-Carousel` templates. Introduces `pt_scale_type` key for the same.
* Adds support to make the terminal notification for `Timer` template optional. Introduces `pt_render_terminal` key for the same. 
* Adds support in `Timer` template to show alternate message summary after the timer expires.
* Increases minimum API level required for `Timer` template to 26 (Android 8.0+). For API levels 25 and below, a `Basic` template is rendered.

#### Bug Fixes
* Improves margins and padding consistency across all templates.
* Fixes negative timer issue on Android 7.0 and below.
* Renames resource files with `pt_` prefix to avoid resource name conflicts.

### Version 1.4.0 (March 11, 2025)

#### New features
* Supports CleverTap Android SDK v7.3.0. Details [here](https://github.com/CleverTap/clevertap-android-sdk/releases/tag/corev7.3.0_hmsv1.5.0_ptv1.4.0)

### Version 1.3.0 (January 7, 2025)

#### New features
* Adds support for Android 15, making it compliant with Android 15 requirements. Details [here](https://developer.android.com/about/versions/15/summary)
* Updates Minimum Android SDK version to API 21 (Android 5.0)

### Version 1.2.4 (August 5, 2024)

#### New features
* Removes the cross button from the `Five Icons` push template. The `Five Icons` notification will no more be sticky.

### Version 1.2.3 (February 21, 2024)

#### New features

* Supports Android 14, made it compliant with Android 14 requirements. Details [here](https://developer.android.com/about/versions/14/summary)
* Upgrades AGP to 8.2.2 for building the SDK and adds related consumer proguard rules

#### Bug Fixes
* Fixes [Input Box](https://developer.clevertap.com/docs/push-templates-android#input-box-template) push template. 

### Version 1.2.2 (January 15, 2024)

* Minor changes and improvements

### Version 1.2.1 (December 22, 2023)

#### Bug Fixes

* Updates `PendingIntent.FLAG_MUTABLE` to `PendingIntent.FLAG_IMMUTABLE` to prevent vulnerabilities in pre-launch
  report on PlayStore

### Version 1.2.0 (October 27, 2023)

#### New features

* Adds support for developer defined default notification channel for PushTemplates. Please refer to
  the [EXAMPLES.md](EXAMPLES.md#push-notifications) file to read more on how to setup default
  channel in your app.
#### Bug Fixes
* Fixes a bug in the Rating PushTemplate where clicking of a star resulted in no action.
* Fixes [#488](https://github.com/CleverTap/clevertap-android-sdk/issues/488) - a bug related to the image sequence in Manual Carousel PushTemplate.

### Version 1.1.0 (June 28, 2023)

* Supports CleverTap Android SDK v5.1.0.
* RenderMax Push SDK functionality is now supported directly within the CleverTap Core SDK starting
  from core v5.1.0.

### Version 1.0.9 (May 5, 2023)

#### Bug Fixes

* Fixes a bug where Rating Submitted event was not being raised by the Rating Template on Android 12
  and above.

### Version 1.0.8 (March 8, 2023)

* Supports CleverTap Android SDK v4.7.5. CleverTap Push Templates SDK `v1.0.8`
  requires [CleverTap Android SDK v4.7.5](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md)
  to work properly.

### Version 1.0.7 (December 5, 2022)

* UI bug fixes for Non-linear Product Catalogue template.
* Supports CleverTap Android SDK v4.7.2.

### Version 1.0.6 (November 1, 2022)
* Targets Android 13
* Supports CleverTap Android SDK v4.7.0
* Minimum Android SDK version bumped to API 19 (Android 4.4).

### Version 1.0.5.1 (March 15, 2023)
* Supports CleverTap Android SDK v4.6.7. CleverTap Push Templates SDK `v1.0.5.1` requires [CleverTap Android SDK v4.6.7](https://github.com/CleverTap/clevertap-android-sdk/blob/master_android12/docs/CTCORECHANGELOG.md) to work properly.
* **Note:** This release is being done for Android 12 targeted users, satisfying below points.
  * Targeting Android 12 and
  * Using RenderMax and/or using Push Templates

### Version 1.0.5 (September 13, 2022)
* fixes a bug on android 12 where push template notification header was not displaying subtitle text.

### Version 1.0.4 (August 4, 2022)
* Supports CleverTap Android SDK v4.6.0

### Version 1.0.3 (July 22, 2022)
* Fixes a bug for notification CTA deeplink for Android 12 and above devices - On clicking notification CTA, deeplink launches third party app instead of X app even though X app is capable of handling deeplink. For example, if X app is capable of handling https://google.com(sample link) but deeplink launches browser instead of X app.
* Fixes push impression not raised bug for Timer template

### Version 1.0.2 (April 26, 2022)
* UI bug fixes for Push Notification metadata
* Timer template fixes for `title`, `title_alt` along with `pt_big_img`, `pt_big_img_alt`
* Small content view text cropping fixes for Android versions less than 23
* Darker arrows for navigation in ManualCarousel & Filmstrip Carousel template
* Fixes five icon template dismissible on multiple onClickListeners
* Fixes UI issue when only 3 icons were configured in Five icon template
* Fix validation for `deepLink(optional)` key in ZeroBezel template

### Version 1.0.1 (March 2, 2022)
* Improved image handling for Basic, AutoCarousel, ManualCarousel templates.
* Allows either or both  `pt_timer_threshold` and `pt_timer_end` for Timer template.

### Version 1.0.0 (December 20, 2021)
* Stable release! 🎉
* Supports Xiaomi, Huawei notification messages out of the box
* Supports Pull Notifications out of the box
* Supports Android 12
* Supports CleverTap Android SDK v4.4.0

### Version 0.0.8 (April 27, 2021)
* Making deep-links truly optional. Fixes issues #43 & #46
* Fixes issue #45 where `break` statement was missing
* Adds support for Android 11 and [CleverTap Android SDK v4.1.0](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTCORECHANGELOG.md)
* Fixes a rare NPE when silent notification channel was being created
* Removes support for JCenter

### Version 0.0.7 (February 4, 2021)
* Fixes deeplinks in Manual Carousel Template

### Version 0.0.6 (January 20, 2021)
* Supports CleverTap Android SDK v4.0.2
* Removes support for Video Push Notifications.

Video Push Notifications required an `implementation` dependency of Exoplayer by the app.
Based on feedback, not all developers were comfortable with adding the Exoplayer dependency.
This version removes Video Push Notifications and we will re-introduce them as a separate module soon.
Video Push notifications can still be used with `v0.0.5` of the Push Templates SDK.

### Version 0.0.5 (October 29, 2020)
* Added support for [CleverTap Android SDK v4.0.0](https://github.com/CleverTap/clevertap-android-sdk/blob/master/docs/CTV4CHANGES.md)
* Added `filmstrip` type to Manual Carousel Template. See [README](https://github.com/CleverTap/PushTemplates/blob/master/README.md) for details.
* ExoPlayer is now an `implementation` dependency for PushTemplates SDK

### Version 0.0.4 (August 19, 2020)
* Removed `Rated` event.
* The library will now never raise extra events apart from CleverTap System Events and events given to the library by KV pairs.
* CTAs on Video, Rating and 5 CTA Template can now be tracked in the event Notification Clicked with in the property `wzrk_c2a`.
* Added support for collapse key.
* Performance enhancements

### Version 0.0.3 (August 3, 2020)
* Added 5 more templates - Video, Manual Carousel, Timer, Zero Bezel & Input Templates
* Added support for multiple instances of CleverTap
* Performance enhancements

### Version 0.0.2 (May 21, 2020)
* Added Duplication check
* Added support to enable/disable logs
* Performance enhancements

### Version 0.0.1 (May 12, 2020)
* First release :tada:
* Supports 5 templates - Basic, Auto Carousel, Rating, Product Catalog and Five Icons
* Compatible with CleverTap Android SDK v3.8.0