package com.clevertap.android.sdk.inapp.pipsdk

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import com.clevertap.android.sdk.inapp.images.FileResourceProvider
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPCompactView
import com.clevertap.android.sdk.inapp.pipsdk.internal.view.PIPRootContainer
import io.mockk.every
import io.mockk.mockk
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * The real [PIPManager] with real Activity lifecycle callbacks: what "close on page switch" (`closeOnPageSwitch`) does
 * to a live PIP, and that nothing changes when the campaign leaves it off.
 */
@RunWith(RobolectricTestRunner::class)
class PIPManagerPageSwitchTest {

    private val events = mutableListOf<String>()
    private val callbacks =
        object : PIPCallbacks {
            override fun onShow() {
                events += "show"
            }

            override fun onPageSwitchDismiss() {
                events += "pageSwitch"
            }

            override fun onClose() {
                events += "close"
            }
        }

    // A cached image is ready at once, so the PIP shows without network or threads.
    private val provider =
        mockk<FileResourceProvider>(relaxed = true) {
            every { cachedInAppImageV1(any()) } returns Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        }
    private val manager = PIPManager { provider }

    private fun config(closeOnPageSwitch: Boolean) =
        PIPConfig(
            mediaUrl = "https://example.com/a.png",
            mediaType = PIPMediaType.IMAGE,
            closeOnPageSwitch = closeOnPageSwitch,
            callbacks = callbacks,
        )

    private fun screen(): ActivityController<Activity> = Robolectric.buildActivity(Activity::class.java).setup()

