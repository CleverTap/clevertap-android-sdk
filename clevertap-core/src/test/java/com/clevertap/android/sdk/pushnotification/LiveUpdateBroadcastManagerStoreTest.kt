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
    private val clock = mockk<Clock> { every { currentTimeSeconds() } answers { now } }
    private val manager =
        LiveUpdateBroadcastManager(
            store = store,
            subscriber = subscriber,
            clock = clock,
            accountId = "acc",
            logger = mockk<ILogger>(relaxed = true),
        )

    private fun push(action: String? = null, timestamp: Long, dismissal: Long = START + 60) =
        Bundle().apply {
            putString(Constants.WZRK_LIVE_UPDATE, "true")
            putString(Constants.WZRK_LIVE_UPDATE_EVENT, if (action == "subscribe") "start" else "update")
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

    private companion object {
        const val START = 1_793_943_903L
        const val TOPIC = "ct_la_topic"
    }
}
