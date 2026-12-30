package com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Rule 2's "does the other screen cover the PIP's screen?" ([coversHost]), with the window rectangles measured on the
 * emulators (Pixel Tablet 2560x1600, phone split screen). Also checks that the task id, which needs a call to the
 * system process, is asked for only when the areas cannot decide.
 */
class PIPScreenAreaTest {

    private var taskAsked = 0

    private fun sameTask(result: Boolean): () -> Boolean = {
        taskAsked++
        result
    }

    private fun area(left: Int, top: Int, right: Int, bottom: Int, display: Int = 0) =
        PIPScreenArea(left, top, right, bottom, display)

    private val fullTablet = area(0, 0, 2560, 1600)

    @Test
    fun `new screen over the host in the same window - covers, no task id needed`() {
        assertTrue(coversHost(other = fullTablet, host = fullTablet, sameTask = sameTask(true)))
        assertEquals(0, taskAsked)
    }

    @Test
    fun `new screen in a NEW task over the host - covers (was the known limit of the task rule)`() {
        assertTrue(coversHost(other = fullTablet, host = fullTablet, sameTask = sameTask(false)))
        assertEquals(0, taskAsked)
    }

    @Test
    fun `split screen - the other half does not cover the host, no task id needed`() {
        val top = area(0, 0, 1080, 1200)
        val bottom = area(0, 1224, 1080, 2424)
        assertFalse(coversHost(other = top, host = bottom, sameTask = sameTask(true)))
        assertEquals(0, taskAsked)
    }

    @Test
    fun `Activity Embedding - side pane only touches the host's pane at an edge, does not cover (Android 13 review case)`() {
        val list = area(0, 0, 1280, 1600)
        val detail = area(1280, 0, 2560, 1600)
        assertFalse(coversHost(other = detail, host = list, sameTask = sameTask(true)))
        assertEquals(0, taskAsked)
    }

    @Test
    fun `letterboxed screen over the host in the same task - covers`() {
        val letterbox = area(560, 0, 2000, 1600) // a smaller box with bars on the sides
        assertTrue(coversHost(other = letterbox, host = fullTablet, sameTask = sameTask(true)))
        assertEquals(1, taskAsked, "the areas overlap without containing, so the task decides")
    }

    @Test
    fun `overlapping window of another task (freeform) - does not cover`() {
        val freeform = area(200, 200, 1400, 1000)
        assertFalse(coversHost(other = freeform, host = fullTablet, sameTask = sameTask(false)))
    }

    @Test
    fun `another display - never covers`() {
        assertFalse(
            coversHost(other = area(0, 0, 2560, 1600, display = 2), host = fullTablet, sameTask = sameTask(true)),
        )
        assertEquals(0, taskAsked)
    }

    @Test
    fun `window not laid out yet - falls back to the task rule`() {
        assertTrue(coversHost(other = null, host = fullTablet, sameTask = sameTask(true)))
        assertFalse(coversHost(other = fullTablet, host = null, sameTask = sameTask(false)))
        assertEquals(2, taskAsked)
    }

    @Test
    fun `touching edges are not an overlap, shared pixels are`() {
        val left = area(0, 0, 100, 100)
        assertFalse(left.overlaps(area(100, 0, 200, 100)))
        assertTrue(left.overlaps(area(99, 0, 200, 100)))
        assertTrue(left.contains(left))
        assertFalse(left.contains(area(0, 0, 101, 100)))
    }
}
