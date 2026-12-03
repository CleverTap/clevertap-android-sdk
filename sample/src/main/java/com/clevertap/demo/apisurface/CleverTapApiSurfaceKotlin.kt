package com.clevertap.demo.apisurface

import android.app.Activity
import android.content.Context
import android.location.Location
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.clevertap.android.sdk.CTFeatureFlagsListener
import com.clevertap.android.sdk.CTInboxListener
import com.clevertap.android.sdk.CTInboxStyleConfig
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.InAppNotificationListener
import com.clevertap.android.sdk.PushPermissionResponseListener
import com.clevertap.android.sdk.SyncListener
import com.clevertap.android.sdk.displayunits.DisplayUnitCache
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit
import com.clevertap.android.sdk.inapp.CTInAppNotification
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplate
import com.clevertap.android.sdk.inapp.customtemplates.CustomTemplateContext
import com.clevertap.android.sdk.inapp.customtemplates.FunctionPresenter
import com.clevertap.android.sdk.inapp.customtemplates.TemplatePresenter
import com.clevertap.android.sdk.interfaces.NotificationHandler
import com.clevertap.android.sdk.interfaces.OnInitCleverTapIDListener
import com.clevertap.android.sdk.product_config.CTProductConfigListener
import com.clevertap.android.sdk.pushnotification.CTPushNotificationListener
import com.clevertap.android.sdk.pushnotification.INotificationRenderer
import com.clevertap.android.sdk.pushnotification.PushConstants
import com.clevertap.android.sdk.pushnotification.PushNotificationHandler
import com.clevertap.android.sdk.pushnotification.PushType
import com.clevertap.android.sdk.pushnotification.amp.CTPushAmpListener
import com.clevertap.android.sdk.variables.Var
import com.clevertap.android.sdk.variables.annotations.Variable
import com.clevertap.android.sdk.variables.callbacks.VariablesChangedCallback
import java.util.Date
import org.json.JSONObject

/**
 * Compile-only coverage of the public [CleverTapAPI] API (SDK-6444), written the way an idiomatic Kotlin client app
 * would use it. Not called by the app.
 */
@Suppress("unused", "MagicNumber")
object CleverTapApiSurfaceKotlin {

    private const val TAG = "ApiSurfaceKotlin"

    /** The FCM push type. */
    private val FCM: PushType = PushConstants.FCM

    /** Holder for annotation-based variables. */
    object AppVariables {
        @JvmField @Variable var darkMode: Boolean = false

        @JvmField
        @Variable(name = "checkout_banner", group = "checkout")
        var checkoutBanner: String = "Free shipping over $50"
    }

    // ------------------------------------------------------------------------------------------ instances

    fun instances(context: Context, config: CleverTapInstanceConfig) {
        val defaultInstance = CleverTapAPI.getDefaultInstance(context) ?: return
        Log.d(TAG, "Default account: ${defaultInstance.accountId}")
        CleverTapAPI.getDefaultInstance(context = context, cleverTapID = "custom-user-42")
        CleverTapAPI.instanceWithConfig(context = context, config = config)
        CleverTapAPI.instanceWithConfig(context = context, config = config, cleverTapID = "custom-user-42")
        CleverTapAPI.getGlobalInstance(context, config.accountId)?.let { Log.d(TAG, "Global: ${it.accountId}") }
        // A copy of the registered instances, keyed by account ID.
        val instances = CleverTapAPI.getInstances()
        Log.d(TAG, "Instances: ${instances.keys}")
        // Kept for 8.x compatibility; apps should not need it.
        CleverTapAPI.setInstances(instances)

        CleverTapAPI.changeCredentials(accountID = "TEST-ACC-ID", token = "TEST-TOKEN")
        CleverTapAPI.changeCredentials(accountID = "TEST-ACC-ID", token = "TEST-TOKEN", region = "eu1")
        CleverTapAPI.changeCredentials(
            accountID = "TEST-ACC-ID",
            token = "TEST-TOKEN",
            proxyDomain = "proxy.example.com",
            spikyProxyDomain = "spiky.example.com",
        )
        CleverTapAPI.changeCredentials(
            accountID = "TEST-ACC-ID",
            token = "TEST-TOKEN",
            proxyDomain = "proxy.example.com",
            spikyProxyDomain = "spiky.example.com",
            customHandshakeDomain = "handshake.example.com",
        )

        CleverTapAPI.setDebugLevel(3)
        CleverTapAPI.setDebugLevel(CleverTapAPI.LogLevel.VERBOSE)
        Log.d(TAG, "Debug level ${CleverTapAPI.getDebugLevel()}")
    }

