# Phase 18 checklist: security and privacy

Groups follow OWASP MASVS 2.x: STORAGE, CRYPTO, NETWORK, PLATFORM, PRIVACY (https://mas.owasp.org/MASVS/). Evidence below was checked against the `develop` tree when this skill was written; re-check names if the code moved. Android behaviour per OS level: confirm in the Android docs before you cite it; if not confirmed, write "check whether ...".

Each line: what to check - how - severity - source - SDK evidence.

## A. Platform: intents, components, permissions (MASVS-PLATFORM)

1. **Payload-driven `startActivity` / intent redirection.** Any `Intent` built from push, in-app, inbox or display-unit data (url, deep link, action extras).
   - How: trace the string to the `Intent`. Needs: scheme allow-list or intent for a known scheme, `setPackage(hostPackage)` when resolvable, no `Intent.parseUri` on server strings, no nested `Intent` taken from extras and forwarded.
   - Severity: MAJOR for nested intent forward or `parseUri`; MEDIUM for a missing scheme check.
   - Source: https://developer.android.com/privacy-and-security/risks/intent-redirection ; Android 16 hardens nested-intent launches by default (check whether the host target matters): https://developer.android.com/about/versions/16/behavior-changes-all
   - SDK evidence: `InAppActionHandler.openUrl` builds `Intent(ACTION_VIEW, uri)` from a payload url, copies query params to extras, then calls `Utils.setPackageNameFromResolveInfoList` before `startActivity`. A public deep link opened for the user is the product feature. The question is whether a new path can reach a non-exported host component.
2. **Exported components.** Every new or changed `<activity>`, `<service>`, `<receiver>`, `<provider>`.
   - How: read the manifest diff. Write `android:exported` explicitly. An exported one needs a `permission` or a strict filter, and the code must check `intent.action` and ignore extras it does not need.
   - Severity: MAJOR exported with no check; MINOR missing explicit attribute.
   - Source: https://developer.android.com/about/versions/12/behavior-changes-12
   - SDK evidence: `CTFirebaseMessagingReceiver` is exported and guarded by `com.google.android.c2dm.permission.SEND`, filter priority `-1`. `CTPushNotificationReceiver`, `CTLiveUpdateDismissReceiver`, `CleverTapFileProvider`, `InAppNotificationActivity` and `CTInboxActivity` are `exported="false"` or have no filter. Geofence `CTGeofenceBootReceiver` is exported with no permission for `BOOT_COMPLETED` (protected system broadcast).
3. **Intent-filter additions.** A new `<intent-filter>` makes a component reachable by other apps.
   - How: for each filter ask what an attacker app can send. Check data, extras and action.
   - Severity: MAJOR if no validation; MEDIUM for a broad filter.
4. **PendingIntent mutability and explicit target.** Immutable by default. Mutable only with `RemoteInput`. A mutable one needs an `Intent` with an explicit component or package, otherwise it can be filled in by another app and on target 34+ it throws. Use `FLAG_ONE_SHOT` where replay is harmful.
   - How: read every `PendingIntent.get*`. Find where the inner `Intent` is created. A unit test should assert `intent.component != null` for the mutable case.
   - Severity: MAJOR mutable or implicit; MINOR/QUESTION for `FLAG_ONE_SHOT` (for example a rating submit).
   - Source: https://developer.android.com/privacy-and-security/risks/pending-intent ; https://developer.android.com/about/versions/14/behavior-changes-14
   - SDK evidence: `PendingIntentFactory.kt` (push-templates) uses `FLAG_MUTABLE` only when `PT_INPUT_FEEDBACK` is present; callers build `Intent(context, PTPushNotificationReceiver::class.java)` or `PushTemplateReceiver` (explicit). Other PendingIntents use `FLAG_IMMUTABLE`. Request codes use `Random().nextInt()` (uniqueness, not security). On API 31+ the launch intent is an Activity PendingIntent (`LaunchPendingIntentFactory.getActivityIntent`).
5. **Implicit intents on Android 14.** A new `Intent(String action)` aimed at SDK or host-internal components must set a component or package.
   - Severity: MAJOR if it can throw on target 34+. `ACTION_VIEW` to a public scheme stays implicit on purpose.
6. **`registerReceiver` flags.** `RECEIVER_EXPORTED` or `RECEIVER_NOT_EXPORTED` (target 34+). SDK evidence: no `registerReceiver` in main code today; a diff that adds one is a big change.
7. **Permissions.** Each new `<uses-permission>` lands in every host and in the host's Play forms.
   - How: manifest diff; ask who needs it and whether it can be optional (host adds it) as `POST_PROMOTED_NOTIFICATIONS` is left out on purpose in the push-templates manifest.
   - Severity: MEDIUM no gate or changelog; Question for product.
   - SDK evidence: core declares only `POST_NOTIFICATIONS`. Geofence adds location, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`. No `INTERNET` in core (host adds).
8. **FileProvider paths.** Name one dedicated sub-folder only. No `root-path`, no whole `files-path`, no `external-path`. Keep `grantUriPermissions` only if URIs go to SystemUI.
   - Severity: MEDIUM wider path.
   - SDK evidence: `clevertap_notification_file_paths.xml` has one entry: `files-path name="notification_images" path="../app_CleverTap.Push"` (reaches a `getDir()` folder). Provider is `exported="false"`, `grantUriPermissions="true"`.
9. **Dynamic code loading.** Loaded DEX or `.so` files must be read-only (Android 14 target for DEX/JAR, Android 17 target for native libraries loaded with `System.load()`). Not used today. MAJOR if added without that.
10. **Local network.** A PR that opens sockets to private IP ranges (debug server, mDNS) needs the Android 17 local-network permission and a no-permission path (check whether it applies to the host target). Not used today.

## B. WebView and custom HTML in-apps (MASVS-PLATFORM)
1. Settings must stay locked: file access off, content access off, file-URL access off. A new `setJavaScriptEnabled(true)` or `addJavascriptInterface` is a new attack surface for server HTML. MAJOR if it opens untrusted content to file access or a wider JS interface.
   - SDK evidence: `CTInAppWebView.lockDownLocalAccess()` sets `allowContentAccess=false`, `allowFileAccess=false`, `allowFileAccessFromFileURLs=false`, `javaScriptCanOpenWindowsAutomatically=false`. `setJavaScriptInterface(CTWebInterface)` enables JS and registers one interface (`docs/InAppNotificationsJavascriptInterface.md`).
2. Every method on a JS interface class is callable by the page. Each new `@JavascriptInterface` method needs input validation and must not return identity, tokens or file paths. Check whether a new method can start an Activity with page-given data.
3. `loadUrl("javascript:...")` with string concatenation: escape or use a bound call. MEDIUM.
4. Mixed content and cleartext in the HTML: do not relax.

## C. Crypto and keys (MASVS-CRYPTO)
1. **Legacy `AESCrypt` is decrypt-only.** It exists so old data can be migrated. No new call site may encrypt with it. Reject: constant salt/IV, MD5 or SHA-1 as KDF, under 10,000 PBKDF2 iterations, a password derived from a non-secret (account id, package name).
   - Severity: MAJOR if a new write uses it; PRE-EXISTING otherwise.
   - SDK evidence: `AESCrypt.performCryptOperation` uses `PBEWithMD5And128BitAES-CBC-OpenSSL`, 1000 iterations, `Constants.CRYPTION_SALT` and `Constants.CRYPTION_IV` constants, `AES/CBC/PKCS5Padding`, password `APP_ID_KEY_PREFIX + accountID + APP_ID_KEY_SUFFIX`. `CryptMigrator` moves data to AES-GCM.
2. **New encryption = AES-GCM + Keystore.** Random IV per message, no IV reuse, no padding, key not exportable.
   - SDK evidence: `AESGCMCrypt` + `CTKeyGenerator` (`AndroidKeyStore`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`).
