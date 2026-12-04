package com.clevertap.android.sdk.debugtime

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class DebugTimeStateTest {

    private var deviceNow = 1_000_000L
    private val state = DebugTimeState(systemMillis = { deviceNow })

    @Test
    fun `untouched state reports device time`() {
        assertEquals(deviceNow, state.now())
        assertFalse(state.isActive)
    }

    @Test
    fun `setTime jumps to the epoch and keeps running`() {
        state.setTime(epochMs = 5_000_000L)
        assertEquals(5_000_000L, state.now())

        deviceNow += 2_000L
        assertEquals(5_002_000L, state.now())
        assertTrue(state.isActive)
    }

    @Test
    fun `shift moves forward and back and adds up`() {
        state.shift(deltaMs = 60_000L)
        state.shift(deltaMs = -15_000L)
        assertEquals(deviceNow + 45_000L, state.now())
    }

    @Test
    fun `freeze stops the clock until unfreeze, which resumes from the frozen time`() {
        state.freeze()
        val frozenAt = state.now()

        deviceNow += 10_000L
        assertEquals(frozenAt, state.now())

        state.unfreeze()
        assertEquals(frozenAt, state.now())
        deviceNow += 1_000L
        assertEquals(frozenAt + 1_000L, state.now())
    }

    @Test
    fun `freeze at a given time, then shift and set move the frozen time`() {
        state.freeze(atEpochMs = 42_000L)
        state.shift(deltaMs = 1_000L)
        assertEquals(43_000L, state.now())

        state.setTime(epochMs = 7_000L)
        deviceNow += 99_000L
        assertEquals(7_000L, state.now())
    }

    @Test
    fun `unfreeze when not frozen changes nothing`() {
        state.shift(deltaMs = 5_000L)
        state.unfreeze()
        assertEquals(deviceNow + 5_000L, state.now())
    }

    @Test
    fun `reset goes back to real time`() {
        state.shift(deltaMs = 1_000L)
        state.freeze()

        state.reset()

        assertEquals(deviceNow, state.now())
        assertFalse(state.isActive)
    }

    @Test
    fun `snapshot and restore round trip`() {
        state.shift(deltaMs = 3_000L)
        state.freeze()

        val restored = DebugTimeState(systemMillis = { deviceNow })
        restored.restore(state.snapshot())

        assertEquals(state.snapshot(), restored.snapshot())
        assertEquals(state.now(), restored.now())
    }
}
