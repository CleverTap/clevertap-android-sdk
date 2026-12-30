package com.clevertap.android.sdk.pushnotification

import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.utils.Clock
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** [LiveUpdateBroadcastManager] against the real [LiveUpdateTopicStore], for flows that span several pushes. */
@RunWith(RobolectricTestRunner::class)
class LiveUpdateBroadcastManagerStoreTest {

    private var now = START
    private val store =
        LiveUpdateTopicStore(
            ApplicationProvider.getApplicationContext<Context>()
                .getSharedPreferences(LiveUpdateTopicStore.PREFS_NAMESPACE, Context.MODE_PRIVATE),
        )
    private val subscriber = mockk<LiveUpdateTopicSubscriber>(relaxed = true)
    private val clock =
        mockk<Clock> {
            every { currentTimeSeconds() } answers { now }
            every { currentTimeMillis() } answers { now * 1000 }
        }
    private val showing = mutableSetOf<String>()
    private val closed = mutableListOf<Pair<String, String>>()
    private val manager =
        LiveUpdateBroadcastManager(
            store = store,
            subscriber = subscriber,
            clock = clock,
            accountId = "acc",
            logger = mockk<ILogger>(relaxed = true),
            isShowing = { it in showing },
            onClosed = { topic, reason -> closed += topic to reason },
        )

