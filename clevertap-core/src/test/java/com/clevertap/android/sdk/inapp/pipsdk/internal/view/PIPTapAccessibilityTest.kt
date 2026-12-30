package com.clevertap.android.sdk.inapp.pipsdk.internal.view

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPConfig
import com.clevertap.android.sdk.inapp.pipsdk.PIPMediaType
import com.clevertap.android.sdk.inapp.pipsdk.PIPOnTapAction
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition
import com.clevertap.android.sdk.inapp.pipsdk.internal.engine.PIPTapOutcome
import com.clevertap.android.sdk.inapp.pipsdk.internal.session.PIPSession
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack is told about the PIP media area, in every On tap mode, and that TalkBack's double tap does exactly
 * what a finger tap does. Before this fix the compact PIP had no TalkBack item at all (a touch there landed on the app
 * row behind it) and the expanded PIP was an unlabelled button.
 *
 * Also the auto-hide timer: 3 s, or longer when the phone's accessibility settings ask for more time (Android 10+).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33]) // Android 13: has the "Time to take action" setting (added in Android 10, API 29)
class PIPTapAccessibilityTest {

    private val h = PIPViewTestHarness()
    private var actions = 0
    private var expands = 0
    private var collapses = 0

    private fun compact(
        onTap: PIPOnTapAction,
        withAction: Boolean = true,
        altText: String = "",
    ): PIPCompactView {
        val config =
            PIPConfig(
                mediaUrl = "https://example.com/a.png",
                mediaType = PIPMediaType.IMAGE,
                action = if (withAction) CTInAppAction.createOpenUrlAction("https://example.com/sale") else null,
                onTap = onTap,
                mediaContentDescription = altText,
            )
        return PIPCompactView(
                context = h.activity,
                mediaView = PIPMediaView(h.activity),
                session = PIPSession(config, PIPPosition.BOTTOM_RIGHT, h.activity),
                onExpand = { expands++ },
                onClose = {},
                onAction = { actions++ },
            )
            .also { h.attach(it, 200, 112) }
    }

    private fun expanded(onTap: PIPOnTapAction, withAction: Boolean = true, altText: String = ""): PIPExpandedView =
        PIPExpandedView(
                context = h.activity,
                showCloseButton = true,
                hasAction = withAction,
                onTap = onTap,
                mediaDescription = altText,
                onCollapse = { collapses++ },
                onClose = {},
                onAction = { actions++ },
            )
            .also { h.attach(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    /** The label TalkBack reads after "Double-tap to", or null when TalkBack offers no double tap. */
    private fun clickLabel(view: View): String? {
        val node = view.createAccessibilityNodeInfo()
        if (!node.isClickable) return null
        return node.actionList.firstOrNull { it.id == AccessibilityNodeInfo.ACTION_CLICK }?.label?.toString()
    }

    private fun str(id: Int) = h.activity.getString(id)

    /** TalkBack's double tap: the same call TalkBack makes on a real phone. */
    private fun talkBackDoubleTap(view: View) {
        view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)
        h.idle()
    }

    // ─── Compact view ──────────────────────────────────────────────────────────────

    @Test
    fun `compact controls mode - one TalkBack item labelled show controls, double tap reveals the controls`() {
        val cv = compact(PIPOnTapAction.CONTROLS)
        assertTrue(h.visibleToTalkBack(cv), "TalkBack can focus the PIP")
        assertEquals(str(R.string.ct_pip_content_description), cv.contentDescription, "no alt text: fallback name")
        assertEquals(str(R.string.ct_pip_show_controls_action), clickLabel(cv))
        assertEquals(0f, cv.controlsOverlay.alpha)

        talkBackDoubleTap(cv)
        h.advanceBy(300)
        assertEquals(1f, cv.controlsOverlay.alpha)
        assertEquals(0, actions)
        assertEquals(0, expands)
    }

    @Test
    fun `compact view reads the campaign alt text when there is one`() {
        val cv = compact(PIPOnTapAction.CONTROLS, altText = "Summer sale promo")
        assertEquals("Summer sale promo", cv.contentDescription)
    }

    @Test
    fun `compact redirect mode - labelled open, double tap runs the click action once`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        assertEquals(str(R.string.ct_pip_open_action), clickLabel(cv))
        talkBackDoubleTap(cv)
        assertEquals(1, actions)
    }

