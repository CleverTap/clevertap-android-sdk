package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** Plain JVM test of the shared tap-or-swipe rule (slop 24 px, about 8 dp at 3x density). */
class PIPTouchSlopTrackerTest {

    private val slop = PIPTouchSlopTracker(touchSlopPx = 24f).apply { down(100f, 100f) }

    @Test
    fun `a gesture that stays inside the slop is still a tap`() {
        slop.track(110f, 90f)
        slop.track(124f, 124f) // exactly on the slop is not past it
        assertFalse(slop.movedPastSlop)
    }

    @Test
    fun `moving past the slop on either axis makes it a swipe`() {
        slop.track(125f, 100f)
        assertTrue(slop.movedPastSlop)

        slop.down(100f, 100f)
        slop.track(100f, 75f)
        assertTrue(slop.movedPastSlop)
    }

    @Test
    fun `once a swipe, always a swipe for that gesture`() {
        slop.track(200f, 100f)
        slop.track(100f, 100f) // back to the start
        assertTrue(slop.movedPastSlop)
    }

    @Test
    fun `a new gesture or reset starts clean`() {
        slop.track(200f, 100f)
        slop.down(500f, 500f)
        assertFalse(slop.movedPastSlop)

        slop.track(600f, 500f)
        slop.reset()
        assertFalse(slop.movedPastSlop)
    }

    @Test
    fun `the rule checks each axis on its own, not the diagonal distance`() {
        // Documents today's behaviour: a 20 x 20 px diagonal (about 28 px) is still a tap. Tracked in SDK-6503.
        slop.track(120f, 120f)
        assertFalse(slop.movedPastSlop)
    }
}
