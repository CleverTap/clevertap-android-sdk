package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.app.Activity
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The close (X) button must be visible and tappable while the other controls are hidden, in both the compact and the
 * expanded view. Before this change it lived inside the controls overlay (alpha 0 at launch), so it was invisible,
 * blocked by the overlay, and skipped by TalkBack. Each test pairs the close button with a control: a button that is
 * still inside the hidden overlay must stay hidden and blocked, proving the test setup is sound.
 */
@RunWith(RobolectricTestRunner::class)
class PIPCloseButtonTest {

    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().visible().get()
    private var closes = 0
    private var expands = 0

    private fun config(showClose: Boolean = true) =
        PIPConfig(
            mediaUrl = "https://example.com/a.png",
            mediaType = PIPMediaType.IMAGE,
            action = CTInAppAction.createOpenUrlAction("https://example.com/sale"),
            showCloseButton = showClose,
        )

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** Robolectric leaves the window marked GONE; a real foreground window is VISIBLE (needed by isVisibleToUser). */
    private fun forceWindowVisible(v: View) {
        val attachInfo = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(v)
        attachInfo.javaClass
            .getDeclaredField("mWindowVisibility")
            .apply { isAccessible = true }
            .setInt(attachInfo, View.VISIBLE)
    }

    private fun attach(view: View, width: Int, height: Int) {
        // The Robolectric screen is 320 px wide, so keep the view on screen.
        activity.findViewById<FrameLayout>(android.R.id.content).addView(view, FrameLayout.LayoutParams(width, height))
        idle()
        forceWindowVisible(view)
    }

    private fun compact(showClose: Boolean = true): PIPCompactView {
        val session = PIPSession(config(showClose), PIPPosition.BOTTOM_RIGHT, activity)
        return PIPCompactView(
                context = activity,
                mediaView = PIPMediaView(activity),
                session = session,
                onExpand = { expands++ },
                onClose = { closes++ },
                onAction = {},
                onSnap = {},
            )
            .also { attach(it, 200, 112) }
    }

    private fun expanded(showClose: Boolean = true): PIPExpandedView =
        PIPExpandedView(
                context = activity,
                showCloseButton = showClose,
                hasAction = true,
                onCollapse = {},
                onClose = { closes++ },
                onAction = {},
            )
            .also { attach(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    private fun find(root: View, description: Int): View? {
        val text = activity.getString(description)
        if (root.contentDescription?.toString() == text) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val match = find(root.getChildAt(i), description)
                if (match != null) return match
            }
        }
        return null
    }

    /** Sends a real DOWN/UP pair through [root]'s dispatch, at the centre of [target]. */
    private fun tap(root: ViewGroup, target: View) {
        val location = IntArray(2).also { target.getLocationInWindow(it) }
        val rootLocation = IntArray(2).also { root.getLocationInWindow(it) }
        val x = (location[0] - rootLocation[0] + target.width / 2).toFloat()
        val y = (location[1] - rootLocation[1] + target.height / 2).toFloat()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
            root.dispatchTouchEvent(event)
            event.recycle()
        }
        idle()
    }

    private fun View.visibleToTalkBack() = createAccessibilityNodeInfo().isVisibleToUser

    // ─── Compact view ─────────────────────────────────────────────────────────────

    @Test
    fun `compact close is visible to users and TalkBack while controls are hidden`() {
        val cv = compact()
        val close = assertNotNull(find(cv, R.string.ct_inapp_close_btn))
        val expand = assertNotNull(find(cv, R.string.ct_pip_expand_button_content_description))

        assertEquals(0f, cv.controlsOverlay.alpha, "launch state: controls hidden")
        assertTrue(close.isShown)
        assertTrue(close.visibleToTalkBack(), "close must be reachable by TalkBack")
        // Control: a button still inside the hidden overlay stays invisible to TalkBack.
        assertFalse(expand.visibleToTalkBack())
    }

    @Test
    fun `compact close tap closes while controls are hidden`() {
        // A fresh PiP for each tap: any earlier tap would reveal the controls and hide the difference.
        val cv = compact()
        assertEquals(0f, cv.controlsOverlay.alpha, "launch state: controls hidden")
        tap(cv, assertNotNull(find(cv, R.string.ct_inapp_close_btn)))
        assertEquals(1, closes)
    }

    @Test
    fun `control - a button inside the hidden overlay is still blocked`() {
        val cv = compact()
        tap(cv, assertNotNull(find(cv, R.string.ct_pip_expand_button_content_description)))
        assertEquals(0, expands)
    }

    @Test
    fun `compact close is drawn above the controls overlay`() {
        val cv = compact()
        val close = assertNotNull(find(cv, R.string.ct_inapp_close_btn))
        assertTrue(close.parent === cv)
        assertTrue(cv.indexOfChild(close) > cv.indexOfChild(cv.controlsOverlay))
    }

    @Test
    fun `compact close stays hidden when the campaign turns it off`() {
        val cv = compact(showClose = false)
        assertEquals(View.GONE, assertNotNull(find(cv, R.string.ct_inapp_close_btn)).visibility)
    }

    // ─── Expanded view ────────────────────────────────────────────────────────────

    @Test
    fun `expanded close is visible to TalkBack and closes while controls are hidden`() {
        val ev = expanded()
        val close = assertNotNull(find(ev, R.string.ct_inapp_close_btn))
        val collapse = assertNotNull(find(ev, R.string.ct_pip_collapse_button_content_description))

        assertTrue(close.visibleToTalkBack())
        // Control: the collapse button is still inside the hidden overlay.
        assertFalse(collapse.visibleToTalkBack())

        tap(ev, close)
        assertEquals(1, closes)
    }

    @Test
    fun `expanded close stays hidden when the campaign turns it off`() {
        val ev = expanded(showClose = false)
        assertEquals(View.GONE, assertNotNull(find(ev, R.string.ct_inapp_close_btn)).visibility)
    }
}
