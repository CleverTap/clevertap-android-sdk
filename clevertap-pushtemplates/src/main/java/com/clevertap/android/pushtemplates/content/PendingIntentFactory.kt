package com.clevertap.android.pushtemplates.content

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.os.Bundle
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.PTConstants.KEY_CLICKED_STAR
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.PTPushNotificationReceiver
import com.clevertap.android.pushtemplates.PushTemplateReceiver
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.pushnotification.CTNotificationIntentService
import com.clevertap.android.sdk.pushnotification.LaunchPendingIntentFactory
import java.util.Random

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val BASIC_CONTENT_PENDING_INTENT = 1
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val AUTO_CAROUSEL_CONTENT_PENDING_INTENT = 2
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val MANUAL_CAROUSEL_CONTENT_PENDING_INTENT = 3
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val MANUAL_CAROUSEL_RIGHT_ARROW_PENDING_INTENT = 4
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val MANUAL_CAROUSEL_LEFT_ARROW_PENDING_INTENT = 5
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val MANUAL_CAROUSEL_DISMISS_PENDING_INTENT = 6
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CONTENT_PENDING_INTENT = 7
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CLICK1_PENDING_INTENT = 8
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CLICK2_PENDING_INTENT = 9
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CLICK3_PENDING_INTENT = 10
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CLICK4_PENDING_INTENT = 11
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val RATING_CLICK5_PENDING_INTENT = 12
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val FIVE_ICON_CONTENT_PENDING_INTENT = 13
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PRODUCT_DISPLAY_CONTENT_PENDING_INTENT = 20
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PRODUCT_DISPLAY_DL1_PENDING_INTENT = 21
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PRODUCT_DISPLAY_DL2_PENDING_INTENT = 22
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PRODUCT_DISPLAY_DL3_PENDING_INTENT = 23
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PRODUCT_DISPLAY_DISMISS_PENDING_INTENT = 28
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val ZERO_BEZEL_CONTENT_PENDING_INTENT = 29
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val TIMER_CONTENT_PENDING_INTENT = 30
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val INPUT_BOX_CONTENT_PENDING_INTENT = 31
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val INPUT_BOX_REPLY_PENDING_INTENT = 32
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val VERTICAL_IMAGE_CONTENT_PENDING_INTENT = 33
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val VERTICAL_IMAGE_BUTTON_PENDING_INTENT = 34
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP) internal const val PROGRESS_CONTENT_PENDING_INTENT = 35

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object PendingIntentFactory {

    var launchIntent: Intent? = null

    @JvmStatic
    fun setPendingIntent(
        context: Context,
        notificationId: Int,
        extras: Bundle,
        launchIntent: Intent?,
        requestCode: Int,
    ): PendingIntent {
        val dl = extras[Constants.DEEP_LINK_KEY]
        extras.putInt(PTConstants.PT_NOTIF_ID, notificationId)
        if (dl != null) {
            extras.putBoolean(PTConstants.DEFAULT_DL, true)
        }

        if (launchIntent == null) {
            /** To support Android 12 trampoline restriction return activity pending intent */
            // Null only when the app has no launch intent; this threw before the Kotlin migration too
            // (implicit platform-type null check), so keep failing the same way.
            return LaunchPendingIntentFactory.getActivityIntent(extras, context)!!
        } else {
            launchIntent.putExtras(extras)
            launchIntent.removeExtra(Constants.WZRK_ACTIONS)
            launchIntent.putExtra(Constants.WZRK_FROM_KEY, Constants.WZRK_FROM)
            launchIntent.flags =
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            var flagsLaunchPendingIntent = PendingIntent.FLAG_UPDATE_CURRENT
            flagsLaunchPendingIntent =
                flagsLaunchPendingIntent or
                    if (launchIntent.hasExtra(PTConstants.PT_INPUT_FEEDBACK)) {
                        //  PendingIntents attached to actions with remote inputs must be mutable
                        PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_IMMUTABLE
                    }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                launchIntent,
                flagsLaunchPendingIntent,
            )
        }
    }

    @JvmStatic
    fun setDismissIntent(context: Context, extras: Bundle, intent: Intent): PendingIntent {
        intent.putExtras(extras)
        intent.putExtra(PTConstants.PT_DISMISS_INTENT, true)

        var flagsLaunchPendingIntent = PendingIntent.FLAG_CANCEL_CURRENT
        flagsLaunchPendingIntent = flagsLaunchPendingIntent or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(
            context,
            Random().nextInt(),
            intent,
            flagsLaunchPendingIntent,
        )
    }

    /** Improved version that uses specific parameters instead of entire TemplateData */
    @JvmStatic
    @JvmOverloads
    fun getPendingIntent(
        context: Context,
        notificationId: Int,
        extras: Bundle,
        isLauncher: Boolean,
        identifier: Int,
        deepLink: String? = null,
        inputFeedback: String? = null,
        inputAutoOpen: String? = null,
        config: CleverTapInstanceConfig? = null,
    ): PendingIntent? {

        launchIntent = null // reset to null or else last value will get retain
        if (isLauncher && VERSION.SDK_INT < VERSION_CODES.S) {
            launchIntent = Intent(context, PTPushNotificationReceiver::class.java)
        } else if (!isLauncher) {
            launchIntent = Intent(context, PushTemplateReceiver::class.java)
        }

        var flagsLaunchPendingIntent = 0
        flagsLaunchPendingIntent = flagsLaunchPendingIntent or PendingIntent.FLAG_IMMUTABLE

        val requestCode = Random().nextInt()
        when (identifier) {
            BASIC_CONTENT_PENDING_INTENT,
            AUTO_CAROUSEL_CONTENT_PENDING_INTENT,
            MANUAL_CAROUSEL_CONTENT_PENDING_INTENT,
            ZERO_BEZEL_CONTENT_PENDING_INTENT,
            TIMER_CONTENT_PENDING_INTENT,
            PRODUCT_DISPLAY_CONTENT_PENDING_INTENT,
            INPUT_BOX_CONTENT_PENDING_INTENT,
            VERTICAL_IMAGE_CONTENT_PENDING_INTENT,
            PROGRESS_CONTENT_PENDING_INTENT -> {
                return if (deepLink != null) {
                    extras.putString(Constants.DEEP_LINK_KEY, deepLink)
                    setPendingIntent(
                        context,
                        notificationId,
                        extras,
                        launchIntent,
                        requestCode,
                    )
                } else {
                    if (extras[Constants.DEEP_LINK_KEY] == null) {
                        extras.putString(Constants.DEEP_LINK_KEY, null)
                    }
                    setPendingIntent(context, notificationId, extras, launchIntent, requestCode)
                }
            }

            MANUAL_CAROUSEL_RIGHT_ARROW_PENDING_INTENT -> {
                launchIntent!!.putExtra(PTConstants.PT_RIGHT_SWIPE, true) // fix
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId) // fix
                launchIntent!!.putExtras(extras)

                return setPendingIntent(
                    context,
                    notificationId,
                    extras,
                    launchIntent,
                    requestCode,
                )
            }

            MANUAL_CAROUSEL_LEFT_ARROW_PENDING_INTENT -> {
                launchIntent!!.putExtra(PTConstants.PT_RIGHT_SWIPE, false) // fix
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId) // fix
                launchIntent!!.putExtras(extras)

                return setPendingIntent(
                    context,
                    notificationId,
                    extras,
                    launchIntent,
                    requestCode,
                )
            }

            MANUAL_CAROUSEL_DISMISS_PENDING_INTENT -> {
                val dismissIntent = Intent(context, PushTemplateReceiver::class.java)
                return setDismissIntent(context, extras, dismissIntent)
            }

            RATING_CONTENT_PENDING_INTENT,
            VERTICAL_IMAGE_BUTTON_PENDING_INTENT -> {
                extras.putString(Constants.DEEP_LINK_KEY, deepLink)
                return if (VERSION.SDK_INT < VERSION_CODES.S) {
                    setPendingIntent(
                        context,
                        notificationId,
                        extras,
                        launchIntent,
                        requestCode,
                    )
                } else {
                    LaunchPendingIntentFactory.getActivityIntent(extras, context)
                }
            }

            RATING_CLICK1_PENDING_INTENT,
            RATING_CLICK2_PENDING_INTENT,
            RATING_CLICK3_PENDING_INTENT,
            RATING_CLICK4_PENDING_INTENT,
            RATING_CLICK5_PENDING_INTENT -> {
                val clickedStar = getRatingStarNumber(identifier)
                launchIntent!!.putExtras(extras)
                launchIntent!!.putExtra("click$clickedStar", true)
                launchIntent!!.putExtra(KEY_CLICKED_STAR, clickedStar)
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId)
                launchIntent!!.putExtra("config", config)
                return PendingIntent.getBroadcast(
                    context,
                    extras.getIntArray(PTConstants.KEY_REQUEST_CODES)?.get(clickedStar - 1)!!,
                    launchIntent!!,
                    flagsLaunchPendingIntent,
                )
            }

            FIVE_ICON_CONTENT_PENDING_INTENT -> {
                extras.putString(Constants.DEEP_LINK_KEY, deepLink)
                return setPendingIntent(context, notificationId, extras, launchIntent, requestCode)
            }

            PRODUCT_DISPLAY_DL1_PENDING_INTENT -> {
                launchIntent!!.putExtras(extras)
                launchIntent!!.putExtra(PTConstants.PT_CURRENT_POSITION, 0)
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId)
                launchIntent!!.putExtra(PTConstants.PT_BUY_NOW_DL, deepLink)
                return PendingIntent.getBroadcast(context, requestCode, launchIntent!!, flagsLaunchPendingIntent)
            }

            PRODUCT_DISPLAY_DL2_PENDING_INTENT -> {
                launchIntent!!.putExtras(extras)
                launchIntent!!.putExtra(PTConstants.PT_CURRENT_POSITION, 1)
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId)
                launchIntent!!.putExtra(PTConstants.PT_BUY_NOW_DL, deepLink)
                return PendingIntent.getBroadcast(context, requestCode, launchIntent!!, flagsLaunchPendingIntent)
            }

            PRODUCT_DISPLAY_DL3_PENDING_INTENT -> {
                launchIntent!!.putExtras(extras)
                launchIntent!!.putExtra(PTConstants.PT_CURRENT_POSITION, 2)
                launchIntent!!.putExtra(PTConstants.PT_NOTIF_ID, notificationId)
                launchIntent!!.putExtra(PTConstants.PT_BUY_NOW_DL, deepLink)
                return PendingIntent.getBroadcast(context, requestCode, launchIntent!!, flagsLaunchPendingIntent)
            }

            PRODUCT_DISPLAY_DISMISS_PENDING_INTENT -> {
                val dismissIntent = Intent(context, PushTemplateReceiver::class.java)
                return setDismissIntent(context, extras, dismissIntent)
            }

            INPUT_BOX_REPLY_PENDING_INTENT -> {
                extras.putString(Constants.DEEP_LINK_KEY, deepLink)
                launchIntent!!.putExtra(PTConstants.PT_INPUT_FEEDBACK, inputFeedback)
                launchIntent!!.putExtra(PTConstants.PT_INPUT_AUTO_OPEN, inputAutoOpen)
                launchIntent!!.putExtra("config", config)

                return setPendingIntent(
                    context,
                    notificationId,
                    extras,
                    launchIntent,
                    requestCode,
                )
            }
            else -> throw IllegalArgumentException("invalid pendingIntentType")
        }
    }

    @JvmStatic
    fun getCtaLaunchPendingIntent(context: Context, extras: Bundle, dl: String, notificationId: Int): PendingIntent {
        var clazz: Class<*>? = null
        try {
            clazz = Class.forName("com.clevertap.android.sdk.pushnotification.CTNotificationIntentService")
        } catch (_: ClassNotFoundException) {
            PTLog.debug("No Intent Service found")
        }

        val isCTIntentServiceAvailable = Utils.isServiceAvailable(context, clazz)

        return if (VERSION.SDK_INT < VERSION_CODES.S && isCTIntentServiceAvailable) {
            extras.putBoolean("autoCancel", true)
            extras.putInt(Constants.PT_NOTIF_ID, notificationId)
            launchIntent = Intent(CTNotificationIntentService.MAIN_ACTION)
            launchIntent!!.putExtras(extras)
            launchIntent!!.putExtra("dl", dl)
            launchIntent!!.setPackage(context.packageName)
            launchIntent!!.putExtra(Constants.KEY_CT_TYPE, CTNotificationIntentService.TYPE_BUTTON_CLICK)

            var flagsLaunchPendingIntent = PendingIntent.FLAG_UPDATE_CURRENT
            flagsLaunchPendingIntent = flagsLaunchPendingIntent or PendingIntent.FLAG_IMMUTABLE
            PendingIntent.getService(
                context,
                Random().nextInt(),
                launchIntent!!,
                flagsLaunchPendingIntent,
            )
        } else {
            extras.putString(Constants.DEEP_LINK_KEY, dl)
            // See setPendingIntent: same pre-existing null behaviour.
            LaunchPendingIntentFactory.getActivityIntent(extras, context)!!
        }
    }

    /** This function returns the number(1 to 5) of the concerned star for rating PT based on the identifier. */
    @JvmStatic
    private fun getRatingStarNumber(identifier: Int): Int {
        return when (identifier) {
            RATING_CLICK1_PENDING_INTENT -> 1
            RATING_CLICK2_PENDING_INTENT -> 2
            RATING_CLICK3_PENDING_INTENT -> 3
            RATING_CLICK4_PENDING_INTENT -> 4
            else -> 5
        }
    }
}
