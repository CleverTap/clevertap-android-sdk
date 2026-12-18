package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import androidx.annotation.RestrictTo
import androidx.core.graphics.Insets
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition

/**
 * Handles drag-to-reposition and tap detection for
 * [com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPCompactView].
 *
 * Usage: call [onInterceptDown] from [View.onInterceptTouchEvent] ACTION_DOWN, [shouldIntercept] for ACTION_MOVE, and
 * [onTouchEvent] from [View.onTouchEvent].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPDragHandler(
    private val view: View,
    private val dragEnabled: Boolean = true,
    private val getHorizontalEdgeMarginPercent: () -> Int,
    private val getVerticalEdgeMarginPercent: () -> Int,
    private val getSafeInsets: () -> Insets = { Insets.NONE },
    private val getBottomOffsetPx: () -> Int = { 0 },
    private val onSnapComplete: (PIPPosition) -> Unit,
    private val onTap: () -> Unit,
) {
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var viewStartX = 0f
    private var viewStartY = 0f
    private var isDragging = false

    /**
     * Tap-or-swipe rule for the current gesture, whether or not dragging is enabled. A gesture that moved past the slop
     * is a swipe, never a tap: with drag off, a scroll that starts on the PIP must not fire [onTap] (which may open a
     * link).
     */
    private val slop = PIPTouchSlopTracker(ViewConfiguration.get(view.context).scaledTouchSlop.toFloat())

    /** Call from onInterceptTouchEvent ACTION_DOWN to record starting coords. */
    fun onInterceptDown(event: MotionEvent) {
        touchStartX = event.rawX
        touchStartY = event.rawY
        viewStartX = view.x
        viewStartY = view.y
        isDragging = false
        slop.down(event.rawX, event.rawY)
    }

    /** Returns true once drag threshold is exceeded — triggers intercept. */
    fun shouldIntercept(event: MotionEvent): Boolean {
        trackMovement(event)
        return isDragging
    }

    /** Call from onTouchEvent to handle move/up after interception. */
    fun onTouchEvent(event: MotionEvent): Boolean {
        return when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                trackMovement(event)
                if (isDragging) {
                    val dx = event.rawX - touchStartX
                    val dy = event.rawY - touchStartY
                    view.x = viewStartX + dx
                    view.y = viewStartY + dy
                }
                isDragging
            }
            MotionEvent.ACTION_UP -> {
                // The UP can be the first event past the slop (fast swipe with no MOVE in between).
                trackMovement(event)
                if (isDragging) {
                    snapToNearest()
                } else if (!slop.movedPastSlop) {
                    onTap()
                }
                resetGesture()
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                // The system took the gesture away (for example the back gesture): never a tap.
                if (isDragging) {
                    snapToNearest()
                }
                resetGesture()
                true
            }
            else -> false
        }
    }

    private fun trackMovement(event: MotionEvent) {
        slop.track(event.rawX, event.rawY)
        if (dragEnabled && slop.movedPastSlop) {
            isDragging = true
        }
    }

    private fun resetGesture() {
        isDragging = false
        slop.reset()
    }

    private fun snapToNearest() {
        val parent = view.parent as? ViewGroup ?: return
        val hMarginPx = getHorizontalEdgeMarginPercent().percentOf(parent.width)
        val vMarginPx = getVerticalEdgeMarginPercent().percentOf(parent.height)
        val anchors =
            PIPPositionResolver.resolveAnchors(
                containerWidth = parent.width,
                containerHeight = parent.height,
                pipWidth = view.width,
                pipHeight = view.height,
                horizontalMarginPx = hMarginPx,
                verticalMarginPx = vMarginPx,
                safeInsets = getSafeInsets(),
                bottomOffsetPx = getBottomOffsetPx(),
            )
        val centerX = view.x + view.width / 2f
        val centerY = view.y + view.height / 2f
        val target =
            PIPPositionResolver.nearestPosition(
                pipCenterX = centerX,
                pipCenterY = centerY,
                anchors = anchors,
                pipWidth = view.width,
                pipHeight = view.height,
            )
        val anchor = anchors[target] ?: return
        PIPAnimator.animateSnap(view, anchor.x, anchor.y) { onSnapComplete(target) }
    }
}
