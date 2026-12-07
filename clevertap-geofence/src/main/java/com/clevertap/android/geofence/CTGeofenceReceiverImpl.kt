package com.clevertap.android.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.MainThread
import androidx.annotation.RestrictTo
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Logic of the Java [CTGeofenceReceiver], which stays Java so both 8.x Kotlin override styles compile. The receiver
 * passes itself to [onReceive] for [BroadcastReceiver.goAsync].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CTGeofenceReceiverImpl {

    /** Timeout to prevent ANR */
    private const val BROADCAST_INTENT_TIME_MS: Long = 8000

    /** Creates [PushGeofenceEventTask] and sends it to Queue using [CTGeofenceTaskManager] */
    @JvmStatic
    @MainThread
    fun onReceive(receiver: BroadcastReceiver, context: Context?, intent: Intent?) {
        if (context == null || intent == null) {
            return
        }

        val result = receiver.goAsync()

        try {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Geofence receiver called",
                )

            val thread: Thread =
                object : Thread() {
                    override fun run() {
                        val pushGeofenceEventTask = PushGeofenceEventTask(context, intent)

                        val future =
                            CTGeofenceTaskManager.getInstance()
                                .postAsyncSafely(
                                    "PushGeofenceEvent",
                                    pushGeofenceEventTask,
                                )

                        try {
                            future?.get(BROADCAST_INTENT_TIME_MS, TimeUnit.MILLISECONDS)
                        } catch (e: TimeoutException) {
                            CTGeofenceAPI.getLogger()
                                .debug(
                                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                                    "Timeout geofence receiver execution limit of 8 secs",
                                    e,
                                )
                        } catch (e: Exception) {
                            CTGeofenceAPI.getLogger()
                                .debug(
                                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                                    "Exception while processing geofence receiver intent",
                                    e,
                                )
                        }

                        if (result != null) {
                            result.finish()

                            CTGeofenceAPI.getLogger()
                                .debug(
                                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                                    "Geofence receiver Pending Intent is finished",
                                )
                        }
                    }
                }
            thread.start()
        } catch (e: Exception) {
            if (result != null) {
                result.finish()

                CTGeofenceAPI.getLogger()
                    .debug(
                        CTGeofenceAPI.GEOFENCE_LOG_TAG,
                        "Geofence receiver Pending Intent is finished",
                    )
            }

            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Exception while processing geofence receiver intent",
                    e,
                )
        }

        CTGeofenceAPI.getLogger()
            .debug(
                CTGeofenceAPI.GEOFENCE_LOG_TAG,
                "Returning from Geofence receiver",
            )
    }
}
