package com.clevertap.android.sdk.inapp

import android.content.res.Configuration
import com.clevertap.android.shared.test.BaseTestCase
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
    fun `the real font scale of the app is not changed`() {
        val before = appCtx.resources.configuration.fontScale

        InAppWebFontScale.rootScale(appCtx, 4.0f, sdkInt = 34)

        assertEquals(before, appCtx.resources.configuration.fontScale)
    }

    @Test
    fun `nothing is added at the default font size even from the context`() {
        assertEquals("", InAppWebFontScale.styleFor(appCtx))
    }
}