    fun logLevels() {
        CleverTapAPI.LogLevel.entries.forEach { Log.d(TAG, "${it.name} = ${it.intValue()}") }
        val parsed = CleverTapAPI.LogLevel.valueOf("DEBUG")
        val legacy = CleverTapAPI.LogLevel.values()
        val quiet =
            when (parsed) {
                CleverTapAPI.LogLevel.OFF,
                CleverTapAPI.LogLevel.INFO -> true
                CleverTapAPI.LogLevel.DEBUG,
                CleverTapAPI.LogLevel.VERBOSE -> false
            }
        Log.d(TAG, "$parsed quiet=$quiet of ${legacy.size}")
    }

    fun lifecycle(activity: Activity) {
        CleverTapAPI.onActivityResumed(activity)
        CleverTapAPI.onActivityResumed(activity = activity, cleverTapID = "custom-user-42")
        CleverTapAPI.onActivityPaused()
        CleverTapAPI.setAppForeground(true)
        if (CleverTapAPI.isAppForeground()) {
            Log.d(TAG, "App in foreground")
        }
    }

    // ------------------------------------------------------------------------------------------ events

    fun events(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            pushEvent("App Opened")
            pushEvent(eventName = "Product Viewed", eventActions = mapOf("Product" to "Casio Watch", "Price" to 59.99))
            pushChargedEvent(
                chargeDetails = hashMapOf("Amount" to 300, "Payment Mode" to "Credit card", "Charged ID" to 24052013),
                items =
                    arrayListOf(
                        hashMapOf(
                            "Product category" to "books",
                            "Book name" to "The Millionaire next door",
                            "Quantity" to 1,
                        ),
                    ),
            )
            pushError(errorMessage = "Payment gateway timeout", errorCode = 504)
            recordScreen("Checkout")
            pushDeepLink("myapp://product/42?utm_source=newsletter".toUri())
            pushInstallReferrer("utm_source=google&utm_medium=cpc&utm_campaign=spring")
            pushInstallReferrer(source = "google", medium = "cpc", campaign = "spring")
            flush()
        }

    fun eventHistory(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            val count = getUserEventLogCount("Product Viewed")
            getUserEventLog("Product Viewed")?.let { Log.d(TAG, "${it.eventName} x${it.countOfEvents} ($count)") }
            Log.d(TAG, "Tracked events: ${userEventLogHistory.keys}")
            Log.d(TAG, "Launches: $userAppLaunchCount, last visit: $userLastVisitTs")
            Log.d(TAG, "Screens: $screenCount, elapsed: $timeElapsed")
            with(utmDetails) { Log.d(TAG, "UTM: $source/$medium/$campaign") }
        }

    @Suppress("DEPRECATION")
    fun deprecatedEventHistory(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            val count = getCount("Product Viewed")
            val first = getFirstTime("Product Viewed")
            val last = getLastTime("Product Viewed")
            getDetails("Product Viewed")?.let { Log.d(TAG, "${it.name} x${it.count}") }
            Log.d(TAG, "Events: ${history?.size ?: 0}")
            Log.d(TAG, "$count $first $last $previousVisitTime $totalVisits")
            Log.d(TAG, "Attribution: ${cleverTapAttributionIdentifier.orEmpty()}")
        }

    // ------------------------------------------------------------------------------------------ profile

