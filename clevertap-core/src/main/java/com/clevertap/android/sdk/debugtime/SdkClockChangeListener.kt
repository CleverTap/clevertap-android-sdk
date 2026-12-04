package com.clevertap.android.sdk.debugtime

/**
 * Told when the SDK clock is moved, so work waiting on real elapsed time (in-app delay and in-action timers) can
 * re-check how much time is left.
 *
 * Only debug builds can move the clock; in release builds this is never called.
 */
internal interface SdkClockChangeListener {
    fun onSdkClockChanged()
}
