package com.clevertap.android.sdk.inapp.evaluation

import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.inapp.TriggerManager
import com.clevertap.android.sdk.inapp.store.preference.NdStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.sdk.network.EndpointId
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Test

class NdEvaluationManagerTest {

    private lateinit var triggersMatcher: TriggersMatcher
    private lateinit var ndTriggersManager: TriggerManager
    private lateinit var ndLimitsMatcher: LimitsMatcher
    private lateinit var storeRegistry: StoreRegistry
    private lateinit var ndStore: NdStore
    private lateinit var config: CleverTapInstanceConfig
    private lateinit var manager: NdEvaluationManager

    @Before
    fun setUp() {
        config = mockk(relaxed = true) // relaxed -> logger calls are no-ops
        triggersMatcher = mockk()
        ndTriggersManager = mockk(relaxed = true)
        ndLimitsMatcher = mockk()
        ndStore = mockk(relaxed = true)
        storeRegistry = mockk(relaxed = true)
        every { storeRegistry.ndStore } returns ndStore
        manager = NdEvaluationManager(config, triggersMatcher, ndTriggersManager, ndLimitsMatcher, storeRegistry)
    }

    @Test
    fun `evaluate votes eligible campaign into adUnit_eval`() {
        val inApp = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
        every { ndStore.readServerSideNdMetaData() } returns listOf(inApp)
        every { triggersMatcher.matchEvent(any(), any()) } returns true
        every { ndLimitsMatcher.matchWhenLimits(any(), any()) } returns true

        manager.evaluateOnEvent("Home Viewed", emptyMap(), null)

        assertTrue(manager.evaluatedNdCampaignIds.contains(70001L))
        verify(exactly = 1) { ndStore.readServerSideNdMetaData() }
        verify(exactly = 1) { ndTriggersManager.increment("70001") }
        verify(exactly = 1) { ndStore.storeEvaluatedServerSideNdIds(any()) }
        confirmVerified(ndTriggersManager, ndStore) // exactly these interactions, nothing else
    }

    @Test
    fun `evaluate does not vote when whenLimits fail`() {
        val inApp = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
        every { ndStore.readServerSideNdMetaData() } returns listOf(inApp)
        every { triggersMatcher.matchEvent(any(), any()) } returns true
        every { ndLimitsMatcher.matchWhenLimits(any(), any()) } returns false

        manager.evaluateOnEvent("e", emptyMap(), null)

        assertTrue(manager.evaluatedNdCampaignIds.isEmpty())
        verify { ndTriggersManager.increment("70001") } // trigger still counted
    }

    @Test
    fun `evaluate appends a concurrent re-vote without dedup`() {
        val inApp = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
        every { ndStore.readServerSideNdMetaData() } returns listOf(inApp)
        every { triggersMatcher.matchEvent(any(), any()) } returns true
        every { ndLimitsMatcher.matchWhenLimits(any(), any()) } returns true

        // Same campaign eligible on two events (e.g. a re-vote while a prior send is in flight).
        manager.evaluateOnEvent("e1", emptyMap(), null)
        manager.evaluateOnEvent("e2", emptyMap(), null)

        // Must NOT be de-duped — onSentHeaders removes only what was sent.
        assertEquals(listOf(70001L, 70001L), manager.evaluatedNdCampaignIds)
    }

    @Test
    fun `loadEvaluatedAndSuppressedNdIds restores persisted int-range ids`() {
        // ti's are epoch-second ids that org.json parses as Integer; the load must not drop them.
        every { ndStore.readEvaluatedServerSideNdIds() } returns JSONArray("[70001,70002]")
        every { ndStore.readSuppressedNdIds() } returns JSONArray()

        manager.loadEvaluatedAndSuppressedNdIds()

        assertEquals(listOf(70001L, 70002L), manager.evaluatedNdCampaignIds)
    }

    @Test
    fun `evaluate does not vote when trigger does not match`() {
        val inApp = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
        every { ndStore.readServerSideNdMetaData() } returns listOf(inApp)
        every { triggersMatcher.matchEvent(any(), any()) } returns false

        manager.evaluateOnEvent("e", emptyMap(), null)

        assertTrue(manager.evaluatedNdCampaignIds.isEmpty())
    }

    @Test
    fun `onAttachHeaders attaches adUnit_eval only for A1`() {
        manager.evaluatedNdCampaignIds.add(70001L)

        val header = manager.onAttachHeaders(EndpointId.ENDPOINT_A1)
        assertEquals(
            JSONArray().put(70001L).toString(),
            header!!.optJSONArray(Constants.ND_SS_EVAL_META).toString(),
        )
        assertNull(manager.onAttachHeaders(EndpointId.ENDPOINT_SPIKY))
    }

