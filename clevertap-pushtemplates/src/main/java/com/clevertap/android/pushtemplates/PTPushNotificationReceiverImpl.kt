package com.clevertap.android.pushtemplates

import android.content.Context
import android.content.Intent
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.task.CTExecutorFactory

/**
 * Logic of the Java [PTPushNotificationReceiver], which stays Java so both 8.x Kotlin override styles compile. The
 * receiver calls [removeMissingDeepLink], then its `super.onReceive`, then [cleanUpFiles].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object PTPushNotificationReceiverImpl {

    private const val CLEAN_UP_FAILED = "Couldn't clean up images and/or couldn't delete silent notification channel: "

    /** Removes the deeplink key from bundle if deepLink is not present and launch activity. */
    @JvmStatic
    fun removeMissingDeepLink(intent: Intent) {
        if (intent.getStringExtra(Constants.DEEP_LINK_KEY) == null) {
            intent.removeExtra(Constants.DEEP_LINK_KEY)
        }
    }

    /** Deletes the template's downloaded images and its silent notification channel in the background. */
    @JvmStatic
    fun cleanUpFiles(context: Context, intent: Intent) {
        val extras = intent.extras ?: return
        val cleverTapAPI = CleverTapAPI.getGlobalInstance(context, extras.getString(Constants.WZRK_ACCT_ID_KEY))
        if (cleverTapAPI == null) {
            PTLog.verbose("clevertap instance is null, not running PTPushNotificationReceiver#cleanUpFiles")
            return
        }

        try {
            val config = cleverTapAPI.getInstanceConfig()
            val task = CTExecutorFactory.executors(config).postAsyncSafelyTask<Void?>()
            task.execute("PTPushNotificationReceiver#cleanUpFiles") {
                try {
                    Utils.deleteImageFromStorage(context, intent)
                    Utils.deleteSilentNotificationChannel(context)
                } catch (t: Throwable) {
                    PTLog.verbose("$CLEAN_UP_FAILED${t.localizedMessage}")
                }
                null
            }
        } catch (e: Exception) {
            PTLog.verbose("$CLEAN_UP_FAILED${e.localizedMessage}")
        }
    }
}
