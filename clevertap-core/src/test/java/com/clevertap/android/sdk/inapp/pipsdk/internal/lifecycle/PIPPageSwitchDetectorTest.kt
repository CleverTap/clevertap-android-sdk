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

    // ─── Page switch ───────────────────────────────────────────────────────────────

    @Test
    fun `A to B - dismiss when B resumes over the paused host`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `see-through or dialog Activity on top - dismiss, the host only pauses (same as iOS sheets)`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
        // the host is never stopped in this case, so rule 1 is the only one that can see it
    }

    @Test
    fun `Back from the PIP screen to the previous screen - dismiss`() {
        // host finishing: host paused, then the screen below starts and resumes
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `notification deep link to another screen while the app is in the background - dismiss`() {
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false), "Home alone is not a switch")
        d.onStarted(b, isHost = false)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, new screen opens over the host in the same window - dismiss when the host stops`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true), "rule 1 is off in multi-window")
        assertTrue(d.onStopped(host, isHost = true, isChangingConfigurations = false))
    }

    // ─── Not a page switch ─────────────────────────────────────────────────────────

    @Test
    fun `Home or app switcher - keep`() {
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false))
    }

    @Test
    fun `coming back from the background - keep`() {
        d.onPaused(isHost = true)
        d.onStopped(host, isHost = true, isChangingConfigurations = false)
        d.onStarted(host, isHost = true)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `rotation - keep, the re-created host is the host again`() {
        val newHost = Any()
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = true))
        d.onStarted(newHost, isHost = true)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, user taps the app's other window (Android 7 to 9 pause the host) - keep`() {
        d.onStarted(b, isHost = false)
        d.onPaused(isHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
    }

    @Test
    fun `Android 10+ multi-resume, both windows resumed - keep`() {
        d.onStarted(b, isHost = false)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host never paused")
    }

    @Test
    fun `another screen that already stopped does not count when the host stops later - keep`() {
        d.onStarted(b, isHost = false)
        d.onStopped(b, isHost = false, isChangingConfigurations = false)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false))
    }

    @Test
    fun `host back in front clears the paused state`() {
        d.onPaused(isHost = true)
        d.onResumed(isHost = true, hostInMultiWindow = false)
        d.onStarted(b, isHost = false)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host is resumed, not covered")
    }
}
