package com.clevertap.android.sdk.inapp

import android.os.Parcel
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.clevertap.android.sdk.inapp.fragment.CTInAppHtmlCoverFragment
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
    fun `only none keeps the in-app inside the safe area, and only in portrait as on iOS`() {
        assertTrue(SafeAreaMode.CONTENT.drawsEdgeToEdge(landscape = false))
        assertTrue(SafeAreaMode.FULL.drawsEdgeToEdge(landscape = false))
        assertFalse(SafeAreaMode.NONE.drawsEdgeToEdge(landscape = false))
        assertTrue(SafeAreaMode.NONE.drawsEdgeToEdge(landscape = true))
    }

    @Test
    fun `page gets the same mode numbers as on iOS`() {
        assertEquals(0, SafeAreaMode.CONTENT.pageValue)
        assertEquals(1, SafeAreaMode.FULL.pageValue)
        assertEquals(2, SafeAreaMode.NONE.pageValue)
    }

    // endregion

    // region CTInAppNotification.safeAreaMode

    @Test
    fun `full-screen advanced builder in-app without the key defaults to content, as on iOS`() {
        // The staging payload of a full-screen AIB in-app: no aspectRatio, no format.
        val notification = CTInAppNotification(customHtml(), true)

        assertEquals(CTInAppType.CTInAppTypeCoverHTML, notification.inAppType)
        assertEquals(SafeAreaMode.CONTENT, notification.safeAreaMode)
        assertEquals(SafeAreaMode.CONTENT, CTInAppNotification(customHtml(aspectRatio = 0.5), true).safeAreaMode)
    }

    @Test
    fun `unknown or non-string safeArea value is content`() {
        assertEquals(SafeAreaMode.CONTENT, CTInAppNotification(customHtml(safeArea = "edge"), true).safeAreaMode)
        val inApp = customHtml()
        inApp.put(SafeAreaMode.PAYLOAD_KEY, false)
        assertEquals(SafeAreaMode.CONTENT, CTInAppNotification(inApp, true).safeAreaMode)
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
    fun `safeArea key is read from the root of the payload, not from the window params`() {
        val inApp = customHtml(aspectRatio = 0.5)
        inApp.getJSONObject("w").put(SafeAreaMode.PAYLOAD_KEY, "full")

        assertEquals(SafeAreaMode.CONTENT, CTInAppNotification(inApp, true).safeAreaMode)
    }

    @Test
    fun `custom html editor in-app has no mode, as on iOS`() {
        val inApp = customHtml(safeArea = "full")
        inApp.put(SafeAreaMode.FORMAT_KEY, "custom-html")
        val notification = CTInAppNotification(inApp, true)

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
    fun `full-screen advanced builder in-app with javascript off has no mode`() {
        val notification =
            CTInAppNotification(customHtml(aspectRatio = 0.5, safeArea = "full", jsEnabled = false), true)

        assertEquals(CTInAppType.CTInAppTypeCoverHTML, notification.inAppType)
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
                controlBottom = 126,
                viewWidth = 1260,
                viewHeight = 2730,
                density = 2.625f,
            )

        assertEquals(SafeAreaInsetsCss(32f, 0f, 48f, 16f, 48f, 480f, 1040f), insets)
    }

    @Test
    fun `script publishes the same variables as iOS, in whole css px`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(32.4f, 0f, 18.6f, 16f, 0f, 411.43f, 914.29f),
            )

        assertTrue(script.contains("'--ct-safe-area-inset-top','32px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-right','0px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-bottom','19px'"))
        assertTrue(script.contains("'--ct-safe-area-inset-left','16px'"))
        assertTrue(script.contains("'--ct-control-inset-bottom','0px'"))
        assertTrue(script.contains("'--ct-inapp-fullscreen','1'"))
        assertTrue(script.contains("'--ct-safe-area-mode','0'"))
        assertTrue(script.contains("'--ct-view-w','411'"))
        assertTrue(script.contains("'--ct-view-h','914'"))
    }

    @Test
    fun `script moves only the elements container and only in content mode`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.FULL,
                insets = SafeAreaInsetsCss(32f, 0f, 48f, 0f, 48f, 480f, 1040f),
            )

        assertTrue(script.contains("'--ct-safe-area-mode','1'"))
        assertTrue(
            script.contains(
                "html[data-ct-safe-area] #elementsContainer{position:absolute!important;'\n" +
                    "+'top:var(--ct-el-top,0px)!important;height:calc(100% - var(--ct-el-shift,0px))!important;}'",
            ),
        )
        assertTrue(script.contains("g('--ct-inapp-fullscreen')===1&&g('--ct-safe-area-mode')===0"))
        // Chromium rounds the viewport to whole CSS px, so the settle check must allow for it.
        assertTrue(script.contains("Math.abs(de.clientWidth-vw)>4||Math.abs(de.clientHeight-vh)>4"))
    }

    @Test
    fun `script moves the top just far enough to clear the inset, as on iOS`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(54f, 0f, 24f, 0f, 0f, 480f, 1040f),
            )

        // An element 16 px down under a 54 px status bar moves 38 px; one still off screen asks for no more than 54.
        assertTrue(script.contains("var kr=ec.children[i].getBoundingClientRect();"))
        assertTrue(script.contains("if(t>0&&mt<t-4)st=Math.min(t,Math.max(0,Math.round(t-mt)));"))
        assertTrue(script.contains("de.style.setProperty('--ct-el-top',(ec.offsetTop+st)+'px');"))
    }

    @Test
    fun `script moves the bottom clear of a 3-button navigation bar only`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(54f, 0f, 48f, 0f, 48f, 480f, 1040f),
            )

        // The bottom is judged against the tappable bar, not the gesture handle in --ct-safe-area-inset-bottom.
        assertTrue(script.contains("b=g('--ct-control-inset-bottom')"))
        assertTrue(script.contains("if(b>0&&mb>h-b+4)sb=Math.min(b,Math.max(0,Math.round(mb-(h-b))));"))
        assertTrue(script.contains("de.style.setProperty('--ct-el-shift',(st+sb)+'px');"))
    }

    @Test
    fun `script keeps checking while an entrance animation is still moving the layer, as on iOS`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(54f, 0f, 0f, 0f, 0f, 480f, 1040f),
            )

        assertTrue(
            script.contains("if(lt===undefined||Math.abs(mt-lt)>1||Math.abs(mb-lb)>1||window.__ctAnimRunning()){"),
        )
        assertTrue(script.contains("if((window.__ctRecheck||0)<48){"))
        assertTrue(script.contains("window.__ctRecheckTimer=setTimeout(window.__ctApplySafeArea,250);"))
    }

    @Test
    fun `script checks again when a CSS entry animation lands and while a finite one runs, as on iOS`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(54f, 0f, 0f, 0f, 0f, 480f, 1040f),
            )

        assertTrue(script.contains("window.addEventListener('animationend',window.__ctApplySafeArea,true);"))
        assertTrue(script.contains("window.addEventListener('transitionend',window.__ctApplySafeArea,true);"))
        // An endless animation (a pulsing button) never holds the check open.
        assertTrue(script.contains("if(tm&&tm.iterations===Infinity)continue;"))
    }

    @Test
    fun `script stops waiting for the page to settle after the last retry and checks anyway`() {
        val script =
            InAppSafeAreaScript.build(
                mode = SafeAreaMode.CONTENT,
                insets = SafeAreaInsetsCss(32f, 0f, 0f, 0f, 0f, 480f, 1040f),
            )

        // The retry budget is part of the wait condition, so once it is spent the check below runs.
        assertTrue(script.contains("if(vw>0&&vh>0&&n<32&&"))
    }

    // endregion

    // region CTInAppHtmlCoverFragment insets

    @Test
    @Config(sdk = [33])
    fun `hidden 3-button navigation bar in landscape is not avoided`() {
        val insets =
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.tappableElement(), Insets.of(0, 0, 126, 0))
                .setVisible(WindowInsetsCompat.Type.navigationBars(), false)
                .build()

        assertEquals(Insets.NONE, CTInAppHtmlCoverFragment.visibleControlInsets(insets))
    }

    @Test
    @Config(sdk = [33])
    fun `visible 3-button navigation bar is avoided`() {
        val insets =
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.tappableElement(), Insets.of(0, 0, 0, 126))
                .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                .build()

        assertEquals(Insets.of(0, 0, 0, 126), CTInAppHtmlCoverFragment.visibleControlInsets(insets))
    }

    @Test
    fun `content mode never publishes a negative side inset`() {
        val published =
            CTInAppHtmlCoverFragment.publishedInsets(
                mode = SafeAreaMode.CONTENT,
                safe = Insets.of(0, 0, 0, 0),
                controls = Insets.of(0, 0, 126, 0),
            )

        assertEquals(Insets.NONE, published)
    }

    @Test
    fun `content mode leaves out a side bar the WebView already clears, other modes publish the safe area`() {
        val safe = Insets.of(0, 63, 126, 0)
        val controls = Insets.of(0, 0, 126, 0)

        assertEquals(
            Insets.of(0, 63, 0, 0),
            CTInAppHtmlCoverFragment.publishedInsets(mode = SafeAreaMode.CONTENT, safe = safe, controls = controls),
        )
        assertEquals(
            safe,
            CTInAppHtmlCoverFragment.publishedInsets(mode = SafeAreaMode.FULL, safe = safe, controls = controls),
        )
    }

    // endregion

    // region CTInAppWebView.sizingStyle

    @Test
    fun `edge-to-edge page gets a root height so a percentage body height resolves`() {
        val style = CTInAppWebView.sizingStyle(fillsWindow = true, widthCss = 411, heightCss = 891)

        assertTrue(style.contains("html{height:100%}"))
        assertTrue(style.contains("body{width:100%;height:100%;"))
    }

    @Test
    fun `letterboxed page keeps its body pinned to the size at load time`() {
        val style = CTInAppWebView.sizingStyle(fillsWindow = false, widthCss = 411, heightCss = 891)

        assertEquals("<style>body{width: 411px; height: 891px; margin: 0; padding:0;}</style>", style)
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
        jsEnabled: Boolean = true,
    ): JSONObject {
        val window =
            JSONObject()
                .put("dk", false)
                .put("sc", true)
                .put("pos", position)
                .put("xp", widthPercent)
                .put("yp", heightPercent)
        aspectRatio?.let { window.put("aspectRatio", it) }
        val data = JSONObject().put("html", "<html><head></head><body></body></html>")
        url?.let { data.put("url", it) }
        val inApp =
            JSONObject()
                .put("type", "custom-html")
                .put("ti", 1742969683)
                .put("isJsEnabled", jsEnabled)
                .put("w", window)
                .put("d", data)
        safeArea?.let { inApp.put(SafeAreaMode.PAYLOAD_KEY, it) }
        return inApp
    }
}
