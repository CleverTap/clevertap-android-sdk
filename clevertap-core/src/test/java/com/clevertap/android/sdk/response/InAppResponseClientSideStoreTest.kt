package com.clevertap.android.sdk.response

import android.content.Context
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.ControllerManager
import com.clevertap.android.sdk.CoreMetaData
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.inapp.TriggerManager
import com.clevertap.android.sdk.inapp.customtemplates.TemplatesManager
import com.clevertap.android.sdk.inapp.store.preference.FileStore
import com.clevertap.android.sdk.inapp.store.preference.ImpressionStore
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore
import com.clevertap.android.sdk.inapp.store.preference.InAppStore
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.json.JSONObject
import org.junit.Test

/**
 * SDK-6376: a client-side (CS) in-app list must be persisted whenever `inapp_notifs_cs` is present in the response,
 * even if it is empty. The server sends `[]` once no CS campaign is running, and the SDK has to drop the previously
 * stored campaigns on that signal.
 */
class InAppResponseClientSideStoreTest : BaseTestCase() {

    private lateinit var inAppStore: InAppStore
    private lateinit var impressionStore: ImpressionStore
    private lateinit var response: InAppResponse
    private lateinit var context: Context

    override fun setUp() {
        super.setUp()
        val config = mockk<CleverTapInstanceConfig>(relaxed = true)
        every { config.isAnalyticsOnly } returns false
        every { config.logger } returns mockk<Logger>(relaxed = true)
        every { config.accountId } returns "acc"

        inAppStore = mockk(relaxed = true)
        impressionStore = mockk(relaxed = true)
        val storeRegistry = mockk<StoreRegistry>(relaxed = true)
        every { storeRegistry.inAppStore } returns inAppStore
        every { storeRegistry.impressionStore } returns impressionStore
        every { storeRegistry.inAppAssetsStore } returns mockk<InAppAssetsStore>(relaxed = true)
        every { storeRegistry.legacyInAppStore } returns mockk<LegacyInAppStore>(relaxed = true)
        every { storeRegistry.filesStore } returns mockk<FileStore>(relaxed = true)

        context = mockk(relaxed = true)

        response =
            InAppResponse(
                config,
                mockk<ControllerManager>(relaxed = true),
                false,
                storeRegistry,
                mockk<TriggerManager>(relaxed = true),
                mockk<TemplatesManager>(relaxed = true),
                mockk<CoreMetaData>(relaxed = true),
            )
    }

    private fun csInApp(id: String) =
        """
        {"ti":$id,"type":"cover","whenTriggers":[{"eventName":"App Launched"}],
         "frequencyLimits":[{"type":"ever","limit":1}],"wzrk_ttl_offset":172800}
    """
            .trimIndent()

    // A client-side campaign with delayAfterTrigger lands in the delayed list instead of the immediate one.
    private fun delayedCsInApp(id: String) =
        """
        {"ti":$id,"type":"cover","whenTriggers":[{"eventName":"App Launched"}],
         "frequencyLimits":[{"type":"ever","limit":1}],"wzrk_ttl_offset":172800,"delayAfterTrigger":5}
    """
            .trimIndent()

    private fun process(body: String, source: CTResponseSource = CTResponseSource.A1) {
        response.processResponse(
            JSONObject(body),
            body,
            context,
            ResponseContext(isFullResponse = false, isUserSwitching = false, source = source),
        )
    }

    private fun ids(list: List<JSONObject>) = list.map { it.optString("ti") }

    @Test
    fun `non-empty cs list is stored`() {
        process("""{"inapp_notifs_cs":[${csInApp("1")}]}""")

        verify(exactly = 1) { inAppStore.storeClientSideInApps(match { it.size == 1 }) }
    }

    @Test
    fun `empty cs list replaces both the immediate and the delayed stored campaigns`() {
        // The server sends [] when no CS campaign is running any more. The stored copy must be dropped.
        process("""{"inapp_notifs_cs":[]}""")

        verify(exactly = 1) { inAppStore.storeClientSideInApps(emptyList()) }
        verify(exactly = 1) { inAppStore.storeClientSideDelayedInApps(emptyList()) }
    }

