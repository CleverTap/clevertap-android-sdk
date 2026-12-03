# Phase 11 checklist: network behaviour and battery

Ids in `[...]` are from `sdk-review-0-regression-catalog` (`RC-`, `AN-`, `AD-`, `SC-`, `JD-`, `JR-`, `JO-` ...) or PR/ticket numbers.
Class names are real classes in `clevertap-core` (path root `clevertap-core/src/main/java/com/clevertap/android/sdk/`).
Facts below were read from the code at `release/core_9.0.0`. Re-read the PR head before you quote them.

## 0. Know the baseline (so you can tell new from old)
- Send path: `EventQueueManager.flushQueueSync` -> checks `NetworkMonitor.isNetworkOnline()` and `cleverTapMetaData.isOffline` -> handshake if needed -> `NetworkManager.flushDBQueue` -> `sendQueue` -> `CtApi` -> `UrlConnectionHttpClient.execute`.
- Batch: `NetworkManager.BATCH_SIZE = 50`. `flushDBQueue` loops `while (continueProcessing)` and stops on the first failed batch (`break`) or when `queueData.hasMore` is false. Events are deleted only after a successful send (`cleanupSentEvents`, `cleanupPushNotificationEvents`).
- Timeouts: `UrlConnectionHttpClient.CONNECT_TIMEOUT = READ_TIMEOUT = 10000` ms. `instanceFollowRedirects = false`. The connection is cast to `HttpsURLConnection`, so only https works.
- Delay between retries: `NetworkRepo.getMinDelayFrequency(currentDelay, networkRetryCount)`. First 10 failures: 1000 ms (`PUSH_DELAY_MS`). After that: if `accountRegion == null` still 1000 ms; else `currentDelay + random`, up to `MAX_DELAY_FREQUENCY` (10 min); at the cap it returns 1000 ms again.
- Retry trigger: only an exception in `sendQueue` calls `failureFlushListener.failureFlush` -> `EventQueueManager.scheduleQueueFlush` (a `mainLooperHandler.postDelayed` with `getDelayFrequency()`). A non-200 answer returns false and leaves events in the DB; they go out on the next flush trigger.
- `responseFailureCount > 5` in `needsHandshakeForDomain` clears the saved domain and forces a new handshake.
- `flushOnAppBackground` removes the pending delayed flush and flushes `REGULAR` and `PUSH_NOTIFICATION_VIEWED` at once.
- No gzip on event requests (`SendQueueRequestBody`, `CtApi`). Gzip exists only for notification bitmap downloads (`GzipBitmapInputStreamReader`, `Accept-Encoding: gzip, deflate`).
- Periodic work: Push Amp worker `CTPushAmpWorker` (`PushProviders.createOrResetWorker`, `PING_FREQUENCY_VALUE = 240` min, flex `DEFAULT_FLEX_INTERVAL`, `NetworkType.CONNECTED`, battery not low). One-time work `CTFlushPushImpressionsWork` (network connected + charging, unique name, `ExistingWorkPolicy.KEEP`). Geofence `BackgroundLocationWork` (`GoogleLocationAdapter`, unique periodic work, `ExistingPeriodicWorkPolicy.KEEP`).
- No `AlarmManager`, `WakeLock` use or foreground service in core code (geofence manifest declares `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`). Any new use is a change of baseline.

