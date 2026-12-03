package com.clevertap.demo.apisurface;

import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clevertap.android.geofence.BuildConfig;
import com.clevertap.android.geofence.CTGeofenceAPI;
import com.clevertap.android.geofence.CTGeofenceBootReceiver;
import com.clevertap.android.geofence.CTGeofenceReceiver;
import com.clevertap.android.geofence.CTGeofenceSettings;
import com.clevertap.android.geofence.CTLocationUpdateReceiver;
import com.clevertap.android.geofence.Logger;
import com.clevertap.android.geofence.interfaces.CTGeofenceEventsListener;
import com.clevertap.android.geofence.interfaces.CTLocationUpdatesListener;
import com.clevertap.android.sdk.CleverTapAPI;
import org.json.JSONObject;

/**
 * Compile-only coverage of the clevertap-geofence public API from Java (SDK-6444). Not called by the app.
 */
@SuppressWarnings("unused")
public final class GeofenceSurfaceJava {

    private static final String TAG = "GeofenceSurfaceJava";

    private GeofenceSurfaceJava() {
    }

    // ----- CTGeofenceSettings and Builder

    static CTGeofenceSettings buildSettings(boolean highAccuracy) {
        byte accuracy = highAccuracy ? CTGeofenceSettings.ACCURACY_HIGH : CTGeofenceSettings.ACCURACY_MEDIUM;
        return new CTGeofenceSettings.Builder()
                .enableBackgroundLocationUpdates(true)
                .setLocationAccuracy(accuracy)
                .setLocationFetchMode(CTGeofenceSettings.FETCH_CURRENT_LOCATION_PERIODIC)
                .setGeofenceMonitoringCount(CTGeofenceSettings.DEFAULT_GEO_MONITOR_COUNT)
                .setInterval(30 * 60 * 1000L)
                .setFastestInterval(30 * 60 * 1000L)
                .setSmallestDisplacement(200f)
                .setGeofenceNotificationResponsiveness(5 * 60 * 1000)
                .setLogLevel(Logger.DEBUG)
                .setId("main-account")
                .build();
    }

    static CTGeofenceSettings batterySaverSettings() {
        return new CTGeofenceSettings.Builder()
                .enableBackgroundLocationUpdates(false)
                .setLocationAccuracy(CTGeofenceSettings.ACCURACY_LOW)
                .setLocationFetchMode(CTGeofenceSettings.FETCH_LAST_LOCATION_PERIODIC)
                .setLogLevel(Logger.OFF)
                .build();
    }

    static void describeSettings(@NonNull CTGeofenceSettings settings) {
        String id = settings.getId();
        Log.d(TAG, "id=" + (id != null ? id : "<default>")
                + " background=" + settings.isBackgroundLocationUpdatesEnabled()
                + " accuracy=" + settings.getLocationAccuracy()
                + " fetchMode=" + settings.getLocationFetchMode()
                + " monitorCount=" + settings.getGeofenceMonitoringCount()
                + " interval=" + settings.getInterval()
                + " fastest=" + settings.getFastestInterval()
                + " displacement=" + settings.getSmallestDisplacement()
                + " responsiveness=" + settings.getGeofenceNotificationResponsiveness()
                + " logLevel=" + settings.getLogLevel());
        boolean unchanged = settings.equals(buildSettings(true));
        Log.d(TAG, "unchanged=" + unchanged + " hash=" + settings.hashCode());
    }

    // ----- CTGeofenceAPI

    static void start(Context context, CleverTapAPI cleverTapAPI) {
        CTGeofenceAPI geofenceAPI = CTGeofenceAPI.getInstance(context);

        geofenceAPI.setOnGeofenceApiInitializedListener(new CTGeofenceAPI.OnGeofenceApiInitializedListener() {
            @Override
            public void OnGeofenceApiInitialized() {
                Log.d(TAG, "Geofence API initialized");
            }
        });
        geofenceAPI.setCtGeofenceEventsListener(new AppGeofenceEventsListener());
        geofenceAPI.setCtLocationUpdatesListener(new CTLocationUpdatesListener() {
            @Override
            public void onLocationUpdates(@Nullable Location location) {
                if (location != null) {
                    Log.d(TAG, "Location: " + location.getLatitude() + "," + location.getLongitude());
                }
            }
        });

        geofenceAPI.init(buildSettings(true), cleverTapAPI);
        geofenceAPI.triggerLocation();
    }

