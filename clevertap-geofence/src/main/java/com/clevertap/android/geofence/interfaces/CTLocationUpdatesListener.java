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
     * This method will be invoked on main thread when a location will be available from OS
     *
     * @param location an instance of {@link Location}, or null when no location is available
     */
    void onLocationUpdates(@Nullable Location location);
}
