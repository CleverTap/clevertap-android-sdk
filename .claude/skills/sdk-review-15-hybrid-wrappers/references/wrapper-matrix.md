# Wrapper matrix

IMPORTANT: this table is a map built from how these wrappers are normally structured. The wrapper repos are not in this repo and were not read for this skill. Treat every cell as "to confirm in the wrapper repo". Where a cell says `grep:`, run that search in the wrapper repo before writing a claim.

How wrappers talk to the native SDK:
| Wrapper | Layer that calls the SDK | How it binds | Where it pins the native version |
|---|---|---|---|
| Flutter (`clevertap_plugin`) | Android plugin class (Java/Kotlin) behind a `MethodChannel`/`EventChannel` | Normal Java/Kotlin calls against the AAR | plugin `android/build.gradle` dependency line |
| React Native (`clevertap-react-native`) | Native module class (Java) exposing `@ReactMethod`s with `Callback`/`Promise` | Normal Java calls | plugin `android/build.gradle` dependency line |
| Cordova (`clevertap-cordova`) | `CordovaPlugin` subclass (Java), actions dispatched by string name | Normal Java calls; JSON args from JS | `plugin.xml` / `build.gradle` framework entries |
| .NET MAUI / Xamarin | Android binding library generated from the AAR (Metadata.xml, `Transforms`) plus C# wrapper | Generated C# over JNI | binding `.csproj` AAR reference and NuGet deps |
| Unity (`clevertap-unity-sdk`) | Android plugin AAR/Java class called from C# via `AndroidJavaClass`/`AndroidJavaObject` | **Reflection by method name string** | Gradle template / External Dependency Manager file |

## What each wrapper typically calls (confirm with grep)
| Area | Native API used | Flutter | RN | Cordova | .NET binding | Unity |
|---|---|---|---|---|---|---|
| Init | `CleverTapAPI.getDefaultInstance(ctx)`, `instanceWithConfig(ctx, cfg)`, `CleverTapInstanceConfig.createInstance(...)`, `ActivityLifecycleCallback.register(app)`, `setApplication` | yes | yes | yes | yes | yes |
| Version/library registration | `setLibrary(name)`, `setCustomSdkVersion(name, int)` | yes | yes | yes | yes | yes |
| Push | `CleverTapAPI.setNotificationHandler(PushTemplateNotificationHandler)`, `createNotification`, `getNotificationInfo`, `pushNotificationClickedEvent`, `pushNotificationViewedEvent`, `CTPushNotificationListener`, `createNotificationChannel*`, `pushFcmRegistrationId`, `promptForPushPermission`, `isPushPermissionGranted` | yes | yes | yes | yes | yes |
| Events/profile | `pushEvent`, `pushChargedEvent`, `pushProfile`, `onUserLogin`, `getProperty`, `profileSetMultiValues*`, `incrementValue`, `decrementValue`, `getCleverTapID`, `getAllDisplayUnits` | yes | yes | yes | yes | yes |
| In-app | `InAppNotificationListener`, `InAppNotificationButtonListener`, `CTInAppNotification.getJsonDescription`, `resumeInApps`, `suspendInApps`, `discardInApps`, `fetchInApps`, `clearInAppResources`, `getInAppsCount`, `CTLocalInApp` (builder, alert/half-interstitial), `promptPushPrimer` | yes | yes | yes | yes | yes |
| Inbox | `initializeInbox`, `CTInboxListener`, `InboxMessageListener`, `showAppInbox(CTInboxStyleConfig)`, `getAllInboxMessages`, `markReadInboxMessage`, `deleteInboxMessage`, `pushInboxNotificationViewedEvent`, `getInboxMessageForId` | yes | yes | yes | yes | yes |
| Native Display | `DisplayUnitListener`, `getDisplayUnitForId`, `pushDisplayUnitViewedEvent...` | yes | yes | yes | yes | maybe |
| Variables/Product Config/Feature Flags | `defineVariables`, `defineFileVariable`, `syncVariables`, `fetchVariables`, `onVariablesChanged`, `onceVariablesChanged`, `CTProductConfigListener`, `CTFeatureFlagsListener`, `Var` getters | yes | yes | yes | yes | maybe |
| Location | `setLocation`, `getLocation`, `setLocationForGeofence` (geofence module) | yes | yes | yes | yes | maybe |
| Multi-instance | `CleverTapAPI.getInstances()`, `setInstances`, `instanceWithConfig` per account | few | few | few | few | few |
| Video (inbox/in-app) | Media3 on the host (previously ExoPlayer v2); `CTInboxStyleConfig` video options | host dependency | host dependency | host dependency | NuGet dependency | host dependency |
| Manifest / meta-data | `com.clevertap.sdk.version.*`, `CLEVERTAP_ACCOUNT_ID` etc. read by SDK from manifest; plugin may set via `plugin.xml`/placeholders | yes | yes | yes | yes | yes |

