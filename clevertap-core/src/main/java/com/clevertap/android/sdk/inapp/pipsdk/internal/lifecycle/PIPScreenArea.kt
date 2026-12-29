package com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle

import androidx.annotation.RestrictTo

/**
 * A screen's window rectangle in screen pixels and its display. `PIPManager` reads it from the Activity's own root view
 * (plain field reads, no call to the system process), so it is cheap to read on the main thread during a screen change.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class PIPScreenArea(val left: Int, val top: Int, val right: Int, val bottom: Int, val displayId: Int) {

    fun contains(other: PIPScreenArea): Boolean =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    /** True when the two areas share some pixels. Areas that only touch at an edge do not overlap. */
    fun overlaps(other: PIPScreenArea): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

/**
 * Rule 2 of [PIPPageSwitchDetector]: does the screen [other] cover the PIP's screen [host]? This is the closest an app
 * can get to the platform's own rule (an opaque Activity that fills its container hides what is below it).
 * - [other] contains [host]: yes, whatever its task. Example: a new screen opened in a new task over the PIP's screen.
 * - The areas overlap and both are in the same task: yes. Example: a letterboxed screen (a smaller box with black bars
 *   around it) opened over the PIP's screen.
 * - Otherwise: no. Examples: the other half in split screen; the side pane next to the PIP's pane with Activity
 *   Embedding (the panes only touch at an edge).
 * - A different display: no.
 * - An area is not known yet (the window was never laid out): fall back to "same task".
 *
 * [sameTask] asks the system process for the task id, so it is called only when the areas cannot decide.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun coversHost(other: PIPScreenArea?, host: PIPScreenArea?, sameTask: () -> Boolean): Boolean =
    when {
        other == null || host == null -> sameTask()
        other.displayId != host.displayId -> false
        other.contains(host) -> true
        other.overlaps(host) -> sameTask()
        else -> false
    }
