package com.clevertap.android.sdk.inapp.pipsdk

import androidx.annotation.RestrictTo

/**
 * Callback interface for PIP lifecycle and media events.
 *
 * All methods have empty default implementations — override only what you need.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal interface PIPCallbacks {
    fun onShow() {}

    fun onClose() {}

    /**
     * Called when the user taps the close (X) button specifically — as opposed to a CTA-triggered dismiss, a media-load
     * failure, or Activity/session teardown, all of which surface via [onClose]. Fires just before the corresponding
     * [onClose] for the same dismissal.
     */
    fun onCloseButtonClick() {}

    /**
     * Called when the app dismissed PIP via the public dismiss API — as opposed to a user X-tap, a CTA-triggered
     * dismiss, or a discard-hide teardown. Fires just before the corresponding [onClose] for the same dismissal.
     */
    fun onApiDismiss() {}

    /**
     * Called when PIP closed because the user left its screen and the campaign asked for that (`closeOnPageSwitch`).
     * Only for a PIP that was shown (onShow fired); a PIP still loading closes with just [onClose]. Fires just before
     * the corresponding [onClose] for the same dismissal.
     */
    fun onPageSwitchDismiss() {}

    fun onExpand() {}

    fun onCollapse() {}

    fun onAction() {}

    fun onPlaybackStarted() {}

    fun onPlaybackPaused() {}

    fun onMediaError(url: String, error: String) {}

    /**
     * Called when PIP failed to show because all media URLs failed to load. PIP was never visible — no [onShow] or
     * [onClose] will fire for this session.
     *
     * @param mediaType the session's primary media type — the campaign's intent, even when a fallback of a different
     *   kind also failed.
     */
    fun onShowFailed(mediaType: PIPMediaType) {}
}
