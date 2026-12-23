package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.inapp.pipsdk.PIPOnTapAction

/** Which PIP view received the tap. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class PIPViewMode {
    COMPACT,
    EXPANDED,
}

/** What a tap on the media surface (not on a button) must do. Each view maps these to its own actions. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class PIPTapOutcome {
    REVEAL_CONTROLS,
    RUN_ACTION,
    EXPAND,
    COLLAPSE,
    IGNORE,
}

/**
 * The single place that decides what a tap on the PIP media does, so the compact view, the expanded view and their
 * accessibility labels can never disagree. Same behaviour as iOS:
 * - controls: reveal the controls (they auto-hide).
 * - redirect: run the click action; with no click action ("No Action" on the dashboard) do nothing.
 * - expand: expand from the compact view, collapse from the expanded view.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun resolveTap(onTap: PIPOnTapAction, viewMode: PIPViewMode, hasAction: Boolean): PIPTapOutcome =
    when (onTap) {
        PIPOnTapAction.CONTROLS -> PIPTapOutcome.REVEAL_CONTROLS
        PIPOnTapAction.REDIRECT ->
            if (hasAction) {
                PIPTapOutcome.RUN_ACTION
            } else {
                PIPTapOutcome.IGNORE
            }
        PIPOnTapAction.EXPAND ->
            when (viewMode) {
                PIPViewMode.COMPACT -> PIPTapOutcome.EXPAND
                PIPViewMode.EXPANDED -> PIPTapOutcome.COLLAPSE
            }
    }
