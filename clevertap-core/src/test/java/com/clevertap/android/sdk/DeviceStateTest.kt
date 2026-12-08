package com.clevertap.android.sdk

import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.os.PowerManager
import android.provider.Settings
import com.clevertap.android.shared.test.BaseTestCase
import java.util.concurrent.RejectedExecutionException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DeviceStateTest : BaseTestCase() {

    @Test
    fun `thermalLevel maps the seven android statuses onto the four ios states`() {
        assertEquals(0, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_NONE))
        assertEquals(1, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_LIGHT))
        assertEquals(1, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_MODERATE))
        assertEquals(2, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_SEVERE))
        assertEquals(3, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_CRITICAL))
        assertEquals(3, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_EMERGENCY))
        assertEquals(3, DeviceState.thermalLevel(PowerManager.THERMAL_STATUS_SHUTDOWN))
        assertNull(DeviceState.thermalLevel(99))
    }

    @Test
    fun `darkMode reads the night bits and is null when undefined`() {
        assertEquals(true, DeviceState.darkMode(configWithNight(Configuration.UI_MODE_NIGHT_YES)))
        assertEquals(false, DeviceState.darkMode(configWithNight(Configuration.UI_MODE_NIGHT_NO)))
        assertNull(DeviceState.darkMode(configWithNight(Configuration.UI_MODE_NIGHT_UNDEFINED)))
    }

    @Test
    fun `textSize is the font scale rounded to two decimals`() {
        assertEquals(1.15, DeviceState.textSize(Configuration().apply { fontScale = 1.15f }))
        assertEquals(1.0, DeviceState.textSize(Configuration().apply { fontScale = 1f }))
        assertNull(DeviceState.textSize(Configuration().apply { fontScale = 0f }))
    }

    @Test
    @Config(sdk = [33])
    fun `read returns the current power, animation and notification state`() {
        val powerManager = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(powerManager).setIsPowerSaveMode(true)
        shadowOf(powerManager).setCurrentThermalStatus(PowerManager.THERMAL_STATUS_SEVERE)
        Settings.Global.putFloat(appCtx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        shadowOf(appCtx.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)

        val state = readDeviceState(appCtx, configWithNight(Configuration.UI_MODE_NIGHT_YES))

        assertEquals(true, state.lowPower)
        assertEquals(2, state.thermal)
        assertEquals(true, state.darkMode)
        assertEquals(true, state.reduceMotion)
        assertEquals(DeviceState.PUSH_STATUS_DENIED, state.pushStatus)
    }

    @Test
    @Config(sdk = [33])
    fun `read reports allowed notifications and animations on by default`() {
        shadowOf(appCtx.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)

        val state = readDeviceState(appCtx, Configuration())

        assertEquals(false, state.lowPower)
        assertEquals(0, state.thermal)
        assertEquals(false, state.reduceMotion)
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, state.pushStatus)
    }

    @Test
    @Config(sdk = [23])
    fun `read leaves out thermal and push status below the apis that provide them`() {
        val state = readDeviceState(appCtx, Configuration())

        assertNull(state.thermal)
        assertNull(state.pushStatus)
    }

    @Test
    fun `a background read runs on its executor, so the caller never waits for it`() {
        val queued = ArrayDeque<Runnable>()
        var value: Int? = null
        val read = BackgroundRead("slow read", { value = 7 }, { queued.add(it) })

        read.request()
        val beforeRun = value
        queued.removeFirst().run()

        assertNull(beforeRun)
        assertEquals(7, value)
    }

    @Test
    fun `requests during a run ask for one more run, they don't pile up behind a stuck read`() {
        val queued = ArrayDeque<Runnable>()
        var runs = 0
        val read = BackgroundRead("stuck read", { runs++ }, { queued.add(it) })

        repeat(5) { read.request() }
        val queuedWhileStuck = queued.size
        queued.removeFirst().run()
        val queuedAfterFirstRun = queued.size
        queued.removeFirst().run()

        assertEquals(1, queuedWhileStuck)
        assertEquals(1, queuedAfterFirstRun)
        assertEquals(2, runs)
        assertTrue(queued.isEmpty())
    }

    @Test
    fun `a failing background read is caught and the next request still runs`() {
        var runs = 0
        val read =
            BackgroundRead(
                "failing read",
                {
                    runs++
                    throw SecurityException("no permission")
                },
                { it.run() },
            )

        read.request()
        read.request()

        assertEquals(2, runs)
    }

    @Test
    fun `a background read the executor refuses can be asked for again`() {
        var refuse = true
        var runs = 0
        val read =
            BackgroundRead("refused read", { runs++ }) {
                if (refuse) throw RejectedExecutionException("pool is shut down") else it.run()
            }

        read.request()
        refuse = false
        read.request()

        assertEquals(1, runs)
    }

    @Test
    fun `catchOrNull keeps a failing value from dropping the rest of its group`() {
        assertEquals(1, catchOrNull("fine value") { 1 })
        assertNull(catchOrNull<Int>("failing value") { throw SecurityException("no permission") })
    }

    private fun configWithNight(night: Int) =
        Configuration().apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night }
}

/** Every device state read applied on the calling thread, the way DeviceInfo applies them one by one. */
internal fun readDeviceState(context: Context, configuration: Configuration): DeviceState =
    listOf(DeviceState.readPower(context), DeviceState.readBattery(context), DeviceState.readReduceMotion(context))
        .fold(DeviceState.displayOnly(configuration)) { state, change -> change(state) }
        .withPushStatus(DeviceState.readPushStatus(context))
