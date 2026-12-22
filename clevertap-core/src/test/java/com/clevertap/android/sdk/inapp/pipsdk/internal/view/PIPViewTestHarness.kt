package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.app.Activity
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.StringRes
import java.time.Duration
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * Shared Robolectric setup for PIP view tests: a visible Activity, real touch dispatch, and fixes for two Robolectric
 * traps that otherwise fake results (the window is marked GONE, and the screen is only 320 px wide).
 */
internal class PIPViewTestHarness {

    val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().visible().get()

    fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** Runs everything due in the next [ms] milliseconds: delayed posts (auto-hide) and view animations. */
    fun advanceBy(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Adds [view] to the Activity content. Keep [width] within the 320 px Robolectric screen. */
    fun attach(view: View, width: Int, height: Int) {
        activity.findViewById<FrameLayout>(android.R.id.content).addView(view, FrameLayout.LayoutParams(width, height))
        idle()
        forceWindowVisible(view)
    }

    /** The first view under [root] whose content description is the string [description]. */
    fun find(root: View, @StringRes description: Int): View? {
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

    /** A real DOWN/UP pair through [root]'s dispatch, at the centre of [target]. */
    fun tap(root: ViewGroup, target: View) {
        val (x, y) = centreIn(root, target)
        tapAt(root, x, y)
    }

    /** A real DOWN/UP pair through [root]'s dispatch, at ([x], [y]) in [root]'s coordinates. */
    fun tapAt(root: ViewGroup, x: Float, y: Float) {
        dispatch(root, MotionEvent.ACTION_DOWN, x, y)
        dispatch(root, MotionEvent.ACTION_UP, x, y)
        idle()
    }

    /** A horizontal swipe through [root]'s dispatch, far past the touch slop. */
    fun swipe(root: ViewGroup, fromX: Float, toX: Float, y: Float) {
        dispatch(root, MotionEvent.ACTION_DOWN, fromX, y)
        dispatch(root, MotionEvent.ACTION_MOVE, (fromX + toX) / 2, y)
        dispatch(root, MotionEvent.ACTION_MOVE, toX, y)
        dispatch(root, MotionEvent.ACTION_UP, toX, y)
        idle()
    }

    /** A swipe that Android takes away before the finger lifts (a system gesture, an incoming call): ends in CANCEL. */
    fun swipeCancelled(root: ViewGroup, fromX: Float, toX: Float, y: Float) {
        dispatch(root, MotionEvent.ACTION_DOWN, fromX, y)
        dispatch(root, MotionEvent.ACTION_MOVE, (fromX + toX) / 2, y)
        dispatch(root, MotionEvent.ACTION_MOVE, toX, y)
        dispatch(root, MotionEvent.ACTION_CANCEL, toX, y)
        idle()
    }

    fun visibleToTalkBack(view: View): Boolean = view.createAccessibilityNodeInfo().isVisibleToUser

    private fun centreIn(root: View, target: View): Pair<Float, Float> {
        val location = IntArray(2).also { target.getLocationInWindow(it) }
        val rootLocation = IntArray(2).also { root.getLocationInWindow(it) }
        val x = location[0] - rootLocation[0] + target.width / 2f
        val y = location[1] - rootLocation[1] + target.height / 2f
        return x to y
    }

    private fun dispatch(root: ViewGroup, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
        root.dispatchTouchEvent(event)
        event.recycle()
    }

    /** Robolectric leaves the window marked GONE; a real foreground window is VISIBLE (needed by isVisibleToUser). */
    private fun forceWindowVisible(v: View) {
        val attachInfo = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(v)
        attachInfo.javaClass
            .getDeclaredField("mWindowVisibility")
            .apply { isAccessible = true }
            .setInt(attachInfo, View.VISIBLE)
    }
}