    private fun push(action: String? = null, timestamp: Long, dismissal: Long = START + 60, event: String? = null) =
        Bundle().apply {
            putString(Constants.WZRK_LIVE_UPDATE, "true")
            putString(Constants.WZRK_LIVE_UPDATE_EVENT, event ?: "start".takeIf { action == "subscribe" } ?: "update")
            putString(Constants.WZRK_LIVE_UPDATE_TOPIC, TOPIC)
            putString(Constants.WZRK_LIVE_UPDATE_ID, "match")
            putString("timestamp", "$timestamp")
            if (action != null) {
                putString(Constants.WZRK_TOPIC_ACTION, action)
            }
            if (action == "subscribe") {
                putString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE, "$dismissal")
            }
        }

    @Test
    fun `late pushes after expiry are all dropped, not re-adopted`() {
        assertTrue(manager.onReceived(push(action = "subscribe", timestamp = START)))

        now = START + 61
        assertFalse(manager.onReceived(push(timestamp = START + 30)))
        assertFalse(manager.onReceived(push(timestamp = START + 40)))

        assertNull(store.get(TOPIC))
        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `a new subscribe for a closed topic opens it again`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.expire(TOPIC)
        assertTrue(store.closedAt(TOPIC) != null)

        assertTrue(manager.onReceived(push(action = "subscribe", timestamp = START + 1)))

        assertTrue(store.closedAt(TOPIC) == null)
        assertTrue(manager.onReceived(push(timestamp = START + 5)))
    }

    @Test
    fun `END delivered before its START leaves the topic unsubscribed`() {
        assertTrue(manager.onReceived(push(action = "unsubscribe", timestamp = START + 30)))
        assertFalse(manager.onReceived(push(action = "subscribe", timestamp = START)))

        assertNull(store.get(TOPIC))
        verify(exactly = 0) { subscriber.subscribe(any()) }
    }

    @Test
    fun `a newer run queued behind an expired subscribe still opens`() {
        now = START + 1_000
        // Run 1's subscribe arrives after its dismissal_date, then run 2's, sent before the device reconnected.
        assertFalse(manager.onReceived(push(action = "subscribe", timestamp = START)))
        assertTrue(manager.onReceived(push(action = "subscribe", timestamp = START + 500, dismissal = START + 5_000)))

        verify(exactly = 1) { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `a redelivered older unsubscribe keeps the newer close time`() {
        manager.onReceived(push(action = "subscribe", timestamp = START + 150, dismissal = START + 5_000))
        manager.onReceived(push(action = "unsubscribe", timestamp = START + 200))
        // Run 1's unsubscribe and run 2's subscribe, both redelivered after run 2 closed.
        manager.onReceived(push(action = "unsubscribe", timestamp = START + 100))
        assertFalse(manager.onReceived(push(action = "subscribe", timestamp = START + 150, dismissal = START + 5_000)))

        verify(exactly = 1) { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `a run keeps its subscribe push's wzrk keys, without the topic action`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        val wzrk = store.get(TOPIC)?.wzrk.orEmpty()
        assertTrue(wzrk[Constants.WZRK_LIVE_UPDATE_ID] == "match")
        assertTrue(Constants.WZRK_TOPIC_ACTION !in wzrk)
    }

    @Test
    fun `an end past dismissal_date still updates the card this install shows`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        showing += "match"

        now = START + 61
        assertTrue(manager.onReceived(push(timestamp = START + 50, event = "end")))

        assertNull(store.get(TOPIC))
        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `an end past dismissal_date with no card showing is dropped`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        now = START + 61
        assertFalse(manager.onReceived(push(timestamp = START + 50, event = "end")))
    }

    @Test
    fun `an end after an unsubscribe still updates the card this install shows`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.onReceived(push(action = "unsubscribe", timestamp = START + 5))
        showing += "match"

        assertTrue(manager.onReceived(push(timestamp = START + 6, event = "end")))
        assertFalse(manager.onReceived(push(timestamp = START + 7)))
    }

    @Test
    fun `closeAll also returns runs past dismissal_date, so their cards can be cancelled`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        now = START + 61
        assertEquals(listOf(TOPIC), manager.closeAll("user_switch").map { it.topic })

        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `closeAll returns a run whose end was shown as ended`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.markEnded(TOPIC)

        assertEquals(listOf(true), manager.closeAll("user_switch").map { it.ended })
    }

    @Test
    fun `a removal at the card's timeout doesn't unsubscribe`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        manager.onDismissed(
            push(timestamp = START).apply { putLong(CTLiveUpdateDismissReceiver.EXTRA_TIMEOUT_AT_MILLIS, now * 1000) },
        )

        assertTrue(store.get(TOPIC) != null)
        verify(exactly = 0) { subscriber.unsubscribe(any()) }
    }

    @Test
    fun `a swipe before the card's timeout unsubscribes`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        manager.onDismissed(
            push(timestamp = START).apply {
                putLong(CTLiveUpdateDismissReceiver.EXTRA_TIMEOUT_AT_MILLIS, (now + 600) * 1000)
            },
        )

        assertNull(store.get(TOPIC))
        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `a post with no timeout keeps the run's last timeout deadline`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        val update = push(timestamp = START + 1)
        val first = (now + 5) * 1000
        val second = (now + 9) * 1000

        assertEquals(first, manager.timeoutAtMillis(update, first))
        assertEquals(first, manager.timeoutAtMillis(update, null))
        assertEquals(second, manager.timeoutAtMillis(update, second))
        assertEquals(second, manager.timeoutAtMillis(update, null))
    }

    @Test
    fun `a push with no run keeps its own timeout deadline`() {
        assertEquals(null, manager.timeoutAtMillis(push(timestamp = START), null))
        assertEquals(5_000L, manager.timeoutAtMillis(push(timestamp = START), 5_000L))
    }

    @Test
    fun `a timeout deadline already past is not carried to the next post`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        val update = push(timestamp = START + 1)
        manager.timeoutAtMillis(update, (now + 10) * 1000)

        now += 11
        assertNull(manager.timeoutAtMillis(update, null))
    }

    @Test
    fun `a removal at the timeout after dismissal_date closes the run`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))

        now = START + 60
        manager.onDismissed(
            push(timestamp = START).apply { putLong(CTLiveUpdateDismissReceiver.EXTRA_TIMEOUT_AT_MILLIS, now * 1000) },
        )

        assertNull(store.get(TOPIC))
        assertEquals(listOf(TOPIC to "expired"), closed)
    }

    @Test
    fun `marking a run that just closed doesn't bring it back`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.onReceived(push(action = "unsubscribe", timestamp = START + 1))

        manager.markEnded(TOPIC)
        manager.timeoutAtMillis(push(timestamp = START + 2), 5_000L)

        assertNull(store.get(TOPIC))
    }

    @Test
    fun `onClosed reports each close with its reason`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.onReceived(push(action = "unsubscribe", timestamp = START + 1))

        assertEquals(listOf(TOPIC to "unsubscribe"), closed)
    }

    @Test
    fun `closed markers are pruned at most once per interval`() {
        manager.onReceived(push(action = "subscribe", timestamp = START))
        manager.expire(TOPIC)
        val other = "other_topic"

        now = START + LiveUpdateBroadcastManager.CLOSED_MARKER_SECONDS + 1
        store.markClosed(other, closedAtSeconds = now, sentAtSeconds = null, pruneBeforeSeconds = now - 10)
        assertNull(store.closedAt(TOPIC))

        store.markClosed(TOPIC, closedAtSeconds = now, sentAtSeconds = null, pruneBeforeSeconds = now + 10)
        assertTrue(store.closedAt(other) != null)
    }

    private companion object {
        const val START = 1_793_943_903L
        const val TOPIC = "ct_la_topic"
    }
}
