package com.clevertap.android.sdk

import android.Manifest
import android.app.NotificationManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.telephony.TelephonyManager
import com.clevertap.android.sdk.inapp.InAppController
import com.clevertap.android.sdk.network.NetworkMonitor
import com.clevertap.android.sdk.utils.CTJsonConverter
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.verify
import java.util.concurrent.Executor
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DeviceInfoDeviceStateTest : BaseTestCase() {

    // Device reads the test runs by hand, to decide when a background read lands.
    private val queuedReads = ArrayDeque<Runnable>()

    private val notificationShadow
        get() = shadowOf(appCtx.getSystemService(NotificationManager::class.java))

    // Reads run as soon as they are asked for.
    private fun deviceInfo(networkMonitor: NetworkMonitor? = null) =
        DeviceInfo(appCtx, cleverTapInstanceConfig, null, CoreMetaData(), networkMonitor) { it.run() }

    // Reads wait in queuedReads until runQueuedReads.
    private fun deviceInfoWithQueuedReads() =
        DeviceInfo(appCtx, cleverTapInstanceConfig, null, CoreMetaData(), null) { queuedReads.add(it) }

    private fun runQueuedReads() {
        while (queuedReads.isNotEmpty()) queuedReads.removeFirst().run()
    }

    @Test
    fun `getters never read on the calling thread, a first use sends display values and asks for the rest`() {
        notificationShadow.setNotificationsEnabled(true)
        val deviceInfo = deviceInfoWithQueuedReads()

        val pushStatusBeforeRead = deviceInfo.pushStatus
        val ramBeforeRead = deviceInfo.ramTier
        val darkModeBeforeRead = deviceInfo.isDarkMode
        val readsAskedFor = queuedReads.size
        runQueuedReads()

        assertNull(pushStatusBeforeRead)
        assertNull(ramBeforeRead)
        assertEquals(false, darkModeBeforeRead)
        // Power, battery, animation scale and push status, then the two specs reads.
        assertEquals(6, readsAskedFor)
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)
    }

    @Test
    fun `values stay cached until a refresh reads them again`() {
        notificationShadow.setNotificationsEnabled(true)
        val deviceInfo = deviceInfo()
        deviceInfo.requestDeviceStateRefresh()
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)

        notificationShadow.setNotificationsEnabled(false)
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)

        deviceInfo.requestDeviceStateRefresh()

        assertEquals(DeviceState.PUSH_STATUS_DENIED, deviceInfo.pushStatus)
    }

    @Test
    fun `display values from the resumed activity apply to a state stored before them`() {
        val deviceInfo = deviceInfo()
        deviceInfo.requestDeviceStateRefresh()
        assertEquals(false, deviceInfo.isDarkMode)

        deviceInfo.updateDisplayState(darkActivityConfiguration())

        assertEquals(true, deviceInfo.isDarkMode)
        assertEquals(1.3, deviceInfo.textSize)
    }

    @Test
    fun `display values from the resumed activity survive reads and refreshes that land later`() {
        val deviceInfo = deviceInfoWithQueuedReads()
        deviceInfo.requestDeviceStateRefresh()

        deviceInfo.updateDisplayState(darkActivityConfiguration())
        runQueuedReads()
        deviceInfo.requestDeviceStateRefresh()

        assertEquals(true, deviceInfo.isDarkMode)
        assertEquals(1.3, deviceInfo.textSize)
    }

    @Test
    fun `display values from the resumed activity apply before anything has been read`() {
        val deviceInfo = deviceInfoWithQueuedReads()

        deviceInfo.updateDisplayState(darkActivityConfiguration())

        assertEquals(true, deviceInfo.isDarkMode)
    }

    @Test
    fun `refreshPushStatus updates only the push status`() {
        notificationShadow.setNotificationsEnabled(true)
        val deviceInfo = deviceInfo()
        deviceInfo.requestDeviceStateRefresh()
        deviceInfo.updateDisplayState(darkActivityConfiguration())
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)

        notificationShadow.setNotificationsEnabled(false)
        deviceInfo.refreshPushStatus(appCtx.areAppNotificationsEnabled())

        assertEquals(DeviceState.PUSH_STATUS_DENIED, deviceInfo.pushStatus)
        assertEquals(true, deviceInfo.isDarkMode)
    }

    @Test
    fun `a background read that overlaps refreshPushStatus keeps the header's push status`() {
        val deviceInfo = deviceInfo()
        mockkObject(DeviceState.Companion)
        try {
            // The background read sees push allowed, then a header reads denied before the read is stored.
            every { DeviceState.readPushStatus(any()) } answers
                {
                    notificationShadow.setNotificationsEnabled(true)
                    val older = callOriginal()
                    notificationShadow.setNotificationsEnabled(false)
                    deviceInfo.refreshPushStatus(appCtx.areAppNotificationsEnabled())
                    older
                }

            deviceInfo.requestDeviceStateRefresh()
        } finally {
            unmockkObject(DeviceState.Companion)
        }

        assertEquals(DeviceState.PUSH_STATUS_DENIED, deviceInfo.pushStatus)
    }

    @Test
    fun `a background read that runs after refreshPushStatus stores its own push status`() {
        val deviceInfo = deviceInfoWithQueuedReads()
        deviceInfo.requestDeviceStateRefresh()
        notificationShadow.setNotificationsEnabled(false)
        deviceInfo.refreshPushStatus(appCtx.areAppNotificationsEnabled())

        notificationShadow.setNotificationsEnabled(true)
        runQueuedReads()

        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)
    }

    @Test
    fun `a push status the header already read is sent before any background read has landed`() {
        notificationShadow.setNotificationsEnabled(true)
        val deviceInfo = deviceInfoWithQueuedReads()

        deviceInfo.refreshPushStatus(appCtx.areAppNotificationsEnabled())

        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, deviceInfo.pushStatus)
        assertNull(deviceInfo.deviceState.lowPower)
    }

    private fun darkActivityConfiguration() =
        Configuration().apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            fontScale = 1.3f
        }

    @Test
    fun `app fields carry the device state keys`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.deviceState } returns
            deviceState(
                lowPower = true,
                thermal = 3,
                darkMode = false,
                textSize = 1.3,
                reduceMotion = true,
                pushStatus = DeviceState.PUSH_STATUS_ALLOWED,
            )

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        assertEquals(true, appFields.get("lowPower"))
        assertEquals(3, appFields.get("thermal"))
        assertEquals(false, appFields.get("darkMode"))
        assertEquals(1.3, appFields.get("textSize"))
        assertEquals(true, appFields.get("reduceMotion"))
        assertEquals(DeviceState.PUSH_STATUS_ALLOWED, appFields.get("pushStatus"))
        // One read of the state, so dark mode and text size come from the same configuration.
        verify(exactly = 1) { deviceInfo.deviceState }
    }

    @Test
    fun `app fields leave out device state values that are unknown`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.deviceState } returns deviceState()

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        listOf("lowPower", "thermal", "darkMode", "textSize", "reduceMotion", "pushStatus").forEach {
            assertFalse(appFields.has(it), "$it should be left out")
        }
        // Other keys are still written.
        assertEquals(true, appFields.has("dt"))
    }

    @Test
    fun `app fields carry the battery, network, accessibility and device spec keys`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.deviceState } returns deviceState(batt = 40, chg = true, boldText = false)
        every { deviceInfo.ramTier } returns 8
        every { deviceInfo.cpuCores } returns 8
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(null, null, null, false, true)
        every { deviceInfo.installSource } returns "com.android.vending"

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), true, false)

        assertEquals(40, appFields.get("batt"))
        assertEquals(true, appFields.get("chg"))
        assertEquals(8, appFields.get("ram"))
        assertEquals(8, appFields.get("cpu"))
        assertEquals(false, appFields.get("metered"))
        assertEquals(true, appFields.get("lowData"))
        assertEquals(false, appFields.get("boldText"))
        assertFalse(appFields.has("screenReader"))
        assertEquals("com.android.vending", appFields.get("instSrc"))
    }

    @Test
    fun `app fields leave out battery, network, accessibility and device spec values that are unknown`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.deviceState } returns deviceState()
        every { deviceInfo.ramTier } returns null
        every { deviceInfo.cpuCores } returns null
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(null, null, null, null, null)
        every { deviceInfo.installSource } returns null

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), true, false)

        listOf(
                "batt",
                "chg",
                "ram",
                "cpu",
                "metered",
                "lowData",
                "boldText",
                "instSrc",
            )
            .forEach { assertFalse(appFields.has(it), "$it should be left out") }
        assertEquals(true, appFields.has("dt"))
    }

    @Test
    fun `app fields leave out metered and data saver when network info reporting is off`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(null, null, null, false, true)

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        assertFalse(appFields.has("metered"))
        assertFalse(appFields.has("lowData"))
    }

    @Test
    fun `app fields take wifi, radio, bluetooth, metered and data saver from one network info snapshot`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(true, "4G", false, true, false)

        val appFields = CTJsonConverter.from(deviceInfo, CoreMetaData(), true, false)

        assertEquals(true, appFields.getBoolean("wifi"))
        assertEquals("4G", appFields.getString("Radio"))
        assertEquals(false, appFields.getBoolean("BluetoothEnabled"))
        assertEquals(true, appFields.getBoolean("metered"))
        assertEquals(false, appFields.getBoolean("lowData"))
        verify(exactly = 0) { deviceInfo.isWifiConnected }
        verify(exactly = 0) { deviceInfo.networkType }
        verify(exactly = 0) { deviceInfo.isBluetoothEnabled }
    }

    @Test
    fun `app fields leave out wifi, radio and bluetooth when they are unknown or reporting is off`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(null, null, null, null, null)

        val unknown = CTJsonConverter.from(deviceInfo, CoreMetaData(), true, false)
        every { deviceInfo.networkSnapshot } returns DeviceInfo.NetworkSnapshot(true, "4G", false, true, false)
        val reportingOff = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        listOf("wifi", "Radio", "BluetoothEnabled", "metered", "lowData").forEach {
            assertFalse(unknown.has(it), "$it should be left out")
            assertFalse(reportingOff.has(it), "$it should be left out")
        }
    }

    @Test
    fun `the network snapshot leaves out what it can't read`() {
        // No network monitor and no bluetooth permission here, so each value is null.
        val deviceInfo = deviceInfo()

        val info = deviceInfo.networkSnapshot

        assertNull(info.radio)
        assertNull(info.metered)
        assertNull(info.lowData)
        assertNull(deviceInfo.networkType)
    }

    @Test
    @Config(sdk = [33])
    fun `metered and data saver come from one background read, not a read per request, and only with reporting on`() {
        shadowApplication.grantPermissions(Manifest.permission.ACCESS_NETWORK_STATE)
        val connectivity = shadowOf(appCtx.getSystemService(ConnectivityManager::class.java))
        connectivity.setRestrictBackgroundStatus(ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED)
        val deviceInfo = deviceInfo()
        mockkObject(DeviceState.Companion)
        try {
            deviceInfo.requestDeviceStateRefresh()
            val whileReportingIsOff = deviceInfo.networkSnapshot
            deviceInfo.enableDeviceNetworkInfoReporting(true)
            val first = deviceInfo.networkSnapshot
            val second = deviceInfo.networkSnapshot

            assertNull(whileReportingIsOff.metered)
            assertNull(whileReportingIsOff.lowData)
            assertNotNull(first.metered)
            assertEquals(true, first.lowData)
            assertEquals(first.metered, second.metered)
            verify(exactly = 1) { DeviceState.readMetered(any()) }
            verify(exactly = 1) { DeviceState.readDataSaver(any()) }
        } finally {
            unmockkObject(DeviceState.Companion)
        }
    }

    @Test
    fun `wifi, radio and bluetooth come only from the background read, never inline`() {
        var bluetoothReads = 0
        val deviceInfo =
            object :
                DeviceInfo(
                    appCtx,
                    cleverTapInstanceConfig,
                    null,
                    CoreMetaData(),
                    null,
                    deviceReadExecutor = Executor { queuedReads.add(it) },
                ) {
                override val isBluetoothEnabled: Boolean
                    get() {
                        bluetoothReads++
                        return true
                    }
            }
        deviceInfo.enableDeviceNetworkInfoReporting(true)

        val beforeRead = deviceInfo.networkSnapshot.bluetoothEnabled
        val readsBeforeLanding = bluetoothReads
        runQueuedReads()
        val afterRead = deviceInfo.networkSnapshot.bluetoothEnabled
        deviceInfo.networkSnapshot

        // Left out until the background read lands, then one read in all, not one per af build.
        assertNull(beforeRead)
        assertEquals(0, readsBeforeLanding)
        assertEquals(true, afterRead)
        assertEquals(1, bluetoothReads)
        assertTrue(queuedReads.isEmpty())
    }

    @Test
    @Config(sdk = [23])
    fun `below android 7 each af build asks for a fresh network read instead of reading inline`() {
        var bluetoothReads = 0
        val deviceInfo =
            object :
                DeviceInfo(
                    appCtx,
                    cleverTapInstanceConfig,
                    null,
                    CoreMetaData(),
                    null,
                    deviceReadExecutor = Executor { queuedReads.add(it) },
                ) {
                override val isBluetoothEnabled: Boolean
                    get() {
                        bluetoothReads++
                        return true
                    }
            }
        shadowApplication.grantPermissions(Manifest.permission.ACCESS_NETWORK_STATE)
        deviceInfo.enableDeviceNetworkInfoReporting(true)
        runQueuedReads()

        val snapshot = deviceInfo.networkSnapshot
        val readsDuringBuild = bluetoothReads
        val readsAskedFor = queuedReads.size
        runQueuedReads()

        // The build takes the last read and asks for the next, with no system call of its own.
        assertEquals(true, snapshot.bluetoothEnabled)
        assertNotNull(snapshot.metered)
        assertEquals(1, readsDuringBuild)
        assertEquals(1, readsAskedFor)
        assertEquals(2, bluetoothReads)
    }

    @Test
    fun `a network change asks for metered and data saver again, without a resume`() {
        val networkMonitor = mockk<NetworkMonitor>(relaxed = true)
        val onNetworkChanged = slot<Runnable>()
        every { networkMonitor.onNetworkChanged = capture(onNetworkChanged) } returns Unit
        val deviceInfo = deviceInfo(networkMonitor)
        deviceInfo.enableDeviceNetworkInfoReporting(true)
        mockkObject(DeviceState.Companion)
        try {
            onNetworkChanged.captured.run()

            verify(exactly = 1) { DeviceState.readMetered(any()) }
        } finally {
            unmockkObject(DeviceState.Companion)
        }
    }

    @Test
    fun `with every device read stuck, app fields are built at once with what needs no system call`() {
        val telephony = shadowOf(appCtx.getSystemService(TelephonyManager::class.java))
        telephony.setNetworkOperatorName("Test Carrier")
        val deviceInfo = deviceInfoWithQueuedReads()
        deviceInfo.enableDeviceNetworkInfoReporting(true)

        val appFields = deviceInfo.appLaunchedFields

        // The queued reads never ran, the same as helper threads stuck in system calls.
        assertTrue(queuedReads.isNotEmpty())
        listOf("Make", "Model", "OS", "OS Version", "SDK Version", "locale", "LIAMC").forEach {
            assertTrue(appFields.has(it), "$it needs no system call, so it should be sent")
        }
        listOf(
                "Carrier",
                "Build",
                "Version",
                "wdt",
                "hgt",
                "dpi",
                "cc",
                "batt",
                "lowPower",
                "ram",
                "metered",
                "lowData",
                "wifi",
                "BluetoothEnabled",
            )
            .forEach { assertFalse(appFields.has(it), "$it should be left out") }
    }

    @Test
    fun `launch values arrive with the next af build once their reads land, and are read once`() {
        val telephony = shadowOf(appCtx.getSystemService(TelephonyManager::class.java))
        telephony.setNetworkOperatorName("Test Carrier")
        telephony.setSimCountryIso("in")
        val deviceInfo = deviceInfoWithQueuedReads()
        deviceInfo.cacheDeviceInfoAsync()
        val readsAskedFor = queuedReads.size

        runQueuedReads()
        val appFields = deviceInfo.appLaunchedFields
        deviceInfo.appLaunchedFields

        val packageInfo = appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
        @Suppress("DEPRECATION") assertEquals("${packageInfo.versionCode}", appFields.getString("Build"))
        assertEquals("Test Carrier", appFields.getString("Carrier"))
        assertEquals("in", appFields.getString("cc"))
        assertTrue(appFields.getInt("dpi") > 0)
        assertTrue(appFields.has("wdt"))
        assertTrue(appFields.has("dt"))
        assertTrue(readsAskedFor > 0)
        // Once landed, af builds ask for nothing more.
        assertTrue(queuedReads.isEmpty())
    }

    @Test
    fun `phone validation reads the country inline only while the telephony read has not landed`() {
        val telephony = shadowOf(appCtx.getSystemService(TelephonyManager::class.java))
        telephony.setSimCountryIso("in")
        val deviceInfo = deviceInfoWithQueuedReads()

        val beforeRead = deviceInfo.countryCode
        val forValidation = deviceInfo.countryCodeForValidation()
        telephony.setSimCountryIso("us")
        runQueuedReads()
        val afterRead = deviceInfo.countryCodeForValidation()

        assertNull(beforeRead)
        assertEquals("in", forValidation)
        // The background read that lands later replaces it, and no further inline read happens.
        assertEquals("us", afterRead)
    }

    @Test
    fun `local in-app count starts from storage and counts up`() {
        StorageHelper.putInt(appCtx, InAppController.LOCAL_INAPP_COUNT, 3)
        val deviceInfo = deviceInfo()

        deviceInfo.incrementLocalInAppCount()
        deviceInfo.incrementLocalInAppCount()

        assertEquals(5, deviceInfo.localInAppCount)
    }

    @Test
    fun `with device signals off, nothing is read or sent for them`() {
        notificationShadow.setNotificationsEnabled(true)
        shadowApplication.grantPermissions(Manifest.permission.ACCESS_NETWORK_STATE)
        val deviceInfo =
            DeviceInfo(
                appCtx,
                cleverTapInstanceConfig,
                null,
                CoreMetaData(),
                null,
                deviceSignalsEnabled = false,
                deviceReadExecutor = Executor { it.run() },
            )
        mockkObject(DeviceState.Companion, DeviceSpecs.Companion)
        try {
            deviceInfo.enableDeviceNetworkInfoReporting(true)
            deviceInfo.cacheDeviceInfoAsync()
            deviceInfo.updateDisplayState(darkActivityConfiguration())
            deviceInfo.refreshPushStatus(true)

            val appFields = deviceInfo.appLaunchedFields

            listOf(
                    "lowPower",
                    "thermal",
                    "darkMode",
                    "textSize",
                    "boldText",
                    "reduceMotion",
                    "pushStatus",
                    "batt",
                    "chg",
                    "ram",
                    "cpu",
                    "instSrc",
                    "exitRsn",
                    "exitStatus",
                    "exitImp",
                    "exitTs",
                    "anrType",
                    "anrTimeout",
                    "anrUser",
                    "metered",
                    "lowData",
                )
                .forEach { assertFalse(appFields.has(it), "$it should be left out") }
            // The fields that existed before the device signals are still sent.
            assertTrue(appFields.has("Model"))
            assertTrue(appFields.has("Build"))
            verify(exactly = 0) { DeviceState.readPower(any()) }
            verify(exactly = 0) { DeviceState.readBattery(any()) }
            verify(exactly = 0) { DeviceState.readPushStatus(any()) }
            verify(exactly = 0) { DeviceState.readMetered(any()) }
            verify(exactly = 0) { DeviceState.readDataSaver(any()) }
            verify(exactly = 0) { DeviceSpecs.readActivity(any()) }
            verify(exactly = 0) { DeviceSpecs.readInstaller(any()) }
        } finally {
            unmockkObject(DeviceState.Companion, DeviceSpecs.Companion)
        }
    }

    @Test
    fun `app fields carry the last exit, and leave it out when there is no record`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.lastExitReason } returns 6
        every { deviceInfo.lastExitStatus } returns 0
        every { deviceInfo.lastExitImportance } returns 100
        every { deviceInfo.lastExitTimestampSeconds } returns 1_700_000_000L

        val withExit = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)
        every { deviceInfo.lastExitReason } returns null
        every { deviceInfo.lastExitStatus } returns null
        every { deviceInfo.lastExitImportance } returns null
        every { deviceInfo.lastExitTimestampSeconds } returns null
        val withoutExit = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        assertEquals(6, withExit.getInt("exitRsn"))
        assertEquals(0, withExit.getInt("exitStatus"))
        assertEquals(100, withExit.getInt("exitImp"))
        assertEquals(1_700_000_000L, withExit.getLong("exitTs"))
        listOf("exitRsn", "exitStatus", "exitImp", "exitTs").forEach {
            assertFalse(withoutExit.has(it), "$it should be left out")
        }
    }

    @Test
    fun `app fields carry the last anr details, and leave them out when the exit was not an anr`() {
        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.context } returns appCtx
        every { deviceInfo.lastAnrType } returns 2
        every { deviceInfo.lastAnrTimeoutMs } returns 5000L
        every { deviceInfo.isLastAnrUserPerceptible } returns true

        val withAnr = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)
        every { deviceInfo.lastAnrType } returns null
        every { deviceInfo.lastAnrTimeoutMs } returns null
        every { deviceInfo.isLastAnrUserPerceptible } returns null
        val withoutAnr = CTJsonConverter.from(deviceInfo, CoreMetaData(), false, false)

        assertEquals(2, withAnr.getInt("anrType"))
        assertEquals(5000L, withAnr.getLong("anrTimeout"))
        assertEquals(true, withAnr.getBoolean("anrUser"))
        listOf("anrType", "anrTimeout", "anrUser").forEach { assertFalse(withoutAnr.has(it), "$it should be left out") }
    }

    @Test
    fun `device specs are read once in the background and then cached`() {
        val deviceInfo = deviceInfo()
        mockkObject(DeviceSpecs.Companion)
        try {
            val first = deviceInfo.cpuCores
            deviceInfo.ramTier
            deviceInfo.installSource

            assertEquals(Runtime.getRuntime().availableProcessors(), first)
            verify(exactly = 1) { DeviceSpecs.readActivity(any()) }
            verify(exactly = 1) { DeviceSpecs.readInstaller(any()) }
        } finally {
            unmockkObject(DeviceSpecs.Companion)
        }
    }

    @Test
    fun `cached info reads package, telephony and window values`() {
        val telephony = shadowOf(appCtx.getSystemService(TelephonyManager::class.java))
        telephony.setNetworkOperatorName("Test Carrier")
        telephony.setSimCountryIso("in")
        val deviceInfo = deviceInfo()

        val packageInfo = appCtx.packageManager.getPackageInfo(appCtx.packageName, 0)
        @Suppress("DEPRECATION") assertEquals(packageInfo.versionCode, deviceInfo.build)
        assertEquals(packageInfo.versionName, deviceInfo.versionName)
        assertEquals("Test Carrier", deviceInfo.carrier)
        assertEquals("in", deviceInfo.countryCode)
        assertTrue(checkNotNull(deviceInfo.dpi) > 0)
    }

    private fun deviceState(
        lowPower: Boolean? = null,
        thermal: Int? = null,
        darkMode: Boolean? = null,
        textSize: Double? = null,
        reduceMotion: Boolean? = null,
        pushStatus: Int? = null,
        batt: Int? = null,
        chg: Boolean? = null,
        boldText: Boolean? = null,
    ) = DeviceState(lowPower, thermal, darkMode, textSize, reduceMotion, pushStatus, batt, chg, boldText)
}
