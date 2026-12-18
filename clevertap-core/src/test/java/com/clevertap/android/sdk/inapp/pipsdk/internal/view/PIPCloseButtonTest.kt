package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.view.View
import android.view.ViewGroup
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The close (X) button must be visible and tappable while the other controls are hidden, in both the compact and the
 * expanded view. Before this change it lived inside the controls overlay (alpha 0 at launch), so it was invisible,
 * blocked by the overlay, and skipped by TalkBack. Each test pairs the close button with a control: a button that is
 * still inside the hidden overlay must stay hidden and blocked, proving the test setup is sound.
 */
@RunWith(RobolectricTestRunner::class)
class PIPCloseButtonTest {

    private val h = PIPViewTestHarness()
    private var closes = 0
    private var expands = 0

    private fun config(showClose: Boolean = true) =
        PIPConfig(
            mediaUrl = "https://example.com/a.png",
            mediaType = PIPMediaType.IMAGE,
            action = CTInAppAction.createOpenUrlAction("https://example.com/sale"),
            showCloseButton = showClose,
        )

    private fun compact(showClose: Boolean = true): PIPCompactView {
        val session = PIPSession(config(showClose), PIPPosition.BOTTOM_RIGHT, h.activity)
        return PIPCompactView(
                context = h.activity,
                mediaView = PIPMediaView(h.activity),
                session = session,
                onExpand = { expands++ },
                onClose = { closes++ },
                onAction = {},
                onSnap = {},
            )
            .also { h.attach(it, 200, 112) }
    }

    private fun expanded(showClose: Boolean = true): PIPExpandedView =
        PIPExpandedView(
                context = h.activity,
                showCloseButton = showClose,
                hasAction = true,
                onCollapse = {},
                onClose = { closes++ },
                onAction = {},
            )
            .also { h.attach(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    // ─── Compact view ─────────────────────────────────────────────────────────────

    @Test
    fun `compact close is visible to users and TalkBack while controls are hidden`() {
        val cv = compact()
        val close = assertNotNull(h.find(cv, R.string.ct_inapp_close_btn))
        val expand = assertNotNull(h.find(cv, R.string.ct_pip_expand_button_content_description))

        assertEquals(0f, cv.controlsOverlay.alpha, "launch state: controls hidden")
        assertTrue(close.isShown)
        assertTrue(h.visibleToTalkBack(close), "close must be reachable by TalkBack")
        // Control: a button still inside the hidden overlay stays invisible to TalkBack.
        assertFalse(h.visibleToTalkBack(expand))
    }

    @Test
    fun `compact close tap closes while controls are hidden`() {
        // A fresh PiP for each tap: any earlier tap would reveal the controls and hide the difference.
        val cv = compact()
        assertEquals(0f, cv.controlsOverlay.alpha, "launch state: controls hidden")
        h.tap(cv, assertNotNull(h.find(cv, R.string.ct_inapp_close_btn)))
        assertEquals(1, closes)
    }

    @Test
    fun `control - a button inside the hidden overlay is still blocked`() {
        val cv = compact()
        h.tap(cv, assertNotNull(h.find(cv, R.string.ct_pip_expand_button_content_description)))
        assertEquals(0, expands)
    }

    @Test
    fun `compact close is drawn above the controls overlay`() {
        val cv = compact()
        val close = assertNotNull(h.find(cv, R.string.ct_inapp_close_btn))
        assertTrue(close.parent === cv)
        assertTrue(cv.indexOfChild(close) > cv.indexOfChild(cv.controlsOverlay))
    }

    @Test
    fun `compact close stays hidden when the campaign turns it off`() {
        val cv = compact(showClose = false)
        assertEquals(View.GONE, assertNotNull(h.find(cv, R.string.ct_inapp_close_btn)).visibility)
    }

    // ─── Expanded view ────────────────────────────────────────────────────────────

    @Test
    fun `expanded close is visible to TalkBack and closes while controls are hidden`() {
        val ev = expanded()
        val close = assertNotNull(h.find(ev, R.string.ct_inapp_close_btn))
        val collapse = assertNotNull(h.find(ev, R.string.ct_pip_collapse_button_content_description))

        assertTrue(h.visibleToTalkBack(close))
        // Control: the collapse button is still inside the hidden overlay.
        assertFalse(h.visibleToTalkBack(collapse))

        h.tap(ev, close)
        assertEquals(1, closes)
    }

    @Test
    fun `expanded close stays hidden when the campaign turns it off`() {
        val ev = expanded(showClose = false)
        assertEquals(View.GONE, assertNotNull(h.find(ev, R.string.ct_inapp_close_btn)).visibility)
    }
}
