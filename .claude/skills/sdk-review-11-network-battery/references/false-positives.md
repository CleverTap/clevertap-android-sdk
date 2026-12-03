# Phase 11 false positives and over-claims

Check these before reporting. Read the real file again; this list is a prompt to be careful, not an excuse to skip.
The shared list in `sdk-pr-review` also applies.

## Not a bug (do not report)
- "Periodic work runs only every 15 minutes": the WorkManager minimum. `PushProviders.createOrResetWorker` passes the server value; below 15 it is clamped by the platform.
- "Push Amp worker needs network and battery not low, so it may never run": that is the design (`NetworkType.CONNECTED`, `setRequiresBatteryNotLow(true)`).
- "Push impressions flush waits for charging": `CTFlushPushImpressionsWork` uses `setRequiresCharging(true)` on purpose. The foreground flush (`PUSH_NOTIFICATION_VIEWED` in `flushOnAppBackground`) sends them sooner while the app is used.
- "Two flushes on app background": `flushOnAppBackground` flushes `REGULAR` and `PUSH_NOTIFICATION_VIEWED`, two different tables and two different endpoints. Not a duplicate.
- "Events are sent again after a lost response": the queue is at-least-once by design. Rows are deleted only after a success answer. Only report if the PR changes the delete rule.
- "Failed send leaves events in the DB with no retry timer": a non-200 answer is picked up by the next trigger (next event, app background, launch). Only an exception schedules `failureFlush`. Report only when the PR adds a path that can never be triggered again.
- "`isNetworkOnline()` returns true when the type is unknown": by design (`UNDETECTED` counts as online) so sends are not blocked on devices that cannot report the state.
- "No retry-after handling for 429": the SDK has no such handling today. Missing feature, not a regression. Make it a QUESTION.
- "`instanceFollowRedirects = false` breaks CDNs": true for downloads that redirect, but it is the existing, intended rule for the API client.
- "`Thread.sleep`/`await` in a worker or test": check the thread. Inside `CTPushAmpWorker`, executors and tests it is fine.
- "`WorkManager` call may crash on old versions": the code uses `CTWorkManagerAccessor` (Java) and catches `Throwable`. Report only a new Kotlin `WorkManager.getInstance` call. [CP-01]
- "Handshake on every launch": `needsHandshake` checks saved domain and timestamp; a handshake runs only when it is true.

## Pre-existing (label PRE-EXISTING, never above MEDIUM)
- Backoff returns to 1 s after reaching `MAX_DELAY_FREQUENCY` in `NetworkRepo.getMinDelayFrequency`.
- First 10 failures retry after 1 s.
- Size cap that trusts `Content-Length` only (`BitmapDownloader`), and in-app/file downloads with no cap.
- No metered-network check for preloads.
- `pingFreq!!.toInt()` on a push extra in `PushProviders` (a non-numeric `pf` throws; one use is inside try/catch, the other inside an executor task).
- Debug log of the full request body at debug level.
- SSL pinning that falls back to normal HTTPS (the log was added to make it visible; keep that).

## Narrow before reporting
- "Retry storm": show the trigger. A delayed runnable that is removed before it is re-posted is not a storm.
- "Main-thread network": `scheduleQueueFlush` posts on the main looper, but the runnable only calls `flushQueueAsync`, which runs on an executor. Check the executor, not the handler.
- "No timeout": check `HttpUrlConnectionParams` use sites; the bitmap loaders set explicit values. Only a new connection built by hand can miss them.
- "Battery drain": say what wakes the device and how often. No count, no finding.
- Hybrid SDK behaviour (Flutter, RN) is not visible in the core diff: write it under Not verified.

## Process lessons
- A claim from a ticket or a teammate ("it retries forever") is a hypothesis; read the loop and its exit.
- Do not claim Doze or OEM results without a device run.
- Re-read the PR head after the author pushes.

## Phase 11 specifics (added 2026-12-02, checked in code at `release/core_9.0.0`)
- "No timed retry on HTTP errors": by design. Only an exception schedules `failureFlush`; a non-200 waits for the next trigger (next event, app background, launch). That means delay, not a retry storm. Do not call it a storm.
- "`networkRetryCount` resets on a 5xx": true (`NetworkManager.networkCall` resets it when any response arrives) and PRE-EXISTING. It matters only for a NEW path that depends on the counter.
- "A 400/413 batch is sent again forever": true in the read code (non-200 returns false, rows stay, oldest 50 fetched again) and PRE-EXISTING. Cleanup is the 5-day `cleanupStaleEvents`. Report as MEDIUM PRE-EXISTING only if the PR touches the path; MAJOR only for a new path. Server answers not verified.
- "`BATCH_SIZE = 50`": existing design. Report only a change to it.
- "No `Retry-After`, no `isActiveNetworkMetered`, no `setExpedited`, no gzip on events": none exist in core (grep checked). Missing features, not regressions: QUESTION unless the PR adds the matching new behaviour.
- "Three scheduled jobs from one SDK": push amp, push impressions flush and geofence are separate on purpose (geofence is an optional module). Report only a fourth.
- "Backoff falls back to 1 s at the cap": PRE-EXISTING, report only if touched. Say "fleet resyncs every about 10 minutes in a long outage", not "storm".
- "Doze will delay Push Amp": platform rule; the worker is best-effort. Report only a doc or code claim of exact timing.
- "Flush on app background is a duplicate of the scheduled flush": `flushOnAppBackground` removes the pending delayed runnable first (see section 3).
