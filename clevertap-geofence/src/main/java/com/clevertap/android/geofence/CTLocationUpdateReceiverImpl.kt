package com.clevertap.android.geofence

import android.content.BroadcastReceiver
import android.content.BroadcastReceiver.PendingResult
import android.content.Context
import android.content.Intent
import androidx.annotation.MainThread
import androidx.annotation.RestrictTo
import com.google.android.gms.location.LocationResult
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Logic of the Java [CTLocationUpdateReceiver], which stays Java so both 8.x Kotlin override styles compile. The
 * receiver passes itself to [onReceive] for [BroadcastReceiver.goAsync].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CTLocationUpdateReceiverImpl {

    /** Timeout to prevent ANR */
    private const val BROADCAST_INTENT_TIME_MS: Long = 8000

    /** Creates [PushLocationEventTask] and sends it to Queue using [CTGeofenceTaskManager] */
    // Nullable on purpose: the Java receiver passes the platform-typed context straight through, and a null one must
    // return here rather than throw from a non-null parameter check.
    @Suppress("CanBeNonNullable")
    @JvmStatic
    @MainThread
    fun onReceive(receiver: BroadcastReceiver, context: Context?, intent: Intent?) {
        if (context == null) {
            return
        }
        val result = receiver.goAsync()

        try {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Location updates receiver called",
                )

            val locationResult = intent?.let { LocationResult.extractResult(it) }

            if (locationResult != null && locationResult.lastLocation != null) {
                val thread: Thread =
                    object : Thread() {
                        override fun run() {
                            pushLocationEvent(context, locationResult, result)
                        }
                    }

                thread.start()
            } else {
                CTGeofenceAPI.getLogger()
                    .debug(
                        CTGeofenceAPI.GEOFENCE_LOG_TAG,
                        "Location Result is null",
                    )

                finishPendingIntent(result)
            }
        } catch (e: Exception) {
            finishPendingIntent(result)

            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Exception while processing location updates receiver intent",
                    e,
                )
        }

        CTGeofenceAPI.getLogger()
            .debug(
                CTGeofenceAPI.GEOFENCE_LOG_TAG,
                "Returning from Location Updates Receiver",
            )
    }

    /**
     * Runs on the receiver worker thread: queues a [PushLocationEventTask] for [locationResult], waits up to
     * [BROADCAST_INTENT_TIME_MS] for it and finishes the pending broadcast [result].
     */
    private fun pushLocationEvent(context: Context, locationResult: LocationResult, result: PendingResult?) {
        val pushLocationEventTask = PushLocationEventTask(context, locationResult)

        val future = CTGeofenceTaskManager.getInstance().postAsyncSafely("PushLocationEvent", pushLocationEventTask)

        try {
            future?.get(BROADCAST_INTENT_TIME_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Timeout location receiver execution limit of 10 secs",
                )
        } catch (e: Exception) {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Exception while processing location receiver intent",
                    e,
                )
        }

        finishPendingIntent(result)
    }

    private fun finishPendingIntent(result: PendingResult?) {
        if (result != null) {
            result.finish()

            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Location receiver Pending Intent is finished",
                )
        }
    }
}
