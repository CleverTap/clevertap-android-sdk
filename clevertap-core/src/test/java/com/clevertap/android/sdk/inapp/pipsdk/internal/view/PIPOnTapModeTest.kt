package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.view.View
import android.view.ViewGroup
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType
import com.clevertap.android.sdk.inapp.pipsdk.PIPOnTapAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The campaign's "On tap" option (`pip.onTap`), same behaviour as iOS:
 * - controls: controls hidden at launch; a tap on the media reveals them and they auto-hide.
 * - redirect: controls always visible; a tap on the media runs the click action (none set: nothing happens).
 * - expand: controls always visible; a tap expands (compact) or collapses (expanded).
 */
@RunWith(RobolectricTestRunner::class)
class PIPOnTapModeTest {

    private val h = PIPViewTestHarness()
    private var actions = 0
    private var expands = 0
    private var collapses = 0

    private fun config(
        onTap: PIPOnTapAction,
        withAction: Boolean = true,
        drag: Boolean = true,
        expandCollapse: Boolean = true,
    ) =
        PIPConfig(
            mediaUrl = "https://example.com/a.png",
            mediaType = PIPMediaType.IMAGE,
            action = if (withAction) CTInAppAction.createOpenUrlAction("https://example.com/sale") else null,
            onTap = onTap,
            dragEnabled = drag,
            showExpandCollapseButton = expandCollapse,
        )

    private fun compact(
        onTap: PIPOnTapAction,
        withAction: Boolean = true,
        drag: Boolean = true,
        expandCollapse: Boolean = true,
    ): PIPCompactView {
        val session = PIPSession(config(onTap, withAction, drag, expandCollapse), PIPPosition.BOTTOM_RIGHT, h.activity)
        return PIPCompactView(
                context = h.activity,
                mediaView = PIPMediaView(h.activity),
                session = session,
                onExpand = { expands++ },
                onClose = {},
                onAction = { actions++ },
            )
            .also { h.attach(it, 200, 112) }
    }

    private fun expanded(
        onTap: PIPOnTapAction,
        withAction: Boolean = true,
        expandCollapse: Boolean = true,
    ): PIPExpandedView =
        PIPExpandedView(
                context = h.activity,
                showCloseButton = true,
                hasAction = withAction,
                showExpandCollapseButton = expandCollapse,
                onTap = onTap,
                onCollapse = { collapses++ },
                onClose = {},
                onAction = { actions++ },
            )
            .also { h.attach(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    /** The centre of the compact window: plain media for an image (no play/pause button there). */
    private fun tapMedia(cv: PIPCompactView) = h.tapAt(cv, 100f, 56f)

    /** The middle of the expanded background, away from every button. */
    private fun tapBackground(ev: PIPExpandedView) = h.tapAt(ev, 160f, 200f)

    // ─── Compact: controls (today's behaviour) ────────────────────────────────────

    @Test
    fun `controls mode - hidden at launch, tap reveals, then auto-hide`() {
        val cv = compact(PIPOnTapAction.CONTROLS)
        assertEquals(0f, cv.controlsOverlay.alpha)

        tapMedia(cv)
        h.advanceBy(300)
        assertEquals(1f, cv.controlsOverlay.alpha)
        assertEquals(0, actions)
        assertEquals(0, expands)

        h.advanceBy(3_500)
        assertEquals(0f, cv.controlsOverlay.alpha, "control: auto-hide still works in controls mode")
    }

    // ─── Compact: redirect ────────────────────────────────────────────────────────

    @Test
    fun `redirect mode - controls visible at launch and never hide`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        assertEquals(1f, cv.controlsOverlay.alpha)
        h.advanceBy(10_000)
        assertEquals(1f, cv.controlsOverlay.alpha)
    }

    @Test
    fun `redirect mode - tap on the media runs the click action once`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        tapMedia(cv)
        assertEquals(1, actions)
        assertEquals(0, expands)
    }

