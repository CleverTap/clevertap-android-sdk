package com.clevertap.demo.apisurface

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.os.bundleOf
import com.clevertap.android.pushtemplates.BuildConfig as PushTemplatesBuildConfig
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.PTPushNotificationReceiver
import com.clevertap.android.pushtemplates.PushTemplateNotificationHandler
import com.clevertap.android.pushtemplates.PushTemplateReceiver
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.pushnotification.PushType
import org.json.JSONArray
import org.json.JSONObject

/** Compile-only coverage of the clevertap-pushtemplates public API from Kotlin (SDK-6444). Not called by the app. */
@Suppress("unused")
internal object PushTemplatesSurfaceKotlin {

    private const val TAG = "PTSurfaceKotlin"

    /** Every `pt_*` payload key a Push Templates campaign can carry. */
    val allPayloadKeys: Set<String> =
        setOf(
            PTConstants.PT_BG,
            PTConstants.PT_BIGTEXT_LIST,
            PTConstants.PT_BIG_IMG,
            PTConstants.PT_BIG_IMG_ALT,
            PTConstants.PT_BIG_IMG_ALT_ALT_TEXT,
            PTConstants.PT_BIG_IMG_ALT_TEXT,
            PTConstants.PT_BIG_IMG_COLLAPSED,
            PTConstants.PT_BIG_IMG_COLLAPSED_ALT_TEXT,
            PTConstants.PT_BTN_BORDER_CLR,
            PTConstants.PT_BTN_BORDER_CLR_COLLAPSED,
            PTConstants.PT_BTN_BORDER_RADIUS,
            PTConstants.PT_BTN_BORDER_WIDTH,
            PTConstants.PT_BTN_CLR,
            PTConstants.PT_BTN_CLR_COLLAPSED,
            PTConstants.PT_BTN_DL,
            PTConstants.PT_BTN_GRAD_CLR1,
            PTConstants.PT_BTN_GRAD_CLR1_COLLAPSED,
            PTConstants.PT_BTN_GRAD_CLR2,
            PTConstants.PT_BTN_GRAD_CLR2_COLLAPSED,
            PTConstants.PT_BTN_GRAD_DIR,
            PTConstants.PT_BTN_NAME,
            PTConstants.PT_BTN_STYLE,
            PTConstants.PT_BTN_TEXT_CLR,
            PTConstants.PT_BTN_TEXT_CLR_COLLAPSED,
            PTConstants.PT_BUY_NOW_DL,
            PTConstants.PT_CANCEL_NOTIF_ID,
            PTConstants.PT_CHIP_TEXT,
            PTConstants.PT_CHIP_TYPE,
            PTConstants.PT_CHRONO_BG_CLR,
            PTConstants.PT_CHRONO_BORDER_CLR,
            PTConstants.PT_CHRONO_BORDER_RADIUS,
            PTConstants.PT_CHRONO_BORDER_WIDTH,
            PTConstants.PT_CHRONO_GRAD_CLR1,
            PTConstants.PT_CHRONO_GRAD_CLR2,
            PTConstants.PT_CHRONO_GRAD_DIR,
            PTConstants.PT_CHRONO_STYLE,
            PTConstants.PT_CHRONO_TITLE_COLOUR,
            PTConstants.PT_COLLAPSE_KEY,
            PTConstants.PT_COUNTDOWN,
            PTConstants.PT_CURRENT_POSITION,
            PTConstants.PT_DEEPLINK_LIST,
            PTConstants.PT_DEFAULT_DL,
            PTConstants.PT_DIR,
            PTConstants.PT_DISMISS,
            PTConstants.PT_DISMISS_INTENT,
            PTConstants.PT_DISMISS_ON_CLICK,
            PTConstants.PT_EVENT_NAME_KEY,
            PTConstants.PT_EVENT_PROPERTY_KEY,
            PTConstants.PT_EVENT_PROPERTY_SEPERATOR,
            PTConstants.PT_FLIP_INTERVAL,
            PTConstants.PT_GIF,
            PTConstants.PT_GIF_ALT,
            PTConstants.PT_GIF_COLLAPSED,
            PTConstants.PT_GIF_FRAMES,
            PTConstants.PT_GIF_FRAMES_ALT,
            PTConstants.PT_GIF_FRAMES_COLLAPSED,
            PTConstants.PT_ID,
            PTConstants.PT_IMAGE_LIST,
            PTConstants.PT_IMG_BORDER_CLR,
            PTConstants.PT_IMG_BORDER_WIDTH,
            PTConstants.PT_IMG_CORNER_RADIUS,
            PTConstants.PT_INPUT_AUTO_OPEN,
            PTConstants.PT_INPUT_FEEDBACK,
            PTConstants.PT_INPUT_KEY,
            PTConstants.PT_INPUT_LABEL,
            PTConstants.PT_JSON,
            PTConstants.PT_MANUAL_CAROUSEL_CURRENT,
            PTConstants.PT_MANUAL_CAROUSEL_TYPE,
            PTConstants.PT_META_CLR,
            PTConstants.PT_MSG,
            PTConstants.PT_MSG_ALT,
            PTConstants.PT_MSG_COLOR,
            PTConstants.PT_MSG_SUMMARY,
            PTConstants.PT_MSG_SUMMARY_ALT,
            PTConstants.PT_NOTIF_ICON,
            PTConstants.PT_PRICE_LIST,
            PTConstants.PT_PRODUCT_DISPLAY_ACTION,
            PTConstants.PT_PRODUCT_DISPLAY_ACTION_COLOUR,
            PTConstants.PT_PRODUCT_DISPLAY_ACTION_TEXT_COLOUR,
            PTConstants.PT_PRODUCT_DISPLAY_LINEAR,
            PTConstants.PT_PROGRESS,
            PTConstants.PT_PROGRESS_END_ICON,
            PTConstants.PT_PROGRESS_INDETERMINATE,
            PTConstants.PT_PROGRESS_MAX,
            PTConstants.PT_PROGRESS_POINTS,
            PTConstants.PT_PROGRESS_SEGMENTS,
            PTConstants.PT_PROGRESS_START_ICON,
            PTConstants.PT_PROGRESS_TRACKER_ICON,
            PTConstants.PT_PROMOTE,
            PTConstants.PT_RATING_TOAST,
            PTConstants.PT_RENDER_TERMINAL,
            PTConstants.PT_SCALE_TYPE,
            PTConstants.PT_SCALE_TYPE_ALT,
            PTConstants.PT_SCALE_TYPE_COLLAPSED,
            PTConstants.PT_SILENT_CHANNEL_ID,
            PTConstants.PT_SMALLTEXT_LIST,
            PTConstants.PT_SMALL_ICON_COLOUR,
            PTConstants.PT_SMALL_VIEW,
            PTConstants.PT_SOUND_FILE_NAME,
            PTConstants.PT_STICKY,
            PTConstants.PT_STYLED_BY_PROGRESS,
            PTConstants.PT_SUBTITLE,
            PTConstants.PT_TEXT1,
            PTConstants.PT_TEXT1_COLOR,
            PTConstants.PT_TEXT2,
            PTConstants.PT_TEXT2_COLOR,
            PTConstants.PT_TIMER_END,
            PTConstants.PT_TIMER_THRESHOLD,
            PTConstants.PT_TITLE,
            PTConstants.PT_TITLE_ALT,
            PTConstants.PT_TITLE_COLOR,
            PTConstants.PT_WHEN,
        )

