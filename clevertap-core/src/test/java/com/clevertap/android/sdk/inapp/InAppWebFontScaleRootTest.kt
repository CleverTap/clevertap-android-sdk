package com.clevertap.android.sdk.inapp

import android.content.Context
import android.content.res.Configuration
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Before Android 14 the page root grows by the font scale. From Android 14 the system is asked how big 16sp gets. The
 * real curve of the system is checked on a device, because Robolectric here only goes up to Android 13.
 */
@RunWith(RobolectricTestRunner::class)
class InAppWebFontScaleRootTest : BaseTestCase() {

    @Test
    fun `before Android 14 the root grows by the font scale`() {
        assertEquals(1.5f, InAppWebFontScale.rootScale(appCtx, 1.5f, sdkInt = 33))
    }

    @Test
    fun `before Android 14 the root is capped at 200 percent`() {
        assertEquals(2.0f, InAppWebFontScale.rootScale(appCtx, 4.0f, sdkInt = 33))
    }

    @Test
    fun `on Android 14 the system is asked with the font scale capped at 200 percent`() {
        val context = spyk(appCtx)

        val scale = InAppWebFontScale.rootScale(context, 4.0f, sdkInt = 34)

        verify { context.createConfigurationContext(match<Configuration> { it.fontScale == 2.0f }) }
        assertTrue(scale > 1.0f && scale <= 2.0f, "root scale $scale")
    }

    @Test
    fun `on Android 14 a font scale below the cap is passed on as it is`() {
        val context = spyk(appCtx)

        InAppWebFontScale.rootScale(context, 1.5f, sdkInt = 34)

        verify { context.createConfigurationContext(match<Configuration> { it.fontScale == 1.5f }) }
    }

    @Test
    fun `on Android 14 no new context is built when the font scale is not capped`() {
        val atOnePointFive =
            appCtx.createConfigurationContext(Configuration(appCtx.resources.configuration).apply { fontScale = 1.5f })
        val context = spyk(atOnePointFive)

        InAppWebFontScale.rootScale(context, 1.5f, sdkInt = 34)

        verify(exactly = 0) { context.createConfigurationContext(any()) }
    }

    @Test
    fun `the real font scale of the app is not changed`() {
        val before = appCtx.resources.configuration.fontScale

        InAppWebFontScale.rootScale(appCtx, 4.0f, sdkInt = 34)

        assertEquals(before, appCtx.resources.configuration.fontScale)
    }

    @Test
    fun `nothing is added at the default font size even from the context`() {
        assertEquals("", InAppWebFontScale.styleFor(appCtx))
    }

    @Test
    fun `nothing is added when the font size is smaller than the default`() {
        setFontScale(0.85f)

        assertEquals("", InAppWebFontScale.styleFor(appCtx))
    }

    @Test
    fun `the style from the context follows the font scale of the phone`() {
        setFontScale(1.5f)

        val style = InAppWebFontScale.styleFor(appCtx)

        assertTrue(style.contains("html{font-size:150%}"), style)
        assertTrue(style.contains("--ct-font-scale:1.5"), style)
    }

    @Test
    fun `the style from the context is capped at 200 percent`() {
        setFontScale(4.0f)

        assertTrue(InAppWebFontScale.styleFor(appCtx).contains("html{font-size:200%}"))
    }

    @Test
    fun `the page is drawn as before when the context cannot give its resources`() {
        val context = mockk<Context>()
        every { context.resources } throws RuntimeException("resources are gone")

        assertEquals("", InAppWebFontScale.styleFor(context))
    }

    private fun setFontScale(scale: Float) {
        val config = Configuration(appCtx.resources.configuration).apply { fontScale = scale }
        @Suppress("DEPRECATION") appCtx.resources.updateConfiguration(config, appCtx.resources.displayMetrics)
    }
}