3. **One Keystore alias.** A key per account, user or message is MAJOR on Android 17 (per-app key limit: 50,000 keys for apps targeting 37, 200,000 for others; creation then fails with `KeyStoreException`). Catch `KeyStoreException` and read the error code.
   - SDK evidence: one alias `ENCRYPTION_KEY`.
4. **A null key must never mean plain text.** `generateOrGetKey` returns null on any `Exception` and logs at verbose. Check what each caller does with null: fail closed (do not store or send) or clearly log. Check whether a new caller falls back to storing the plain value.
   - Severity: MAJOR if plain text is stored or sent; MEDIUM if only silent.
5. **Hashes and random.** MD5 or SHA-1 for security, `java.util.Random` for tokens, keys or ids that must be unguessable: MEDIUM. For a non-secret purpose (cache key, request code) it is fine and not a finding.
   - SDK evidence: `SecureRandom` in `NetworkRepo`; `Random().nextInt()` only for PendingIntent request codes.
6. **Hard-coded secrets, keys, IVs, salts, tokens** in code or resources: MAJOR for a real secret, PRE-EXISTING for the legacy constants.
7. **Key rotation or algorithm change.** Needs a migration test and a way back for old data (`CryptMigrator`).

## D. Data at rest and backup (MASVS-STORAGE)
1. Sensitive values (identity, tokens, profile data) in SharedPreferences, DB or files: encrypted when the encryption level says so; never world-readable; no external storage.
2. New persisted state with identity meaning (device id, token, user id, cursor): decide about backup. Auto-backup can restore it on a different device and merge two users. The SDK cannot set the host's backup rules (no `allowBackup`, `dataExtractionRules` or `fullBackupContent` in any library manifest), so document it or re-validate at start. MEDIUM, QUESTION.
3. Files in the SDK cache dir: no secrets in file names; clean up.
4. `MODE_WORLD_READABLE` or `WRITEABLE`: MAJOR.