    // ----- PTConstants

    fun basicTemplatePayload(): Bundle =
        bundleOf(
            PTConstants.PT_ID to "pt_basic",
            PTConstants.PT_TITLE to "Flash sale",
            PTConstants.PT_MSG to "50% off for the next 2 hours",
            PTConstants.PT_MSG_SUMMARY to "Tap to shop",
            PTConstants.PT_BIG_IMG to "https://example.com/sale.png",
            PTConstants.PT_BG to "#FFFFFF",
            PTConstants.PT_TITLE_COLOR to "#000000",
            PTConstants.PT_DEFAULT_DL to "myapp://sale",
            PTConstants.PT_COLLAPSE_KEY to "sale",
        )

    fun isPushTemplatesPayload(extras: Bundle): Boolean = extras.keySet().any { it in allPayloadKeys }

    // The object itself is usable as a value, though it carries nothing but constants.
    val constants: PTConstants = PTConstants

    // ----- TemplateRenderer

    fun configureLogging() {
        TemplateRenderer.debugLevel = 3
        if (TemplateRenderer.debugLevel >= 2) {
            Log.d(TAG, "PushTemplates debug logging on")
        }
    }

    fun renderManually(context: Context, config: CleverTapInstanceConfig, channelId: String) {
        val extras = basicTemplatePayload()
        val defaultRenderer = TemplateRenderer(context = context, extras = extras)
        val renderer = TemplateRenderer(context = context, extras = extras, config = config)

        val title = renderer.getTitle(extras, context) ?: return
        val message = renderer.getMessage(extras) ?: return
        val collapseKey = renderer.getCollapseKey(extras)
        Log.d(TAG, "title=$title message=$message collapseKey=$collapseKey iconKey=${renderer.actionButtonIconKey}")

        renderer.setSmallIcon(android.R.drawable.ic_dialog_info, context)
        val notificationId = 42
        val builder = NotificationCompat.Builder(context, channelId)
        val rendered = renderer.renderNotification(extras, context, builder, config, notificationId) ?: return
        val actions = JSONArray().put(JSONObject().put("l", "Shop now").put("id", "shop").put("dl", "myapp://sale"))
        val withActions = renderer.setActionButtons(context, extras, notificationId, rendered, actions)
        context.getSystemService(NotificationManager::class.java)?.notify(notificationId, withActions.build())
        Log.d(TAG, "default renderer title=${defaultRenderer.getTitle(extras, context)}")
    }

