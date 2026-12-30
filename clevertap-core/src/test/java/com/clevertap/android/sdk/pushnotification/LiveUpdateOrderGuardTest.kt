package com.clevertap.android.sdk.pushnotification

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.utils.Clock
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LiveUpdateOrderGuardTest : BaseTestCase() {

    private var now = 1_000_000L
    private lateinit var guard: LiveUpdateOrderGuard
    private lateinit var prefs: SharedPreferences

    @Before
    override fun setUp() {
        super.setUp()
        prefs = appCtx.getSharedPreferences("order_guard_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val clock = mockk<Clock> { every { currentTimeSeconds() } answers { now } }
        guard = LiveUpdateOrderGuard(prefs = prefs, clock = clock)
    }

    private fun push(
        event: String = "update",
        seq: Long? = null,
        timestamp: Long? = null,
        activityId: String? = "match_arg_fra",
    ) =
        Bundle().apply {
            activityId?.let { putString(Constants.WZRK_LIVE_UPDATE_ID, it) }
            putString(Constants.WZRK_LIVE_UPDATE_EVENT, event)
            seq?.let { putString(Constants.WZRK_LIVE_UPDATE_SEQ, "$it") }
            timestamp?.let { putString(Constants.LIVE_UPDATE_TIMESTAMP, "$it") }
        }

    @Test
    fun `older update after a newer one is dropped`() {
        assertTrue(guard.accept(push(seq = 3)))
        assertFalse(guard.accept(push(seq = 2)))
        assertTrue(guard.accept(push(seq = 4)))
    }

    @Test
    fun `equal order is accepted`() {
        assertTrue(guard.accept(push(seq = 3)))
        assertTrue(guard.accept(push(seq = 3)))
    }

    @Test
    fun `timestamp is the fallback when seq is absent`() {
        assertTrue(guard.accept(push(timestamp = 200)))
        assertFalse(guard.accept(push(timestamp = 100)))
    }

    @Test
    fun `end is never dropped and blocks every later update`() {
        assertTrue(guard.accept(push(seq = 5)))
        assertTrue(guard.accept(push(event = "end", seq = 4)))
        assertFalse(guard.accept(push(seq = 9)))
    }

    @Test
    fun `no order value or no activity id means no guard`() {
        assertTrue(guard.accept(push(seq = 5)))
        assertTrue(guard.accept(push()))
        assertTrue(guard.accept(push(seq = 1, activityId = null)))
    }

    @Test
    fun `activities are tracked independently`() {
        assertTrue(guard.accept(push(seq = 5)))
        assertTrue(guard.accept(push(seq = 1, activityId = "match_bra_ger")))
    }

    @Test
    fun `an entry older than retention is ignored on read`() {
        assertTrue(guard.accept(push(event = "end", seq = 5)))
        now += LiveUpdateOrderGuard.RETENTION_SECONDS + 1
        // No other activity is written in between: the stale ended entry must not block a restarted run.
        assertTrue(guard.accept(push(event = "start", seq = 0)))
        assertTrue(guard.accept(push(seq = 1)))
    }

    @Test
    fun `seq and timestamp are compared only like with like`() {
        // START with only a timestamp, then updates with a small seq: the seq must not lose to the epoch timestamp.
        assertTrue(guard.accept(push(event = "start", timestamp = now)))
        assertTrue(guard.accept(push(seq = 1, timestamp = now + 2)))
        assertTrue(guard.accept(push(seq = 3, timestamp = now + 6)))
        assertFalse(guard.accept(push(seq = 2, timestamp = now + 4)))
        // A timestamp-only push after seq updates is ordered by timestamp.
        assertFalse(guard.accept(push(timestamp = now + 1)))
        assertTrue(guard.accept(push(timestamp = now + 8)))
        assertTrue(guard.accept(push(seq = 4)))
    }

    @Test
    fun `entries older than retention are pruned`() {
        assertTrue(guard.accept(push(seq = 5)))
        now += LiveUpdateOrderGuard.RETENTION_SECONDS + 1
        // Writing another activity prunes the stale one, so an old seq is accepted again.
        assertTrue(guard.accept(push(seq = 1, activityId = "other")))
        assertTrue(guard.accept(push(seq = 1)))
    }

    @Test
    fun `stale entries are pruned at most once per interval`() {
        val start = now
        guard.accept(push(seq = 1, activityId = "a"))
        now = start + LiveUpdateOrderGuard.RETENTION_SECONDS - 1_800
        guard.accept(push(seq = 1, activityId = "b"))

        // "a" is now stale, but the last prune was only 30 minutes ago.
        now = start + LiveUpdateOrderGuard.RETENTION_SECONDS + 60
        guard.accept(push(seq = 1, activityId = "c"))
        assertTrue(prefs.contains("a"))

        now = start + LiveUpdateOrderGuard.RETENTION_SECONDS - 1_800 + LiveUpdateOrderGuard.PRUNE_INTERVAL_SECONDS
        guard.accept(push(seq = 1, activityId = "d"))
        assertFalse(prefs.contains("a"))
        assertTrue(prefs.contains("b"))
    }
}
