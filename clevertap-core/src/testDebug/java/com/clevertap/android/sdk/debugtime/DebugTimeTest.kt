package com.clevertap.android.sdk.debugtime

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DebugTimeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val listener = mockk<SdkClockChangeListener>(relaxed = true)

    private fun handle(name: String?, vararg params: Pair<String, String>): String {
        val map = params.toMap()
        return DebugTime.handle(context = context, name = name, param = { map[it] })
    }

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
        handle("reset")
        DebugTime.addClockChangeListener(listener)
    }

    @After
    fun tearDown() {
        setDebuggable(true)
        handle("reset")
    }

    @Test
    fun `a non-debuggable app refuses every command and keeps real time`() {
        setDebuggable(false)

        val result = handle("shift", "days" to "1")

        assertTrue(result.contains("not debuggable"), result)
        assertFalse(DebugTime.state.isActive)
        verify(exactly = 0) { listener.onSdkClockChanged() }
    }

    @Test
    fun `a clock move notifies listeners once`() {
        handle("shift", "min" to "5")

        verify(exactly = 1) { listener.onSdkClockChanged() }
    }

    @Test
    fun `status and invalid commands do not notify`() {
        handle("status")
        val error = handle("shift")

        assertTrue(error.startsWith("CleverTap time error:"), error)
        verify(exactly = 0) { listener.onSdkClockChanged() }
    }

    @Test
    fun `the SDK clock follows the command and the setting is saved`() {
        handle("set", "epochMs" to "1767225600000")
        handle("freeze")

        assertEquals(1_767_225_600_000L, SdkTimeSource.currentTimeMillis() / 1_000L * 1_000L)
        val prefs = context.getSharedPreferences("clevertap_debug_time", Context.MODE_PRIVATE)
        assertTrue(prefs.contains("frozen_at_ms"))
    }
}
