---
name: sdk-review-11-network-battery
description: Review a CleverTap Android SDK change for network behaviour and battery cost: retries and backoff, timeouts, requests on the wrong thread, event batching and flush timing (flush on app background/foreground, scheduled flush), duplicate sends, domain change and handshake loops, offline queue growth, gzip and payload size, image/video/file downloads without a size cap or on a metered network, WorkManager/JobScheduler/AlarmManager/WakeLock use, periodic work intervals, FCM/HMS token refresh, Doze and App Standby, TLS pinning and cleartext. Use whenever a PR touches NetworkManager, CtApi, UrlConnectionHttpClient, EventQueueManager, NetworkRepo, bitmap downloads, push amp / Pull Notifications workers, geofence workers, preload, or the user asks about data usage, battery, retries, flush storms, offline mode, Doze, or as phase 11 of a full PR review.
---

# Phase 11 - Network behaviour and battery

> Numbers in this skill and its references (counts, sizes, versions) are a dated snapshot. If `facts.md` exists in the run folder (made by `sdk-pr-review/scripts/live_facts.sh`), use its live numbers instead. When they differ, trust `facts.md` and say so.

Part of the `sdk-pr-review` suite (the main skill runs all phases and merges them into one report). This phase also works alone:
`/sdk-review-11-network-battery <PR# | base..head>`.

An SDK lives inside someone else's app. A bad retry loop or a new wake-up costs the end user battery and data, and the app owner gets the blame. Judge every change by that.

## Inputs
`<PR number | branch | base..head>` and optional `--run-dir <dir>`.
For a PR number: `gh pr view <N> --json title,body,headRefName,baseRefName,headRefOid,files` and `gh pr view <N> --comments`, then
`git fetch origin <headRefName>` and read the diff with `git diff <base>...<head>`. Read-only: never post to the PR, never edit tracked files,
never leave local paths in the repo. If `git status` is dirty, do not checkout; read via `git show <sha>:path`.

**Read `references/checklist.md` (the deep checklist) before starting, and `references/false-positives.md` before reporting.**
Run `scripts/network_scan.sh <base> <head>` first. It lists added lines that match network, retry, timer and download patterns. Hits are hypotheses only.

## Method
1. **Map what changed.** List every place the diff can send bytes, wait, schedule or wake the device: HTTP calls, `flush*` calls, `postDelayed`, WorkManager/Job/Alarm, downloads, token callbacks, listeners that react to network or lifecycle.
2. **Trace the trigger chain** for each one. Write it as "who calls this, how often, on which thread". Count worst case: one user action, one app background, one hour offline, one day of use.
3. **Retry pass.** For each failure path ask: is it retried? How many times? After what delay? Does the delay grow? Which status codes retry? Does it stop? (`NetworkManager.sendQueue`, `NetworkRepo.getMinDelayFrequency`, `EventQueueManager.scheduleQueueFlush`, `failureFlush`).
4. **Thread pass.** Network on main, blocking calls on the per-account serial queue, work inside a receiver or `onNewToken` without a time limit.
5. **Batching and duplicate pass.** Batch size (`BATCH_SIZE = 50`), what is deleted after a send, what happens if the response is lost after the server got the data, two flush triggers racing (app background + scheduled flush).
6. **Domain and handshake pass.** `abortDueToDomainChange`, `saveDomainChanges`, `needsHandshakeForDomain`, mute header. Can two server answers make the client switch forever?
7. **Download pass.** Timeout, size cap, redirect, metered network, parallelism, cache reuse, cleanup (`HttpBitmapLoader`, `BitmapDownloader`, `FilePreloaderCoroutine`, in-app/inbox video with Media3).
8. **Background work pass.** Minimum intervals, constraints, unique work names, cancel path, Doze and App Standby, exact alarms, wake locks, foreground services, boot receivers.
9. **Security pass (network only).** TLS pinning that fails open, cleartext `http://`, redirects, certificates, `usesCleartextTraffic`.
10. **Status policy pass** (added from web best practices): for every send path in the diff fill the HTTP status table in `references/checklist.md` (200, 400/413/422, 401/403, 408/429/5xx, exception). Say whether one bad batch can block the queue head, whether the counter resets only on 200, whether `Retry-After` is read, and whether a new download or worker has a cap, a metered check and a justification.
11. Cross-check with the regression catalog ids in `references/checklist.md`. Reuse the id in the finding ("Same class as AN-07").

## Severity for this phase
- MAJOR: unbounded or no-backoff retry loop; retry storm on app background/foreground; network or blocking wait on the main thread; new periodic work, wake lock, exact alarm or foreground service with no justification; `setExpedited` with no `getForegroundInfo`; data loss in the offline queue (events deleted before the server confirmed, or queue grows without limit); security feature that silently fails open; download with no size cap and no timeout of large user-visible media; crash when a worker or job class is missing (`CTBackgroundJobService` style).
- MEDIUM: a new path where one permanent 4xx or 413 re-sends the same batch and blocks the queue head (MAJOR if nothing ever removes it); retry counter reset on any response; new bulk download with no cap and no metered/Data Saver check; new Worker with no justification; retry on a 4xx that can never succeed; missing or very long timeout; duplicate send in a realistic flow; extra request at every launch; periodic interval shorter than needed; large payload sent on mobile data with no cap; preload that ignores network type; domain/handshake path that can repeat.
- MINOR: logging of full bodies, naming, a constant that should be shared, missing `TrafficStats` tag, hygiene with no concrete cost.
- QUESTION (Status: QUESTION, heading label MINOR): product choices (new endpoint, new header field adds bytes to every request, Wi-Fi-only policy for video preload).

