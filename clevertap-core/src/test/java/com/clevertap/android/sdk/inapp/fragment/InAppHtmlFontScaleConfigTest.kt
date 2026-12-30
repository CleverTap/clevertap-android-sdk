package com.clevertap.android.sdk.inapp.fragment

import android.content.Context
import android.content.Intent
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.InAppNotificationActivity
import com.clevertap.android.sdk.inapp.CTInAppNotification
import com.clevertap.android.sdk.inapp.CTInAppWebView
import com.clevertap.android.sdk.inapp.InAppController
import com.clevertap.android.sdk.inapp.InAppFixtures
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
 * The font scaling flag of the instance (`CleverTapInstanceConfig.isInAppFontScalingEnabled`) reaches the WebView of
 * the HTML in-apps. A full-screen HTML in-app (cover) runs in `InAppNotificationActivity` and a partial one (header)
 * runs in the host app's own screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class InAppHtmlFontScaleConfigTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val config = CleverTapInstanceConfig.createInstance(context, "TEST", "TEST")!!

    @Before
    fun setUp() {
        mockkObject(InAppController.Companion)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun inApp(json: String): CTInAppNotification =
        CTInAppNotification(JSONObject(json), true).also {
            every { InAppController.getDisplayingInApp(it.campaignId) } returns it
        }

    private fun coverWebView(): CTInAppWebView {
        // The fixture is placed at the bottom ("b"). A full-size HTML in-app is a cover only at position "c".
        val notification = inApp(InAppFixtures.TYPE_ADVANCED_BUILDER_COVER.replace("\"pos\": \"b\"", "\"pos\": \"c\""))
        val intent =
            Intent(context, InAppNotificationActivity::class.java)
                .putExtra(Constants.INAPP_ID_KEY, notification.campaignId)
                .putExtra("config", config)
        val activity = Robolectric.buildActivity(InAppNotificationActivity::class.java, intent).setup().get()
        val fragment =
            activity.supportFragmentManager.fragments.filterIsInstance<CTInAppBaseFragment>().firstOrNull()
                ?: error("no HTML cover fragment was added")
        return webViewOf(fragment)
    }

    private fun headerWebView(): CTInAppWebView {
        val notification = inApp(InAppFixtures.TYPE_ADVANCED_BUILDER_HEADER)
        val host: FragmentActivity = Robolectric.buildActivity(PlainTestActivity::class.java).setup().get()
        val fragment = CTInAppHtmlHeaderFragment()
        assertTrue(CTInAppBaseFragment.showOnActivity(fragment, host, notification, config, "test"))
        return webViewOf(fragment)
    }

    /** The WebView is a protected field of the HTML base fragments, so it is read by reflection. */
    private fun webViewOf(fragment: CTInAppBaseFragment): CTInAppWebView {
        assertNotNull(fragment.view, "the HTML in-app has no view")
        var type: Class<*>? = fragment.javaClass
        while (type != null) {
            val field = type.declaredFields.firstOrNull { it.name == "webView" }
            if (field != null) {
                field.isAccessible = true
                return field.get(fragment) as CTInAppWebView
            }
            type = type.superclass
        }
        error("no webView field on ${fragment.javaClass.simpleName}")
    }

    @Test
    fun `a full-screen HTML in-app follows the font size by default`() {
        assertEquals(true, coverWebView().fontScalingEnabled)
    }

    @Test
    fun `a full-screen HTML in-app keeps its size when the instance turns font scaling off`() {
        config.setInAppFontScalingEnabled(false)

        assertEquals(false, coverWebView().fontScalingEnabled)
    }

    @Test
    fun `a partial HTML in-app follows the font size by default`() {
        assertEquals(true, headerWebView().fontScalingEnabled)
    }

    @Test
    fun `a partial HTML in-app keeps its size when the instance turns font scaling off`() {
        config.setInAppFontScalingEnabled(false)

        assertEquals(false, headerWebView().fontScalingEnabled)
    }
}
