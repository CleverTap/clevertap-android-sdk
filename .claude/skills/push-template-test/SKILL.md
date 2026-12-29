---
name: push-template-test
description: Fire a push template payload on an emulator or phone without a campaign and check the collapsed and expanded layouts. Use when changing clevertap-pushtemplates, a notification layout, image styling, Live Update (pt_progress) or rendering code, or when asked to test a template.
---

# Test a push template on a device

Unit tests do not show layouts. Render the payload on a device and measure it. The `verify-on-device` skill
has the general adb checks. This skill is for templates.

## Template types

`pt_id` picks the template (`clevertap-pushtemplates/src/main/java/com/clevertap/android/pushtemplates/TemplateType.kt`): `pt_basic`, `pt_carousel`,
`pt_manual_carousel`, `pt_rating`, `pt_five_icons`, `pt_product_display`, `pt_zero_bezel`, `pt_timer`,
`pt_input`, `pt_video`, `pt_cancel`, `pt_vertical_img`, `pt_icons`, `pt_progress`. The payload keys for each one
are in `templates/CTPUSHTEMPLATES.md` (the source; `docs/CTPUSHTEMPLATES.md` is a copy made by the `copyTemplates`
Gradle task, so do not edit it).

## Fire a payload

`PushTestReceiver` and the Local Push screen are in the **debug** sample only (`sample/src/debug`). Install with
`./gradlew :sample:installLocalDebug` (the `local` flavor uses the repo code; see `verify-on-device`).

On Android 13+ (API 33) a fresh install shows nothing until the notification permission is granted:
`adb shell pm grant com.clevertap.demo android.permission.POST_NOTIFICATIONS`

- Short payload, by broadcast (basic):
  ```
  adb shell "am broadcast -n com.clevertap.demo/.PushTestReceiver \
    --es pt_id pt_basic --es pt_title Title --es pt_msg Message \
    --es pt_big_img 'https://...' --es pt_dl1 'https://example.com'"
  ```
  Auto carousel (required: `pt_img1`, `pt_img2`, `pt_img3` and `pt_dl1`; images must be https and reachable):
  ```
  adb shell "am broadcast -n com.clevertap.demo/.PushTestReceiver \
    --es pt_id pt_carousel --es pt_title Title --es pt_msg Message \
    --es pt_img1 'https://...' --es pt_img2 'https://...' --es pt_img3 'https://...' \
    --es pt_dl1 'https://example.com'"
  ```
  Quote every value that has `&` or a space, or the shell cuts the command there. Use a script for long commands,
  because pasting them into a terminal can add line breaks. All keys can also go into one JSON string in `pt_json`.
  `nt` and `nm` are the plain (non-template) title and message keys; templates use `pt_title` and `pt_msg`.
- Longer payload: the **Local Push (JSON)** screen takes a JSON payload. Open the sample, scroll to the
  debug-only **LOCAL PUSH (JSON)** section on the home screen and tap **Open Local Push Tester**. Presets are in
  `sample/src/debug/assets/local_push/`: `01_basic`, `02_basic_border_and_corners`, `03_auto_carousel`,
  `04_manual_carousel`, `05_zero_bezel`, `06_timer`, `07_rating`, `08_product_display`,
  `09_product_display_linear`, `10_five_icons`. There is no preset for `pt_input`, `pt_video`, `pt_cancel`,
  `pt_vertical_img`, `pt_icons` or `pt_progress`: write the payload from `templates/CTPUSHTEMPLATES.md`.
- `pt_progress` (Live Update): the payload is a wrapper plus a `data` object, not flat `pt_*` keys. The format is in
  `sample/live-updates-test/PT_PROGRESS_PAYLOAD.md`. Save it as `payload.json` and run:
  ```
  adb shell "am start -n com.clevertap.demo/.LiveUpdatePayloadActivity --es payload '$(cat payload.json)' --ez send true"
  ```
  Without `--ez send true` (or on a non-debuggable build) it only fills the text box; tap Send there. It sends
  nothing by itself.

The helper adds `wzrk_pn`, `wzrk_cid` and the account id, and leaves `wzrk_id` out on purpose, so a local test does
not raise Notification Viewed events on a real account.

## Keys the SDK requires

A payload that fails validation is skipped with a log line. Read `adb logcat -d` for it before debugging layout.

- A deeplink: `pt_dl1` (`Deeplink is missing or empty`). Some templates need more: `pt_rating` also needs
  `pt_default_dl`, and `pt_product_display` and the icon templates need `pt_dl1` to `pt_dl3`. Check the key table for the template.
- `pt_input`: `wzrk_acts` (`Actions is missing or empty`).
- Images must download within the SDK's timeouts. Use a real host. Images do not download on a device with no network.

## What to check

1. Collapsed and expanded, for every changed template. Expand the shade with
   `adb shell cmd statusbar expand-notifications`. Clear old cards first (`adb shell am force-stop com.clevertap.demo`),
   so notifications do not group.
2. Measure. `adb shell uiautomator dump` gives the bounds of every view. State the measured number. Do not infer
   from the XML: the system clips custom views to row heights the layout does not show.
3. Android version. Check the oldest and the newest you can: styling that needs API 31 does nothing below it,
   and Live Updates differ on Android 16.
4. Dark mode, a long title and message, and a missing optional key.
5. `adb logcat -d | grep -E "NotificationService|FATAL"`. A warning or `Removed too large RemoteViews` means the images
   in the notification add up to too many bytes. The system drops the notification above about 5 MB and warns above
   about 2 MB (these are Android's own limits and have been seen on API 36). Carousels with several large images
   are the usual cause. Use the recommended image sizes from the "Recommended Resolution" table in `templates/CTPUSHTEMPLATES.md`, not larger ones.
6. Taps: the notification, each button, and a deeplink. Check they open the right screen from the background and
   after the app is killed.

## Live Update (`pt_progress`) notes

- On Android 16 the promoted status-bar chip is hidden while the app is in the foreground. Press HOME first.
- A promoted notification is always expanded. Collapsed appears only when it is not promoted.
- A swipe or a timeout raises the Live Activity `Dismissed` state.

## Report

Say the device or emulator, Android version, screen size, the payload (or preset), what you measured and what you saw
in `logcat`. Say what you did not test (other versions, a real network, a real device).
