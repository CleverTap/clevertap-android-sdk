package com.clevertap.demo.apisurface

import android.content.Context
import android.util.Log
import android.webkit.WebView
import androidx.annotation.XmlRes
import com.clevertap.android.sdk.CTFeatureFlagsListener
import com.clevertap.android.sdk.CTWebInterface
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.PushPermissionResponseListener
import com.clevertap.android.sdk.SyncListener
import com.clevertap.android.sdk.UTMDetail
import com.clevertap.android.sdk.events.EventDetail
import com.clevertap.android.sdk.interfaces.OnInitCleverTapIDListener
import com.clevertap.android.sdk.leanplum.LeanplumCT
import com.clevertap.android.sdk.product_config.CTProductConfigListener
import com.clevertap.android.sdk.usereventlogs.UserEventLog
import org.json.JSONObject

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): UTM and event details, user event
 * logs, the web interface, the Leanplum bridge, profile/ID listeners, and the deprecated product config and feature
 * flags. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfaceAnalyticsKotlin {

    private const val TAG = "CoreSurfaceAnalyticsKt"

    fun utmAndEventDetails(cleverTap: CleverTapAPI) {
        with(cleverTap.getUTMDetails()) { Log.d(TAG, "utm $source/$medium/$campaign") }

        val manual =
            UTMDetail().apply {
                source = "newsletter"
                medium = "email"
                campaign = "spring_sale"
            }
        Log.d(TAG, "manual utm ${manual.source}")

        cleverTap.getDetails("Product Viewed")?.let { detail ->
            Log.d(TAG, "${detail.name} x${detail.count} first=${detail.firstTime} last=${detail.lastTime}")
        }
        val built = EventDetail(count = 3, firstTime = 1_700_000_000, lastTime = 1_700_003_600, name = "Product Viewed")
        Log.d(TAG, "built ${built.name}")
    }

    fun userEventLogs(cleverTap: CleverTapAPI) {
        cleverTap.getUserEventLog("Product Viewed")?.let { log ->
            Log.d(
                TAG,
                "${log.eventName} (${log.normalizedEventName}) x${log.countOfEvents} " +
                    "${log.firstTs}..${log.lastTs} on ${log.deviceID}",
            )
        }
        cleverTap.getUserEventLogHistory().forEach { (name, log) -> Log.d(TAG, "$name -> $log") }

        val built =
            UserEventLog(
                eventName = "Product Viewed",
                normalizedEventName = "productviewed",
                firstTs = 1_700_000_000_000,
                lastTs = 1_700_003_600_000,
                countOfEvents = 3,
                deviceID = "__g1234",
            )
        val (eventName, normalizedName, firstTs, lastTs, count, deviceId) = built
        val bumped = built.copy(countOfEvents = count + 1)
        val replaced = built.copy(eventName, normalizedName, firstTs, lastTs, count, deviceId)
        val description = bumped.toString()
        Log.d(TAG, "$description same=${replaced.equals(built)} hash=${bumped.hashCode()}")
    }

    fun webInterface(cleverTap: CleverTapAPI, webView: WebView) {
        val web = CTWebInterface(cleverTap)
        webView.addJavascriptInterface(web, "CleverTap")
        // The methods below are normally invoked from JavaScript; they are called here to prove they resolve.
        with(web) {
            Log.d(TAG, "web sdk version $sdkVersion")
            pushEvent("Web Event")
            pushEvent("Web Event", """{"source":"web"}""")
            pushChargedEvent("""{"Amount":300}""", """[{"Product":"Shoes"}]""")
            pushProfile("""{"Name":"Jane"}""")
            onUserLogin("""{"Identity":"jane-1"}""")
            addMultiValueForKey("Interests", "running")
            addMultiValuesForKey("Interests", """["cycling","yoga"]""")
            removeMultiValueForKey("Interests", "yoga")
            removeMultiValuesForKey("Interests", """["cycling"]""")
            setMultiValueForKey("Interests", """["hiking"]""")
            removeValueForKey("Interests")
            incrementValue("Points", 10.0)
            decrementValue("Points", 2.5)
            promptPushPermission(true)
            triggerInAppAction("""{"type":"close"}""", "Close", "button-1")
            dismissInAppNotification()
        }
    }

    fun leanplum(context: Context, cleverTap: CleverTapAPI) {
        val params = mapOf<String, Any?>("level" to 3)
        with(LeanplumCT) {
            initWithContext(context)
            initWithInstance(cleverTap)
            setLogLevel(CleverTapAPI.LogLevel.INFO)
            setUserId("jane-1")
            setUserAttributes(params)
            setUserAttributes("jane-1", params)
            setTrafficSourceInfo(mapOf("publisherName" to "partner"))
            advanceTo("Onboarding")
            advanceTo("Onboarding", "step 2")
            advanceTo("Onboarding", params)
            advanceTo("Onboarding", "step 2", params)
            track("Level Up")
            track("Level Up", 1.0)
            track("Level Up", "info")
            track("Level Up", params)
            track("Level Up", 1.0, "info")
            track("Level Up", 1.0, params)
            track("Level Up", 1.0, "info", params)
            trackPurchase(getPurchaseEventName(), 9.99, "USD", params)
            trackGooglePlayPurchase("sku.gold", 999_000L, "USD", "{purchase}", "signature")
            trackGooglePlayPurchase("sku.gold", 999_000L, "USD", "{purchase}", "signature", params)
            trackGooglePlayPurchase("Gold Purchase", "sku.gold", 999_000L, "USD", "{purchase}", "signature", params)
        }
    }

    fun profileListeners(cleverTap: CleverTapAPI) {
        cleverTap.setSyncListener(
            object : SyncListener {
                override fun profileDataUpdated(updates: JSONObject?) {
                    Log.d(TAG, "profile updated $updates")
                }

                override fun profileDidInitialize(cleverTapID: String?) {
                    Log.d(TAG, "profile initialized $cleverTapID")
                }
            },
        )
        val idListener = OnInitCleverTapIDListener { id -> Log.d(TAG, "CleverTap ID $id") }
        cleverTap.getCleverTapID(idListener)
        cleverTap.removeCleverTapIDListener(idListener)

        cleverTap.registerPushPermissionNotificationResponseListener(
            PushPermissionResponseListener { accepted -> Log.d(TAG, "push permission accepted=$accepted") },
        )
    }

    @Suppress("DEPRECATION")
    fun productConfig(cleverTap: CleverTapAPI, @XmlRes defaultsXml: Int) {
        cleverTap.setCTProductConfigListener(
            object : CTProductConfigListener {
                override fun onActivated() {
                    Log.d(TAG, "product config activated")
                }

                override fun onFetched() {
                    Log.d(TAG, "product config fetched")
                }

                override fun onInit() {
                    Log.d(TAG, "product config initialized")
                }
            },
        )
        val productConfig = cleverTap.productConfig() ?: return
        with(productConfig) {
            setDefaults(hashMapOf<String, Any>("welcome_text" to "Hello"))
            setDefaults(defaultsXml)
            setMinimumFetchIntervalInSeconds(3600)
            fetch()
            fetch(60)
            fetchAndActivate()
            fetchProductConfig()
            activate()
            val enabled = getBoolean("feature_enabled") ?: false
            val ratio = getDouble("ratio") ?: 0.0
            val limit = getLong("limit") ?: 0L
            Log.d(
                TAG,
                "$enabled $ratio $limit ${getString("welcome_text")} guid=${settings.guid} " +
                    "lastFetch=$lastFetchTimeStampInMillis initialized=$isInitialized",
            )
            reset()
        }
    }

    @Suppress("DEPRECATION")
    fun featureFlags(cleverTap: CleverTapAPI) {
        cleverTap.setCTFeatureFlagsListener(CTFeatureFlagsListener { Log.d(TAG, "feature flags updated") })
        val featureFlags = cleverTap.featureFlag() ?: return
        if (!featureFlags.isInitialized()) Log.d(TAG, "feature flags not initialized yet")
        featureFlags.fetchFeatureFlags()
        val darkMode = featureFlags.get("dark_mode", false) ?: false
        Log.d(TAG, "dark mode $darkMode")
    }
}
