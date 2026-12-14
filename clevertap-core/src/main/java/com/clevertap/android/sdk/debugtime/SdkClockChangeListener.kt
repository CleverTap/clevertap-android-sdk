package com.clevertap.android.sdk.debugtime

import androidx.annotation.RestrictTo

/**
 * Told when the SDK clock is moved, so work waiting on real elapsed time (in-app delay and in-action timers) can
 * re-check how much time is left.
 *
 * Only debug builds can move the clock; in release builds this is never called.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface SdkClockChangeListener {
    fun onSdkClockChanged()
}
