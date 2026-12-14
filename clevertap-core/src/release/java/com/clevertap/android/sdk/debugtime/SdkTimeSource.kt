package com.clevertap.android.sdk.debugtime

import androidx.annotation.RestrictTo

/**
 * Release build: the SDK reads real time, and the clock never moves, so listeners are never called.
 *
 * Debug builds swap this file for a controllable version (src/debug) so tests can move the SDK clock. Only the release
 * variant is published, so none of the debug controls ship in the SDK.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object SdkTimeSource {

    @JvmStatic fun currentTimeMillis(): Long = System.currentTimeMillis()

    @Suppress("UNUSED_PARAMETER") @JvmStatic fun addClockChangeListener(listener: SdkClockChangeListener) = Unit
}
