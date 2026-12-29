package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.view.View
import androidx.annotation.RestrictTo
import androidx.annotation.StringRes
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.PIPTapOutcome

/**
 * What TalkBack says a double tap on the PIP media will do ("Double-tap to show controls"). Null for
 * [PIPTapOutcome.IGNORE]: the tap does nothing, so TalkBack must not offer it.
 */
@StringRes
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun PIPTapOutcome.accessibilityActionLabel(): Int? =
    when (this) {
        PIPTapOutcome.REVEAL_CONTROLS -> R.string.ct_pip_show_controls_action
        PIPTapOutcome.RUN_ACTION -> R.string.ct_pip_open_action
        PIPTapOutcome.EXPAND -> R.string.ct_pip_expand_button_content_description
        PIPTapOutcome.COLLAPSE -> R.string.ct_pip_collapse_button_content_description
        PIPTapOutcome.IGNORE -> null
    }

/**
 * Makes this PIP view (the media area, not its buttons) one TalkBack item. TalkBack reads [description] (the campaign's
 * media alt text, or "Picture-in-picture" when it has none) and labels the double-tap with what [tapOutcome] does.
 *
 * Why: without this, TalkBack had nothing to focus on the compact PIP (a touch there landed on the app row behind it),
 * and the expanded PIP was an unlabelled button. The view must route its click to the same code as a finger tap, so
 * TalkBack's double tap (sent as [View.performClick]) and the label can never disagree with a real tap.
 *
 * The buttons inside the view stay separate TalkBack items: TalkBack only merges children that cannot be clicked.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun View.bindTapAccessibility(description: String, tapOutcome: PIPTapOutcome) {
    contentDescription = description.ifBlank { context.getString(R.string.ct_pip_content_description) }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    val actionLabel = tapOutcome.accessibilityActionLabel()?.let { context.getString(it) }
    ViewCompat.setAccessibilityDelegate(
        this,
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                if (actionLabel == null) {
                    info.removeAction(AccessibilityActionCompat.ACTION_CLICK)
                    info.isClickable = false
                } else {
                    // Same id as the default click action, so this replaces it with a labelled one.
                    info.addAction(AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_CLICK, actionLabel))
                    info.isClickable = true
                }
            }
        },
    )
}
