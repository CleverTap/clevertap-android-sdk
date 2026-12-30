package com.clevertap.android.sdk.login

import android.content.Context
import com.clevertap.android.sdk.AnalyticsManager
import com.clevertap.android.sdk.BaseCallbackManager
import com.clevertap.android.sdk.CTLockManager
import com.clevertap.android.sdk.CallbackManager
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.ControllerManager
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.DeviceInfo
import com.clevertap.android.sdk.LocalDataStore
import com.clevertap.android.sdk.SessionManager
import com.clevertap.android.sdk.cryption.CryptHandler
import com.clevertap.android.sdk.db.DBManager
import com.clevertap.android.sdk.events.BaseEventQueueManager
import com.clevertap.android.sdk.events.EventGroup
import com.clevertap.android.sdk.inbox.InboxV2Bridge
import com.clevertap.android.sdk.network.ContentFetchManager
import com.clevertap.android.sdk.network.fetch.FetchTrigger
import com.clevertap.android.sdk.pushnotification.PushProviders
import com.clevertap.android.sdk.task.CTExecutorFactory
import com.clevertap.android.sdk.task.MockCTExecutors
import com.clevertap.android.sdk.validation.ValidationResultStack
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.verify
import io.mockk.verifyOrder
import java.util.concurrent.CountDownLatch
import kotlin.test.assertTrue
import org.junit.Ignore
import org.junit.Test

class LoginControllerTest : BaseTestCase() {

    private lateinit var context: Context
    private lateinit var config: CleverTapInstanceConfig
    private lateinit var deviceInfo: DeviceInfo
    private lateinit var validationResultStack: ValidationResultStack
    private lateinit var baseEventQueueManager: BaseEventQueueManager
    private lateinit var analyticsManager: AnalyticsManager
    private lateinit var coreMetaData: CoreMetaData
    private lateinit var controllerManager: ControllerManager
    private lateinit var sessionManager: SessionManager
    private lateinit var localDataStore: LocalDataStore
    private lateinit var callbackManager: BaseCallbackManager
    private lateinit var dbManager: DBManager
    private lateinit var ctLockManager: CTLockManager
    private lateinit var cryptHandler: CryptHandler
    private lateinit var pushProviders: PushProviders
    private lateinit var loginController: LoginController
    private lateinit var loginInfoProvider: LoginInfoProvider
    private lateinit var contentFetchManager: ContentFetchManager
    private lateinit var inboxV2Bridge: InboxV2Bridge

    override fun setUp() {
        super.setUp()
        context = mockk(relaxed = true)
        config = mockk(relaxed = true)
        deviceInfo = mockk(relaxed = true)
        validationResultStack = mockk(relaxed = true)
        baseEventQueueManager = mockk(relaxed = true)
        analyticsManager = mockk(relaxed = true)
        coreMetaData = mockk(relaxed = true)
        controllerManager = mockk(relaxed = true)
        sessionManager = mockk(relaxed = true)
        localDataStore = mockk(relaxed = true)
        callbackManager = mockk(relaxed = true)
        dbManager = mockk(relaxed = true)
        ctLockManager = mockk(relaxed = true)
        cryptHandler = mockk(relaxed = true)
        pushProviders = mockk(relaxed = true)
        contentFetchManager = mockk(relaxed = true)
        inboxV2Bridge = mockk(relaxed = true)

        every { controllerManager.pushProviders } returns pushProviders

        loginInfoProvider =
            LoginInfoProvider(
                context,
                config,
            )
        loginController =
            LoginController(
                context,
                config,
                deviceInfo,
                validationResultStack,
                baseEventQueueManager,
                analyticsManager,
                coreMetaData,
                controllerManager,
                sessionManager,
                localDataStore,
                callbackManager,
                dbManager,
                ctLockManager,
                loginInfoProvider,
                contentFetchManager,
                inboxV2Bridge,
            )
    }

