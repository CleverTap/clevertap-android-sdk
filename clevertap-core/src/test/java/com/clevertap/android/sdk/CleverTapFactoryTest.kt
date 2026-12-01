package com.clevertap.android.sdk

import com.clevertap.android.sdk.task.CTExecutorFactory
import com.clevertap.android.sdk.task.MockCTExecutors
import com.clevertap.android.shared.test.BaseTestCase
import com.clevertap.android.shared.test.Constant.Companion
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.spyk
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.*
import org.junit.runner.*
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CleverTapFactoryTest : BaseTestCase() {

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
    }

    @Test
    fun test_getCoreState_returnsNonNull() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullCoreMetaData() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.coreMetaData)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullValidationResultStack() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.validationResultStack)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullCTLockManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.cTLockManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullMainLooperHandler() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.mainLooperHandler)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullInstanceConfig() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.config)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveInstanceConfigWithActIdActTokenSameAsPassedConfig() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertEquals(Companion.ACC_ID, coreState.config.accountId)
        assertEquals(Companion.ACC_TOKEN, coreState.config.accountToken)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullEventMediator() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.eventMediator)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullLocalDataStore() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.localDataStore)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullDeviceInfo() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.deviceInfo)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullCallbackManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.callbackManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullSessionManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.sessionManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullDBManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.databaseManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullControllerManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.controllerManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullInAppFCManagerInsideControllerManager() {
        // SDK-6254: InAppFCManager is built on the device-id barrier, which getCoreState posts to
        // the per-account serial queue. MockCTExecutors runs that queue inline, so the manager is
        // wired onto the returned CoreState by the time getCoreState() returns.
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )
            val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
            assertNotNull(coreState.controllerManager.inAppFCManager)
        }
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullNetworkManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.networkManager)
    }

    @Test
    fun test_getCoreState_deviceScopedBuild_oneComponentFailing_doesNotSkipTheRest() {
        // SDK-6254 (reviewer M2): the device-id barrier builds the stores and the frequency-cap
        // managers as isolated steps. A failure in one (here: the in-app store fails to open) must
        // NOT skip the others — on develop these were separate serial-queue tasks, so one throwing
        // never stopped the rest. Reproduce the failure and assert the FC managers are still built.
        val failingStoreProvider = spyk(StoreProvider.getInstance())
        every { failingStoreProvider.provideInAppStore(any(), any(), any(), any()) } throws
            RuntimeException("simulated storage error")

        mockkStatic(CTExecutorFactory::class) {
            mockkObject(StoreProvider.Companion) {
                every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)
                every { StoreProvider.getInstance() } returns failingStoreProvider

                val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")

                // The failing component is null, but the independent ones after it are still built.
                assertNull(coreState.storeRegistry.inAppStore)
                assertNotNull(coreState.controllerManager.inAppFCManager)
                assertNotNull(coreState.controllerManager.ndFCManager)
            }
        }
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullEventQueueManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.baseEventQueueManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullAnalyticsManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.analyticsManager)
    }

    @Test
    fun test_getCoreState_RegistersInAppControllerForUserChange() {
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns MockCTExecutors(cleverTapInstanceConfig)
            val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
            assertTrue(coreState.callbackManager.changeUserCallbackList.contains(coreState.inAppController))
        }
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullInAppController() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.inAppController)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullInControllerInsideControllerManager() {
        // Create instance first to avoid stackoverflow error
        CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )
            val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
            assertNotNull(coreState.controllerManager.inAppController)
        }
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullCTFeatureFlagsControllerInsideControllerManager() {
        // Create instance first to avoid stackoverflow error
        CleverTapAPI.instanceWithConfig(application, cleverTapInstanceConfig)
        mockkStatic(CTExecutorFactory::class) {
            every { CTExecutorFactory.executors(any()) } returns
                MockCTExecutors(
                    cleverTapInstanceConfig,
                )
            val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
            assertNotNull(coreState.controllerManager.ctFeatureFlagsController)
        }
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullLocationManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.locationManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullPushProviders() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.pushProviders)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullActivityLifeCycleManager() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.activityLifeCycleManager)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullLoginController() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.loginController)
    }

    @Test
    fun test_getCoreState_ReturnedObjectMustHaveNonNullCryptHandler() {
        val coreState = CleverTapFactory.getCoreState(application, cleverTapInstanceConfig, "12345")
        assertNotNull(coreState.cryptHandler)
    }
}
