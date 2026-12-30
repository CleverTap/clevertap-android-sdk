package com.clevertap.android.sdk

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.clevertap.android.sdk.AnalyticsManagerBundler.notificationClickedJson
import com.clevertap.android.sdk.AnalyticsManagerBundler.notificationViewedJson
import com.clevertap.android.sdk.AnalyticsManagerBundler.wzrkBundleToJson
import com.clevertap.android.sdk.displayunits.CTDisplayUnitController
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit
import com.clevertap.android.sdk.events.BaseEventQueueManager
import com.clevertap.android.sdk.events.FlattenedEventData
import com.clevertap.android.sdk.inapp.CTInAppNotification
import com.clevertap.android.sdk.inapp.InAppPreviewHandler
import com.clevertap.android.sdk.inbox.CTInboxController
import com.clevertap.android.sdk.inbox.CTInboxMessage
import com.clevertap.android.sdk.pushnotification.preview.PushPreviewStore
import com.clevertap.android.sdk.task.CTExecutors
import com.clevertap.android.sdk.task.MockCTExecutors
import com.clevertap.android.sdk.task.Task
import com.clevertap.android.sdk.utils.CTJsonConverter
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.utils.UriHelper
import com.clevertap.android.sdk.validation.ValidationConfig
import com.clevertap.android.sdk.validation.pipeline.ChargedEventItemsValidationResult
import com.clevertap.android.sdk.validation.pipeline.EventDataValidationResult
import com.clevertap.android.sdk.validation.pipeline.EventNameValidationResult
import com.clevertap.android.sdk.validation.pipeline.PropertyKeyValidationResult
import com.clevertap.android.sdk.validation.pipeline.ValidationPipelineProvider
import io.mockk.MockKAnnotations
import io.mockk.called
import io.mockk.clearAllMocks
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.verify
import java.util.concurrent.Callable
import java.util.concurrent.Future
import kotlin.apply
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnalyticsManagerTest {

    // Helper function to compare JSONObjects by their string representation
    private fun JSONObject.isEqualTo(other: JSONObject): Boolean {
        return this.toString() == other.toString()
    }

    private lateinit var analyticsManagerSUT: AnalyticsManager
    private lateinit var coreState: MockCoreStateKotlin
    private val cleverTapInstanceConfig = CleverTapFixtures.provideCleverTapInstanceConfig()

    @MockK(relaxed = true) private lateinit var validationPipelineProvider: ValidationPipelineProvider

    @MockK(relaxed = true) private lateinit var validationConfig: ValidationConfig

    @MockK(relaxed = true) private lateinit var localDataStore: LocalDataStore

    @MockK(relaxed = true) private lateinit var eventQueueManager: BaseEventQueueManager

    @MockK(relaxed = true) private lateinit var context: Context

    @MockK(relaxed = true) private lateinit var timeProvider: Clock

    @MockK(relaxed = true) private lateinit var inAppPreviewHandler: InAppPreviewHandler

    @MockK(relaxed = true) private lateinit var pushPreviewStore: PushPreviewStore

    private val bundleIdCheck =
        Bundle().apply {
            putString("wzrk_pn", "wzrk_pn")
            putString("wzrk_id", "duplicate-id")
            putString("wzrk_pid", "pid")
            putString("wzrk_someid", "someid")
        }

    private val bundlePidCheck =
        Bundle().apply {
            putString("wzrk_pn", "wzrk_pn")
            putString("wzrk_id", "duplicate-id")
            putString("wzrk_pid", "pid")
            putString("wzrk_someid", "someid")
            putBoolean("wzrk_dd", true)
        }

    private val jsonIdCheck = { wzrkBundleToJson(bundleIdCheck) }

    @Before
    fun setUp() {
        MockKAnnotations.init(this)
        coreState = MockCoreStateKotlin(cleverTapInstanceConfig)
        analyticsManagerSUT =
            AnalyticsManager(
                context,
                cleverTapInstanceConfig,
                eventQueueManager,
                validationPipelineProvider,
                validationConfig,
                coreState.coreMetaData,
                coreState.deviceInfo,
                coreState.callbackManager,
                coreState.controllerManager,
                coreState.cTLockManager,
                timeProvider,
                MockCTExecutors(),
                localDataStore,
                inAppPreviewHandler,
                pushPreviewStore,
            )
    }

    @After
    fun tearDown() {
        clearAllMocks()
    }

    @Test
    fun `clevertap does not process push notification viewed or clicked event if it is not from clevertap`() {
        val bundle =
            Bundle().apply {
                putString("some", "random")
                putString("non clevertap", "bundle")
            }

        analyticsManagerSUT.pushNotificationViewedEvent(bundle)
        analyticsManagerSUT.pushNotificationClickedEvent(bundle)

        verify { eventQueueManager wasNot called }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap does not process push notification viewed event if wzrk_id is not present`() {
        val bundle =
            Bundle().apply {
                putString("some", "random")
                putString("non clevertap", "bundle")
                putString("wzrk_pid", "pid")
            }

        analyticsManagerSUT.pushNotificationViewedEvent(bundle)
        analyticsManagerSUT.pushNotificationClickedEvent(bundle)
        verify { eventQueueManager wasNot called }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap does not process duplicate PN viewed within 2 seconds - case 2nd notif in 200ms`() {
        val json = notificationViewedJson(jsonIdCheck())

        every { timeProvider.currentTimeMillis() } returns 10000

        // send PN first time
        analyticsManagerSUT.pushNotificationViewedEvent(bundleIdCheck)

        verify {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.NV_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        // setup again, 200 ms has passed
        every { timeProvider.currentTimeMillis() } returns 10200

        // Send duplicate PN
        analyticsManagerSUT.pushNotificationViewedEvent(bundleIdCheck)

        // verify it was not called again, one time was from before
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.NV_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap processes PN viewed for same wzrk_id if separated by a span of greater than 2 seconds`() {

        val json = notificationViewedJson(jsonIdCheck())

        every { timeProvider.currentTimeMillis() } returns 10000

        // send PN first time
        analyticsManagerSUT.pushNotificationViewedEvent(bundleIdCheck)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.NV_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        // setup again, 10000 ms has passed
        every { timeProvider.currentTimeMillis() } returns 20000

        // Send duplicate PN
        analyticsManagerSUT.pushNotificationViewedEvent(bundleIdCheck)

        // verify queue event called again
        verify(exactly = 2) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.NV_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap does not process PN Clicked if SDK is set to analytics only`() {
        cleverTapInstanceConfig.isAnalyticsOnly = true

        // send PN first time
        analyticsManagerSUT.pushNotificationClickedEvent(bundleIdCheck)

        verify { eventQueueManager wasNot called }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap does not process duplicate (same wzrk_id) PN clicked within 2 seconds - case 2nd click happens in 200ms`() {

        val json = notificationClickedJson(jsonIdCheck())
        every { timeProvider.currentTimeMillis() } returns 0

        // send PN first time
        analyticsManagerSUT.pushNotificationClickedEvent(bundleIdCheck)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        // setup again, 2000 ms has passed
        every { timeProvider.currentTimeMillis() } returns 200

        // Send duplicate PN
        analyticsManagerSUT.pushNotificationClickedEvent(bundleIdCheck)

        // verify it was not called again, one time was from before
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `clevertap processes PN clicked for same wzrk_id if separated by a span of greater than 5 seconds`() {

        val json = notificationClickedJson(jsonIdCheck())
        every { timeProvider.currentTimeMillis() } returns 10000

        // send PN first time
        analyticsManagerSUT.pushNotificationClickedEvent(bundleIdCheck)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        every { timeProvider.currentTimeMillis() } returns 15001

        // Send duplicate PN
        analyticsManagerSUT.pushNotificationClickedEvent(bundleIdCheck)

        // verify queue event called again
        verify(exactly = 2) {
            eventQueueManager.queueEvent(
                context,
                match { json.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
        confirmVerified(eventQueueManager)
    }

    @Test
    fun `dedupeCheckKey used wzrk_id incase wzrk_dd key is false or not present`() {
        val key1 = analyticsManagerSUT.dedupeCheckKey(bundleIdCheck)
        assertEquals("duplicate-id", key1)

        val bundleIdCheckKeyFalse =
            Bundle().apply {
                putString("wzrk_pn", "wzrk_pn")
                putString("wzrk_id", "duplicate-id")
                putString("wzrk_pid", "pid")
                putString("wzrk_someid", "someid")
                putString("wzrk_dd", "false")
            }

        val key2 = analyticsManagerSUT.dedupeCheckKey(bundleIdCheckKeyFalse)
        assertEquals("duplicate-id", key2)
    }

    @Test
    fun `dedupeCheckKey used wzrk_pid incase wzrk_dd key is true string or boolean`() {

        val key1 = analyticsManagerSUT.dedupeCheckKey(bundlePidCheck)
        assertEquals("pid", key1)

        val bundlePidCheckString =
            Bundle().apply {
                putString("wzrk_pn", "wzrk_pn")
                putString("wzrk_id", "duplicate-id")
                putString("wzrk_pid", "pid")
                putString("wzrk_someid", "someid")
                putString("wzrk_dd", "TRUE")
            }

        val key2 = analyticsManagerSUT.dedupeCheckKey(bundlePidCheckString)
        assertEquals("pid", key2)
    }

    @Test
    fun `dedupeCheckKey uses wzrk_pid for a Live Update without wzrk_dd`() {
        val liveUpdate =
            Bundle().apply {
                putString("wzrk_pn", "wzrk_pn")
                putString("wzrk_id", "duplicate-id")
                putString("wzrk_pid", "pid")
                putString("wzrk_la", "true")
            }

        assertEquals("pid", analyticsManagerSUT.dedupeCheckKey(liveUpdate))
    }

    @Test
    fun `clevertap dedupe check is based on wzrk_pid only if flag (wzrk_dd) is enabled`() {

        // Setup
        val notif1 =
            Bundle().apply {
                putString("wzrk_pn", "wzrk_pn")
                putString("wzrk_id", "wzrk_id_1111")
                putString("wzrk_someid", "someid1111")
                putString("wzrk_dd", "true")

                putString("wzrk_pid", "same_pid")
            }

        val notif2 =
            Bundle().apply {
                putString("wzrk_pn", "wzrk_pn")
                putString("wzrk_id", "wzrk_id_2222")
                putString("wzrk_someid", "someid2222")
                putString("wzrk_dd", "true")

                putString("wzrk_pid", "same_pid")
            }

        val wzrkJson = wzrkBundleToJson(notif1)
        val expectedJson = notificationClickedJson(wzrkJson)

        every { timeProvider.currentTimeMillis() } returns 0

        // ACT : send PN first time
        analyticsManagerSUT.pushNotificationClickedEvent(notif1)

        // Validate
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedJson.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        // More setup, 100ms passed
        every { timeProvider.currentTimeMillis() } returns 100

        // ACT : send PN second time
        analyticsManagerSUT.pushNotificationClickedEvent(notif2)

        // Validate
        confirmVerified(eventQueueManager)
    }

    @Test
    fun test_incrementValue_nullValue_noAction() {
        analyticsManagerSUT.incrementValue("abc", null)

        verify { validationPipelineProvider wasNot called }
    }

    @Test
    fun test_incrementValue_valueIsPassed_incrementIntValue() {
        mockCleanObjectKey("int_score")

        val commandObj: JSONObject = JSONObject().put(Constants.COMMAND_INCREMENT, 10)
        val updateObj = JSONObject().put("int_score", commandObj)

        analyticsManagerSUT.incrementValue("int_score", 10)

        verify {
            eventQueueManager.pushBasicProfile(
                match { updateObj.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_incrementValue_validationFails() {
        mockCleanObjectKey("int_score", true)

        analyticsManagerSUT.incrementValue("int_score", 10)

        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_decrementValue_nullValue_noAction() {
        analyticsManagerSUT.decrementValue("abc", null)

        verify { validationPipelineProvider wasNot called }
    }

    @Test
    fun test_decrementValue_valueIsPassed_decrementIntValue() {
        mockCleanObjectKey("decr_int_score")

        val commandObj: JSONObject = JSONObject().put(Constants.COMMAND_DECREMENT, 10)
        val updateObj = JSONObject().put("decr_int_score", commandObj)

        every { coreState.localDataStore.getProfileProperty("decr_int_score") } returns 30

        analyticsManagerSUT.decrementValue("decr_int_score", 10)

        verify {
            eventQueueManager.pushBasicProfile(
                match { updateObj.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_decrementValue_validationFails() {
        mockCleanObjectKey("int_score", true)

        analyticsManagerSUT.decrementValue("int_score", 10)

        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_removeValueForKey_when_key_identity() {
        val key = "Identity"
        mockCleanObjectKey(key)

        analyticsManagerSUT.removeValueForKey(key)

        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_removeValueForKey_when_key_identity_is_lowercase() {
        val key = "identity"
        mockCleanObjectKey(key)

        analyticsManagerSUT.removeValueForKey(key)
        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_removeValueForKey_when_CorrectKey_pushesBasicProfile() {
        val commandObj: JSONObject = JSONObject().put(Constants.COMMAND_DELETE, true)
        val updateObj = JSONObject().put("abc", commandObj)

        mockCleanObjectKey("abc")

        analyticsManagerSUT.removeValueForKey("abc")

        verify {
            eventQueueManager.pushBasicProfile(
                match { updateObj.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_removeValueForKey_validationFails() {
        mockCleanObjectKey("abc", true)

        analyticsManagerSUT.removeValueForKey("abc")

        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_addMultiValuesForKey_when_NullKey_noAction() {
        analyticsManagerSUT.addMultiValuesForKey(null, arrayListOf("a"))

        verify { eventQueueManager wasNot called }
    }

    @Test
    fun test_addMultiValuesForKey_when_CorrectKey_pushesBasicProfile() {
        val commandObj = JSONObject().apply { put(Constants.COMMAND_ADD, JSONArray(arrayListOf("a"))) }
        val fields = JSONObject().apply { put("abc", commandObj) }

        mockMultiValueDataValidation("abc", arrayListOf("a"))

        analyticsManagerSUT.addMultiValuesForKey("abc", arrayListOf("a"))

        // Assert
        verify {
            eventQueueManager.pushBasicProfile(
                match { fields.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_addMultiValuesForKey_when_validationFails() {
        mockMultiValueDataValidation("abc", arrayListOf("a"), true)

        analyticsManagerSUT.addMultiValuesForKey("abc", arrayListOf("a"))

        // Assert
        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_removeMultiValuesForKey_when_CorrectKey_pushesBasicProfile() {
        val commandObj = JSONObject()
        commandObj.put(Constants.COMMAND_REMOVE, JSONArray(arrayListOf("a")))
        val fields = JSONObject()
        fields.put("abc", commandObj)
        mockMultiValueDataValidation("abc", arrayListOf("a"))

        analyticsManagerSUT.removeMultiValuesForKey("abc", arrayListOf("a"))

        verify {
            eventQueueManager.pushBasicProfile(
                match { fields.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_removeMultiValuesForKey_when_validationFails() {
        mockMultiValueDataValidation("abc", arrayListOf("a"), true)

        analyticsManagerSUT.removeMultiValuesForKey("abc", arrayListOf("a"))

        // Assert
        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_setMultiValuesForKey_when_CorrectKey_pushesBasicProfile() {
        val commandObj = JSONObject()
        commandObj.put(Constants.COMMAND_SET, JSONArray(arrayListOf("a")))
        val fields = JSONObject()
        fields.put("abc", commandObj)

        mockMultiValueDataValidation("abc", arrayListOf("a"))

        analyticsManagerSUT.setMultiValuesForKey("abc", arrayListOf("a"))

        verify {
            eventQueueManager.pushBasicProfile(
                match { fields.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_setMultiValuesForKey_when_validationFails() {
        mockMultiValueDataValidation("abc", arrayListOf("a"), true)

        analyticsManagerSUT.setMultiValuesForKey("abc", arrayListOf("a"))

        // Assert
        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_pushProfile_when_nullProfile_noAction() {
        analyticsManagerSUT.pushProfile(null)

        verify { validationPipelineProvider wasNot called }
    }

    @Test
    fun test_pushProfile_when_emptyProfile_noAction() {
        analyticsManagerSUT.pushProfile(emptyMap())

        verify { validationPipelineProvider wasNot called }
    }

    @Test
    fun test_pushProfile_when_nullDeviceId_noAction() {
        val profile = mapOf("key1" to "value1", "key2" to "value2")
        every { coreState.deviceInfo.deviceID } returns null

        analyticsManagerSUT.pushProfile(profile)

        verify { validationPipelineProvider wasNot called }
    }

    @Test
    fun `test_pushProfile checks device id at execution time so a profile pushed before the id resolves is kept`() {
        // SDK-6254: the device-id null check moved from the caller's thread into the queued job.
        // A profile pushed right after start-up on a first launch (device id not resolved yet) must
        // NOT be dropped at call time — it must wait on the serial queue and be pushed once the
        // device-id barrier resolves the id. Capture the queued task, then resolve the id, then run
        // it, and assert the profile is pushed.
        val executors = mockk<CTExecutors>()
        val task = mockk<Task<Void>>(relaxed = true)
        val queuedJob = slot<Callable<Void>>()
        every { executors.postAsyncSafelyTask<Void>() } returns task
        every { task.execute(any(), capture(queuedJob)) } returns Unit

        val sut =
            AnalyticsManager(
                context,
                cleverTapInstanceConfig,
                eventQueueManager,
                validationPipelineProvider,
                validationConfig,
                coreState.coreMetaData,
                coreState.deviceInfo,
                coreState.callbackManager,
                coreState.controllerManager,
                coreState.cTLockManager,
                timeProvider,
                executors,
                localDataStore,
                inAppPreviewHandler,
                pushPreviewStore,
            )

        val profile = mapOf("key1" to "value1")
        mockEventDataValidation(validationPipelineProvider, profile)

        // Device id not resolved yet when the app calls pushProfile.
        every { coreState.deviceInfo.deviceID } returns null
        sut.pushProfile(profile)

        // The task was queued (not dropped at call time), and nothing pushed yet.
        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }

        // The device-id barrier resolves the id, then the queued job runs.
        every { coreState.deviceInfo.deviceID } returns "1234"
        queuedJob.captured.call()

        val expectedJson = JSONObject().put("key1", "value1")
        verify { eventQueueManager.pushBasicProfile(match { expectedJson.isEqualTo(it) }, any(), any()) }
    }

    @Test
    fun test_pushProfile_when_invalidKeys_pushesPartialProfile() {
        val profile = mapOf("key1" to "value1", "" to "value2")
        mockEventDataValidation(validationPipelineProvider, profile)

        every { coreState.deviceInfo.deviceID } returns "1234"

        // Act
        analyticsManagerSUT.pushProfile(profile)

        // Checks
        val expectedJson = JSONObject().put("key1", "value1")
        verify {
            eventQueueManager.pushBasicProfile(
                match { expectedJson.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun test_pushProfile_when_validationFails() {
        val profile = mapOf("key1" to "value1", "key2" to "value2")
        mockEventDataValidation(validationPipelineProvider, profile, true)

        every { coreState.deviceInfo.deviceID } returns "1234"

        // Act
        analyticsManagerSUT.pushProfile(profile)

        verify(exactly = 0) { eventQueueManager.pushBasicProfile(any(), any(), any()) }
    }

    @Test
    fun test_pushProfile_when_validProfile_pushesCompleteProfile() {
        val profile = mapOf("key1" to "value1", "key2" to "value2")
        mockEventDataValidation(validationPipelineProvider, profile)

        every { coreState.deviceInfo.deviceID } returns "1234"

        // Act
        analyticsManagerSUT.pushProfile(profile)

        // Verify
        val expectedJson = JSONObject().put("key1", "value1").put("key2", "value2")
        verify {
            eventQueueManager.pushBasicProfile(
                match { expectedJson.isEqualTo(it) },
                any(),
                any(),
            )
        }
    }

    @Test
    fun `pushAppLaunchedEvent should not queue event when app launched event is disabled`() {
        cleverTapInstanceConfig.setDisableAppLaunchedEvent(true)
        analyticsManagerSUT.pushAppLaunchedEvent()
        assertTrue(coreState.coreMetaData.isAppLaunchPushed)
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushAppLaunchedEvent should not queue event when app launched event is already pushed`() {
        coreState.coreMetaData.isAppLaunchPushed = true
        analyticsManagerSUT.pushAppLaunchedEvent()
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushAppLaunchedEvent should queue app launched event if it was not already pushed`() {
        coreState.coreMetaData.isAppLaunchPushed = false
        analyticsManagerSUT.pushAppLaunchedEvent()
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event -> event.getString(Constants.KEY_EVT_NAME) == Constants.APP_LAUNCHED_EVENT },
                Constants.RAISED_EVENT,
                FlattenedEventData.EventProperties(emptyMap()),
            )
        }
    }

    @Test
    fun `forcePushAppLaunchedEvent should queue app launched event even if it was already pushed`() {
        coreState.coreMetaData.isAppLaunchPushed = true
        analyticsManagerSUT.forcePushAppLaunchedEvent()
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event -> event.getString(Constants.KEY_EVT_NAME) == Constants.APP_LAUNCHED_EVENT },
                Constants.RAISED_EVENT,
                FlattenedEventData.EventProperties(emptyMap()),
            )
        }
    }

    @Test
    fun `pushDefineVarsEvent should queue define vars event`() {
        val json = JSONObject()
        analyticsManagerSUT.pushDefineVarsEvent(json)
        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { data -> json.toString() == data.toString() },
                Constants.DEFINE_VARS_EVENT,
            )
        }
    }

    @Test
    fun `pushDisplayUnitClickedEventForID should queue notification clicked event`() {
        verifyDisplayUnitEventForId(isClicked = true)
    }

    @Test
    fun `pushDisplayUnitClickedEventForID displayController is null`() {
        every { coreState.controllerManager.displayUnitCache } returns null
        analyticsManagerSUT.pushDisplayUnitClickedEventForID("id")

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushDisplayUnitClickedEventForID displayUnit is null`() {
        val displayController = mockk<CTDisplayUnitController>()
        every { displayController.getDisplayUnitForID(any()) } returns null
        every { coreState.controllerManager.displayUnitCache } returns displayController

        analyticsManagerSUT.pushDisplayUnitClickedEventForID("id")

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushDisplayUnitViewedEventForID should queue notification viewed event`() {
        verifyDisplayUnitEventForId(isClicked = false)
    }

    @Test
    fun `pushDisplayUnitViewedEventForID displayController is null`() {
        every { coreState.controllerManager.displayUnitCache } returns null
        analyticsManagerSUT.pushDisplayUnitViewedEventForID("id")

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushDisplayUnitViewedEventForID displayUnit is null`() {
        val displayController = mockk<CTDisplayUnitController>()
        every { displayController.getDisplayUnitForID(any()) } returns null
        every { coreState.controllerManager.displayUnitCache } returns displayController

        analyticsManagerSUT.pushDisplayUnitViewedEventForID("id")

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushDisplayUnitElementClickedEventForID merges additionalProperties including wzrk_element_id`() {
        val displayController = mockk<CTDisplayUnitController>()
        val unitJson = JSONObject().put("wzrk_id", "1234_5678").put("wzrk_pivot", "wzrk_default")
        every { displayController.getDisplayUnitForID(any()) } returns CleverTapDisplayUnit.toDisplayUnit(unitJson)
        every { coreState.controllerManager.displayUnitCache } returns displayController
        mockCleanEventName(Constants.NOTIFICATION_CLICKED_EVENT_NAME)

        val extras =
            HashMap<String, Any>().apply {
                put("wzrk_element_id", "button-1")
                put("action_type", "open_url")
                put("action_url", "https://example.com")
                put("k1", "v1")
            }
        analyticsManagerSUT.pushDisplayUnitElementClickedEventForID("id", extras)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event ->
                    val evtData = event.getJSONObject(Constants.KEY_EVT_DATA)
                    event.getString(Constants.KEY_EVT_NAME) == Constants.NOTIFICATION_CLICKED_EVENT_NAME
                    // wzrk_* enrichment preserved
                    && evtData.optString("wzrk_id") == "1234_5678" &&
                        evtData.optString("wzrk_pivot") == "wzrk_default"
                        // element id flows via additionalProperties
                        && evtData.optString("wzrk_element_id") == "button-1"
                        // additionalProperties merged
                        && evtData.optString("action_type") == "open_url" &&
                        evtData.optString("action_url") == "https://example.com" &&
                        evtData.optString("k1") == "v1"
                },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushDisplayUnitElementViewedEventForID raises Notification Viewed with merged per-slide attribution`() {
        val displayController = mockk<CTDisplayUnitController>()
        val unitJson = JSONObject().put("wzrk_id", "1234_5678").put("wzrk_pivot", "wzrk_default")
        every { displayController.getDisplayUnitForID(any()) } returns CleverTapDisplayUnit.toDisplayUnit(unitJson)
        every { coreState.controllerManager.displayUnitCache } returns displayController
        mockCleanEventName(Constants.NOTIFICATION_VIEWED_EVENT_NAME)

        val extras =
            HashMap<String, Any>().apply {
                put("wzrk_element_id", "1907971814")
                put("wzrk_index", "0")
            }
        analyticsManagerSUT.pushDisplayUnitElementViewedEventForID("id", extras)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event ->
                    val evtData = event.getJSONObject(Constants.KEY_EVT_DATA)
                    event.getString(Constants.KEY_EVT_NAME) == Constants.NOTIFICATION_VIEWED_EVENT_NAME &&
                        evtData.optString("wzrk_element_id") == "1907971814" &&
                        evtData.optString("wzrk_index") == "0" &&
                        evtData.optString("wzrk_id") == "1234_5678" &&
                        evtData.optString("wzrk_pivot") == "wzrk_default"
                },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushDisplayUnitElementClickedEventForID cached wzrk_ wins over caller wzrk_ but novel wzrk_ keys pass through`() {
        val displayController = mockk<CTDisplayUnitController>()
        val unitJson = JSONObject().put("wzrk_id", "real_id")
        every { displayController.getDisplayUnitForID(any()) } returns CleverTapDisplayUnit.toDisplayUnit(unitJson)
        every { coreState.controllerManager.displayUnitCache } returns displayController
        mockCleanEventName(Constants.NOTIFICATION_CLICKED_EVENT_NAME)

        val extras =
            HashMap<String, Any>().apply {
                put("wzrk_id", "spoofed") // collides with cached wzrk_id — cached wins
                put("wzrk_extra", "kept-through") // novel wzrk_ key, not in cached unit — passes through
                put("ok_key", "kept")
            }
        analyticsManagerSUT.pushDisplayUnitElementClickedEventForID("id", extras)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event ->
                    val evtData = event.getJSONObject(Constants.KEY_EVT_DATA)
                    // Cached wzrk_id wins over the caller-supplied collision.
                    evtData.optString("wzrk_id") == "real_id"
                    // Novel wzrk_-prefixed key from caller passes through.
                    && evtData.optString("wzrk_extra") == "kept-through"
                        // Non-wzrk caller key kept.
                        && evtData.optString("ok_key") == "kept"
                },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushDisplayUnitElementClickedEventForID setWzrkParams receives only wzrk_ keys`() {
        val displayController = mockk<CTDisplayUnitController>()
        val unitJson = JSONObject().put("wzrk_id", "1234")
        every { displayController.getDisplayUnitForID(any()) } returns CleverTapDisplayUnit.toDisplayUnit(unitJson)
        every { coreState.controllerManager.displayUnitCache } returns displayController
        mockCleanEventName(Constants.NOTIFICATION_CLICKED_EVENT_NAME)

        val extras =
            HashMap<String, Any>().apply {
                put("action_url", "https://x")
                put("wzrk_element_id", "btn")
            }
        analyticsManagerSUT.pushDisplayUnitElementClickedEventForID("id", extras)

        // coreMetaData.setWzrkParams feeds the wzrk_ref batch header — caller-supplied
        // non-wzrk extras must NOT ride along. coreMetaData is a real instance (see
        // MockCoreStateKotlin), so reading wzrkParams back reflects the latest set.
        val wzrkParams = coreState.coreMetaData.wzrkParams
        assertNotNull(wzrkParams)
        assertFalse(wzrkParams!!.has("action_url"))
        assertEquals("1234", wzrkParams!!.optString("wzrk_id"))
        assertEquals("btn", wzrkParams!!.optString("wzrk_element_id"))
    }

    @Test
    fun `pushDisplayUnitElementViewedEventForID does not block a later click from setting wzrkParams`() {
        val displayController = mockk<CTDisplayUnitController>()
        every { displayController.getDisplayUnitForID(any()) } returns
            CleverTapDisplayUnit.toDisplayUnit(JSONObject().put("wzrk_id", "1234"))
        every { coreState.controllerManager.displayUnitCache } returns displayController
        mockCleanEventName(Constants.NOTIFICATION_CLICKED_EVENT_NAME)
        mockCleanEventName(Constants.NOTIFICATION_VIEWED_EVENT_NAME)

        analyticsManagerSUT.pushDisplayUnitElementViewedEventForID(
            "id",
            hashMapOf<String, Any>("wzrk_element_id" to "slide0_auto_viewed"),
        )
        analyticsManagerSUT.pushDisplayUnitElementClickedEventForID(
            "id",
            hashMapOf<String, Any>("wzrk_element_id" to "slide2_clicked"),
        )
        // setWzrkParams is first-write-wins per session, so a view that set it would
        // lock wzrk_ref to the viewed slide and drop the real click.
        assertEquals("slide2_clicked", coreState.coreMetaData.wzrkParams!!.optString("wzrk_element_id"))
    }

    @Test
    fun `pushDisplayUnitElementClickedEventForID displayController is null`() {
        every { coreState.controllerManager.displayUnitCache } returns null
        analyticsManagerSUT.pushDisplayUnitElementClickedEventForID("id", HashMap())
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    private fun verifyDisplayUnitEventForId(isClicked: Boolean) {
        val displayController = mockk<CTDisplayUnitController>()
        val displayUnitJson = JSONObject()
        val displayUnit = CleverTapDisplayUnit.toDisplayUnit(displayUnitJson)
        every { displayController.getDisplayUnitForID(any()) } returns displayUnit
        every { coreState.controllerManager.displayUnitCache } returns displayController

        val eventName: String
        if (isClicked) {
            eventName = Constants.NOTIFICATION_CLICKED_EVENT_NAME
            mockCleanEventName(eventName)
            analyticsManagerSUT.pushDisplayUnitClickedEventForID("id")
        } else {
            eventName = Constants.NOTIFICATION_VIEWED_EVENT_NAME
            mockCleanEventName(eventName)
            analyticsManagerSUT.pushDisplayUnitViewedEventForID("id")
        }

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                any(),
                match { event ->
                    event.getString(Constants.KEY_EVT_NAME) == eventName &&
                        event.getJSONObject(Constants.KEY_EVT_DATA).toString() == displayUnitJson.toString()
                },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushError should queue error event with activity name is non-null`() {
        mockkObject(CoreMetaData.Companion) {
            val eventName = "Error Occurred"
            mockCleanEventName(eventName)
            val locationKey = "Location"
            val messageKey = "Error Message"
            val codeKey = "Error Code"
            val activityName = "activity"
            every { CoreMetaData.getCurrentActivityName() } returns activityName
            val errorMessage = "message"
            val errorCode = 10

            val eventData =
                mapOf(
                    locationKey to activityName,
                    messageKey to errorMessage,
                    codeKey to errorCode,
                )

            mockEventDataValidation(validationPipelineProvider, eventData)

            analyticsManagerSUT.pushError(errorMessage, errorCode)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { event ->
                        val data = event.getJSONObject(Constants.KEY_EVT_DATA)
                        event.getString(Constants.KEY_EVT_NAME) == eventName &&
                            data.getString(locationKey) == activityName &&
                            data.getString(messageKey) == errorMessage &&
                            data.getInt(codeKey) == errorCode
                    },
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    @Test
    fun `pushError should queue error event with activity name is null`() {
        mockkObject(CoreMetaData.Companion) {
            val eventName = "Error Occurred"
            mockCleanEventName(eventName)
            val locationKey = "Location"
            val messageKey = "Error Message"
            val codeKey = "Error Code"
            val activityName = null
            every { CoreMetaData.getCurrentActivityName() } returns activityName
            val errorMessage = "message"
            val errorCode = 10

            val eventData =
                mapOf(
                    locationKey to "Unknown",
                    messageKey to errorMessage,
                    codeKey to errorCode,
                )

            mockEventDataValidation(validationPipelineProvider, eventData)

            analyticsManagerSUT.pushError(errorMessage, errorCode)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { event ->
                        val data = event.getJSONObject(Constants.KEY_EVT_DATA)
                        event.getString(Constants.KEY_EVT_NAME) == eventName &&
                            data.getString(locationKey) == "Unknown" &&
                            data.getString(messageKey) == errorMessage &&
                            data.getInt(codeKey) == errorCode
                    },
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    @Test
    fun `fetchFeatureFlags should do nothing when analytics is disabled`() {
        cleverTapInstanceConfig.isAnalyticsOnly = true
        analyticsManagerSUT.fetchFeatureFlags()
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `fetchFeatureFlags should queue fetch event when analytics is enabled`() {
        cleverTapInstanceConfig.isAnalyticsOnly = false
        val expectedJson = JSONObject()
        val notif = JSONObject()
        notif.put(Constants.KEY_T, Constants.FETCH_TYPE_FF)
        expectedJson.put(Constants.KEY_EVT_NAME, Constants.WZRK_FETCH)
        expectedJson.put(Constants.KEY_EVT_DATA, notif)

        analyticsManagerSUT.fetchFeatureFlags()

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedJson.isEqualTo(it) },
                Constants.FETCH_EVENT,
            )
        }
    }

    @Test
    fun `sendPingEvent should queue ping event`() {
        val event = JSONObject().apply { put("test", "test") }

        analyticsManagerSUT.sendPingEvent(event)
        verify(exactly = 1) { eventQueueManager.queueEvent(context, event, Constants.PING_EVENT) }
    }

    @Test
    fun `sendDataEvent should queue data event`() {
        val event = JSONObject().apply { put("test", "test") }
        analyticsManagerSUT.sendDataEvent(event)
        verify(exactly = 1) { eventQueueManager.queueEvent(context, event, Constants.DATA_EVENT) }
    }

    @Test
    fun `pushEvent should not queue event when event name is null or empty`() {
        analyticsManagerSUT.pushEvent(null, emptyMap())
        analyticsManagerSUT.pushEvent("", emptyMap())
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushEvent should queue event with empty actions when eventActions is null`() {
        val eventName = "Test Event"
        mockCleanEventName(eventName)
        mockEventDataValidation(validationPipelineProvider, null)

        analyticsManagerSUT.pushEvent(eventName, null)

        val expectedJson = JSONObject()
        expectedJson.put(Constants.KEY_EVT_NAME, eventName)
        expectedJson.put(Constants.KEY_EVT_DATA, JSONObject())

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedJson.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushEvent should queue event with valid name and actions`() {
        val eventName = "Test Event"
        val prop1 = "prop1"
        val value1 = "value1"
        val prop2 = "prop2"
        val value2 = 123
        val eventActions = mapOf(prop1 to value1, prop2 to value2)
        mockCleanEventName(eventName)
        mockEventDataValidation(validationPipelineProvider, eventActions)

        analyticsManagerSUT.pushEvent(eventName, eventActions)

        val expectedJson = JSONObject()
        expectedJson.put(Constants.KEY_EVT_NAME, eventName)
        val expectedActions = JSONObject().put(prop1, value1).put(prop2, value2)
        expectedJson.put(Constants.KEY_EVT_DATA, expectedActions)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedJson.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushEvent should not queue event when event name validation fails`() {
        val eventName = "Test Event"
        val prop1 = "prop1"
        val value1 = "value1"
        val prop2 = "prop2"
        val value2 = 123
        val eventActions = mapOf(prop1 to value1, prop2 to value2)
        mockCleanEventName(eventName, true)
        mockEventDataValidation(validationPipelineProvider, eventActions)

        analyticsManagerSUT.pushEvent(eventName, eventActions)

        verify(exactly = 0) { validationPipelineProvider.eventDataPipeline.execute(any(), any()) }
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushEvent should not queue event when event data validation fails`() {
        val eventName = "Test Event"
        val prop1 = "prop1"
        val value1 = "value1"
        val prop2 = "prop2"
        val value2 = 123
        val eventActions = mapOf(prop1 to value1, prop2 to value2)
        mockCleanEventName(eventName)
        mockEventDataValidation(validationPipelineProvider, eventActions, true)

        analyticsManagerSUT.pushEvent(eventName, eventActions)

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushChargedEvent should not queue event when details are null`() {
        analyticsManagerSUT.pushChargedEvent(null, arrayListOf())
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushChargedEvent should not queue event when items are null`() {
        analyticsManagerSUT.pushChargedEvent(hashMapOf(), null)
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushChargedEvent should not when chargedDetails validation fails`() {
        val amountKey = "Amount"
        val amountValue = 300
        val nameKey = "Name"
        val name1 = "name1"
        val name2 = "name2"
        val chargeDetails = hashMapOf<String, Any>(amountKey to amountValue)
        val item1 = hashMapOf<String, Any>(nameKey to name1)
        val item2 = hashMapOf<String, Any>(nameKey to name2)
        val items = arrayListOf(item1, item2)

        // Mock event data validation for chargeDetails
        mockEventDataValidation(validationPipelineProvider, chargeDetails, true)

        analyticsManagerSUT.pushChargedEvent(chargeDetails, items)

        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushChargedEvent should queue charged event`() {
        val amountKey = "Amount"
        val amountValue = 300
        val nameKey = "Name"
        val name1 = "name1"
        val name2 = "name2"
        val chargeDetails = hashMapOf<String, Any>(amountKey to amountValue)
        val item1 = hashMapOf<String, Any>(nameKey to name1)
        val item2 = hashMapOf<String, Any>(nameKey to name2)
        val items = arrayListOf(item1, item2)

        // Mock charged event items validation (for the ArrayList)
        every {
            validationPipelineProvider.chargedEventItemsValidationPipeline.execute(items, validationConfig)
        } returns
            mockk<ChargedEventItemsValidationResult> {
                every { shouldDrop() } returns false
                every { itemsCount } returns 10
            }

        // Mock event data validation for chargeDetails
        mockEventDataValidation(validationPipelineProvider, chargeDetails)

        // Mock event data validation for each item
        every {
            validationPipelineProvider.eventDataPipeline.execute(
                match<Map<String, Any>> { it[nameKey] == name1 || it[nameKey] == name2 },
                validationConfig,
            )
        } answers
            {
                val itemMap = firstArg<Map<String, Any>>()
                val itemJson = JSONObject().put(nameKey, itemMap[nameKey])
                mockk<EventDataValidationResult> {
                    every { shouldDrop() } returns false
                    every { cleanedData } returns itemJson
                }
            }

        analyticsManagerSUT.pushChargedEvent(chargeDetails, items)

        val expectedEvtData = JSONObject().put(amountKey, amountValue)
        val expectedItems = JSONArray().put(JSONObject().put(nameKey, name1)).put(JSONObject().put(nameKey, name2))
        expectedEvtData.put(Constants.KEY_ITEMS, expectedItems)

        val expectedEvent =
            JSONObject()
                .put(Constants.KEY_EVT_NAME, Constants.CHARGED_EVENT)
                .put(Constants.KEY_EVT_DATA, expectedEvtData)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedEvent.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushChargedEvent should drop item if validation fails`() {
        val amountKey = "Amount"
        val amountValue = 300
        val nameKey = "Name"
        val name1 = "name1"
        val name2 = "name2"
        val chargeDetails = hashMapOf<String, Any>(amountKey to amountValue)
        val item1 = hashMapOf<String, Any>(nameKey to name1)
        val item2 = hashMapOf<String, Any>(nameKey to name2)
        val items = arrayListOf(item1, item2)

        // Mock charged event items validation (for the ArrayList)
        every {
            validationPipelineProvider.chargedEventItemsValidationPipeline.execute(items, validationConfig)
        } returns
            mockk<ChargedEventItemsValidationResult> {
                every { shouldDrop() } returns false
                every { itemsCount } returns 10
            }

        // Mock event data validation for chargeDetails
        mockEventDataValidation(validationPipelineProvider, chargeDetails)

        // Mock event data validation for each item
        every {
            validationPipelineProvider.eventDataPipeline.execute(
                match<Map<String, Any>> { it[nameKey] == name1 || it[nameKey] == name2 },
                validationConfig,
            )
        } answers
            {
                val itemMap = firstArg<Map<String, Any>>()
                val itemJson = JSONObject().put(nameKey, itemMap[nameKey])
                mockk<EventDataValidationResult> {
                    every { shouldDrop() } returns true
                    every { cleanedData } returns itemJson
                }
            }

        analyticsManagerSUT.pushChargedEvent(chargeDetails, items)

        val expectedEvtData = JSONObject().put(amountKey, amountValue)
        val expectedItems = JSONArray()
        expectedEvtData.put(Constants.KEY_ITEMS, expectedItems)

        val expectedEvent =
            JSONObject()
                .put(Constants.KEY_EVT_NAME, Constants.CHARGED_EVENT)
                .put(Constants.KEY_EVT_DATA, expectedEvtData)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedEvent.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `pushInAppNotificationStateEvent for click should queue notification clicked event`() {
        verifyPushInAppNotificationStateEvent(true)
    }

    @Test
    fun `pushInAppNotificationStateEvent for view should queue notification viewed event`() {
        verifyPushInAppNotificationStateEvent(false)
    }

    private fun verifyPushInAppNotificationStateEvent(isClicked: Boolean) {
        mockkStatic(CTJsonConverter::class) {
            val inAppNotification = mockk<CTInAppNotification>(relaxed = true)
            val wzrkFields = JSONObject().apply { put("test", "test") }
            every { CTJsonConverter.getWzrkFields(inAppNotification) } returns wzrkFields

            val customData = Bundle().apply { putString("key", "value") }

            analyticsManagerSUT.pushInAppNotificationStateEvent(
                isClicked,
                inAppNotification,
                customData,
            )

            val expectedEvtData = JSONObject()
            expectedEvtData.put("test", "test")
            expectedEvtData.put("key", "value")

            val expectedEvent = JSONObject()
            val eventName =
                if (isClicked) {
                    Constants.NOTIFICATION_CLICKED_EVENT_NAME
                } else {
                    Constants.NOTIFICATION_VIEWED_EVENT_NAME
                }
            expectedEvent.put(Constants.KEY_EVT_NAME, eventName)
            expectedEvent.put(Constants.KEY_EVT_DATA, expectedEvtData)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { expectedEvent.isEqualTo(it) },
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
            if (isClicked) {
                assertEquals(wzrkFields, coreState.coreMetaData.wzrkParams)
            }
        }
    }

    @Test
    fun `pushInboxMessageStateEvent for click should queue notification clicked event`() {
        verifyPushInboxMessageStateEvent(true)
    }

    @Test
    fun `pushInboxMessageStateEvent for view should queue notification viewed event`() {
        verifyPushInboxMessageStateEvent(false)
    }

    @Test
    fun `pushInboxMessageStateEvent viewed includes the message wzrk_mid in evtData`() {
        verifyPushInboxMessageStateEventIncludesId(isClicked = false)
    }

    @Test
    fun `pushInboxMessageStateEvent clicked includes the message wzrk_mid in evtData`() {
        verifyPushInboxMessageStateEventIncludesId(isClicked = true)
    }

    @Test
    fun `Viewed event for V1 message does NOT include wzrk_mid`() {
        verifyV1MessageOmitsId(isClicked = false)
    }

    @Test
    fun `Clicked event for V1 message does NOT include wzrk_mid`() {
        verifyV1MessageOmitsId(isClicked = true)
    }

    @Test
    fun `wzrk_mid absent when inbox controller is null`() {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "msg-xyz"
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()
            every { coreState.controllerManager.ctInboxController } returns null

            val captured = slot<JSONObject>()
            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    context,
                    capture(captured),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(false, inboxMessage, null)

            val evtData = captured.captured.getJSONObject(Constants.KEY_EVT_DATA)
            assertFalse(evtData.has("wzrk_mid"))
        }
    }

    private fun verifyV1MessageOmitsId(isClicked: Boolean) {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "msg-v1"
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()
            val inboxController = mockk<CTInboxController>(relaxed = true)
            every { coreState.controllerManager.ctInboxController } returns inboxController
            every { inboxController.isV2Message("msg-v1") } returns false

            val captured = slot<JSONObject>()
            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    context,
                    capture(captured),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(isClicked, inboxMessage, null)

            val expectedEventName =
                if (isClicked) {
                    Constants.NOTIFICATION_CLICKED_EVENT_NAME
                } else {
                    Constants.NOTIFICATION_VIEWED_EVENT_NAME
                }
            assertEquals(expectedEventName, captured.captured.getString(Constants.KEY_EVT_NAME))
            val evtData = captured.captured.getJSONObject(Constants.KEY_EVT_DATA)
            assertFalse(evtData.has("wzrk_mid"))
        }
    }

    @Test
    fun `two rapid Viewed events for same message — only first queues`() {
        verifyRapidRepeatSuppressed(isClicked = false)
    }

    @Test
    fun `two rapid Clicked events for same message — only first queues`() {
        verifyRapidRepeatSuppressed(isClicked = true)
    }

    @Test
    fun `Viewed is skipped for V2 message when isRead=true`() {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "m-v2-read"
            every { inboxMessage.isRead } returns true
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()
            val inboxController = mockk<CTInboxController>(relaxed = true)
            every { coreState.controllerManager.ctInboxController } returns inboxController
            every { inboxController.isV2Message("m-v2-read") } returns true

            analyticsManagerSUT.pushInboxMessageStateEvent(false, inboxMessage, null)

            verify(exactly = 0) {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    @Test
    fun `Viewed on V1 message fires even when isRead=true`() {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "m-v1-read"
            every { inboxMessage.isRead } returns true
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()
            val inboxController = mockk<CTInboxController>(relaxed = true)
            every { coreState.controllerManager.ctInboxController } returns inboxController
            every { inboxController.isV2Message("m-v1-read") } returns false

            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(false, inboxMessage, null)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    @Test
    fun `Clicked on isRead=true message still queues`() {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "m-read"
            every { inboxMessage.isRead } returns true
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()

            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(true, inboxMessage, null)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    @Test
    fun `Viewed on isRead=false message fires normally`() {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "m-unread"
            every { inboxMessage.isRead } returns false
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()

            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(false, inboxMessage, null)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    private fun verifyRapidRepeatSuppressed(isClicked: Boolean) {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "msg-rapid"
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()

            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(isClicked, inboxMessage, null)
            analyticsManagerSUT.pushInboxMessageStateEvent(isClicked, inboxMessage, null)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    any(),
                    any(),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
        }
    }

    private fun verifyPushInboxMessageStateEventIncludesId(isClicked: Boolean) {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            every { inboxMessage.messageId } returns "msg-xyz"
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns JSONObject()
            val inboxController = mockk<CTInboxController>(relaxed = true)
            every { coreState.controllerManager.ctInboxController } returns inboxController
            every { inboxController.isV2Message("msg-xyz") } returns true

            val captured = slot<JSONObject>()
            val future = mockk<Future<*>>()
            every {
                eventQueueManager.queueEvent(
                    context,
                    capture(captured),
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            } returns future

            analyticsManagerSUT.pushInboxMessageStateEvent(isClicked, inboxMessage, null)

            val expectedEventName =
                if (isClicked) {
                    Constants.NOTIFICATION_CLICKED_EVENT_NAME
                } else {
                    Constants.NOTIFICATION_VIEWED_EVENT_NAME
                }
            assertEquals(expectedEventName, captured.captured.getString(Constants.KEY_EVT_NAME))
            val evtData = captured.captured.getJSONObject(Constants.KEY_EVT_DATA)
            assertEquals("msg-xyz", evtData.getString("wzrk_mid"))
        }
    }

    private fun verifyPushInboxMessageStateEvent(isClicked: Boolean) {
        mockkStatic(CTJsonConverter::class) {
            val inboxMessage = mockk<CTInboxMessage>(relaxed = true)
            val wzrkFields = JSONObject().apply { put("test", "test") }
            every { CTJsonConverter.getWzrkFields(inboxMessage) } returns wzrkFields
            val inboxController = mockk<CTInboxController>(relaxed = true)
            every { coreState.controllerManager.ctInboxController } returns inboxController
            every { inboxController.isV2Message(any()) } returns true

            val customData = Bundle().apply { putString("key", "value") }

            analyticsManagerSUT.pushInboxMessageStateEvent(isClicked, inboxMessage, customData)

            val expectedEvtData = JSONObject()
            expectedEvtData.put("test", "test")
            expectedEvtData.put("wzrk_mid", "")
            expectedEvtData.put("key", "value")

            val expectedEvent = JSONObject()
            val eventName =
                if (isClicked) {
                    Constants.NOTIFICATION_CLICKED_EVENT_NAME
                } else {
                    Constants.NOTIFICATION_VIEWED_EVENT_NAME
                }
            expectedEvent.put(Constants.KEY_EVT_NAME, eventName)
            expectedEvent.put(Constants.KEY_EVT_DATA, expectedEvtData)

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { expectedEvent.isEqualTo(it) },
                    Constants.RAISED_EVENT,
                    any<FlattenedEventData.EventProperties>(),
                )
            }
            if (isClicked) {
                assertEquals(wzrkFields, coreState.coreMetaData.wzrkParams)
            }
        }
    }

    @Test
    fun `raiseEventForGeofences should queue event and set location`() {
        val eventName = "geofence_event"
        val lat: Double = 34.05
        val lng: Double = -118.25
        val propKey = "prop"
        val propValue = "value"
        val geofenceProperties =
            JSONObject().apply {
                put("triggered_lat", lat)
                put("triggered_lng", lng)
                put(propKey, propValue)
            }

        val future = mockk<Future<*>>()
        every { eventQueueManager.queueEvent(any(), any(), any()) } returns future

        analyticsManagerSUT.raiseEventForGeofences(eventName, geofenceProperties)

        val expectedEventData = JSONObject().apply { put(propKey, propValue) }
        val expectedEvent =
            JSONObject().apply {
                put(Constants.KEY_EVT_NAME, eventName)
                put(Constants.KEY_EVT_DATA, expectedEventData)
            }

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedEvent.isEqualTo(it) },
                Constants.RAISED_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }

        val location = coreState.coreMetaData.locationFromUser
        assertEquals(lat, location!!.latitude, absoluteTolerance = 0.0)
        assertEquals(lng, location!!.longitude, absoluteTolerance = 0.0)
    }

    @Test
    fun `raiseEventForSignedCall should queue event`() {
        val eventName = "signed_call_event"
        val eventProperties = JSONObject().apply { put("prop", "value") }

        val future = mockk<Future<*>>()
        every { eventQueueManager.queueEvent(any(), any(), any()) } returns future

        val result = analyticsManagerSUT.raiseEventForSignedCall(eventName, eventProperties)

        assertEquals(future, result)

        val expectedEvent =
            JSONObject().apply {
                put(Constants.KEY_EVT_NAME, eventName)
                put(Constants.KEY_EVT_DATA, eventProperties)
            }

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { expectedEvent.isEqualTo(it) },
                Constants.RAISED_EVENT,
            )
        }
    }

    @Test
    fun `recordPageEventWithExtras should queue page event`() {
        val extras =
            JSONObject().apply {
                put("key1", "value1")
                put("key2", "value2")
            }

        analyticsManagerSUT.recordPageEventWithExtras(extras)

        verify(exactly = 1) {
            eventQueueManager.queueEvent(
                context,
                match { extras.isEqualTo(it) },
                Constants.PAGE_EVENT,
            )
        }
    }

    @Test
    fun `pushDeepLink should queue page event with referrer data with install true`() {
        mockkStatic(UriHelper::class) {
            val uri = mockk<Uri>()
            val referrer =
                JSONObject().apply {
                    put("us", "source")
                    put("um", "medium")
                    put("uc", "campaign")
                }
            every { UriHelper.getUrchinFromUri(uri) } returns referrer
            every { uri.toString() } returns "wzrk://test"

            analyticsManagerSUT.pushDeepLink(uri, true)

            val expectedExtras =
                JSONObject().apply {
                    put("us", "source")
                    put("um", "medium")
                    put("uc", "campaign")
                    put("referrer", "wzrk://test")
                    put("install", "true")
                }

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { expectedExtras.isEqualTo(it) },
                    Constants.PAGE_EVENT,
                )
            }

            assertEquals("source", coreState.coreMetaData.source)
            assertEquals("medium", coreState.coreMetaData.medium)
            assertEquals("campaign", coreState.coreMetaData.campaign)
        }
    }

    @Test
    fun `pushDeepLink should queue page event with referrer data with install false`() {
        mockkStatic(UriHelper::class) {
            val uri = mockk<Uri>()
            val referrer =
                JSONObject().apply {
                    put("us", "source")
                    put("um", "medium")
                    put("uc", "campaign")
                }
            every { UriHelper.getUrchinFromUri(uri) } returns referrer
            every { uri.toString() } returns "wzrk://test"

            analyticsManagerSUT.pushDeepLink(uri, false)

            val expectedExtras =
                JSONObject().apply {
                    put("us", "source")
                    put("um", "medium")
                    put("uc", "campaign")
                    put("referrer", "wzrk://test")
                }

            verify(exactly = 1) {
                eventQueueManager.queueEvent(
                    context,
                    match { expectedExtras.isEqualTo(it) },
                    Constants.PAGE_EVENT,
                )
            }

            assertEquals("source", coreState.coreMetaData.source)
            assertEquals("medium", coreState.coreMetaData.medium)
            assertEquals("campaign", coreState.coreMetaData.campaign)
        }
    }

    @Test
    fun `pushDeepLink with null URI`() {
        analyticsManagerSUT.pushDeepLink(null, true)
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushInstallReferrer with url should not queue event if url is null`() {
        analyticsManagerSUT.pushInstallReferrer(null)
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushInstallReferrer with url should not queue event if called twice within 10 seconds`() {
        mockkStatic(Uri::class) {
            mockkStatic(UriHelper::class) {
                every { Uri.parse(any()) } returns mockk()
                every { UriHelper.getUrchinFromUri(any()) } returns JSONObject()

                analyticsManagerSUT.pushInstallReferrer("http://test.com")
                analyticsManagerSUT.pushInstallReferrer("http://test.com")

                verify(exactly = 1) { eventQueueManager.queueEvent(any(), any(), any()) }
            }
        }
    }

    @Test
    fun `pushInstallReferrer with url should queue event`() {
        mockkStatic(Uri::class) {
            mockkStatic(UriHelper::class) {
                val uri = mockk<Uri>()
                every { Uri.parse("wzrk://track?install=true&http://test.com") } returns uri
                every { UriHelper.getUrchinFromUri(uri) } returns JSONObject()
                every { uri.toString() } returns "wzrk://track?install=true&http://test.com"

                analyticsManagerSUT.pushInstallReferrer("http://test.com")

                verify(exactly = 1) { eventQueueManager.queueEvent(any(), any(), any()) }
            }
        }
    }

    @Test
    fun `pushInstallReferrer with params should not queue event if all params are null`() {
        analyticsManagerSUT.pushInstallReferrer(null, null, null)
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
    }

    @Test
    fun `pushInstallReferrer with params should not queue event if already pushed`() {
        mockkStatic(StorageHelper::class) {
            every { StorageHelper.getInt(context, "app_install_status", 0) } returns 1

            analyticsManagerSUT.pushInstallReferrer("source", "medium", "campaign")

            verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any()) }
        }
    }

    @Test
    fun `pushInstallReferrer with params should queue event`() {
        mockkStatic(StorageHelper::class, Uri::class) {
            mockkStatic(UriHelper::class) {
                every { StorageHelper.getInt(context, "app_install_status", 0) } returns 0
                every { StorageHelper.putInt(context, "app_install_status", 1) } returns Unit

                val uri = mockk<Uri>()
                every {
                    Uri.parse("wzrk://track?install=true&utm_source=source&utm_medium=medium&utm_campaign=campaign")
                } returns uri
                every { UriHelper.getUrchinFromUri(uri) } returns JSONObject()
                every { uri.toString() } returns
                    "wzrk://track?install=true&utm_source=source&utm_medium=medium&utm_campaign=campaign"

                analyticsManagerSUT.pushInstallReferrer("source", "medium", "campaign")

                verify(exactly = 1) { eventQueueManager.queueEvent(any(), any(), any()) }
            }
        }
    }

    // SDK-6282: a tapped preview renders only the copy the store saved at push arrival.
    // The tapped intent's own content is used for the lookup and never handed to a renderer.
    @Test
    fun `pushNotificationClickedEvent should handle in-app preview from the trusted store copy`() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "test")
                putString(Constants.WZRK_ACCT_ID_KEY, cleverTapInstanceConfig.accountId)
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_KEY, "{\"type\":\"custom-html\"}")
            }
        val trusted =
            Bundle().apply {
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_KEY, "{\"type\":\"custom-html\"}")
            }
        every { pushPreviewStore.find(extras) } returns trusted

        analyticsManagerSUT.pushNotificationClickedEvent(extras)

        verify(exactly = 1) { inAppPreviewHandler.handleInAppPreview(trusted) }
        verify(exactly = 0) { inAppPreviewHandler.handleInAppPreview(extras) }
    }

    @Test
    fun `pushNotificationClickedEvent should render nothing when the store has no trusted copy`() {
        // A launch intent carries preview fields the SDK never received as a push.
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "true")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html")
                putString(
                    Constants.INAPP_PREVIEW_PUSH_PAYLOAD_KEY,
                    "{\"type\":\"custom-html\",\"d\":{\"html\":\"<p>not stored</p>\"}}",
                )
            }
        every { pushPreviewStore.find(extras) } returns null
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController

        analyticsManagerSUT.pushNotificationClickedEvent(extras)

        verify(exactly = 0) { inAppPreviewHandler.handleInAppPreview(any()) }
        verify(exactly = 0) { inboxController.updateMessages(any()) }
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushNotificationClickedEvent should handle inbox preview from the trusted store copy`() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "test")
                putString(Constants.WZRK_ACCT_ID_KEY, cleverTapInstanceConfig.accountId)
                putString(Constants.INBOX_PREVIEW_PUSH_PAYLOAD_KEY, "{\"msg\":[]}")
            }
        val trusted = Bundle().apply { putString(Constants.INBOX_PREVIEW_PUSH_PAYLOAD_KEY, "{\"msg\":[]}") }
        every { pushPreviewStore.find(extras) } returns trusted
        val inboxController = mockk<CTInboxController>(relaxed = true)
        every { coreState.controllerManager.ctInboxController } returns inboxController

        analyticsManagerSUT.pushNotificationClickedEvent(extras)

        verify { inboxController.updateMessages(any()) }
    }

    @Test
    fun `pushNotificationClickedEvent treats a preview key with a null value as an ordinary push`() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "true")
                putString(Constants.NOTIFICATION_ID_TAG, "campaign-2")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, null)
            }

        analyticsManagerSUT.pushNotificationClickedEvent(extras)

        verify(exactly = 0) { pushPreviewStore.find(any()) }
        verify(exactly = 1) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushNotificationClickedEvent should not consult the store for an ordinary push`() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "true")
                putString(Constants.NOTIFICATION_ID_TAG, "campaign-1")
            }

        analyticsManagerSUT.pushNotificationClickedEvent(extras)

        verify(exactly = 0) { pushPreviewStore.find(any()) }
    }

    // SDK-6282: the viewed event is the trusted sighting for apps that render push themselves.
    // It must fire before the wzrk_id check, because every Send Test carries wzrk_id "0_0".
    @Test
    fun `pushNotificationViewedEvent should remember the push before the id and dedupe checks`() {
        val extras =
            Bundle().apply {
                putString(Constants.NOTIFICATION_TAG, "true")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_KEY, "{\"type\":\"custom-html\"}")
                // no wzrk_id on purpose: the viewed event itself is dropped, the sighting must not be
            }

        analyticsManagerSUT.pushNotificationViewedEvent(extras)

        verify(exactly = 1) { pushPreviewStore.remember(extras) }
        verify(exactly = 0) { eventQueueManager.queueEvent(any(), any(), any(), any()) }
    }

    @Test
    fun `pushNotificationViewedEvent should not remember a bundle that is not from CleverTap`() {
        val extras = Bundle().apply { putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html") }

        analyticsManagerSUT.pushNotificationViewedEvent(extras)

        verify(exactly = 0) { pushPreviewStore.remember(any()) }
    }

    private fun mockCleanObjectKey(key: String?, shouldDrop: Boolean = false) {
        mockPropertyKeyValidation(
            key,
            shouldDrop = shouldDrop,
        )
    }

    private fun mockCleanEventName(name: String?, shouldDrop: Boolean = false) {
        mockEventNameValidation(
            validationPipelineProvider,
            validationConfig,
            name,
            shouldDrop = shouldDrop,
        )
    }

    private fun mockPropertyKeyValidation(
        key: String?,
        shouldDrop: Boolean = false,
    ) {
        every { validationPipelineProvider.propertyKeyPipeline.execute(key, validationConfig) } returns
            mockk<PropertyKeyValidationResult> {
                every { shouldDrop() } returns shouldDrop
                every { cleanedKey } returns key.orEmpty()
            }
    }

    private fun mockEventNameValidation(
        validationPipelineProvider: ValidationPipelineProvider,
        validationConfig: ValidationConfig,
        name: String?,
        shouldDrop: Boolean = false,
    ) {
        every { validationPipelineProvider.eventNamePipeline.execute(name, validationConfig) } returns
            mockk<EventNameValidationResult> {
                every { shouldDrop() } returns shouldDrop
                every { cleanedName } returns name.orEmpty()
            }
    }

    private fun mockEventDataValidation(
        validationPipelineProvider: ValidationPipelineProvider,
        data: Map<String, Any>?,
        shouldDrop: Boolean = false,
    ) {
        val jsonData = JSONObject()
        data?.forEach { (key, value) ->
            // Skip null or empty keys
            if (key.isNotEmpty()) {
                // Skip null values
                if (value !is String || value.isNotEmpty()) {
                    jsonData.put(key, value)
                }
            }
        }

        every { validationPipelineProvider.eventDataPipeline.execute(any<Map<String, Any>>(), any()) } returns
            mockk<EventDataValidationResult> {
                every { shouldDrop() } returns shouldDrop
                every { cleanedData } returns jsonData
            }
    }

    private fun mockMultiValueDataValidation(
        key: String,
        values: List<String>?,
        shouldDrop: Boolean = false,
    ) {
        val jsonData = JSONObject()
        val jsonArray = JSONArray(values ?: emptyList<String>())
        jsonData.put(key, jsonArray)

        every { validationPipelineProvider.multiValueDataPipeline.execute(any(), any()) } returns
            mockk<EventDataValidationResult> {
                every { shouldDrop() } returns shouldDrop
                every { cleanedData } returns jsonData
            }
    }

    @Test
    fun `raiseLiveUpdateLifecycleEvent queues a Live Activity NV event carrying the state`() {
        val bundle =
            Bundle().apply {
                putString("wzrk_activityId", "act-1")
                putString("wzrk_id", "id-1")
            }

        analyticsManagerSUT.raiseLiveUpdateLifecycleEvent(bundle, Constants.LIVE_UPDATE_STATE_STARTED)

        verify {
            eventQueueManager.queueEvent(
                context,
                match {
                    it.optString("evtName") == Constants.LIVE_UPDATE_EVENT_NAME &&
                        it.optJSONObject("evtData")?.optString(Constants.LIVE_UPDATE_STATE_KEY) ==
                            Constants.LIVE_UPDATE_STATE_STARTED
                },
                Constants.NV_EVENT,
                any<FlattenedEventData.EventProperties>(),
            )
        }
    }

    @Test
    fun `raiseLiveUpdateLifecycleEvent ignores an empty bundle`() {
        analyticsManagerSUT.raiseLiveUpdateLifecycleEvent(Bundle(), Constants.LIVE_UPDATE_STATE_ENDED)

        verify(exactly = 0) {
            eventQueueManager.queueEvent(any(), any(), Constants.NV_EVENT, any<FlattenedEventData.EventProperties>())
        }
    }
}
