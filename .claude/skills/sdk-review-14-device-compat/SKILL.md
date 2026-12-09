---
name: sdk-review-14-device-compat
description: Review a CleverTap Android SDK change for device and OS compatibility - Android 6 (minSdk 23) to 17 behaviour changes, notification permission, registerReceiver export flags, foreground-service and background-start limits, exact alarms, full-screen intent, channels, predictive back, ProgressStyle on 16, 16 KB page size, OEM battery killers (Xiaomi, Oppo, Vivo, Huawei/HMS), devices without Google Play, work profile and secondary user, multi-process apps, direct boot, low-RAM devices, foldables, WebView missing or old, Media3 present or absent, locale/timezone/clock change. Use whenever a PR adds a platform API call, a Build.VERSION check, a manifest entry, a receiver, a permission, a WebView or media use, or when the user asks "does this work on Android X / on Xiaomi / without Play Services". PendingIntent, exported components and permissions safety is phase 18. Also phase 14 of a full PR review.
---

# Phase 14 - Device and OS compatibility

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-14-device-compat <PR# | base..head>`.

The SDK runs inside every app on every phone from Android 6 (API 23) to Android 17 (API 37). The host app, the OEM and the user can change almost anything: process, permissions, battery rules, WebView, Play Services, locale, clock. This phase asks one question for each changed line: **where does this stop working?**

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`. For a PR number:
`gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` before starting, and `references/false-positives.md` before reporting.**
The matrix of API level x risky feature is in `references/compat-matrix.md`. Emulator recipes are in `scripts/emulator_matrix.md`.

## Method
1. **Run the scan.** `bash scripts/compat_scan.sh <base> [head]` from the repo root. It lists added lines with `Build.VERSION`, platform APIs, `@RequiresApi`, receivers, PendingIntent, foreground service, alarms, WebView, `getSystemService`, manifest entries, permissions. Hits are hypotheses.
2. **For every new platform call, answer five things.** Introduced in which API level? Behaviour changed in which later level (or per `targetSdk`)? Is it guarded by `Build.VERSION.SDK_INT` (or `@RequiresApi` plus a guarded call site)? What happens on the old level (crash, silent no-op, wrong result)? What happens when the host `targetSdk` is lower or higher than the SDK compileSdk?
3. **Separate OS from target.** Some limits depend on the device OS (`SDK_INT`), some on the host `targetSdkVersion` (Android 12 `PendingIntent` mutability, 14 `registerReceiver` export flag, 17 `static final` and large-screen orientation). `CTXtensions.kt` has a helper that checks both (`SDK_INT > apiLevel && targetSdkVersion > apiLevel`). A fix that only checks one is wrong for the other.
4. **List what is missing on the device.** Google Play services absent, Huawei HMS only, WebView missing/old, Media3 absent, WorkManager older, no Telephony (tablet, Wi-Fi only), no camera/sensors, no notification permission, battery optimizer kills the app, second process, work profile, locked user (direct boot). For each, find the guard (`try/catch Throwable`, `PackageManager.hasSystemFeature`, `Class.forName` check) and what the user sees without it.
5. **Check persisted state across OS and SDK upgrades.** Does the change read data written by an older SDK on an older OS (SharedPreferences keys, DB schema, JobScheduler job names, notification channel ids)? [JD-1, F-PERSISTED-SCHEDULE-ORPHAN]
6. **Fill the matrix.** For the changed feature, mark which `compat-matrix.md` rows apply, and for each say Verified on emulator (which image), Needs real device (which), or Reasoned from code only.
7. **Refute** with `references/false-positives.md`, then write the finding.

## Severity for this phase
- MAJOR: crash, `SecurityException`, `NoClassDefFoundError`, `NoSuchMethodError`, `AbstractMethodError` or `ForegroundServiceStartNotAllowedException`/`BackgroundServiceStartNotAllowedException` on a supported OS level, OEM or missing-library setup; a `RECEIVER_EXPORTED` flag that makes a receiver throw (safety review of exported components and PendingIntents: phase 18); feature that silently stops working on a whole OS level or OEM group with user-visible loss (no push shown, inbox video gone); install/merge failure for hosts (manifest merger error, `minSdk` raise).
- MEDIUM: behaviour differs by OS level with no guard or no note; permission-dependent call with no check; unguarded optional dependency; data not migrated; reliance on an OEM-specific behaviour; fix only on a newer API level while older ones still hit it; docs/changelog missing for a host requirement.
- MINOR: missing `@RequiresApi`/`@TargetApi` annotation, redundant `SDK_INT` check, lint suppress without comment, API level written as number instead of constant.
- Question: product choice about OEM workarounds (autostart prompts, battery whitelist dialogs) or dropping an OS level.

## Do not report
- Behaviour that is the same on the released tag (label `PRE-EXISTING`, never above MEDIUM).
- Things the SDK does not do (it has no foreground service, no exact alarm, no `registerReceiver`, no native `.so`; see checklist section 0). Check the diff really adds them first.
- Documented intended breaks (`docs/CTCORECHANGELOG.md`, and any migration notes the PR or the repo docs name).

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head, quote the real code, read the whole method and its callers.
2. **Name the condition.** Exact API level, targetSdk, OEM, library state or process that triggers it.
3. **Check the platform fact.** Use the Android docs behaviour-change pages for that level and the `@RequiresApi` / `Added in API level` in the SDK stubs. When you cannot confirm the fact offline, write it under Not verified. Never rely on memory for the exact API level of a change; write what you checked.
4. **Base check.** Same on the base or released tag means `PRE-EXISTING`.
5. **Existing comments.** "Already raised by".
6. **Refutation pass.** Guarded by `SDK_INT`? Inside `try/catch (Throwable)`? A `compileOnly` module the host must opt in to? A test at that level? Narrow or drop.
7. **Severity** follows user impact; unsure: take the lower and state what evidence would raise it.
8. **Be honest about limits** (next section).

## Not verified rules
- Emulator images are AOSP/Google builds. They cannot prove OEM behaviour (Xiaomi MIUI/HyperOS autostart, Oppo/Vivo/OnePlus battery rules, Samsung One UI notification handling, Huawei EMUI without GMS). Every OEM claim without a real device run goes under Not verified with the device to use.
- No Play Services behaviour is proven on a "Google Play" image. Use an AOSP image (no `com.google.android.gms`) to test the absent case; say which image.
- 16 KB page size, foldable posture, work profile, secondary user, multi-process, direct boot need their own setup; list any not run.
- Behaviour of a wrapper SDK (Flutter, RN, ...) is the `hybrid-sdk-impact` skill, not here.
- Never say "works on Android 17" from reading code. Say "no 17-specific API used in the diff" or "run on the API 37 image: <result>".
- Network, FCM and dashboard-sent campaigns cannot be exercised on an emulator without an account; say so.

## Output: findings file
Write `phase-14-device-compat.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Exactly this layout,
because the main skill merges it by machine. After the `Ref:` line add a `## Summary table`
(No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`.

```markdown
# Phase 14 - Device and OS compatibility
**Ref:** PR #<N> @ <sha> | **Scope checked:** <API levels and features reasoned, emulator images run, scan run>

### [P14-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words
- **Scenario:** device / OS level / OEM / host setting -> what happens -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes, or the emulator row to run; fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Matrix
| Feature | API 23 | 26 | 29 | 31 | 33 | 34 | 35 | 36 | 37 | OEM / no-GMS |
(Verified-emulator / Needs-device / Reasoned / N/A per cell, only for features this PR touches)

## Not verified
- <what needs a real OEM device, an image, a second process ... and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked, Matrix and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.