    fun profile(cleverTap: CleverTapAPI, newLocation: Location) =
        with(cleverTap) {
            val login = mapOf("Identity" to "user-42", "Email" to "jane@example.com")
            onUserLogin(login)
            onUserLogin(profile = login, cleverTapID = "custom-user-42")
            pushProfile(mapOf("Name" to "Jane Doe", "DOB" to Date()))

            addMultiValueForKey(key = "Interests", value = "Cricket")
            addMultiValuesForKey(key = "Interests", values = arrayListOf("Chess", "Hiking"))
            removeMultiValueForKey(key = "Interests", value = "Cricket")
            removeMultiValuesForKey(key = "Interests", values = arrayListOf("Chess"))
            setMultiValuesForKey(key = "Interests", values = arrayListOf("Music", "Travel"))
            incrementValue(key = "Score", value = 10)
            decrementValue(key = "Score", value = 2.5)
            removeValueForKey("Nickname")

            getProperty("Name")?.let { Log.d(TAG, "Name: $it") }
            profile?.let { Log.d(TAG, "Profile keys: ${it.length()}") }

            location = newLocation
            location?.let { Log.d(TAG, "At ${it.latitude},${it.longitude}") }
            locale = "en_IN"
            Log.d(TAG, "Locale: ${locale ?: "default"}")
        }

    fun identity(cleverTap: CleverTapAPI) {
        val idListener = OnInitCleverTapIDListener { id -> Log.d(TAG, "CleverTap ID: $id") }
        cleverTap.getCleverTapID(idListener)
        cleverTap.removeCleverTapIDListener(idListener)
        // Blocking: read from a worker thread.
        Log.d(TAG, "Sync ID: ${cleverTap.cleverTapID.orEmpty()}")
    }

    fun privacy(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            setOptOut(true)
            setOptOut(userOptOut = true, allowSystemEvents = true)
            setOffline(false)
            enableDeviceNetworkInfoReporting(true)
            enablePersonalization()
            disablePersonalization()
            unmute()
            setLibrary("Flutter")
        }

    @Suppress("DEPRECATION")
    fun syncListener(cleverTap: CleverTapAPI) {
        cleverTap.syncListener =
            object : SyncListener {
                override fun profileDataUpdated(updates: JSONObject?) {
                    Log.d(TAG, "Profile updated: $updates")
                }

                override fun profileDidInitialize(cleverTapID: String?) {
                    Log.d(TAG, "Profile initialized: $cleverTapID")
                }
            }
        Log.d(TAG, "Sync listener set: ${cleverTap.syncListener != null}")
    }

    // ------------------------------------------------------------------------------------------ push

    fun push(cleverTap: CleverTapAPI, context: Context, extras: Bundle) =
        with(cleverTap) {
            pushFcmRegistrationId(fcmId = "fcm-token-abc", register = true)
            pushRegistrationToken(token = "fcm-token-abc", pushType = FCM, register = true)
            Log.d(TAG, "Tokens: ${getDevicePushToken(FCM)} / ${getPushToken(FCM)}")

            devicePushTokenRefreshListener =
                object : CleverTapAPI.DevicePushTokenRefreshListener {
                    override fun devicePushTokenDidRefresh(token: String?, type: PushType?) {
                        Log.d(TAG, "Token refreshed for $type: $token")
                    }
                }
            devicePushTokenRefreshListener = CleverTapAPI.DevicePushTokenRefreshListener { token, _ ->
                Log.d(TAG, "Token $token")
            }
            devicePushTokenRefreshListener?.devicePushTokenDidRefresh("fcm-token-abc", FCM)

            pushNotificationViewedEvent(extras)
            pushNotificationClickedEvent(extras)

            ctPushNotificationListener = CTPushNotificationListener { payload -> Log.d(TAG, "Clicked: $payload") }
            ctPushAmpListener = CTPushAmpListener { payload -> CleverTapAPI.createNotification(context, payload) }
            Log.d(TAG, "Listeners: $ctPushNotificationListener, $ctPushAmpListener")

            renderPushNotification(LoggingRenderer, context, extras)?.cancel(false)

            registerPushPermissionNotificationResponseListener { granted ->
                Log.d(TAG, "Push permission granted: $granted")
            }
            if (!isPushPermissionGranted) {
                promptForPushPermission(true)
                promptPushPrimer(
                    JSONObject()
                        .put("inAppType", "half-interstitial")
                        .put("titleText", "Get notified")
                        .put("messageText", "Turn on notifications for order updates")
                        .put("positiveBtnText", "Allow")
                        .put("negativeBtnText", "Later")
                        .put("fallbackToSettings", true),
                )
            }
        }

