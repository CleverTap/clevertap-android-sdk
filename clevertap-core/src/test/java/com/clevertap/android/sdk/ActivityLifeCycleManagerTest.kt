package com.clevertap.android.sdk

import android.app.Activity
import android.content.res.Configuration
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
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
    private val clock = FakeClock()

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
                clock,
                inboxV2Bridge,
                coreState.deviceInfo,
            )
    }

    private fun minutesAgo(minutes: Int): Long = clock.currentTimeMillis() - minutes * Constants.ONE_MIN_IN_MILLIS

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

    // In-apps waiting from a session that ended are dropped, as the iOS SDK does.

    @Test
    fun `activityResumed after the session timed out clears the waiting in-apps before showing the next one`() {
        // Back after 25 minutes: the timeout check ends the session and says so.
        every { coreState.sessionManager.checkTimeoutSession() } returns true

        activityLifeCycleManager.activityResumed()

        verifyOrder {
            coreState.inAppController.clearQueuedInApps()
            coreState.inAppController.showNotificationIfAvailable()
        }
    }

    @Test
    fun `activityResumed keeps the waiting in-apps when the session id changes for another reason than a timeout`() {
        // Back after 2 minutes, and a user switch on another thread ends session 1796700000 at the same moment.
        // The timeout check itself says "no timeout", so nothing is dropped: the user switch does its own clear.
        coreState.coreMetaData.currentSessionId = 1796700000
        every { coreState.sessionManager.checkTimeoutSession() } answers
            {
                coreState.coreMetaData.currentSessionId = 0
                false
            }

        activityLifeCycleManager.activityResumed()

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `activityResumed within the same session keeps the waiting in-apps`() {
        // Back after 5 minutes: the timeout check leaves session 1796700000 running and says "no timeout".
        coreState.coreMetaData.currentSessionId = 1796700000
        every { coreState.sessionManager.checkTimeoutSession() } returns false

        activityLifeCycleManager.activityResumed()

        verify { coreState.sessionManager.checkTimeoutSession() }
        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
    }

    @Test
    fun `onActivityCreated after a long pause clears the waiting in-apps before the notification click is recorded`() {
        // Away for 25 minutes, then the user taps a push. The click can save an in-app before the screen resumes.
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(25)
        val notification = Bundle().apply { putString(Constants.NOTIFICATION_TAG, "tag") }

        activityLifeCycleManager.onActivityCreated(notification, null, cleverTapInstanceConfig.accountId)

        verifyOrder {
            coreState.inAppController.clearQueuedInApps()
            coreState.analyticsManager.pushNotificationClickedEvent(notification)
        }
    }

    @Test
    fun `activityResumed does not clear again when onActivityCreated already cleared for the same pause`() {
        // The in-app that the push click saved between screen creation and resume must not be removed at resume.
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(25)
        every { coreState.sessionManager.checkTimeoutSession() } returns true

        activityLifeCycleManager.onActivityCreated(null, null, null)
        activityLifeCycleManager.activityResumed()

        verify(exactly = 1) { coreState.inAppController.clearQueuedInApps() }
        // The session check itself still runs at resume, as before.
        verify(exactly = 1) { coreState.sessionManager.checkTimeoutSession() }
    }

    @Test
    fun `onActivityCreated after a short pause keeps the waiting in-apps`() {
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(5)

        activityLifeCycleManager.onActivityCreated(null, null, null)

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `onActivityCreated on a fresh app start keeps the waiting in-apps`() {
        // No screen was ever paused in this app run, so there is no pause to judge.
        every { coreState.sessionManager.appLastSeen } returns 0

        activityLifeCycleManager.onActivityCreated(null, null, null)

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `a second long pause clears the waiting in-apps again`() {
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(25)
        activityLifeCycleManager.clearInAppQueueAfterLongPause()
        activityLifeCycleManager.clearInAppQueueAfterLongPause()
        verify(exactly = 1) { coreState.inAppController.clearQueuedInApps() }

        // The user leaves again and comes back after another long pause: a new "last seen" time.
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(30)
        activityLifeCycleManager.clearInAppQueueAfterLongPause()

        verify(exactly = 2) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `a push click long after a short pause that already ended keeps the waiting in-apps`() {
        // Paused at 10:00, back at 10:05: a short pause, and it is over.
        val pausedAt = minutesAgo(5)
        every { coreState.sessionManager.appLastSeen } returns pausedAt
        every { coreState.sessionManager.checkTimeoutSession() } returns false
        activityLifeCycleManager.activityResumed()

        // The user keeps using the app. At 10:25 a push click is recorded without a new pause, so the "last seen"
        // time is still 10:00. That is 25 minutes ago, but the app was away for 5 minutes only.
        clock.timeMillis += 20 * Constants.ONE_MIN_IN_MILLIS
        activityLifeCycleManager.clearInAppQueueAfterLongPause()
        activityLifeCycleManager.onActivityCreated(null, null, null)

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `a long pause after a short pause still clears the waiting in-apps`() {
        // A short pause that ended.
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(5)
        every { coreState.sessionManager.checkTimeoutSession() } returns false
        activityLifeCycleManager.activityResumed()

        // The user leaves again, and this time comes back after 25 minutes by a push tap.
        every { coreState.sessionManager.appLastSeen } returns clock.currentTimeMillis()
        clock.timeMillis += 25 * Constants.ONE_MIN_IN_MILLIS
        activityLifeCycleManager.clearInAppQueueAfterLongPause()

        verify(exactly = 1) { coreState.inAppController.clearQueuedInApps() }
    }

    @Test
    fun `activityResumed on a fresh app start keeps an in-app queued before the first session`() {
        // No pause yet in this app run, so the timeout check says "no timeout". A test in-app from a push tap is
        // queued before the first resume and must still show.
        // The in-apps left by the last app run were already removed when the in-app store was created.
        coreState.coreMetaData.currentSessionId = 0
        every { coreState.sessionManager.checkTimeoutSession() } returns false

        activityLifeCycleManager.activityResumed()

        verify(exactly = 0) { coreState.inAppController.clearQueuedInApps() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
    }

    @Test
    fun `pause, screen creation and push click do not wait for resume tasks that run on another thread`() {
        // An app that creates its instance in code runs the resume tasks on its own thread, and those can be slow.
        // Here the geofence step is held open, so that thread stays inside the resume tasks.
        val resumeTasksStarted = CountDownLatch(1)
        val letResumeTasksFinish = CountDownLatch(1)
        coreState.callbackManager.geofenceCallback =
            object : GeofenceCallback {
                override fun handleGeoFences(jsonObject: JSONObject) {}

                override fun triggerLocation() {
                    resumeTasksStarted.countDown()
                    letResumeTasksFinish.await(30, TimeUnit.SECONDS)
                }
            }
        coreState.coreMetaData.isAppLaunchPushed = false
        // The instance is new, so it has seen no pause yet.
        every { coreState.sessionManager.appLastSeen } returns 0
        val resumeThread = thread { activityLifeCycleManager.runResumeTasks() }
        assertTrue(resumeTasksStarted.await(10, TimeUnit.SECONDS))
        // The pause the main thread sees: the app was away for 25 minutes. So the calls below do ask for the clear.
        every { coreState.sessionManager.appLastSeen } returns minutesAgo(25)

        // This thread stands for the main thread.
        val mainThread = Executors.newSingleThreadExecutor()
        try {
            val calls = mainThread.submit {
                activityLifeCycleManager.activityPaused()
                activityLifeCycleManager.onActivityCreated(null, null, null)
                activityLifeCycleManager.clearInAppQueueAfterLongPause()
            }
            // Throws TimeoutException if any of the three calls waits for the resume tasks to finish.
            calls.get(5, TimeUnit.SECONDS)
            verify(exactly = 1) { coreState.inAppController.clearQueuedInApps() }
        } finally {
            letResumeTasksFinish.countDown()
            resumeThread.join()
            mainThread.shutdown()
        }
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
    fun `activityResumed stores the activity display values before App Launched and refreshes the rest after`() {
        coreState.coreMetaData.isAppLaunchPushed = false
        val activity = mockk<Activity>(relaxed = true)
        val configuration = Configuration().apply { fontScale = 1.3f }
        every { activity.resources.configuration } returns configuration
        CoreMetaData.setCurrentActivity(activity)

        try {
            activityLifeCycleManager.activityResumed()
        } finally {
            CoreMetaData.setCurrentActivity(null)
        }

        verifyOrder {
            coreState.deviceInfo.updateDisplayState(configuration)
            coreState.analyticsManager.pushAppLaunchedEvent()
            coreState.deviceInfo.requestDeviceStateRefresh()
        }
    }

    @Test
    fun `activityResumed still runs the resume work when reading the activity configuration fails`() {
        coreState.coreMetaData.isAppLaunchPushed = false
        val activity = mockk<Activity>()
        every { activity.resources } throws IllegalStateException("no resources")
        every { activity.localClassName } returns "TestActivity"
        CoreMetaData.setCurrentActivity(activity)

        try {
            activityLifeCycleManager.activityResumed()
        } finally {
            CoreMetaData.setCurrentActivity(null)
        }

        verify(exactly = 0) { coreState.deviceInfo.updateDisplayState(any()) }
        verify { coreState.analyticsManager.pushAppLaunchedEvent() }
        verify { coreState.inAppController.showNotificationIfAvailable() }
        verify { coreState.deviceInfo.requestDeviceStateRefresh() }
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
