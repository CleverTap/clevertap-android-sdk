package com.clevertap.android.geofence;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.MainThread;

/**
 * A {@link BroadcastReceiver} which will reset geofence monitoring and location updates on device boot
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
public class CTGeofenceBootReceiver extends BroadcastReceiver {

    /**
     * Validates necessary location permissions and creates {@link GeofenceUpdateTask} and {@link LocationUpdateTask} to
     * sends it to Queue using {@link CTGeofenceTaskManager}
     *
     * @param context application {@link Context}
     * @param intent  an instance of {@link Intent}
     */
    @MainThread
    @Override
    public void onReceive(Context context, Intent intent) {
        CTGeofenceBootReceiverImpl.onReceive(this, context, intent);
    }
}
