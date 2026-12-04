package com.clevertap.android.sdk.debugtime

import androidx.annotation.RestrictTo

/**
 * Debug build: SDK time follows [DebugTime], which tests control through the `clevertap-debug://time/...` link handled
 * by [CleverTapDebugTimeActivity]. Listeners hear about every clock move.
 *
 * With nothing set, this behaves exactly like the release version.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object SdkTimeSource {

    @JvmStatic fun currentTimeMillis(): Long = DebugTime.state.now()

    @JvmStatic fun addClockChangeListener(listener: SdkClockChangeListener) = DebugTime.addClockChangeListener(listener)
}