    @Test
    fun `onSentHeaders removes exactly the sent eval ids`() {
        manager.evaluatedNdCampaignIds.addAll(listOf(70001L, 70002L))
        val sent = JSONObject().put(Constants.ND_SS_EVAL_META, JSONArray().put(70001L))

        manager.onSentHeaders(sent, EndpointId.ENDPOINT_A1)

        assertEquals(listOf(70002L), manager.evaluatedNdCampaignIds)
    }

    @Test
    fun `recordCgSuppressed adds a bare ack entry`() {
        val stub = JSONObject().put(Constants.NOTIFICATION_ID_TAG, "70004_20260810").put(Constants.INAPP_WZRK_CGID, 0)

        manager.recordCgSuppressed(stub)

        assertEquals(1, manager.suppressedNdCampaigns.size)
        assertEquals("70004_20260810", manager.suppressedNdCampaigns[0][Constants.NOTIFICATION_ID_TAG])
        assertEquals("wzrk_default", manager.suppressedNdCampaigns[0][Constants.INAPP_WZRK_PIVOT])
    }

    // ---- App-Launched content-in-advance whenLimits filter ----
    // Rules are read INLINE from each app-launched payload (contract §5.2 excludes app-launched campaigns
    // from adUnit_notifs_ss), mirroring in-app. So these fixtures carry frequencyLimits/occurrenceLimits
    // on the unit itself, NOT in the ss-bundle.

    /** An app-launched unit carrying an inline advanced rule (so EvalRules.whenLimits is non-empty). */
    private fun appLaunchedUnitWithRule(ti: String) =
        JSONObject()
            .put(Constants.INAPP_ID_IN_PAYLOAD, ti)
            .put(
                Constants.INAPP_FC_LIMITS,
                JSONArray().put(JSONObject().put("type", "session").put("limit", 1)),
            )

    @Test
    fun `retainAppLaunchedWithinLimits keeps units within whenLimits and drops over-cap ones`() {
        every { ndLimitsMatcher.matchWhenLimits(any(), "70001") } returns true
        every { ndLimitsMatcher.matchWhenLimits(any(), "70002") } returns false

        val within = appLaunchedUnitWithRule("70001")
        val overCap = appLaunchedUnitWithRule("70002")

        val kept = manager.retainAppLaunchedWithinLimits(listOf(within, overCap), emptyMap(), null)

        assertEquals(listOf(within), kept)
        // Trigger is counted for BOTH — occurrence limits advance even when the unit is ultimately dropped.
        verify(exactly = 1) { ndTriggersManager.increment("70001") }
        verify(exactly = 1) { ndTriggersManager.increment("70002") }
        verify(exactly = 1) { ndLimitsMatcher.matchWhenLimits(any(), "70001") }
        verify(exactly = 1) { ndLimitsMatcher.matchWhenLimits(any(), "70002") }
        confirmVerified(ndTriggersManager, ndLimitsMatcher) // exactly these interactions, nothing else
    }

    @Test
    fun `retainAppLaunchedWithinLimits keeps a unit with no inline rules but still counts the trigger`() {
        // A simple campaign: no whenTriggers (trivially qualifies on launch) and no whenLimits. It is kept,
        // and the occurrence counter still advances — mirrors in-app, which increments on every trigger match.
        val simple = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, "88888")

        val kept = manager.retainAppLaunchedWithinLimits(listOf(simple), emptyMap(), null)

