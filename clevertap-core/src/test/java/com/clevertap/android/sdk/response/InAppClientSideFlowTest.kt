package com.clevertap.android.sdk.response

import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.ControllerManager
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.DeviceInfo
import com.clevertap.android.sdk.LocalDataStore
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.StoreProvider
import com.clevertap.android.sdk.cryption.ICryptHandler
import com.clevertap.android.sdk.inapp.ImpressionManager
import com.clevertap.android.sdk.inapp.TriggerManager
import com.clevertap.android.sdk.inapp.customtemplates.TemplatesManager
import com.clevertap.android.sdk.inapp.evaluation.EvaluationManager
import com.clevertap.android.sdk.inapp.evaluation.LimitsMatcher
import com.clevertap.android.sdk.inapp.evaluation.TriggersMatcher
import com.clevertap.android.sdk.inapp.store.preference.FileStore
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore
import com.clevertap.android.sdk.inapp.store.preference.InAppStore
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import kotlin.test.assertEquals
import org.json.JSONObject
import org.junit.Test

/**
 * SDK-6376: the client-side in-app flow from the server response to what is shown, with the real stores, the real
 * EvaluationManager with its limits, and the real InAppResponse. Only the network and the UI are left out.
 *
 * The SDK processes a response first and evaluates the event after it, and so does every test here. The store and the
 * response handling have their own, more detailed tests. These tests keep the parts that only show up when everything
 * runs together.
 */
class InAppClientSideFlowTest : BaseTestCase() {

    private val campaignA = "1796024206"
    private val campaignB = "1796024402"

    private lateinit var inAppStore: InAppStore
    private lateinit var impressionManager: ImpressionManager
    private lateinit var evaluationManager: EvaluationManager
    private lateinit var response: InAppResponse

    override fun setUp() {
        super.setUp()
        val crypt = mockk<ICryptHandler>(relaxed = true)
        every { crypt.encrypt(any()) } answers { firstArg() }
        every { crypt.decrypt(any()) } answers { firstArg() }

        val provider = StoreProvider.getInstance()
        inAppStore = provider.provideInAppStore(appCtx, crypt, "dev1", "acc")
        val impressionStore = provider.provideImpressionStore(appCtx, "dev1", "acc")

        val storeRegistry =
            StoreRegistry(
                inAppStore = inAppStore,
                impressionStore = impressionStore,
                legacyInAppStore = mockk<LegacyInAppStore>(relaxed = true),
                inAppAssetsStore = mockk<InAppAssetsStore>(relaxed = true),
                filesStore = mockk<FileStore>(relaxed = true),
            )

        val deviceInfo = mockk<DeviceInfo>(relaxed = true)
        every { deviceInfo.deviceID } returns "dev1"
        val triggerManager = TriggerManager(appCtx, "acc", deviceInfo)
        impressionManager = ImpressionManager(impressionStoreProvider = { storeRegistry.impressionStore })
        val templatesManager = mockk<TemplatesManager>(relaxed = true)

        evaluationManager =
            EvaluationManager(
                triggersMatcher = TriggersMatcher(mockk<LocalDataStore>(relaxed = true)),
                triggersManager = triggerManager,
                limitsMatcher = LimitsMatcher(impressionManager, triggerManager),
                storeRegistry = storeRegistry,
                templatesManager = templatesManager,
            )

        val config = mockk<CleverTapInstanceConfig>(relaxed = true)
        every { config.isAnalyticsOnly } returns false
        every { config.logger } returns mockk<Logger>(relaxed = true)
        every { config.accountId } returns "acc"

        response =
            InAppResponse(
                config,
                mockk<ControllerManager>(relaxed = true),
                false,
                storeRegistry,
                triggerManager,
                templatesManager,
                mockk<CoreMetaData>(relaxed = true),
            )
    }

    // ---------- helpers ----------