## What to re-test per change type
| Change in the SDK PR | Flutter | RN | Cordova | .NET binding | Unity |
|---|---|---|---|---|---|
| Public method removed/renamed/type changed | compile plugin Android, run sample | compile module, run sample | build plugin on `cordova-android`, run a JS call to it | regenerate binding, build (binding errors show at generation) | runtime `AndroidJavaObject.Call` by name: run the call path |
| New abstract method on listener interface | compile plugin (implements listeners) | compile module | compile plugin | binding generator: interface becomes abstract C# method | usually proxies via `AndroidJavaProxy`: runtime `AbstractMethodError` |
| Return type `HashMap`->`Map` etc. | compile | compile | compile | binding regenerates type, C# signature changes | `AndroidJavaObject.Call<T>` type mismatch |
| Callback thread changed | platform channel on main? | JS bridge thread | CordovaInterface thread | UI thread marshalling | must reach Unity main thread |
| Meta-data/version key change | check `af` header from `setCustomSdkVersion` | same | same | same | same |
| New permission or component | host manifest merge | host manifest merge | `plugin.xml` merge | binding manifest merge | `AndroidManifest` template merge |
| Consumer ProGuard change | release build with R8 | release build | release build | release with linker/R8 | release with minify |
| compileSdk/AGP/Kotlin/Java bump | `flutter build apk` on the wrapper's template toolchain | `./gradlew assembleRelease` on RN template | `cordova build android` | binding project build on its SDK/JDK | Unity Gradle build with its JDK |
| Dependency change (ExoPlayer -> Media3) | add Media3 to the app, play inbox video | same | same | add Media3 NuGet, same | add Media3 in Gradle template |
| Init-order / lookup side effect change | cold start, hot restart | cold start, JS reload | cold start | app start | player start |

## Minimum native versions each wrapper pins
Fill this from the wrapper repos at review time. Core rule: the SDK deprecation policy uses the **native version bundled by the wrapper**. A wrapper line pinned to an older native version is not affected by this PR until its next release; a wrapper that ranges (`+`, `[8.0,)`) is.
| Wrapper | Current wrapper version | Native Core pinned | Push templates | HMS | Geofence | Source file read | Date read |
|---|---|---|---|---|---|---|---|
| Flutter | _not read_ | _not read_ | _not read_ | _not read_ | _not read_ | | |
| React Native | _not read_ | | | | | | |
| Cordova | _not read_ | | | | | | |
| .NET (MAUI/Xamarin) | _not read_ | | | | | | |
| Unity | _not read_ | | | | | | |

## How to prove "no break" (procedure)
1. Get both AARs (see SKILL.md method step 1). For Maven Central the URL is `https://repo1.maven.org/maven2/com/clevertap/android/clevertap-android-sdk/<ver>/clevertap-android-sdk-<ver>.aar`; modules: `push-templates`, `clevertap-hms-sdk`, `clevertap-geofence-sdk` (these three ids exist on Maven Central under `com/clevertap/android/`; `clevertap-pushtemplates-sdk` does not).
2. Manual way, if you do not use the script:
   - `unzip -q old.aar -d old && unzip -q new.aar -d new` (the API is in `classes.jar`).
   - `mkdir oc nc && (cd oc && unzip -q ../old/classes.jar) && (cd nc && unzip -q ../new/classes.jar)`.
   - List classes: `find oc -name '*.class' | sort > old.txt` and the same for new; `diff old.txt new.txt`.
   - Dump API: `javap -protected -constants -cp oc <class names>` for every class, save, repeat for new, `diff -u`.
   - Keep only members of classes whose header starts with `public`/`protected`.
3. Script way: `bash scripts/public_api_diff.sh old.aar new.aar --out <dir>`. It extracts `classes.jar`, runs `javap -protected -constants` on every class under `com.clevertap.`, normalises one line per member, and prints classes removed/added and members changed/removed/added. With `--out` it also writes `manifest.diff` and `proguard.diff`.
4. Read the result with the checklist (A and B). Mark each item documented / internal / real break.
5. Write the sentence you can honestly say: "javap diff of <old> vs <new>: N removed, M changed; all documented or internal except ...; behaviour and wrapper builds not verified."

## Limits of the diff (say them in the report)
- javap shows no annotations (`@RestrictTo`, `@Nullable`, `@Deprecated`), no Kotlin `internal`, and no behaviour.
- Kotlin `internal` members compiled as public with a mangled name (`foo$clevertap_core_release`) are dropped by default (`--keep-internal` keeps them). Kotlin `internal` classes (such as `InboxVideoPlayerHandle`, `InAppStore`, `Media3Handle` for inbox) stay `public` in bytecode, so they appear in the diff; check the source for `internal`.
- Binary compatibility is checked, not source compatibility of Kotlin callers.