## Do not report
- Backoff behaviour that is the same on the last release (mark `PRE-EXISTING`; see `references/false-positives.md`).
- WorkManager minimum interval clamp (15 minutes) as a bug: it is the platform rule.
- Anything already answered in PR comments; check them first.

## Verification protocol (applies to every candidate)
1. **Read, do not infer.** Open the file on the PR head (`git show <sha>:path` or the checkout) around the cited lines and quote the real code.
   Read the whole function, and the callers (`grep -rn`), not just the hunk.
2. **Name the condition.** A finding needs the exact situation that triggers it (for example "server returns 500 for every request, app stays in foreground"). If you cannot state it, it is not a finding.
3. **Count the cost.** Say how many requests, bytes or wake-ups, per what. "Could be heavy" is not enough.
4. **Base check.** If the same code exists on the base or the last released tag, label it `PRE-EXISTING` (never above MEDIUM, never blocks).
5. **Existing comments.** If a reviewer or bot already raised it, say "Already raised by".
6. **Refutation pass.** Try to break your claim: is there a `FetchThrottle`, a unique work name with `ExistingWorkPolicy.KEEP`, a flag that stops the loop, an executor that is not main? Narrow or drop.
7. **Severity** follows user impact (above). Unsure between two labels: take the lower and say what evidence would raise it.
8. **Be honest about limits.** Real battery use, Doze timing, OEM behaviour, real server answers need a device or a server. Put them under Not verified. Never claim them.

## "Not verified" rules
Always list, with how to check each one:
- Behaviour that needs a device: Doze, App Standby buckets, OEM battery managers, real network switch (Wi-Fi to mobile).
- Server answers: what the backend returns for 4xx/5xx, domain header, mute header. The client code is read; the server is not.
- Battery numbers: say "not measured". Suggest `adb shell dumpsys batterystats`, `adb shell dumpsys jobscheduler`, `adb shell dumpsys alarm`, Network Profiler.
- Hybrid SDKs (Flutter, RN, Cordova, Unity) if the change is visible to them.
Each item is one short plain sentence plus the check.

## Output: findings file
Write `phase-11-network-battery.md` into the run folder (default `~/Desktop/pr-<N>/`; create it). Use exactly this layout, because the main skill merges it by machine. The file starts with a `## Summary table` (No. | Severity | Review | Example | Recommended solution, MAJOR first) built from your findings; see `references/finding-format.md`:

```markdown
# Phase 11 - Network behaviour and battery
**Ref:** PR #<N> @ <sha> | **Scope checked:** <passes done, files read>

### [P11-<k>] <MAJOR|MEDIUM|MINOR> | <repo/relative/path.kt:123> | <short title>
- **Status:** CONFIRMED | NARROWED | PRE-EXISTING | QUESTION
- **In simple words:** ONE plain-English sentence (max 30 words, no jargon) - used as the table cell
- **Code:** (quoted from the head commit, a few lines)
- **Why it is a problem:** plain words, with the cost (requests, bytes, wake-ups)
- **Scenario:** user/app action -> internal steps -> visible damage
- **Fix:** smallest correct change, code
- **Test:** sketch naming real classes (for example `NetworkManagerTest`, `EventQueueManagerTest`, a fake `CtHttpClient`); fails before the fix, passes after
- **Already raised by:** <reviewer/bot> (only if true)

## Not verified
- <what needs a device, a server, a hybrid app, the full suite ... and how to check it>

## Dropped / narrowed
- <claim> -> dropped because <reason> | narrowed from <x> to <y>
```
No findings still gets a file: "No findings", plus Scope checked and Not verified. After writing, print a 5-line summary in chat
(counts per label, top finding, what was not verified). Reply in the user's language, short.

## Quick device checks (use when you have a device)
- Jobs: `adb shell dumpsys jobscheduler | grep -A8 <package>`
- Work: WorkManager runs on JobScheduler, so use the jobscheduler dump above, or the Background Task Inspector in Android Studio.
- Alarms: `adb shell dumpsys alarm | grep -B2 -A6 <package>`
- Wake locks: `adb shell dumpsys power | grep -i <package>`
- Traffic: `adb shell dumpsys netstats --uid <uid>` or Network Profiler; filter by the SDK's `TrafficStats` tags 17 (requests) and the download tag.
- Doze: `adb shell dumpsys deviceidle force-idle` then `adb shell dumpsys deviceidle unforce`; App Standby: `adb shell am set-standby-bucket <package> rare`.
- Standby and metered: `adb shell am get-standby-bucket <package>`, `adb shell am set-inactive <package> true`, `adb shell cmd netpolicy set metered-network <SSID> true`.
- Offline: `adb shell svc wifi disable; adb shell svc data disable` (re-enable with `enable`), generate events, re-enable, count requests in the logs.
