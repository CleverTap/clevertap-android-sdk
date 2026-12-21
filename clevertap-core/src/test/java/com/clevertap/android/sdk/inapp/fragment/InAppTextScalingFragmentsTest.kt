package com.clevertap.android.sdk.inapp.fragment

import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks which in-app fragments take part in text scaling. A fragment that loses its `scalesNativeText` override would
 * stop scaling and no other test would notice, because those call [InAppTextScaling] directly.
 */
@RunWith(RobolectricTestRunner::class)
class InAppTextScalingFragmentsTest {

    /** `scalesNativeText` is protected, so it is read through its getter. */
    private fun scalesNativeText(fragment: CTInAppBaseFragment): Boolean {
        val getter =
            generateSequence<Class<*>>(fragment.javaClass) { it.superclass }
                .mapNotNull { type -> type.declaredMethods.firstOrNull { it.name == "getScalesNativeText" } }
                .first()
        getter.isAccessible = true
        return getter.invoke(fragment) as Boolean
    }

    @Test
    fun `the five native templates scale their text`() {
        val nativeTemplates =
            mapOf(
                "cover" to CTInAppNativeCoverFragment(),
                "interstitial" to CTInAppNativeInterstitialFragment(),
                "half interstitial" to CTInAppNativeHalfInterstitialFragment(),
                "header" to CTInAppNativeHeaderFragment(),
                "footer" to CTInAppNativeFooterFragment(),
            )
        nativeTemplates.forEach { (name, fragment) -> assertEquals(true, scalesNativeText(fragment), name) }
    }

    @Test
    fun `html in-apps do not use the native text scaling`() {
        val htmlTemplates =
            mapOf(
                "cover" to CTInAppHtmlCoverFragment(),
                "interstitial" to CTInAppHtmlInterstitialFragment(),
                "half interstitial" to CTInAppHtmlHalfInterstitialFragment(),
                "header" to CTInAppHtmlHeaderFragment(),
                "footer" to CTInAppHtmlFooterFragment(),
            )
        htmlTemplates.forEach { (name, fragment) -> assertEquals(false, scalesNativeText(fragment), name) }
    }

    @Test
    fun `image-only in-apps do not use the native text scaling`() {
        val imageTemplates =
            mapOf(
                "cover image" to CTInAppNativeCoverImageFragment(),
                "interstitial image" to CTInAppNativeInterstitialImageFragment(),
                "half interstitial image" to CTInAppNativeHalfInterstitialImageFragment(),
            )
        imageTemplates.forEach { (name, fragment) -> assertEquals(false, scalesNativeText(fragment), name) }
    }
}
