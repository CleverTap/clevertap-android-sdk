package com.clevertap.android.geofence

import android.Manifest
import android.content.BroadcastReceiver
import android.content.BroadcastReceiver.PendingResult
import android.content.Context
import android.content.Intent
import androidx.annotation.MainThread
import androidx.annotation.RestrictTo
import com.clevertap.android.geofence.CTGeofenceAPI.Companion.GEOFENCE_LOG_TAG
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Logic of the Java [CTGeofenceBootReceiver], which stays Java so both 8.x Kotlin override styles compile. The receiver
 * passes itself to [onReceive] for [BroadcastReceiver.goAsync].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object CTGeofenceBootReceiverImpl {

    /** Timeout to prevent ANR */
    private const val BROADCAST_INTENT_TIME_MS: Long = 3000

    /**
     * Validates necessary location permissions and creates [GeofenceUpdateTask] and [LocationUpdateTask] to sends it to
     * Queue using [CTGeofenceTaskManager]
     */
    @JvmStatic
    @MainThread
    fun onReceive(receiver: BroadcastReceiver, context: Context?, intent: Intent?) {
        if (context == null || intent == null) {
            return
        }
        val applicationContext = context.applicationContext

        CTGeofenceAPI.getLogger()
            .debug(
                GEOFENCE_LOG_TAG,
                "onReceive called after " + "device reboot",
            )

        if (intent.action == null) {
            return
        }

        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (!Utils.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                CTGeofenceAPI.getLogger()
                    .debug(
                        CTGeofenceAPI.GEOFENCE_LOG_TAG,
                        "We don't have ACCESS_FINE_LOCATION permission! Not registering " +
                            "geofences and location updates after device reboot",
                    )
                return
            }

            if (!Utils.hasBackgroundLocationPermission(context)) {
                CTGeofenceAPI.getLogger()
                    .debug(
                        CTGeofenceAPI.GEOFENCE_LOG_TAG,
                        "We don't have ACCESS_BACKGROUND_LOCATION permission! not registering " +
                            "geofences and location updates after device reboot",
                    )
                return
            }

            val result = receiver.goAsync()

            val thread: Thread =
                object : Thread() {
                    override fun run() {
                        registerGeofencesAndLocationUpdates(applicationContext, result)
                    }
                }
            thread.start()
        }
    }

    /**
     * Runs on the boot worker thread: re-registers stored geofences and location updates, waiting up to
     * [BROADCAST_INTENT_TIME_MS] for each task, and finishes the pending broadcast [result].
     */
    // Nullable on purpose: a non-null parameter would null-check the platform-typed context before the try.
    @Suppress("CanBeNonNullable")
    private fun registerGeofencesAndLocationUpdates(context: Context?, result: PendingResult?) {
        try {
            // Checked inside the try, as before the method was extracted: a null context is logged by the catch
            // below and the pending broadcast is still finished.
            val applicationContext = checkNotNull(context) { "No application context after device reboot" }
            if (!Utils.initCTGeofenceApiIfRequired(applicationContext)) {
                // if init fails then return without doing any work
                finishPendingIntent(result)
                return
            }

            CTGeofenceAPI.getLogger()
                .info(
                    GEOFENCE_LOG_TAG,
                    "registering geofences after device reboot",
                )

            // pass null GeofenceList to register old fences stored in file
            val geofenceUpdateTask = GeofenceUpdateTask(applicationContext, null)

            val futureGeofence =
                CTGeofenceTaskManager.getInstance().postAsyncSafely("ProcessGeofenceUpdatesOnBoot", geofenceUpdateTask)

            futureGeofence?.let {
                awaitTask(
                    future = it,
                    timeoutMessage = "Timeout geofence update task execution limit of 3 secs",
                    failureMessage = "Exception while executing geofence update task",
                )
            }

            CTGeofenceAPI.getLogger()
                .info(
                    GEOFENCE_LOG_TAG,
                    "registering location updates after device reboot",
                )

            val locationUpdateTask = LocationUpdateTask(applicationContext)

            val futureLocation =
                CTGeofenceTaskManager.getInstance()
                    .postAsyncSafely("IntitializeLocationUpdatesOnBoot", locationUpdateTask)

            futureLocation?.let {
                awaitTask(
                    future = it,
                    timeoutMessage = "Timeout location update task execution limit of 3 secs",
                    failureMessage = "Exception while executing location update task",
                )
            }

            finishPendingIntent(result)
        } catch (e: Exception) {
            finishPendingIntent(result)

            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Exception while processing Boot receiver intent",
                    e,
                )
        }
    }

    /** Waits up to [BROADCAST_INTENT_TIME_MS] for [future], logging a timeout or failure. */
    private fun awaitTask(future: Future<*>, timeoutMessage: String, failureMessage: String) {
        try {
            future.get(BROADCAST_INTENT_TIME_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    timeoutMessage,
                    e,
                )
        } catch (e: Exception) {
            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    failureMessage,
                    e,
                )
        }
    }

    private fun finishPendingIntent(result: PendingResult?) {
        if (result != null) {
            result.finish()

            CTGeofenceAPI.getLogger()
                .debug(
                    CTGeofenceAPI.GEOFENCE_LOG_TAG,
                    "Boot receiver Pending Intent is finished",
                )
        }
    }
}
