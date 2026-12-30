package com.clevertap.android.sdk.pushnotification

import android.os.Bundle
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.ILogger
import com.clevertap.android.sdk.utils.Clock
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveUpdateBroadcastManagerTest {

    private val store = mockk<LiveUpdateTopicStore>(relaxed = true).also { every { it.get(any()) } returns null }
    private val subscriber = mockk<LiveUpdateTopicSubscriber>(relaxed = true)
    private val clock = mockk<Clock> { every { currentTimeSeconds() } returns NOW }
    private val manager =
        LiveUpdateBroadcastManager(
            store = store,
            subscriber = subscriber,
            clock = clock,
            accountId = "acc",
            logger = mockk<ILogger>(relaxed = true),
            softCap = 2,
        )

    private fun push(
        action: String? = null,
        liveUpdate: Boolean = true,
        laEvent: String? = "update",
        topic: String? = TOPIC,
        dismissal: String? = null,
        unsubOnDismiss: String? = null,
        timestamp: Long = NOW,
        message: String? = null,
    ) =
        mockk<Bundle>(relaxed = true) {
            every { getString(Constants.WZRK_LIVE_UPDATE) } returns if (liveUpdate) "true" else null
            every { getString(Constants.WZRK_LIVE_UPDATE_EVENT) } returns laEvent
            every { getString(Constants.WZRK_TOPIC_ACTION) } returns action
            every { getString(Constants.WZRK_LIVE_UPDATE_TOPIC) } returns topic
            every { getString(Constants.WZRK_LIVE_UPDATE_ID) } returns ACTIVITY
            every { getString(Constants.WZRK_LIVE_UPDATE_DISMISSAL_DATE) } returns dismissal
            every { getString(Constants.LIVE_UPDATE_TIMESTAMP) } returns "$timestamp"
            every { getString(Constants.NOTIF_MSG) } returns message
            every { getString(Constants.WZRK_TOPIC_UNSUB_ON_DISMISS) } returns unsubOnDismiss
        }

    private fun entry(
        topic: String,
        subscribedAt: Long = NOW,
        expiresAt: Long = NOW + 100,
        unsubOnDismiss: Boolean = false,
    ) = LiveUpdateTopicEntry(topic, ACTIVITY, "acc", subscribedAt, expiresAt, unsubOnDismiss)

    @Test
    fun `subscribe subscribes and records the run with dismissal_date and dismiss flag`() {
        every { store.all() } returns emptyList()
        val saved = slot<LiveUpdateTopicEntry>()

        manager.onReceived(
            push(action = "subscribe", laEvent = "start", dismissal = "${NOW + 60}", unsubOnDismiss = "true"),
        )

        verify { store.put(capture(saved)) }
        verify { subscriber.subscribe(TOPIC) }
        assertEquals(NOW + 60, saved.captured.expiresAtSeconds)
        assertTrue(saved.captured.unsubscribeOnDismiss)
    }

    @Test
    fun `subscribe with dismissal_date in milliseconds expires at most 7 days from now`() {
        every { store.all() } returns emptyList()
        val saved = slot<LiveUpdateTopicEntry>()

        manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${(NOW + 60) * 1000}"))

        verify { store.put(capture(saved)) }
        assertEquals(NOW + LiveUpdateBroadcastManager.CLOSED_MARKER_SECONDS, saved.captured.expiresAtSeconds)
    }

    @Test
    fun `subscribe without dismissal_date expires at timestamp plus 12h`() {
        every { store.all() } returns emptyList()
        val saved = slot<LiveUpdateTopicEntry>()

        manager.onReceived(push(action = "subscribe"))

        verify { store.put(capture(saved)) }
        assertEquals(NOW + Constants.LIVE_UPDATE_DEFAULT_LIFETIME_SECONDS, saved.captured.expiresAtSeconds)
    }

    @Test
    fun `live activity start without wzrk_topic_action does not subscribe`() {
        manager.onReceived(push(laEvent = "start"))

        verify(exactly = 0) { subscriber.subscribe(any()) }
    }

    @Test
    fun `live activity end without unsubscribe keeps the subscription`() {
        manager.onReceived(push(laEvent = "end"))

        verify(exactly = 0) { subscriber.unsubscribe(any()) }
    }

    @Test
    fun `unsubscribe reaches FCM even with no local record`() {
        every { store.remove(TOPIC) } returns null

        manager.onReceived(push(action = "unsubscribe"))

        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `topic push for an unknown run is adopted without subscribing`() {
        val saved = slot<LiveUpdateTopicEntry>()

        manager.onReceived(push(dismissal = "${NOW + 60}"))

        verify { store.put(capture(saved)) }
        assertEquals(NOW + 60, saved.captured.expiresAtSeconds)
        verify(exactly = 0) { subscriber.subscribe(any()) }
    }

    @Test
    fun `pure control message is not rendered, piggybacked one is`() {
        every { store.all() } returns emptyList()

        assertFalse(manager.onReceived(push(action = "subscribe", liveUpdate = false)))
        assertTrue(manager.onReceived(push(action = "subscribe", laEvent = "start")))
        assertTrue(manager.onReceived(push()))
    }

    @Test
    fun `swipe unsubscribes unless the run opted out`() {
        every { store.get(TOPIC) } returns entry(TOPIC, unsubOnDismiss = false)
        manager.onDismissed(push())
        verify(exactly = 0) { subscriber.unsubscribe(any()) }

        every { store.get(TOPIC) } returns entry(TOPIC, unsubOnDismiss = true)
        every { store.remove(TOPIC) } returns entry(TOPIC, unsubOnDismiss = true)
        manager.onDismissed(push())
        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `subscribe prunes expired runs and evicts the oldest at the cap`() {
        val expired = entry("old", expiresAt = NOW - 1)
        val oldest = entry("a", subscribedAt = 1)
        val newer = entry("b", subscribedAt = 2)
        every { store.all() } returns listOf(expired, oldest, newer)
        every { store.remove(any()) } answers { entry(firstArg()) }

        manager.onReceived(push(action = "subscribe"))

        verify(exactly = 1) { store.all() }

        verify { subscriber.unsubscribe("old") }
        verify { subscriber.unsubscribe("a") }
        verify(exactly = 0) { subscriber.unsubscribe("b") }
        verify { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `push for a run past dismissal_date is dropped and unsubscribes`() {
        every { store.get(TOPIC) } returns entry(TOPIC, expiresAt = NOW)
        every { store.remove(TOPIC) } returns entry(TOPIC, expiresAt = NOW)

        assertFalse(manager.onReceived(push()))
        verify { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `expire unsubscribes once and ignores an already closed run`() {
        every { store.remove(TOPIC) } returnsMany listOf(entry(TOPIC), null)

        manager.expire(TOPIC)
        manager.expire(TOPIC)

        verify(exactly = 1) { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `subscribe already past dismissal_date is dropped and unsubscribes without subscribing`() {
        every { store.remove(TOPIC) } returns null

        assertFalse(manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${NOW - 1}")))

        verify(exactly = 0) { subscriber.subscribe(any()) }
        verify(exactly = 0) { store.put(any()) }
        verify { store.markClosed(TOPIC, closedAtSeconds = NOW, sentAtSeconds = NOW, pruneBeforeSeconds = any()) }
        verify { subscriber.unsubscribe(TOPIC) }
    }

    @Test
    fun `late subscribe for a topic whose open run has also expired closes it`() {
        every { store.get(TOPIC) } returns entry(TOPIC, expiresAt = NOW - 10)
        every { store.remove(TOPIC) } returns entry(TOPIC, expiresAt = NOW - 10)

        assertFalse(manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${NOW - 1}")))

        verify { subscriber.unsubscribe(TOPIC) }
        verify { store.markClosed(TOPIC, closedAtSeconds = NOW, sentAtSeconds = any(), pruneBeforeSeconds = any()) }
        verify(exactly = 0) { subscriber.subscribe(any()) }
    }

    @Test
    fun `late subscribe leaves a topic whose open run is still live untouched`() {
        every { store.get(TOPIC) } returns entry(TOPIC, expiresAt = NOW + 100)

        assertFalse(manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${NOW - 1}")))

        verify(exactly = 0) { subscriber.unsubscribe(any()) }
        verify(exactly = 0) { store.remove(any()) }
        verify(exactly = 0) { store.markClosed(any(), any(), any(), any()) }
    }

    @Test
    fun `push for a closed topic is dropped and not adopted`() {
        every { store.closedAt(TOPIC) } returns NOW - 60

        assertFalse(manager.onReceived(push()))

        verify(exactly = 0) { store.put(any()) }
    }

    @Test
    fun `closing a run marks the topic closed and a new subscribe clears it`() {
        every { store.remove(TOPIC) } returns entry(TOPIC)
        every { store.all() } returns emptyList()

        manager.expire(TOPIC)
        verify {
            store.markClosed(
                TOPIC,
                closedAtSeconds = NOW,
                sentAtSeconds = any(),
                pruneBeforeSeconds = NOW - LiveUpdateBroadcastManager.CLOSED_MARKER_SECONDS,
            )
        }

        manager.onReceived(push(action = "subscribe", dismissal = "${NOW + 60}"))
        verify { store.clearClosed(TOPIC) }
    }

    @Test
    fun `START delivered after its END does not re-open the topic`() {
        every { store.closedAt(TOPIC) } returns NOW
        every { store.closedSentAt(TOPIC) } returns NOW

        assertFalse(manager.onReceived(push(action = "subscribe", laEvent = "start", timestamp = NOW - 5)))

        verify(exactly = 0) { subscriber.subscribe(any()) }
        verify(exactly = 0) { store.put(any()) }
    }

    @Test
    fun `subscribe newer than the close re-opens the topic`() {
        every { store.closedAt(TOPIC) } returns NOW - 10
        every { store.closedSentAt(TOPIC) } returns NOW - 10
        every { store.all() } returns emptyList()

        assertTrue(manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${NOW + 60}")))

        verify { store.clearClosed(TOPIC) }
        verify { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `unsubscribe records the push timestamp as the close time`() {
        manager.onReceived(push(action = "unsubscribe", laEvent = "end", timestamp = NOW - 3))

        verify { store.markClosed(TOPIC, closedAtSeconds = NOW, sentAtSeconds = NOW - 3, pruneBeforeSeconds = any()) }
    }

    @Test
    fun `a close with no backend time does not block a subscribe from a backend clock behind the device`() {
        every { store.closedAt(TOPIC) } returns NOW
        every { store.closedSentAt(TOPIC) } returns null
        every { store.all() } returns emptyList()

        val opened =
            manager.onReceived(
                push(action = "subscribe", laEvent = "start", dismissal = "${NOW + 60}", timestamp = NOW - 100),
            )

        assertTrue(opened)
        verify { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `unsubscribe older than the open run is ignored`() {
        every { store.get(TOPIC) } returns entry(TOPIC).copy(sentAtSeconds = NOW)

        manager.onReceived(push(action = "unsubscribe", laEvent = "end", timestamp = NOW - 10))

        verify(exactly = 0) { subscriber.unsubscribe(any()) }
        verify(exactly = 0) { store.remove(any()) }
    }

    @Test
    fun `invalid topic name is not subscribed but the Live Update still renders`() {
        val topic = "bad topic!"

        assertTrue(manager.onReceived(push(action = "subscribe", laEvent = "start", topic = topic)))

        verify(exactly = 0) { subscriber.subscribe(any()) }
        verify(exactly = 0) { store.put(any()) }
    }

    @Test
    fun `control push with a message is never rendered`() {
        every { store.all() } returns emptyList()

        assertFalse(manager.onReceived(push(action = "subscribe", liveUpdate = false, message = "50% off today")))

        verify { subscriber.subscribe(TOPIC) }
    }

    @Test
    fun `closeAll closes only this account's runs`() {
        val mine = LiveUpdateTopicEntry("mine", ACTIVITY, "acc", NOW, NOW + 100)
        val unknown = LiveUpdateTopicEntry("unknown", ACTIVITY, null, NOW, NOW + 100)
        val other = LiveUpdateTopicEntry("other", ACTIVITY, "other_acc", NOW, NOW + 100)
        every { store.all() } returns listOf(mine, unknown, other)
        every { store.remove(any()) } answers { entry(firstArg()) }

        val closed = manager.closeAll("user_switch")

        assertEquals(listOf("mine", "unknown"), closed.map { it.topic })
        verify { subscriber.unsubscribe("mine") }
        verify { subscriber.unsubscribe("unknown") }
        verify(exactly = 0) { subscriber.unsubscribe("other") }
    }

    @Test
    fun `swipe unsubscribes by default and wzrk_topic_unsub_on_dismiss=false opts out`() {
        every { store.all() } returns emptyList()
        val saved = mutableListOf<LiveUpdateTopicEntry>()
        every { store.put(capture(saved)) } returns Unit

        manager.onReceived(push(action = "subscribe", laEvent = "start", dismissal = "${NOW + 60}"))
        manager.onReceived(
            push(action = "subscribe", laEvent = "start", dismissal = "${NOW + 60}", unsubOnDismiss = "false"),
        )

        assertTrue(saved[0].unsubscribeOnDismiss)
        assertFalse(saved[1].unsubscribeOnDismiss)
    }

    private companion object {
        const val NOW = 1_793_943_903L
        const val TOPIC = "ct_la_topic"
        const val ACTIVITY = "anonandroid45"
    }
}
