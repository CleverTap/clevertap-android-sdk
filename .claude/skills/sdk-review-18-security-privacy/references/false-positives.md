# Phase 18 false positives and over-claims

Read the real code again. This list is a prompt to be careful, not permission to skip.

## Do not report (usually wrong)
- "Exported `CTFirebaseMessagingReceiver` is a vulnerability": it requires `com.google.android.c2dm.permission.SEND`, which only Google holds (`clevertap-core/src/main/AndroidManifest.xml`). Priority `-1` is for ordering, not security.
- "Exported `CTGeofenceBootReceiver` has no permission": it exists only for `BOOT_COMPLETED`, a protected system broadcast, and checks the action itself. Report only a new action or new use of extras.
- "`FLAG_MUTABLE` hijack" on the push-templates Input Box: `PendingIntentFactory.kt` uses it only when `PT_INPUT_FEEDBACK` is set (RemoteInput needs it), and the callers build `Intent(context, PTPushNotificationReceiver::class.java)` or `PushTemplateReceiver` (explicit). Report only a mutable case with no explicit component.
- "`Random()` is insecure" for `Random().nextInt()` request codes in `LaunchPendingIntentFactory`, `INotificationRenderer`, push-templates: request codes are not secrets.
- "Hard-coded salt/IV and MD5 KDF in `AESCrypt`": legacy, kept to decrypt old data and migrate (`CryptMigrator`). Report only a new encrypt call or a widened use. Old data stays readable by design.
- "Password from account id is weak": same legacy class. Account id is not a secret; that is why new data uses Keystore.
- "`allowFileAccess` is not set" in WebView: `CTInAppWebView.lockDownLocalAccess()` sets all three to false. Assets under `file:///android_asset` stay reachable by Android design.
- "JavaScript enabled in `CTInAppWebView` is a hole": needed for custom HTML in-apps and the single `CTWebInterface`. Report only new methods or new untrusted content.
- "`ACTION_VIEW` from payload url is intent redirection": opening a public deep link for the user is the feature; `Utils.setPackageNameFromResolveInfoList` pins the host package when it can. Report a nested `Intent` extra, `parseUri`, or a new path to a non-exported host component.
- "FileProvider `grantUriPermissions` is dangerous": provider is `exported="false"` with one narrow path, URIs go to SystemUI for notification images.
- "Missing `INTERNET` permission": core leaves it to the host on purpose.
- "Library should set backup rules": the host owns backup rules; the SDK can only document or detect.
- "Location permissions in the geofence manifest": product decision of an optional module. Judge only new ones.
- "`AD_ID` missing": core does not declare it; hosts decide (only `instantapp` does). A change here is a product question.
- "Cleartext http in `BitmapDownloadRequestHandler`": the string replace restores `http://` after slash cleanup; it does not downgrade https. Real risk is only a payload with an http image URL on target 28+, which fails soft.
- "Identifier X is PII" for the SDK's own account id and device id: they are the product. Check the gate and docs, not the existence.

## Narrowed (report only the narrowed form)
- `CTKeyGenerator.generateOrGetKey` returning null: report only the caller that then stores or sends plain text, not the null itself.
- Logging: `Logger.v` of an exception message may carry no PII. Report only when the logged value is a token, id or payload.
- Intent from payload: report the exact missing check (scheme, package, nested intent), not "intents are risky".
- Opt-out: report the specific new send path that skips `isCurrentUserOptedOut()` or the config flag.

## Process lessons
- Re-read the PR head after the author pushes.
- Check existing bot and human comments first.
- Same code on the released tag is PRE-EXISTING.
- A claim from a ticket or an AI suggestion about security is a hypothesis until you read the code and name the attacker.
- Never claim an exploit without a test app; write "reasoned from code" under Not verified.
