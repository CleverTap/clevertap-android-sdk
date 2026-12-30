package com.clevertap.android.sdk.pushnotification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.clevertap.android.sdk.AnalyticsManager
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.db.BaseDatabaseManager
import com.clevertap.android.sdk.db.DBAdapter
import com.clevertap.android.sdk.pushnotification.preview.PushPreviewStore
import com.clevertap.android.sdk.pushnotification.work.CTLiveUpdateExpiryWork
import com.clevertap.android.sdk.pushnotification.work.CTWorkManager
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.sdk.validation.ValidationResultStack
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.unmockkObject
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Characterization coverage for the render/routing decisions in [PushProviders._createNotification] and the Live Update
 * paths it drives (Mode A factory / Mode B SDK render, silent-push gate, wzrk_pid dedupe, lifecycle-event raising).
 *
 * Assertions are on delegations (renderer, analyticsManager, dbAdapter) rather than the pixel-level notification build,
 * which is Android-heavy and verified at integration level.
 */
@RunWith(RobolectricTestRunner::class)
class PushProvidersRenderRoutingTest : BaseTestCase() {

    private lateinit var dbAdapter: DBAdapter
    private lateinit var baseDatabaseManager: BaseDatabaseManager
    private lateinit var analyticsManager: AnalyticsManager
    private lateinit var pushPreviewStore: PushPreviewStore
    private lateinit var renderer: INotificationRenderer

    @Before
    override fun setUp() {
        super.setUp()
        dbAdapter = mockk(relaxed = true)
        baseDatabaseManager = mockk(relaxed = true)
        every { baseDatabaseManager.loadDBAdapter(any()) } returns dbAdapter
        analyticsManager = mockk(relaxed = true)
        pushPreviewStore = mockk(relaxed = true)

        renderer = mockk(relaxed = true)
        every { renderer.getMessage(any()) } returns "a message"
        every { renderer.getTitle(any(), any()) } returns "a title"
    }

    @After
    fun tearDown() {
        unmockkObject(CleverTapAPI.Companion)
        unmockkObject(CTLiveUpdateExpiryWork.Companion)
    }

    /** Builds a real PushProviders via its internal constructor (skips provider discovery in init()). */
    private fun buildSut(
        config: CleverTapInstanceConfig = cleverTapInstanceConfig,
        theRenderer: INotificationRenderer = renderer,
        clock: Clock = mockk(relaxed = true),
    ): PushProviders {
        val sut =
            PushProviders(
                appCtx,
                config,
                baseDatabaseManager,
                mockk<ValidationResultStack>(relaxed = true),
                analyticsManager,
                mockk<CTWorkManager>(relaxed = true),
                clock,
                pushPreviewStore,
            )
        sut.pushNotificationRenderer = theRenderer
        return sut
    }

    private fun baseBundle() = Bundle().apply { putString(Constants.NOTIFICATION_TAG, "true") }