    @Test
    fun `redirect mode without a click action - tap does nothing`() {
        val cv = compact(PIPOnTapAction.REDIRECT, withAction = false)
        tapMedia(cv)
        assertEquals(0, actions)
        assertEquals(0, expands)
        assertEquals(1f, cv.controlsOverlay.alpha)
    }

    @Test
    fun `redirect mode - buttons keep their own action`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        h.tap(cv, assertNotNull(h.find(cv, R.string.ct_pip_expand_button_content_description)))
        assertEquals(1, expands)
        assertEquals(0, actions)
    }

    @Test
    fun `link button - hidden in redirect mode (the PIP itself is the link), compact and expanded`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        assertEquals(View.GONE, assertNotNull(h.find(cv, R.string.ct_action_button_content_description)).visibility)
        val ev = expanded(PIPOnTapAction.REDIRECT)
        assertEquals(View.GONE, assertNotNull(h.find(ev, R.string.ct_action_button_content_description)).visibility)
    }

    @Test
    fun `link button - shown in controls and expand modes, compact and expanded, as before`() {
        for (mode in listOf(PIPOnTapAction.CONTROLS, PIPOnTapAction.EXPAND)) {
            val cv = compact(mode)
            assertEquals(
                View.VISIBLE,
                assertNotNull(h.find(cv, R.string.ct_action_button_content_description)).visibility,
                "compact $mode",
            )
            val ev = expanded(mode)
            assertEquals(
                View.VISIBLE,
                assertNotNull(h.find(ev, R.string.ct_action_button_content_description)).visibility,
                "expanded $mode",
            )
        }
    }

    @Test
    fun `link button - hidden in every mode when the campaign has no click action, as before`() {
        for (mode in PIPOnTapAction.entries) {
            val cv = compact(mode, withAction = false)
            assertEquals(View.GONE, assertNotNull(h.find(cv, R.string.ct_action_button_content_description)).visibility)
            val ev = expanded(mode, withAction = false)
            assertEquals(View.GONE, assertNotNull(h.find(ev, R.string.ct_action_button_content_description)).visibility)
        }
    }

    private fun expandButton(cv: PIPCompactView) =
        assertNotNull(h.find(cv, R.string.ct_pip_expand_button_content_description))

    private fun collapseButton(ev: PIPExpandedView) =
        assertNotNull(h.find(ev, R.string.ct_pip_collapse_button_content_description))

    @Test
    fun `expand and collapse buttons - hidden in expand mode even when ticked (a tap expands and collapses)`() {
        // The dashboard sends expandCollapse = true in expand mode, so that SDKs older than 9.1.0 keep an expand
        // button.
        assertEquals(View.GONE, expandButton(compact(PIPOnTapAction.EXPAND, expandCollapse = true)).visibility)
        assertEquals(View.GONE, collapseButton(expanded(PIPOnTapAction.EXPAND, expandCollapse = true)).visibility)
    }

    @Test
    fun `expand mode without the buttons - a tap still expands, and a tap in the expanded view still collapses`() {
        tapMedia(compact(PIPOnTapAction.EXPAND, expandCollapse = true))
        assertEquals(1, expands)
        tapBackground(expanded(PIPOnTapAction.EXPAND, expandCollapse = true))
        assertEquals(1, collapses)
    }

    @Test
    fun `expand and collapse buttons - shown in controls and redirect modes when ticked, as before`() {
        for (mode in listOf(PIPOnTapAction.CONTROLS, PIPOnTapAction.REDIRECT)) {
            assertEquals(View.VISIBLE, expandButton(compact(mode)).visibility, "compact $mode")
            assertEquals(View.VISIBLE, collapseButton(expanded(mode)).visibility, "expanded $mode")
        }
    }

    @Test
    fun `expand and collapse buttons - hidden in every mode when not ticked, as before`() {
        for (mode in PIPOnTapAction.entries) {
            assertEquals(View.GONE, expandButton(compact(mode, expandCollapse = false)).visibility, "compact $mode")
            assertEquals(View.GONE, collapseButton(expanded(mode, expandCollapse = false)).visibility, "expanded $mode")
        }
    }

    @Test
    fun `redirect mode with drag off - a swipe over the media is not a click`() {
        val cv = compact(PIPOnTapAction.REDIRECT, drag = false)
        h.swipe(cv, fromX = 20f, toX = 180f, y = 56f)
        assertEquals(0, actions)
    }

    // ─── Compact: expand ──────────────────────────────────────────────────────────

    @Test
    fun `expand mode - controls always visible and tap on the media expands`() {
        val cv = compact(PIPOnTapAction.EXPAND)
        assertEquals(1f, cv.controlsOverlay.alpha)
        tapMedia(cv)
        assertEquals(1, expands)
        assertEquals(0, actions)
        h.advanceBy(10_000)
        assertEquals(1f, cv.controlsOverlay.alpha)
    }

    // ─── Expanded view ────────────────────────────────────────────────────────────

    @Test
    fun `expanded controls mode - tap on the background reveals the controls`() {
        val ev = expanded(PIPOnTapAction.CONTROLS)
        assertEquals(0f, ev.controlsOverlay.alpha)
        tapBackground(ev)
        h.advanceBy(300)
        assertEquals(1f, ev.controlsOverlay.alpha)
        assertEquals(0, actions)
        assertEquals(0, collapses)
    }

    @Test
    fun `expanded redirect mode - controls visible and tap runs the click action`() {
        val ev = expanded(PIPOnTapAction.REDIRECT)
        assertEquals(1f, ev.controlsOverlay.alpha)
        tapBackground(ev)
        assertEquals(1, actions)
    }

    @Test
    fun `expanded redirect mode without a click action - tap does nothing`() {
        val ev = expanded(PIPOnTapAction.REDIRECT, withAction = false)
        tapBackground(ev)
        assertEquals(0, actions)
        assertEquals(0, collapses)
    }

    @Test
    fun `expanded expand mode - tap collapses`() {
        val ev = expanded(PIPOnTapAction.EXPAND)
        assertEquals(1f, ev.controlsOverlay.alpha)
        tapBackground(ev)
        assertEquals(1, collapses)
        assertEquals(0, actions)
    }

    @Test
    fun `expanded view - a swipe on the background is not a tap`() {
        val redirect = expanded(PIPOnTapAction.REDIRECT)
        h.swipe(redirect, fromX = 40f, toX = 280f, y = 200f)
        assertEquals(0, actions)

        val controls = expanded(PIPOnTapAction.CONTROLS)
        h.swipe(controls, fromX = 40f, toX = 280f, y = 200f)
        h.advanceBy(300)
        assertEquals(0f, controls.controlsOverlay.alpha, "a swipe must not reveal the controls either")
    }

    @Test
    fun `expanded view - an accessibility click after a swipe still works`() {
        val ev = expanded(PIPOnTapAction.REDIRECT)
        h.swipe(ev, fromX = 40f, toX = 280f, y = 200f)
        // TalkBack's double tap arrives as performClick with no touch events.
        ev.performClick()
        h.idle()
        assertEquals(1, actions)
    }

    // ─── Overlay ──────────────────────────────────────────────────────────────────

    @Test
    fun `always visible overlay ignores hide requests`() {
        val overlay = PIPControlsOverlay(h.activity, alwaysVisible = true)
        h.attach(overlay, 200, 112)
        assertEquals(1f, overlay.alpha)

        overlay.hideControls()
        overlay.resetAutoHideTimer()
        overlay.showControls()
        h.advanceBy(10_000)
        assertEquals(1f, overlay.alpha)
    }

    @Test
    fun `default overlay starts hidden and auto-hides after showing`() {
        val overlay = PIPControlsOverlay(h.activity)
        h.attach(overlay, 200, 112)
        assertEquals(0f, overlay.alpha)

        overlay.showControls()
        h.advanceBy(300)
        assertEquals(1f, overlay.alpha)
        h.advanceBy(3_500)
        assertEquals(0f, overlay.alpha)
    }
}
