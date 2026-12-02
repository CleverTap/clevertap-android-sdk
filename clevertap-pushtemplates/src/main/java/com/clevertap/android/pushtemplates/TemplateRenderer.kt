@file:Suppress("DEPRECATION", "DiscouragedApi")

package com.clevertap.android.pushtemplates

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.os.Bundle
import androidx.annotation.RestrictTo
import androidx.core.app.NotificationCompat.Builder
import androidx.core.net.toUri
import com.clevertap.android.pushtemplates.PTConstants.PT_COLLAPSE_KEY
import com.clevertap.android.pushtemplates.PTConstants.PT_ID
import com.clevertap.android.pushtemplates.PTConstants.PT_JSON
import com.clevertap.android.pushtemplates.PTConstants.PT_META_CLR_DEFAULTS
import com.clevertap.android.pushtemplates.PTConstants.PT_MSG
import com.clevertap.android.pushtemplates.PTConstants.PT_NOTIF_ICON
import com.clevertap.android.pushtemplates.PTConstants.PT_SMALL_ICON_COLOUR
import com.clevertap.android.pushtemplates.PTConstants.PT_TIMER_MIN_THRESHOLD
import com.clevertap.android.pushtemplates.PTConstants.PT_TITLE
import com.clevertap.android.pushtemplates.TemplateDataFactory.getActions
import com.clevertap.android.pushtemplates.TemplateDataFactory.toBasicTemplateData
import com.clevertap.android.pushtemplates.TemplateDataFactory.toTerminalBasicTemplateData
import com.clevertap.android.pushtemplates.content.FiveIconBigContentView
import com.clevertap.android.pushtemplates.content.FiveIconSmallContentView
import com.clevertap.android.pushtemplates.handlers.CancelTemplateHandler
import com.clevertap.android.pushtemplates.handlers.TimerTemplateHandler
import com.clevertap.android.pushtemplates.media.TemplateMediaManager
import com.clevertap.android.pushtemplates.media.TemplateRepository
import com.clevertap.android.pushtemplates.styles.AutoCarouselStyle
import com.clevertap.android.pushtemplates.styles.BasicStyle
import com.clevertap.android.pushtemplates.styles.FiveIconStyle
import com.clevertap.android.pushtemplates.styles.IconsStyle
import com.clevertap.android.pushtemplates.styles.InputBoxStyle
import com.clevertap.android.pushtemplates.styles.ManualCarouselStyle
import com.clevertap.android.pushtemplates.styles.ProductDisplayStyle
import com.clevertap.android.pushtemplates.styles.ProgressStyle
import com.clevertap.android.pushtemplates.styles.RatingStyle
import com.clevertap.android.pushtemplates.styles.TimerStyle
import com.clevertap.android.pushtemplates.styles.VerticalImageStyle
import com.clevertap.android.pushtemplates.styles.ZeroBezelStyle
import com.clevertap.android.pushtemplates.validators.ValidatorFactory
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Constants.NOTIF_MSG
import com.clevertap.android.sdk.Constants.NOTIF_TITLE
import com.clevertap.android.sdk.Constants.WZRK_COLOR
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.ManifestInfo
import com.clevertap.android.sdk.interfaces.AudibleNotification
import com.clevertap.android.sdk.pushnotification.CTNotificationIntentService
import com.clevertap.android.sdk.pushnotification.INotificationRenderer
import com.clevertap.android.sdk.pushnotification.PushNotificationHandler
import java.util.Random
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "TemplateRenderer"

/** Length of a sound file extension (".mp3", ".ogg", ".wav") stripped to get the raw resource name. */
private const val SOUND_FILE_EXTENSION_LENGTH = 4

/**
 * The [INotificationRenderer] that builds Push Template notifications from a push payload.
 * [PushTemplateNotificationHandler] uses it for the pushes it receives; it can also be passed to
 * `CleverTapAPI.renderPushNotification`.
 */
