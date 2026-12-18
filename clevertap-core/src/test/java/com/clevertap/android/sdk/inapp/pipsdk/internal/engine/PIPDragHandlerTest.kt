package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PIPDragHandlerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val view = View(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val events = mutableListOf<MotionEvent>()
    private var taps = 0

    @After fun recycleEvents() = events.forEach { it.recycle() }

    private fun handler(dragEnabled: Boolean) =
        PIPDragHandler(
            view = view,
            dragEnabled = dragEnabled,
            getHorizontalEdgeMarginPercent = { 3 },
            getVerticalEdgeMarginPercent = { 3 },
            onSnapComplete = {},
            onTap = { taps++ },
        )

    private fun event(action: Int, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(0L, 0L, action, x, y, 0).also { events.add(it) }

    /** Feeds a gesture the way PIPCompactView does: DOWN to onInterceptDown, the rest to onTouchEvent. */
    private fun PIPDragHandler.gesture(vararg steps: Triple<Int, Float, Float>) {
        val down = steps.first()
        onInterceptDown(event(down.first, down.second, down.third))
        onTouchEvent(event(down.first, down.second, down.third))
        steps.drop(1).forEach { (action, x, y) -> onTouchEvent(event(action, x, y)) }
    }

    private fun down(x: Float, y: Float) = Triple(MotionEvent.ACTION_DOWN, x, y)

    private fun move(x: Float, y: Float) = Triple(MotionEvent.ACTION_MOVE, x, y)

    private fun up(x: Float, y: Float) = Triple(MotionEvent.ACTION_UP, x, y)

    private fun cancel(x: Float, y: Float) = Triple(MotionEvent.ACTION_CANCEL, x, y)

    // ─── Taps ─────────────────────────────────────────────────────────────────────

    @Test
    fun `finger lifted in place is a tap, drag on or off`() {
        handler(dragEnabled = false).gesture(down(100f, 100f), up(100f, 100f))
        handler(dragEnabled = true).gesture(down(100f, 100f), up(100f, 100f))
        assertEquals(2, taps)
    }

    @Test
    fun `small wobble inside the touch slop is still a tap`() {
        val wobble = touchSlop / 2
        handler(dragEnabled = false).gesture(down(100f, 100f), move(100f + wobble, 100f), up(100f + wobble, 100f))
        assertEquals(1, taps)
    }

    // ─── Swipes with drag off (the bug) ───────────────────────────────────────────

    @Test
    fun `swipe with drag off is not a tap and does not move the view`() {
        handler(dragEnabled = false).gesture(down(100f, 1500f), move(100f, 1350f), move(100f, 1200f), up(100f, 1200f))
        assertEquals(0, taps)
        assertEquals(0f, view.y)
    }

    @Test
    fun `fast swipe with no move events is not a tap`() {
        handler(dragEnabled = false).gesture(down(100f, 1500f), up(100f, 1200f))
        assertEquals(0, taps)
    }

    @Test
    fun `swipe with drag off never asks to intercept`() {
        val h = handler(dragEnabled = false)
        h.onInterceptDown(event(MotionEvent.ACTION_DOWN, 100f, 100f))
        assertFalse(h.shouldIntercept(event(MotionEvent.ACTION_MOVE, 100f, 400f)))
    }

    // ─── Cancel (system took the gesture, e.g. back gesture) ──────────────────────

    @Test
    fun `cancel without movement is not a tap, drag on or off`() {
        handler(dragEnabled = false).gesture(down(100f, 100f), cancel(100f, 100f))
        handler(dragEnabled = true).gesture(down(100f, 100f), cancel(100f, 100f))
        assertEquals(0, taps)
    }

    @Test
    fun `cancel after a swipe with drag off is not a tap`() {
        handler(dragEnabled = false).gesture(down(1000f, 100f), move(900f, 100f), cancel(800f, 100f))
        assertEquals(0, taps)
    }

    // ─── Drag on ──────────────────────────────────────────────────────────────────

    @Test
    fun `drag with drag on moves the view and is not a tap`() {
        val h = handler(dragEnabled = true)
        h.onInterceptDown(event(MotionEvent.ACTION_DOWN, 100f, 100f))
        assertTrue(h.shouldIntercept(event(MotionEvent.ACTION_MOVE, 100f, 400f)))
        h.onTouchEvent(event(MotionEvent.ACTION_MOVE, 100f, 400f))
        assertNotEquals(0f, view.y)
        h.onTouchEvent(event(MotionEvent.ACTION_UP, 100f, 400f))
        assertEquals(0, taps)
    }

    @Test
    fun `a new gesture after a swipe can be a tap again`() {
        val h = handler(dragEnabled = false)
        h.gesture(down(100f, 100f), move(100f, 400f), up(100f, 400f))
        h.gesture(down(100f, 100f), up(100f, 100f))
        assertEquals(1, taps)
    }
}
