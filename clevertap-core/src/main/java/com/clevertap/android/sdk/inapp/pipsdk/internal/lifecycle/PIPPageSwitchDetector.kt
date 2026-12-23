package com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle

import androidx.annotation.RestrictTo
import java.util.WeakHashMap

/**
 * Decides when the user has left the PIP's screen, for the campaign option "close on page switch"
 * (`pip.closeOnPageSwitch`). It only sees this app's own Activity events, which `PIPManager` forwards from its
 * `ActivityLifecycleCallbacks`; a method returning true means "dismiss now". No Android types, so every lifecycle order
 * can be a plain unit test. The "host" is the Activity the PIP is attached to.
 *
 * **Rule 1, another screen comes on top:** another Activity of this app is resumed while the host is paused, and the
 * host is not in multi-window mode. Covers A → B, Back to the previous screen, a deep link from a notification, and a
 * see-through or dialog Activity on top (iOS dismisses for sheets too).
 *
 * **Rule 2, multi-window safety net:** the host is stopped (not for a configuration change such as rotation) while
 * another started Activity of this app **covers** it ([coversHost]: its window contains the host's window, or overlaps
 * it in the same task). Rule 1 is off in multi-window mode, because there the host also pauses when the user just taps
 * the app's other window; rule 2 still catches a new screen opened over the host. Screens beside the host do not count:
 * the other half in split screen, or the side pane with Activity Embedding. That matters because Android does not stop
 * screens in a fixed order: pressing Home can stop the host first while the screen beside it is still started (split
 * screen; Activity Embedding on Android 13, where the stop loop runs the other way than on 14+).
 *
 * **Not a page switch:** Home or the app switcher (the host stops, no other screen of this app is started), rotation
 * (the new host instance is the host again by the time it resumes), coming back from the background, another screen of
 * this app in the other split-screen window, and Android 10+ multi-resume (the host never pauses).
 *
 * Example, A → B: A paused (host paused), B started, B resumed → rule 1 → dismiss. Example, Home: A paused, A stopped,
 * nothing else started → keep; the PIP is still there when the user comes back.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class PIPPageSwitchDetector {

    /** Other Activities of this app that are started right now. Weak keys, so it can never keep an Activity alive. */
    private val startedOthers = WeakHashMap<Any, Unit>()
    private var hostPaused = false

    fun onStarted(activity: Any, isHost: Boolean) {
        if (!isHost) {
            startedOthers[activity] = Unit
        }
    }

    /** True when rule 1 says the user left the host's screen. */
    fun onResumed(isHost: Boolean, hostInMultiWindow: Boolean): Boolean {
        if (isHost) {
            hostPaused = false
            return false
        }
        return hostPaused && !hostInMultiWindow
    }

    fun onPaused(isHost: Boolean) {
        if (isHost) {
            hostPaused = true
        }
    }

    /**
     * True when rule 2 says the user left the host's screen. [covers] answers "does this started Activity cover the
     * host?" ([coversHost]); it is asked only when the host stops for real, and only for Activities still started.
     */
    fun onStopped(
        activity: Any,
        isHost: Boolean,
        isChangingConfigurations: Boolean,
        covers: (other: Any) -> Boolean,
    ): Boolean {
        if (!isHost) {
            startedOthers.remove(activity)
            return false
        }
        return !isChangingConfigurations && startedOthers.keys.toList().any(covers)
    }
}
