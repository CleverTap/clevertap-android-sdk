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

    private fun push(action: String? = null, timestamp: Long) =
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
                putString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE, "${START + 60}")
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

    private companion object {
        const val START = 1_793_943_903L
        const val TOPIC = "ct_la_topic"
    }
}
