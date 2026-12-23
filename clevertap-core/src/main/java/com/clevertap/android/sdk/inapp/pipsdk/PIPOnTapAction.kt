package com.clevertap.android.sdk.inapp.pipsdk

import androidx.annotation.RestrictTo

/**
 * What a tap on the PIP media surface (outside the control buttons) does. Set on the dashboard as "On tap" and sent as
 * `pip.onTap`; the same values are read by the iOS SDK.
 *
 * @property keepsControlsVisible true when the controls are shown at launch and never auto-hide.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class PIPOnTapAction(val keepsControlsVisible: Boolean) {
    /** `"controls"`: controls start hidden; a tap shows them and they auto-hide. Also used for a missing value. */
    CONTROLS(keepsControlsVisible = false),

    /** `"redirect"`: the checked controls stay visible; a tap runs the `onClick` action. */
    REDIRECT(keepsControlsVisible = true),

    /** `"expand"`: the checked controls stay visible; a tap expands or collapses the PIP. */
    EXPAND(keepsControlsVisible = true),
}
