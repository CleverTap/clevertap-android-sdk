package com.clevertap.android.sdk.inapp

import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.cryption.ICryptHandler
import com.clevertap.android.sdk.inapp.store.preference.FileStore
import com.clevertap.android.sdk.inapp.store.preference.ImpressionStore
import com.clevertap.android.sdk.inapp.store.preference.InAppAssetsStore
import com.clevertap.android.sdk.inapp.store.preference.InAppStore
import com.clevertap.android.sdk.inapp.store.preference.LegacyInAppStore
import com.clevertap.android.sdk.inapp.store.preference.StoreRegistry
import com.clevertap.android.sdk.store.preference.ICTPreference
import io.mockk.every
import io.mockk.mockk
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.json.JSONObject
import org.junit.Before
import org.junit.Test

/**
 * SDK-6451: an in-app waiting in the queue belongs to the session it arrived in. It is dropped when a new session
 * starts (app start, session timeout, user change), so a campaign that was stopped meanwhile is not shown.
 *
 * These tests use the real [InAppStore] and [StoreRegistryInAppQueue]. Only the disk and the encryption are replaced:
 * [files] holds one map per preference file, like one file per user on a phone.
 */
class InAppQueueNewSessionTest {

    private val files = HashMap<String, HashMap<String, String>>()
    private var fileInUse = USER_A_FILE

    private lateinit var prefs: ICTPreference
    private lateinit var cryptHandler: ICryptHandler
    private lateinit var inAppStore: InAppStore
    private lateinit var queue: StoreRegistryInAppQueue

    @Before
    fun setUp() {
        prefs = mockk(relaxed = true)
        every { prefs.readString(any(), any()) } answers { files[fileInUse]?.get(firstArg()) ?: secondArg() }
        every { prefs.writeString(any(), any()) } answers
            {
                files.getOrPut(fileInUse) { HashMap() }[firstArg()] = secondArg()
            }
        every { prefs.remove(any()) } answers { files[fileInUse]?.remove(firstArg<String>()) }
        every { prefs.changePreferenceName(any()) } answers { fileInUse = firstArg() }

        cryptHandler = mockk(relaxed = true)
        every { cryptHandler.encrypt(any()) } answers { firstArg() }
        every { cryptHandler.decrypt(any()) } answers { firstArg() }

        inAppStore = InAppStore(prefs, cryptHandler)
        queue = queueFor(inAppStore)
    }

    private fun queueFor(store: InAppStore) =
        StoreRegistryInAppQueue(
            StoreRegistry(
                inAppStore = store,
                impressionStore = mockk<ImpressionStore>(relaxed = true),
                legacyInAppStore = mockk<LegacyInAppStore>(relaxed = true),
                inAppAssetsStore = mockk<InAppAssetsStore>(relaxed = true),
                filesStore = mockk<FileStore>(relaxed = true),
            ),
            "Test",
        )

    private fun inApp(campaignId: Long) = JSONObject().put(Constants.INAPP_ID_IN_PAYLOAD, campaignId)

    private fun hasQueueOnDisk(file: String) = files[file]?.containsKey(Constants.INAPP_KEY) == true

    @Test
    fun `clear removes every waiting in-app from memory and from disk`() {
        // Five copies of the same campaign are waiting, like on a phone where the trigger event fired five times.
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }
        assertEquals(5, queue.getQueueLength())

        queue.clear()

        assertEquals(0, queue.getQueueLength())
        assertNull(queue.dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    @Test
    fun `an in-app that arrives after clear is kept and handed out`() {
        queue.enqueue(inApp(STOPPED_CAMPAIGN))
        queue.clear()

        queue.enqueue(inApp(LIVE_CAMPAIGN))

        assertEquals(1, queue.getQueueLength())
        assertEquals(LIVE_CAMPAIGN, queue.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
    }

    @Test
    fun `in-apps saved by the last app run are gone after the store is cleared on the next app start`() {
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }

        // The app is killed and started again: a new store and a new queue read the same file.
        val storeOfNewAppRun = InAppStore(prefs, cryptHandler)
        storeOfNewAppRun.removeServerSideInApps()
        val queueOfNewAppRun = queueFor(storeOfNewAppRun)

        assertNull(queueOfNewAppRun.dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    @Test
    fun `without the clear the next app start hands out an in-app saved by the last app run`() {
        // Documents why the clear is needed: the queue is on disk and survives an app restart.
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        val queueOfNewAppRun = queueFor(InAppStore(prefs, cryptHandler))

        assertEquals(STOPPED_CAMPAIGN, queueOfNewAppRun.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
    }

    @Test
    fun `user change - clear after the store moved to the new user's file leaves nothing for the new user`() {
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        inAppStore.onChangeUser("userB", "acc")
        queue.clear()

        assertNull(queue.dequeue())
        assertFalse(hasQueueOnDisk(fileInUse))
    }

    @Test
    fun `user change - clear before the store moved to the new user's file leaves nothing for the new user`() {
        // The clear runs on the in-app thread and the file change on another thread, so either order can happen.
        // User B's file still holds an in-app from an earlier login of user B.
        files[USER_B_FILE] = hashMapOf(Constants.INAPP_KEY to "[${inApp(STOPPED_CAMPAIGN)}]")
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        queue.clear()
        inAppStore.onChangeUser("userB", "acc")

        assertEquals(USER_B_FILE, fileInUse)
        assertNull(queue.dequeue())
        // User B's first new in-app replaces what was left in the file.
        queue.enqueue(inApp(LIVE_CAMPAIGN))
        assertEquals("[${inApp(LIVE_CAMPAIGN)}]", files[USER_B_FILE]?.get(Constants.INAPP_KEY))
    }

    private companion object {
        const val USER_A_FILE = "inApp:userA:acc"
        const val USER_B_FILE = "inApp:userB:acc"
        // Made-up campaign ids.
        const val STOPPED_CAMPAIGN = 1700000001L
        const val LIVE_CAMPAIGN = 1700000002L
    }
}
