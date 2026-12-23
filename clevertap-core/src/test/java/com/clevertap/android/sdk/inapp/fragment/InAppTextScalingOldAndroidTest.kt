package com.clevertap.android.sdk.inapp.fragment

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppNotification
import com.clevertap.android.sdk.inapp.InAppController
import com.clevertap.android.sdk.inapp.InAppFixtures
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Header and Footer in-apps are inflated inside the host app's own screen, with the capped inflater. Before Android 10
 * a theme cannot be copied to a context that has its own resources, so the app's own theme attributes get lost and the
 * layout cannot be inflated.
 */
@RunWith(RobolectricTestRunner::class)
class InAppTextScalingOldAndroidTest {

    private fun inflateHeaderAt(fontScale: Float): View? {
        val activity = Robolectric.buildActivity(AppCompatTestActivity::class.java).setup().get()
        activity.applyFontScale(fontScale)
        val inflater = InAppTextScaling.withCappedFontScale(activity.layoutInflater)
        return inflater.inflate(R.layout.inapp_header, null, false)
    }

    @Test
    @Config(sdk = [28])
    fun `the header can be inflated on Android 9 above the cap`() {
        assertNotNull(inflateHeaderAt(2.5f))
    }

    @Test
    @Config(sdk = [28])
    fun `before Android 10 the inflater is left as it is above the cap`() {
        val activity = Robolectric.buildActivity(AppCompatTestActivity::class.java).setup().get()
        activity.applyFontScale(2.5f)

        val inflater = activity.layoutInflater

        assertSame(inflater, InAppTextScaling.withCappedFontScale(inflater))
    }

    @Test
    @Config(sdk = [28])
    fun `the header can be inflated on Android 9 within the cap`() {
        assertNotNull(inflateHeaderAt(2.0f))
    }

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        mockkObject(InAppController.Companion)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun activityAt(fontScale: Float): AppCompatActivity {
        val activity = Robolectric.buildActivity(AppCompatTestActivity::class.java).setup().get()
        activity.applyFontScale(fontScale)
        return activity
    }

    /** The in-app goes through the real path: showOnActivity, onGetLayoutInflater, onCreateView and onViewCreated. */
    private fun show(fragment: CTInAppBaseFragment, type: String, activity: AppCompatActivity): Boolean {
        val json =
            InAppFixtures.TYPE_HALF_INTERSTITIAL.replace("\"type\": \"half-interstitial\"", "\"type\": \"$type\"")
        val inApp = CTInAppNotification(JSONObject(json), true)
        every { InAppController.getDisplayingInApp(inApp.campaignId) } returns inApp
        val config = CleverTapInstanceConfig.createInstance(context, "TEST", "TEST")!!
        return CTInAppBaseFragment.showOnActivity(fragment, activity, inApp, config, "test")
    }

    @Test
    @Config(sdk = [28])
    fun `a header shows in an AppCompat screen on Android 9 above the cap`() {
        val fragment = CTInAppNativeHeaderFragment()

        assertTrue(show(fragment, "header-template", activityAt(2.5f)))

        assertNotNull(fragment.view)
        assertEquals("Hi from half inter", fragment.requireView().findViewById<TextView>(R.id.header_title).text)
    }

    @Test
    @Config(sdk = [28])
    fun `a footer shows in an AppCompat screen on Android 9 above the cap`() {
        val fragment = CTInAppNativeFooterFragment()

        assertTrue(show(fragment, "footer-template", activityAt(2.5f)))

        assertNotNull(fragment.view)
    }

    @Test
    @Config(sdk = [28])
    fun `a header shows on Android 9 at the cap and at the default font size`() {
        listOf(2.0f, 1.0f).forEach { scale ->
            val fragment = CTInAppNativeHeaderFragment()
            assertTrue(show(fragment, "header-template", activityAt(scale)), "font scale $scale")
            assertNotNull(fragment.view, "font scale $scale")
        }
    }

    @Test
    @Config(sdk = [28])
    fun `the host screen can be paused and resumed after a header was shown above the cap`() {
        val controller = Robolectric.buildActivity(AppCompatTestActivity::class.java).setup()
        val activity = controller.get()
        activity.applyFontScale(2.5f)
        assertTrue(show(CTInAppNativeHeaderFragment(), "header-template", activity))

        controller.pause().stop().start().resume()
    }

    @Test
    @Config(sdk = [29])
    fun `on Android 10 the inflater is capped above 200 percent`() {
        val activity = activityAt(2.5f)

        val inflater = activity.layoutInflater

        assertNotSame(inflater, InAppTextScaling.withCappedFontScale(inflater))
    }

    @Test
    @Config(sdk = [29])
    fun `on Android 10 the inflater is left as it is within the cap`() {
        val activity = activityAt(2.0f)

        val inflater = activity.layoutInflater

        assertSame(inflater, InAppTextScaling.withCappedFontScale(inflater))
    }
}
