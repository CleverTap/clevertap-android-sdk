package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.annotation.RestrictTo

/**
 * Transparent overlay that hosts control buttons and handles auto-hide after [AUTO_HIDE_DELAY_MS] (longer for users
 * whose accessibility settings ask for more time, see [autoHideDelayMs]).
 *
 * Parent views add buttons directly to this container. Call [showControls] to reveal (with optional auto-hide),
 * [hideControls] to immediately hide, and [detach] on cleanup to cancel pending callbacks.
 *
 * @param alwaysVisible true when the controls must stay on screen for the PIP's whole life (On tap = redirect or
 *   expand): the overlay starts visible and every hide request ([hideControls], [resetAutoHideTimer], auto-hide) is
 *   ignored. Fixed at creation because the mode never changes during a PIP session. False: starts hidden.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPControlsOverlay(context: Context, private val alwaysVisible: Boolean = false) : FrameLayout(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hideControls() }
    private var controlsVisible = alwaysVisible
    private val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager

    init {
        alpha =
            if (alwaysVisible) {
                1f
            } else {
                0f
            }
    }

    /** Block all touch events to children when controls are hidden (alpha=0 doesn't disable clicks). */
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        return !controlsVisible
    }

    fun showControls(autoHide: Boolean = true) {
        if (alwaysVisible) {
            return
        }
        mainHandler.removeCallbacks(hideRunnable)
        animate().cancel()
        controlsVisible = true
        animate().alpha(1f).setDuration(CONTROLS_FADE_DURATION_MS).start()
        if (autoHide) {
            mainHandler.postDelayed(hideRunnable, autoHideDelayMs())
        }
    }

    fun hideControls() {
        if (alwaysVisible) {
            return
        }
        mainHandler.removeCallbacks(hideRunnable)
        animate().cancel()
        animate().alpha(0f).setDuration(CONTROLS_FADE_DURATION_MS).withEndAction { controlsVisible = false }.start()
    }

    fun resetAutoHideTimer() {
        if (alwaysVisible) {
            return
        }
        mainHandler.removeCallbacks(hideRunnable)
        mainHandler.postDelayed(hideRunnable, autoHideDelayMs())
    }

    fun detach() = mainHandler.removeCallbacks(hideRunnable)

    /**
     * How long the controls stay before hiding. Android 10+ (API 29) lets users ask for more time to act ("Time to take
     * action", also raised by TalkBack, e.g. 10 s), and [AccessibilityManager.getRecommendedTimeoutMillis] returns the
     * larger of our 3 s and that setting. So it is never shorter than 3 s, and for users without the setting it stays
     * exactly 3 s. Read on every show, so a settings change applies at the next show. Older Android: always 3 s.
     */
    private fun autoHideDelayMs(): Long {
        val manager = accessibilityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && manager != null) {
            manager
                .getRecommendedTimeoutMillis(
                    AUTO_HIDE_DELAY_MS.toInt(),
                    AccessibilityManager.FLAG_CONTENT_ICONS or AccessibilityManager.FLAG_CONTENT_CONTROLS,
                )
                .toLong()
        } else {
            AUTO_HIDE_DELAY_MS
        }
    }

    companion object {
        private const val AUTO_HIDE_DELAY_MS = 3_000L
        private const val CONTROLS_FADE_DURATION_MS = 200L
    }
}
