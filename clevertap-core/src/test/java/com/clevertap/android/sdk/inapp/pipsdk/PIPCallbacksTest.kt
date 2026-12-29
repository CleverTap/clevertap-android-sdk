package com.clevertap.android.sdk.inapp.pipsdk

import org.junit.Test

/**
 * Every [PIPCallbacks] method has an empty default, so an implementation overrides only what it needs. Example: a
 * listener that only cares about onShow must not have to write onPageSwitchDismiss. Calling each default proves they
 * exist and do nothing (no exception).
 */
class PIPCallbacksTest {

    @Test
    fun `every default callback does nothing`() {
        val callbacks = object : PIPCallbacks {}
        callbacks.onShow()
        callbacks.onClose()
        callbacks.onCloseButtonClick()
        callbacks.onApiDismiss()
        callbacks.onPageSwitchDismiss()
        callbacks.onExpand()
        callbacks.onCollapse()
        callbacks.onAction()
        callbacks.onPlaybackStarted()
        callbacks.onPlaybackPaused()
        callbacks.onMediaError(url = "https://example.com/a.mp4", error = "404")
        callbacks.onShowFailed(PIPMediaType.VIDEO)
    }
}
