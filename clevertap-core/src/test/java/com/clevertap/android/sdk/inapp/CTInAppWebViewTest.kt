package com.clevertap.android.sdk.inapp

import android.content.res.Configuration
import com.clevertap.android.sdk.CTWebInterface
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The in-app WebView must never read the phone's files or content providers. These settings are locked on construction,
 * so they hold for JavaScript-off campaigns too, and they stay locked when JavaScript is switched on for a campaign
 * that needs it.
 */
@RunWith(RobolectricTestRunner::class)
class CTInAppWebViewTest : BaseTestCase() {

    private fun newWebView(fontScaling: Boolean = true) =
        CTInAppWebView(appCtx, 0, 0, 100, 100, fontScalingEnabled = fontScaling)

    @Test
    fun `local access is off on construction, before any javascript decision`() {
        val settings = newWebView().settings

        assertFalse(settings.javaScriptEnabled)
        assertFalse(settings.allowContentAccess)
        assertFalse(settings.allowFileAccess)
        @Suppress("DEPRECATION") assertFalse(settings.allowFileAccessFromFileURLs)
        assertFalse(settings.javaScriptCanOpenWindowsAutomatically)
    }

    @Test
    fun `enabling javascript keeps local access off`() {
        val webView = newWebView()

        webView.setJavaScriptInterface(mockk<CTWebInterface>(relaxed = true))

        val settings = webView.settings
        assertTrue(settings.javaScriptEnabled)
        assertFalse(settings.allowContentAccess)
        assertFalse(settings.allowFileAccess)
        @Suppress("DEPRECATION") assertFalse(settings.allowFileAccessFromFileURLs)
        assertFalse(settings.javaScriptCanOpenWindowsAutomatically)
    }

    @Test
    fun `text zoom stays at 100 whatever the font size is`() {
        setFontScale(2.0f)

        assertEquals(100, newWebView().settings.textZoom)
    }

    @Test
    fun `the page is loaded as before at the default font size`() {
        setFontScale(1.0f)
        val webView = newWebView()

        webView.loadInAppHtml("<html><head></head><body>hi</body></html>")

        val loaded = shadowOf(webView).lastLoadDataWithBaseURL.data
        assertTrue(loaded.contains("<head><style>body{"))
        assertFalse(loaded.contains("--ct-font-scale"))
    }

    @Test
    fun `font scaling follows the value the in-app passes in`() {
        assertTrue(newWebView(fontScaling = true).fontScalingEnabled)
        assertFalse(newWebView(fontScaling = false).fontScalingEnabled)
    }

    @Test
    fun `the page is loaded as before at a bigger font size when font scaling is off`() {
        setFontScale(2.0f)
        val webView = newWebView(fontScaling = false)

        webView.loadInAppHtml("<html><head></head><body>hi</body></html>")

        val loaded = shadowOf(webView).lastLoadDataWithBaseURL.data
        assertTrue(loaded.contains("<head><style>body{"))
        assertFalse(loaded.contains("--ct-font-scale"))
        assertFalse(loaded.contains("font-size"))
        assertEquals(100, webView.settings.textZoom)
    }

    @Test
    fun `the font scale code is not called when font scaling is off`() {
        setFontScale(2.0f)
        mockkObject(InAppWebFontScale)
        try {
            newWebView(fontScaling = false).loadInAppHtml("<html><head></head><body>hi</body></html>")

            verify(exactly = 0) { InAppWebFontScale.addTo(any(), any()) }
        } finally {
            unmockkObject(InAppWebFontScale)
        }
    }

    @Test
    fun `the font scale code is not called at the default font size`() {
        setFontScale(1.0f)
        mockkObject(InAppWebFontScale)
        try {
            newWebView().loadInAppHtml("<html><head></head><body>hi</body></html>")

            verify(exactly = 0) { InAppWebFontScale.addTo(any(), any()) }
        } finally {
            unmockkObject(InAppWebFontScale)
        }
    }

    @Test
    fun `the font scale is added to the page when the font size is bigger`() {
        setFontScale(1.5f)
        val webView = newWebView()

        webView.loadInAppHtml("<html><head></head><body>hi</body></html>")

        val loaded = shadowOf(webView).lastLoadDataWithBaseURL.data
        assertTrue(loaded.contains("--ct-font-scale:1.5"))
        assertTrue(loaded.contains("html{font-size:150%}"))
    }

    @Test
    fun `the font scale still reaches a page whose head tag is not plain`() {
        setFontScale(1.5f)
        val webView = newWebView()
        val pages =
            listOf(
                "<html><HEAD></HEAD><body>hi</body></html>" to "<HEAD><style>:root",
                "<html><head lang=\"en\"></head><body>hi</body></html>" to "<head lang=\"en\"><style>:root",
                "<html><body>hi</body></html>" to "<html><style>:root",
                "<p>hi</p>" to "<style>:root",
            )
        for ((html, expected) in pages) {
            webView.loadInAppHtml(html)
            val loaded = shadowOf(webView).lastLoadDataWithBaseURL.data
            assertTrue(loaded.contains(expected), "$html -> $loaded")
            assertTrue(loaded.contains("html{font-size:150%}"))
            assertFalse(loaded.contains("body{width"), "body style stays as before")
        }
    }

    @Test
    fun `the font scale skips a head tag that is only written inside a comment`() {
        setFontScale(1.5f)
        val webView = newWebView()
        val pages =
            listOf(
                "<!-- <head> --><HEAD lang=\"en\"><title>t</title></HEAD><body>hi</body>",
                "<html><!-- <head> --><head><title>t</title></head><body>hi</body></html>",
            )
        for (html in pages) {
            webView.loadInAppHtml(html)
            val loaded = shadowOf(webView).lastLoadDataWithBaseURL.data
            val fontStyleAt = loaded.indexOf("--ct-font-scale")
            assertTrue(fontStyleAt > loaded.indexOf("-->"), "the font style must be outside the comment: $loaded")
            assertTrue(loaded.contains("<title>t</title>"))
        }
    }

    @Test
    fun `a page without a plain head is left alone at the default font size`() {
        setFontScale(1.0f)
        val webView = newWebView()
        webView.loadInAppHtml("<html><HEAD></HEAD><body>hi</body></html>")
        assertEquals(
            "<html><HEAD></HEAD><body>hi</body></html>",
            shadowOf(webView).lastLoadDataWithBaseURL.data,
        )
    }

    private fun setFontScale(scale: Float) {
        val config = Configuration(appCtx.resources.configuration).apply { fontScale = scale }
        @Suppress("DEPRECATION") appCtx.resources.updateConfiguration(config, appCtx.resources.displayMetrics)
    }
}
