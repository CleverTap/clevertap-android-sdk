# Phase 6 checklist: analytics, data, identity

## Event truthfulness
- Viewed/Rendered recorded only when actually shown. Walk every early return between decide and record: notification channel disabled/missing, OS dropped the notification, cap gate, null channel id. Narrowed in 1106: the channel check already skipped a non-existent channel; only the null-id edge remained.
- Second delivery path re-notifying already delivered items (`/content` merge calls `notifyDisplayUnitsLoaded(merged)` with the full list): host re-binds and raises Viewed again. Decide delta vs full-set contract; make counting idempotent. [1106 #4]
- Rotation/restore re-firing `didShow`. [1124 #7]
- Clicked recorded before the action succeeded, or lost on cold start (trampoline, process death). [SDK-6356]
- Event ordering: App Launched built before device state refresh carries old battery/charging/dark mode. [1117 #2, #3]
- Events queued while offline/flush on background (SDK-6343): none lost, none sent twice, bounded.
- Event names and property normalisation (case/space) before comparing or querying. [MC-2432]
- Nested Map/array properties turning into `toString()`. [RN]

## Header / af / device state
- Fields missing on the first request, stale in App Launched, or timing-dependent (HMS version reported only if a race is won). [1117, 1115]
- Mixed snapshot: several getters re-read shared state so one payload mixes old and new values: read one immutable snapshot. [1117 #7]
- Key collisions: manifest meta-data written after core keys can overwrite `Version`. [1115 #6]
- `debug=true` header only at level `== 3` (VERBOSE): confirm intent. [#1013]
- Wrong `tlc`/format values in the queue header. [SDK-3694]

## Counters, caps, windows
- One definition of "counts toward caps" used by gate, counter and trim (`efc/tlc/tdc/mdc/excludeGlobalFCaps`). [1097]
- Reset timing: first midnight vs rolling; match iOS where parity is claimed. [SDK-6157]
- Trim before gate wastes a slot; global cap vs per-campaign; `ndmp` missing = unlimited (code and doc must agree).
- Read-modify-write of counters across threads (see race phase) and persisted-before-work reset (`resetDailyStateIfNewDay`). [1106 #2, #3]
- TTL/stale handling: update of TTL for delayed in-apps, `inapp_stale` clearing counts but not the stored campaign, empty `inapp_notifs_cs` ignored. [SDK-5433, SDK-6376]

## Identity and user switch
- `onUserLogin`/`asyncProfileSwitchUser`: every per-user cache, queue, buffered in-app, in-flight job and arbitration window reset BEFORE the new identity is used; cancel's `finally` must not show the previous user's item. [SDK-6162, #552]
- Identity key handling (email/phone/identity), merge logic, `ConfigurableIdentityRepo` cached set vs config; `identityTypes` round-trip. [1138 #7, #177, #113]
- Device ID resolution order and its first job on the serial queue. [SDK-6254, #666]

## Persistence and caches
- Cache/store overwritten by an empty or partial response; stub-only (CG) responses clearing display-unit cache without callback; calls outside the try block aborting delivery of regular units. [1097 #2, #3]
- Good saved value overwritten by null on timeout/failure. [1117 #1]
- `get()` returning null for "no row", "too big", "cannot decrypt", "bad JSON" and the caller deleting the row. [1124 #4]
- Migration/encryption: flag updated on failure, OOM during migration. [SDK-3510, SDK-5161]
- Serialization round-trip: JSON constructor reads a field that `toJSONString()` does not write. [1138 #7]
- Numeric type drift: Int vs Long ids from the store, Double to Long for variables. [SDK-4246, SDK-3328]

## Privacy
- New fields (battery, charging, thermal, install-source package, RAM tier) sent ungated: question to product/legal (Play Data Safety). Banding values (battery in 10s) is the privacy-friendly pattern.

## Added from web best practices (2026-12-02)
Each line: what to check, how, severity, source, SDK evidence. Evidence was read in the code at `release/core_9.0.0` (path root `clevertap-core/src/main/java/com/clevertap/android/sdk/`). Nothing here was run on a device. Lines that say "check whether" are not confirmed.
Rule of thumb: these are generic industry rules. Apply them to NEW code in the PR. Today's behaviour is PRE-EXISTING unless the PR touches it.

### Consent and opt-out reach every send path
- What: every new network send, new queue table, new worker, new header field or new stored id must be checked against opt-out and mute. Do not assume `EventMediator` covers it.
- How: `grep -rn "isCurrentUserOptedOut\|shouldDropEvent" clevertap-core/src/main`. Today `isCurrentUserOptedOut` is read only in `CoreMetaData` and `EventMediator.shouldDropEvent`. That gate also skips `FETCH_EVENT` and `DEFINE_VARS_EVENT` on purpose. List every path in the diff that does NOT pass through `shouldDropEvent` (display units, push viewed, geofence, variables, ARP, in-app fetch).
- Severity: MAJOR for a new path that sends user data while opted out. MEDIUM for a header field only. QUESTION when the call is a handshake or a fetch (allowed while opted out by design: ask product, do not assert).
- Source: https://developers.google.com/tag-platform/security/guides/app-consent?platform=android (Firebase consent: default-deny by purpose, withdrawal stops collection); https://devguide.owasp.org/03-requirements/06-mas (MASVS-PRIVACY).
- Evidence: `events/EventMediator.java` `shouldDropEvent`, `CleverTapAPI.java` `setOptOut`.
- Also ask (QUESTION, not verified): when a new opt-out or consent switch is added, what happens to rows already in `events`, `profileEvents`, `notificationViewed` and to the stored `deviceId`? Check whether queued rows are still flushed after opt-out by reading `EventQueueManager.flushQueueSync`. Firebase resets app-instance data when consent is denied.

### Duplicate-safe events (at-least-once delivery)
- What: a new event type or batch path that can be sent twice (lost response, two flush triggers, user-switch flush) must be harmless when counted twice, or must carry a stable id.
- How: read `NetworkManager.flushDBQueue`: rows are deleted only after a 200 (`cleanupSentEvents`, delete by max id). Check whether the event JSON has any per-event unique id: in this checkout `EventQueueManager` adds `ep` (device clock seconds) and no uuid. So a double send is counted twice unless the server dedups. Name the event and say what a double count does (caps, billing counters, funnels).
- Severity: MEDIUM for count-sensitive events (Viewed, billing, caps). QUESTION when only the server knows ("server dedup not verified").
- Source: pattern from vendor SDK docs; queue facts at https://segment-docs.netlify.app/docs/connections/sources/catalog/libraries/mobile/android/ (vendor; Amplitude `insert_id` semantics not confirmed).
- Evidence: `network/NetworkManager.kt` `flushDBQueue`, `db/dao/EventDAOImpl.kt` `cleanupSentEvents`.

### Name the clock for every timestamp
- What: any new timestamp (event time, TTL, cap window, session, `f_ts`) must say which clock it uses and what happens if the device date is wrong, the time zone changes, or the clock jumps between save and send.
- How: grep the diff for `currentTimeMillis`, `getNow`, `System.currentTimeMillis`, `clock.`. Today: event `ep` is the device clock in seconds (`events/EventQueueManager.kt` lines about 271 and 360); `CREATED_AT` is `clock.currentTimeMillis()` (`EventDAOImpl.kt:39`); `cleanupStaleEvents` deletes rows with `CREATED_AT <= now - 5 days` (`EventDAOImpl.kt:174-181`) and runs when the DB adapter is built (`DBManager.kt:47-49`).
- Clock-jump case to test: set the device date forward by more than 5 days, restart the app. Rows older than 5 days by the new clock are deleted, so a queue saved while offline can vanish. A backward jump keeps rows too long. Also: any exception in that delete calls `deleteDatabase()` (see phase 12). Whether the server corrects `ep` is not verified.
- Severity: MEDIUM when a new timestamp drives deletion, caps or sessions. MINOR for display-only times. Cap windows on device local midnight are by design.
- Source: https://amplitude.com/blog/dont-trust-client-data (vendor); https://www.airship.com/blog/devices-and-timestamps-seriously-though-wtf/ (vendor); https://aws.amazon.com/blogs/mobile/clock-skew-fix/.

### New epoch fields must be `Long`
- What: no new `Int` epoch seconds (2038 overflow, and `getInt` on a stored `Long` throws).
- How: `grep -nE "getNow\(\)|: Int.*(Ts|Epoch|Time)" ` on added lines. Today `SessionManager.createSession` uses `getNow()` as `Int` and `NetworkRepo.getFirstRequestTs()` returns `Int`: PRE-EXISTING.
- Severity: MINOR for new code that copies the pattern. Not a finding for old fields.

### Session and user-switch identity rules
- What: a PR that touches `SessionManager`, `isFirstRequestInSession` (`frs`), `lsl`, `App Launched` or `onUserLogin` must state: when a session starts and ends, what is reset on end, and whether login starts a new session.
- How: read `SessionManager.checkTimeoutSession` (timeout is `Constants.SESSION_LENGTH_MINS = 20`, fixed) and `destroySession`. Check events queued before the timeout but sent after it carry the right session.
- Events queued for user A must leave with A's identity or be dropped. The header is built at send time: `QueueHeaderBuilder.buildHeader` reads `deviceInfo.deviceID` and `addIdentities` inside `NetworkManager.sendQueue`. So an event saved for A and sent after a switch carries B's header unless the queue is flushed first (`LoginController.asyncProfileSwitchUser` calls `flushQueueSync(..., true)` for `REGULAR` and `PUSH_NOTIFICATION_VIEWED` before it resets). Check whether the PR keeps that flush before the new identity is used. Check whether rows that fail to send in that flush (offline, non-200) stay in the DB and later go out with B's header: not verified. Same-id login should be a no-op. Anonymous history merges only into a never-identified profile (server rule, not verified).
- Severity: MAJOR for cross-user data. MEDIUM for a session reset gap. Do not suggest making the 20 minutes configurable inside a review.
- Source: https://www.braze.com/docs/developer_guide/analytics/setting_user_ids (vendor, `changeUser`); https://braze.com/docs/user_guide/data/user_data_collection/user_profile_lifecycle/anonymous_users (vendor).

### Advertising ID and App Set ID
- What: a change to device-id generation must keep: no id from a zeroed or limited GAID, no re-derivation of a stored id when GAID changes or resets, no use of GAID or App Set ID as a login, merge or only key.
- How: read `DeviceInfo.fetchGoogleAdID` and `generateDeviceID`. Confirmed in code: GAID is read by reflection (`getAdvertisingIdInfo`); on `isLimitAdTrackingEnabled` or an id containing `00000000` it returns without setting `googleAdID`, then `generateDeviceID` falls back to `generateGUID()` (random UUID). When GAID is set, the device id is `Constants.GUID_PREFIX_GOOGLE_AD_ID + adId`, then stored (`forceUpdateDeviceId`). So a GAID-based id is a persistent id tied to an ad id: question for product/legal (Play policy). The Play Services call is gated by `config.isUseGoogleAdId()` (`DeviceInfo.java` around line 937).
- Do not cache GAID or App Set ID in a new pref as if it were stable: Play services can reset them (GAID after 13 months without access, App Set ID on reset).
- Severity: MEDIUM for new use of GAID/App Set ID as a key or in a new field. QUESTION for existing `__g` ids.
- Source: https://support.google.com/googleplay/android-developer/answer/6048248; https://android-developers.googleblog.com/2021/07/announcing-policy-updates-to-bolster.html; https://developer.android.com/identity/app-set-id; https://developer.android.com/identity/user-data-ids.

### Purpose, granularity and Data safety line for each new field
- What: for each new field or id sent to the server, answer in one line: purpose, exact or banded, can the app owner switch it off, Data safety category. Exact values of rare signals (RAM, install source, thermal) help fingerprinting.
- How: diff `QueueHeaderBuilder.kt` and `attachMeta` in `EventQueueManager`. Banding example already in the checklist: battery in 10s.
- Severity: QUESTION (never a defect). The app owner answers the Data safety form for SDK features, even unused ones.
- Source: https://developer.android.com/guide/practices/sdk-best-practices; https://support.google.com/googleplay/android-developer/answer/13326895.

### Offline queue caps (cross-link)
- Events dropped by `CtDatabase.belowMemThreshold` return `DB_OUT_OF_MEMORY_ERROR` silently. Callers must not report them as sent or count them. 5-day expiry and the queue size rules are in phase 11 section 3 and phase 12 section 4.
- Source: Segment queue facts (vendor, link above).

### Port hazards that change what is sent (catalog KM-02, KM-03, KM-17)
- A non-null Kotlin parameter fed from a Java map or server JSON turns one null key into an exception that can drop the whole login or event (`IdentityRepo.hasIdentity(null)`, fix open in the migration review fixes). Check every ported method that receives map keys or values. MEDIUM to MAJOR by what is dropped.
- `isBlank()`/`isNullOrBlank()` is not Java `trim()` (Unicode whitespace vs chars up to U+0020), so an event name can be sent or dropped differently from 8.x (`pushEvent`, fix open in the migration review fixes).
- A fallback expiry or ttl in milliseconds next to seconds elsewhere (`CTInboxMessage(JSONObject)` without `wzrk_ttl`): name the unit and test both entry paths.
