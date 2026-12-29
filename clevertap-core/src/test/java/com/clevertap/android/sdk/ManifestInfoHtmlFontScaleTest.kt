package com.clevertap.android.sdk

import android.os.Bundle
import com.clevertap.android.shared.test.BaseTestCase
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** The HTML font scaling flag is read from the manifest, and it is off when the app does not set it. */
class ManifestInfoHtmlFontScaleTest : BaseTestCase() {

    @Before
    override fun setUp() {
        super.setUp()
        resetManifestInfo()
    }

    @After
    fun tearDown() {
        // The metadata is put back and the cached ManifestInfo is dropped, so other tests read a clean manifest.
        metaData().remove(FLAG)
        resetManifestInfo()
    }

    @Test
    fun `font scaling is off when the manifest does not have the flag`() {
        assertFalse(ManifestInfo.getInstance(appCtx).isHtmlFontScalingEnabled)
    }

    @Test
    fun `the constructor of version 9_0_1 with 24 parameters still exists for libraries built against it`() {
        assertTrue(ManifestInfo::class.java.constructors.any { it.parameterCount == 24 })
    }

    @Test
    fun `font scaling is on when the flag is 1`() {
        metaData().putString(FLAG, "1")

        assertTrue(ManifestInfo.getInstance(appCtx).isHtmlFontScalingEnabled)
    }

    @Test
    fun `font scaling stays off when the flag is 0`() {
        metaData().putString(FLAG, "0")

        assertFalse(ManifestInfo.getInstance(appCtx).isHtmlFontScalingEnabled)
    }

    private fun metaData(): Bundle {
        val info = shadowOf(appCtx.packageManager).getInternalMutablePackageInfo(appCtx.packageName).applicationInfo!!
        if (info.metaData == null) {
            info.metaData = Bundle()
        }
        return info.metaData
    }

    private fun resetManifestInfo() {
        ManifestInfo::class.java.getDeclaredField("instance").apply {
            isAccessible = true
            set(null, null)
        }
    }

    private companion object {
        const val FLAG = "CLEVERTAP_INAPP_HTML_FONT_SCALE_ENABLED"
    }
}
