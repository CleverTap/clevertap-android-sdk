package com.clevertap.android.sdk.pushnotification.work

import android.content.Context
import androidx.annotation.RestrictTo
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceStore
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.StorageHelper
import com.clevertap.android.sdk.pushnotification.FcmLiveUpdateTopicSubscriber
import com.clevertap.android.sdk.pushnotification.LiveUpdateBroadcastManager
import com.clevertap.android.sdk.pushnotification.LiveUpdateTopicStore
import com.clevertap.android.sdk.utils.Clock
import java.util.concurrent.TimeUnit

/**
 * Fires at a broadcast Live Update's `dismissal_date` and unsubscribes this install from the run's FCM topic. Opt-in
 * via CleverTapAPI.setLiveUpdateBroadcastUnsubscribeWorkerEnabled, and cleanup only: late pushes are dropped without
 * it. A no-op when the run already closed. Inexact by design (Doze/standby may delay it). It never creates a CleverTap
 * instance, since it may run in a process started just for it.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTLiveUpdateExpiryWork(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val topic = inputData.getString(KEY_TOPIC) ?: return Result.success()
        val accountId = inputData.getString(KEY_ACCOUNT_ID).orEmpty()
        try {
            // Only an instance that already exists: getAvailableInstances would build the default one when none does.
            val manager =
                CleverTapInstanceStore.get(accountId)?.coreState?.pushProviders?.liveUpdateBroadcastManager
                    ?: standaloneManager(accountId)
            manager.expire(topic)
        } catch (t: Throwable) {
            Logger.v(TAG, "Failed to expire Live Update broadcast $topic", t)
        }
        return Result.success()
    }

    /** The topic store and FCM directly, without initializing CleverTap. */
    private fun standaloneManager(accountId: String): LiveUpdateBroadcastManager {
        val logger = Logger(CleverTapAPI.getDebugLevel())
        return LiveUpdateBroadcastManager(
            store =
                LiveUpdateTopicStore(
                    StorageHelper.getPreferences(applicationContext, LiveUpdateTopicStore.PREFS_NAMESPACE),
                ),
            subscriber = FcmLiveUpdateTopicSubscriber(accountId = accountId, logger = logger),
            clock = Clock.SYSTEM,
            accountId = accountId,
            logger = logger,
        )
    }

    companion object {
        private const val TAG = "CTLiveUpdateExpiryWork"
        private const val KEY_TOPIC = "topic"
        private const val KEY_ACCOUNT_ID = "accountId"

        fun schedule(context: Context, topic: String, accountId: String?, delayMillis: Long) {
            try {
                val request =
                    OneTimeWorkRequest.Builder(CTLiveUpdateExpiryWork::class.java)
                        .setInitialDelay(delayMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
                        .setInputData(
                            Data.Builder().putString(KEY_TOPIC, topic).putString(KEY_ACCOUNT_ID, accountId).build(),
                        )
                        .build()
                // Unique per topic: a re-delivered START replaces, not stacks, the expiry.
                // Java accessor, so this also works on WorkManager older than 2.10.
                CTWorkManagerAccessor.getInstance(context)
                    .enqueueUniqueWork(workName(topic), ExistingWorkPolicy.REPLACE, request)
            } catch (t: Throwable) {
                Logger.v(TAG, "Failed to schedule Live Update expiry for $topic", t)
            }
        }

        /** Cancels the job of a run that closed before its `dismissal_date`, so it doesn't wake the app for nothing. */
        fun cancel(context: Context, topic: String) {
            try {
                CTWorkManagerAccessor.getInstance(context).cancelUniqueWork(workName(topic))
            } catch (t: Throwable) {
                Logger.v(TAG, "Failed to cancel Live Update expiry for $topic", t)
            }
        }

        private fun workName(topic: String) = "ct_la_expiry_$topic"
    }
}