    static void inspect(Context context) {
        CTGeofenceAPI geofenceAPI = CTGeofenceAPI.getInstance(context);
        CTGeofenceSettings settings = geofenceAPI.getGeofenceSettings();
        if (settings != null) {
            describeSettings(settings);
        }
        CTGeofenceEventsListener eventsListener = geofenceAPI.getCtGeofenceEventsListener();
        CTLocationUpdatesListener locationListener = geofenceAPI.getCtLocationUpdatesListener();
        Log.d(TAG, "listeners set: " + (eventsListener != null) + ", " + (locationListener != null));
    }

    /** Call after the user grants ACCESS_BACKGROUND_LOCATION. */
    static void onBackgroundLocationGranted(Context context) {
        CTGeofenceAPI.getInstance(context).initBackgroundLocationUpdates();
    }

    static void stop(Context context) {
        CTGeofenceAPI.getInstance(context).deactivate();
    }

    // ----- Logger

    static void configureLogger(@Logger.LogLevel int level) {
        Logger logger = CTGeofenceAPI.getLogger();
        logger.setDebugLevel(level);
        Exception failure = new IllegalStateException("example");

        logger.debug("Geofence setup done");
        logger.debug("[Setup]", "Geofence setup done");
        logger.debug("[Setup]", "Geofence setup failed", failure);
        logger.debug("Geofence setup failed", failure);

        logger.info("Geofence setup done");
        logger.info("[Setup]", "Geofence setup done");
        logger.info("[Setup]", "Geofence setup failed", failure);
        logger.info("Geofence setup failed", failure);

        logger.verbose("Geofence setup done");
        logger.verbose("[Setup]", "Geofence setup done");
        logger.verbose("[Setup]", "Geofence setup failed", failure);
        logger.verbose("Geofence setup failed", failure);
    }

    static void allLogLevels() {
        configureLogger(Logger.OFF);
        configureLogger(Logger.INFO);
        configureLogger(Logger.DEBUG);
        configureLogger(Logger.VERBOSE);
    }

    // ----- Listener and receiver implementations

    static final class AppGeofenceEventsListener implements CTGeofenceEventsListener {
        @Override
        public void onGeofenceEnteredEvent(JSONObject geofenceEnteredEventProperties) {
            Log.d(TAG, "Entered: " + geofenceEnteredEventProperties.optString("id"));
        }

        @Override
        public void onGeofenceExitedEvent(JSONObject geofenceExitedEventProperties) {
            Log.d(TAG, "Exited: " + geofenceExitedEventProperties.optString("id"));
        }
    }

    /** Replaces CTGeofenceReceiver in the manifest to log transitions. */
    public static class AppGeofenceReceiver extends CTGeofenceReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Geofence transition received");
            super.onReceive(context, intent);
        }
    }

    /** Replaces CTLocationUpdateReceiver in the manifest to log location updates. */
    public static class AppLocationUpdateReceiver extends CTLocationUpdateReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Location update received");
            super.onReceive(context, intent);
        }
    }

    /** Replaces CTGeofenceBootReceiver in the manifest to log re-registration after reboot. */
    public static class AppGeofenceBootReceiver extends CTGeofenceBootReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "Boot completed: " + intent.getAction());
            super.onReceive(context, intent);
        }
    }

    // ----- BuildConfig (exposed as public API)

    static String moduleVersion() {
        BuildConfig instance = new BuildConfig();
        return BuildConfig.LIBRARY_PACKAGE_NAME + " " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE
                + ", " + BuildConfig.SDK_VERSION_STRING + ", " + BuildConfig.BUILD_TYPE + ", debug="
                + BuildConfig.DEBUG + ") " + instance;
    }
}
