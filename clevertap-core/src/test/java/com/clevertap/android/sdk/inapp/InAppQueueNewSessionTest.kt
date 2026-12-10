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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
    fun `clear drops every waiting in-app, from memory and from disk`() {
        // Five copies of the same campaign are waiting, like on a phone where the trigger event fired five times.
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }
        assertEquals(5, queue.getQueueLength())

        queue.clear()

        assertEquals(0, queue.getQueueLength())
        assertNull(queue.dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    @Test
    fun `clear alone does not touch the disk, the next queue use does`() {
        // clear is called on the main thread when the session times out, so it must not do disk work.
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        queue.clear()
        assertTrue(hasQueueOnDisk(USER_A_FILE))

        assertNull(queue.dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    @Test
    fun `an in-app that arrives after clear is kept and the older ones are not`() {
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }
        queue.clear()

        // Nothing was dequeued in between: the new in-app is saved straight after the clear.
        queue.enqueue(inApp(LIVE_CAMPAIGN))

        assertEquals(1, queue.getQueueLength())
        assertEquals(LIVE_CAMPAIGN, queue.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
        assertNull(queue.dequeue())
    }

    @Test
    fun `a new app run drops the in-apps saved by the last app run`() {
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }
        assertTrue(hasQueueOnDisk(USER_A_FILE))

        // The app is killed and started again: a new store and a new queue read the same file.
        val queueOfNewAppRun = queueFor(InAppStore(prefs, cryptHandler))

        assertNull(queueOfNewAppRun.dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    @Test
    fun `a new app run keeps an in-app that is saved before anything is dequeued`() {
        // For example a test in-app from a push tap: it is saved before the first session of the new app run.
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }
        val queueOfNewAppRun = queueFor(InAppStore(prefs, cryptHandler))

        queueOfNewAppRun.enqueue(inApp(LIVE_CAMPAIGN))

        assertEquals(LIVE_CAMPAIGN, queueOfNewAppRun.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
        assertNull(queueOfNewAppRun.dequeue())
    }

    @Test
    fun `user change - the new user is not handed an in-app of the previous user`() {
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        // LoginController calls clear at the start of the user switch, then the store moves to the new user's file.
        queue.clear()
        inAppStore.onChangeUser("userB", "acc")

        assertEquals(USER_B_FILE, fileInUse)
        assertNull(queue.dequeue())
        assertFalse(hasQueueOnDisk(USER_B_FILE))
    }

    @Test
    fun `user change - a queue use between clear and the file change still leaves nothing for the new user`() {
        // Another thread can use the queue right after clear and before the store moves to the new user's file.
        // User B's file still holds an in-app from an earlier login of user B.
        files[USER_B_FILE] = hashMapOf(Constants.INAPP_KEY to "[${inApp(STOPPED_CAMPAIGN)}]")
        queue.enqueue(inApp(STOPPED_CAMPAIGN))

        queue.clear()
        assertEquals(0, queue.getQueueLength())
        inAppStore.onChangeUser("userB", "acc")

        assertEquals(USER_B_FILE, fileInUse)
        assertNull(queue.dequeue())
        // User B's first new in-app replaces what was left in the file.
        queue.enqueue(inApp(LIVE_CAMPAIGN))
        assertEquals("[${inApp(LIVE_CAMPAIGN)}]", files[USER_B_FILE]?.get(Constants.INAPP_KEY))
        assertEquals(1, queue.getQueueLength())
    }

    @Test
    fun `user change - an in-app saved for the new user before the store moves to the new file is kept`() {
        // The new user's profile push runs after the clear and before the store moves to user B's file.
        repeat(5) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }

        queue.clear()
        queue.enqueue(inApp(LIVE_CAMPAIGN))
        inAppStore.onChangeUser("userB", "acc")

        // User B gets the new in-app and nothing of user A.
        assertEquals(USER_B_FILE, fileInUse)
        assertEquals(LIVE_CAMPAIGN, queue.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
        assertNull(queue.dequeue())

        // A copy of the new in-app was written to user A's file, because the store still pointed there. User A
        // never gets it: it is dropped when user A's file is used again, for example after an app restart.
        assertEquals("[${inApp(LIVE_CAMPAIGN)}]", files[USER_A_FILE]?.get(Constants.INAPP_KEY))
        fileInUse = USER_A_FILE
        assertNull(queueFor(InAppStore(prefs, cryptHandler)).dequeue())
        assertFalse(hasQueueOnDisk(USER_A_FILE))
    }

    /** A store with its own preference file, like a second SDK account in the same app. */
    private fun storeWithOwnFile(file: String): InAppStore {
        val ownPrefs = mockk<ICTPreference>(relaxed = true)
        every { ownPrefs.readString(any(), any()) } answers { files[file]?.get(firstArg()) ?: secondArg() }
        every { ownPrefs.writeString(any(), any()) } answers
            {
                files.getOrPut(file) { HashMap() }[firstArg()] = secondArg()
            }
        every { ownPrefs.remove(any()) } answers { files[file]?.remove(firstArg<String>()) }
        return InAppStore(ownPrefs, cryptHandler)
    }

    @Test
    fun `two accounts - clearing the queue of one account leaves the other account's queue intact`() {
        // One app with two SDK accounts. Each has its own queue, its own clear request and its own file.
        val queueOfAccountX = queueFor(storeWithOwnFile(ACCOUNT_X_FILE))
        val queueOfAccountY = queueFor(storeWithOwnFile(ACCOUNT_Y_FILE))
        repeat(5) {
            queueOfAccountX.enqueue(inApp(STOPPED_CAMPAIGN))
            queueOfAccountY.enqueue(inApp(LIVE_CAMPAIGN))
        }

        // Account X's session times out, or its user changes. Nothing happens on account Y.
        queueOfAccountX.clear()

        assertEquals(0, queueOfAccountX.getQueueLength())
        assertNull(queueOfAccountX.dequeue())
        assertFalse(hasQueueOnDisk(ACCOUNT_X_FILE))
        assertEquals(5, queueOfAccountY.getQueueLength())
        assertTrue(hasQueueOnDisk(ACCOUNT_Y_FILE))
        assertEquals(LIVE_CAMPAIGN, queueOfAccountY.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD))
    }

    @Test
    fun `clear and enqueue from two threads never lose the new in-app and never hand out an old one`() {
        // One thread ends the session and saves the first in-app of the next one. Another thread, like the in-app
        // thread, keeps dequeuing. Whatever the timing: the new in-app comes out exactly once, and no old in-app
        // comes out of a dequeue that started after the clear.
        repeat(200) { round ->
            val stopDequeuing = AtomicBoolean(false)
            val clearDone = AtomicBoolean(false)
            val newInAppsHandedOut = AtomicInteger(0)
            val oldInAppsHandedOutAfterClear = AtomicInteger(0)
            repeat(3) { queue.enqueue(inApp(STOPPED_CAMPAIGN)) }

            val dequeuer = Thread {
                while (!stopDequeuing.get()) {
                    val startedAfterClear = clearDone.get()
                    val campaignId = queue.dequeue()?.optLong(Constants.INAPP_ID_IN_PAYLOAD) ?: continue
                    if (campaignId == LIVE_CAMPAIGN) {
                        newInAppsHandedOut.incrementAndGet()
                    } else if (startedAfterClear) {
                        oldInAppsHandedOutAfterClear.incrementAndGet()
                    }
                }
            }
            dequeuer.start()
            queue.clear()
            clearDone.set(true)
            queue.enqueue(inApp(LIVE_CAMPAIGN))
            while (queue.getQueueLength() > 0) {
                Thread.yield()
            }
            stopDequeuing.set(true)
            dequeuer.join()

            assertEquals(1, newInAppsHandedOut.get(), "round $round: the new in-app is handed out once")
            assertEquals(0, oldInAppsHandedOutAfterClear.get(), "round $round: no old in-app after the clear")
        }
    }

    private companion object {
        const val USER_A_FILE = "inApp:userA:acc"
        const val USER_B_FILE = "inApp:userB:acc"
        const val ACCOUNT_X_FILE = "inApp:userA:accountX"
        const val ACCOUNT_Y_FILE = "inApp:userA:accountY"
        // Made-up campaign ids.
        const val STOPPED_CAMPAIGN = 1700000001L
        const val LIVE_CAMPAIGN = 1700000002L
    }
}