        assertEquals(listOf(simple), kept)
        verify(exactly = 1) { ndTriggersManager.increment("88888") }
        confirmVerified(ndTriggersManager, ndLimitsMatcher) // no whenLimits -> matcher untouched
    }

    @Test
    fun `retainAppLaunchedWithinLimits drops a unit whose whenTriggers do not match (eg firstTimeOnly)`() {
        val unit =
            JSONObject()
                .put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
                .put(Constants.INAPP_WHEN_TRIGGERS, JSONArray().put(JSONObject().put("eventName", "App Launched")))
        every { triggersMatcher.matchEvent(any(), any()) } returns false // trigger condition not satisfied

        val kept = manager.retainAppLaunchedWithinLimits(listOf(unit), emptyMap(), null)

        assertTrue(kept.isEmpty())
        verify(exactly = 1) { triggersMatcher.matchEvent(any(), any()) }
        verify(exactly = 0) { ndTriggersManager.increment(any()) } // no match -> no occurrence count
        confirmVerified(ndTriggersManager, ndLimitsMatcher) // whenLimits never reached
    }

    @Test
    fun `retainAppLaunchedWithinLimits honors whenTriggers then whenLimits when both present`() {
        val unit =
            JSONObject()
                .put(Constants.INAPP_ID_IN_PAYLOAD, "70001")
                .put(Constants.INAPP_WHEN_TRIGGERS, JSONArray().put(JSONObject().put("eventName", "App Launched")))
                .put(Constants.INAPP_FC_LIMITS, JSONArray().put(JSONObject().put("type", "session").put("limit", 1)))
        every { triggersMatcher.matchEvent(any(), any()) } returns true
        every { ndLimitsMatcher.matchWhenLimits(any(), "70001") } returns true

        val kept = manager.retainAppLaunchedWithinLimits(listOf(unit), emptyMap(), null)

        assertEquals(listOf(unit), kept)
        verify(exactly = 1) { triggersMatcher.matchEvent(any(), any()) }
        verify(exactly = 1) { ndTriggersManager.increment("70001") }
        verify(exactly = 1) { ndLimitsMatcher.matchWhenLimits(any(), "70001") }
        confirmVerified(ndTriggersManager, ndLimitsMatcher)
    }

    @Test
    fun `retainAppLaunchedWithinLimits does not consult the ss-bundle`() {
        // App-launched campaigns are excluded from adUnit_notifs_ss (contract §5.2); the filter must
        // rely solely on inline rules and never read the bundle.
        val unit = appLaunchedUnitWithRule("70001")
        every { ndLimitsMatcher.matchWhenLimits(any(), "70001") } returns true

        manager.retainAppLaunchedWithinLimits(listOf(unit), emptyMap(), null)

        verify(exactly = 0) { ndStore.readServerSideNdMetaData() }
    }

    // ---- selectTopPriorityBand: "all ties at the top priority band" (server priority-flag parity) ----

    private fun pbUnit(ti: String, priority: Int, suppressed: Boolean = false) =
        JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, ti).put(Constants.INAPP_PRIORITY, priority).apply {
            if (suppressed) put(Constants.INAPP_SUPPRESSED, true)
        }

    private fun tis(units: List<JSONObject>) = units.map { it.optString(Constants.INAPP_ID_IN_PAYLOAD) }

    @Test
    fun `selectTopPriorityBand delivers only the highest priority band`() {
        val content = listOf(pbUnit("p10", 10), pbUnit("p3", 3), pbUnit("p2", 2), pbUnit("p1", 1))
        val sel = manager.selectTopPriorityBand(content, emptyList())
        assertEquals(listOf("p10"), tis(sel.winners)) // the scratch_24 case: 4 in -> only prio 10 out
        assertTrue(sel.cgAcks.isEmpty())
    }

    @Test
    fun `selectTopPriorityBand delivers all ties at the top band`() {
        val content = listOf(pbUnit("a", 10), pbUnit("b", 10), pbUnit("c", 5))
        val sel = manager.selectTopPriorityBand(content, emptyList())
        assertEquals(setOf("a", "b"), tis(sel.winners).toSet()) // both prio-10; prio-5 dropped
    }

    @Test
    fun `selectTopPriorityBand falls through an all-stub top band and acks it`() {
        val sel =
            manager.selectTopPriorityBand(
                content = listOf(pbUnit("c5", 5)),
                stubs = listOf(pbUnit("s10", 10, suppressed = true)),
            )
        assertEquals(listOf("c5"), tis(sel.winners)) // CG top band doesn't latch -> fall through to content
        assertEquals(listOf("s10"), tis(sel.cgAcks)) // top stub would have shown -> acked
    }

    @Test
    fun `selectTopPriorityBand acks only the delivering band stubs, not lower ones`() {
        val sel =
            manager.selectTopPriorityBand(
                content = listOf(pbUnit("c10", 10)),
                stubs = listOf(pbUnit("s10", 10, suppressed = true), pbUnit("s3", 3, suppressed = true)),
            )
        assertEquals(listOf("c10"), tis(sel.winners))
        assertEquals(listOf("s10"), tis(sel.cgAcks)) // s3 is below the delivering band -> not acked
    }

    @Test
    fun `selectTopPriorityBand with only stubs delivers nothing and acks all`() {
        val sel =
            manager.selectTopPriorityBand(
                content = emptyList(),
                stubs = listOf(pbUnit("s10", 10, suppressed = true), pbUnit("s5", 5, suppressed = true)),
            )
        assertTrue(sel.winners.isEmpty())
        assertEquals(setOf("s10", "s5"), tis(sel.cgAcks).toSet()) // no delivery ever latches -> all acked
    }
}