    @Test
    fun `asyncProfileSwitchUser should reset profile and update data`() {
        val profile = mapOf("Name" to "John Doe", "Email" to "john.doe@example.com")
        val cacheGuid = "12345"
        val cleverTapID = "54321"

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )

            loginController.asyncProfileSwitchUser(profile, cacheGuid, cleverTapID)
        }

        verifyOrder {
            coreMetaData.isCurrentUserOptedOut = false
            pushProviders.forcePushDeviceToken(false)
            baseEventQueueManager.flushQueueSync(context, EventGroup.REGULAR, null, true)
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            // Arbitration window must be abandoned BEFORE the fetch jobs are cancelled, so the
            // previous user's buffered in-app is dropped rather than shown to the new user.
            controllerManager.inAppController!!.abandonAppLaunchArbitration()
            contentFetchManager.cancelAllResponseJobs()
            dbManager.clearQueues(context)
            CoreMetaData.setActivityCount(1)
            sessionManager.destroySession()
            deviceInfo.forceUpdateDeviceId(cacheGuid)
            callbackManager.notifyUserProfileInitialized(cacheGuid)
            localDataStore.changeUser()
            deviceInfo.setCurrentUserOptOutStateFromStorage()
            deviceInfo.setSystemEventsAllowedStateFromStorage()
            analyticsManager.forcePushAppLaunchedEvent()
            analyticsManager.pushProfile(profile)
            pushProviders.forcePushDeviceToken(true)
            controllerManager.inAppFCManager!!.changeUser(any())
        }
    }

    @Test
    fun `asyncProfileSwitchUser closes the previous user's broadcast runs`() {
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)

            loginController.asyncProfileSwitchUser(mapOf("Name" to "John Doe"), "12345", "54321")
        }

        // Ended is recorded and flushed under the previous user, before the device id changes.
        verifyOrder {
            pushProviders.endLiveUpdateBroadcastRuns("user_switch")
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            deviceInfo.forceUpdateDeviceId("12345")
        }
    }

    @Test
    fun `asyncProfileSwitchUser finishes the switch when ending the broadcast runs fails`() {
        every { pushProviders.endLiveUpdateBroadcastRuns(any()) } throws IllegalStateException("boom")

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)

            loginController.asyncProfileSwitchUser(mapOf("Name" to "John Doe"), "12345", "54321")
        }

        verifyOrder {
            pushProviders.endLiveUpdateBroadcastRuns("user_switch")
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            deviceInfo.forceUpdateDeviceId("12345")
            analyticsManager.forcePushAppLaunchedEvent()
            pushProviders.forcePushDeviceToken(true)
        }
    }

    @Test
    fun `asyncProfileSwitchUser drops the previous user's waiting in-apps before the first events of the new user`() {
        // App Launched and the profile push run at once and can save an in-app for the new user.
        // The clear must come before them, or it would remove that in-app too.
        val profile = mapOf("Name" to "John Doe")
        val inAppController = controllerManager.inAppController!!

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)

            loginController.asyncProfileSwitchUser(profile, "12345", "54321")
        }

        verifyOrder {
            inAppController.clearQueuedInApps()
            sessionManager.destroySession()
            analyticsManager.forcePushAppLaunchedEvent()
            analyticsManager.pushProfile(profile)
        }
        verify(exactly = 1) { inAppController.clearQueuedInApps() }
    }

    @Test
    fun `asyncProfileSwitchUser when null cacheGuid`() {
        val profile = mapOf("Name" to "John Doe", "Email" to "john.doe@example.com")
        val cacheGuid = null
        val cleverTapID = "54321"

        every { config.enableCustomCleverTapId } returns false
        every { deviceInfo.forceNewDeviceID() } just runs

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )

            loginController.asyncProfileSwitchUser(profile, cacheGuid, cleverTapID)
        }

        verifyOrder {
            coreMetaData.isCurrentUserOptedOut = false
            pushProviders.forcePushDeviceToken(false)
            baseEventQueueManager.flushQueueSync(context, EventGroup.REGULAR, null, true)
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            // Arbitration window must be abandoned BEFORE the fetch jobs are cancelled, so the
            // previous user's buffered in-app is dropped rather than shown to the new user.
            controllerManager.inAppController!!.abandonAppLaunchArbitration()
            contentFetchManager.cancelAllResponseJobs()
            dbManager.clearQueues(context)
            CoreMetaData.setActivityCount(1)
            sessionManager.destroySession()
            deviceInfo.forceNewDeviceID()
            localDataStore.changeUser()
            callbackManager.notifyUserProfileInitialized(any())
            deviceInfo.setCurrentUserOptOutStateFromStorage()
            deviceInfo.setSystemEventsAllowedStateFromStorage()
            analyticsManager.forcePushAppLaunchedEvent()
            analyticsManager.pushProfile(profile)
            pushProviders.forcePushDeviceToken(true)
            controllerManager.inAppFCManager!!.changeUser(any())
        }
    }

    @Test
    fun `asyncProfileSwitchUser when null profile`() {
        val profile: Map<String, Any>? = null
        val cacheGuid = "12345"
        val cleverTapID = "54321"

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )

            loginController.asyncProfileSwitchUser(profile, cacheGuid, cleverTapID)
        }

        verifyOrder {
            coreMetaData.isCurrentUserOptedOut = false
            pushProviders.forcePushDeviceToken(false)
            baseEventQueueManager.flushQueueSync(context, EventGroup.REGULAR, null, true)
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            // Arbitration window must be abandoned BEFORE the fetch jobs are cancelled, so the
            // previous user's buffered in-app is dropped rather than shown to the new user.
            controllerManager.inAppController!!.abandonAppLaunchArbitration()
            contentFetchManager.cancelAllResponseJobs()
            dbManager.clearQueues(context)
            CoreMetaData.setActivityCount(1)
            sessionManager.destroySession()
            deviceInfo.forceUpdateDeviceId(cacheGuid)
            callbackManager.notifyUserProfileInitialized(cacheGuid)
            localDataStore.changeUser()
            deviceInfo.setCurrentUserOptOutStateFromStorage()
            deviceInfo.setSystemEventsAllowedStateFromStorage()
            analyticsManager.forcePushAppLaunchedEvent()
            pushProviders.forcePushDeviceToken(true)
            controllerManager.inAppFCManager!!.changeUser(any())
        }
        verify(exactly = 0) { analyticsManager.pushProfile(any()) }
    }

    @Test
    fun `asyncProfileSwitchUser triggers bridge submit exactly once with respectThrottle=false`() {
        val profile = mapOf("Name" to "John Doe")
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)

            loginController.asyncProfileSwitchUser(profile, "12345", "54321")
        }

        verify(exactly = 1) { inboxV2Bridge.submit(FetchTrigger.SYSTEM, null) }
    }

    @Test
    fun `asyncProfileSwitchUser flushes REGULAR queue then submits inbox V2 fetch on user switch`() {
        val profile = mapOf("Name" to "John Doe")
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)

            loginController.asyncProfileSwitchUser(profile, "12345", "54321")
        }

        // resetInbox (main callable) → flushQueueSync → submit (scheduled task).
        // The flush runs before submit so the new user's ARP is in SharedPreferences
        // before the inbox FETCH request header is built.
        verifyOrder {
            controllerManager.ctInboxController = null
            baseEventQueueManager.flushQueueSync(context, EventGroup.REGULAR)
            inboxV2Bridge.submit(FetchTrigger.SYSTEM, null)
        }
    }

    @Test
    fun `asyncProfileSwitchUser when null cachedGuid and custom ID is enabled`() {
        val profile = mapOf("Name" to "John Doe", "Email" to "john.doe@example.com")
        val cacheGuid = null
        val cleverTapID = "1234"

        every { config.enableCustomCleverTapId } returns true

        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )

            loginController.asyncProfileSwitchUser(profile, cacheGuid, cleverTapID)
        }

        verifyOrder {
            coreMetaData.isCurrentUserOptedOut = false
            pushProviders.forcePushDeviceToken(false)
            baseEventQueueManager.flushQueueSync(context, EventGroup.REGULAR, null, true)
            baseEventQueueManager.flushQueueSync(context, EventGroup.PUSH_NOTIFICATION_VIEWED, null, true)
            // Arbitration window must be abandoned BEFORE the fetch jobs are cancelled, so the
            // previous user's buffered in-app is dropped rather than shown to the new user.
            controllerManager.inAppController!!.abandonAppLaunchArbitration()
            contentFetchManager.cancelAllResponseJobs()
            dbManager.clearQueues(context)
            CoreMetaData.setActivityCount(1)
            sessionManager.destroySession()
            deviceInfo.forceUpdateCustomCleverTapID(cleverTapID)
            localDataStore.changeUser()
            callbackManager.notifyUserProfileInitialized(any())
            deviceInfo.setCurrentUserOptOutStateFromStorage()
            deviceInfo.setSystemEventsAllowedStateFromStorage()
            analyticsManager.forcePushAppLaunchedEvent()
            analyticsManager.pushProfile(profile)
            pushProviders.forcePushDeviceToken(true)
            controllerManager.inAppFCManager!!.changeUser(any())
        }
    }

    @Ignore("Run this test locally")
    @Test
    fun `test notifyChangeUserCallback`() {
        // Arrange
        val cm = CallbackManager(cleverTapInstanceConfig, deviceInfo)
        val expectedChangeUserCallbackList = ArrayList<ChangeUserCallback>()

        (1..10).forEach { _ ->
            expectedChangeUserCallbackList.add(
                mockk<ChangeUserCallback> { every { onChangeUser(any(), any()) } just runs },
            )
        }
        expectedChangeUserCallbackList.forEach { cm.addChangeUserCallback(it) }
        val loginController =
            LoginController(
                context,
                config,
                deviceInfo,
                validationResultStack,
                baseEventQueueManager,
                analyticsManager,
                coreMetaData,
                controllerManager,
                sessionManager,
                localDataStore,
                cm,
                dbManager,
                ctLockManager,
                loginInfoProvider,
                contentFetchManager,
                inboxV2Bridge,
            )
        // Act
        loginController.notifyChangeUserCallback()
        // Assert
        expectedChangeUserCallbackList.forEach { verifyOrder { it.onChangeUser(any(), any()) } }
    }

    @Ignore("Run this test locally")
    @Test
    fun `test notifyChangeUserCallback thread safety`() {
        // Arrange
        val cm = CallbackManager(cleverTapInstanceConfig, deviceInfo)
        val mockChangeUserCallback = mockk<ChangeUserCallback> { every { onChangeUser(any(), any()) } just runs }
        val loginController =
            LoginController(
                context,
                config,
                deviceInfo,
                validationResultStack,
                baseEventQueueManager,
                analyticsManager,
                coreMetaData,
                controllerManager,
                sessionManager,
                localDataStore,
                cm,
                dbManager,
                ctLockManager,
                loginInfoProvider,
                contentFetchManager,
                inboxV2Bridge,
            )

        var isPassed = true
        var ex: Exception? = null
        // CountDownLatch to wait for all threads to finish
        val latch = CountDownLatch(50)

        // Act
        (1..50).forEach { _ ->
            Thread {
                try {
                    (1..100000).forEach { _ -> cm.addChangeUserCallback(mockChangeUserCallback) }
                } catch (e: ArrayIndexOutOfBoundsException) {
                    ex = e
                    isPassed = false
                } finally {
                    latch.countDown()
                }
            }
                .start()
        }
        Thread {
            try {
                loginController.notifyChangeUserCallback()
            } catch (e: ConcurrentModificationException) {
                ex = e
                isPassed = false
            }
        }
            .start()
        latch.await()

        // Assert
        assertTrue(isPassed, "Exceptions must not be thrown but this is thrown $ex")
    }
}
