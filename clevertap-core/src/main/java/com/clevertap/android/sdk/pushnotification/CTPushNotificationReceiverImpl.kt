package com.clevertap.android.sdk.pushnotification

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils

/** Logic of the Java [CTPushNotificationReceiver], which stays Java so both 8.x Kotlin override styles compile. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CTPushNotificationReceiverImpl {

    @JvmStatic
    fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) {
            return
        }
        handleClick(context, intent)
    }

    private fun handleClick(context: Context, intent: Intent) {
        try {
            val extras = intent.extras ?: return

            val launchIntent =
                if (extras.containsKey(Constants.DEEP_LINK_KEY)) {
                    Intent(Intent.ACTION_VIEW, Uri.parse(intent.getStringExtra(Constants.DEEP_LINK_KEY))).also {
                        Utils.setPackageNameFromResolveInfoList(context, it)
                    }
                } else {
                    context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
                }

            CleverTapAPI.handleNotificationClicked(context, extras)

            launchIntent.flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

            launchIntent.putExtras(extras)

            // to prevent calling of pushNotificationClickedEvent(extras) in ActivityLifecycleCallback
            launchIntent.putExtra(Constants.WZRK_FROM_KEY, Constants.WZRK_FROM)

            if (
                /*VERSION.SDK_INT < VERSION_CODES.S && */ extras.containsKey(Constants.CLOSE_SYSTEM_DIALOGS) &&
                    extras.getBoolean(Constants.CLOSE_SYSTEM_DIALOGS)
            ) {
                context.sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
            }

            context.startActivity(launchIntent)

            Logger.d("CTPushNotificationReceiver: handled notification: $extras")
        } catch (t: Throwable) {
            Logger.v("CTPushNotificationReceiver: error handling notification", t)
        }
    }
}
