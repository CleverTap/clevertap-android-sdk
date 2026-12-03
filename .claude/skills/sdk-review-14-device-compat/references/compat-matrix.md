# Compatibility matrix: API level x risky feature

Legend: **E** = can be proven on an emulator image (name it), **D** = needs a real device (name the kind), **R** = reason from code and docs only, **-** = not relevant.
Level names: 23 = 6.0 (minSdk), 26 = 8.0, 29 = 10, 31 = 12, 33 = 13, 34 = 14, 35 = 15, 36 = 16, 37 = 17.
Emulator images: Google APIs image has Play Services; "AOSP" image has none (use it for no-GMS tests); "Google Play" image has Play Store (needed for TalkBack). Tablet/foldable AVD definitions exist in Android Studio.
Facts about when each platform rule starts must be confirmed in the Android docs before you cite them (Not verified otherwise).

| Risky feature (SDK area) | 23 | 26 | 29 | 31 | 33 | 34 | 35 | 36 | 37 | What to run / needs real device |
|---|---|---|---|---|---|---|---|---|---|---|
| Notification channel create/post (`PushProviders`, `CoreNotificationRenderer`) | E | E | E | E | E | E | E | E | E | Emulator all levels; channel importance edits stay user-owned. |
| `POST_NOTIFICATIONS` denied/granted, push primer (`PushPermissionHandler`) | - | - | - | - | E | E | E | E | E | Test target 32 vs 33+ host: `adb shell pm revoke <pkg> android.permission.POST_NOTIFICATIONS`. |
| `PendingIntent` flags, tap/trampoline (`LaunchPendingIntentFactory`, push-templates `PendingIntentFactory`) | E | E | E | E | E | E | E | E | E | Both branches (broadcast below S, activity at S+); D on Samsung/Xiaomi for OEM heads-up behaviour. |
| Input Box (mutable PendingIntent + RemoteInput) | E | E | E | E | E | E | E | E | E | Emulator; inline reply UI differs by OEM (D). |
| Exported components, manifest merge (host app targeting 31+) | - | - | - | E | E | E | E | E | E | Build a sample host with `targetSdk` 35+ and run `processDebugManifest`; install on API 31+. |
| `registerReceiver` flags (not used today) | - | - | - | - | - | E | E | E | E | Only if a diff adds it: run on API 34+ with host target 34+. |
| Foreground service / exact alarm / full-screen intent (not used today) | R | R | R | E | E | E | E | E | E | Only if a diff adds it. Needs manifest permission and type; D for OEM kill. |
| Background activity start / trampoline from receiver or service | - | - | E | E | E | E | E | E | E | Tap notification from killed app and from background; confirm the activity opens. |
| Package visibility, `<queries>` (`PackageUtils`, store/browser intents) | - | - | - | E | E | E | E | E | E | Host target 30+ with no `<queries>`; confirm "not found" is handled. |
| SQLite feature use (DB layer) | E | E | E | E | E | E | E | E | E | API 23 image has SQLite 3.8; API 29 has 3.22 (no UPSERT). [PS-09] |
| WorkManager 2.9.x vs 2.10.x (`CTWorkManager`) | E | E | E | E | E | E | E | E | E | Sample host pinned to `work-runtime` 2.9.1 and 2.10.x. [CP-01] |
| Media3 present (old and new) / absent (`VideoLibChecker`, inbox/in-app video) | E | E | E | E | E | E | E | E | E | Host with no media3, Media3 1.0.x, and latest. API 23 image for `AbstractMethodError`. [CP-02] |
| WebView missing/outdated (`CTInAppWebView`, HTML in-apps) | D | E | E | E | E | E | E | E | E | AOSP image without WebView (disable `com.google.android.webview` with `adb shell pm disable-user`), old WebView on API 23-26. Emoji on API 33 (JO-15). |
| Edge-to-edge, cutout, system bars (target 35+) | - | - | - | - | - | - | E | E | E | See Phase 13. Host target 35 and 36. |
| Predictive back (`InAppNotificationActivity`, PIP) | - | - | - | - | E | E | E | E | E | Dev option on 33/34; default at target 36. |
| Large screen >= 600dp, orientation rules, portrait-only in-apps | - | - | - | - | - | - | E | E | E | Tablet AVD, host target 36 and 37; confirm in-app orientation filter. |
| ProgressStyle / live updates (`ProgressStyle.kt`, `NativeProgressApi.kt`) | E | E | E | E | E | E | E | E | E | Fallback layout on 23-35; native + promoted on 36+ with `androidx.core` 1.17+ and `POST_PROMOTED_NOTIFICATIONS`. Chip hides while the app is foreground. |
| Timer template (`Chronometer` countdown API 24) | E | E | E | E | E | E | E | E | E | API 23 image for fallback. |
| Custom notification layouts / RemoteViews (decor, dark shade) | E | E | E | E | E | E | E | E | E | AOSP only on emulator; real OEM shades differ (D: Samsung, Xiaomi, Oppo, Vivo). |
| Doze/App Standby/OEM battery killer (FCM delivery, flush on background) | R | R | R | R | R | R | R | R | R | D only: Xiaomi, Oppo/Realme, Vivo, Samsung with app swiped away. `adb shell dumpsys deviceidle force-idle` simulates Doze on emulator (E, partial). |
| No Play Services (HMS-only, AOSP) | E | E | E | E | E | E | E | E | E | AOSP image; real Huawei with HMS (D). `clevertap-hms` path. |
| Multi-process host (`android:process`) | E | E | E | E | E | E | E | E | E | Sample host with a service in `:remote`; two processes init. |
| Work profile / secondary user | - | E | E | E | E | E | E | E | E | `adb shell pm create-user`, `am start-user`; or a managed-profile AVD. |
| Direct boot / locked user | - | E | E | E | E | E | E | E | E | `adb shell` reboot and test before unlock (needs a secure lock screen). |
| 16 KB page size (native libs in dependencies) | - | - | - | - | - | - | E | E | E | 16 KB emulator image (API 35+ "16 KB Page Size" variants). `adb shell getconf PAGE_SIZE` must print 16384. Push templates ship gif-drawable `.so`. |
| Low RAM / `isLowRamDevice` / memory pressure | D | E | E | E | E | E | E | E | E | Emulator with RAM 1 GB; `adb shell am send-trim-memory <pkg> RUNNING_CRITICAL`. |
| Foldable, multi-window, freeform, Chromebook | - | - | E | E | E | E | E | E | E | Resizable/foldable AVD; Chromebook is D (ARC). |
| Clock/timezone/locale change (caps, TTL, formatting) | E | E | E | E | E | E | E | E | E | `adb shell settings put global auto_time 0`, `adb shell cmd alarm set-timezone ...`, change date; per-app locale on 33+. |
| `static final` reflection (`@Variable`) | - | - | - | - | - | - | - | - | E | Host target 37 image. Documented in `docs/Variables.md`. |
| Per-app language | - | - | - | - | E | E | E | E | E | `adb shell cmd locale set-app-locales <pkg> --locales <tag>`. |

## How to read the matrix in a review
1. Pick the rows the PR touches. Ignore the rest.
2. For each row write: image/device used, host `targetSdk`, result. A blank is a Not verified entry, not a pass.
3. For rows marked D, name the real device class you want; the reviewer or QA owns running them.
4. Cells marked `-` mean the rule does not apply to that level. Do not write them as "passed".
