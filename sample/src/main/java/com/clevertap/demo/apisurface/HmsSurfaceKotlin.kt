package com.clevertap.demo.apisurface

import android.content.Context
import android.util.Log
import com.clevertap.android.hms.BuildConfig as HmsBuildConfig
import com.clevertap.android.hms.CTHmsMessageHandler
import com.clevertap.android.hms.CTHmsMessageService
import com.clevertap.android.hms.HmsConstants
import com.clevertap.android.sdk.CleverTapAPI
import com.huawei.hms.push.HmsMessageService
import com.huawei.hms.push.RemoteMessage

/** Compile-only coverage of the clevertap-hms public API from Kotlin (SDK-6444). Not called by the app. */
@Suppress("unused")
internal object HmsSurfaceKotlin {

    private const val TAG = "HmsSurfaceKotlin"

    // ----- HmsConstants

    fun logHuaweiToken(context: Context) {
        val cleverTapAPI = CleverTapAPI.getDefaultInstance(context) ?: return
        val hps = HmsConstants.HPS
        Log.d(TAG, "${hps.type} token: ${cleverTapAPI.getDevicePushToken(hps) ?: "<none>"}")
    }

    // The object itself is usable as a value, though it carries a single constant.
    val constants: HmsConstants = HmsConstants

    // ----- CTHmsMessageHandler: the app has its own HmsMessageService and forwards to CleverTap

    /** An app's own Huawei service that hands CleverTap messages and tokens to the SDK. */
    class AppHmsMessageService : HmsMessageService() {
        private val handler = CTHmsMessageHandler()

        override fun onMessageReceived(remoteMessage: RemoteMessage) {
            if (!handler.createNotification(applicationContext, remoteMessage)) {
                Log.d(TAG, "Not a CleverTap message, handling it in the app")
            }
        }

        override fun onNewToken(token: String) {
            handler.onNewToken(applicationContext, token)
        }
    }

    /** Push Amp payloads arrive as data messages; the app forwards them to CleverTap. */
    fun forwardPushAmp(context: Context, remoteMessage: RemoteMessage) {
        CTHmsMessageHandler().processPushAmp(context, remoteMessage)
    }

    /** App subclass of the handler that adds logging. */
    class LoggingHmsMessageHandler : CTHmsMessageHandler() {
        override fun createNotification(context: Context?, remoteMessage: RemoteMessage?): Boolean {
            Log.d(TAG, "HMS message from ${remoteMessage?.from ?: "<null>"}")
            return super.createNotification(context, remoteMessage)
        }

        override fun onNewToken(context: Context?, token: String?): Boolean {
            Log.d(TAG, "New HMS token")
            return super.onNewToken(context, token)
        }

        override fun processPushAmp(context: Context?, message: RemoteMessage?) {
            Log.d(TAG, "HMS push amp payload")
            super.processPushAmp(context, message)
        }
    }

    // ----- CTHmsMessageService: the app extends CleverTap's service instead of writing its own

    /** Registered in the manifest in place of CTHmsMessageService to add logging. */
    class AppCTHmsMessageService : CTHmsMessageService() {
        override fun onMessageReceived(remoteMessage: RemoteMessage) {
            Log.d(TAG, "HMS message received: ${remoteMessage.messageId}")
            super.onMessageReceived(remoteMessage)
        }

        override fun onNewToken(token: String) {
            Log.d(TAG, "HMS token refreshed")
            super.onNewToken(token)
        }
    }

    // ----- BuildConfig (exposed as public API)

    fun moduleVersion(): String {
        val instance = HmsBuildConfig()
        return "${HmsBuildConfig.LIBRARY_PACKAGE_NAME} ${HmsBuildConfig.VERSION_NAME} " +
            "(${HmsBuildConfig.VERSION_CODE}, ${HmsBuildConfig.SDK_VERSION_STRING}, " +
            "${HmsBuildConfig.BUILD_TYPE}, debug=${HmsBuildConfig.DEBUG}) $instance"
    }
}
