package com.clevertap.demo.apisurface

import android.content.Context
import android.content.Intent
import android.location.Location
import android.util.Log
import com.clevertap.android.geofence.BuildConfig as GeofenceBuildConfig
import com.clevertap.android.geofence.CTGeofenceAPI
import com.clevertap.android.geofence.CTGeofenceBootReceiver
import com.clevertap.android.geofence.CTGeofenceReceiver
import com.clevertap.android.geofence.CTGeofenceSettings
import com.clevertap.android.geofence.CTLocationUpdateReceiver
import com.clevertap.android.geofence.Logger
import com.clevertap.android.geofence.interfaces.CTGeofenceEventsListener
import com.clevertap.android.geofence.interfaces.CTLocationUpdatesListener
import com.clevertap.android.sdk.CleverTapAPI
import org.json.JSONObject

/** Compile-only coverage of the clevertap-geofence public API from Kotlin (SDK-6444). Not called by the app. */
@Suppress("unused")
internal object GeofenceSurfaceKotlin {

    private const val TAG = "GeofenceSurfaceKotlin"

    // ----- CTGeofenceSettings and Builder

    fun buildSettings(highAccuracy: Boolean): CTGeofenceSettings =
        CTGeofenceSettings.Builder()
            .enableBackgroundLocationUpdates(true)
            .setLocationAccuracy(
                if (highAccuracy) CTGeofenceSettings.ACCURACY_HIGH else CTGeofenceSettings.ACCURACY_MEDIUM,
            )
            .setLocationFetchMode(CTGeofenceSettings.FETCH_CURRENT_LOCATION_PERIODIC)
            .setGeofenceMonitoringCount(CTGeofenceSettings.DEFAULT_GEO_MONITOR_COUNT)
            .setInterval(30 * 60 * 1000L)
            .setFastestInterval(30 * 60 * 1000L)
            .setSmallestDisplacement(200f)
            .setGeofenceNotificationResponsiveness(5 * 60 * 1000)
            .setLogLevel(Logger.DEBUG)
            .setId("main-account")
            .build()

    fun batterySaverSettings(): CTGeofenceSettings =
        CTGeofenceSettings.Builder()
            .enableBackgroundLocationUpdates(false)
            .setLocationAccuracy(CTGeofenceSettings.ACCURACY_LOW)
            .setLocationFetchMode(CTGeofenceSettings.FETCH_LAST_LOCATION_PERIODIC)
            .setLogLevel(Logger.OFF)
            .build()

    fun describeSettings(settings: CTGeofenceSettings) {
        with(settings) {
            Log.d(
                TAG,
                "id=${id ?: "<default>"} background=$isBackgroundLocationUpdatesEnabled accuracy=$locationAccuracy " +
                    "fetchMode=$locationFetchMode monitorCount=$geofenceMonitoringCount interval=$interval " +
                    "fastest=$fastestInterval displacement=$smallestDisplacement " +
                    "responsiveness=$geofenceNotificationResponsiveness logLevel=$logLevel",
            )
        }
        Log.d(TAG, "unchanged=${settings == buildSettings(highAccuracy = true)} hash=${settings.hashCode()}")
    }

    // ----- CTGeofenceAPI

    fun start(context: Context, cleverTapAPI: CleverTapAPI) {
        val geofenceAPI = CTGeofenceAPI.getInstance(context)
        geofenceAPI.setOnGeofenceApiInitializedListener { Log.d(TAG, "Geofence API initialized") }
        geofenceAPI.ctGeofenceEventsListener = AppGeofenceEventsListener()
        geofenceAPI.ctLocationUpdatesListener = CTLocationUpdatesListener { location ->
            location?.let { Log.d(TAG, "Location: ${it.latitude},${it.longitude}") }
        }
        geofenceAPI.init(buildSettings(highAccuracy = true), cleverTapAPI)
        geofenceAPI.triggerLocation()
    }

    fun inspect(context: Context) {
        val geofenceAPI = CTGeofenceAPI.getInstance(context)
        geofenceAPI.geofenceSettings?.let { describeSettings(it) }
        val listenersSet = geofenceAPI.ctGeofenceEventsListener != null && geofenceAPI.ctLocationUpdatesListener != null
        Log.d(TAG, "listeners set: $listenersSet")
    }

