# Phase 13 checklist: UI, accessibility, RTL, dark mode, font scale

Ids in `[]` are catalog ids (`skills/sdk-review-0-regression-catalog`) or ticket/PR numbers. Class and file names are real; confirm on the head commit.

## A. Screen reader (TalkBack)
- Every actionable view (close, CTA button, mute, play, expand, tab, carousel dot) has a label: `android:contentDescription`, visible text, or `labelFor`. Pure decoration gets `android:importantForAccessibility="no"`.
- In-app image alt text comes from the payload (`CTInAppNotificationMedia.contentDescription`, `CTLocalInApp.setImageUrl(url, contentDescription)`, key `Constants.KEY_ALT_TEXT`). Empty alt text means the image must be marked not important, not read as "unlabeled". A recent fix did this: set `importantForAccessibility` on in-app images from the alt text. Check new image views follow the same rule.
- In-app shown announcement: the current code calls `ViewCompat.setAccessibilityPaneTitle(view, getString(R.string.ct_inapp_message_shown))` (`CTInAppBaseFragment`, `CTInAppHtmlBannerOverlay`), with a string resource and not a hard-coded text. Earlier commits added and moved the announcement string (2d2118d1c, 55fa4d396, eaddb0885); the code has changed since, so re-read it. Check any new in-app type announces once, not on every rotation.
- Close button touch target 48dp with an accessibility label. [commit 9722d8b5c] New or edited close/dismiss buttons must keep both.
- Carousel pager (`CTCarouselViewPager`): `importantForAccessibility` must not be `auto` with only a contentDescription (TalkBack skips it); page position goes to `stateDescription`, not `announceForAccessibility`, so it is not spoken twice. [PR #1039]
- Inbox video rows: the play button (`CTInboxBaseMessageViewHolder` sets its `contentDescription` from a string resource), the mute button in the in-app video player (`video/inapps/Media3Handle` sets `muteButton.contentDescription` from a string resource) and the "not playing" play button added in 9.0.0 need labels that say what they do and update with state (mute/unmute, play/pause).
- Dynamic content descriptions are localized strings with `%s` placeholders, not concatenated English.
- Focus order: reading order follows visual order; `accessibilityTraversalBefore/After` only when needed. Dialog-like in-apps (`InAppNotificationActivity`) take focus on show and return it on dismiss. Nothing behind the in-app stays focusable (use `importantForAccessibility` on the host root only if the SDK owns it; otherwise note as Question).
- Custom views that fake a button (`ImageView` with `OnClickListener`) need `Button` role: `ViewCompat.setAccessibilityDelegate` or use `AppCompatImageButton`. Check `onInitializeAccessibilityNodeInfo` role in custom views (`CTInAppWebView`, PIP views `PIPCompactView`, `PIPExpandedView`).
- Timed UI (auto-dismiss, auto carousel, timer template) can be too fast for assistive tech: check there is a way to stop or that the timeout is at least the platform accessibility timeout (`AccessibilityManager.getRecommendedTimeoutMillis`). Usually a Question.

## B. Touch targets
- Interactive view at least 48dp x 48dp. Use `ct_inbox_min_tap_target` (48dp, `values/dimens.xml`) and `minWidth/minHeight`, or `TouchDelegate`. A 24dp icon with padding to 48dp is fine.
- Adjacent targets at least 8dp apart (inbox tabs, carousel arrows, PIP controls).
- Push template buttons in RemoteViews: `five_cta_*`, `icons_icon_row.xml`, `rating.xml` stars. RemoteViews cannot use `TouchDelegate`; use layout size. Measure on a device. [PT-02, PT-03, JO-4]

## C. Color, contrast, dark mode
- Hard-coded hex in layouts/drawables (`#FFFFFF`, `#ABABAB` in `pt_rounded_button.xml`) next to theme-driven text: unreadable in the other mode. Prefer `?attr/` or `@color/` with a `values-night` override. Existing night files: `clevertap-core/.../values-night/styles.xml`, `clevertap-pushtemplates/.../values-night/colors.xml`.
- Server-driven colors (`parseColor` on payload values, the colour helper in `clevertap-pushtemplates/.../Utils.java` that falls back to a default) are the sender's choice. The SDK must still not crash on a bad string. [CR-01] Do not report "payload color has low contrast" as an SDK defect; report only a hard-coded SDK color pair.
- Contrast: normal text >= 4.5:1, large text and icons >= 3:1, in both modes. State the two colors and compute the ratio.
- Notification text color in RemoteViews: custom layouts must use `@android:style/TextAppearance.Material.Notification.Title` / `.Info` (or `?android:attr/textColorPrimary` resolved by the system), not a fixed black/white. A fixed color is unreadable in dark shade (Android 12+ dark notifications) and on tinted backgrounds. Check `TextView` styles in `clevertap-pushtemplates/.../layout*/`.
- Force dark: no `android:forceDarkAllowed` in the SDK. For WebView in-apps (`CTInAppWebView`), algorithmic darkening (`WebSettingsCompat`) is the host's choice; do not change it silently. Note any new WebView surface as a Question.
- Do not rely on color alone for state (rating star selected, timer urgent): add shape, text or description.
- `CTInboxActivityTheme` parent is `Theme.AppCompat.DayNight`: new inbox views must use theme attributes, not `@color/white`.

## D. Font scale and display size
- All text in `sp`, never `dp`/`px`. Search added `textSize="..dp"` and `setTextSize(TypedValue.COMPLEX_UNIT_PX|DIP`.
- No fixed `layout_height="NNdp"` on a container that holds text (push template rows like `five_cta_collapsed_with_text.xml` 40dp, `pt_progress_fallback.xml` 36dp/16dp; inbox rows). Use `wrap_content` + `minHeight`.
- `maxLines`/`ellipsize` on titles so 200% does not push buttons out; but never ellipsize the only action label. Buttons use `minHeight` and wrap.
- Scrollable fallbacks: an in-app body (`inapp_*` layouts) with long text at 200% must scroll or truncate, and the CTA must stay reachable. Test `font_scale 2.0` plus `wm density` +30%.
- Push notification system shade caps font scale (the system limits large text in notifications) but the SDK's own `TextView` size in expanded RemoteViews does not shrink; measure. [LC-13, JO-4]
- Inbox list rows: `inbox_simple_message_layout`, `inbox_icon_message_layout`, `inbox_carousel_*`: check both `layout` and `layout-land` variants at 2.0.
- Display size (density) increase: dp-based fixed-size images shrink or overflow; check `wm density` at 1.3x the default.
- `android:autoSizeTextType` on timer/progress text must have min/max in `sp`.

## E. RTL and locale
- Use `start/end` for margin, padding, gravity, `layout_alignParentStart`, `drawableStart`. Flag `layout_marginLeft/Right`, `paddingLeft/Right`, `gravity="left"`, `drawableLeft`, `layout_alignParentLeft`. Real example in the repo: `layout-land/inbox_simple_message_layout.xml` uses `marginLeft/marginRight` lines. New code must not copy that.
- Manifest of the SDK does not set `android:supportsRtl`; the host does. With the host `supportsRtl="true"` and a `minSdk` 23 target, `left/right` attributes are still honoured literally on API 17+ only when `start/end` absent. Mixed use is the bug.
- Directional icons (back arrow, chevron, next/prev carousel arrows, play triangle is NOT mirrored, progress bars fill from start): add `android:autoMirrored="true"` on vector drawables, or provide `-ldrtl` variant. Media transport controls (play, seek) stay LTR by convention: set `android:layoutDirection="ltr"` on the player control bar. Check `ct_exo_styled_player_control_view.xml`.
- Programmatic layout: `View.getLayoutDirection()`, `TextUtils.getLayoutDirectionFromLocale`, `Gravity.START`, `ViewPager` swipe direction (carousel starts at the right in RTL; `CTCarouselViewPager` and `ViewPager2` need `layoutDirection` aware logic), `RecyclerView` `LinearLayoutManager` horizontal reverse.
- Animations/translations with hard-coded sign (`translationX = -width`): flip for RTL.
- Text with mixed direction (URLs, numbers in Arabic/Hebrew): `textDirection="locale"` or `firstStrong`; `BidiFormatter` when concatenating.
- Locale-dependent formatting: `String.format` without `Locale`, `NumberFormat`, date strings in Inbox timestamps (`CTInboxMessage` date), 12/24-hour. Use the user's locale; never `Locale.US` for display.
- Timer template countdown digits: `Chronometer` and `DateUtils` follow locale; RemoteViews `setChronometer` format must not be hard-coded English.

## F. Screen size, orientation, folds, cutouts, insets
- Resource variants: `layout`, `layout-land`, `layout-sw600dp`, `layout-sw600dp-land`, `values-sw720dp*`. A new view in one variant must exist in all siblings or the `findViewById` returns null -> NPE. Diff the id sets. [JD-9 pattern, LC-04]
- Compute dimensions at layout time, not once at start (fold, rotate, split-screen). Half-interstitial and push primer are the known places. [LC-04, SDK-6328, SDK-6342, changelog 9.0.0]
- Target 35+ edge-to-edge: content must not sit under status bar, nav bar, or cutout. `CTXtensions.kt` has `ViewCompat.setOnApplyWindowInsetsListener` helper; new fullscreen UI must use it. Inbox toolbar, in-app close button, PIP controls (`PIPExpandedView`, `PIPRootContainer` apply insets) must clear system bars and `displayCutout`, and the IME (`ime` insets) for text input templates.
- `windowSoftInputMode` and keyboard: Input Box template and any in-app with a text field.
- Tablets >= 600dp: no portrait lock (apps targeting API 36 on Android 16 have `screenOrientation` and resizability limits ignored on screens of 600dp or more, with a temporary opt-out; the opt-out ends for apps targeting API 37). In-app orientation filter: portrait-only in-apps are not shown in landscape except header/footer/PIP. Changelog 9.0.0 note. Check any new in-app type decides on the same rule and that campaigns marked portrait only do not silently vanish. [CP-11]
- Multi-window / split-screen and freeform: do not use `Display.getMetrics`/`getRealSize` for in-app size; use the window/activity size (`WindowMetrics` on API 30+, with a fallback below). See `CTInAppBaseFullNativeFragment` line using `density` with `SDK_INT >= R`.
- `configChanges` in the SDK manifest only lists `keyboardHidden` for `InAppNotificationActivity` and `CTInboxActivity`, so rotation recreates them. New state must survive recreation. [Phase 4]
- PIP (Media3 in-app PIP views, not system PiP): drag bounds must respect insets and fold; position after rotation stays on screen.
- Predictive back (system animations are on by default for apps targeting API 36 on Android 16 or higher, and `onBackPressed` is then not called): back handling uses `OnBackPressedDispatcher` (`InAppNotificationActivity` line ~128, `PIPRootContainer`). Overriding `onBackPressed()` without a callback does nothing on Android 16 for apps targeting 36 (unless the app opts out). Back must dismiss the topmost SDK layer first (video fullscreen -> inbox -> activity) and still fire the dismiss callback/analytics once. [SDK-3915, LC-06]

## G. Motion
- Auto-advancing carousels, auto-play video, looping GIFs: must be pausable; respect `Settings.Global.ANIMATOR_DURATION_SCALE == 0` (reduced motion) where the SDK drives its own animation; GIF/auto-play is a Question for product.
- Do not run `ValueAnimator` for decoration that ignores the animator scale; check `AnimatorSet` usage in `Utils`/in-app fragments.
- Auto-play video starts muted (9.0.0 behaviour); an unmuted video must not start by itself.

## H. RemoteViews (push templates)
- Size budget: bitmaps total (`RemoteViews` bitmap memory limit) and the 1 MB Binder limit; carousel 3 x 1024x512 images dropped as too large. [LC-13, F-OOM-UNBOUNDED]
- Only views allowed in RemoteViews: `FrameLayout, LinearLayout, RelativeLayout, GridLayout, AnalogClock, Button, Chronometer, ImageButton, ImageView, ProgressBar, TextView, ViewFlipper, ListView, GridView, StackView, AdapterViewFlipper, TextClock, CheckBox/RadioButton/Switch (API 31+)`. `ConstraintLayout`, `CardView`, `MaterialButton`, `RecyclerView`, custom views inflate-fail ("Couldn't inflate"). Check every changed XML in `clevertap-pushtemplates/src/main/res/layout*`.
- No custom fonts, no `app:` attributes, no data binding, no vector gradients on API < 24 as `src` (use `srcCompat` is not allowed).
- Collapsed vs expanded: collapsed budget is about 64dp on API 23-30 and system-controlled on 31+ (`layout-v31`). Five Icons collapsed with text was 98dp vs 64dp. [JO-4] Measure with uiautomator dump.
- Expanded max about 256dp with the standard header; custom rating expanded row measured 358dp max on device and clipped Submit with all fields on. [PT-03]
- Android 12+ custom notification decor: the system draws the header (app name, time, expand). Do not add your own top margin for it, do not assume background white. Use `layout-v31` for differences. [PT-02]
- Timer (`timer.xml`, `timer_collapsed.xml`): `Chronometer` countdown, `setChronometerCountDown(true)` needs API 24+; check API 23 fallback.
- Progress (`pt_progress_fallback.xml`, `ProgressStyle.kt`, `NativeProgressApi.kt`): Android 16 native `ProgressStyle` promoted = always expanded; collapsed when not promoted; 4 points native limit. Fallback layout is the one non-16 users see; both must be checked.
- Dark mode: notification background follows the system shade. `values-night/colors.xml` in the module exists. Text must use theme attrs, not `#000000`.
- Click targets: each clickable view gets a unique `PendingIntent` request code and flags (`FLAG_IMMUTABLE`, `FLAG_UPDATE_CURRENT`; mutable only with RemoteInput) so one tap does not trigger another. [JD-3, JD-4]
- Content description in RemoteViews: `setContentDescription` is available on API 15+ via `RemoteViews.setContentDescription`; set it for icon-only buttons (five icons, rating stars).
- Notification text size at 200% font scale: RemoteViews `TextView` scale; verify no clipped title/message in expanded and collapsed.

## I. Strings and localization
- No user-visible text hard-coded in Kotlin/Java or layout `android:text="..."`. Use `@string` in `strings.xml`. Hits in the repo today use `@string/...` (`no_messages_to_show`, `confirm_btn`). A literal `android:text="` is a finding unless it is `tools:text`.
- No sentence building by concatenation; use format strings with positional args `%1$s`.
- Plurals: `getQuantityString`, not `"item" + (n==1 ? "" : "s")`.
- `translatable="false"` only for non-text values (ids, urls).
- Each new string has a plan for translations (SDK ships English only plus whatever the host overrides: names should be stable and documented for override, prefix `ct_`).
- Accessibility strings (announcements, descriptions) follow the same rules.
- Server-provided text (payload) is rendered as-is; do not log it, do not parse HTML from it unless the existing path does (`Html.fromHtml`). Emoji: HTML in-app on API 33 renders emoji wrongly [JO-15].

## J. Playback UI (Media3 / PIP)
- Controls: `ct_exo_styled_player_control_view.xml` and `CtVideoControls.*` styles. Each button label, 48dp, state description (playing/paused/muted).
- Fullscreen: system bars hidden with `WindowInsetsControllerCompat`; restored on exit and on rotation; cutout mode `shortEdges` in landscape.
- Poster/placeholder: plain grey while poster loads (9.0.0); the placeholder has `importantForAccessibility="no"`.
- Missing Media3: UI must not show a broken control; see Phase 14 for module-absence rules.
- Video resume after rotation/fold keeps position, mute state, and play button state. [LC-07, 9.0.0]

## Added from web best practices (2026-12-02)
Counts were re-measured on the SDK source at this date. Re-count before quoting. Sources are Android's own pages unless noted.

### A+. Screen reader: sharper rules
- [ ] Description says the purpose, not the role or the picture: "Close", not "close button" or "X icon"; no word "button"/"image" (TalkBack adds the role). Same string on every row item (inbox rows, carousel dots) = MINOR; add the position or title so a listener can tell them apart. Check: `grep -rn 'contentDescription' <changed layouts>`; today 158 refs in module `res` (127 core). Payload alt text (`KEY_ALT_TEXT`) is the sender's choice, not an SDK defect. https://developer.android.com/guide/topics/ui/accessibility/apps
- [ ] Decorative view (background, divider, poster placeholder): `importantForAccessibility="no"` and NO label (a label adds TalkBack noise). Today 25 `importantForAccessibility` uses in core `res` (inbox layouts). MINOR when missing on a new decorative view.
- [ ] Gesture-only actions need an alternative. A NEW action reachable only by swipe, drag, long-press or edge-swipe, with no button or `AccessibilityActionCompat`/`ViewCompat.addAccessibilityAction`, = MEDIUM. Candidates in the repo: carousel swipe (`CTCarouselViewPager`, which already adds `ACTION_CLICK`), PIP drag (`PIPDragHandler`, `PIPCompactView`, `PIPRootContainer`), in-app gestures (`PartialHtmlInAppGestureListener`), inbox row touch handling (`CTInboxBaseMessageViewHolder`), video seek. Today `AccessibilityActionCompat` appears only in `CTCarouselViewPager`. Verify the inbox delete/read actions have a button before flagging old code (PRE-EXISTING). Add `onClickLabel` (`ViewCompat.replaceAccessibilityAction`) when the default "double tap to activate" is unclear. https://developer.android.com/guide/topics/ui/accessibility/principles
- [ ] Dialog-like SDK screen (`InAppNotificationActivity`, in-app fragments): has a unique pane title (`accessibilityPaneTitle`, API 28+) or one announcement. Today `ViewCompat.setAccessibilityPaneTitle` is used in `CTInAppBaseFragment` and `CTInAppHtmlBannerOverlay` (one fixed string, `ct_inapp_message_shown`); `announceForAccessibility` appears only in a comment. A new in-app screen without a pane title is MINOR; keep the "announce once" rule. Titles must not be generic ("List", "Details").
- [ ] One TalkBack stop per row: an inbox/native-display row with icon, title, message, time and buttons should not create 5+ stops that repeat text. MINOR; rows with several real buttons must keep them separate.
- [ ] Contrast numbers (compute and label "computed"): text under 18sp (or bold under 14sp) needs 4.5:1; larger text and icons need 3:1; both light and dark. Do not use colour alone for state.
- [ ] Automated check: suggest `AccessibilityChecks.enable()` in one Espresso test as a QUESTION (none exists in the repo). A PR that fixes an accessibility issue should add a regression assertion (content description present, `ViewAssertions`). https://developer.android.com/training/testing/espresso/accessibility-checking
- [ ] Media: pause/mute/caption controls exist and have state descriptions (see section J).

### E+. RTL: mechanical scan and gaps
- [ ] Mechanical scan on ADDED lines (MINOR; MEDIUM when the view is a close/CTA button or a text block, because the mirror failure is visible): `git diff -U0 <base>...<head> -- '*/res/*' | grep -nE '^\+.*(layout_margin(Left|Right)|android:padding(Left|Right)|gravity="[^"]*(left|right)|drawable(Left|Right)|layout_alignParent(Left|Right)|layout_to(Left|Right)Of|layout_align(Left|Right))'`. `scripts/ui_scan.sh` does the same. Today 32 layout files across `clevertap-core` (21) and `clevertap-pushtemplates` (11) use left/right, plus `values/styles.xml` in core. Examples: `layout-land/inbox_simple_message_layout.xml`, `inapp_cover.xml`, `inapp_half_interstitial.xml`. Existing lines are PRE-EXISTING; flag only added lines. When a view has BOTH `start/end` and `left/right`, `start/end` wins: not a bug. https://developer.android.com/training/basics/supporting-devices/languages
- [ ] Directional vector (back arrow, chevron, next/prev) without `android:autoMirrored="true"` or an `-ldrtl` variant = MINOR. Today 0 files set `autoMirrored` and there is no `-ldrtl` folder. The play triangle and media transport icons must NOT mirror (`ct_exo_styled_player_control_view.xml` already sets `layoutDirection="ltr"` on the control bar: keep it).
- [ ] View created in code and added to the host window (PIP overlay views, dialogs, toast-like UI) must take its direction from the resources: `view.layoutDirection = resources.configuration.layoutDirection` (or inflate with the activity context, which inherits it). Today there is no `layoutDirection` set in `src/main` code. Report only a view built with `Application` context or a bare `WindowManager.addView`; views inflated with the activity context inherit it (false positive). MEDIUM when it is visible.
- [ ] `CTCarouselViewPager` extends the v1 `androidx.viewpager.widget.ViewPager`, which has no built-in RTL support. A PR that touches carousel direction, swipe or page order needs an RTL check = MEDIUM when missing. A new pager should use `ViewPager2`.
- [ ] Payload or user text inserted into an SDK string with `%s` (name, title, URL, number) without `BidiFormatter.getInstance().unicodeWrap(...)` = MINOR; today `BidiFormatter` is not used in the SDK. Machine strings (URI, JSON) are excluded.
- [ ] Test with the developer option "Force RTL layout direction" and also with a real RTL locale (`ar`, `he`). `supportsRtl` is the host manifest's decision.

### F+. Edge-to-edge and gesture insets
- [ ] Target 35+ enforces edge-to-edge on Android 15+. For a new fullscreen SDK window handle `systemBars`, `displayCutout`, `systemGestures` and `ime` insets (today the SDK touches insets in `PIPRootContainer`, `PIPExpandedView`, `CTInAppBaseFullFragment`, `CTXtensions.kt`; `displayCutout` appears 6 times in `src/main`). https://developer.android.com/develop/ui/views/layout/edge-to-edge
- [ ] Scrolling list under the navigation bar (inbox `RecyclerView`, in-app body): needs `clipToPadding="false"` with bottom padding from the inset, or the last item is unreachable = MEDIUM (MAJOR if a CTA is hidden). Today `clipToPadding="false"` is set only in `ct_exo_styled_player_control_view.xml` and `product_display_linear_expanded.xml` (two folders), none in the inbox or in-app layouts.
- [ ] API 29 and below: a listener that returns `CONSUMED` stops insets reaching sibling views unless `ViewGroupCompat.installCompatInsetsDispatch` (core 1.16+) is used; the SDK's `androidx.core` is `1.13.0`. Prefer non-consuming listeners. minSdk is 23, so verify on an API 29 emulator or mark Not verified.
- [ ] Edge-swipeable SDK view (PIP drag in `PIPDragHandler`, carousel near the screen edge) must account for `systemGestures` insets, or the back gesture steals the swipe = MINOR.
- [ ] Desktop windowing adds a caption bar inset; do not assume a fixed status-bar height. Dialogs and Activities that show fullscreen content call `enableEdgeToEdge` or equivalent. Predictive back and large screens stay as in section F.

### H+. Notification layout height budget (AOSP only)
- [ ] Google's limits for a custom notification layout can be as low as 48dp collapsed, 88dp heads-up and 252dp expanded, depending on the Android version. Use these as the budget and put the repo's MEASURED values next to them. The older numbers in section H ("about 64dp collapsed", "about 256dp expanded") are approximate: quote the Google range. Measured on device in this repo: Five Icons collapsed with text 98dp; custom rating expanded up to 358dp, which clipped Submit with all fields on (see `references/device-test-procedure.md`). A layout over 252dp expanded or 88dp heads-up that was not measured = MEDIUM; measured and clipped = MAJOR. OEM skins differ: say "AOSP only". https://developer.android.com/training/notify-user/custom-notification
- [ ] Text uses `TextAppearance.Compat.Notification*` (or the system `textColorPrimary`) so it follows the shade colour. Today `pt_progress_fallback.xml` does; fixed `#000000`/`#FFFFFF` text in a push layout = MEDIUM. Server-supplied colours are the sender's choice.
- [ ] No background image on `RemoteViews`; text on it may become unreadable.
- [ ] Android 12+ forces `DecoratedCustomViewStyle` (apps targeting Android 12 cannot make fully custom notifications). Do not draw your own header.

### Font scale test
- [ ] A fix for clipped text should come with a Robolectric inflate test using `@Config(qualifiers = "...")` / `fontScale` and a bound check, or a device measurement. Today there is no `fontScale` test (`grep -rn fontScale */src/test` is empty). MINOR suggestion. Robolectric text measurement is approximate; real bounds need a device. https://developer.android.com/training/testing/local-tests/robolectric