    /** A campaign that is shown 1 time ever on the given event. */
    private fun campaign(id: String, trigger: String = "App Launched") =
        """{"ti":$id,"type":"cover","whenTriggers":[{"eventName":"$trigger"}],""" +
            """"frequencyLimits":[{"type":"ever","limit":1}],"wzrk_ttl_offset":172800}"""

    private fun serverResponds(body: String) {
        response.processResponse(
            JSONObject(body),
            body,
            appCtx,
            ResponseContext(isFullResponse = false, isUserSwitching = false, source = CTResponseSource.A1),
        )
    }

    private fun idsOf(list: List<JSONObject>) = list.map { it.optString("ti") }

    /** App Launched is evaluated and what is picked is shown, which records its impression. */
    private fun appLaunchedShows(): List<String> {
        val shown = idsOf(evaluationManager.evaluateOnAppLaunchedClientSide(emptyMap(), null).immediateInApps)
        shown.forEach { impressionManager.recordImpression(it) }
        return shown
    }

    private fun eventShows(name: String): List<String> {
        val shown = idsOf(evaluationManager.evaluateOnEvent(name, emptyMap(), null).immediateClientSideInApps)
        shown.forEach { impressionManager.recordImpression(it) }
        return shown
    }

    // ---------- the ticket ----------

    @Test
    fun `an ended app launched campaign is not shown again after the empty list and the stale id`() {
        serverResponds("""{"inapp_notifs_cs":[${campaign(campaignA)}]}""")
        assertEquals(listOf(campaignA), appLaunchedShows(), "the first launch shows the campaign once")
        assertEquals(emptyList(), appLaunchedShows(), "the 1 time ever limit holds while it is running")

        // The campaign ends. The server answers every launch with an empty list and the stale id.
        var shownAfterEnd = 0
        repeat(3) {
            serverResponds("""{"inapp_notifs_cs":[],"inapp_stale":[$campaignA]}""")
            shownAfterEnd += appLaunchedShows().size
        }

        assertEquals(0, shownAfterEnd, "an ended campaign was shown again $shownAfterEnd time(s) in 3 launches")
    }

    @Test
    fun `an ended event campaign is not shown again when the stale id comes without the cs key`() {
        // The server attaches inapp_stale to any request that reports counts, also when the response has no
        // inapp_notifs_cs.
        serverResponds("""{"inapp_notifs_cs":[${campaign(campaignB, trigger = "Product Viewed")}]}""")
        assertEquals(listOf(campaignB), eventShows("Product Viewed"), "the first event shows the campaign")
        assertEquals(emptyList(), eventShows("Product Viewed"), "the limit holds while it is running")

        var shownAfterEnd = 0
        repeat(3) {
            serverResponds("""{"inapp_stale":[$campaignB]}""")
            shownAfterEnd += eventShows("Product Viewed").size
        }

        assertEquals(0, shownAfterEnd, "an ended event campaign was shown again $shownAfterEnd time(s) in 3 events")
    }

    // ---------- things that must not change ----------

    @Test
    fun `a running campaign keeps its limit across launches and is not removed`() {
        var shown = 0
        repeat(4) {
            serverResponds("""{"inapp_notifs_cs":[${campaign(campaignA)}]}""")
            shown += appLaunchedShows().size
        }

        assertEquals(1, shown, "a running 1 time ever campaign must show exactly once")
        assertEquals(listOf(campaignA), idsOf(inAppStore.readClientSideInApps()))
    }

    @Test
    fun `a campaign that is both stale and in the cs list of the same response stays stored`() {
        // The stale ids are removed first and the new list is stored after, so a campaign that was
        // paused and started again is not lost.
        serverResponds("""{"inapp_notifs_cs":[${campaign(campaignA)}]}""")

        serverResponds("""{"inapp_notifs_cs":[${campaign(campaignA)}],"inapp_stale":[$campaignA]}""")

        assertEquals(listOf(campaignA), idsOf(inAppStore.readClientSideInApps()))
    }
}
