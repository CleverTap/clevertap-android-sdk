package com.clevertap.android.sdk.inapp.fragment

import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.InAppNotificationActivity
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppNotification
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
 * Runs each of the five native templates through the real path: the fragment is added to a real Activity and goes
 * through `onGetLayoutInflater`, `onCreateView` and `onViewCreated`. The title text size tells whether the font size is
 * capped.
 *
 * Before Android 10 (API 28 here) the cap is not applied, so the title keeps growing with the font size. From Android
 * 10 (API 33 here) the title stops growing at 200%.
 *
 * Cover, Interstitial and Half-Interstitial run in `InAppNotificationActivity`. Header and Footer run in the host app's
 * own screen: an AppCompat screen on Android 9, and a plain screen on Android 13, because Robolectric 4.9 cannot copy
 * an AppCompat theme there (a real Android 11 and Android 17 device were used for that case).
 */
@RunWith(RobolectricTestRunner::class)
class InAppTextScalingRealFlowTest {

    private enum class Template(val json: String, val titleId: Int, val inActivity: Boolean) {
        COVER("cover", R.id.cover_title, true),
        INTERSTITIAL("interstitial", R.id.interstitial_title, true),
        HALF_INTERSTITIAL("half-interstitial", R.id.half_interstitial_title, true),
        HEADER("header-template", R.id.header_title, false),
        FOOTER("footer-template", R.id.footer_title, false),
    }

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

    private fun inApp(template: Template): CTInAppNotification {
        val json =
            InAppFixtures.TYPE_HALF_INTERSTITIAL.replace(
                "\"type\": \"half-interstitial\"",
                "\"type\": \"${template.json}\"",
            )
        return CTInAppNotification(JSONObject(json), true).also {
            every { InAppController.getDisplayingInApp(it.campaignId) } returns it
        }
    }

    /** Shows the template at [fontScale] and returns its title view, or fails if the in-app has no view. */
    private fun titleAt(template: Template, fontScale: Float, androidSdk: Int): TextView {
        val notification = inApp(template)
        val fragment: CTInAppBaseFragment
        if (template.inActivity) {
            val intent =
                Intent(context, InAppNotificationActivity::class.java)
                    .putExtra(Constants.INAPP_ID_KEY, notification.campaignId)
                    .putExtra("config", config)
            val controller = Robolectric.buildActivity(InAppNotificationActivity::class.java, intent)
            // The font size has to be set before the Activity creates its fragment.
            val activity = controller.get()
            activity.applyFontScale(fontScale)
            controller.setup()
            fragment =
                activity.supportFragmentManager.fragments.filterIsInstance<CTInAppBaseFragment>().firstOrNull()
                    ?: error("${template.name}: no in-app fragment was added")
        } else {
            val host: FragmentActivity =
                if (androidSdk < 29) {
                    Robolectric.buildActivity(AppCompatTestActivity::class.java).setup().get()
                } else {
                    Robolectric.buildActivity(PlainTestActivity::class.java).setup().get()
                }
            host.applyFontScale(fontScale)
            fragment = if (template == Template.HEADER) CTInAppNativeHeaderFragment() else CTInAppNativeFooterFragment()
            assertTrue(
                CTInAppBaseFragment.showOnActivity(fragment, host, notification, config, "test"),
                "${template.name} did not show at font scale $fontScale",
            )
        }
        assertNotNull(fragment.view, "${template.name} has no view at font scale $fontScale")
        return fragment.requireView().findViewById(template.titleId)
    }

    private fun sizeAt(template: Template, fontScale: Float, androidSdk: Int) =
        titleAt(template, fontScale, androidSdk).textSize

    @Test
    @Config(sdk = [28])
    fun `on Android 9 every template shows at 250 percent`() {
        Template.values().forEach { assertNotNull(titleAt(it, 2.5f, 28)) }
    }

    @Test
    @Config(sdk = [28])
    fun `on Android 9 every template shows at the cap and at the default size`() {
        Template.values().forEach { template ->
            assertNotNull(titleAt(template, 2.0f, 28))
            assertNotNull(titleAt(template, 1.0f, 28))
        }
    }

    @Test
    @Config(sdk = [28])
    fun `on Android 9 the text is not capped, so it keeps growing above 200 percent`() {
        Template.values().forEach { template ->
            val atCap = sizeAt(template, 2.0f, 28)
            val above = sizeAt(template, 2.5f, 28)
            assertTrue(above > atCap, "${template.name}: $above should be bigger than $atCap")
        }
    }

    @Test
    @Config(sdk = [28])
    fun `on Android 9 the text still grows with the font size up to 200 percent`() {
        Template.values().forEach { template ->
            val normal = sizeAt(template, 1.0f, 28)
            val big = sizeAt(template, 2.0f, 28)
            assertTrue(big > normal, "${template.name}: $big should be bigger than $normal")
        }
    }

    @Test
    @Config(sdk = [33])
    fun `from Android 10 every template shows above the cap`() {
        Template.values().forEach { template ->
            assertNotNull(titleAt(template, 2.5f, 33))
            assertNotNull(titleAt(template, 4.0f, 33))
        }
    }

    @Test
    @Config(sdk = [33])
    fun `from Android 10 the text stops growing at 200 percent`() {
        Template.values().forEach { template ->
            val atCap = sizeAt(template, 2.0f, 33)
            assertEquals(atCap, sizeAt(template, 2.5f, 33), "${template.name} at 2.5")
            assertEquals(atCap, sizeAt(template, 4.0f, 33), "${template.name} at 4.0")
        }
    }

    @Test
    @Config(sdk = [33])
    fun `from Android 10 the text still grows with the font size up to 200 percent`() {
        Template.values().forEach { template ->
            val normal = sizeAt(template, 1.0f, 33)
            val big = sizeAt(template, 2.0f, 33)
            assertTrue(big > normal, "${template.name}: $big should be bigger than $normal")
        }
    }

    @Test
    @Config(sdk = [33])
    fun `when the instance turns font scaling off the text is not capped and keeps growing`() {
        config.setInAppFontScalingEnabled(false)
        Template.values().forEach { template ->
            val atTwo = sizeAt(template, 2.0f, 33)
            val atFour = sizeAt(template, 4.0f, 33)
            assertTrue(atFour > atTwo, "${template.name}: $atFour should be bigger than $atTwo")
        }
    }

    @Test
    @Config(sdk = [33])
    fun `when the instance turns font scaling off the line limits of the layout are kept`() {
        config.setInAppFontScalingEnabled(false)
        Template.values().forEach { template ->
            val atDefault = titleAt(template, 1.0f, 33).maxLines
            val atTwo = titleAt(template, 2.0f, 33).maxLines
            assertEquals(atDefault, atTwo, "${template.name}: the max lines of the title must not change")
        }
    }

    @Test
    @Config(sdk = [33])
    fun `when the instance keeps font scaling on the line limits of the title are removed above 100 percent`() {
        // Interstitial has a one-line title at 100% in its layout, so it shows that the limit is lifted.
        val atDefault = titleAt(Template.INTERSTITIAL, 1.0f, 33).maxLines
        val atTwo = titleAt(Template.INTERSTITIAL, 2.0f, 33).maxLines
        assertTrue(atTwo > atDefault, "max lines $atTwo should be bigger than $atDefault")
    }
}
