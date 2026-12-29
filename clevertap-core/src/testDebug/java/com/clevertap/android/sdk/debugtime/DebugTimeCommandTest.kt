package com.clevertap.android.sdk.debugtime

import com.clevertap.android.sdk.debugtime.DebugTimeCommand.Freeze
import com.clevertap.android.sdk.debugtime.DebugTimeCommand.Reset
import com.clevertap.android.sdk.debugtime.DebugTimeCommand.SetTime
import com.clevertap.android.sdk.debugtime.DebugTimeCommand.Shift
import com.clevertap.android.sdk.debugtime.DebugTimeCommand.Status
import com.clevertap.android.sdk.debugtime.DebugTimeCommand.Unfreeze
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class DebugTimeCommandTest {

    private fun parse(name: String?, vararg params: Pair<String, String>): DebugTimeCommand {
        val map = params.toMap()
        return DebugTimeCommand.parse(name = name, param = { map[it] })
    }

    @Test
    fun `missing or status command shows status`() {
        assertEquals(Status, parse(name = null))
        assertEquals(Status, parse(name = ""))
        assertEquals(Status, parse(name = "STATUS"))
    }

    @Test
    fun `set takes epochMs or epochSec`() {
        assertEquals(SetTime(epochMs = 1_767_225_600_000L), parse("set", "epochMs" to "1767225600000"))
        assertEquals(SetTime(epochMs = 1_767_225_600_000L), parse("set", "epochSec" to "1767225600"))
        assertFailsWith<IllegalArgumentException> { parse("set") }
    }

    @Test
    fun `shift adds up every unit given, forward or back`() {
        assertEquals(Shift(deltaMs = -60_000L), parse("shift", "ms" to "-60000"))
        assertEquals(
            Shift(deltaMs = 86_400_000L + 2 * 3_600_000L + 30 * 60_000L + 5_000L + 7L),
            parse("shift", "days" to "1", "hours" to "2", "min" to "30", "sec" to "5", "ms" to "7"),
        )
        assertFailsWith<IllegalArgumentException> { parse("shift") }
        assertFailsWith<IllegalArgumentException> { parse("shift", "ms" to "1.5") }
    }

    @Test
    fun `freeze with or without a time, unfreeze and reset`() {
        assertEquals(Freeze(atEpochMs = null), parse("freeze"))
        assertEquals(Freeze(atEpochMs = 9_000L), parse("freeze", "epochSec" to "9"))
        assertEquals(Unfreeze, parse("unfreeze"))
        assertEquals(Reset, parse("reset"))
    }

    @Test
    fun `unknown command is rejected`() {
        assertFailsWith<IllegalArgumentException> { parse("rewind") }
        assertFailsWith<IllegalArgumentException> { parse("inapp", "scale" to "60") }
    }

    @Test
    fun `only status leaves running timers alone`() {
        assertFalse(Status.movesClock)
        listOf(SetTime(epochMs = 1L), Shift(deltaMs = 1L), Freeze(atEpochMs = null), Unfreeze, Reset).forEach {
            assertTrue(it.movesClock, "$it")
        }
    }

    @Test
    fun `commands change the state they are applied to`() {
        val state = DebugTimeState(systemMillis = { 1_000L })

        parse("shift", "sec" to "10").applyTo(state)
        assertEquals(11_000L, state.now())

        parse("reset").applyTo(state)
        assertEquals(1_000L, state.now())
    }
}
