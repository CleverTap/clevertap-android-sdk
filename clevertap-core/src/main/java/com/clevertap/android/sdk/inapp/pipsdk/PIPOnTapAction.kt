package com.clevertap.android.sdk.inapp.pipsdk

import androidx.annotation.RestrictTo

/**
 * What a tap on the PIP media surface (outside the control buttons) does. Set on the dashboard as "On tap" and sent as
 * `pip.onTap`; the same values are read by the iOS SDK.
 *
 * @property keepsControlsVisible true when the controls are shown at launch and never auto-hide.
 * @property showsActionButton true when the small action (link) button is shown for a campaign with an `onClick`
 *   action. False for redirect: a tap anywhere on the PIP already runs that action, so the button would only repeat it.
 * @property showsExpandCollapseButton true when the expand button (compact view) and the collapse button (expanded
 *   view) are shown for a campaign that ticks `controls.expandCollapse`. False for expand: a tap already expands and
 *   collapses. The dashboard still sends `expandCollapse: true` in that mode, because SDKs older than 9.1.0 do not read
 *   `onTap` and need the expand button as their only way to expand.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class PIPOnTapAction(
    val keepsControlsVisible: Boolean,
    val showsActionButton: Boolean,
    val showsExpandCollapseButton: Boolean,
) {
    /** `"controls"`: controls start hidden; a tap shows them and they auto-hide. Also used for a missing value. */
    CONTROLS(keepsControlsVisible = false, showsActionButton = true, showsExpandCollapseButton = true),

    /**
     * `"redirect"`: the checked controls stay visible; a tap runs the `onClick` action (the PIP itself is the link).
     */
    REDIRECT(keepsControlsVisible = true, showsActionButton = false, showsExpandCollapseButton = true),

    /**
     * `"expand"`: the checked controls stay visible; a tap expands or collapses the PIP (the PIP itself is the button).
     */
    EXPAND(keepsControlsVisible = true, showsActionButton = true, showsExpandCollapseButton = false),
}