## E. Network and TLS (MASVS-NETWORK)
1. A library manifest must not set `usesCleartextTraffic` or `networkSecurityConfig` (merge conflict or it weakens the host). SDK evidence: none set.
2. New `http://` URL, or code that accepts `http` from a payload: MAJOR if it sends identity or user data; image URLs from a payload are known and fail soft on target 28+. `BitmapDownloadRequestHandler` rewrites `http:/` to `http://` while normalising slashes (it does not upgrade to https).
3. `TrustManager`, `HostnameVerifier`, `SSLSocketFactory` overrides or `setHostnameVerifier`: MAJOR if it disables checks. Pinning code needs a test where pinning fails and the request fails closed (not plain HTTPS with a log line). Check whether Android 17 Certificate Transparency changes it for target 37.
4. Request bodies and headers: no secrets in URLs or query strings. Account token and id go in headers/body as the API expects; do not log them.
5. A new endpoint or domain: Question for the owner (host firewall and network security config users).

## F. Privacy and consent (MASVS-PRIVACY)
1. **New identifier, new permission, new payload field, new device/app/location/telephony read** must have: (a) a gate (opt-in, or the existing consent/opt-out switch), (b) a changelog and docs line so hosts can update their Data safety form, (c) absence when the host did not enable the feature. MEDIUM; MAJOR if collected before consent.
   - Source: https://developer.android.com/guide/practices/sdk-best-practices
   - SDK evidence: GAID is read through `AdvertisingIdClient` (reflection-style, behind `useGoogleAdId`); core does not declare `com.google.android.gms.permission.AD_ID` (only `instantapp` does), so on target 33+ the id is zeros unless the host declares it. Telephony getters sit behind permission checks. Network info has `DeviceInfo.enableDeviceNetworkInfoReporting`.
2. **Opt-out reaches every new send path and every stored id.** `isCurrentUserOptedOut()` (`CoreMetaData`) is checked in `EventMediator`. A new event, queue path, header field, push-impression path or background flush must check it too. MAJOR if data leaves after opt-out.
3. **Offline and analytics-only modes** (`isAnalyticsOnly`, `isPersonalizationEnabled`, `isDisableAppLaunchedEvent` in `CleverTapInstanceConfig`): a new feature must respect them.
4. **Identifier hygiene.** Do not add `Build.SERIAL`, IMEI, MAC or other hard identifiers. ANDROID_ID and GAID need the existing id policy.
5. **Data minimisation.** A new field must be needed by a named feature. Ask why.
6. **Location and geofence.** New location use needs the host's permission flow; background location is a separate Play review item.

## G. Logging (MASVS-STORAGE/PRIVACY)
- No `printStackTrace`. No token, account id, device id, email, phone, push token, or full payload in logs at any level that ships. Check `Logger.v/d/i` too: debug level is a host setting. MEDIUM. [SDK-5461]

## H. Secrets, build and supply chain
1. No keys, tokens, keystores or `local.properties` content in the diff or in `build.gradle`; CI secrets only through the CI store. MAJOR.
2. New or bumped dependency: check licence, known CVE (dependency-check tool or the Maven advisory page), maintainer, size, and whether it is `implementation` (ships to every host). MEDIUM for a CVE or an unclear licence. Phase 8 owns size.
3. Downloaded scripts or artifacts in CI tooling without a checksum: MINOR.
4. Repo files with local paths or personal data: MINOR, ask to remove.

## I. Lint and tooling
Run Android Lint on the changed modules and list new warnings with these ids: `ExportedReceiver`, `ExportedService`, `UnspecifiedImmutableFlag`, `UnsafeIntentLaunch`, `SetJavaScriptEnabled`, `AddJavascriptInterface`, `TrustAllX509TrustManager`, `BadHostnameVerifier`, `GetInstance`, `HardcodedDebugMode`. Lint may be baselined: say so. MINOR.
