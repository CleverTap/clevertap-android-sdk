package com.clevertap.android.sdk.debugtime

/**
 * Commands accepted on `clevertap-debug://time/<command>?<params>`.
 *
 * |Link                                                                 |Effect                                              |
 * |---------------------------------------------------------------------|----------------------------------------------------|
 * |`status`                                                             |Show the current state                              |
 * |`set?epochMs=1767225600000` (or `epochSec=`)                         |Jump the SDK clock to that time; it keeps running   |
 * |`shift?ms=-60000` (also `sec`, `min`, `hours`, `days`; values add up)|Move the SDK clock back or forward                  |
 * |`freeze` (optional `epochMs`/`epochSec`)                             |Stop the SDK clock now, or at that time             |
 * |`unfreeze`                                                           |Let the SDK clock run again from where it was frozen|
 * |`reset`                                                              |Back to real time                                   |
 */
internal sealed class DebugTimeCommand {

    /** True for commands that can move the clock, so running timers must be re-checked. */
    open val movesClock: Boolean = true

    object Status : DebugTimeCommand() {
        override val movesClock: Boolean = false
    }

    data class SetTime(val epochMs: Long) : DebugTimeCommand()

    data class Shift(val deltaMs: Long) : DebugTimeCommand()

    data class Freeze(val atEpochMs: Long?) : DebugTimeCommand()

    object Unfreeze : DebugTimeCommand()

    object Reset : DebugTimeCommand()

    fun applyTo(state: DebugTimeState) {
        when (this) {
            Status -> Unit
            is SetTime -> state.setTime(epochMs)
            is Shift -> state.shift(deltaMs)
            is Freeze -> state.freeze(atEpochMs)
            Unfreeze -> state.unfreeze()
            Reset -> state.reset()
        }
    }

    companion object {
        private const val MS_PER_SEC = 1_000L
        private const val MS_PER_MIN = 60 * MS_PER_SEC
        private const val MS_PER_HOUR = 60 * MS_PER_MIN
        private const val MS_PER_DAY = 24 * MS_PER_HOUR

        /**
         * @param name the command, e.g. "shift"; null or empty means "status"
         * @param param reads a query parameter by name
         * @throws IllegalArgumentException for an unknown command or a missing or invalid parameter
         */
        fun parse(name: String?, param: (String) -> String?): DebugTimeCommand =
            when (name?.lowercase()) {
                null,
                "",
                "status" -> Status
                "set" -> SetTime(epochMs = requireNotNull(epochMs(param)) { "set needs epochMs or epochSec" })
                "shift" -> Shift(deltaMs = shiftMs(param))
                "freeze" -> Freeze(atEpochMs = epochMs(param))
                "unfreeze" -> Unfreeze
                "reset" -> Reset
                else -> throw IllegalArgumentException("unknown command '$name'")
            }

        private fun epochMs(param: (String) -> String?): Long? =
            param("epochMs")?.let { long("epochMs", it) }
                ?: param("epochSec")?.let { long("epochSec", it) * MS_PER_SEC }

        private fun shiftMs(param: (String) -> String?): Long {
            val units =
                listOf(
                    "ms" to 1L,
                    "sec" to MS_PER_SEC,
                    "min" to MS_PER_MIN,
                    "hours" to MS_PER_HOUR,
                    "days" to MS_PER_DAY,
                )
            val parts = units.mapNotNull { (key, unitMs) -> param(key)?.let { long(key, it) * unitMs } }
            require(parts.isNotEmpty()) { "shift needs at least one of ms, sec, min, hours, days" }
            return parts.sum()
        }

        private fun long(key: String, raw: String): Long =
            requireNotNull(raw.trim().toLongOrNull()) { "$key must be a whole number, was '$raw'" }
    }
}
