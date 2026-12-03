package com.clevertap.demo.apisurface

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.interfaces.NotificationHandler
import com.clevertap.android.sdk.pushnotification.CTPushNotificationListener
import com.clevertap.android.sdk.pushnotification.ICleverTapLiveUpdateNotificationFactory
import com.clevertap.android.sdk.pushnotification.INotificationRenderer
import com.clevertap.android.sdk.pushnotification.PushNotificationHandler
import com.clevertap.android.sdk.pushnotification.PushType
import com.clevertap.android.sdk.pushnotification.amp.CTPushAmpListener
import com.clevertap.android.sdk.pushnotification.fcm.CTFcmMessageHandler
import com.clevertap.android.sdk.pushnotification.fcm.CTFirebaseMessagingReceiver
import com.clevertap.android.sdk.pushnotification.fcm.FcmMessageListenerService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONArray

/**
 * Compile-only coverage of the clevertap-core public API from Kotlin (SDK-6444): push rendering and handling, FCM
 * integration classes, push listeners and Live Update notification factories. Not called by the app.
 */
@Suppress("unused")
internal object CoreSurfacePushKotlin {

    private const val TAG = "CoreSurfacePushKt"

    /** A messaging service that keeps the SDK's FCM handling and adds its own logging. */
    class SurfaceFcmService : FcmMessageListenerService() {
        override fun onMessageReceived(message: RemoteMessage) {
            Log.d(TAG, "FCM message from ${message.from}")
            super.onMessageReceived(message)
        }

        override fun onNewToken(token: String) {
            super.onNewToken(token)
        }
    }

    /** An app's own FirebaseMessagingService delegates to a CTFcmMessageHandler subclass. */
    class SurfaceFcmMessageHandler : CTFcmMessageHandler() {
        override fun createNotification(applicationContext: Context?, message: RemoteMessage?): Boolean =
            super.createNotification(applicationContext, message)

        override fun onNewToken(applicationContext: Context?, token: String?): Boolean =
            super.onNewToken(applicationContext, token)

        override fun processPushAmp(context: Context?, message: RemoteMessage?) {
            super.processPushAmp(context, message)
        }
    }

    /** A receiver subclass, declared in the manifest in place of the SDK's receiver. */
    class SurfaceMessagingReceiver : CTFirebaseMessagingReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "FCM broadcast ${intent.action}")
            super.onReceive(context, intent)
        }
    }

    /** A notification handler for payloads that a companion SDK renders. */
    object SurfaceNotificationHandler : NotificationHandler {
        override fun onMessageReceived(applicationContext: Context?, message: Bundle, pushType: String?): Boolean {
            Log.d(TAG, "message via $pushType: ${message.keySet()}")
            return true
        }

        override fun onNewToken(applicationContext: Context, token: String, pushType: PushType): Boolean {
            Log.d(TAG, "new ${pushType.type} token")
            return true
        }
    }

    /** Renders CleverTap payloads with the app's own layout. */
    class SurfaceRenderer : INotificationRenderer {

        private var smallIcon = 0

        override fun getCollapseKey(extras: Bundle): Any? = extras.getString("wzrk_ck")

        override fun getMessage(extras: Bundle): String? = extras.getString("nm")

        override fun getTitle(extras: Bundle, context: Context): String? =
            extras.getString("nt") ?: context.applicationInfo.loadLabel(context.packageManager).toString()

        override fun renderNotification(
            extras: Bundle,
            context: Context,
            nb: NotificationCompat.Builder,
            config: CleverTapInstanceConfig,
            notificationId: Int,
        ): NotificationCompat.Builder? =
            nb.setContentTitle(getTitle(extras, context)).setContentText(getMessage(extras)).setSmallIcon(smallIcon)

        override fun setSmallIcon(smallIcon: Int, context: Context) {
            this.smallIcon = smallIcon
        }

        override fun getActionButtonIconKey(): String? = "ico"

        override fun setActionButtons(
            context: Context,
            extras: Bundle,
            notificationId: Int,
            nb: NotificationCompat.Builder,
            actions: JSONArray?,
        ): NotificationCompat.Builder = super.setActionButtons(context, extras, notificationId, nb, actions)
    }

    fun handlers(context: Context, extras: Bundle) {
        CleverTapAPI.setNotificationHandler(SurfaceNotificationHandler)
        val sdkHandler = PushNotificationHandler.getPushNotificationHandler()
        val fcm = PushType(type = "fcm", prefKey = "fcm_token", className = null, messagingSDKClassName = null)
        sdkHandler.onMessageReceived(context, extras, "fcm")
        sdkHandler.onNewToken(context, "token", fcm)
        // The returned handler is typed as the interface; the concrete class is only reachable with a cast.
        (sdkHandler as? PushNotificationHandler)?.run {
            onMessageReceived(context, extras, "fcm")
            onNewToken(context, "token", fcm)
        }

        val info = CleverTapAPI.getNotificationInfo(extras)
        if (info.fromCleverTap && info.shouldRender) {
            val description = info.toString()
            Log.d(TAG, "CleverTap payload $description")
        }
    }

    fun render(cleverTap: CleverTapAPI, config: CleverTapInstanceConfig, context: Context, extras: Bundle) {
        val renderer = SurfaceRenderer()
        renderer.setSmallIcon(android.R.drawable.ic_dialog_info, context)
        Log.d(TAG, "collapse ${renderer.getCollapseKey(extras)} icon key ${renderer.getActionButtonIconKey()}")
        val builder = NotificationCompat.Builder(context, "general")
        renderer.renderNotification(extras, context, builder, config, 1)
        val asInterface: INotificationRenderer = renderer
        asInterface.setActionButtons(context, extras, 1, builder, JSONArray())
        cleverTap.renderPushNotification(renderer, context, extras)
    }

    fun fcmHandler(context: Context) {
        val message = RemoteMessage.Builder("123456@fcm.googleapis.com").addData("nm", "Hi").build()
        with(CTFcmMessageHandler()) {
            if (!createNotification(context, message)) {
                Log.d(TAG, "not a CleverTap message")
            }
            processPushAmp(context, message)
            onNewToken(context, "token")
        }
    }

    fun listeners(cleverTap: CleverTapAPI) {
        cleverTap.setCTPushNotificationListener(
            CTPushNotificationListener { payload -> Log.d(TAG, "clicked $payload") },
        )
        cleverTap.setCTPushAmpListener(CTPushAmpListener { extras -> Log.d(TAG, "push amp $extras") })
    }

    fun liveUpdates() {
        CleverTapAPI.setLiveUpdateNotificationFactory(
            ICleverTapLiveUpdateNotificationFactory { context, extras ->
                NotificationCompat.Builder(context, "live_updates")
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle(extras.getString("nt", "Order update"))
                    .setOngoing(true)
                    .build()
            },
        )
    }

    /** A Live Update factory declared as a class, for apps that keep state between updates. */
    class OrderLiveUpdateFactory : ICleverTapLiveUpdateNotificationFactory {
        override fun onCreateNotification(context: Context, extras: Bundle): Notification? =
            extras.getString("order_id")?.let { orderId ->
                NotificationCompat.Builder(context, "live_updates")
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle("Order $orderId")
                    .build()
            }
    }
}