    @Test
    fun `compact redirect mode without a click action - TalkBack offers no double tap`() {
        val cv = compact(PIPOnTapAction.REDIRECT, withAction = false)
        assertNull(clickLabel(cv))
        assertTrue(h.visibleToTalkBack(cv), "still readable, just not clickable")
        talkBackDoubleTap(cv)
        assertEquals(0, actions)
    }

    @Test
    fun `compact expand mode - labelled expand, double tap expands`() {
        val cv = compact(PIPOnTapAction.EXPAND)
        assertEquals(str(R.string.ct_pip_expand_button_content_description), clickLabel(cv))
        talkBackDoubleTap(cv)
        assertEquals(1, expands)
        assertEquals(0, actions)
    }

    @Test
    fun `compact finger tap and TalkBack double tap take the same path`() {
        val cv = compact(PIPOnTapAction.REDIRECT)
        h.tapAt(cv, 100f, 56f) // finger
        talkBackDoubleTap(cv)
        assertEquals(2, actions)
    }

    @Test
    fun `compact buttons stay separate TalkBack items once the controls show`() {
        val cv = compact(PIPOnTapAction.EXPAND) // controls always visible, and the link button is shown
        val link = h.find(cv, R.string.ct_action_button_content_description)!!
        assertTrue(h.visibleToTalkBack(link))
        assertTrue(link.createAccessibilityNodeInfo().isClickable)
    }

    // ─── Expanded view ─────────────────────────────────────────────────────────────

    @Test
    fun `expanded controls mode - labelled show controls with a name, double tap reveals`() {
        val ev = expanded(PIPOnTapAction.CONTROLS, altText = "Summer sale promo")
        assertEquals("Summer sale promo", ev.contentDescription, "before: no label at all")
        assertEquals(str(R.string.ct_pip_show_controls_action), clickLabel(ev))
        talkBackDoubleTap(ev)
        h.advanceBy(300)
        assertEquals(1f, ev.controlsOverlay.alpha)
    }

    @Test
    fun `expanded redirect mode - labelled open, double tap runs the click action`() {
        val ev = expanded(PIPOnTapAction.REDIRECT)
        assertEquals(str(R.string.ct_pip_open_action), clickLabel(ev))
        talkBackDoubleTap(ev)
        assertEquals(1, actions)
    }

    @Test
    fun `expanded expand mode - labelled collapse, double tap collapses`() {
        val ev = expanded(PIPOnTapAction.EXPAND)
        assertEquals(str(R.string.ct_pip_collapse_button_content_description), clickLabel(ev))
        talkBackDoubleTap(ev)
        assertEquals(1, collapses)
    }

    @Test
    fun `expanded redirect mode without a click action - no double tap, but touches still stop at the PIP`() {
        val ev = expanded(PIPOnTapAction.REDIRECT, withAction = false)
        assertNull(clickLabel(ev))
        // The view itself must stay clickable: it is full screen, and a non-clickable view would let taps fall through
        // to the app behind it.
        assertTrue(ev.isClickable)
        talkBackDoubleTap(ev)
        assertEquals(0, actions)
    }

    @Test
    fun `expanded - TalkBack double tap right after a cancelled swipe works the first time (PR review)`() {
        val ev = expanded(PIPOnTapAction.EXPAND)
        h.swipeCancelled(ev, fromX = 40f, toX = 280f, y = 200f)
        assertEquals(0, collapses, "control: a cancelled swipe is not a tap")
        talkBackDoubleTap(ev)
        assertEquals(1, collapses, "before the fix the first double tap was ignored")
    }

