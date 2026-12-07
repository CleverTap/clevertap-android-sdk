package com.clevertap.android.geofence.interfaces;

import android.location.Location;

import androidx.annotation.Nullable;

/**
 * Callback interface to get foreground as well as background location updates from OS.
 * <p>
 * Kept in Java on purpose (SDK-6395) so the 8.x bytecode shape stays the same. The parameter is
 * {@code @Nullable} because the SDK does pass {@code null} when no location is available, so a
 * Kotlin override must declare it as {@code Location?}. Do not convert this file to Kotlin.
 */
public interface CTLocationUpdatesListener {

    /**
     * Invoked on the main thread with the latest location from the OS, or with {@code null} when the
     * location update carries no location.
     *
     * @param location the latest {@link Location}, or {@code null} when no location is available
     */
    void onLocationUpdates(@Nullable Location location);
}
