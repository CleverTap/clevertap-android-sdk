package com.clevertap.android.sdk.inapp.pipsdk.internal.lifecycle

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * Every Activity order that matters for "close on page switch", in the order Android really sends the callbacks. Plain
 * JVM test: the detector has no Android types. `host` is the Activity the PIP is on; `b` is another screen of the same
 * app.
 */
class PIPPageSwitchDetectorTest {

    private val d = PIPPageSwitchDetector()
    private val host = Any()
    private val b = Any()
    private val covering = mutableSetOf<Any>()

    /** [activity] of this app starts; [coversHost] = whether its window covers the PIP's screen. */
    private fun start(activity: Any, coversHost: Boolean) {
        d.onStarted(activity, isHost = false)
        if (coversHost) {
            covering += activity
        }
    }

    private fun covers(other: Any) = other in covering

    // ─── Page switch ───────────────────────────────────────────────────────────────

    @Test
    fun `A to B - dismiss when B resumes over the paused host`() {
        d.onPaused(isHost = true)
        start(b, coversHost = true)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `see-through or dialog Activity on top - dismiss, the host only pauses (same as iOS sheets)`() {
        d.onPaused(isHost = true)
        start(b, coversHost = true)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
        // the host is never stopped in this case, so rule 1 is the only one that can see it
    }

    @Test
    fun `Back from the PIP screen to the previous screen - dismiss`() {
        // host finishing: host paused, then the screen below starts and resumes
        d.onPaused(isHost = true)
        start(b, coversHost = true)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `notification deep link to another screen while the app is in the background - dismiss`() {
        d.onPaused(isHost = true)
        assertFalse(
            d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers),
            "Home alone is not a switch",
        )
        start(b, coversHost = true)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, new screen opens over the host in the same window - dismiss when the host stops`() {
        d.onPaused(isHost = true)
        start(b, coversHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true), "rule 1 is off in multi-window")
        assertTrue(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }

    // ─── Not a page switch ─────────────────────────────────────────────────────────

    @Test
    fun `Home or app switcher - keep`() {
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }

    @Test
    fun `coming back from the background - keep`() {
        d.onPaused(isHost = true)
        d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers)
        d.onStarted(host, isHost = true)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `rotation - keep, the re-created host is the host again`() {
        val newHost = Any()
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = true, covers = ::covers))
        d.onStarted(newHost, isHost = true)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, user taps the app's other window (Android 7 to 9 pause the host) - keep`() {
        start(b, coversHost = false)
        d.onPaused(isHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
    }

    @Test
    fun `Android 10+ multi-resume, both windows resumed - keep`() {
        start(b, coversHost = false)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host never paused")
    }

    @Test
    fun `another screen that already stopped does not count when the host stops later - keep`() {
        start(b, coversHost = true)
        d.onStopped(b, isHost = false, isChangingConfigurations = false, covers = ::covers)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }

    @Test
    fun `host back in front clears the paused state`() {
        d.onPaused(isHost = true)
        d.onResumed(isHost = true, hostInMultiWindow = false)
        start(b, coversHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host is resumed, not covered")
    }

    @Test
    fun `split screen, Home pressed while a screen of the other half is still started - keep (PR review)`() {
        // Seen on an Android 15 emulator: with the PIP's half focused, Home stops the host first, so the screen in the
        // other half (opened after the PIP showed) is still started when the host stops. It never covered the host.
        start(b, coversHost = false)
        d.onResumed(isHost = false, hostInMultiWindow = true)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }

    @Test
    fun `multi-window, a new screen in a new task over the host - dismiss (its window covers the host)`() {
        // Before the area check this was a known limit: the task rule did not see a screen in another task.
        d.onPaused(isHost = true)
        start(b, coversHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertTrue(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }

    @Test
    fun `Activity Embedding, Home on Android 13 stops the host before the side pane - keep (PR review)`() {
        // Seen on an Android 13 Pixel Tablet emulator: list (host) stops first, the detail pane beside it is still
        // started and is in the same task, but it does not cover the host (the panes only touch at an edge).
        start(b, coversHost = false)
        d.onResumed(isHost = false, hostInMultiWindow = true)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, covers = ::covers))
    }
}