    private fun createChannel(id: String) {
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(id, "Live", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun factoryNotification(channelId: String): Notification =
        NotificationCompat.Builder(appCtx, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("t")
            .build()

    @Test
    fun `no notification tag - does nothing`() {
        buildSut()._createNotification(appCtx, Bundle(), Constants.EMPTY_NOTIFICATION_ID)
        verify(exactly = 0) { renderer.getMessage(any()) }
        verify(exactly = 0) { renderer.getTitle(any(), any()) }
    }

    @Test
    fun `analytics-only config - does not render`() {
        val analyticsOnly = mockk<CleverTapInstanceConfig>(relaxed = true)
        every { analyticsOnly.isAnalyticsOnly } returns true

        buildSut(config = analyticsOnly)._createNotification(appCtx, baseBundle(), Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { renderer.getMessage(any()) }
        verify(exactly = 0) { pushPreviewStore.remember(any()) }
    }

    // SDK-6282: every push the SDK renders is a trusted sighting for the preview store,
    // recorded before any render decision so no later gate can skip it.
    @Test
    fun `push with notification tag - is remembered by the preview store before rendering`() {
        val extras =
            baseBundle().apply {
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_TYPE_KEY, "custom-html")
                putString(Constants.INAPP_PREVIEW_PUSH_PAYLOAD_KEY, "{\"type\":\"custom-html\"}")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { pushPreviewStore.remember(extras) }
    }

    @Test
    fun `no notification tag - is not remembered by the preview store`() {
        buildSut()._createNotification(appCtx, Bundle(), Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { pushPreviewStore.remember(any()) }
    }

    @Test
    fun `silent push - raises viewed and does not render`() {
        val extras = baseBundle().apply { putString(Constants.WZRK_PUSH_SILENT, "true") }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { analyticsManager.pushNotificationViewedEvent(extras) }
        verify(exactly = 0) { renderer.getMessage(any()) }
    }

    @Test
    fun `already-rendered wzrk_pid - returns without rendering`() {
        every { dbAdapter.doesPushNotificationIdExist("pid_1") } returns true
        val extras = baseBundle().apply { putString(Constants.WZRK_PUSH_ID, "pid_1") }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { renderer.getMessage(any()) }
        verify(exactly = 0) { renderer.getTitle(any(), any()) }
    }

    @Test
    fun `empty-message ordinary push - stored as silent`() {
        every { renderer.getMessage(any()) } returns ""
        buildSut()._createNotification(appCtx, baseBundle(), Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { dbAdapter.storeUninstallTimestamp() }
        verify(exactly = 0) { renderer.getTitle(any(), any()) }
    }

    @Test
    fun `Mode A with factory - renders and raises Started`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")

        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString(Constants.WZRK_LIVE_UPDATE_EVENT, Constants.WZRK_LIVE_UPDATE_EVENT_START)
                putString("wzrk_cid", "la_ch")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { factory.onCreateNotification(appCtx, extras) }
        verify(exactly = 1) {
            analyticsManager.raiseLiveUpdateLifecycleEvent(extras, Constants.LIVE_UPDATE_STATE_STARTED)
        }
        // Mode A is rendered entirely by the factory; the SDK renderer is not consulted.
        verify(exactly = 0) { renderer.getMessage(any()) }
    }

    @Test
    fun `Mode A factory returns null - does not raise lifecycle`() {
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns null

        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEvent(any(), any()) }
    }

    @Test
    fun `Mode A end event - raises Ended`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")

        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString(Constants.WZRK_LIVE_UPDATE_EVENT, Constants.WZRK_LIVE_UPDATE_EVENT_END)
                putString("wzrk_cid", "la_ch")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) {
            analyticsManager.raiseLiveUpdateLifecycleEvent(extras, Constants.LIVE_UPDATE_STATE_ENDED)
        }
    }

    @Test
    fun `Mode A no factory - empty-message core renderer is silent (not blank render)`() {
        mockkObject(CleverTapAPI.Companion)
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns null

        // Real core renderer: getMessage reads nm (absent -> empty), so the empty-message gate applies.
        val coreRenderer = CoreNotificationRenderer()
        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
            }

        buildSut(theRenderer = coreRenderer)._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        // Falls through to SDK render with the core renderer + empty message => treated as silent.
        verify(exactly = 1) { dbAdapter.storeUninstallTimestamp() }
        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEvent(any(), any()) }
    }

    @Test
    fun `Mode B pt_id with empty message - not silent, proceeds to render`() {
        mockkObject(CleverTapAPI.Companion)
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns null
        every { renderer.getMessage(any()) } returns "" // title-only pt_progress

        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString("pt_id", "pt_progress")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        // Mock renderer is not a CoreNotificationRenderer -> self-validating template render exemption.
        verify(exactly = 0) { dbAdapter.storeUninstallTimestamp() }
        verify(atLeast = 1) { renderer.getTitle(any(), any()) }
    }

    // --- Broadcast: topic keys must not change how a push renders (any PT, core, or factory) ---

    private fun broadcastLiveUpdate(event: String, action: String? = null) =
        baseBundle().apply {
            putString(Constants.WZRK_LIVE_UPDATE, "true")
            putString(Constants.WZRK_LIVE_UPDATE_ID, "run_1")
            putString(Constants.WZRK_LIVE_UPDATE_EVENT, event)
            putString(Constants.WZRK_LIVE_UPDATE_TOPIC, "ct_la_topic_1")
            action?.let { putString(Constants.WZRK_TOPIC_ACTION, it) }
        }

