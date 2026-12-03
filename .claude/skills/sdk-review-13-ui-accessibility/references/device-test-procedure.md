# Device test procedure for Phase 13

Use an emulator (API 34-36) or a real device. Debug build of the sample app (`sample` module) with a campaign or test payload that shows the surface. Keep test payloads in the scratchpad, not in the repo.
All commands use `adb`. Add `-s <serial>` when more than one device is attached. Always restore settings at the end (last section).

## 0. Setup
```
adb devices                         # must list one device in state "device"
adb shell getprop ro.build.version.sdk
adb shell wm size; adb shell wm density
adb shell settings get system font_scale
```
Write down the starting values so you can restore them.

## 1. Font scale and display size
```
adb shell settings put system font_scale 1.0     # default
adb shell settings put system font_scale 1.3
adb shell settings put system font_scale 2.0     # worst case; Android 14+ allows up to 2.0 in settings (nonlinear scaling)
adb shell wm density 420                         # example; use ~1.3x the default for "largest display size"
adb shell wm density reset
```

## 2. Dark mode, RTL, locale
```
adb shell cmd uimode night yes     # dark
adb shell cmd uimode night no      # light
adb shell cmd uimode night auto
adb shell settings put global debug.force_rtl 1    # RTL mirror (older images need the developer option "Force RTL layout direction")
adb shell settings put global debug.force_rtl 0
adb shell cmd locale set-app-locales <package> --locales ar    # API 33+, per-app language
adb shell cmd locale set-app-locales <package> --locales en
```
After `debug.force_rtl` or locale change, restart the app: `adb shell am force-stop <package>`.
A pseudo-locale (en-XA long text, ar-XB RTL) can be enabled with a debug build option `pseudoLocalesEnabled true`; use it to find hard-coded text.

## 3. Reduced motion
```
adb shell settings put global animator_duration_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global window_animation_scale 0
# restore: 1
```

## 4. TalkBack
```
adb shell settings put secure enabled_accessibility_services com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService
adb shell settings put secure accessibility_enabled 1
# off:
adb shell settings delete secure enabled_accessibility_services
adb shell settings put secure accessibility_enabled 0
```
The emulator needs a Google Play image for TalkBack. Swipe right/left to move focus, double tap to activate. Note what is spoken for each SDK view. Without a real run, list TalkBack as Not verified.
Quick static check without speech: `adb shell uiautomator dump` and look at `content-desc` and `focusable` on SDK views (section 6).

## 5. Orientation, size, split-screen, fold
```
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1     # 0 portrait, 1 landscape, 3 reverse landscape
adb shell wm size 1080x2400                        # phone
adb shell wm size 1600x2560 ; adb shell wm density 320   # tablet-like, sw600dp+
adb shell wm size reset
```
Use an Android Studio foldable or tablet AVD for real fold/posture tests.
Edge-to-edge and cutout: the AVD "Pixel 8/9" has a cutout; check system bars with `adb shell dumpsys window | grep -i "mCutout\|InsetsState"`.
Gesture vs 3-button nav: `adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural` (or `threebutton`).
Predictive back: Developer options > "Predictive back animations" (API 33+, on by default targeting 36).

## 6. Measure bounds with uiautomator (do not guess dp from XML)
```
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml ./ui.xml
```
Each node has `bounds="[left,top][right,bottom]"` in pixels, plus `content-desc`, `clickable`, `resource-id`, `text`.
dp = px / (density / 160). Get density from `wm density`.
Example: node `[100,200][340,440]` at 420 dpi: width 240 px = 91.4 dp.
Touch target check: `clickable="true"` nodes with width or height under 48 dp (`48 * density / 160` px) are findings.
For notifications: pull the shade first (`adb shell cmd statusbar expand-notifications`), then dump; the notification nodes sit under `com.android.systemui`. Collapsed and expanded heights are the node bounds of the notification row. This is how the 98dp vs 64dp collapsed Five Icons issue was measured.
Check clipping: a child whose bottom is greater than its parent's bottom, or text nodes with identical bounds.

## 7. Screenshots
```
adb exec-out screencap -p > shot.png
```
Name files `<surface>_fs<scale>_<light|dark>_<ltr|rtl>.png`. `scripts/device_ui_matrix.sh <out-dir> <package>` loops the matrix and takes screenshots plus a uiautomator dump for each combination, after you have opened the surface manually (it pauses once per combination only with `--prompt`, otherwise it re-captures the current screen).

## 8. Fire the surface
- In-app: a test payload via dashboard "Send Test", or `CleverTapAPI.showAppInbox()` / `pushEvent` that triggers a campaign. Keep payload JSON in the scratchpad.
- Inbox: `cleverTapAPI.showAppInbox()` from the sample app.
- Push template: `adb shell am broadcast` is not enough (needs FCM). Use dashboard test push or the sample app button that calls the renderer with a Bundle.

## 9. Restore everything
```
adb shell settings put system font_scale 1.0
adb shell wm density reset; adb shell wm size reset
adb shell cmd uimode night auto
adb shell settings put global debug.force_rtl 0
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global window_animation_scale 1
adb shell settings put system accelerometer_rotation 1
adb shell settings delete secure enabled_accessibility_services; adb shell settings put secure accessibility_enabled 0
```

## What to record
Per finding: device or AVD name, API level, OEM, settings used, screenshot path, uiautomator bounds. A finding without a measured condition is a Question.