    fun unregisterPermission(cleverTap: CleverTapAPI, listener: PushPermissionResponseListener) {
        cleverTap.unregisterPushPermissionNotificationResponseListener(listener)
    }

    fun staticPush(context: Context, extras: Bundle) {
        val info = CleverTapAPI.getNotificationInfo(extras)
        when {
            info.fromCleverTap && info.shouldRender -> {
                CleverTapAPI.createNotification(context, extras)
                CleverTapAPI.createNotification(context = context, extras = extras, notificationId = 1001)
            }
            info.fromCleverTap -> CleverTapAPI.processPushNotification(context, extras)
        }
        CleverTapAPI.handleLiveUpdateDismissed(context, extras)

        CleverTapAPI.createNotificationChannelGroup(context = context, groupId = "orders", groupName = "Orders")
        CleverTapAPI.createNotificationChannel(
            context = context,
            channelId = "general",
            channelName = "General",
            channelDescription = "General updates",
            importance = 3,
            showBadge = true,
        )
        CleverTapAPI.createNotificationChannel(
            context = context,
            channelId = "shipping",
            channelName = "Shipping",
            channelDescription = "Shipping updates",
            importance = 4,
            groupId = "orders",
            showBadge = true,
        )
        CleverTapAPI.createNotificationChannel(
            context = context,
            channelId = "promo",
            channelName = "Promotions",
            channelDescription = "Offers",
            importance = 3,
            showBadge = false,
            sound = "chime.mp3",
        )
        CleverTapAPI.createNotificationChannel(
            context = context,
            channelId = "delivery",
            channelName = "Delivery",
            channelDescription = "Delivery updates",
            importance = 4,
            groupId = "orders",
            showBadge = true,
            sound = "bell.mp3",
        )
        CleverTapAPI.deleteNotificationChannel(context = context, channelId = "promo")
        CleverTapAPI.deleteNotificationChannelGroup(context = context, groupId = "orders")

        val image =
            CleverTapAPI.getNotificationBitmapWithTimeout(
                context = context,
                bundle = extras,
                bitmapSrcUrl = "https://example.com/banner.png",
                fallbackToAppIcon = true,
                timeoutInMillis = 5_000L,
            )
        val sized =
            CleverTapAPI.getNotificationBitmapWithTimeoutAndSize(
                context = context,
                bundle = extras,
                bitmapSrcUrl = "https://example.com/banner.png",
                fallbackToAppIcon = true,
                timeoutInMillis = 5_000L,
                sizeInBytes = 512 * 1024,
            )
        if (image == null || sized == null) {
            Log.d(TAG, "Bitmap download failed")
        }

        CleverTapAPI.setNotificationHandler(PushNotificationHandler.getPushNotificationHandler())
        CleverTapAPI.setSignedCallNotificationHandler(
            object : NotificationHandler {
                override fun onMessageReceived(applicationContext: Context?, message: Bundle, pushType: String?) =
                    message.containsKey("source")

                override fun onNewToken(applicationContext: Context, token: String, pushType: PushType) = false
            },
        )
        val handler = CleverTapAPI.getNotificationHandler()
        val signedCall = CleverTapAPI.getSignedCallNotificationHandler()
        Log.d(TAG, "Handlers: $handler, $signedCall")

        CleverTapAPI.setLiveUpdateNotificationFactory { ctx, bundle ->
            NotificationCompat.Builder(ctx, "live")
                .setContentTitle(bundle.getString("nt", "Order update"))
                .setOngoing(true)
                .build()
        }
        CleverTapAPI.getLiveUpdateNotificationFactory()?.let { Log.d(TAG, "Live updates factory installed") }
    }

    /** Minimal custom renderer for [CleverTapAPI.renderPushNotification]. */
    private object LoggingRenderer : INotificationRenderer {
        override fun getCollapseKey(extras: Bundle): Any? = extras.getString("wzrk_ck")