    @Test
    fun `broadcast start + subscribe via factory (Mode A) - renders and raises Started`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")
        val extras =
            broadcastLiveUpdate(
                    event = Constants.WZRK_LIVE_UPDATE_EVENT_START,
                    action = Constants.TOPIC_ACTION_SUBSCRIBE,
                )
                .apply { putString("wzrk_cid", "la_ch") }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { factory.onCreateNotification(appCtx, extras) }
        verify(exactly = 1) {
            analyticsManager.raiseLiveUpdateLifecycleEvent(extras, Constants.LIVE_UPDATE_STATE_STARTED)
        }
    }

    @Test
    fun `broadcast topic update with any pt_id (Mode B) - proceeds to the template renderer`() {
        mockkObject(CleverTapAPI.Companion)
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns mockk(relaxed = true)
        val extras =
            broadcastLiveUpdate(event = Constants.WZRK_LIVE_UPDATE_EVENT_UPDATE).apply {
                putString("pt_id", "pt_manual_carousel")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        // pt_id wins over the registered factory, exactly as for 1:1.
        verify(atLeast = 1) { renderer.getTitle(any(), any()) }
    }

    @Test
    fun `broadcast end + unsubscribe via core renderer - proceeds to render`() {
        mockkObject(CleverTapAPI.Companion)
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns null
        val extras =
            broadcastLiveUpdate(
                event = Constants.WZRK_LIVE_UPDATE_EVENT_END,
                action = Constants.TOPIC_ACTION_UNSUBSCRIBE,
            )

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(atLeast = 1) { renderer.getTitle(any(), any()) }
    }

    @Test
    fun `subscription-only control message - never rendered`() {
        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE_TOPIC, "ct_la_topic_1")
                putString(Constants.WZRK_TOPIC_ACTION, Constants.TOPIC_ACTION_UNSUBSCRIBE)
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { renderer.getMessage(any()) }
        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEvent(any(), any()) }
    }

    private fun pureSubscribe(dismissalDate: Long) =
        baseBundle().apply {
            putString(Constants.WZRK_LIVE_UPDATE_TOPIC, "ct_la_topic_1")
            putString(Constants.WZRK_TOPIC_ACTION, Constants.TOPIC_ACTION_SUBSCRIBE)
            putString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE, "$dismissalDate")
        }

    private fun enableExpiryWorker() {
        mockkObject(CleverTapAPI.Companion)
        every { CleverTapAPI.isLiveUpdateBroadcastUnsubscribeWorkerEnabled() } returns true
        mockkObject(CTLiveUpdateExpiryWork.Companion)
        every { CTLiveUpdateExpiryWork.schedule(any(), any(), any(), any()) } just runs
        every { CTLiveUpdateExpiryWork.cancel(any(), any()) } just runs
    }

    @Test
    fun `pure subscribe with the expiry worker on - schedules the expiry job, not rendered`() {
        enableExpiryWorker()

        // The relaxed Clock reads 0 s, so dismissal_date 100 is 100 s away.
        buildSut()._createNotification(appCtx, pureSubscribe(dismissalDate = 100), Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { CTLiveUpdateExpiryWork.schedule(appCtx, "ct_la_topic_1", any(), 100_000L) }
        verify(exactly = 0) { renderer.getMessage(any()) }
    }

    @Test
    fun `run closed before dismissal_date with the expiry worker on - cancels its expiry job`() {
        enableExpiryWorker()
        val sut = buildSut()
        sut._createNotification(appCtx, pureSubscribe(dismissalDate = 100), Constants.EMPTY_NOTIFICATION_ID)
        val unsubscribe =
            pureSubscribe(dismissalDate = 100).apply {
                putString(Constants.WZRK_TOPIC_ACTION, Constants.TOPIC_ACTION_UNSUBSCRIBE)
            }

        sut._createNotification(appCtx, unsubscribe, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { CTLiveUpdateExpiryWork.cancel(appCtx, "ct_la_topic_1") }
    }

    @Test
    fun `Mode A Live Update with dismissal_date - Android removes the card at that time`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")
        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE, "100")
                putString("wzrk_cid", "la_ch")
            }

        // The relaxed Clock reads 0 s, so dismissal_date 100 is 100 s away.
        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val cardId = checkNotNull(LiveUpdateRouter.stableId("order_1"))
        assertEquals(100_000L, nm.activeNotifications.single { it.id == cardId }.notification.timeoutAfter)
    }

    @Test
    fun `Mode A Live Update with no dismissal_date - no timeout`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")
        val extras =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString("wzrk_cid", "la_ch")
            }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val cardId = checkNotNull(LiveUpdateRouter.stableId("order_1"))
        assertEquals(0L, nm.activeNotifications.single { it.id == cardId }.notification.timeoutAfter)
    }

    @Test
    fun `ending broadcast runs cancels the card and records Ended with the run's keys`() {
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel("la_ch")
        val cardId = checkNotNull(LiveUpdateRouter.stableId("run_1"))
        nm.notify(cardId, factoryNotification("la_ch"))
        val sut = buildSut()
        val subscribe =
            pureSubscribe(dismissalDate = 100).apply {
                putString(Constants.WZRK_LIVE_UPDATE_ID, "run_1")
                putString(Constants.WZRK_PUSH_ID, "pid_start")
            }
        sut._createNotification(appCtx, subscribe, Constants.EMPTY_NOTIFICATION_ID)

        sut.endLiveUpdateBroadcastRuns(reason = "user_switch")

        assertTrue(nm.activeNotifications.none { it.id == cardId })
        verify(exactly = 1) {
            analyticsManager.raiseLiveUpdateLifecycleEventNow(
                match {
                    it.getString(Constants.WZRK_LIVE_UPDATE_ID) == "run_1" &&
                        it.getString(Constants.WZRK_LIVE_UPDATE_EVENT) == Constants.WZRK_LIVE_UPDATE_EVENT_END
                },
                Constants.LIVE_UPDATE_STATE_ENDED,
            )
        }
    }

    @Test
    fun `ending an expired broadcast run - cancels its card, records no Ended`() {
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel("la_ch")
        val cardId = checkNotNull(LiveUpdateRouter.stableId("run_1"))
        nm.notify(cardId, factoryNotification("la_ch"))
        var nowSeconds = 0L
        val clock = mockk<Clock>(relaxed = true) { every { currentTimeSeconds() } answers { nowSeconds } }
        val sut = buildSut(clock = clock)
        val subscribe = pureSubscribe(dismissalDate = 100).apply { putString(Constants.WZRK_LIVE_UPDATE_ID, "run_1") }
        sut._createNotification(appCtx, subscribe, Constants.EMPTY_NOTIFICATION_ID)

        nowSeconds = 101
        sut.endLiveUpdateBroadcastRuns(reason = "user_switch")

        assertTrue(nm.activeNotifications.none { it.id == cardId })
        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEventNow(any(), any()) }
    }

    @Test
    fun `ending a broadcast run whose end was shown - records no second Ended`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")
        val sut = buildSut()
        val subscribe = pureSubscribe(dismissalDate = 100).apply { putString(Constants.WZRK_LIVE_UPDATE_ID, "run_1") }
        sut._createNotification(appCtx, subscribe, Constants.EMPTY_NOTIFICATION_ID)
        val end = broadcastLiveUpdate(Constants.WZRK_LIVE_UPDATE_EVENT_END).apply { putString("wzrk_cid", "la_ch") }
        sut._createNotification(appCtx, end, Constants.EMPTY_NOTIFICATION_ID)

        sut.endLiveUpdateBroadcastRuns(reason = "user_switch")

        verify(exactly = 1) { analyticsManager.raiseLiveUpdateLifecycleEvent(end, Constants.LIVE_UPDATE_STATE_ENDED) }
        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEventNow(any(), any()) }
    }

    @Test
    fun `Live Update older than the one shown - not rendered and raises no event`() {
        createChannel("la_ch")
        mockkObject(CleverTapAPI.Companion)
        val factory = mockk<ICleverTapLiveUpdateNotificationFactory>()
        every { CleverTapAPI.getLiveUpdateNotificationFactory() } returns factory
        every { factory.onCreateNotification(any(), any()) } returns factoryNotification("la_ch")
        fun update(seq: Int, pid: String) =
            baseBundle().apply {
                putString(Constants.WZRK_LIVE_UPDATE, "true")
                putString(Constants.WZRK_LIVE_UPDATE_ID, "order_1")
                putString(Constants.WZRK_LIVE_UPDATE_EVENT, Constants.WZRK_LIVE_UPDATE_EVENT_UPDATE)
                putString(Constants.WZRK_PUSH_ID, pid)
                putString(Constants.WZRK_LIVE_UPDATE_SEQ, "$seq")
                putString("wzrk_cid", "la_ch")
            }
        val sut = buildSut()

        sut._createNotification(appCtx, update(seq = 3, pid = "pid_3"), Constants.EMPTY_NOTIFICATION_ID)
        val stale = update(seq = 2, pid = "pid_2")
        sut._createNotification(appCtx, stale, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 1) { factory.onCreateNotification(any(), any()) }
        verify(exactly = 0) { factory.onCreateNotification(any(), stale) }
        verify(exactly = 0) { analyticsManager.raiseLiveUpdateLifecycleEvent(stale, any()) }
    }

    @Test
    fun `already-rendered wzrk_pid - topic action does not run again`() {
        enableExpiryWorker()
        every { dbAdapter.doesPushNotificationIdExist("pid_1") } returns true
        val extras = pureSubscribe(dismissalDate = 100).apply { putString(Constants.WZRK_PUSH_ID, "pid_1") }

        buildSut()._createNotification(appCtx, extras, Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { CTLiveUpdateExpiryWork.schedule(any(), any(), any(), any()) }
    }

    @Test
    fun `subscribe already past dismissal_date - schedules nothing`() {
        enableExpiryWorker()

        val clock = mockk<Clock> { every { currentTimeSeconds() } returns 1_000L }

        buildSut(clock = clock)
            ._createNotification(appCtx, pureSubscribe(dismissalDate = 500), Constants.EMPTY_NOTIFICATION_ID)

        verify(exactly = 0) { CTLiveUpdateExpiryWork.schedule(any(), any(), any(), any()) }
    }
}