    private fun advanceBy(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Shows the PIP on [host] and lets the entry animation finish, so onShow (the Viewed event) fires. */
    private fun showOn(host: ActivityController<Activity>, closeOnPageSwitch: Boolean = true) {
        manager.show(host.get(), config(closeOnPageSwitch))
        advanceBy(1_000)
        assertEquals(listOf("show"), events, "control: the PIP really showed")
    }

    /** A → B: what Android does when a screen starts another one. */
    private fun openNewScreenFrom(a: ActivityController<Activity>): ActivityController<Activity> {
        a.pause()
        val b = screen()
        a.stop()
        return b
    }

    /**
     * Runs [action] in the middle of the PIP's 300 ms entry fade, then lets everything finish. Checks that the fade is
     * really running at that moment (alpha strictly between 0 and 1), so the test cannot pass by acting too early or
     * too late.
     */
    private fun midEntryAnimation(host: ActivityController<Activity>, action: () -> Unit) {
        var alphaAtAction = -1f
        Handler(Looper.getMainLooper())
            .postDelayed(
                {
                    alphaAtAction = compactView(host)?.alpha ?: -1f
                    action()
                },
                MID_ENTRY_ANIMATION_MS,
            )
        advanceBy(1_000)
        assertTrue(alphaAtAction > 0f && alphaAtAction < 1f, "control: fade was mid-way, alpha=$alphaAtAction")
    }

    private fun compactView(host: ActivityController<Activity>): PIPCompactView? {
        val content = host.get().findViewById<ViewGroup>(android.R.id.content)
        val root = (0 until content.childCount).map { content.getChildAt(it) }.firstOrNull { it is PIPRootContainer }
        return (root as? ViewGroup)?.let { r ->
            (0 until r.childCount).map { r.getChildAt(it) }.firstOrNull { it is PIPCompactView }
        } as? PIPCompactView
    }

    /** The Activity callbacks registered on the app, called directly so the main thread does not run in between. */
    @Suppress("UNCHECKED_CAST")
    private fun lifecycle(host: ActivityController<Activity>): List<Application.ActivityLifecycleCallbacks> {
        val field =
            Application::class.java.getDeclaredField("mActivityLifecycleCallbacks").apply { isAccessible = true }
        return (field.get(host.get().application) as List<Application.ActivityLifecycleCallbacks>).toList()
    }

    private fun pipAttachedTo(a: ActivityController<Activity>): Boolean {
        val content = a.get().findViewById<ViewGroup>(android.R.id.content)
        return (0 until content.childCount).any { content.getChildAt(it) is PIPRootContainer }
    }

    @Test
    fun `option on - A to B closes a shown PIP with the page-switch click, then the dismiss`() {
        val a = screen()
        showOn(a)
        openNewScreenFrom(a)
        assertEquals(listOf("show", "pageSwitch", "close"), events)
        assertFalse(manager.isVisible())
        assertFalse(pipAttachedTo(a), "removed at once, no exit animation")
    }

    @Test
    fun `option on - leaving while the PIP is still appearing closes it silently, and no Viewed comes later`() {
        val a = screen()
        val b = screen() // the next screen, already created
        manager.show(a.get(), config(closeOnPageSwitch = true))
        var atSwitch = emptyList<String>()
        midEntryAnimation(a) {
            // A -> B while the entry animation runs
            lifecycle(a).forEach { it.onActivityPaused(a.get()) }
            lifecycle(a).forEach { it.onActivityResumed(b.get()) }
            atSwitch = events.toList()
        }
        assertEquals(listOf("close"), atSwitch, "no click: the user never saw it; onClose still frees the in-app slot")
        assertEquals(listOf("close"), events, "the animation that finished later must not report a Viewed")
        assertFalse(manager.isVisible())
    }

    @Test
    fun `Back out of the app while the PIP is still appearing - no Viewed afterwards (any option)`() {
        val a = screen()
        manager.show(a.get(), config(closeOnPageSwitch = false))
        midEntryAnimation(a) { lifecycle(a).forEach { it.onActivityDestroyed(a.get()) } } // finishing, not rotating
        assertEquals(listOf("close"), events)
    }

    @Test
    fun `a new PIP replacing one that is still appearing - only the new one reports shown`() {
        val a = screen()
        manager.show(a.get(), config(closeOnPageSwitch = false))
        midEntryAnimation(a) { manager.show(a.get(), config(closeOnPageSwitch = false)) }
        assertEquals(listOf("show"), events, "one Viewed, from the new PIP only")
    }

    @Test
    fun `option off (default) - A to B keeps the PIP exactly as today`() {
        val a = screen()
        showOn(a, closeOnPageSwitch = false)
        openNewScreenFrom(a)
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
        assertTrue(pipAttachedTo(a))
    }

    @Test
    fun `option on - Home and back keeps the PIP`() {
        val a = screen()
        showOn(a)
        a.pause().stop() // Home
        a.restart().start().resume() // back to the app
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
    }

    /**
     * Rotation re-creates the host as a new Activity instance. `PIPManager.onActivityStarted` must re-attach the PIP to
     * it before telling the detector, so the new instance counts as the host. With the order swapped, the new instance
     * would be tracked as "another screen" that covers the host, and Home would close the PIP with a wrong page-switch
     * click.
     */
    @Test
    fun `option on - rotation, then Home, keeps the PIP (the re-created screen is the host)`() {
        val a = screen()
        showOn(a)
        val before = a.get()
        a.recreate() // rotation
        assertTrue(a.get() !== before, "control: the screen really was re-created")
        assertTrue(pipAttachedTo(a), "control: the PIP re-attached to the re-created screen")
        a.pause().stop() // Home
        assertEquals(listOf("show"), events)
        assertTrue(manager.isVisible())
        assertTrue(pipAttachedTo(a))
    }

    @Test
    fun `option on - Back from the PIP screen to the previous screen is a page switch`() {
        val a = screen()
        val b = openNewScreenFrom(a)
        showOn(b)
        b.pause() // Back pressed on B
        a.restart().start().resume()
        assertEquals(listOf("show", "pageSwitch", "close"), events)
    }

    @Test
    fun `option on - Back out of the app (no screen below) closes silently, as today`() {
        val a = screen()
        showOn(a)
        a.pause().stop().destroy()
        assertEquals(listOf("show", "close"), events, "same as without the option: session clean-up")
    }

    @Test
    fun `option on - a see-through screen that only pauses the host is a page switch`() {
        val a = screen()
        showOn(a)
        a.pause()
        screen() // dialog-style Activity: the host is never stopped
        assertEquals(listOf("show", "pageSwitch", "close"), events)
    }

    @Test
    fun `option on - another screen of a different class also counts`() {
        val a = screen()
        showOn(a)
        a.pause()
        Robolectric.buildActivity(OtherActivity::class.java).setup()
        a.stop()
        assertEquals(listOf("show", "pageSwitch", "close"), events)
    }

    @Test
    @Config(sdk = [33]) // multi-window needs Android 7+; the core tests' default SDK is older
    fun `option on - rule 2 decides from window areas, with no getTaskId call to the system process`() {
        TaskIdCountingActivity.calls = 0
        val a = Robolectric.buildActivity(TaskIdCountingActivity::class.java).setup()
        manager.show(a.get(), config(closeOnPageSwitch = true))
        advanceBy(1_000)
        shadowOf(a.get()).setInMultiWindowMode(true) // rule 1 is off: only rule 2 can close it
        a.pause()
        Robolectric.buildActivity(TaskIdCountingActivity::class.java).setup() // new screen over the host, same window
        assertEquals(listOf("show"), events, "control: rule 1 did not close it")
        a.stop()
        assertEquals(listOf("show", "pageSwitch", "close"), events, "rule 2: the new screen's window covers the host")
        assertEquals(0, TaskIdCountingActivity.calls, "screen starts and the decision used no getTaskId() system call")
    }

    /** Counts calls to [getTaskId], which asks the system process (a binder call on the main thread). */
    class TaskIdCountingActivity : Activity() {
        override fun getTaskId(): Int {
            calls++
            return super.getTaskId()
        }

        companion object {
            var calls = 0
        }
    }

    class OtherActivity : Activity()

    private companion object {
        /** Inside the default 300 ms entry fade: started, not finished. */
        const val MID_ENTRY_ANIMATION_MS = 150L
    }
}
