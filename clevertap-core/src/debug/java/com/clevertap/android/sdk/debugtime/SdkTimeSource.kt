package com.clevertap.android.sdk.debugtime

/**
 * Debug build: SDK time follows [DebugTime], which tests control through the `clevertap-debug://time/...` link handled
 * by [CleverTapDebugTimeActivity]. Listeners hear about every clock move.
 *
 * With nothing set, this behaves exactly like the release version.
 */
internal object SdkTimeSource {

    @JvmStatic fun currentTimeMillis(): Long = DebugTime.state.now()

    @JvmStatic fun addClockChangeListener(listener: SdkClockChangeListener) = DebugTime.addClockChangeListener(listener)
}