    @Test
    fun `expanded - TalkBack double tap right after a normal swipe works the first time`() {
        val ev = expanded(PIPOnTapAction.EXPAND)
        h.swipe(ev, fromX = 40f, toX = 280f, y = 200f)
        assertEquals(0, collapses, "control: a swipe is not a tap")
        talkBackDoubleTap(ev)
        assertEquals(1, collapses)
    }

    @Test
    fun `every tap outcome except ignore has a TalkBack label`() {
        PIPTapOutcome.entries.forEach { outcome ->
            val label = outcome.accessibilityActionLabel()
            if (outcome == PIPTapOutcome.IGNORE) {
                assertNull(label)
            } else {
                assertTrue(label != null && str(label).isNotBlank(), "$outcome has no label")
            }
        }
    }

    // ─── Auto-hide timer ───────────────────────────────────────────────────────────

    /** Sets the phone's "Time to take action" accessibility setting, as Android stores it (TalkBack raises it too). */
    private fun setPhoneTimeToTakeActionMs(ms: Int) {
        val manager = h.activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        listOf("mInteractiveUiTimeout", "mNonInteractiveUiTimeout").forEach { name ->
            AccessibilityManager::class.java.getDeclaredField(name).apply { isAccessible = true }.setInt(manager, ms)
        }
        // Control: Android's own method now sees the setting, so the test setup is real.
        assertEquals(
            maxOf(ms, 3_000),
            manager.getRecommendedTimeoutMillis(3_000, AccessibilityManager.FLAG_CONTENT_CONTROLS),
        )
    }

    private fun shownOverlay(): PIPControlsOverlay {
        val overlay = PIPControlsOverlay(h.activity)
        h.attach(overlay, 200, 112)
        overlay.showControls()
        h.advanceBy(300) // fade-in done
        assertEquals(1f, overlay.alpha)
        return overlay
    }

    @Test
    fun `no accessibility setting - controls hide after exactly 3 s, as today`() {
        val overlay = shownOverlay() // t = 300 ms
        h.advanceBy(2_600) // t = 2.9 s
        assertEquals(1f, overlay.alpha)
        h.advanceBy(400) // hide starts at 3 s, fade 200 ms
        assertEquals(0f, overlay.alpha)
    }

    @Test
    fun `time to take action 10 s - controls stay 10 s`() {
        setPhoneTimeToTakeActionMs(10_000)
        val overlay = shownOverlay() // t = 300 ms
        h.advanceBy(9_600) // t = 9.9 s: before this fix they hid at 3 s
        assertEquals(1f, overlay.alpha)
        h.advanceBy(400)
        assertEquals(0f, overlay.alpha)
    }

    @Test
    fun `a setting shorter than 3 s never makes the controls hide sooner`() {
        setPhoneTimeToTakeActionMs(1_000)
        val overlay = shownOverlay()
        h.advanceBy(2_600) // t = 2.9 s
        assertEquals(1f, overlay.alpha)
        h.advanceBy(400)
        assertEquals(0f, overlay.alpha)
    }

    @Test
    fun `button press restarts the longer timer too`() {
        setPhoneTimeToTakeActionMs(10_000)
        val overlay = shownOverlay() // t = 0.3 s
        h.advanceBy(8_000) // t = 8.3 s
        overlay.resetAutoHideTimer() // e.g. mute tapped: hides at 18.3 s
        h.advanceBy(9_900) // t = 18.2 s
        assertEquals(1f, overlay.alpha)
        h.advanceBy(400)
        assertEquals(0f, overlay.alpha)
    }

    @Test
    @Config(sdk = [28])
    fun `Android 9 - no such setting, controls hide after 3 s`() {
        val overlay = shownOverlay()
        h.advanceBy(2_600)
        assertEquals(1f, overlay.alpha)
        h.advanceBy(400)
        assertEquals(0f, overlay.alpha)
    }
}
