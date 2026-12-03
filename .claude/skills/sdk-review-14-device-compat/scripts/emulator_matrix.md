# Emulator matrix: images, commands and what still needs a real device

Use with `references/compat-matrix.md`. Commands assume `adb`, `emulator` and `avdmanager` from the Android SDK are on `PATH`. Replace `<pkg>` with the test app package. Keep payloads and sample hosts in the scratchpad, never in the repo.

## 1. Images to create
| Name | API | Image type | Why |
|---|---|---|---|
| `c23` | 23 | `google_apis` x86_64 | minSdk: SQLite 3.8, `AbstractMethodError`, no channels, no `Chronometer` countdown |
| `c26` | 26 | `google_apis` | channels, background limits |
| `c29` | 29 | `google_apis` | SQLite 3.22, background activity start |
| `c31` | 31 | `google_apis` | `PendingIntent` mutability, exported, trampoline |
| `c33` | 33 | `google_apis_playstore` | `POST_NOTIFICATIONS`, TalkBack, per-app language |
| `c34` | 34 | `google_apis` | receiver flags, FGS types |
| `c35` | 35 | `google_apis` and a "16 KB Page Size" variant | edge-to-edge, 16 KB |
| `c36` | 36 | `google_apis` | predictive back default, ProgressStyle |
| `c37` | 37 | latest preview/stable image available | Android 17 rules |
| `aosp34` | 34 | AOSP (no Play Services) `default` target | no-GMS, WebView absent tests |
| `tab` | 35/36 | Pixel Tablet / Foldable AVD | `sw600dp`, fold, multi-window |

Create: `avdmanager create avd -n c31 -k "system-images;android-31;google_apis;x86_64"` (use `arm64-v8a` on Apple silicon). List installed images: `sdkmanager --list_installed`. Start: `emulator -avd c31 -no-snapshot-save`.

## 2. Test app hosts (sample module, scratchpad build)
Build the `sample` host with these variants and install each on the matching image:
- `targetSdk` 23 and `targetSdk` 35+ (host target changes the rule, not only the OS).
- `work-runtime` 2.9.1 forced (`configurations.all { resolutionStrategy.force ... }`) and 2.10.x.
- Media3 absent / 1.0.x / latest. ExoPlayer v2 only (to see the 9.0.0 log).
- A host with `android:process=":remote"` service that touches `CleverTapAPI`.
Do not commit these changes.

## 3. Common commands
```
adb devices
adb shell getprop ro.build.version.sdk
adb shell pm grant <pkg> android.permission.POST_NOTIFICATIONS        # 33+
adb shell pm revoke <pkg> android.permission.POST_NOTIFICATIONS
adb shell appops get <pkg>
adb shell dumpsys notification --noredact | grep -A5 <pkg>             # posted notifications and channels
adb logcat -c; adb logcat -v time | grep -iE "CleverTap|<pkg>|AndroidRuntime"
```

## 4. Per-area recipes
- **Doze (partial):** `adb shell dumpsys deviceidle force-idle`, send a push, `adb shell dumpsys deviceidle unforce`. Emulator proves the SDK handles idle, not OEM kill.
- **Background / killed app:** `adb shell am force-stop <pkg>` (this puts the app in stopped state: no FCM until the user opens it; that is Android, not an SDK bug) vs swipe from recents (`adb shell input keyevent KEYCODE_APP_SWITCH` then swipe) which differs by OEM (real device).
- **Notification tap trampoline:** tap from the shade with the app killed and in background, on 29/31/34. Check `adb logcat | grep -i "BAL\|Background activity start"`.
- **No Play Services:** use `aosp34`, or on a Play image run `adb shell pm disable-user --user 0 com.google.android.gms` (breaks a lot; restore with `pm enable`). Confirm the SDK inits, in-apps and inbox work, no crash at push init.
- **WebView missing/old:** `adb shell pm disable-user --user 0 com.google.android.webview` (also `com.android.webview` on AOSP). Trigger an HTML in-app. Expect: no crash, in-app dropped, log. Restore with `pm enable`.
- **Low memory:** start AVD with `-memory 1024`; `adb shell am send-trim-memory <pkg> RUNNING_CRITICAL`; open a big image/GIF in-app.
- **Work profile / second user:** `adb shell pm create-user --profileOf 0 --managed work` or `adb shell pm create-user guest2`; `adb shell am start-user <id>`; `adb install --user <id> app.apk`. Check init and prefs per user.
- **Direct boot:** set a secure lock (PIN) in the emulator, `adb reboot`, before unlock run `adb logcat | grep -i "CleverTap\|BOOT_COMPLETED"`. Geofence boot receiver runs after unlock.
- **Multi-process:** the sample `:remote` service reads a profile/identity at start; confirm one `CleverTapAPI` per process is acceptable and no DB lock errors (`adb logcat | grep -i "database is locked\|SQLiteDatabaseLockedException"`).
- **Clock/time zone:** `adb shell settings put global auto_time 0; adb shell settings put global auto_time_zone 0; adb shell date <MMDDhhmm[[CC]YY][.ss]>` (needs root/emulator), `adb shell service call alarm 3 s16 Asia/Tokyo` (works on many images; otherwise use Settings > Date and time). Test TTL, caps, calendar windows across midnight.
- **Locale / per-app language:** `adb shell cmd locale set-app-locales <pkg> --locales ar` (33+), `adb shell settings put system user_rotation` for rotation, `adb shell wm size` for size.
- **16 KB page size:** start a 16 KB image, `adb shell getconf PAGE_SIZE` prints 16384. Install a release/debug APK with push templates and show a GIF push or a GIF in-app. Static check without a device: unzip the AAR/APK and read ELF `p_align` for each `.so` (>= 0x4000), or `zipalign -c -P 16 -v 4 app.apk` for APK zip alignment.
- **Edge-to-edge/predictive back:** `adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural`; developer option for predictive back; host target 35 and 36.
- **Android 17 rules:** host target 37; check `static final` `@Variable` and large-screen orientation.

## 5. Needs a real device (cannot be proven on an emulator)
| Topic | Device to use | What to look for |
|---|---|---|
| Xiaomi/Redmi/POCO autostart, battery saver, notification shade | MIUI/HyperOS phone | push when swiped away; shade layout of templates |
| Oppo/Realme/OnePlus (ColorOS/OxygenOS) | any | push when app killed [JO-9]; Viewed events |
| Vivo (Funtouch/OriginOS) | any | background restrictions, event capture [DV-01] |
| Samsung One UI (sleeping apps, Android 16 One UI 8) | Galaxy A-series and S-series | push when killed; RemoteViews collapsed height; promoted live updates |
| Huawei EMUI/HarmonyOS without GMS | HMS phone | HMS provider, no GMS classes touched |
| Foldable hinge/posture, flex mode | Pixel Fold / Galaxy Z | half-interstitial after fold; push primer after fold |
| Chromebook (ARC), keyboard/mouse | Chromebook | in-app dismiss with keyboard, resizable window |
| TalkBack speech quality | any phone | labels read as intended (Phase 13) |
| Real FCM delivery (high priority, Doze) | any with a test account | end-to-end timing, rate limits |
| Low-end 1-2 GB RAM device | Android Go phone | OOM with images, RemoteViews bitmap budget |

Write the result in the findings file matrix as: `E: c31 target 35 -> ok`, `D: not run, needs Xiaomi`, or `R: reasoned`.
