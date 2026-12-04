package com.clevertap.android.sdk.debugtime

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.assertEquals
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

    @Before
    fun setUp() {
        handle("reset")
        DebugTime.addClockChangeListener(listener)
    }

    @After
    fun tearDown() {
        handle("reset")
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
