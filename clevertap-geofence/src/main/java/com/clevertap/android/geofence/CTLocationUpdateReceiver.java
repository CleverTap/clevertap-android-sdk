package com.clevertap.android.geofence;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.MainThread;

/**
 * A {@link BroadcastReceiver} which receives location updates in foreground as well as in background and in killed
 * state. This will be active when location fetch mode set by client is
 * {@link CTGeofenceSettings#FETCH_CURRENT_LOCATION_PERIODIC}. Accuracy and Frequency of location updates depends on
 * accuracy, interval, fastest interval and smallest displacement as set by Client through {@link CTGeofenceAPI#init}
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
public class CTLocationUpdateReceiver extends BroadcastReceiver {

    /**
     * Creates {@link PushLocationEventTask} and sends it to Queue using {@link CTGeofenceTaskManager}
     *
     * @param context application {@link Context}
     * @param intent  an instance of {@link Intent} containing current location of user
     */
    @MainThread
    @Override
    public void onReceive(Context context, Intent intent) {
        CTLocationUpdateReceiverImpl.onReceive(this, context, intent);
    }
}
