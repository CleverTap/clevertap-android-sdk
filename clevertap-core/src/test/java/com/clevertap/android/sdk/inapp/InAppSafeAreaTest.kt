package com.clevertap.android.sdk.inapp

import android.os.Parcel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class InAppSafeAreaTest {

    // region SafeAreaMode.fromWireValue

    @Test
    fun `each wire value maps to its mode`() {
        assertEquals(SafeAreaMode.CONTENT, SafeAreaMode.fromWireValue("content"))
        assertEquals(SafeAreaMode.FULL, SafeAreaMode.fromWireValue("full"))
        assertEquals(SafeAreaMode.NONE, SafeAreaMode.fromWireValue("none"))
    }

    @Test
    fun `wire value is matched ignoring case and surrounding spaces`() {
        assertEquals(SafeAreaMode.FULL, SafeAreaMode.fromWireValue(" FULL "))
    }

    @Test
    fun `missing empty or unknown wire value falls back to content`() {
        assertEquals(SafeAreaMode.CONTENT, SafeAreaMode.fromWireValue(null))
        assertEquals(SafeAreaMode.CONTENT, SafeAreaMode.fromWireValue(""))
        assertEquals(SafeAreaMode.CONTENT, SafeAreaMode.fromWireValue("edge"))
    }

    @Test
    fun `only none keeps the in-app inside the safe area`() {
        assertTrue(SafeAreaMode.CONTENT.drawsEdgeToEdge)
        assertTrue(SafeAreaMode.FULL.drawsEdgeToEdge)
        assertFalse(SafeAreaMode.NONE.drawsEdgeToEdge)
    }

    // endregion

    // region CTInAppNotification.safeAreaMode

    @Test
    fun `full-screen advanced builder in-app without the key defaults to content`() {
        val notification = CTInAppNotification(customHtml(aspectRatio = 0.5), true)

        assertEquals(CTInAppType.CTInAppTypeCoverHTML, notification.inAppType)
        assertEquals(SafeAreaMode.CONTENT, notification.safeAreaMode)
    }

    @Test
    fun `full-screen advanced builder in-app takes the mode from the safeArea key`() {
        assertEquals(
            SafeAreaMode.FULL,
            CTInAppNotification(customHtml(aspectRatio = 0.5, safeArea = "full"), true).safeAreaMode,
        )
        assertEquals(
            SafeAreaMode.NONE,
            CTInAppNotification(customHtml(aspectRatio = 0.5, safeArea = "none"), true).safeAreaMode,
        )
    }

    @Test
    fun `safeArea key marks a full-screen custom-html in-app as advanced builder without an aspect ratio`() {
        val notification = CTInAppNotification(customHtml(safeArea = "content"), true)

        assertEquals(SafeAreaMode.CONTENT, notification.safeAreaMode)
    }

    @Test
    fun `full-screen custom-html in-app with no aspect ratio and no key has no mode`() {
        val notification = CTInAppNotification(customHtml(), true)

        assertEquals(CTInAppType.CTInAppTypeCoverHTML, notification.inAppType)
        assertNull(notification.safeAreaMode)
    }

    @Test
    fun `advanced builder header and footer have no mode`() {
        assertNull(CTInAppNotification(customHtml(position = "t", aspectRatio = 2.0), true).safeAreaMode)
        assertNull(
            CTInAppNotification(customHtml(position = "b", aspectRatio = 2.0, safeArea = "full"), true).safeAreaMode,
        )
    }

    @Test
    fun `centred in-app that is not 100 by 100 has no mode`() {
        val notification =
            CTInAppNotification(customHtml(widthPercent = 90, heightPercent = 85, aspectRatio = 0.5), true)

        assertEquals(CTInAppType.CTInAppTypeInterstitialHTML, notification.inAppType)
        assertNull(notification.safeAreaMode)
    }

    @Test
    fun `url in-app has no mode`() {
        val notification =
            CTInAppNotification(customHtml(aspectRatio = 0.5, safeArea = "full", url = "https://example.com"), true)

        assertNull(notification.safeAreaMode)
    }

    @Test
    fun `safe area mode survives a parcel round trip`() {
        val notification = CTInAppNotification(customHtml(aspectRatio = 0.5, safeArea = "full"), true)
        val parcel = Parcel.obtain()
        notification.writeToParcel(parcel, 0)
        val end = parcel.dataPosition()
        parcel.setDataPosition(0)

        val restored = CTInAppNotification.CREATOR.createFromParcel(parcel)

        assertEquals(SafeAreaMode.FULL, restored.safeAreaMode)
        assertEquals(end, parcel.dataPosition())
        parcel.recycle()
    }

    @Test
    fun `no safe area mode survives a parcel round trip`() {
        val notification = CTInAppNotification(customHtml(position = "t", aspectRatio = 2.0), true)
        val parcel = Parcel.obtain()
        notification.writeToParcel(parcel, 0)
        parcel.setDataPosition(0)

        val restored = CTInAppNotification.CREATOR.createFromParcel(parcel)

        assertNull(restored.safeAreaMode)
        parcel.recycle()
    }

    // endregion

    // region SafeAreaInsetsCss and InAppSafeAreaScript

    @Test
    fun `insets are converted from device pixels to css pixels`() {
        val insets =
            SafeAreaInsetsCss.fromPixels(
                top = 84,
                right = 0,
                bottom = 126,
                left = 42,
                viewWidth = 1260,
                viewHeight = 2730,
                density = 2.625f,
            )

        assertEquals(SafeAreaInsetsCss(32f, 0f, 48f, 16f, 480f, 1040f), insets)
    }

    @Test
    fun `script publishes every inset the mode and the view size`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(32f, 0f, 48f, 16f, 480f, 1040f),
            )

        assertTrue(script.contains("'--ct-safe-area-inset-top','32.0px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-right','0.0px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-bottom','48.0px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-left','16.0px'"))
        assertTrue(script.contains("'--ct-safe-area-mode','content'"))
        assertTrue(script.contains("'--ct-view-w','480.0'"))
        assertTrue(script.contains("'--ct-view-h','1040.0'"))
    }

    @Test
    fun `script moves only the elements container and only in content mode`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.FULL,
                insets = SafeAreaInsetsCss(32f, 0f, 48f, 0f, 480f, 1040f),
            )

        assertTrue(script.contains("'--ct-safe-area-mode','full'"))
        assertTrue(script.contains("html[data-ct-safe-area] #elementsContainer{"))
        assertTrue(script.contains("mode==='content'"))
        assertTrue(script.contains("mt<t-4||mb>h-b+4"))
        // A card centred on a transparent full-screen in-app is never moved, only a creative whose box reaches a bar.
        assertTrue(script.contains("if(!(pr.top<t2-4||pr.bottom>h-b2+4))return;"))
        // Chromium rounds the viewport to whole CSS px, so the settle check must allow for it.
        assertTrue(script.contains("Math.abs(de.clientWidth-vw)>4||Math.abs(de.clientHeight-vh)>4"))
    }

    // endregion

    // region CTInAppWebView.withViewportFitCover

    @Test
    fun `viewport-fit cover is appended to the creative's viewport meta`() {
        val html =
            "<html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, maximum-scale=1\" " +
                "charset=\"utf-8\"></head><body></body></html>"

        val result = CTInAppWebView.withViewportFitCover(html)

        assertTrue(
            result.contains("content=\"width=device-width, initial-scale=1, maximum-scale=1, viewport-fit=cover\""),
        )
        assertTrue(result.contains("charset=\"utf-8\""))
    }

    @Test
    fun `a viewport meta is added when the creative has none`() {
        val result = CTInAppWebView.withViewportFitCover("<html><head></head><body></body></html>")

        assertTrue(result.startsWith("<html><head><meta name=\"viewport\""))
        assertTrue(result.contains("viewport-fit=cover"))
    }

    @Test
    fun `an existing viewport-fit is left as the creative set it`() {
        val html = "<head><meta name='viewport' content='width=device-width, viewport-fit=contain'></head>"

        assertEquals(html, CTInAppWebView.withViewportFitCover(html))
    }

    // endregion

    private fun customHtml(
        position: String = "c",
        widthPercent: Int = 100,
        heightPercent: Int = 100,
        aspectRatio: Double? = null,
        safeArea: String? = null,
        url: String? = null,
    ): JSONObject {
        val window =
            JSONObject()
                .put("dk", false)
                .put("sc", true)
                .put("pos", position)
                .put("xp", widthPercent)
                .put("yp", heightPercent)
        aspectRatio?.let { window.put("aspectRatio", it) }
        safeArea?.let { window.put(SafeAreaMode.PAYLOAD_KEY, it) }
        val data = JSONObject().put("html", "<html><head></head><body></body></html>")
        url?.let { data.put("url", it) }
        return JSONObject().put("type", "custom-html").put("ti", 1742969683).put("w", window).put("d", data)
    }
}