## 1. Retry and backoff
- A retry loop with no maximum count, no maximum time and no growing delay. Look for `while`, recursion, `postDelayed` that re-posts itself, `scheduleQueueFlush` called from a failure path. [baseline: 1 s for the first 10 failures; check the PR does not shorten it]
- A delay that grows and then falls back to the minimum at the cap (`getMinDelayFrequency` returns `PUSH_DELAY_MS` when `delayBy >= MAX_DELAY_FREQUENCY`). Pre-existing; report only if the PR touches it.
- Retry on a 4xx that cannot succeed (400, 401, 403, 404, 419, 402). `handleSendQueueResponseError` handles 419/402 by setting `isRelaxNetwork`; a new code path must not re-send the same body for these.
- Retry on every 5xx with no jitter: all devices wake together after an outage. Check for random jitter (`generateRandomDelay`).
- One failure counted in two counters (`networkRetryCount`, `responseFailureCount`) or a counter that is never reset on success (reset happens in `networkCall` and in `initHandshake`).
- "Session disabled" latches that fire on any non-200 (only 403 should disable). [JR-5 Inbox v2 `InboxFetchCall`: any non-200 returns `CallResult.Disabled`]
- Coroutine/Flow retry (`retry`, `repeat`, `while (isActive)`) inside `NetworkScope`/`EndpointCall` code. The scope is `Dispatchers.IO` with a `SupervisorJob`; check it is cancelled with the instance.

