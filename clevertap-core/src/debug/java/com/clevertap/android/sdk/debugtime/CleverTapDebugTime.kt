package com.clevertap.android.sdk.debugtime

import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * DEBUG BUILDS OF THE SDK ONLY. Moves the clock the CleverTap SDK uses, for tests.
 *
 * This class does not exist in the release SDK (the published artifact). Call it only from your app's `src/debug` code
 * or instrumentation tests, never from `src/main`, or your release build won't compile. That is deliberate: no
 * reference to it can reach a store build.
 *
 * Works only while the app is debuggable; otherwise every call that moves the clock throws [IllegalStateException].
 *
 * What it does, same as the `clevertap-debug://time/...` links:
 * - Moves the SDK clock (session timeout, in-app TTL, caps, delayed and in-action timers). Timestamps sent to the
 *   backend stay on device time.
 * - Every move re-checks running in-app delay and in-action timers: a timer that is now due fires (in the foreground),
 *   the rest keep the time they have left. The re-check runs on a background thread right after the call returns, so
 *   give the UI a moment before asserting.
 * - Settings are saved and survive an app restart: call [reset] at the end of every test.
 *
 * Kotlin: `CleverTapDebugTime.shift(20.minutes)`. Java: `CleverTapDebugTime.shift(20, TimeUnit.MINUTES);`
 */
public object CleverTapDebugTime {

    /** The SDK's current time in epoch milliseconds (the device time when the clock hasn't been moved). */
    @JvmStatic public fun currentTimeMillis(): Long = SdkTimeSource.currentTimeMillis()

    /** True while the SDK clock is shifted or frozen. */
    @JvmStatic public fun isClockMoved(): Boolean = DebugTime.state.isActive

    /** Jumps the SDK clock to [epochMillis]. It keeps running from there unless frozen. */
    @JvmStatic
    public fun setTime(epochMillis: Long) {
        DebugTime.runFromCode(command = DebugTimeCommand.SetTime(epochMs = epochMillis))
    }

    /** Moves the SDK clock forward ([millis] > 0) or back ([millis] < 0). */
    @JvmStatic
    public fun shift(millis: Long) {
        DebugTime.runFromCode(command = DebugTimeCommand.Shift(deltaMs = millis))
    }

    /** Moves the SDK clock by [amount] of [unit]; a negative amount moves it back. Example: `shift(20, MINUTES)`. */
    @JvmStatic
    public fun shift(amount: Long, unit: TimeUnit) {
        shift(millis = unit.toMillis(amount))
    }

    /** Kotlin: moves the SDK clock by [duration]; a negative duration moves it back. Example: `shift(20.minutes)`. */
    @JvmStatic
    public fun shift(duration: Duration) {
        shift(millis = duration.inWholeMilliseconds)
    }

    /**
     * Stops the SDK clock at [atEpochMillis], or at the current SDK time when null. Running in-app timers keep counting
     * real time; use [shift] to end a wait.
     */
    @JvmStatic
    @JvmOverloads
    public fun freeze(atEpochMillis: Long? = null) {
        DebugTime.runFromCode(command = DebugTimeCommand.Freeze(atEpochMs = atEpochMillis))
    }

    /** Lets the SDK clock run again from the time it was frozen at. */
    @JvmStatic
    public fun unfreeze() {
        DebugTime.runFromCode(command = DebugTimeCommand.Unfreeze)
    }

    /** Back to real device time. Call it at the end of every test. */
    @JvmStatic
    public fun reset() {
        DebugTime.runFromCode(command = DebugTimeCommand.Reset)
    }

    /** One line describing the current state, for logs and test failure messages. */
    @JvmStatic public fun describe(): String = DebugTime.state.describe()
}