    // ----- PushTemplateNotificationHandler

    fun registerHandler() {
        CleverTapAPI.setNotificationHandler(PushTemplateNotificationHandler())
    }

    fun forwardMessage(context: Context, message: Bundle): Boolean {
        val handler: PushTemplateNotificationHandler = LoggingTemplateHandler()
        return handler.onMessageReceived(context, message, "fcm")
    }

    /** App subclass that logs before delegating to Push Templates. */
    class LoggingTemplateHandler : PushTemplateNotificationHandler() {
        override fun onMessageReceived(applicationContext: Context?, message: Bundle?, pushType: String?): Boolean {
            Log.d(TAG, "Template push received via $pushType")
            return super.onMessageReceived(applicationContext, message, pushType)
        }

        override fun onNewToken(applicationContext: Context?, token: String?, pushType: PushType?): Boolean {
            Log.d(TAG, "New token for $pushType")
            return super.onNewToken(applicationContext, token, pushType)
        }
    }

    // ----- Receivers

    /** Replaces PTPushNotificationReceiver in the manifest to log notification clicks. */
    class AppPTPushNotificationReceiver : PTPushNotificationReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Template notification clicked: ${intent.action}")
            super.onReceive(context, intent)
        }
    }

    /** Replaces PushTemplateReceiver in the manifest to log template interactions. */
    class AppPushTemplateReceiver : PushTemplateReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Template interaction: ${intent.action}")
            super.onReceive(context, intent)
        }
    }

    // ----- BuildConfig (exposed as public API)

    fun moduleVersion(): String {
        val instance = PushTemplatesBuildConfig()
        return "${PushTemplatesBuildConfig.LIBRARY_PACKAGE_NAME} ${PushTemplatesBuildConfig.VERSION_NAME} " +
            "(${PushTemplatesBuildConfig.VERSION_CODE}, ${PushTemplatesBuildConfig.SDK_VERSION_STRING}, " +
            "${PushTemplatesBuildConfig.BUILD_TYPE}, debug=${PushTemplatesBuildConfig.DEBUG}) $instance"
    }
}
