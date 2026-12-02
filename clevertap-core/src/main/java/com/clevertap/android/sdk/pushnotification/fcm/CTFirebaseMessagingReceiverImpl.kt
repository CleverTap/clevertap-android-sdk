package com.clevertap.android.sdk.pushnotification.fcm

import android.annotation.SuppressLint
import android.content.BroadcastReceiver.PendingResult
import android.content.Context
import android.content.Intent
import android.os.CountDownTimer
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.flushPushImpressionsOnPostAsyncSafely
import com.clevertap.android.sdk.pushnotification.PushNotificationUtil.buildPushNotificationRenderedListenerKey
import com.clevertap.android.sdk.pushnotification.PushNotificationUtil.getAccountIdFromNotificationBundle
import com.clevertap.android.sdk.pushnotification.PushNotificationUtil.getPushIdFromNotificationBundle
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit

/**
 * Logic and per-broadcast state of the Java [CTFirebaseMessagingReceiver], which stays Java so both 8.x Kotlin override
 * styles compile. The receiver passes itself to [onReceive] on every call (not at construction), so
 * [CTFirebaseMessagingReceiver.goAsync] and the rendered-listener registration act on the instance the OS called.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTFirebaseMessagingReceiverImpl {

    private var countDownTimer: CountDownTimer? = null

    private var key = ""

    private var isPRFinished = false

    private var pendingResult: PendingResult? = null

    private var start: Long = 0

    /** Callback when notification is rendered by core sdk. */
    @SuppressLint("RestrictedApi")
    fun onNotificationRendered() {
        Logger.v(
            TAG,
            "push impression sent successfully by core, i should inform OS to kill receiver. my callback key is $key",
        )
        finishReceiverAndCancelTimer("push impression sent successfully by core")
    }

    /**
     * This will finish [PendingResult] to signal OS that we are done with our work and OS can kill App process.
     *
     * @param from name of the caller
     */
    private fun finishReceiverAndCancelTimer(from: String) {
        try {
            Logger.v(TAG, "got a signal to kill receiver and timer because $from")

            if (key.trim().isNotEmpty()) {
                CleverTapAPI.removeNotificationRenderedListener(key)
            }

            val end = System.nanoTime()
            val result = pendingResult
            if (result != null && !isPRFinished) {

                Logger.v(TAG, "informing OS to kill receiver...")

                result.finish()
                isPRFinished = true

                // rendered before timer can finish, so cancel now
                countDownTimer?.cancel()

                Logger.v(TAG, "informed OS to kill receiver...")
                Logger.v(TAG, "receiver was alive for ${TimeUnit.NANOSECONDS.toSeconds(end - start)} seconds")
            } else {
                Logger.v(
                    TAG,
                    "have already informed OS to kill receiver, can not inform again else OS will get angry :-O",
                )
            }
        } catch (e: Exception) {
            Logger.d(TAG, "Error finishing receiver and canceling timer", e)
        }
    }

    @SuppressLint("RestrictedApi")
    fun onReceive(receiver: CTFirebaseMessagingReceiver, context: Context?, intent: Intent?) {
        start = System.nanoTime()

        Logger.d(TAG, "received a message from Firebase")
        if (context == null || intent == null) {
            return
        }

        val remoteMessage = RemoteMessage(intent.extras)
        val messageBundle = FcmNotificationParser().toBundle(remoteMessage) ?: return

        if (remoteMessage.priority != RemoteMessage.PRIORITY_NORMAL) {
            Logger.d(TAG, "returning from CTRM because message priority is not normal")
            return
        }

        /*
         Configurable time, required to render push and send impressions
        */
        val receiverLifeSpan = messageBundle.getString("ctrmt", "4500").toLong()

        pendingResult = receiver.goAsync()

        val notificationInfo = CleverTapAPI.getNotificationInfo(messageBundle)

        if (!notificationInfo.fromCleverTap) {
            Logger.v(TAG, "Notification payload is not from CleverTap.")
            finishReceiverAndCancelTimer("push is not from CleverTap.")
            return
        }

        if (!Utils.isRenderFallback(remoteMessage, context)) {
            Logger.v(TAG, "Notification payload does not have a fallback key.")
            finishReceiverAndCancelTimer("isRenderFallback is false")
            return
        }

        key =
            buildPushNotificationRenderedListenerKey(
                getAccountIdFromNotificationBundle(messageBundle),
                getPushIdFromNotificationBundle(messageBundle),
            )
        CleverTapAPI.addNotificationRenderedListener(key, receiver)

        val timer =
            object : CountDownTimer(receiverLifeSpan, COUNTDOWN_INTERVAL_MS) {
                override fun onFinish() {
                    finishReceiverAndCancelTimer("receiver life time is expired")
                }

                override fun onTick(millisUntilFinished: Long) {
                    // NO-OP
                }
            }
        countDownTimer = timer
        timer.start()

        Thread {
            try {
                CleverTapAPI.getGlobalInstance(context, getAccountIdFromNotificationBundle(messageBundle))
                    ?.flushPushImpressionsOnPostAsyncSafely(
                        "$TAG#flushQueueSync",
                        Constants.D_SRC_PI_R,
                        context,
                    )
                // We are done flushing events
            } catch (e: Exception) {
                Logger.d(TAG, "Failed executing CTRM flushQueueSync thread.", e)
            } finally {
                finishReceiverAndCancelTimer("flush from receiver is done!")
            }
        }
            .start()
    }

    private companion object {

        private const val TAG = "CTRM"
        private const val COUNTDOWN_INTERVAL_MS = 1000L
    }
}