    /** Call after the user grants ACCESS_BACKGROUND_LOCATION. */
    fun onBackgroundLocationGranted(context: Context) {
        CTGeofenceAPI.getInstance(context).initBackgroundLocationUpdates()
    }

    fun stop(context: Context) {
        CTGeofenceAPI.getInstance(context).deactivate()
    }

    // ----- Logger

    fun configureLogger(@Logger.LogLevel level: Int) {
        val logger = CTGeofenceAPI.getLogger()
        logger.setDebugLevel(level)
        val failure = IllegalStateException("example")

        logger.debug("Geofence setup done")
        logger.debug("[Setup]", "Geofence setup done")
        logger.debug("[Setup]", "Geofence setup failed", failure)
        logger.debug("Geofence setup failed", failure)

        logger.info("Geofence setup done")
        logger.info("[Setup]", "Geofence setup done")
        logger.info("[Setup]", "Geofence setup failed", failure)
        logger.info("Geofence setup failed", failure)

        logger.verbose("Geofence setup done")
        logger.verbose("[Setup]", "Geofence setup done")
        logger.verbose("[Setup]", "Geofence setup failed", failure)
        logger.verbose("Geofence setup failed", failure)
    }

    fun allLogLevels() {
        listOf(Logger.OFF, Logger.INFO, Logger.DEBUG, Logger.VERBOSE).forEach { configureLogger(it) }
    }

    // ----- Listener and receiver implementations

    class AppGeofenceEventsListener : CTGeofenceEventsListener {
        override fun onGeofenceEnteredEvent(geofenceEnteredEventProperties: JSONObject) {
            Log.d(TAG, "Entered: ${geofenceEnteredEventProperties.optString("id")}")
        }

        override fun onGeofenceExitedEvent(geofenceExitedEventProperties: JSONObject) {
            Log.d(TAG, "Exited: ${geofenceExitedEventProperties.optString("id")}")
        }
    }

    /** Named implementations for apps that keep listeners as classes rather than lambdas. */
    class AppLocationUpdatesListener : CTLocationUpdatesListener {
        override fun onLocationUpdates(location: Location?) {
            location?.let { Log.d(TAG, "Location accuracy: ${it.accuracy}m") }
        }
    }

    class AppGeofenceApiInitializedListener : CTGeofenceAPI.OnGeofenceApiInitializedListener {
        // The upper-case function name is part of the API and must be repeated in every override.
        override fun OnGeofenceApiInitialized() {
            Log.d(TAG, "Geofence API initialized")
        }
    }

    fun registerNamedListeners(context: Context) {
        CTGeofenceAPI.getInstance(context).apply {
            setOnGeofenceApiInitializedListener(AppGeofenceApiInitializedListener())
            ctLocationUpdatesListener = AppLocationUpdatesListener()
        }
    }

    /** Replaces CTGeofenceReceiver in the manifest to log transitions. */
    class AppGeofenceReceiver : CTGeofenceReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Geofence transition received")
            super.onReceive(context, intent)
        }
    }

    /** Replaces CTLocationUpdateReceiver in the manifest to log location updates. */
    class AppLocationUpdateReceiver : CTLocationUpdateReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Location update received")
            super.onReceive(context, intent)
        }
    }

    /** Replaces CTGeofenceBootReceiver in the manifest to log re-registration after reboot. */
    class AppGeofenceBootReceiver : CTGeofenceBootReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d(TAG, "Boot completed: ${intent.action}")
            super.onReceive(context, intent)
        }
    }

    // ----- BuildConfig (exposed as public API)

    fun moduleVersion(): String {
        val instance = GeofenceBuildConfig()
        return "${GeofenceBuildConfig.LIBRARY_PACKAGE_NAME} ${GeofenceBuildConfig.VERSION_NAME} " +
            "(${GeofenceBuildConfig.VERSION_CODE}, ${GeofenceBuildConfig.SDK_VERSION_STRING}, " +
            "${GeofenceBuildConfig.BUILD_TYPE}, debug=${GeofenceBuildConfig.DEBUG}) $instance"
    }
}
