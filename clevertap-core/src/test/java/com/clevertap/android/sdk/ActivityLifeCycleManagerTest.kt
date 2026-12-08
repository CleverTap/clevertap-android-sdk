package com.clevertap.android.sdk

import android.net.Uri
import android.os.Bundle
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.android.installreferrer.api.ReferrerDetails
import com.clevertap.android.sdk.inbox.InboxV2Bridge
import com.clevertap.android.sdk.network.fetch.FetchTrigger
import com.clevertap.android.sdk.pushnotification.CTPushProviderListener
import com.clevertap.android.sdk.task.MockCTExecutors
import com.clevertap.android.sdk.utils.FakeClock
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.spyk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityLifeCycleManagerTest : BaseTestCase() {

    private lateinit var activityLifeCycleManager: ActivityLifeCycleManager
    private lateinit var listener: CTPushProviderListener
    private lateinit var manifestInfo: ManifestInfo
    private lateinit var coreState: CoreState
    private lateinit var inboxV2Bridge: InboxV2Bridge

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
        coreState = MockCoreStateKotlin(cleverTapInstanceConfig)
        listener = mockk()
        manifestInfo = mockk()
        inboxV2Bridge = mockk(relaxed = true)
        activityLifeCycleManager =
            ActivityLifeCycleManager(
                appCtx,
                cleverTapInstanceConfig,
                coreState.analyticsManager,
                coreState.coreMetaData,
                coreState.sessionManager,
                coreState.pushProviders,
                coreState.callbackManager,
                coreState.inAppController,
                coreState.baseEventQueueManager,
                MockCTExecutors(),
                FakeClock(),
                inboxV2Bridge,
            )
    }

    @Test
    fun test_activityPaused_appForegroundInCoreMetadataMustBeFalse() {
        activityLifeCycleManager.activityPaused()
        assertFalse(CoreMetaData.isAppForeground())
    }

    @Ignore("Failing; disabled in 'Fix failing test cases' (June 2022), needs investigation")
    @Test
    fun test_activityPaused_whenInCurrentSession_LastSessionEpochMustBeSavedInPreference() {
        coreState.coreMetaData.currentSessionId = 100
        activityLifeCycleManager.activityPaused()
        assertNotEquals(
            -1,
            StorageHelper.getInt(
                appCtx,
                StorageHelper.storageKeyWithSuffix(cleverTapInstanceConfig.accountId, Constants.LAST_SESSION_EPOCH),
                -1,
            ),
        )
    }

    @Test
    fun test_activityPaused_whenNotInCurrentSession_LastSessionEpochMustNotBeSavedInPreference() {
        coreState.coreMetaData.currentSessionId = 0
        activityLifeCycleManager.activityPaused()
        assertEquals(
            -1,
            StorageHelper.getInt(
                appCtx,
                StorageHelper.storageKeyWithSuffix(cleverTapInstanceConfig.accountId, Constants.LAST_SESSION_EPOCH),
                -1,
            ),
        )
    }

    @Test
    fun test_appBackgrounded_flushesEventQueue() {
        activityLifeCycleManager.appBackgrounded()
        verify { coreState.baseEventQueueManager.flushOnAppBackground(appCtx) }
    }

    @Test
    fun test_activityPaused_doesNotFlushEventQueue() {
        activityLifeCycleManager.activityPaused()
        verify(exactly = 0) { coreState.baseEventQueueManager.flushOnAppBackground(any()) }
    }

    @Test
    fun test_activityResumed_whenAppLaunchedIsPushed() {
        val geofenceCallback =
            object : GeofenceCallback {
                override fun handleGeoFences(jsonObject: JSONObject) {}

                override fun triggerLocation() {}
            }
        val geofenceCallbackSpy = spyk(geofenceCallback)
        coreState.coreMetaData.isAppLaunchPushed = true
        coreState.callbackManager.geofenceCallback = geofenceCallbackSpy
        activityLifeCycleManager.activityResumed()
        verify { coreState.sessionManager.checkTimeoutSession() }
        verify(exactly = 0) { coreState.analyticsManager.pushAppLaunchedEvent() }
        verify(exactly = 0) { coreState.analyticsManager.fetchFeatureFlags() }
        verify(exactly = 0) { inboxV2Bridge.submit(any(), any()) }
        verify(exactly = 0) { coreState.pushProviders.onTokenRefresh() }
        verify(exactly = 0) { geofenceCallbackSpy.triggerLocation() }
        verify { coreState.baseEventQueueManager.pushInitialEventsAsync() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
    }

    // SDK-6451: in-apps waiting from a session that ended are dropped, as the iOS SDK does.

    @Test
    fun `activityResumed after the session timed out clears the waiting in-apps before showing the next one`() {
        // Back after 25 minutes: the timeout check ends session 1796700000.
        coreState.coreMetaData.currentSessionId = 1796700000
        every { coreState.sessionManager.checkTimeoutSession() } answers { coreState.coreMetaData.currentSessionId = 0 }

        activityLifeCycleManager.activityResumed()

        verifyOrder {
            coreState.inAppController.clearQueuedInApps()
            coreState.inAppController.showNotificationIfAvailable()
        }
    }

    @Test
    fun `activityResumed clears the waiting in-apps when the next session has already started`() {
        // Another thread created session 1796701500 right after the timeout ended session 1796700000.
        coreState.coreMetaData.currentSessionId = 1796700000
        every { coreState.sessionManager.checkTimeoutSession() } answers
            {
                coreState.coreMetaData.currentSessionId = 1796701500
            }

        activityLifeCycleManager.activityResumed()

        verify(exactly = 1) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `activityResumed within the same session keeps the waiting in-apps`() {
        // Back after 5 minutes: the timeout check leaves session 1796700000 running.
        coreState.coreMetaData.currentSessionId = 1796700000

        activityLifeCycleManager.activityResumed()

        verify { coreState.sessionManager.checkTimeoutSession() }
        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
    }

    @Test
    fun `activityResumed on a fresh app start keeps an in-app queued before the first session`() {
        // No session yet. A test in-app from a push tap is queued before the first resume and must still show.
        // The in-apps left by the last app run were already removed when the in-app store was created.
        coreState.coreMetaData.currentSessionId = 0

        activityLifeCycleManager.activityResumed()

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
    }

    @Test
    fun test_activityResumed_whenAppLaunchedIsNotPushed() {
        val geofenceCallback =
            object : GeofenceCallback {
                override fun handleGeoFences(jsonObject: JSONObject) {}

                override fun triggerLocation() {}
            }
        val installReferrerClient = mockk<InstallReferrerClient>()
        val installReferrerClientBuilder = mockk<InstallReferrerClient.Builder>()
        val geofenceCallbackSpy = spyk(geofenceCallback)
        coreState.coreMetaData.isAppLaunchPushed = false
        coreState.coreMetaData.isInstallReferrerDataSent = false
        coreState.coreMetaData.isFirstSession = true
        coreState.coreMetaData.isInstallReferrerDataSent = false
        coreState.callbackManager.geofenceCallback = geofenceCallbackSpy

        mockkStatic(InstallReferrerClient::class) {
            val referrerDetails = mockk<ReferrerDetails>(relaxed = true)
            val listenerSlot = slot<InstallReferrerStateListener>()
            every { InstallReferrerClient.newBuilder(appCtx) } returns installReferrerClientBuilder
            every { installReferrerClientBuilder.build() } returns installReferrerClient
            every { installReferrerClient.installReferrer } returns referrerDetails
            val installReferrer = "https://play.google.com/com.company"
            every { referrerDetails.installReferrer } returns installReferrer

            mockkStatic(Utils::class) {
                every {
                    Utils.cleanupOldGIFs(
                        appCtx,
                        cleverTapInstanceConfig,
                        FakeClock(),
                    )
                } returns Unit
                activityLifeCycleManager.activityResumed()
                verify { Utils.cleanupOldGIFs(any(), any(), any()) }
            }

            verify { installReferrerClient.startConnection(capture(listenerSlot)) }
            val installReferrerStateListener: InstallReferrerStateListener = listenerSlot.captured
            installReferrerStateListener.onInstallReferrerSetupFinished(
                InstallReferrerClient.InstallReferrerResponse.OK,
            )

            verify { installReferrerClient.installReferrer }
            verify { coreState.analyticsManager.pushInstallReferrer(installReferrer) }
            assertTrue(coreState.coreMetaData.isInstallReferrerDataSent)

            verify { coreState.sessionManager.checkTimeoutSession() }
            verify { coreState.analyticsManager.pushAppLaunchedEvent() }
            verify { coreState.analyticsManager.fetchFeatureFlags() }
            verify(exactly = 1) { inboxV2Bridge.submit(FetchTrigger.SYSTEM, null) }
            verify { coreState.pushProviders.onTokenRefresh() }
            verify { geofenceCallbackSpy.triggerLocation() }
            verify { coreState.baseEventQueueManager.pushInitialEventsAsync() }
            verify { coreState.inAppController.showNotificationIfAvailable() }
        }
    }

    @Test
    fun `subsequent activityResumed calls within the same launch do not re-submit V2 fetch`() {
        coreState.coreMetaData.isAppLaunchPushed = true

        activityLifeCycleManager.activityResumed()
        activityLifeCycleManager.activityResumed()

        verify(exactly = 0) { inboxV2Bridge.submit(any(), any()) }
    }

    @Test
    fun `onActivityCreated for another account pushes nothing`() {
        val notification = Bundle().apply { putString(Constants.NOTIFICATION_TAG, "true") }

        activityLifeCycleManager.onActivityCreated(notification, Uri.parse("app://deeplink"), "other-account")

        verify(exactly = 0) { coreState.analyticsManager.pushNotificationClickedEvent(any()) }
        verify(exactly = 0) { coreState.analyticsManager.pushDeepLink(any(), any()) }
    }

    @Test
    fun `onActivityCreated pushes notification click and deep link for this account`() {
        val notification = Bundle().apply { putString(Constants.NOTIFICATION_TAG, "true") }
        val deepLink = Uri.parse("app://deeplink")

        activityLifeCycleManager.onActivityCreated(notification, deepLink, cleverTapInstanceConfig.accountId)

        verify(exactly = 1) { coreState.analyticsManager.pushNotificationClickedEvent(notification) }
        verify(exactly = 1) { coreState.analyticsManager.pushDeepLink(deepLink, false) }
    }

    @Test
    fun `onActivityCreated ignores a notification bundle without the CleverTap tag`() {
        val notification = Bundle().apply { putString("other", "value") }

        activityLifeCycleManager.onActivityCreated(notification, null, cleverTapInstanceConfig.accountId)

        verify(exactly = 0) { coreState.analyticsManager.pushNotificationClickedEvent(any()) }
        verify(exactly = 0) { coreState.analyticsManager.pushDeepLink(any(), any()) }
    }

    @Test
    fun `onActivityCreated swallows a deep link failure`() {
        val deepLink = Uri.parse("app://deeplink")
        every { coreState.analyticsManager.pushDeepLink(deepLink, false) } throws RuntimeException("boom")

        activityLifeCycleManager.onActivityCreated(null, deepLink, cleverTapInstanceConfig.accountId)

        verify(exactly = 1) { coreState.analyticsManager.pushDeepLink(deepLink, false) }
    }

    @Test
    fun `runResumeTasks called from two threads at once pushes App Launched only once`() {
        coreState.coreMetaData.isAppLaunchPushed = false
        // Slow down the push a little, so both threads are inside the check at the same time
        every { coreState.analyticsManager.pushAppLaunchedEvent() } answers
            {
                Thread.sleep(300)
                coreState.coreMetaData.isAppLaunchPushed = true
            }
        val startTogether = java.util.concurrent.CountDownLatch(1)
        val threads =
            (1..2).map {
                Thread {
                    startTogether.await()
                    activityLifeCycleManager.runResumeTasks()
                }
                    .also { it.start() }
            }

        startTogether.countDown()
        threads.forEach { it.join() }

        verify(exactly = 1) { coreState.analyticsManager.pushAppLaunchedEvent() }
    }
}
