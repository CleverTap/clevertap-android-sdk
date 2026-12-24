package com.clevertap.android.sdk.inapp.pipsdk

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppAction
import com.clevertap.android.sdk.inapp.images.FileResourceProvider
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPCompactView
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPRootContainer
import io.mockk.every
import io.mockk.mockk
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/**
 * The Viewed event (onShow) comes before any click, exactly once, even when the user acts while the PIP is still
 * appearing. Before the fix, a close during the entry animation cancelled it, so the click had no Viewed, ever.
 *
 * The events are recorded in a list (a fake, not a mock) on purpose: the list must match exactly, so a missing, extra
 * or duplicate Viewed fails the test.
 */
@RunWith(RobolectricTestRunner::class)
class PIPViewedBeforeClickTest {

    private val events = mutableListOf<String>()
    private val callbacks =
        object : PIPCallbacks {
            override fun onShow() {
                events += "show"
            }

            override fun onCloseButtonClick() {
                events += "closeButtonClick"
            }

            override fun onAction() {
                events += "action"
            }

            override fun onClose() {
                events += "close"
            }
        }

    // A cached image is ready at once, so the PIP shows without network or threads.
    private val provider =
        mockk<FileResourceProvider>(relaxed = true) {
            every { cachedInAppImageV1(any()) } returns Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        }
    private val manager = PIPManager { provider }

    private fun config(onTap: PIPOnTapAction, animation: PIPAnimationConfig = PIPAnimationConfig()) =
        PIPConfig(
            mediaUrl = "https://example.com/a.png",
            mediaType = PIPMediaType.IMAGE,
            animationConfig = animation,
            action = CTInAppAction.createOpenUrlAction("https://example.com/sale"),
            onTap = onTap,
            callbacks = callbacks,
        )

    private fun screen(): ActivityController<Activity> = Robolectric.buildActivity(Activity::class.java).setup()

    private fun advanceBy(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun compactView(host: ActivityController<Activity>): PIPCompactView? {
        val content = host.get().findViewById<ViewGroup>(android.R.id.content)
        val root = (0 until content.childCount).map { content.getChildAt(it) }.firstOrNull { it is PIPRootContainer }
        return (root as? ViewGroup)?.let { r ->
            (0 until r.childCount).map { r.getChildAt(it) }.firstOrNull { it is PIPCompactView }
        } as? PIPCompactView
    }

    private fun closeButton(cv: PIPCompactView): View {
        val found = ArrayList<View>()
        cv.findViewsWithText(
            found,
            cv.context.getString(R.string.ct_inapp_close_btn),
            View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION,
        )
        return found.first()
    }

    /** A finger tap: DOWN and UP on [view] at its centre, delivered through the compact view like a real touch. */
    private fun fingerTap(cv: PIPCompactView, view: View) {
        val xy = IntArray(2).also { view.getLocationInWindow(it) }
        val cvXy = IntArray(2).also { cv.getLocationInWindow(it) }
        val x = (xy[0] - cvXy[0] + view.width / 2).toFloat()
        val y = (xy[1] - cvXy[1] + view.height / 2).toFloat()
        touch(cv, MotionEvent.ACTION_DOWN, x, y)
        touch(cv, MotionEvent.ACTION_UP, x, y)
    }

    private fun touch(cv: PIPCompactView, action: Int, x: Float, y: Float) {
        val ev = MotionEvent.obtain(0L, 0L, action, x, y, 0)
        cv.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /**
     * Runs [act] 150 ms into the 300 ms entry animation, then lets everything finish. Checks that the animation was
     * really running at that moment, so the test cannot pass by acting too early or too late.
     */
    private fun midEntry(host: ActivityController<Activity>, act: (PIPCompactView) -> Unit) {
        var running = false
        var reached = false
        Handler(Looper.getMainLooper())
            .postDelayed(
                {
                    compactView(host)?.let { cv ->
                        reached = true
                        running = events.isEmpty() // onShow has not fired yet: the entry animation is still running
                        act(cv)
                    }
                },
                MID_ENTRY_MS,
            )
        advanceBy(2_000)
        assertTrue(reached && running, "control: acted while the PIP was still appearing")
    }

    @Test
    fun `X tapped while the PIP fades in - Viewed first, then the click and the dismiss`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        midEntry(a) { closeButton(it).performClick() }
        assertEquals(listOf("show", "closeButtonClick", "close"), events)
    }

    @Test
    fun `X tapped with a finger while the PIP fades in - Viewed first, exactly once`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        midEntry(a) { cv -> fingerTap(cv, closeButton(cv)) }
        assertEquals(listOf("show", "closeButtonClick", "close"), events)
    }

    @Test
    fun `Redirect - the media tapped while the PIP fades in - Viewed first, then the action and the dismiss`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.REDIRECT))
        midEntry(a) { it.performClick() }
        assertEquals(listOf("show", "action", "close"), events)
    }

    @Test
    fun `Show controls - a tap while the PIP fades in reports Viewed once, not again when the fade ends`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        midEntry(a) { cv -> fingerTap(cv, cv.mediaView) }
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
    }

    @Test
    fun `a drag while the PIP slides in reports Viewed (the snap cancels the slide-in, whose end never runs)`() {
        val a = screen()
        manager.show(
            a.get(),
            config(PIPOnTapAction.CONTROLS, PIPAnimationConfig(type = PIPAnimation.MOVE_IN, durationMs = 300)),
        )
        midEntry(a) { cv ->
            val x = cv.width / 2f
            val y = cv.height / 2f
            touch(cv, MotionEvent.ACTION_DOWN, x, y)
            touch(cv, MotionEvent.ACTION_MOVE, x - 150f, y)
            touch(cv, MotionEvent.ACTION_MOVE, x - 300f, y)
            touch(cv, MotionEvent.ACTION_UP, x - 300f, y)
        }
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
    }

    @Test
    fun `control - X tapped after the entry animation, as before`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        advanceBy(1_000)
        compactView(a)?.let { closeButton(it).performClick() }
        advanceBy(1_000)
        assertEquals(listOf("show", "closeButtonClick", "close"), events)
    }

    @Test
    fun `control - Redirect media tapped after the entry animation, as before`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.REDIRECT))
        advanceBy(1_000)
        compactView(a)?.performClick()
        advanceBy(1_000)
        assertEquals(listOf("show", "action", "close"), events)
    }

    @Test
    fun `control - no touch while appearing, Viewed comes when the entry animation ends, as before`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        midEntry(a) {} // checks no Viewed yet half-way through the fade, then lets it finish
        assertEquals(listOf("show"), events)
    }

    @Test
    fun `control - rotation while the PIP fades in still reports Viewed once`() {
        val a = screen()
        manager.show(a.get(), config(PIPOnTapAction.CONTROLS))
        midEntry(a) { a.recreate() }
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
    }

    private companion object {
        const val MID_ENTRY_MS = 150L
    }
}