        override fun getMessage(extras: Bundle): String? = extras.getString("nm")

        override fun getTitle(extras: Bundle, context: Context): String? = extras.getString("nt")

        override fun renderNotification(
            extras: Bundle,
            context: Context,
            nb: NotificationCompat.Builder,
            config: CleverTapInstanceConfig,
            notificationId: Int,
        ): NotificationCompat.Builder = nb.setContentTitle(getTitle(extras, context)).setContentText(getMessage(extras))

        override fun setSmallIcon(smallIcon: Int, context: Context) = Unit

        override fun getActionButtonIconKey(): String = "ico"
    }

    // ------------------------------------------------------------------------------------------ inbox

    fun inbox(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            ctNotificationInboxListener =
                object : CTInboxListener {
                    override fun inboxDidInitialize() = showAppInbox()

                    override fun inboxMessagesDidUpdate() {
                        Log.d(TAG, "Unread: $inboxMessageUnreadCount")
                    }
                }
            Log.d(TAG, "Inbox listener: $ctNotificationInboxListener")
            initializeInbox()
            fetchInbox()
            fetchInbox { success -> Log.d(TAG, "Inbox fetched: $success") }

            setCTInboxMessageListener { message, contentPageIndex, _ ->
                Log.d(TAG, "Clicked ${message.messageId} page $contentPageIndex")
            }
            setInboxMessageButtonListener { payload -> Log.d(TAG, "Inbox button: $payload") }

            Log.d(TAG, "$inboxMessageCount messages")
            unreadInboxMessages.firstOrNull()?.let { first ->
                pushInboxNotificationViewedEvent(first.messageId)
                pushInboxNotificationClickedEvent(first.messageId)
                markReadInboxMessage(first)
                markReadInboxMessage(first.messageId)
                getInboxMessageForId(first.messageId)?.let { deleteInboxMessage(it) }
            }
            val ids = allInboxMessages.mapTo(ArrayList()) { it.messageId }
            markReadInboxMessagesForIDs(ids)
            deleteInboxMessage("msg-123")
            deleteInboxMessagesForIDs(ids)

            showAppInbox(CTInboxStyleConfig())
            dismissAppInbox()
        }

    // ------------------------------------------------------------------------------------------ in-app

    fun inApps(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            inAppNotificationListener =
                object : InAppNotificationListener {
                    override fun beforeShow(extras: Map<String, Any>): Boolean = true

                    override fun onShow(ctInAppNotification: CTInAppNotification) {
                        Log.d(TAG, "Showing ${ctInAppNotification.campaignId}")
                    }

                    override fun onDismissed(extras: Map<String, Any>, actionExtras: Map<String, Any>?) {
                        Log.d(TAG, "Dismissed $extras")
                    }
                }
            Log.d(TAG, "In-app listener: $inAppNotificationListener")
            setInAppNotificationButtonListener { payload -> Log.d(TAG, "In-app button: $payload") }

            suspendInAppNotifications()
            discardInAppNotifications()
            discardInAppNotifications(dismissInAppIfVisible = true)
            resumeInAppNotifications()
            dismissPipInApp()
            fetchInApps { isSuccess -> Log.d(TAG, "In-apps fetched: $isSuccess") }
            clearInAppResources(expiredOnly = true)
            clearFileResources(expiredOnly = false)

            syncRegisteredInAppTemplates()
            getActiveContextForTemplate("promo-banner")?.setDismissed()
        }

    fun customTemplates() {
        val templatePresenter =
            object : TemplatePresenter {
                override fun onPresent(context: CustomTemplateContext.TemplateContext) {
                    Log.d(TAG, "Present ${context.getString("title")}")
                    context.setPresented()
                }

                override fun onClose(context: CustomTemplateContext.TemplateContext) = context.setDismissed()
            }
        val functionPresenter = FunctionPresenter { context ->
            Log.d(TAG, "Run ${context.templateName}")
            context.setDismissed()
        }
        CleverTapAPI.registerCustomInAppTemplates { _ ->
            setOf(
                CustomTemplate.TemplateBuilder()
                    .name("promo-banner")
                    .stringArgument("title", "Spring sale")
                    .presenter(templatePresenter)
                    .build(),
            )
        }
        val title = """{"type":"string","value":"Spring sale"}"""
        val json = """{"promo-banner":{"type":"template","arguments":{"title":$title}}}"""
        CleverTapAPI.registerCustomInAppTemplates(
            templatesJson = json,
            templatesPresenter = templatePresenter,
            functionsPresenter = functionPresenter,
        )
    }

