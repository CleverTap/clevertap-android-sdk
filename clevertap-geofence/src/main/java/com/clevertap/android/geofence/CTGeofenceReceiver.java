package com.clevertap.android.geofence;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.MainThread;

/**
 * A {@link BroadcastReceiver} which receives geofence enter/exit event updates in foreground as well as in background
 * and in killed state.
 * <p>
 * Kept in Java on purpose (SDK-6434): Kotlin app subclasses written against 8.x override {@code onReceive} with
 * either {@code Context}/{@code Intent} or {@code Context?}/{@code Intent?}; only a Java class accepts both. Do not
 * convert this file to Kotlin.
 */
public class CTGeofenceReceiver extends BroadcastReceiver {

    /**
     * Creates {@link PushGeofenceEventTask} and sends it to Queue using {@link CTGeofenceTaskManager}
     *
     * @param context application {@link Context}
     * @param intent  an instance of {@link Intent} containing triggered
     *                {@link com.google.android.gms.location.GeofencingEvent}
     */
    @MainThread
    @Override
    public void onReceive(Context context, Intent intent) {
        CTGeofenceReceiverImpl.onReceive(this, context, intent);
    }
}
