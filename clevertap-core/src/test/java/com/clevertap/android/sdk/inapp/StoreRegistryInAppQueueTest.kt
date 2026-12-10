package com.clevertap.android.sdk.inapp

import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.inapp.store.preference.FileStore
import com.clevertap.android.sdk.inapp.store.preference.ImpressionStore
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore
import com.clevertap.android.sdk.inapp.store.preference.InAppStore
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.sdk.toList
import com.clevertap.android.sdk.validation.ValidationResult
import io.mockk.clearMocks
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Test

class StoreRegistryInAppQueueTest {

    private lateinit var storeRegistry: StoreRegistry
    private lateinit var mockInAppStore: InAppStore
    private lateinit var mockImpressionStore: ImpressionStore
    private lateinit var mockLegacyInAppStore: LegacyInAppStore
    private lateinit var mockFileStore: FileStore
    private lateinit var mockInAppAssetsStore: InAppAssetsStore

    private lateinit var inAppQueue: StoreRegistryInAppQueue

    @Before
    fun setup() {
        mockInAppStore = mockk(relaxed = true)
        mockImpressionStore = mockk(relaxed = true)
        mockLegacyInAppStore = mockk(relaxed = true)
        mockFileStore = mockk(relaxed = true)
        mockInAppAssetsStore = mockk(relaxed = true)
        storeRegistry =
            StoreRegistry(
                mockInAppStore,
                mockImpressionStore,
                mockLegacyInAppStore,
                mockInAppAssetsStore,
                mockFileStore,
            )
        inAppQueue = queueInRunningSession()
    }

    /**
     * A new queue removes what the last app run stored, on its first use. That first use is done here, so a test starts
     * like in a running session and only sees the store calls of its own steps.
     */
    private fun queueInRunningSession(onQueueDropped: (ValidationResult) -> Unit = {}): StoreRegistryInAppQueue {
        val queue = StoreRegistryInAppQueue(storeRegistry, "Test", onQueueDropped)
        queue.getQueueLength()
        clearMocks(mockInAppStore, answers = false)
        return queue
    }

    @Test
    fun `enqueue single Object results in objectEnqueued`() {
        val jsonObject = JSONObject().put("key", "value")
        val fakeQueue = JSONArray().toList<JSONObject>()
        every { mockInAppStore.readServerSideInApps() } returns fakeQueue

        inAppQueue.enqueue(jsonObject)

        val expected = JSONArray().put(jsonObject)

        verify { mockInAppStore.storeServerSideInApps(expected.toList()) }
    }

    @Test
    fun `enqueue single Object when inAppStore is null`() {
        val jsonObject = JSONObject().put("key", "value")
        val storeRegistry =
            StoreRegistry(
                null,
                mockImpressionStore,
                mockLegacyInAppStore,
                mockInAppAssetsStore,
                mockFileStore,
            )
        val inAppQueue = StoreRegistryInAppQueue(storeRegistry, "Test")

        inAppQueue.enqueue(jsonObject)

        confirmVerified(mockInAppStore)
    }

    @Test
    fun `enqueueAll multiple Objects results in objectsEnqueued`() {
        val jsonArray = JSONArray().put(JSONObject().put("key1", "value1")).put(JSONObject().put("key2", "value2"))
        val fakeQueue = JSONArray().toList<JSONObject>()
        every { mockInAppStore.readServerSideInApps() } returns fakeQueue

        inAppQueue.enqueueAll(jsonArray.toList())

        val expected = JSONArray().put(jsonArray.getJSONObject(0)).put(jsonArray.getJSONObject(1))

        verify { mockInAppStore.storeServerSideInApps(expected.toList()) }
    }

