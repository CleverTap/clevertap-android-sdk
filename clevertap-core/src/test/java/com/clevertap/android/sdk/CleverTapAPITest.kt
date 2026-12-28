package com.clevertap.android.sdk

import android.location.Location
import android.os.Bundle
import com.clevertap.android.sdk.events.EventGroup
import com.clevertap.android.sdk.inapp.callbacks.FetchInAppsCallback
import com.clevertap.android.sdk.inbox.CTInboxController
import com.clevertap.android.sdk.inbox.CTInboxMessage
import com.clevertap.android.sdk.inbox.CTMessageDAO
import com.clevertap.android.sdk.interfaces.SCDomainListener
import com.clevertap.android.sdk.network.fetch.FetchTrigger
import com.clevertap.android.sdk.pushnotification.CoreNotificationRenderer
import com.clevertap.android.sdk.usereventlogs.UserEventLogTestData
import com.clevertap.android.shared.test.BaseTestCase
import com.clevertap.android.shared.test.Constant
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Ignore
import org.junit.Test

class CleverTapAPITest : BaseTestCase() {

    private lateinit var coreState: MockCoreStateKotlin
    private lateinit var testClock: TestClock

    private fun initializeCleverTapAPI() {
        cleverTapAPI = CleverTapAPI(application, cleverTapInstanceConfig, coreState, testClock)

        // we need to do this for static methods of CleverTapAPI tests to work correctly.
        CleverTapAPI.setInstances(hashMapOf(Constant.ACC_ID to cleverTapAPI))
    }

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
        CleverTapAPI.setInstances(null) // clear existing CleverTapAPI instances
        coreState = MockCoreStateKotlin(cleverTapInstanceConfig)
        testClock = TestClock()
    }

    @After
    fun tearDown() {
        CleverTapAPI.setInstances(null) // clear existing CleverTapAPI instances
    }

    private fun verifyCommonConstructorBehavior() {
        verifyOrder {
            coreState.sessionManager.updateLastVisitTime()
            coreState.sessionManager.updateUserLastVisitTs()
            coreState.deviceInfo.setDeviceNetworkInfoReportingFromStorage()
            coreState.deviceInfo.setCurrentUserOptOutStateFromStorage()
            coreState.deviceInfo.setSystemEventsAllowedStateFromStorage()
        }

        val actualConfig =
            StorageHelper.getString(
                application,
                "instance:" + cleverTapInstanceConfig.accountId,
                "",
            )
        assertEquals(cleverTapInstanceConfig.toJSONString(), actualConfig)
    }

    @Test
    fun testCleverTapAPI_constructor_when_InitialAppEnteredForegroundTime_greater_than_5_secs() {
        testClock.setCurrentTime(Int.MAX_VALUE.toLong())
        CoreMetaData.setInitialAppEnteredForegroundTime(0)

        // Act
        initializeCleverTapAPI()

        // Assert
        assertTrue(cleverTapInstanceConfig.isCreatedPostAppLaunch, "isCreatedPostAppLaunch must be true")
        verifyCommonConstructorBehavior()
    }

    @Test
    @Ignore(
        "This might be actual bug which happens due to long to int conversion, current ts does not overflow and cause this test to fail in real device",
    )
    fun testCleverTapAPI_constructor_when_InitialAppEnteredForegroundTime_greater_than_5_secs_long_int_conversion() {
        testClock.setCurrentTime(Long.MAX_VALUE)
        CoreMetaData.setInitialAppEnteredForegroundTime(0)

        // Act
        initializeCleverTapAPI()

        // Assert
        assertTrue(cleverTapInstanceConfig.isCreatedPostAppLaunch, "isCreatedPostAppLaunch must be true")
        verifyCommonConstructorBehavior()
    }

    @Test
    fun testCleverTapAPI_constructor_when_InitialAppEnteredForegroundTime_less_than_5_secs() {
        testClock.setCurrentTime(0)
        CoreMetaData.setInitialAppEnteredForegroundTime(Int.MAX_VALUE)

        // Act
        initializeCleverTapAPI()

        // Assert
        assertFalse(cleverTapInstanceConfig.isCreatedPostAppLaunch, "isCreatedPostAppLaunch must be false")
        verifyCommonConstructorBehavior()
    }

    @Test
    fun `an instance restored from a config saved by an older SDK takes the font scaling value of the manifest`() {
        val info =
            org.robolectric.Shadows.shadowOf(application.packageManager)
                .getInternalMutablePackageInfo(application.packageName)
                .applicationInfo!!
        if (info.metaData == null) info.metaData = android.os.Bundle()
        info.metaData.putString("CLEVERTAP_INAPP_FONT_SCALE_ENABLED", "false")
        resetManifestInfo()
        val saved =
            org.json.JSONObject(cleverTapInstanceConfig.toJSONString()!!).apply { remove("inAppFontScalingEnabled") }
        StorageHelper.putString(application, "instance:" + cleverTapInstanceConfig.accountId, saved.toString())

        try {
            val restored = CleverTapAPI.getGlobalInstance(application, cleverTapInstanceConfig.accountId)

            assertFalse(restored!!.coreState.config.isInAppFontScalingEnabled())
        } finally {
            info.metaData.remove("CLEVERTAP_INAPP_FONT_SCALE_ENABLED")
            resetManifestInfo()
        }
    }

    private fun resetManifestInfo() {
        ManifestInfo::class.java.getDeclaredField("instance").apply {
            isAccessible = true
            set(null, null)
        }
    }

    @Test
    fun test_setLocationForGeofences() {
        val location =
            Location("").apply {
                latitude = 17.4444
                longitude = 4.444
            }

        initializeCleverTapAPI()
        cleverTapAPI.setLocationForGeofences(location, 45)

        assertTrue(coreState.coreMetaData.isLocationForGeofence)
        assertEquals(coreState.coreMetaData.geofenceSDKVersion, 45)
        verify { coreState.locationManager.updateLocation(location) }
    }

    @Test
    fun test_setGeofenceCallback() {
        // Arrange
        val geofenceCallback =
            object : GeofenceCallback {
                override fun handleGeoFences(jsonObject: JSONObject) {}

                override fun triggerLocation() {}
            }

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.setGeofenceCallback(geofenceCallback)

        // Assert
        assertEquals(geofenceCallback, cleverTapAPI.getGeofenceCallback())
    }

    @Test
    fun test_pushGeoFenceError() {
        // Arrange
        val expectedErrorCode = 999
        val expectedErrorMessage = "Fire in the hall"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushGeoFenceError(expectedErrorCode, expectedErrorMessage)

        // Assert
        val actualValidationResult = coreState.validationResultStack.popValidationResult()
        assertEquals(expectedErrorCode, actualValidationResult!!.errorCode)
        assertEquals(expectedErrorMessage, actualValidationResult!!.errorDesc)
    }

    @Test
    fun test_pushGeoFenceExitedEvent() {
        // Arrange
        val expectedJson = JSONObject("{\"key\":\"value\"}")
        val jsonSlot = slot<JSONObject>()

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushGeoFenceExitedEvent(expectedJson)

        // Assert
        verify { coreState.analyticsManager.raiseEventForGeofences(any(), capture(jsonSlot)) }
        assertEquals(expectedJson, jsonSlot.captured)
    }

    @Test
    fun test_pushGeoFenceEnteredEvent() {
        // Arrange
        val expectedJson = JSONObject("{\"key\":\"value\"}")
        val jsonSlot = slot<JSONObject>()

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushGeofenceEnteredEvent(expectedJson)

        // Assert
        verify { coreState.analyticsManager.raiseEventForGeofences(any(), capture(jsonSlot)) }
        assertEquals(expectedJson, jsonSlot.captured)
    }

    @Test
    fun test_changeCredentials_whenDefaultConfigNotNull_credentialsMustNotChange() {
        val expectedAccountId = "acct123"
        val expectedToken = "token123"
        val expectedRegion = "eu"
        CleverTapAPI.getDefaultInstance(application)

        val manifestInfo = ManifestInfo.getInstance(application)
        // Act
        CleverTapAPI.changeCredentials(expectedAccountId, expectedToken, expectedRegion)

        // Assert
        with(manifestInfo) {
            assertNotEquals(expectedAccountId, accountId)
            assertNotEquals(expectedToken, accountToken)
            assertNotEquals(expectedRegion, accountRegion)
        }
    }

    @Test
    fun test_changeCredentials_whenDefaultConfigNull_credentialsMustChange() {
        // Arrange
        val expectedAccountId = "acct123"
        val expectedToken = "token123"
        val expectedRegion = "eu"

        // reset needed due to the fact we init CleverTapAPI in base test class
        CleverTapAPI.defaultConfig = null
        ManifestInfo.clearPreloadedManifestInfo()

        // Act
        CleverTapAPI.changeCredentials(expectedAccountId, expectedToken, expectedRegion)

        // Assert
        val manifestInfo = ManifestInfo.getInstance(application)
        with(manifestInfo) {
            assertEquals(expectedAccountId, accountId)
            assertEquals(expectedToken, accountToken)
            assertEquals(expectedRegion, accountRegion)
        }
    }

    @Test
    fun test_createNotification_whenInstancesNull__createNotificationMustBeCalled() {
        initializeCleverTapAPI() // force so instance is created and cached within CleverTapAPI
        val bundle = Bundle().apply { putString(Constants.WZRK_ACCT_ID_KEY, Constant.ACC_ID) }
        CleverTapAPI.createNotification(application, bundle, Constants.EMPTY_NOTIFICATION_ID)
        verify { coreState.pushProviders.pushNotificationRenderer = any<CoreNotificationRenderer>() }
        verify {
            coreState.pushProviders._createNotification(
                application,
                bundle,
                Constants.EMPTY_NOTIFICATION_ID,
            )
        }
    }

    @Test
    fun test_createNotification_whenInstanceNotNullAndAcctIDMatches__createNotificationMustBeCalled() {
        initializeCleverTapAPI() // force so instance is created and cached within CleverTapAPI
        val bundle = Bundle().apply { putString(Constants.WZRK_ACCT_ID_KEY, Constant.ACC_ID) }
        bundle.putString(Constants.WZRK_ACCT_ID_KEY, Constant.ACC_ID)

        CleverTapAPI.createNotification(application, bundle)
        verify { coreState.pushProviders.pushNotificationRenderer = any<CoreNotificationRenderer>() }
        verify {
            coreState.pushProviders._createNotification(
                application,
                bundle,
                Constants.EMPTY_NOTIFICATION_ID,
            )
        }
    }

    @Test
    fun test_createNotification_whenInstanceNotNullAndAcctIdDontMatch_createNotificationMustNotBeCalled() {
        val bundle = Bundle().apply { putString(Constants.WZRK_ACCT_ID_KEY, "acct123") }
        CleverTapAPI.createNotification(application, bundle)
        verify(exactly = 0) {
            coreState.pushProviders._createNotification(
                application,
                bundle,
                Constants.EMPTY_NOTIFICATION_ID,
            )
        }
    }

    @Test
    fun test_getNotificationInfoWhenExtrasNull_fromCleverTapMustBeFalse() {

        val notificationInfo = CleverTapAPI.getNotificationInfo(null)
        assertFalse(notificationInfo.fromCleverTap)
    }

    @Test
    fun test_getNotificationInfoWhenNotificationTagMissing_fromCleverTapAndShouldRenderMustBeFalse() {

        val extras = Bundle()
        // extras.putString(Constants.NOTIFICATION_TAG,"tag")
        val notificationInfo = CleverTapAPI.getNotificationInfo(extras)
        assertFalse(notificationInfo.fromCleverTap)
        assertFalse(notificationInfo.shouldRender)
    }

    @Test
    fun test_getNotificationInfoWhenNMTagMissing_fromCleverTapMustBeTrueAndShouldRenderMustBeFalse() {
        val extras = Bundle().apply { putString(Constants.NOTIFICATION_TAG, "tag") }
        val notificationInfo = CleverTapAPI.getNotificationInfo(extras)
        assertTrue(notificationInfo.fromCleverTap)
        assertFalse(notificationInfo.shouldRender)
    }

    @Test
    fun test_getNotificationInfoWhenNotificationTagAndNMTagPresent_fromCleverTapAndshouldRenderMustBeTrue() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "tag")
                putString("nm", "nmTag")
            }
        val notificationInfo = CleverTapAPI.getNotificationInfo(extras)
        assertTrue(notificationInfo.fromCleverTap)
        assertTrue(notificationInfo.shouldRender)
    }

    @Test
    fun test_processPushNotification_whenInstancesNull__processCustomPushNotificationMustBeCalled() {
        initializeCleverTapAPI() // force so instance is created and cached within CleverTapAPI
        val bundle = Bundle().apply { putString(Constants.WZRK_ACCT_ID_KEY, Constant.ACC_ID) }
        CleverTapAPI.processPushNotification(application, bundle)
        verify { coreState.pushProviders.processCustomPushNotification(bundle) }
    }

    @Test
    fun test_processPushNotification_whenInstancesNotNull__processCustomPushNotificationMustBeCalled() {
        initializeCleverTapAPI() // force so instance is created and cached within CleverTapAPI
        val bundle = Bundle().apply { putString(Constants.WZRK_ACCT_ID_KEY, Constant.ACC_ID) }
        CleverTapAPI.processPushNotification(application, bundle)
        verify { coreState.pushProviders.processCustomPushNotification(bundle) }
    }

    @Test
    fun deleteInboxMessagesForIDs_inboxControllerNull_logsError() {
        // Arrange
        val messageIDs = arrayListOf("1", "2", "3")
        val inboxController = null

        // Act
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()
        cleverTapAPI.deleteInboxMessagesForIDs(messageIDs)

        // Assert
        verify { coreState.controllerManager.ctInboxController }
        confirmVerified(coreState.controllerManager)
    }

    @Test
    fun deleteInboxMessagesForIDs_inboxControllerNotNull_deletesMessages() {
        // Arrange
        val messageIDs = arrayListOf("1", "2", "3")
        val inboxController = mockk<CTInboxController>(relaxed = true)

        // Act
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()
        cleverTapAPI.deleteInboxMessagesForIDs(messageIDs)

        // Assert
        verify { inboxController.deleteInboxMessagesForIDs(messageIDs) }
    }

    @Test
    fun markReadInboxMessagesForIDs_inboxControllerNull_logsError() {
        // Arrange
        val messageIDs = arrayListOf("1", "2", "3")
        val inboxController = null

        // Act
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()
        cleverTapAPI.markReadInboxMessagesForIDs(messageIDs)

        // Assert
        verify { coreState.controllerManager.ctInboxController }
        confirmVerified(coreState.controllerManager)
    }

    @Test
    fun markReadInboxMessagesForIDs_inboxControllerNotNull_marksRead() {
        // Arrange
        val messageIDs = arrayListOf("1", "2", "3")
        val inboxController = mockk<CTInboxController>(relaxed = true)

        // Act
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()
        cleverTapAPI.markReadInboxMessagesForIDs(messageIDs)

        // Assert
        verify { inboxController.markReadInboxMessagesForIDs(messageIDs) }
    }

    @Test
    fun `fetchInbox with null controller delegates failure to bridge and skips submit`() {
        every { coreState.controllerManager.ctInboxController } returns null
        initializeCleverTapAPI()

        val cb = FetchInboxCallback {}
        cleverTapAPI.fetchInbox(cb)

        verify(exactly = 1) { coreState.inboxV2Bridge.submitFailure(cb) }
        verify(exactly = 0) { coreState.inboxV2Bridge.submit(any(), any()) }
    }

    @Test
    fun `fetchInbox with initialized controller delegates to bridge with respectThrottle=true`() {
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()

        val cb = FetchInboxCallback { /* no-op */ }
        cleverTapAPI.fetchInbox(cb)

        verify(exactly = 1) { coreState.inboxV2Bridge.submit(FetchTrigger.USER_INITIATED, cb) }
    }

    @Test
    fun `fetchInbox no-arg overload delegates to bridge with a null callback`() {
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()

        cleverTapAPI.fetchInbox()

        verify(exactly = 1) { coreState.inboxV2Bridge.submit(FetchTrigger.USER_INITIATED, null) }
    }

    @Test
    fun `test getUserEventLogCount`() {
        // Arrange
        val evt = UserEventLogTestData.EventNames.TEST_EVENT
        every { coreState.localDataStore.readUserEventLogCount(evt) } returns 1

        // Act
        initializeCleverTapAPI()
        val userEventLogCountActual = cleverTapAPI.getUserEventLogCount(evt)

        // Assert
        assertEquals(1, userEventLogCountActual)
        verify { coreState.localDataStore.readUserEventLogCount(evt) }
    }

    @Test
    fun `test getUserEventLog`() {
        // Arrange
        val evt = UserEventLogTestData.EventNames.TEST_EVENT
        val log = UserEventLogTestData.EventNames.sampleUserEventLogsForSameDeviceId[0]
        every { coreState.localDataStore.readUserEventLog(evt) } returns log

        // Act
        initializeCleverTapAPI()
        val userEventLogActual = cleverTapAPI.getUserEventLog(evt)

        // Assert
        assertSame(log, userEventLogActual)
        verify { coreState.localDataStore.readUserEventLog(evt) }
    }

    @Test
    fun `test getUserEventLogHistory`() {
        // Arrange
        val logs = UserEventLogTestData.EventNames.sampleUserEventLogsForSameDeviceId
        every { coreState.localDataStore.readUserEventLogs() } returns logs

        // Act
        initializeCleverTapAPI()
        val historyActual = cleverTapAPI.userEventLogHistory

        // Assert
        assertEquals(2, historyActual.size)
        assertEquals(logs[0], historyActual.values.elementAt(0))
        assertEquals(logs[1], historyActual.values.elementAt(1))
        verify { coreState.localDataStore.readUserEventLogs() }
    }

    @Test
    fun `test getUserLastVisitTs`() {
        val expectedUserLastVisitTs = UserEventLogTestData.TestTimestamps.SAMPLE_TIMESTAMP
        // Arrange
        every { coreState.sessionManager.userLastVisitTs } returns expectedUserLastVisitTs

        // Act
        initializeCleverTapAPI()
        val lastVisitTsActual = cleverTapAPI.userLastVisitTs

        // Assert
        assertEquals(expectedUserLastVisitTs, lastVisitTsActual)
        verify { coreState.sessionManager.userLastVisitTs }
    }

    @Test
    fun `test getUserAppLaunchCount`() {
        // Arrange
        every { coreState.localDataStore.readUserEventLogCount(Constants.APP_LAUNCHED_EVENT) } returns 5

        // Act
        initializeCleverTapAPI()
        val appLaunchCountActual = cleverTapAPI.userAppLaunchCount

        // Assert
        assertEquals(5, appLaunchCountActual)
        verify { coreState.localDataStore.readUserEventLogCount(Constants.APP_LAUNCHED_EVENT) }
    }

    @Test
    fun test_setOptOut_true() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, true)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, false)
            }

        // Act
        cleverTapAPI.setOptOut(true)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = true
            coreState.coreMetaData.enabledSystemEvents = false
            coreState.deviceInfo.saveOptOutState(true)
            coreState.deviceInfo.saveAllowedSystemEventsState(false)
        }
    }

    @Test
    fun test_setOptOut_false() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, false)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, true)
            }

        // Act
        cleverTapAPI.setOptOut(false)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.coreMetaData.enabledSystemEvents = true
            coreState.deviceInfo.saveOptOutState(false)
            coreState.deviceInfo.saveAllowedSystemEventsState(true)
        }
    }

    @Test
    fun test_setOptOut_true_allowSystemEvents_false() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, true)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, false)
            }

        // Act
        cleverTapAPI.setOptOut(true, false)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = true
            coreState.coreMetaData.enabledSystemEvents = false
            coreState.deviceInfo.saveOptOutState(true)
            coreState.deviceInfo.saveAllowedSystemEventsState(false)
        }
    }

    @Test
    fun test_setOptOut_true_allowSystemEvents_true() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, true)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, true)
            }

        // Act
        cleverTapAPI.setOptOut(true, true)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = true
            coreState.coreMetaData.enabledSystemEvents = true
            coreState.deviceInfo.saveOptOutState(true)
            coreState.deviceInfo.saveAllowedSystemEventsState(true)
        }
    }

    @Test
    fun test_setOptOut_false_allowSystemEvents_false() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, false)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, true)
            }

        // Act
        cleverTapAPI.setOptOut(false, false)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.coreMetaData.enabledSystemEvents = true
            coreState.deviceInfo.saveOptOutState(false)
            coreState.deviceInfo.saveAllowedSystemEventsState(true)
        }
    }

    @Test
    fun test_setOptOut_false_allowSystemEvents_true() {
        // Setup
        initializeCleverTapAPI()

        // generate the data for a profile push to alert the server to the optOut state change
        val expectedMap =
            hashMapOf<String, Any>().apply {
                put(Constants.CLEVERTAP_OPTOUT, false)
                put(Constants.CLEVERTAP_ALLOW_SYSTEM_EVENTS, true)
            }

        // Act
        cleverTapAPI.setOptOut(false, true)

        // Assert
        verifyOrder {
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.analyticsManager.pushProfile(expectedMap)
            coreState.coreMetaData.isCurrentUserOptedOut = false
            coreState.coreMetaData.enabledSystemEvents = true
            coreState.deviceInfo.saveOptOutState(false)
            coreState.deviceInfo.saveAllowedSystemEventsState(true)
        }
    }

    // =========================
    // EVENT TRACKING TESTS
    // =========================

    @Test
    fun test_pushEvent_withEventNameOnly() {
        // Arrange
        val eventName = "Custom event"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushEvent(eventName)

        // Assert
        verify { coreState.analyticsManager.pushEvent(eventName, null) }
    }

    @Test
    fun test_pushEvent_withEventNameAndActions() {
        // Arrange
        val eventName = "custom name"
        val eventData =
            mapOf<String, Any>(
                "Product Name" to "iPhone 15",
                "Price" to 999.99,
                "Quantity" to 1,
                "Category" to "Electronics",
            )

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushEvent(eventName, eventData)

        // Assert
        verify { coreState.analyticsManager.pushEvent(eventName, eventData) }
    }

    @Test
    fun test_pushEvent_withInvalidNames() {
        // Arrange
        initializeCleverTapAPI()

        // Act
        cleverTapAPI.pushEvent("")
        cleverTapAPI.pushEvent(null)
        cleverTapAPI.pushEvent("    ")
        cleverTapAPI.pushEvent("  ")

        // Assert
        verify(exactly = 0) { coreState.analyticsManager.pushEvent(any(), null) }
    }

    @Test
    fun test_pushEvent_blankCheckUsesJavaTrimSemantics() {
        // As in 8.x (SDK-6447): control characters up to U+0020 count as blank, a Unicode em space (U+2003) does not.
        initializeCleverTapAPI()

        cleverTapAPI.pushEvent("\u0001\t ")
        cleverTapAPI.pushEvent(" ")

        verify(exactly = 0) { coreState.analyticsManager.pushEvent("\u0001\t ", null) }
        verify(exactly = 1) { coreState.analyticsManager.pushEvent(" ", null) }
    }

    @Test
    fun test_pushChargedEvent_withValidData() {
        // Arrange
        val chargeDetails =
            hashMapOf<String, Any>(
                "Amount" to 299.99,
                "Currency" to "USD",
                "Payment Mode" to "Credit Card",
                "Charged ID" to "order_12345",
            )
        val items =
            arrayListOf(
                hashMapOf<String, Any>(
                    "Product Name" to "Wireless Headphones",
                    "Category" to "Electronics",
                    "Price" to 149.99,
                    "Quantity" to 1,
                ),
                hashMapOf<String, Any>(
                    "Product Name" to "Phone Case",
                    "Category" to "Accessories",
                    "Price" to 29.99,
                    "Quantity" to 2,
                ),
            )

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushChargedEvent(chargeDetails, items)

        // Assert
        verify { coreState.analyticsManager.pushChargedEvent(chargeDetails, items) }
    }

    @Test
    fun test_pushChargedEvent_copiesDetailsAndItems_andKeepsNullItems() {
        // A Java caller can put a null item in the list; changes the caller makes after the call must not reach the
        // SDK, which reads the event on a worker thread (SDK-6445).
        val details = mutableMapOf<String, Any?>("Amount" to 10)
        val item = mutableMapOf<String, Any?>("Product" to "Pen")
        @Suppress("UNCHECKED_CAST")
        val items = mutableListOf<Map<String, Any?>?>(item, null) as MutableList<Map<String, Any?>>
        val detailsSlot = slot<Map<String, Any>>()
        val itemsSlot = slot<List<Map<String, Any>>>()

        initializeCleverTapAPI()
        cleverTapAPI.pushChargedEvent(details, items)
        details["Amount"] = 20
        item["Product"] = "Pencil"
        items.clear()

        verify { coreState.analyticsManager.pushChargedEvent(capture(detailsSlot), capture(itemsSlot)) }
        assertEquals(mapOf<String, Any>("Amount" to 10), detailsSlot.captured)
        assertEquals(2, itemsSlot.captured.size)
        assertEquals(mapOf<String, Any>("Product" to "Pen"), itemsSlot.captured[0])
        assertNull((itemsSlot.captured as List<Map<String, Any>?>)[1])
    }

    @Test
    fun test_pushChargedEvent_nonMapItemFromRawJavaList_doesNotThrow() {
        // A raw-typed Java list can hold a non-map item. It must reach the SDK's worker unchanged, as in 8.x, instead
        // of
        // a cast failing on the app's thread (SDK-6445 review F1).
        @Suppress("UNCHECKED_CAST")
        val items = mutableListOf<Any?>("not a map", mapOf("Product" to "Pen")) as List<Map<String, Any?>>
        val itemsSlot = slot<List<Map<String, Any>>>()
        initializeCleverTapAPI()

        cleverTapAPI.pushChargedEvent(mapOf("Amount" to 10), items)

        verify { coreState.analyticsManager.pushChargedEvent(any(), capture(itemsSlot)) }
        assertEquals(listOf<Any?>("not a map", mapOf("Product" to "Pen")), itemsSlot.captured as List<Any?>)
    }

    @Test
    fun test_collectionArgument_thatFailsToCopy_isIgnored_notThrown() {
        // Another app thread changing the list during the call: the copy fails on the app's thread. The call is logged
        // and ignored instead of throwing into the app (SDK-6445 review N1).
        val failing =
            object : AbstractList<String?>() {
                override val size: Int = 1

                override fun get(index: Int): String? = throw ConcurrentModificationException()
            }
        initializeCleverTapAPI()

        cleverTapAPI.addMultiValuesForKey("Skills", failing)
        cleverTapAPI.deleteInboxMessagesForIDs(failing)

        verify(exactly = 0) { coreState.analyticsManager.addMultiValuesForKey(any(), any()) }
    }

    @Test
    fun test_multiValuesForKey_acceptListOf_andCopyTheList() {
        // List parameters (SDK-6445): an immutable listOf() works, and later changes to a mutable list don't leak in.
        val values = mutableListOf<String?>("Java")
        initializeCleverTapAPI()

        cleverTapAPI.setMultiValuesForKey("Skills", listOf("Kotlin"))
        cleverTapAPI.addMultiValuesForKey("Skills", values)
        values.add("Go")

        verify { coreState.analyticsManager.setMultiValuesForKey("Skills", listOf("Kotlin")) }
        verify { coreState.analyticsManager.addMultiValuesForKey("Skills", listOf("Java")) }
    }

    @Test
    fun test_pushError() {
        // Arrange
        val errorMessage = "Network connection failed"
        val errorCode = 500

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushError(errorMessage, errorCode)

        // Assert
        verify { coreState.analyticsManager.pushError(errorMessage, errorCode) }
    }

    @Test
    fun test_pushInstallReferrer() {
        // Arrange
        val source = "google"
        val medium = "cpc"
        val campaign = "summer_sale_2024"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushInstallReferrer(source, medium, campaign)

        // Assert
        verify { coreState.analyticsManager.pushInstallReferrer(source, medium, campaign) }
    }

    // =========================
    // USER PROFILE MANAGEMENT TESTS
    // =========================

    @Test
    fun test_onUserLogin_withProfileOnly() {
        // Arrange
        val profile =
            mapOf<String, Any>(
                "Name" to "John Doe",
                "Email" to "john@example.com",
                "Age" to 30,
            )

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.onUserLogin(profile)

        // Assert
        verify { coreState.loginController.onUserLogin(profile, null) }
    }

    @Test
    fun test_onUserLogin_withProfileAndCleverTapID() {
        // Arrange
        val profile =
            mapOf<String, Any>(
                "Identity" to "user123",
                "Email" to "user@test.com",
            )
        val cleverTapID = "custom_id_12345"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.onUserLogin(profile, cleverTapID)

        // Assert
        verify { coreState.loginController.onUserLogin(profile, cleverTapID) }
    }

    @Test
    fun test_onUserLogin_withEmptyProfile() {
        // Arrange
        val profile = emptyMap<String, Any>()

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.onUserLogin(profile)

        // Assert
        verify { coreState.loginController.onUserLogin(profile, null) }
    }

    @Test
    fun test_pushProfile() {
        // Arrange
        val profile =
            mapOf<String, Any>(
                "Name" to "Jane Smith",
                "Phone" to "+1234567890",
                "Gender" to "Female",
                "DOB" to "1990-05-15",
            )

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.pushProfile(profile)

        // Assert
        verify { coreState.analyticsManager.pushProfile(profile) }
    }

    @Test
    fun test_addMultiValueForKey() {
        // Arrange
        val key = "Interests"
        val value = "Technology"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.addMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.addMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_addMultiValueForKey_withEmptyValue() {
        // Arrange
        val key = "Tags"
        val value = ""

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.addMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.addMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_addMultiValueForKey_withNullValue() {
        // Arrange
        val key = "Categories"
        val value: String? = null

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.addMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.addMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_addMultiValuesForKey() {
        // Arrange
        val key = "Skills"
        val values = arrayListOf<String?>("Java", "Kotlin", "Android", "Mobile Development")

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.addMultiValuesForKey(key, values)

        // Assert
        verify { coreState.analyticsManager.addMultiValuesForKey(key, values) }
    }

    @Test
    fun test_removeMultiValueForKey() {
        // Arrange
        val key = "Preferences"
        val value = "Email Notifications"

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.removeMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.removeMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_removeMultiValueForKey_withEmptyValue() {
        // Arrange
        val key = "Tags"
        val value = ""

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.removeMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.removeMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_removeMultiValueForKey_withNullValue() {
        // Arrange
        val key = "Categories"
        val value: String? = null

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.removeMultiValueForKey(key, value)

        // Assert
        verify { coreState.analyticsManager.removeMultiValuesForKey(key, arrayListOf(value)) }
    }

    @Test
    fun test_removeMultiValuesForKey() {
        // Arrange
        val key = "OldInterests"
        val values = arrayListOf<String?>("Sports", "Movies", "Music")

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.removeMultiValuesForKey(key, values)

        // Assert
        verify { coreState.analyticsManager.removeMultiValuesForKey(key, values) }
    }

    @Test
    fun test_setMultiValuesForKey() {
        // Arrange
        val key = "Languages"
        val values = arrayListOf<String?>("English", "Spanish", "French")

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.setMultiValuesForKey(key, values)

        // Assert
        verify { coreState.analyticsManager.setMultiValuesForKey(key, values) }
    }

    @Test
    fun test_incrementValue() {
        // Arrange
        val key = "LoginCount"
        val value = 1

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.incrementValue(key, value)

        // Assert
        verify { coreState.analyticsManager.incrementValue(key, value) }
    }

    @Test
    fun test_incrementValue_withDouble() {
        // Arrange
        val key = "TotalSpent"
        val value = 25.99

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.incrementValue(key, value)

        // Assert
        verify { coreState.analyticsManager.incrementValue(key, value) }
    }

    @Test
    fun test_decrementValue() {
        // Arrange
        val key = "Credits"
        val value = 5

        // Act
        initializeCleverTapAPI()
        cleverTapAPI.decrementValue(key, value)

        // Assert
        verify { coreState.analyticsManager.decrementValue(key, value) }
    }

    @Test
    fun test_getProperty_whenPersonalizationEnabled() {
        // Arrange
        val propertyName = "UserType"
        val expectedValue = "Premium"
        coreState.config.enablePersonalization(true)
        every { coreState.localDataStore.getProfileProperty(propertyName) } returns expectedValue

        // Act
        initializeCleverTapAPI()
        val actualValue = cleverTapAPI.getProperty(propertyName)

        // Assert
        assertEquals(expectedValue, actualValue)
        verify { coreState.localDataStore.getProfileProperty(propertyName) }
    }

    @Test
    fun test_getProperty_whenPersonalizationDisabled() {
        // Arrange
        val propertyName = "UserLevel"
        coreState.config.enablePersonalization(false)

        // Act
        initializeCleverTapAPI()
        val actualValue = cleverTapAPI.getProperty(propertyName)

        // Assert
        assertEquals(null, actualValue)
        verify(exactly = 0) { coreState.localDataStore.getProfileProperty(any()) }
    }

    // =========================
    // IN-APP NOTIFICATION MANAGEMENT TESTS
    // =========================

    @Test
    fun test_discardInAppNotifications() {

        initializeCleverTapAPI()
        // Arrange
        coreState.config.isAnalyticsOnly = true

        // Act
        cleverTapAPI.discardInAppNotifications()

        // Assert
        verify(exactly = 0) { coreState.inAppController.discardInApps(any()) }

        // Arrange
        coreState.config.isAnalyticsOnly = false

        // Act
        cleverTapAPI.discardInAppNotifications()

        // Assert
        verify { coreState.inAppController.discardInApps(any()) }
    }

    @Test
    fun test_resumeInAppNotifications() {

        // Arrange
        coreState.config.isAnalyticsOnly = true
        initializeCleverTapAPI()

        // Act
        cleverTapAPI.resumeInAppNotifications()

        // Assert
        verify(exactly = 0) { coreState.inAppController.resumeInApps() }

        // Arrange
        coreState.config.isAnalyticsOnly = false

        // Act
        cleverTapAPI.resumeInAppNotifications()

        // Assert
        verify { coreState.inAppController.resumeInApps() }
    }

    @Test
    fun test_suspendInAppNotifications() {

        // Arrange
        coreState.config.isAnalyticsOnly = true
        initializeCleverTapAPI()

        // Act
        cleverTapAPI.suspendInAppNotifications()

        // Assert
        verify(exactly = 0) { coreState.inAppController.suspendInApps() }

        // Arrange
        coreState.config.isAnalyticsOnly = false

        // Act
        cleverTapAPI.suspendInAppNotifications()

        // Assert
        verify { coreState.inAppController.suspendInApps() }
    }

    @Test
    fun test_fetchInApps_analyticsOnly_false() {

        // Arrange
        coreState.config.isAnalyticsOnly = false
        initializeCleverTapAPI()
        val expectedJson = cleverTapAPI.getFetchRequestAsJson(Constants.FETCH_TYPE_IN_APPS)

        val callback = mockk<FetchInAppsCallback>()

        // Act
        cleverTapAPI.fetchInApps(callback)

        // Assert
        val jsonSlot = slot<JSONObject>()
        verifyOrder {
            coreState.callbackManager.fetchInAppsCallback = callback
            coreState.analyticsManager.sendFetchEvent(capture(jsonSlot))
        }
        assertEquals(expectedJson.toString(), jsonSlot.captured.toString())
    }

    @Test
    fun test_delegation_for_variants_method() {

        // Arrange
        initializeCleverTapAPI()

        // do not test actual data it is handled in underlying test classes.
        // act
        cleverTapAPI.variants()

        // verify delegation
        verify { coreState.varCache.variants() }
    }

    // SDK-6395: Java returned null / did nothing for a null argument; these must not throw.

    @Test
    fun getDevicePushToken_nullType_returnsNull() {
        initializeCleverTapAPI()
        every { coreState.pushProviders.getCachedToken(null) } returns null

        assertNull(cleverTapAPI.getDevicePushToken(null))
        verify { coreState.pushProviders.getCachedToken(null) }
    }

    @Test
    fun getPushToken_nullType_returnsNull() {
        initializeCleverTapAPI()
        every { coreState.pushProviders.getCachedToken(null) } returns null

        assertNull(cleverTapAPI.getPushToken(null))
        verify { coreState.pushProviders.getCachedToken(null) }
    }

    @Test
    fun removeCleverTapIDListener_null_isNoOp() {
        initializeCleverTapAPI()

        cleverTapAPI.removeCleverTapIDListener(null)
    }

    @Test
    fun removeVariablesChangedCallbacks_null_isNoOp() {
        initializeCleverTapAPI()

        cleverTapAPI.removeVariablesChangedCallback(null)
        cleverTapAPI.removeOneTimeVariablesChangedCallback(null)

        verify {
            coreState.cTVariables.removeVariablesChangedCallback(null)
            coreState.cTVariables.removeOneTimeVariablesChangedHandler(null)
        }
    }

    @Test
    fun setRequestDevicePushTokenListener_null_doesNotThrow() {
        initializeCleverTapAPI()

        cleverTapAPI.setRequestDevicePushTokenListener(null)
    }

    @Test
    fun setSCDomainListener_null_withKnownDomain_doesNotThrow() {
        every { coreState.networkManager.getDomain(EventGroup.REGULAR) } returns "eu1.clevertap-prod.com"
        initializeCleverTapAPI()

        cleverTapAPI.setSCDomainListener(null)

        assertNull(coreState.callbackManager.scDomainListener)
    }

    @Test
    fun setSCDomainListener_withKnownDomain_notifiesTheSCDomain() {
        every { coreState.networkManager.getDomain(EventGroup.REGULAR) } returns "eu1.clevertap-prod.com"
        val listener = mockk<SCDomainListener>(relaxed = true)
        initializeCleverTapAPI()

        cleverTapAPI.setSCDomainListener(listener)

        verify { listener.onSCDomainAvailable(Utils.getSCDomain("eu1.clevertap-prod.com")) }
    }

    @Test
    fun inboxActivityListener_messageDidClick_recordsClickAndNotifiesListeners() {
        initializeCleverTapAPI()
        val itemListener = mockk<InboxMessageListener>(relaxed = true)
        val buttonListener = mockk<InboxMessageButtonListener>(relaxed = true)
        cleverTapAPI.setCTInboxMessageListener(itemListener)
        cleverTapAPI.setInboxMessageButtonListener(buttonListener)
        val message = CTInboxMessage(JSONObject().put(Constants.KEY_ID, "m1"))
        val data = Bundle()
        val keyValue = hashMapOf("k" to "v")

        cleverTapAPI.inboxActivityListener.messageDidClick(null, 2, message, data, keyValue, 1)

        verify { coreState.analyticsManager.pushInboxMessageStateEvent(true, message, data) }
        verify { itemListener.onInboxItemClicked(message, 2, 1) }
        verify { buttonListener.onInboxButtonClick(keyValue) }
    }

    @Test
    fun inboxActivityListener_messageDidClick_withoutKeyValues_doesNotNotifyButtonListener() {
        initializeCleverTapAPI()
        val buttonListener = mockk<InboxMessageButtonListener>(relaxed = true)
        cleverTapAPI.setInboxMessageButtonListener(buttonListener)
        val message = CTInboxMessage(JSONObject().put(Constants.KEY_ID, "m1"))

        cleverTapAPI.inboxActivityListener.messageDidClick(null, 0, message, null, null, -1)

        verify { coreState.analyticsManager.pushInboxMessageStateEvent(true, message, null) }
        verify(exactly = 0) { buttonListener.onInboxButtonClick(any()) }
    }

    @Test
    fun inboxActivityListener_messageDidShow_unreadMessage_recordsViewedAndMarksRead() {
        val inboxController = mockk<CTInboxController>(relaxed = true)
        val dao = mockk<CTMessageDAO>()
        every { dao.toJSON() } returns JSONObject().put(Constants.KEY_ID, "m1").put(Constants.KEY_IS_READ, false)
        every { inboxController.getMessageForId("m1") } returns dao
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()
        val data = Bundle()

        cleverTapAPI.inboxActivityListener.messageDidShow(
            null,
            CTInboxMessage(JSONObject().put(Constants.KEY_ID, "m1")),
            data,
        )

        verify { coreState.analyticsManager.pushInboxMessageStateEvent(false, match { it.messageId == "m1" }, data) }
        verify { inboxController.markReadInboxMessage(match { it?.messageId == "m1" }) }
    }

    @Test
    fun inboxActivityListener_messageDidShow_readMessage_recordsNothing() {
        val inboxController = mockk<CTInboxController>(relaxed = true)
        val dao = mockk<CTMessageDAO>()
        every { dao.toJSON() } returns JSONObject().put(Constants.KEY_ID, "m1").put(Constants.KEY_IS_READ, true)
        every { inboxController.getMessageForId("m1") } returns dao
        every { coreState.controllerManager.ctInboxController } returns inboxController
        initializeCleverTapAPI()

        cleverTapAPI.inboxActivityListener.messageDidShow(
            null,
            CTInboxMessage(JSONObject().put(Constants.KEY_ID, "m1")),
            null,
        )

        verify(exactly = 0) { coreState.analyticsManager.pushInboxMessageStateEvent(any(), any(), any()) }
        verify(exactly = 0) { inboxController.markReadInboxMessage(any<CTInboxMessage>()) }
    }

    // List/Map and ArrayList/HashMap arguments (SDK-6445), source compatibility: apps pass either form, both compile
    // against the List/Map parameters and reach the SDK with the same data.

    @Test
    fun multiValues_acceptListAndArrayList_withTheSameResult() {
        initializeCleverTapAPI()

        cleverTapAPI.addMultiValuesForKey("Skills", listOf("Java", "Kotlin"))
        cleverTapAPI.addMultiValuesForKey("Skills", arrayListOf("Java", "Kotlin"))
        cleverTapAPI.setMultiValuesForKey("Skills", listOf("Go"))
        cleverTapAPI.setMultiValuesForKey("Skills", arrayListOf("Go"))
        cleverTapAPI.removeMultiValuesForKey("Skills", listOf("Go"))
        cleverTapAPI.removeMultiValuesForKey("Skills", arrayListOf("Go"))

        verify(exactly = 2) { coreState.analyticsManager.addMultiValuesForKey("Skills", listOf("Java", "Kotlin")) }
        verify(exactly = 2) { coreState.analyticsManager.setMultiValuesForKey("Skills", listOf("Go")) }
        verify(exactly = 2) { coreState.analyticsManager.removeMultiValuesForKey("Skills", listOf("Go")) }
    }

    @Test
    fun inboxIds_acceptListAndArrayList_withTheSameResult() {
        initializeCleverTapAPI()
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController

        cleverTapAPI.deleteInboxMessagesForIDs(listOf("m1", "m2"))
        cleverTapAPI.deleteInboxMessagesForIDs(arrayListOf("m1", "m2"))
        cleverTapAPI.markReadInboxMessagesForIDs(listOf("m3"))
        cleverTapAPI.markReadInboxMessagesForIDs(arrayListOf("m3"))

        verify(exactly = 2) { inboxController.deleteInboxMessagesForIDs(listOf("m1", "m2")) }
        verify(exactly = 2) { inboxController.markReadInboxMessagesForIDs(listOf("m3")) }
    }

    @Test
    fun pushChargedEvent_acceptsMapAndHashMap_withTheSameResult() {
        initializeCleverTapAPI()
        val details = mapOf("Amount" to 10)
        val items = listOf(mapOf("Product" to "Pen"))

        cleverTapAPI.pushChargedEvent(details, items)
        cleverTapAPI.pushChargedEvent(
            hashMapOf<String, Any?>("Amount" to 10),
            arrayListOf(hashMapOf<String, Any?>("Product" to "Pen")),
        )

        verify(exactly = 2) { coreState.analyticsManager.pushChargedEvent(details, items) }
    }

    @Test
    fun displayUnitElementEvents_acceptMapAndHashMap_withTheSameResult() {
        initializeCleverTapAPI()
        val properties = mapOf("wzrk_element_id" to "cta")

        cleverTapAPI.pushDisplayUnitElementClickedEventForID("unit-1", properties)
        cleverTapAPI.pushDisplayUnitElementClickedEventForID(
            "unit-1",
            hashMapOf<String, Any?>("wzrk_element_id" to "cta"),
        )
        cleverTapAPI.pushDisplayUnitElementViewedEventForID("unit-1", properties)
        cleverTapAPI.pushDisplayUnitElementViewedEventForID(
            "unit-1",
            hashMapOf<String, Any?>("wzrk_element_id" to "cta"),
        )

        verify(exactly = 2) { coreState.analyticsManager.pushDisplayUnitElementClickedEventForID("unit-1", properties) }
        verify(exactly = 2) { coreState.analyticsManager.pushDisplayUnitElementViewedEventForID("unit-1", properties) }
    }

    // 8.x binary-compatibility bridges (SDK-6445): apps and wrappers compiled against 8.x call the ArrayList/HashMap
    // signatures. The bridges are hidden from Java and Kotlin source, so these tests call them the way a compiled
    // 8.x app reaches them: by name and exact parameter types.

    private fun callBridge(name: String, types: List<Class<*>>, vararg args: Any?) {
        val bridge = CleverTapAPI::class.java.getMethod(name, *types.toTypedArray())
        assertTrue(bridge.isSynthetic, "$name$types must stay hidden from Java and Kotlin source")
        bridge.invoke(cleverTapAPI, *args)
    }

    @Test
    fun bridges_multiValues_withArrayList_delegateToListMethods() {
        initializeCleverTapAPI()
        val values = arrayListOf<String?>("Java", null)
        val types = listOf(String::class.java, ArrayList::class.java)

        callBridge("addMultiValuesForKey", types, "Skills", values)
        callBridge("setMultiValuesForKey", types, "Skills", values)
        callBridge("removeMultiValuesForKey", types, "Skills", values)

        verify { coreState.analyticsManager.addMultiValuesForKey("Skills", listOf("Java", null)) }
        verify { coreState.analyticsManager.setMultiValuesForKey("Skills", listOf("Java", null)) }
        verify { coreState.analyticsManager.removeMultiValuesForKey("Skills", listOf("Java", null)) }
    }

    @Test
    fun bridges_inboxIds_withArrayList_delegateToListMethods() {
        initializeCleverTapAPI()
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController
        val ids = arrayListOf("m1", "m2")

        callBridge("deleteInboxMessagesForIDs", listOf(ArrayList::class.java), ids)
        callBridge("markReadInboxMessagesForIDs", listOf(ArrayList::class.java), ids)

        verify { inboxController.deleteInboxMessagesForIDs(listOf("m1", "m2")) }
        verify { inboxController.markReadInboxMessagesForIDs(listOf("m1", "m2")) }
    }

    @Test
    fun bridges_pushChargedEvent_withHashMapAndArrayList_delegates() {
        initializeCleverTapAPI()
        val details = hashMapOf<String, Any?>("Amount" to 10)
        val items = arrayListOf(hashMapOf<String, Any?>("Product" to "Pen"))

        callBridge("pushChargedEvent", listOf(HashMap::class.java, ArrayList::class.java), details, items)

        verify { coreState.analyticsManager.pushChargedEvent(mapOf("Amount" to 10), listOf(mapOf("Product" to "Pen"))) }
    }

    @Test
    fun bridges_displayUnitElementEvents_withHashMap_delegate() {
        initializeCleverTapAPI()
        val properties = hashMapOf<String, Any?>("wzrk_element_id" to "cta")
        val types = listOf(String::class.java, HashMap::class.java)

        callBridge("pushDisplayUnitElementClickedEventForID", types, "unit-1", properties)
        callBridge("pushDisplayUnitElementViewedEventForID", types, "unit-1", properties)

        verify {
            coreState.analyticsManager.pushDisplayUnitElementClickedEventForID(
                "unit-1",
                mapOf("wzrk_element_id" to "cta"),
            )
        }
        verify {
            coreState.analyticsManager.pushDisplayUnitElementViewedEventForID(
                "unit-1",
                mapOf("wzrk_element_id" to "cta"),
            )
        }
    }

    @Test
    fun bridges_withNullArguments_passNullOn_asAn8xJavaCallerWould() {
        initializeCleverTapAPI()

        callBridge("addMultiValuesForKey", listOf(String::class.java, ArrayList::class.java), "Skills", null)
        callBridge("pushChargedEvent", listOf(HashMap::class.java, ArrayList::class.java), null, null)
        callBridge("pushDisplayUnitElementViewedEventForID", listOf(String::class.java, HashMap::class.java), "u", null)

        verify { coreState.analyticsManager.addMultiValuesForKey("Skills", null) }
        verify { coreState.analyticsManager.pushChargedEvent(null, null) }
        verify { coreState.analyticsManager.pushDisplayUnitElementViewedEventForID("u", null) }
    }
}
