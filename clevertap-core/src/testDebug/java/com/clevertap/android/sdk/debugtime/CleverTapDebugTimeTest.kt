package com.clevertap.android.sdk.debugtime

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CleverTapDebugTimeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val listener = mockk<SdkClockChangeListener>(relaxed = true)

    private fun setDebuggable(debuggable: Boolean) {
        val info = context.applicationInfo
        info.flags =
            if (debuggable) {
                info.flags or ApplicationInfo.FLAG_DEBUGGABLE
            } else {
                info.flags and ApplicationInfo.FLAG_DEBUGGABLE.inv()
            }
    }

    @Before
    fun setUp() {
        setDebuggable(true)
        // What the SDK's startup provider does in an app.
        DebugTime.init(context)
        CleverTapDebugTime.reset()
        DebugTime.addClockChangeListener(listener)
    }

    @After
    fun tearDown() {
        setDebuggable(true)
        CleverTapDebugTime.reset()
    }

    @Test
    fun `shift moves the SDK clock and re-checks running timers`() {
        val before = CleverTapDebugTime.currentTimeMillis()

        CleverTapDebugTime.shift(20, TimeUnit.MINUTES)

        val moved = CleverTapDebugTime.currentTimeMillis() - before
        assertTrue(moved in 20 * 60_000L until 20 * 60_000L + 5_000L, "moved $moved ms")
        assertTrue(CleverTapDebugTime.isClockMoved())
        verify(exactly = 1) { listener.onSdkClockChanged() }
    }

    @Test
    fun `Kotlin Duration and millis overloads add up, negative goes back`() {
        CleverTapDebugTime.freeze(atEpochMillis = 1_000_000L)

        CleverTapDebugTime.shift(2.minutes)
        CleverTapDebugTime.shift(millis = -30_000L)

        assertEquals(1_000_000L + 120_000L - 30_000L, CleverTapDebugTime.currentTimeMillis())
    }

    @Test
    fun `setTime and freeze pin the clock, reset returns to device time`() {
        CleverTapDebugTime.setTime(1_767_225_600_000L)
        CleverTapDebugTime.freeze()
        val frozen = CleverTapDebugTime.currentTimeMillis()
        assertEquals(1_767_225_600_000L, frozen / 1_000L * 1_000L)

        CleverTapDebugTime.reset()

        assertFalse(CleverTapDebugTime.isClockMoved())
        assertTrue(kotlin.math.abs(CleverTapDebugTime.currentTimeMillis() - System.currentTimeMillis()) < 5_000L)
    }

    @Test
    fun `code changes are saved like link changes`() {
        CleverTapDebugTime.shift(1, TimeUnit.HOURS)

        val prefs = context.getSharedPreferences("clevertap_debug_time", Context.MODE_PRIVATE)
        assertTrue(prefs.getLong("offset_ms", 0L) >= 3_600_000L)
    }

    @Test
    fun `a non-debuggable app throws instead of moving the clock`() {
        setDebuggable(false)

        assertFailsWith<IllegalStateException> { CleverTapDebugTime.shift(1, TimeUnit.DAYS) }
        assertFalse(CleverTapDebugTime.isClockMoved())
        verify(exactly = 0) { listener.onSdkClockChanged() }
    }
}