    @Test
    fun `enqueueAll with mixed data types ignores non-JSONObject elements`() {
        val jsonArray =
            JSONArray()
                .put(JSONObject().put("key1", "value1"))
                .put("nonJsonObjectData")
                .put(JSONObject().put("key2", "value2"))
        val fakeQueue = JSONArray().toList<JSONObject>()
        every { mockInAppStore.readServerSideInApps() } returns fakeQueue

        inAppQueue.enqueueAll(jsonArray.toList())

        // Only valid JSONObjects should be stored in the queue
        val expected = JSONArray().put(jsonArray.getJSONObject(0)).put(jsonArray.getJSONObject(2))
        verify { mockInAppStore.storeServerSideInApps(expected.toList()) }
    }

    @Test
    fun `enqueueAll when argument json array is empty`() {
        val jsonArray = JSONArray().toList<JSONObject>()
        val fakeQueue = JSONArray().toList<JSONObject>()

        inAppQueue.enqueueAll(jsonArray)

        verify(exactly = 0) { mockInAppStore.storeServerSideInApps(fakeQueue) }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test
    fun `dequeue when queue is not empty returns dequeuedObject`() {
        val jsonObject = JSONObject().put("key", "value")
        val fakeQueue = JSONArray().put(jsonObject).toList<JSONObject>()
        every { mockInAppStore.readServerSideInApps() } returns fakeQueue

        val dequeuedObject = inAppQueue.dequeue()

        verify { mockInAppStore.storeServerSideInApps(JSONArray().toList<JSONObject>()) }
        assertEquals(jsonObject.toString(), dequeuedObject?.toString())
    }

    @Test
    fun `dequeue when queue is empty returns null`() {
        val input = JSONArray().toList<JSONObject>()
        every { mockInAppStore.readServerSideInApps() } returns input

        val dequeuedObject = inAppQueue.dequeue()

        assertNull(dequeuedObject)
    }

    @Test
    fun `enqueueAll when save throws OutOfMemoryError drops the queue and reports 596`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))
        every { mockInAppStore.storeServerSideInApps(any()) } throws OutOfMemoryError()
        every { mockInAppStore.serverSideInAppsStoredLength() } returns 40

        inAppQueue.enqueueAll(listOf(JSONObject().put("id", 2)))

        verify { mockInAppStore.removeServerSideInApps() }
        assertEquals(1, reported.size)
        assertEquals(Constants.INAPP_QUEUE_SAVE_OOM_ERROR_CODE, reported[0].errorCode)
        assertEquals("${Constants.INAPP_QUEUE_SAVE_OOM_ERROR_MSG}, items=2, prevLen=40", reported[0].errorDesc)
    }

    @Test
    fun `dequeue when save throws OutOfMemoryError drops the queue and returns null`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))
        every { mockInAppStore.storeServerSideInApps(any()) } throws OutOfMemoryError()

        val dequeuedObject = inAppQueue.dequeue()

        assertNull(dequeuedObject)
        verify { mockInAppStore.removeServerSideInApps() }
        assertEquals(Constants.INAPP_QUEUE_SAVE_OOM_ERROR_CODE, reported.single().errorCode)
    }

    @Test
    fun `enqueue when read throws OutOfMemoryError drops the stored queue, reports 597 and keeps the new inApp`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        val inApp = JSONObject().put("id", 2)
        every { mockInAppStore.readServerSideInApps() } throws OutOfMemoryError()
        every { mockInAppStore.serverSideInAppsStoredLength() } returns 40

        inAppQueue.enqueue(inApp)

        verify { mockInAppStore.removeServerSideInApps() }
        verify { mockInAppStore.storeServerSideInApps(listOf(inApp)) }
        assertEquals(Constants.INAPP_QUEUE_READ_OOM_ERROR_CODE, reported.single().errorCode)
        assertEquals("${Constants.INAPP_QUEUE_READ_OOM_ERROR_MSG}, len=40", reported.single().errorDesc)
    }

    @Test
    fun `dequeue when read throws OutOfMemoryError returns null`() {
        every { mockInAppStore.readServerSideInApps() } throws OutOfMemoryError()

        assertNull(inAppQueue.dequeue())
        verify { mockInAppStore.removeServerSideInApps() }
    }

    @Test
    fun `queue is still dropped when reporting throws`() {
        val inAppQueue = queueInRunningSession { throw OutOfMemoryError() }
        every { mockInAppStore.readServerSideInApps() } returns emptyList()
        every { mockInAppStore.storeServerSideInApps(any()) } throws OutOfMemoryError()

        inAppQueue.enqueue(JSONObject().put("id", 1))

        verify { mockInAppStore.removeServerSideInApps() }
    }

    @Test
    fun `successful save does not report`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        every { mockInAppStore.readServerSideInApps() } returns emptyList()

        inAppQueue.enqueue(JSONObject().put("id", 1))

        assertEquals(0, reported.size)
        verify(exactly = 0) { mockInAppStore.removeServerSideInApps() }
    }

    @Test
    fun `when prefs failed to load, queue is empty, nothing is deleted and 598 is reported once`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        val loadFailure = IllegalStateException(OutOfMemoryError())
        every { mockInAppStore.readServerSideInApps() } throws loadFailure
        every { mockInAppStore.storeServerSideInApps(any()) } throws loadFailure

        inAppQueue.enqueue(JSONObject().put("id", 1))
        assertNull(inAppQueue.dequeue())
        assertEquals(0, inAppQueue.getQueueLength())

        verify(exactly = 0) { mockInAppStore.removeServerSideInApps() }
        assertEquals(Constants.INAPP_QUEUE_PREFS_LOAD_OOM_ERROR_CODE, reported.single().errorCode)
        assertEquals(Constants.INAPP_QUEUE_PREFS_LOAD_OOM_ERROR_MSG, reported.single().errorDesc)
    }

    @Test
    fun `when prefs failed to load on save only, enqueue does not throw`() {
        every { mockInAppStore.readServerSideInApps() } returns emptyList()
        every { mockInAppStore.storeServerSideInApps(any()) } throws IllegalStateException(OutOfMemoryError())

        inAppQueue.enqueue(JSONObject().put("id", 1))

        verify(exactly = 0) { mockInAppStore.removeServerSideInApps() }
    }

    @Test(expected = IllegalStateException::class)
    fun `IllegalStateException not caused by OutOfMemoryError is rethrown`() {
        every { mockInAppStore.readServerSideInApps() } throws IllegalStateException("other")

        inAppQueue.enqueue(JSONObject().put("id", 1))
    }

    @Test
    fun `getQueueLength returns correctLength`() {
        val jsonArray = JSONArray().put(JSONObject().put("key", "value"))
        every { mockInAppStore.readServerSideInApps() } returns jsonArray.toList()

        val queueLength = inAppQueue.getQueueLength()

        assertEquals(1, queueLength)
    }

    // SDK-6451: an in-app waiting in the queue is dropped when a new session starts.

    @Test
    fun `a new queue removes the stored queue on first use without reading it`() {
        // A new app run: the store still holds what the last app run saved.
        val newQueue = StoreRegistryInAppQueue(storeRegistry, "Test")

        assertNull(newQueue.dequeue())

        verify(exactly = 1) { mockInAppStore.removeServerSideInApps() }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test
    fun `a new queue removes the stored queue only once`() {
        val newQueue = StoreRegistryInAppQueue(storeRegistry, "Test")
        every { mockInAppStore.readServerSideInApps() } returns emptyList()

        newQueue.enqueue(JSONObject().put("id", 1))
        newQueue.enqueue(JSONObject().put("id", 2))

        verify(exactly = 1) { mockInAppStore.removeServerSideInApps() }
    }

    @Test
    fun `the first in-app of a new app run is kept`() {
        // For example a test in-app from a push tap, which is enqueued before anything is dequeued.
        val newQueue = StoreRegistryInAppQueue(storeRegistry, "Test")
        val testInApp = JSONObject().put("id", 1)

        newQueue.enqueue(testInApp)

        verifyOrder {
            mockInAppStore.removeServerSideInApps()
            mockInAppStore.storeServerSideInApps(listOf(testInApp))
        }
    }

    @Test
    fun `clear does no store work by itself`() {
        inAppQueue.clear()

        confirmVerified(mockInAppStore)
    }

    @Test
    fun `dequeue after clear removes the stored queue and returns null`() {
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))

        inAppQueue.clear()

        assertNull(inAppQueue.dequeue())
        verify(exactly = 1) { mockInAppStore.removeServerSideInApps() }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test
    fun `enqueue after clear removes the stored queue and keeps only the new in-app`() {
        val newInApp = JSONObject().put("id", 2)
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))

        inAppQueue.clear()
        inAppQueue.enqueue(newInApp)

        verifyOrder {
            mockInAppStore.removeServerSideInApps()
            mockInAppStore.storeServerSideInApps(listOf(newInApp))
        }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test
    fun `insertInFront after clear removes the stored queue and keeps only the new in-app`() {
        val newInApp = JSONObject().put("id", 2)
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))

        inAppQueue.clear()
        inAppQueue.insertInFront(newInApp)

        verify(exactly = 1) { mockInAppStore.storeServerSideInApps(listOf(newInApp)) }
    }

    @Test
    fun `clear before the in-app store is ready is applied once the store is there`() {
        val storeRegistry =
            StoreRegistry(
                null,
                mockImpressionStore,
                mockLegacyInAppStore,
                mockInAppAssetsStore,
                mockFileStore,
            )
        val inAppQueue = StoreRegistryInAppQueue(storeRegistry, "Test")

        inAppQueue.clear()
        assertEquals(0, inAppQueue.getQueueLength())
        confirmVerified(mockInAppStore)

        storeRegistry.inAppStore = mockInAppStore
        assertEquals(0, inAppQueue.getQueueLength())
        verify(exactly = 1) { mockInAppStore.removeServerSideInApps() }
    }

    @Test
    fun `when the stored queue cannot be removed, the queue is empty, 598 is reported and the removal is tried again`() {
        val reported = mutableListOf<ValidationResult>()
        val inAppQueue = queueInRunningSession { reported.add(it) }
        every { mockInAppStore.removeServerSideInApps() } throws IllegalStateException(OutOfMemoryError()) andThen Unit
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))

        inAppQueue.clear()

        // First use: the prefs file cannot be loaded. Nothing is handed out.
        assertNull(inAppQueue.dequeue())
        assertEquals(Constants.INAPP_QUEUE_PREFS_LOAD_OOM_ERROR_CODE, reported.single().errorCode)
        // Next use: the removal is tried again and works, so the old in-app is still not handed out.
        assertNull(inAppQueue.dequeue())
        verify(exactly = 2) { mockInAppStore.removeServerSideInApps() }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test
    fun `when the stored queue cannot be removed for any other reason, the removal is tried again`() {
        // Not the "prefs cannot be loaded" case. Any failure must keep the request, or the old queue would be read.
        every { mockInAppStore.removeServerSideInApps() } throws RuntimeException("disk error") andThen Unit
        every { mockInAppStore.readServerSideInApps() } returns listOf(JSONObject().put("id", 1))

        inAppQueue.clear()

        assertFailsWith<RuntimeException> { inAppQueue.dequeue() }
        // The request is still pending: the next use removes the stored queue and hands out nothing old.
        assertNull(inAppQueue.dequeue())
        verify(exactly = 2) { mockInAppStore.removeServerSideInApps() }
        verify(exactly = 0) { mockInAppStore.readServerSideInApps() }
    }

    @Test(expected = IllegalStateException::class)
    fun `an IllegalStateException not caused by OutOfMemoryError while removing the stored queue is rethrown`() {
        every { mockInAppStore.removeServerSideInApps() } throws IllegalStateException("other")

        inAppQueue.clear()
        inAppQueue.getQueueLength()
    }
}
