package com.clevertap.android.sdk.debugtime

/**
 * Debug-only SDK clock: real time plus [offsetMs], or a fixed [frozenAtMs] while frozen.
 *
 * Example: shift(+3_600_000) makes the SDK see one hour later than the device.
 *
 * Moving the clock also re-checks running in-app delay and in-action timers (see [DebugTime]), so a shift past a
 * timer's end fires it right away.
 */
internal class DebugTimeState(private val systemMillis: () -> Long = System::currentTimeMillis) {

    @Volatile
    var offsetMs: Long = 0L
        private set

    @Volatile
    var frozenAtMs: Long? = null
        private set

    val isActive: Boolean
        get() = offsetMs != 0L || frozenAtMs != null

    fun now(): Long = frozenAtMs ?: (systemMillis() + offsetMs)

    /** Jumps the SDK clock to [epochMs]. It keeps running from there unless frozen. */
    @Synchronized
    fun setTime(epochMs: Long) {
        if (frozenAtMs != null) {
            frozenAtMs = epochMs
        } else {
            offsetMs = epochMs - systemMillis()
        }
    }

    /** Moves the SDK clock forward (positive) or back (negative) by [deltaMs]. */
    @Synchronized
    fun shift(deltaMs: Long) {
        val frozen = frozenAtMs
        if (frozen != null) {
            frozenAtMs = frozen + deltaMs
        } else {
            offsetMs += deltaMs
        }
    }

    /** Stops the SDK clock at [atEpochMs], or at the current SDK time when null. */
    @Synchronized
    fun freeze(atEpochMs: Long? = null) {
        frozenAtMs = atEpochMs ?: now()
    }

    /** Lets the SDK clock run again from the time it was frozen at. */
    @Synchronized
    fun unfreeze() {
        val frozen = frozenAtMs ?: return
        offsetMs = frozen - systemMillis()
        frozenAtMs = null
    }

    /** Back to real time. */
    @Synchronized
    fun reset() {
        offsetMs = 0L
        frozenAtMs = null
    }

    fun snapshot(): Snapshot = Snapshot(offsetMs = offsetMs, frozenAtMs = frozenAtMs)

    @Synchronized
    fun restore(snapshot: Snapshot) {
        offsetMs = snapshot.offsetMs
        frozenAtMs = snapshot.frozenAtMs
    }

    fun describe(): String = "sdkNowMs=${now()}, offsetMs=$offsetMs, frozen=${frozenAtMs != null}"

    data class Snapshot(val offsetMs: Long, val frozenAtMs: Long?)
}
