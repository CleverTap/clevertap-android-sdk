package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import androidx.annotation.RestrictTo
import kotlin.math.abs

/**
 * Tells a tap from a swipe for one gesture at a time. Once the finger moves more than [touchSlopPx] from where it went
 * down (on either axis), the gesture is a swipe for the rest of its life and must never count as a tap.
 *
 * Shared by the drag handler and the expanded view so both use the same rule. Plain Kotlin with no Android types, so it
 * is unit-testable without a device or Robolectric.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPTouchSlopTracker(private val touchSlopPx: Float) {

    private var downX = 0f
    private var downY = 0f

    /** True once this gesture has moved past the touch slop. Stays true until [down] or [reset]. */
    var movedPastSlop = false
        private set

    /** Starts a new gesture at ([x], [y]). */
    fun down(x: Float, y: Float) {
        downX = x
        downY = y
        movedPastSlop = false
    }

    /** Records a finger position of the current gesture. */
    fun track(x: Float, y: Float) {
        if (!movedPastSlop) {
            movedPastSlop = abs(x - downX) > touchSlopPx || abs(y - downY) > touchSlopPx
        }
    }

    /** Forgets the current gesture. */
    fun reset() {
        movedPastSlop = false
    }
}
