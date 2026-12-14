package com.clevertap.android.sdk.utils

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.debugtime.SdkTimeSource
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Interface to allow injecting of time functionality into a class for easier unit testing.
 *
 * Use SYSTEM instance to delegate functionality to System.currentTimeMillis() and default Date constructor.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface Clock {

    /**
     * Gets current time in milliseconds.
     *
     * @return The current time in milliseconds.
     */
    fun currentTimeMillis(): Long

    /**
     * Gets current time in seconds.
     *
     * @return The current time in seconds.
     */
    fun currentTimeSeconds(): Long {
        return TimeUnit.MILLISECONDS.toSeconds(currentTimeMillis())
    }

    fun currentTimeSecondsInt(): Int {
        return (currentTimeMillis() / 1000).toInt()
    }

    /**
     * Creates instance of type Date.
     *
     * @return New instance of Date.
     */
    fun newDate(): Date

    companion object {
        /**
         * Device time that nothing ever moves. Use it for every timestamp sent to the backend (event `ep`, session id,
         * last session epoch), so a debug-build clock shift never puts past or future dates on the wire.
         */
        @JvmField
        val REAL: Clock =
            object : Clock {
                override fun currentTimeMillis(): Long = System.currentTimeMillis()

                override fun newDate(): Date = Date()
            }

        /**
         * The SDK's clock for on-device decisions (timeouts, TTLs, caps, timers). Real time in release builds; debug
         * builds let tests move it (see SdkTimeSource). Don't use it for timestamps sent to the backend: use [REAL].
         */
        @JvmField
        val SYSTEM: Clock =
            object : Clock {
                override fun currentTimeMillis(): Long {
                    return SdkTimeSource.currentTimeMillis()
                }

                override fun newDate(): Date {
                    return Date(currentTimeMillis())
                }

                override fun currentTimeSeconds(): Long {
                    return TimeUnit.MILLISECONDS.toSeconds(currentTimeMillis())
                }

                override fun currentTimeSecondsInt(): Int {
                    return (currentTimeMillis() / 1000).toInt()
                }
            }
    }
}