## 2. Timeouts and threads
- New `HttpURLConnection`/`URL.openConnection` without `connectTimeout` and `readTimeout`. `HttpUrlConnectionParams` defaults are 0 = infinite. [bitmap: `Constants.PN_IMAGE_CONNECTION_TIMEOUT_IN_MILLIS = 1000`, read 5000; in-app `RESOURCE_CONNECTION_TIMEOUT = 5000`, `RESOURCE_READ_TIMEOUT = 15000`]
- Whole-call time limit missing for work inside a receiver/service: notification bitmap uses `BitmapDownloadRequestHandlerWithTimeLimit` (5 s, large icon 2 s). New media types must use the same wrapper. [AN-06, #771, #678]
- Network call, `Future.get`, `Thread.sleep`, `runBlocking` on the main thread or on the per-account serial queue. [AN-01, AN-09, RC-16, 1137 #1]
- Work in `CTPushAmpWorker` (`pushnotification/amp/`), `CTFlushPushImpressionsWork` or the old `CTBackgroundJobService` (removed from current code) that touches UI or `getCoreState` on main. [AN-07, #327, #158]
- Work in FCM/HMS service `onNewToken`/`onMessageReceived` longer than the platform allows (about 10 s for a message). `PushProviders.onNewToken` must hand off to an executor. [AN-06]
- `TrafficStats.setThreadStatsTag` set and not cleared (see `UrlConnectionHttpClient`, `BitmapDownloader`): leaks the tag to the next job on that thread.
- Connection not closed: `Response` must be used with `.use {}`; `HttpURLConnection.disconnect()` in `finally`.

## 3. Event batching, flush timing, duplicates
- A new flush trigger (call to `flushQueueAsync`, `flushQueueSync`, `flush()`): count how many triggers fire for one user action. App background fires two flushes (`REGULAR`, `PUSH_NOTIFICATION_VIEWED`) on purpose. [AD-09, SDK-6343 PR 1136]
- Flush on every `onActivityResumed`/`onActivityPaused` or on every event: flush storm. Check that the delayed runnable (`commsRunnable`) is cancelled and re-posted, not stacked. `scheduleQueueFlush` does `removeCallbacks` first; a copy of the pattern must too.
- Two flush paths running at once for the same table: both read the same 50 rows, both send, both delete. Look for the lock (`ctLockManager.eventLock` in `DBManager`) around read and cleanup. Duplicate send when the response is lost after the server stored the data is a known at-least-once limit, not a bug.
- Batch limit: a change to `BATCH_SIZE`, to the query limit in `EventDAOImpl.fetchCombinedEvents`, or code that builds a request from more than 50 rows. Large requests fail on slow links and timeout after 10 s.
- Cleanup after send uses the ids that were sent, not "delete all". [PS-03]
- Events deleted when the send failed, or kept forever when it succeeded. [PS-01]
- Offline: `flushQueueSync` returns early when `!isNetworkOnline()` or `isOffline`. A change must still call `invokeCallbacksForNetworkError` and must not drop events. `isNetworkOnline()` returns true for `NetworkType.UNDETECTED`; confirm a new check keeps that rule (a new check that reads false when permission `ACCESS_NETWORK_STATE` is missing would stop all sends). [SC-05]
- Offline queue size: stale rows are removed after 5 days (`EventDAOImpl.DATA_EXPIRATION`) at DB load (`DBManager.loadDBAdapter`); the DB has a size guard `CtDatabase.belowMemThreshold`. A new queue table or a new list in memory must have a similar bound.
- Push Notification Viewed: `PUSH_NOTIFICATION_VIEWED` group has its own flush and its own `CTFlushPushImpressionsWork`. A change must not send the same impression from both paths. [AD-02, 1106 #4]
- Events sent from `queueEventWithDelay`/`mainLooperHandler.postDelayed` after the user switched account. [AD-06, SDK-6162]

## 4. Domain change, handshake, mute
- `abortDueToDomainChange` returns true when the answer carries a new domain header; the batch is not processed as success and `flushDBQueue` breaks. Check the next send happens (a trigger exists) and that it cannot repeat forever if the server alternates domains.
- `saveDomainChanges` writes `domain` and `spikyDomain`; a new write must keep both in sync and call `callbackManager.scDomainListener` once.
- Handshake call per request instead of when `needsHandshake` (`CtApiWrapper.needsHandshake`) is true. A handshake at every launch adds a request to every cold start.
- `responseFailureCount > 5` clearing the domain: a new failure counter that feeds this must not count non-network errors.
- Mute: `shouldMuteSdk` and `X-WZRK-MUTE-DURATION`. A new path that sends while muted, or never un-mutes (expiry stored as epoch ms).
- Redirects: `instanceFollowRedirects = false`. A new client that follows redirects can move data to another host or loop. Redirect to `http://` must not be followed.

## 5. Payload size, compression, metered network
- `af`/queue header size: `QueueHeaderBuilder` header is sent with every request. A new header field costs bytes on each request: count it and ask if it is needed on every call. [AD-03, 1117]
- ARP (`ArpRepo`) is sent back with each request. Values over 100 chars are rejected in the migration path; check a new writer has a size limit too.
- Request body gzip: none today. A PR that adds gzip must keep `Content-Length` correct and a server that accepts it (question to backend).
- Encrypted request (`NetworkEncryptionManager`, `EncryptedSendQueueRequestBody`) grows the body (Base64). Session key use must be thread safe. [RC-06, SDK-4341]
- Big values in events (profile, `$set` arrays, inbox) with no cap: check the validator limits stay in force (`ValidationResultStack`).
- Large download on mobile data: no `isActiveNetworkMetered`/`NetworkType.UNMETERED` check exists in core. `FileFetchApi` only checks `isNetworkOnline`. A new bulk download (video, many images) needs a cap, or a question to product about Wi-Fi only.
- Parallel downloads: `FilePreloadConfig.DEFAULT_PARALLEL_DOWNLOAD = 4` through `limitedParallelism`. A higher number or an unbounded `async` per URL is a data and CPU spike. [RC-03, SDK-5631]

## 6. Downloads: images, GIFs, files, video
- Size cap: the constrained variants of `BitmapDownloader` compare `contentLength > downloadSizeLimitInBytes` only. `contentLength` is -1 when the server sends chunked data, so the check passes. `DOWNLOAD_INAPP_BITMAP` and `DOWNLOAD_BYTES` have no cap at all. A new download without a cap, or a cap that trusts only `Content-Length`, is a finding. Streaming readers should stop after N bytes.
- `BitmapInputStreamDecoder(saveBytes = true)` keeps all bytes in memory: with no cap a big GIF/file can cause OOM. [LC-12, #665]
- Timeouts per section 2. Status check: only HTTP 200 is accepted (good); redirects are not followed, so a CDN that answers 301/302 fails. Check the PR does not hide that.
- Cache: a downloaded file is reused (`FileResourceProvider`, `CtCacheType`). A change must not download the same URL again at every show. Cleanup (`FileCleanupStrategyCoroutine`/`FileCleanupStrategyExecutors`) must remove files for ended campaigns. [JO-7, RC-03]
- Pre-download on app launch for all in-apps (`FilePreloaderCoroutine`): count files and bytes for a big account.
- Video: Media3 streams over its own HTTP stack (not `UrlConnectionHttpClient`). `InAppVideoPlayerHandle`, `InboxVideoPlayerHandle`: autoplay of several inbox rows at once, no pause on background, buffer size, no pause on metered network. [LC-07, CP-02, CP-06]
- Image library (Glide) for inbox: optional dependency; behaviour when missing. [CP-06]

## 7. Background work: WorkManager, JobScheduler, alarms, wake locks
- Periodic interval: WorkManager clamps below 15 min to 15 min. Flex must be valid for the interval. `PushProviders.createOrResetWorker` takes the interval from the server (`pf` push extra, `updatePingFrequencyIfNeeded`; `pingFreq!!.toInt()` throws on a non-numeric value: the use in `_createNotification` is inside a `try/catch Throwable`, the one in `processCustomPushNotification` runs inside an executor task; not checked whether that task swallows the exception). Check a new value path is validated (`<= 0` cancels the worker).
- Constraints: `NetworkType.CONNECTED` always; `setRequiresBatteryNotLow(true)` for Push Amp; `setRequiresCharging(true)` for the push-impression flush. Removing a constraint is a battery change. Adding `setRequiresCharging(true)` to something users expect soon is a delay change.
- Unique work names and policy: `enqueueUniquePeriodicWork(..., KEEP or UPDATE)`, `enqueueUniqueWork(..., KEEP)`. A new `enqueue` without a unique name stacks work at every app start.
- `PF_WORK_ID` prefs key and `stopWorker`: cancel path must exist when background sync is turned off (`config.isBackgroundSync`, `isAnalyticsOnly`).
- Use `CTWorkManagerAccessor.getInstance` (Java accessor), never Kotlin `WorkManager.getInstance`. Catch `Throwable`, not `Exception`. [CP-01, JO-3, SDK-6153, SDK-6279]
- Class names inside persisted jobs/work: renaming or removing `CTPushAmpWorker`, `CTFlushPushImpressionsWork`, `BackgroundLocationWork` (geofence) breaks work saved by an older SDK (`ClassNotFoundException`, see the removed `CTBackgroundJobService`). `PushProviders.stopJobScheduler` exists to clean old JobScheduler jobs; keep it. [JD-1, SDK-3699, SUC-124349]
- `AlarmManager`: `setExact*` needs `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` on Android 12+ (denied by default on 14+ for most apps); not allowed for an SDK without a clear reason. Prefer WorkManager. Alarms are dropped in Doze unless `setAndAllowWhileIdle`.
- `WakeLock`: needs `WAKE_LOCK`, must have a timeout `acquire(timeoutMs)` and a `release` in `finally`. A manifest permission added by the SDK reaches every host app: check manifest merge. [SC-05]
- Foreground service: Android 14 needs a `foregroundServiceType` and a matching permission. Not expected in core.
- `RECEIVE_BOOT_COMPLETED` receivers that re-schedule work: must be idempotent.
- Doze/App Standby: periodic work and jobs are deferred; `setExpedited` has a quota. Assume nothing runs on time. Code must not depend on a timer firing exactly (session timeout, flush delay).
- OEM: jobs may not run when the app was force-stopped. [JO-9, DV-01, SDK-5996]

## 8. Tokens (FCM/HMS/Xiaomi) and push handshake
- `PushProviders.onNewToken` -> `alreadyHaveToken` check avoids a second registration for the same token. A new path must keep it, or every launch sends the token again (extra request and extra event).
- Token refresh calls (`FirebaseMessaging.getToken`, `HmsInstanceId.getToken`) on main or in a loop. Check they run on a worker thread and have a time limit.
- Token sent at every `onActivityResumed`. [AD-03]
- Registration retry with no limit when the provider returns null. [RC-14, RC-13, 1115 CSV #2]

## 9. TLS, pinning, cleartext
- Pinning that silently falls back to normal HTTPS: `UrlConnectionHttpClient.createSslContext` returns null on failure and logs only when the debug level is above OFF. A change must keep the fallback visible. [SC-06, SDK-6256, 1116 #3, SDK-4008]
- The five root certificates in `PINNED_ROOT_CERTIFICATES` (four `AmazonRootCA*`, one `SFSRootCAG2`) live under `com/clevertap/android/sdk/certificates`. A new host or a new CA needs a new root; a missing resource is caught in `createSslContext`, which then returns null and falls back to normal HTTPS.
- `http://` literals in the SDK, `usesCleartextTraffic`, `networkSecurityConfig` changes, `HostnameVerifier { true }`, `TrustManager` that accepts all. [JD-13, SDK-3774]
- Domain from the server header used to build the URL: must be a host name only, not a full URL with scheme. Check `CtApi` URL builder.
- Custom domain/proxy settings from the app manifest or config: validated before use.

## 10. Logging and privacy of network data
- Logging full request bodies at `debug` level (`"Send queue contains ... items: $requestBody"` exists). A new log at a level shown by default must not include tokens, identity or GUIDs. [SC-04, SDK-5461]
- New fields in the header or events sent over the network: product/legal question (see phase 6).

## 11. Tests to ask for
- `NetworkManagerTest`: failure then success resets `networkRetryCount`; 4xx does not schedule a retry; domain header changes once.
- `EventQueueManagerTest`: `flushOnAppBackground` cancels the delayed runnable; two triggers send once.
- `NetworkRepoTest`: `getMinDelayFrequency` for 0, 9, 10, 11 failures, null region, cap.
- A fake `CtHttpClient` that returns 500, 429, 200 with a new domain header, and throws `SocketTimeoutException`.
- Download tests with `Content-Length: -1` and with a body larger than the cap.
- Worker tests with `TestListenableWorkerBuilder` for `CTPushAmpWorker`, `CTFlushPushImpressionsWork`.

## Added from web best practices (2026-12-02)
Each item: what to check, how, severity, source, SDK evidence. Evidence was read in the code at `release/core_9.0.0` (path root `clevertap-core/src/main/java/com/clevertap/android/sdk/`). Nothing here was run on a device or against a server. "Check whether" means not confirmed. Retry and jitter rules come from blogs and vendor guides, not a primary Android page: cite them as "common industry practice". Apply to NEW code; today's behaviour is PRE-EXISTING.

### HTTP status policy (one table, used by phases 6 and 12 too)
Use this table when a PR adds or changes a send path. Left column is what a good client does; right column is what `NetworkManager` does today.

| Answer | Good client | Today (read in code) |
|---|---|---|
| 200 | delete the sent rows, reset the retry counter | rows deleted (`cleanupSentEvents`); `Response.isSuccess()` is `code == 200` |
| 400, 413, 422 | permanent: split the batch or drop it, never resend it unchanged | no special case: returns false, rows stay, same rows fetched next flush |
| 401, 403 | stop, keep rows, mute or ask the app owner to fix the key | no special case (mute comes from the `X-WZRK-MUTE-DURATION` header, not the status) |
| 408, 429, 5xx | retry with backoff plus jitter; honour `Retry-After` | no timed retry on a status: the next flush trigger decides; no `Retry-After` read |
| exception (timeout, DNS) | retry with backoff plus jitter | `networkRetryCount++`, `failureFlush` -> `scheduleQueueFlush` with `getMinDelayFrequency` |
Only 419 and 402 are handled (`handleSendQueueResponseError`: sets `isRelaxNetwork`).

### Poison batch blocks the queue head
- What: for any non-200 answer, say whether the same batch is sent again unchanged. One permanent 4xx or a 413 on one bad event must not block every later event.
- How: read `NetworkManager.flushDBQueue`. It fetches the oldest rows first (`EventDAOImpl.fetchEvents` orders by `CREATED_AT ASC`, `BATCH_SIZE = 50`), `sendQueue` returns false on a non-200, the loop does `break`, rows are deleted only on success. So the same 50 rows are fetched again at the next trigger. Only `cleanupStaleEvents` (5 days) removes them. Also `abortDueToDomainChange` and `shouldMuteSdk` return false and keep rows (by design, but check the next send happens).
- Require for a NEW path: a drop, a split (smaller batch after 413) or a bounded attempt count. Ask for a test with a fake `CtHttpClient` that returns 400 for the first batch and 200 after.
- Severity: MAJOR for a new path with no exit. MEDIUM PRE-EXISTING for the current path (never above MEDIUM, never blocks). Server answers for malformed batches are not verified.
- Source: pattern from analytics SDK docs (Amplitude Kotlin SDK page, Segment, vendor): https://amplitude.com/docs/en/sdks/analytics/android/android-kotlin-sdk ; https://segment-docs.netlify.app/docs/connections/sources/catalog/libraries/mobile/android/ .

### Reset backoff only on 200
- What: a retry counter must reset on a successful answer, not on "a response arrived". Check each status class against the table above.
- How: read `NetworkManager.networkCall`. It sets `networkRetryCount = 0` before it looks at the status, so a 503 resets it. An HTTP error never reaches `failureFlush` (only an exception does), so there is no retry storm today, only delay. Do not call it a storm. A new retry path that reads `networkRetryCount` must not rely on that reset.
- Severity: MEDIUM for a new path. PRE-EXISTING MINOR for the current one.
- Source: https://prismatic.io/blog/how-do-i-implement-exponential-backoff-with-jitter/ ; https://betterstack.com/community/guides/monitoring/exponential-backoff/ (blogs).

### `Retry-After` and 429
- What: a new endpoint or retry path must read `Retry-After` for 429 and 503 (seconds or HTTP date), or say the backend uses the mute header instead.
- How: `grep -rn "Retry-After" clevertap-core/src/main` finds nothing today (checked). `network_scan.sh` flags it in added lines.
- Severity: MEDIUM for a new retry path with no rate-limit rule. QUESTION when the server never sends it (not verified).
- Source: blogs above; cap retries and total time.

### Jitter shape (PRE-EXISTING note)
- `NetworkRepo.getMinDelayFrequency` returns the minimum again when the delay reaches `MAX_DELAY_FREQUENCY` (10 min). That is not exponential backoff: a fleet in a long outage would retry together about every 10 minutes. Report only if the PR touches it. The random part is 1-10 s added to the previous delay (`generateRandomDelay`), and it applies only when `accountRegion != null`.
- Severity: MINOR PRE-EXISTING.

### New bulk download needs a cap and a metered check
- What: any new bulk or periodic download (video, many images, preloaded in-app assets) needs one of: a size cap, a `NetworkType.UNMETERED` constraint, an `isActiveNetworkMetered()` or Data Saver check (`getRestrictBackgroundStatus()`), or a written product decision.
- How: `grep -rn "isActiveNetworkMetered\|getRestrictBackgroundStatus\|UNMETERED" clevertap-core/src/main` finds nothing today (checked, also in `src/main` of the other modules). `FileFetchApi` checks only `isNetworkOnline`; `FilePreloaderCoroutine` uses up to 4 parallel downloads; Push Amp uses `NetworkType.CONNECTED`. Test with `adb shell cmd netpolicy set metered-network <SSID> true`.
- Severity: MEDIUM for a new download with none of these. QUESTION for existing preloads (PRE-EXISTING). Data Saver already blocks background data for the app; the SDK controls the foreground cost.
- Source: https://developer.android.com/training/basics/network-ops/data-saver ; https://developer.android.com/develop/background-work/background-tasks/optimize-battery .

### A new Worker must justify itself
- What: count scheduled jobs per SDK, not per feature. A new `Worker`, `JobService` or alarm must say why it cannot ride on an existing one.
- How: today three exist: `CTPushAmpWorker` (periodic, 240 min default), `CTFlushPushImpressionsWork` (one time, charging), geofence `BackgroundLocationWork` (optional module). `grep -rn "PeriodicWorkRequest\|OneTimeWorkRequest" clevertap-core/src/main`. Ask: tightest constraints (`UNMETERED` if it can wait, `RequiresCharging` for low priority), unique name and `ExistingWorkPolicy.KEEP`, a cancel path, and how a worker handles being stopped (`onStopped`, cooperative cancel).
- Severity: MEDIUM for a new periodic job with no justification (MAJOR in the main list when it is a wake lock, exact alarm or foreground service). Geofence being separate is by design.
- Source: https://developer.android.com/develop/background-work/background-tasks/optimize-battery (combine tasks, tightest constraints); define-work page: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work .

### `setExpedited` needs a quota policy
- What: expedited work is for time-sensitive work only. It needs `OutOfQuotaPolicy` and, for Android 11 and below, a `getForegroundInfo()` or the work fails.
- How: `grep -rn "setExpedited" clevertap-core/src/main` finds nothing today (checked in all main source). `network_scan.sh` flags it. If a PR adds it, read `getForegroundInfo` and the quota policy.
- Severity: MAJOR if added without `getForegroundInfo` (failure on old Android). MEDIUM if added without `OutOfQuotaPolicy` or without a time-sensitive reason.
- Source: define-work page above.

### Do not promise timed background runs (Doze, standby buckets)
- What: a feature that needs "runs every N minutes in the background" must be checked against Doze, the restricted and rare standby buckets (jobs about once a day, batched) and force-stop. Docs and code comments should say "best effort", not "guaranteed". Workers that run long must stay under the job time limit: repeated `STOP_REASON_TIMEOUT` can lead to restrictions (Android 14 per the optimize-battery page; Android 16 quota change is from a search snippet only, verify).
- How: read the PR docs and comments for "every", "guaranteed", "immediately". Ask for bounded runtime, not telemetry (cleanup and no-visible-change rules).
- Severity: MEDIUM for a feature promise that Doze or buckets break. MINOR/QUESTION for worker cancel handling.
- Source: https://developer.android.com/training/monitoring-device-state/doze-standby ; https://developer.android.com/topic/performance/appstandby ; https://developer.android.com/topic/performance/power/power-details (snippet only).

### FCM instead of polling
- What: a PR that adds periodic polling for something FCM could deliver must justify it. Doze docs prefer FCM; put enough data in the payload to avoid a second network call.
- How: look for a new periodic fetch next to `CTPushAmpWorker`.
- Severity: QUESTION.
- Source: doze-standby page above.

### Pinning rotation
- A change to `PINNED_ROOT_CERTIFICATES` or to a pinned host must come with the certificate expiry date and a rotation plan. `UrlConnectionHttpClient.createSslContext` returns null on failure and falls back to normal HTTPS (already in section 9). Severity MINOR/QUESTION.
- Source: https://devguide.owasp.org/03-requirements/06-mas (MASVS-NETWORK-2).

### Extra device commands
- Standby bucket: `adb shell am get-standby-bucket <package>`; force inactive: `adb shell am set-inactive <package> true` (undo with `false`).
- Metered network: `adb shell cmd netpolicy set metered-network <SSID> true`.
- Doze: `adb shell dumpsys deviceidle force-idle` then `unforce` (already above).