    @Test
    fun `cs list is split into the immediate and the delayed store`() {
        process("""{"inapp_notifs_cs":[${csInApp("1")},${delayedCsInApp("2")}]}""")

        verify(exactly = 1) { inAppStore.storeClientSideInApps(match { ids(it) == listOf("1") }) }
        verify(exactly = 1) { inAppStore.storeClientSideDelayedInApps(match { ids(it) == listOf("2") }) }
    }

    @Test
    fun `a list that no longer has delayed campaigns empties the delayed store`() {
        // Stored before: immediate D and delayed A. Now the server only lists D.
        process("""{"inapp_notifs_cs":[${csInApp("4")}]}""")

        verify(exactly = 1) { inAppStore.storeClientSideInApps(match { ids(it) == listOf("4") }) }
        verify(exactly = 1) { inAppStore.storeClientSideDelayedInApps(emptyList()) }
    }

    @Test
    fun `a list with only a delayed campaign empties the immediate store`() {
        // Stored before: immediate D, E, F and delayed A, B, C. Now the server only lists the delayed B.
        process("""{"inapp_notifs_cs":[${delayedCsInApp("2")}]}""")

        verify(exactly = 1) { inAppStore.storeClientSideInApps(emptyList()) }
        verify(exactly = 1) { inAppStore.storeClientSideDelayedInApps(match { ids(it) == listOf("2") }) }
    }

    @Test
    fun `missing cs key leaves the stored campaigns untouched`() {
        process("""{"inapp_notifs_ss":[]}""")

        verify(exactly = 0) { inAppStore.storeClientSideInApps(any()) }
        verify(exactly = 0) { inAppStore.storeClientSideDelayedInApps(any()) }
    }

    @Test
    fun `empty cs list from a content fetch response leaves the stored campaigns untouched`() {
        process("""{"inapp_notifs_cs":[]}""", CTResponseSource.CONTENT_FETCH)

        verify(exactly = 0) { inAppStore.storeClientSideInApps(any()) }
        verify(exactly = 0) { inAppStore.storeClientSideDelayedInApps(any()) }
    }

    @Test
    fun `stale ids remove the stored campaigns even when the response has no cs key`() {
        // The server attaches inapp_stale to any request that reports counts, with or without inapp_notifs_cs.
        // The ids are numbers from the server and are removed by their string value.
        process("""{"inapp_stale":[1796024206,"2"]}""")

        verify(exactly = 1) { inAppStore.removeClientSideInAppsByIds(setOf("1796024206", "2")) }
        verify(exactly = 0) { inAppStore.storeClientSideInApps(any()) }
    }

    @Test
    fun `no stale ids leaves the stored campaigns untouched`() {
        process("""{"inapp_notifs_ss":[]}""")

        verify(exactly = 0) { inAppStore.removeClientSideInAppsByIds(any()) }
    }

    @Test
    fun `a campaign that is both stale and in the cs list stays stored`() {
        // The stale ids are removed first and the new list is stored after, so a campaign that was
        // paused and started again is not lost. This order must not change.
        process("""{"inapp_notifs_cs":[${csInApp("1")}],"inapp_stale":[1]}""")

        verifyOrder {
            inAppStore.removeClientSideInAppsByIds(setOf("1"))
            inAppStore.storeClientSideInApps(match { ids(it) == listOf("1") })
        }
    }

    @Test
    fun `stale ids in a content fetch response clear the counts and remove the stored campaigns`() {
        process("""{"inapp_stale":[1796024206]}""", CTResponseSource.CONTENT_FETCH)

        verify(exactly = 1) { impressionStore.clear("1796024206") }
        verify(exactly = 1) { inAppStore.removeClientSideInAppsByIds(setOf("1796024206")) }
        verify(exactly = 0) { inAppStore.storeClientSideInApps(any()) }
        verify(exactly = 0) { inAppStore.storeClientSideDelayedInApps(any()) }
    }

    @Test
    fun `a blank stale id is not used to remove stored campaigns`() {
        process("""{"inapp_stale":["","2"]}""")

        verify(exactly = 1) { inAppStore.removeClientSideInAppsByIds(setOf("2")) }
    }
}
