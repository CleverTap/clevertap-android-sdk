package com.clevertap.android.sdk.inapp

import TestDispatchers
import com.clevertap.android.sdk.Logger
import io.mockk.mockk
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@ExperimentalCoroutinesApi
@RunWith(RobolectricTestRunner::class)
class AppLaunchInAppArbitratorTest {

    private val scheduler = TestCoroutineScheduler()
    private val dispatchers = TestDispatchers(scheduler)
    private val shown = mutableListOf<JSONObject>()

    // Mirrors EvaluationManager.sortByPriority: priority DESC, then ti ASC.
    private val sortByPriority: (List<JSONObject>) -> List<JSONObject> = { list ->
        list.sortedWith(
            compareByDescending<JSONObject> { it.optInt("priority", 1) }.thenBy { it.optString("ti") },
        )
    }

    private lateinit var arbitrator: AppLaunchInAppArbitrator

    @Before
    fun setUp() {
        shown.clear()
        arbitrator =
            AppLaunchInAppArbitrator(
                logger = mockk<Logger>(relaxed = true),
                logTag = "test",
                timeoutMs = 3000L,
                hardTeardownMs = 15000L,
                sortByPriority = sortByPriority,
                showWinner = { shown.add(it) },
                dispatchers = dispatchers,
            )
    }

    // Fire only the 3s show-timeout, leaving the window in its CLOSED-suppressing phase (the hard
    // backstop at 15s does NOT run).
    private fun fireShowTimeout() {
        scheduler.advanceTimeBy(3000L)
        scheduler.runCurrent()
    }

    private fun inApp(ti: String, priority: Int) = JSONObject().put("ti", ti).put("priority", priority)

    @Test
    fun `no window - winners are returned to caller unchanged`() {
        val winners = listOf(inApp("1", 1))
        assertEquals(winners, arbitrator.routeWinners(winners))
        assertTrue(shown.isEmpty()) // no window => arbitrator never shows; caller does
    }

    @Test
    fun `open window buffers both winners and shows the highest priority on completion`() {
        arbitrator.openWindow()
        assertTrue(arbitrator.routeWinners(listOf(inApp("100", 1))).isEmpty()) // /a1 buffered
        assertTrue(arbitrator.routeWinners(listOf(inApp("200", 5))).isEmpty()) // /content buffered

        arbitrator.onContentFetchComplete()

        assertEquals(1, shown.size)
        assertEquals("200", shown[0].optString("ti")) // priority 5 beats 1
    }

    @Test
    fun `equal priority merge resolves by earliest ti`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1)))
        arbitrator.routeWinners(listOf(inApp("200", 1)))
        arbitrator.onContentFetchComplete()

        assertEquals(1, shown.size)
        assertEquals("100", shown[0].optString("ti")) // lower ti wins the tie
    }

    @Test
    fun `timeout shows the a1 winner and then suppresses late content winners`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1))) // /a1 buffered

        fireShowTimeout() // fire the 3s show-timeout (window stays CLOSED)

        assertEquals(1, shown.size)
        assertEquals("100", shown[0].optString("ti"))

        // A /content winner arriving after the timeout is dropped, never shown as a second in-app.
        assertTrue(arbitrator.routeWinners(listOf(inApp("200", 9))).isEmpty())
        assertEquals(1, shown.size)
    }

    @Test
    fun `completion after timeout does not show a second in-app`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1)))
        fireShowTimeout()

        arbitrator.onContentFetchComplete() // tears down only; no second show

        assertEquals(1, shown.size)
    }

    @Test
    fun `hard backstop tears down the window even if completion never arrives`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1))) // /a1 buffered

        // No onContentFetchComplete() ever — simulate a skipped completion signal.
        scheduler.advanceUntilIdle() // runs show-timeout (3s) then the hard backstop (15s)

        assertEquals(1, shown.size) // /a1 winner shown by the show-timeout
        // Window has self-healed: a subsequent winner is passed through, not dropped.
        val next = listOf(inApp("300", 1))
        assertEquals(next, arbitrator.routeWinners(next)) // phase == null again → passthrough
    }

    @Test
    fun `completion with only the a1 winner falls back to showing it`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1)))

        arbitrator.onContentFetchComplete() // /content never produced a winner

        assertEquals(1, shown.size)
        assertEquals("100", shown[0].optString("ti"))
    }

    @Test
    fun `empty buffer at the show-timeout keeps the window open so a later winner still shows`() {
        arbitrator.openWindow()
        // No /a1 app-launch in-app to buffer (e.g. the winner only comes from /content).
        fireShowTimeout() // 3s timer fires with an empty buffer

        // A late /content winner arrives after the timeout; it must still be shown, not dropped.
        arbitrator.routeWinners(listOf(inApp("300", 50)))
        arbitrator.onContentFetchComplete()

        assertEquals(1, shown.size)
        assertEquals("300", shown[0].optString("ti"))
    }

    @Test
    fun `empty buffer at the show-timeout shows nothing until a winner actually arrives`() {
        arbitrator.openWindow()
        fireShowTimeout() // empty buffer -> stays open, nothing shown yet

        assertTrue(shown.isEmpty())
    }

    @Test
    fun `fast path close suppresses a later content winner without arbitrator showing`() {
        arbitrator.openWindow()

        arbitrator.closeForFastPath(inApp("100", 1)) // caller shows the /a1 winner itself

        assertTrue(arbitrator.routeWinners(listOf(inApp("200", 1))).isEmpty()) // content dropped
        assertTrue(shown.isEmpty()) // fast path shows via the caller, not the arbitrator

        arbitrator.onContentFetchComplete()
    }

    @Test
    fun `second openWindow is a no-op - first window survives`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1))) // buffered by the first window
        arbitrator.openWindow() // ignored — must NOT reset the buffer

        arbitrator.onContentFetchComplete() // shows the winner the first window buffered

        assertEquals(1, shown.size)
        assertEquals("100", shown[0].optString("ti"))
    }

    @Test
    fun `abandon drops the buffered winner without showing and self-heals`() {
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1))) // /a1 winner buffered

        arbitrator.abandon()

        assertTrue(shown.isEmpty()) // nothing shown
        val next = listOf(inApp("300", 1))
        assertEquals(next, arbitrator.routeWinners(next)) // passthrough again (phase == null)
    }

    @Test
    fun `completion after abandon does not show the dropped winner`() {
        // Models user switch: abandon() runs, then cancelAllResponseJobs fires completion.
        arbitrator.openWindow()
        arbitrator.routeWinners(listOf(inApp("100", 1)))

        arbitrator.abandon()
        arbitrator.onContentFetchComplete() // cancel-triggered completion — must be a no-op

        assertTrue(shown.isEmpty())
    }

    @Test
    fun `a throwing showWinner does not propagate and the window still tears down`() {
        val throwingArbitrator =
            AppLaunchInAppArbitrator(
                logger = mockk<Logger>(relaxed = true),
                logTag = "test",
                timeoutMs = 3000L,
                hardTeardownMs = 15000L,
                sortByPriority = sortByPriority,
                showWinner = { throw RuntimeException("boom") }, // SDK crash simulation
                dispatchers = dispatchers,
            )
        throwingArbitrator.openWindow()
        throwingArbitrator.routeWinners(listOf(inApp("100", 1)))

        // Without the guard this would surface as an uncaught coroutine exception (crash).
        scheduler.advanceUntilIdle()

        // No propagation, and the window self-healed rather than sticking.
        val next = listOf(inApp("300", 1))
        assertEquals(next, throwingArbitrator.routeWinners(next))
    }
}