public class TemplateRenderer
@JvmOverloads
constructor(
    context: Context,
    private val extras: Bundle,
    internal val config: CleverTapInstanceConfig? = null,
) : INotificationRenderer, AudibleNotification {
    internal val templateMediaManager: TemplateMediaManager by lazy {
        TemplateMediaManager(templateRepository = TemplateRepository(context, config))
    }
    internal var smallIcon = 0
    internal var smallIconBitmap: Bitmap? = null
    internal var smallIconColour: String? = null

    internal var actionButtons = emptyList<ActionButton>()
    internal val actionButtonPendingIntents = mutableMapOf<String, PendingIntent>()
    internal var notificationId: Int = -1 // Creates a instance field for access in ContentViews->PendingIntentFactory

    /** Push Templates log levels, for [debugLevel]. */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    internal enum class LogLevel(private val value: Int) {
        @Suppress("unused") OFF(-1),
        INFO(0),
        DEBUG(2),
        VERBOSE(3);

        /**
         * Returns the integer value of this level: -1 ([OFF]), 0 ([INFO]), 2 ([DEBUG]) or 3 ([VERBOSE]).
         *
         * @return the integer value
         */
        fun intValue(): Int {
            return value
        }
    }

    init {
        // Parse JSON early to ensure small_icon_colour, title and message can be accessed
        val ptJson = extras.getString(PT_JSON)
        var newExtras: Bundle? = null
        try {
            if (ptJson.isNotNullAndEmpty()) {
                newExtras = Utils.fromJson(JSONObject(ptJson))
            }
        } catch (e: JSONException) {
            PTLog.verbose("Failed to parse push template JSON", e)
        }
        if (newExtras != null) {
            extras.putAll(newExtras)
        }
    }

    override fun getMessage(extras: Bundle): String? {
        return this.extras.getString(PT_MSG).takeUnless { it.isNullOrEmpty() } ?: extras.getString(NOTIF_MSG)
    }

    override fun getTitle(extras: Bundle, context: Context): String? {
        return this.extras.getString(PT_TITLE).takeUnless { it.isNullOrEmpty() } ?: extras.getString(NOTIF_TITLE)
    }

    override fun renderNotification(
        extras: Bundle,
        context: Context,
        nb: Builder,
        config: CleverTapInstanceConfig,
        notificationId: Int,
    ): Builder? {
        this.notificationId = notificationId

        val id = extras.getString(PT_ID)
        if (id == null) {
            PTLog.verbose("Template ID not provided. Cannot create the notification")
            return null
        }
        val templateType = TemplateType.fromString(id)

        val altTextDefault = context.getString(R.string.pt_big_image_alt)

        val templateData =
            TemplateDataFactory.createTemplateData(
                templateType = templateType,
                extras = extras,
                isDarkMode = Utils.isDarkMode(context),
                defaultAltText = altTextDefault,
            ) {
                Utils.getNotificationIds(context)
            }

        this.actionButtons =
            getActionButtons(
                context = context,
                extras = extras,
                notificationId = notificationId,
                actions = templateData?.getActions(),
            )
        val templateBuilder: Builder? =
            when (templateData) {
                is BasicTemplateData ->
                    templateData.buildIfValid {
                        BasicStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                    }

                is AutoCarouselTemplateData ->
                    templateData.buildIfValid {
                        AutoCarouselStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                    }

                is ManualCarouselTemplateData ->
                    templateData.buildIfValid {
                        ManualCarouselStyle(it, this, extras).builderFromStyle(context, extras, notificationId, nb)
                    }

                is RatingTemplateData ->
                    templateData.buildIfValid {
                        RatingStyle(it, this, extras).builderFromStyle(context, extras, notificationId, nb)
                    }

                is FiveIconsTemplateData -> {
                    ValidatorFactory.getValidator(templateData)?.let { validator ->
                        if (validator.validate()) {
                            val fiveIconStyle = FiveIconStyle(templateData, this, extras)
                            val fiveIconNotificationBuilder =
                                fiveIconStyle.builderFromStyle(
                                    context,
                                    extras,
                                    notificationId,
                                    nb,
                                )

                            /**
                             * If most icon bitmaps fail to load, gracefully fall back to a basic title/message
                             * notification instead of suppressing the notification.
                             */
                            if (
                                (fiveIconStyle.fiveIconSmallContentView as FiveIconSmallContentView)
                                    .getUnloadedFiveIconsCount() > 2 ||
                                    (fiveIconStyle.fiveIconBigContentView as FiveIconBigContentView)
                                        .getUnloadedFiveIconsCount() > 2
                            ) {
                                PTLog.debug(
                                    "More than 2 images were not retrieved in 5CTA Notification, reverting to basic template.",
                                )
                                buildBasicFallback(
                                    basicTemplateData = templateData.toBasicTemplateData(),
                                    context = context,
                                    extras = extras,
                                    notificationId = notificationId,
                                    nb = nb,
                                )
                            } else {
                                fiveIconNotificationBuilder
                            }
                        } else {
                            PTLog.debug("Five Icons template validation failed, reverting to basic template.")
                            buildBasicFallback(
                                basicTemplateData = templateData.toBasicTemplateData(),
                                context = context,
                                extras = extras,
                                notificationId = notificationId,
                                nb = nb,
                            )
                        }
                    }
                }

                is IconsTemplateData -> {
                    ValidatorFactory.getValidator(templateData)?.let { validator ->
                        if (validator.validate()) {
                            val iconsStyle = IconsStyle(templateData, this, extras)
                            val iconsNotificationBuilder =
                                iconsStyle.builderFromStyle(
                                    context,
                                    extras,
                                    notificationId,
                                    nb,
                                )

                            /**
                             * If most icon bitmaps fail to load, gracefully fall back to a basic title/message
                             * notification instead of suppressing the notification.
                             */
                            if (
                                iconsStyle.iconsSmallContentView.unloadedIconsCount > 2 ||
                                    iconsStyle.iconsBigContentView.unloadedIconsCount > 2
                            ) {
                                PTLog.debug(
                                    "More than 2 images were not retrieved in Icons Template Notification, " +
                                        "reverting to basic template.",
                                )
                                buildBasicFallback(
                                    basicTemplateData = templateData.toBasicTemplateData(),
                                    context = context,
                                    extras = extras,
                                    notificationId = notificationId,
                                    nb = nb,
                                )
                            } else {
                                iconsNotificationBuilder
                            }
                        } else {
                            PTLog.debug("Icons template validation failed, reverting to basic template.")
                            buildBasicFallback(
                                basicTemplateData = templateData.toBasicTemplateData(),
                                context = context,
                                extras = extras,
                                notificationId = notificationId,
                                nb = nb,
                            )
                        }
                    }
                }

                is ProductTemplateData ->
                    templateData.buildIfValid {
                        ProductDisplayStyle(it, this, extras).builderFromStyle(context, extras, notificationId, nb)
                    }

                is ZeroBezelTemplateData ->
                    templateData.buildIfValid {
                        ZeroBezelStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                    }

                is TimerTemplateData ->
                    when {
                        VERSION.SDK_INT < VERSION_CODES.O -> {
                            PTLog.debug(
                                "Push Templates SDK supports Timer Notifications only on or above Android Oreo, reverting to basic template",
                            )
                            templateData.toBasicTemplateData().buildIfValid {
                                BasicStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                            }
                        }
                        templateData.baseContent.notificationBehavior.dismissAfter == null &&
                            !templateData.renderTerminal -> {
                            PTLog.debug(
                                "Timer already expired and renderTerminal is configured as false. Skipping notification",
                            )
                            null
                        }
                        templateData.baseContent.notificationBehavior.dismissAfter == null -> {
                            PTLog.debug(
                                "Timer end value lesser than threshold (${PT_TIMER_MIN_THRESHOLD} seconds), rendering basic template with terminal content",
                            )
                            templateData.toTerminalBasicTemplateData().buildIfValid {
                                BasicStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                            }
                        }
                        else -> {
                            templateData.buildIfValid {
                                if (it.renderTerminal) {
                                    TimerTemplateHandler.scheduleTimer(
                                        context = context,
                                        extras = extras,
                                        notificationId = notificationId,
                                        delay = it.baseContent.notificationBehavior.dismissAfter,
                                        data = it,
                                        config = config,
                                    )
                                }
                                TimerStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                            }
                        }
                    }

                is InputBoxTemplateData ->
                    templateData.buildIfValid {
                        InputBoxStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                    }

                is VerticalImageTemplateData ->
                    templateData.buildIfValid {
                        VerticalImageStyle(it, this, extras).builderFromStyle(context, extras, notificationId, nb)
                    }

                is ProgressTemplateData ->
                    templateData.buildIfValid {
                        // Progress-centric Live Update. Rendered by the specialized ProgressStyle (native
                        // NotificationCompat.ProgressStyle on 16+, segmented RemoteViews fallback below) — the
                        // one style that does NOT extend the RemoteViews-based Style base, because its native
                        // tier is a base style with no custom RemoteViews (which is what allows promotion).
                        ProgressStyle(it, this).builderFromStyle(context, extras, notificationId, nb)
                    }

                is CancelTemplateData -> {
                    CancelTemplateHandler.renderCancelNotification(context, templateData)
                    null
                }

                else -> {
                    PTLog.verbose("operation not defined!")
                    null
                }
            }

        templateMediaManager.clearCaches()
        return templateBuilder
    }

    private fun <T : TemplateData> T.buildIfValid(builder: (T) -> Builder?): Builder? =
        ValidatorFactory.getValidator(this)?.takeIf { it.validate() }?.let { builder(this) }

    private fun buildBasicFallback(
        basicTemplateData: BasicTemplateData,
        context: Context,
        extras: Bundle,
        notificationId: Int,
        nb: Builder,
    ): Builder? =
        basicTemplateData.buildIfValid { BasicStyle(it, this).builderFromStyle(context, extras, notificationId, nb) }
            ?: run {
                PTLog.debug(
                    "Five Icons fallback to basic template also failed validation. Notification will be suppressed.",
                )
                null
            }

    override fun setSmallIcon(smallIcon: Int, context: Context) {
        this.smallIcon = smallIcon
        this.smallIconColour =
            Utils.getDarkModeAdaptiveColor(extras, Utils.isDarkMode(context), PT_SMALL_ICON_COLOUR)
                ?: extras.getString(WZRK_COLOR)

        try {
            this.smallIconBitmap =
                Utils.setBitMapColour(
                    context = context,
                    resourceID = smallIcon,
                    clr = this.smallIconColour,
                    defaultClr = PT_META_CLR_DEFAULTS,
                )
        } catch (_: NullPointerException) {
            PTLog.debug("NPE while setting small icon color")
        }
    }

    override fun getActionButtonIconKey(): String {
        return PT_NOTIF_ICON
    }

    override fun getCollapseKey(extras: Bundle): Any? {
        return extras.getString(PT_COLLAPSE_KEY) ?: extras.getString(Constants.WZRK_COLLAPSE)
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    override fun setSound(
        context: Context,
        extras: Bundle,
        nb: Builder,
        config: CleverTapInstanceConfig,
    ): Builder {
        try {
            if (extras.containsKey(Constants.WZRK_SOUND)) {
                var soundUri: Uri? = null
                val soundString = extras.getString(Constants.WZRK_SOUND)
                val isDefaultSoundEnabled = soundString == null && extras.getBoolean(Constants.WZRK_SOUND, false)
                if (isDefaultSoundEnabled) {
                    soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                } else if (soundString != null) {
                    var s = soundString
                    if (s == "true") {
                        soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    } else if (s.isNotEmpty()) {
                        if (s.contains(".mp3") || s.contains(".ogg") || s.contains(".wav")) {
                            s = s.substring(0, s.length - SOUND_FILE_EXTENSION_LENGTH)
                        }
                        soundUri =
                            Uri.parse(
                                ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + context.packageName + "/raw/" + s,
                            )
                    }
                }
                if (soundUri != null) {
                    nb.setSound(soundUri)
                }
            }
        } catch (t: Throwable) {
            config.logger.debug(config.accountId, "Could not process sound parameter", t)
        }
        return nb
    }

    override fun setActionButtons(
        context: Context?,
        extras: Bundle?,
        notificationId: Int,
        nb: Builder,
        actions: JSONArray?,
    ): Builder {
        actionButtons.forEach { button ->
            val pendingIntent = actionButtonPendingIntents[button.id]
            if (pendingIntent != null) {
                nb.addAction(button.icon, button.label, pendingIntent)
            }
        }
        return nb
    }

    internal fun getActionButtons(
        context: Context,
        extras: Bundle,
        notificationId: Int,
        actions: JSONArray?,
    ): List<ActionButton> {
        val actionButtons = mutableListOf<ActionButton>()
        if (actions != null && actions.length() > 0) {
            for (i in 0 until actions.length()) {
                try {
                    val action = actions.getJSONObject(i)
                    val label = action.optString("l")
                    val ico = action.optString(getActionButtonIconKey())
                    val id = action.optString("id")

                    if (label.isEmpty() || id.isEmpty()) {
                        Logger.d(TAG, "not adding push notification action: action label or id missing")
                        continue
                    }
                    var icon = 0
                    if (ico.isNotEmpty()) {
                        try {
                            icon = context.resources.getIdentifier(ico, "drawable", context.packageName)
                        } catch (t: Throwable) {
                            Logger.d(TAG, "unable to add notification action icon: ", t)
                        }
                    }

                    // Create the button object
                    val button = ActionButton(id, label, icon)
                    actionButtons.add(button)

                    // Create and store the pendingIntent
                    val pendingIntent = createActionButtonPendingIntent(context, action, extras, notificationId)
                    if (pendingIntent != null) {
                        actionButtonPendingIntents[id] = pendingIntent
                    }
                } catch (t: Throwable) {
                    Logger.d(TAG, "error adding notification action : ", t)
                }
            }
        }
        return actionButtons
    }

    private fun createActionButtonPendingIntent(
        context: Context,
        action: JSONObject,
        extras: Bundle,
        notificationId: Int,
    ): PendingIntent? {
        try {
            // Extract necessary properties from the action
            val dl = action.optString("dl")
            val id = action.optString("id")
            val autoCancel = action.optBoolean("ac", true)

            // Determine if the intent should be sent to CTIntentService
            val intentServiceName = ManifestInfo.getInstance(context).intentServiceName
            var clazz: Class<*>? = null
            if (intentServiceName != null) {
                try {
                    clazz = Class.forName(intentServiceName)
                } catch (_: ClassNotFoundException) {
                    try {
                        clazz = Class.forName("com.clevertap.android.sdk.pushnotification.CTNotificationIntentService")
                    } catch (_: ClassNotFoundException) {
                        Logger.d(TAG, "No Intent Service found")
                    }
                }
            } else {
                try {
                    clazz = Class.forName("com.clevertap.android.sdk.pushnotification.CTNotificationIntentService")
                } catch (_: ClassNotFoundException) {
                    Logger.d(TAG, "No Intent Service found")
                }
            }
            val isCTIntentServiceAvailable = com.clevertap.android.sdk.Utils.isServiceAvailable(context, clazz)

            var sendToCTIntentService = (VERSION.SDK_INT < VERSION_CODES.S && autoCancel && isCTIntentServiceAvailable)
            val dismissOnClick = extras.getString("pt_dismiss_on_click")

            /** Send to CTIntentService in case (OS >= S) and notif is for Push templates with remind action */
            if (
                !sendToCTIntentService &&
                    PushNotificationHandler.isForPushTemplates(extras) &&
                    id.contains("remind") &&
                    dismissOnClick != null &&
                    dismissOnClick.equals("true", ignoreCase = true) &&
                    autoCancel &&
                    isCTIntentServiceAvailable
            ) {
                sendToCTIntentService = true
            }

            /**
             * Send to CTIntentService in case (OS >= S) and notif is for Push templates with pt_dismiss_on_click true
             */
            if (
                !sendToCTIntentService &&
                    PushNotificationHandler.isForPushTemplates(extras) &&
                    dismissOnClick != null &&
                    dismissOnClick.equals("true", ignoreCase = true) &&
                    autoCancel &&
                    isCTIntentServiceAvailable
            ) {
                sendToCTIntentService = true
            }

            // Create the appropriate intent
            val actionLaunchIntent =
                if (sendToCTIntentService) {
                    Intent(CTNotificationIntentService.MAIN_ACTION).apply {
                        setPackage(context.packageName)
                        putExtra(
                            Constants.KEY_CT_TYPE,
                            CTNotificationIntentService.TYPE_BUTTON_CLICK,
                        )
                        if (dl.isNotEmpty()) {
                            putExtra("dl", dl)
                        }
                    }
                } else {
                    if (dl.isNotEmpty()) {
                        Intent(Intent.ACTION_VIEW, dl.toUri()).also {
                            Utils.setPackageNameFromResolveInfoList(context, it)
                        }
                    } else {
                        context.packageManager.getLaunchIntentForPackage(context.packageName)
                    }
                }

            // Configure intent extras
            if (actionLaunchIntent != null) {
                actionLaunchIntent.putExtras(extras)
                actionLaunchIntent.removeExtra(Constants.WZRK_ACTIONS)
                actionLaunchIntent.putExtra("actionId", id)
                actionLaunchIntent.putExtra("autoCancel", autoCancel)
                actionLaunchIntent.putExtra("wzrk_c2a", id)
                actionLaunchIntent.putExtra("notificationId", notificationId)
                actionLaunchIntent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } else {
                return null
            }

            // Create and return the PendingIntent
            val requestCode = Random().nextInt()
            var flagsActionLaunchPendingIntent = PendingIntent.FLAG_UPDATE_CURRENT
            flagsActionLaunchPendingIntent = flagsActionLaunchPendingIntent or PendingIntent.FLAG_IMMUTABLE

            return if (sendToCTIntentService) {
                PendingIntent.getService(
                    context,
                    requestCode,
                    actionLaunchIntent,
                    flagsActionLaunchPendingIntent,
                )
            } else {
                PendingIntent.getActivity(
                    context,
                    requestCode,
                    actionLaunchIntent,
                    flagsActionLaunchPendingIntent,
                    null,
                )
            }
        } catch (t: Throwable) {
            Logger.d(TAG, "error creating pending intent for action button: ", t)
            return null
        }
    }

    public companion object {
        /**
         * The log level for PushTemplates. Messages are logged to logcat under the tag `PTLog`. -1 disables logging, 0
         * (the default) shows minimal integration logs, 2 adds debug output and 3 adds verbose output.
         */
        @JvmStatic public var debugLevel: Int = LogLevel.INFO.intValue()
    }
}