    // ------------------------------------------------------------------------------------------ native display

    fun nativeDisplay(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            setDisplayUnitListener { units -> units.forEach { pushDisplayUnitViewedEventForID(it.unitID) } }
            fetchNativeDisplayMeta()
            allDisplayUnits?.firstOrNull()?.unitID?.let { unitId ->
                pushDisplayUnitClickedEventForID(unitId)
                val element = hashMapOf("element" to "hero-cta")
                pushDisplayUnitElementViewedEventForID(unitID = unitId, additionalProperties = element)
                pushDisplayUnitElementClickedEventForID(unitID = unitId, additionalProperties = element)
                getDisplayUnitForId(unitId)?.let { Log.d(TAG, "Unit type ${it.type}") }
            }
            setDisplayUnitCache(
                object : DisplayUnitCache {
                    private val store = mutableMapOf<String?, CleverTapDisplayUnit>()

                    override fun getAllDisplayUnits(): ArrayList<CleverTapDisplayUnit> = ArrayList(store.values)

                    override fun getDisplayUnitForID(unitID: String?): CleverTapDisplayUnit? = store[unitID]

                    override fun updateDisplayUnits(displayUnits: List<CleverTapDisplayUnit>) {
                        displayUnits.associateByTo(store) { it.unitID }
                    }

                    override fun reset() = store.clear()
                },
            )
        }

    // ------------------------------------------------------------------------------------------ variables

    fun variables(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            val cartLimit = defineVariable(name = "cart_limit", defaultValue = 10)
            val heroImage = defineFileVariable("home.hero_image")
            Log.d(TAG, "${cartLimit?.name()}=${cartLimit?.value()}, ${heroImage?.stringValue()}")
            parseVariables(AppVariables)
            parseVariablesForClasses(AppVariables::class.java)

            // getVariable is generic in T with no way to infer it: the caller must state the type.
            val fetched: Var<Int>? = getVariable("cart_limit")
            Log.d(TAG, "cart_limit ${fetched?.value() ?: getVariableValue("cart_limit")}")

            syncVariables()
            fetchVariables()
            fetchVariables { isSuccess -> Log.d(TAG, "Variables fetched: $isSuccess") }

            val changed = variablesLogger("changed")
            val once = variablesLogger("changed once")
            addVariablesChangedCallback(changed)
            addOneTimeVariablesChangedCallback(once)
            onVariablesChangedAndNoDownloadsPending(changed)
            onceVariablesChangedAndNoDownloadsPending(once)
            removeVariablesChangedCallback(changed)
            removeOneTimeVariablesChangedCallback(once)
            removeAllVariablesChangedCallbacks()
            removeAllOneTimeVariablesChangedCallbacks()

            Log.d(TAG, "AB variants: ${variants().size}")
        }

    private fun variablesLogger(label: String) =
        object : VariablesChangedCallback() {
            override fun variablesChanged() {
                Log.d(TAG, "Variables $label")
            }
        }

    // ------------------------------------------------------------------------------------------ legacy

    @Suppress("DEPRECATION")
    fun legacyFeatureFlagsAndProductConfig(cleverTap: CleverTapAPI) =
        with(cleverTap) {
            setCTFeatureFlagsListener(CTFeatureFlagsListener { Log.d(TAG, "Feature flags updated") })
            featureFlag()?.let { Log.d(TAG, "Dark mode flag: ${it.get("dark_mode", false)}") }
            setCTProductConfigListener(
                object : CTProductConfigListener {
                    override fun onActivated() = Unit

                    override fun onFetched() = Unit

                    override fun onInit() = Unit
                },
            )
            productConfig()?.fetchAndActivate()
        }
}
