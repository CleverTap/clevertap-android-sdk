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
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `see-through or dialog Activity on top - dismiss, the host only pauses (same as iOS sheets)`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
        // the host is never stopped in this case, so rule 1 is the only one that can see it
    }

    @Test
    fun `Back from the PIP screen to the previous screen - dismiss`() {
        // host finishing: host paused, then the screen below starts and resumes
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `notification deep link to another screen while the app is in the background - dismiss`() {
        d.onPaused(isHost = true)
        assertFalse(
            d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK),
            "Home alone is not a switch",
        )
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertTrue(d.onResumed(isHost = false, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, new screen opens over the host in the same window - dismiss when the host stops`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true), "rule 1 is off in multi-window")
        assertTrue(d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK))
    }

    // ─── Not a page switch ─────────────────────────────────────────────────────────

    @Test
    fun `Home or app switcher - keep`() {
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK))
    }

    @Test
    fun `coming back from the background - keep`() {
        d.onPaused(isHost = true)
        d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK)
        d.onStarted(host, isHost = true, taskId = HOST_TASK)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `rotation - keep, the re-created host is the host again`() {
        val newHost = Any()
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = true, taskId = HOST_TASK))
        d.onStarted(newHost, isHost = true, taskId = HOST_TASK)
        assertFalse(d.onResumed(isHost = true, hostInMultiWindow = false))
    }

    @Test
    fun `split screen, user taps the app's other window (Android 7 to 9 pause the host) - keep`() {
        d.onStarted(b, isHost = false, taskId = OTHER_TASK)
        d.onPaused(isHost = true)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
    }

    @Test
    fun `Android 10+ multi-resume, both windows resumed - keep`() {
        d.onStarted(b, isHost = false, taskId = OTHER_TASK)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host never paused")
    }

    @Test
    fun `another screen that already stopped does not count when the host stops later - keep`() {
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        d.onStopped(b, isHost = false, isChangingConfigurations = false, taskId = HOST_TASK)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK))
    }

    @Test
    fun `host back in front clears the paused state`() {
        d.onPaused(isHost = true)
        d.onResumed(isHost = true, hostInMultiWindow = false)
        d.onStarted(b, isHost = false, taskId = HOST_TASK)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = false), "host is resumed, not covered")
    }

    @Test
    fun `split screen, Home pressed while a screen of the other half is still started - keep (PR review)`() {
        // Seen on an Android 15 emulator: with the PIP's half focused, Home stops the host first, so the screen in the
        // other half (opened after the PIP showed) is still started when the host stops. It never covered the host.
        d.onStarted(b, isHost = false, taskId = OTHER_TASK)
        d.onResumed(isHost = false, hostInMultiWindow = true)
        d.onPaused(isHost = true)
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK))
    }

    @Test
    fun `multi-window, a new screen in a new task inside the host's window is not seen - keep (known limit)`() {
        d.onPaused(isHost = true)
        d.onStarted(b, isHost = false, taskId = OTHER_TASK)
        assertFalse(d.onResumed(isHost = false, hostInMultiWindow = true))
        assertFalse(d.onStopped(host, isHost = true, isChangingConfigurations = false, taskId = HOST_TASK))
    }

    private companion object {
        const val HOST_TASK = 7
        const val OTHER_TASK = 8
    }
}
