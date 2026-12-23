package com.clevertap.android.sdk.inapp.pipsdk.internal.session

import android.app.Activity
import androidx.annotation.RestrictTo
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.clevertap.android.sdk.inapp.pipsdk.PIPConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition
import com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle.PIPPageSwitchDetector
import com.clevertap.android.sdk.inapp.pipsdk.internal.renderer.PIPVideoPlayerWrapper
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPRootContainer
import java.lang.ref.WeakReference

/**
 * Holds ALL mutable runtime state for one PIP session. Lives in [com.clevertap.android.sdk.inapp.pipsdk.PIPManager]
 * singleton. [activityRef] is a WeakReference to avoid leaking the Activity.
 *
 * Not a data class: mutable fields make copy()/equals()/hashCode() unsafe (shared videoPlayerWrapper reference,
 * identity-based equality needed).
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPSession(
    val config: PIPConfig,
    initialPosition: PIPPosition,
    activity: Activity,
) {
    var currentPosition: PIPPosition = initialPosition
        internal set

    var videoPlayerWrapper: PIPVideoPlayerWrapper? = null
        internal set

    var playbackPositionMs: Long = 0L
        internal set

    var isMuted: Boolean = true
        internal set

    var isPlaying: Boolean = true
        internal set

    var activityRef: WeakReference<Activity> = WeakReference(activity)
        internal set

    var isExpanded: Boolean = false
        internal set

    var pipRootContainer: PIPRootContainer? = null
        internal set

    var lifecycleOwner: LifecycleOwner? = null
        internal set

    var lifecycleObserver: LifecycleEventObserver? = null
        internal set

    /**
     * True if video was auto-paused when the Activity stopped (background). Used to auto-resume only when WE paused it,
     * not when the user paused manually.
     */
    var pausedByBackground: Boolean = false
        internal set

    /**
     * True once onShow (the Viewed event) has fired: when the entry animation ends, or earlier if the user touches or
     * clicks the PIP while it is still appearing (see `PIPRootContainer.reportShown`). Stays true across rotation. A
     * page switch before this closes the PIP silently: no click without a Viewed.
     */
    var isShown: Boolean = false
        internal set

    /** Marks this PIP as seen. True only the first time, so the Viewed event is reported exactly once. */
    fun markShown(): Boolean {
        if (isShown) {
            return false
        }
        isShown = true
        return true
    }

    /**
     * True from the moment PIPManager dismisses this session. An instant close (page switch, Activity finishing, a new
     * PIP replacing this one) removes the views but does not stop a running entry animation, so the animation's end
     * checks this before reporting onShow: a PIP that closed while still appearing must never send a Viewed.
     */
    var isDismissed: Boolean = false
        internal set

    /** Watches for the user leaving the PIP's screen. Null when the campaign did not ask for it (the default). */
    val pageSwitchDetector: PIPPageSwitchDetector? =
        if (config.closeOnPageSwitch) {
            PIPPageSwitchDetector()
        } else {
            null
        }
}
