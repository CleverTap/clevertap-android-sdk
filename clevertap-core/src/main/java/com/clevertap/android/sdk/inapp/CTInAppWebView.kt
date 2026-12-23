package com.clevertap.android.sdk.inapp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.os.Build
import android.util.TypedValue
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.WebView
import androidx.annotation.Px
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CTWebInterface
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.ManifestInfo

@SuppressLint("ViewConstructor")
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTInAppWebView
@SuppressLint("ResourceType")
constructor(
    private val context: Context,
    private val widthDp: Int,
    private val heightDp: Int,
    private val widthPercentage: Int,
    private val heightPercentage: Int,
    private val aspectRatio: Double,
) : WebView(context) {

    companion object {
        private const val JAVASCRIPT_INTERFACE_NAME: String = "CleverTap"
        private const val DEFAULT_ASPECT_RATIO = -1.0
        private const val WEB_VIEW_ID = 188293
    }

    @JvmField val dim: Point = Point()

    /**
     * Whether the page follows the system font size (see [InAppWebFontScale]). It is off unless the app sets the
     * `CLEVERTAP_INAPP_HTML_FONT_SCALE_ENABLED` manifest flag (only the value `1` turns it on), so a page sized in
     * `rem` does not change by itself.
     */
    var fontScalingEnabled: Boolean = ManifestInfo.getInstance(context).isHtmlFontScalingEnabled

    var isFullscreen = false

    @SuppressLint("ResourceType")
    constructor(
        context: Context,
        widthDp: Int,
        heightDp: Int,
        widthPercentage: Int,
        heightPercentage: Int,
    ) : this(context, widthDp, heightDp, widthPercentage, heightPercentage, DEFAULT_ASPECT_RATIO)

    init {
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = false
        isHorizontalFadingEdgeEnabled = false
        isVerticalFadingEdgeEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        setBackgroundColor(0x00000000)
        // The text zoom stays at 100. When font scaling is on, the device font size reaches the page only through the
        // injected CSS (see InAppWebFontScale), and a text zoom as well would scale the text twice. When it is off, the
        // page keeps its own size at every font size.
        settings.textZoom = 100
        id = WEB_VIEW_ID
        lockDownLocalAccess()
    }

    /**
     * An in-app only ever shows content that came from CleverTap over https, so the WebView must never read the phone's
     * files or content providers, whether or not JavaScript is on. Android's defaults leave content access on for every
     * app and file access on for apps targeting Android 10 or lower, so both are turned off here on every in-app
     * WebView, not only when JavaScript is enabled.
     *
     * Example: a campaign with d.url = "content://com.app.fileprovider/cache/session.json" used to show that file on
     * screen; now the WebView refuses to load it. Assets under file:///android_asset stay reachable; Android exempts
     * them.
     */
    private fun lockDownLocalAccess() {
        settings.apply {
            allowContentAccess = false
            allowFileAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        updateDimension()
        setMeasuredDimension(dim.x, dim.y)
    }

    /**
     * Injects a body sizing style based on the current measured [dim] and loads the in-app html. Shared by the
     * fragment-hosted partial/full html in-apps and the non-fragment [CTInAppHtmlBannerOverlay]. Callers must ensure
     * [updateDimension] has run first.
     */
    fun loadInAppHtml(html: String) {
        val d = resources.displayMetrics.density
        val mHeight = (dim.y / d).toInt()
        val mWidth = (dim.x / d).toInt()

        val style = "<style>body{width: ${mWidth}px; height: ${mHeight}px; margin: 0; padding:0;}</style>"
        val fontScaleStyle =
            if (fontScalingEnabled) {
                InAppWebFontScale.styleFor(context)
            } else {
                ""
            }
        // The body style goes in as before: only after a plain <head>. Literal (non-regex) replacement: avoids
        // compiling a Regex per render and avoids treating any $/\ in the replacement as regex back-references.
        val withBodyStyle =
            if (html.contains("<head>")) {
                html.replaceFirst("<head>", "<head>$style")
            } else {
                html
            }
        // The font scale looks for the real head tag itself (skipping comments), so it still reaches pages whose head
        // is not plain, or whose first "<head>" is only written inside a comment. When the font scale is off or at the
        // default size there is no style, and the page is loaded exactly as before without calling InAppWebFontScale.
        val inAppHtml =
            if (fontScaleStyle.isEmpty()) {
                withBodyStyle
            } else {
                InAppWebFontScale.addTo(withBodyStyle, fontScaleStyle)
            }
        Logger.v("Density appears to be $d")

        setInitialScale((d * 100).toInt())
        loadDataWithBaseURL(null, inAppHtml, "text/html", "utf-8", null)
    }

    fun updateDimension() {

        val width =
            if (widthDp > 0) {
                dpToPx(widthDp)
            } else {
                calculatePercentageWidth()
            }

        val height =
            if (heightDp > 0) {
                dpToPx(heightDp)
            } else if (aspectRatio != DEFAULT_ASPECT_RATIO && aspectRatio > 0.0) {
                (width / aspectRatio).toInt()
            } else {
                calculatePercentageHeight()
            }

        dim.x = width
        dim.y = height
    }

    @Px
    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp.toFloat(),
                resources.displayMetrics,
            )
            .toInt()
    }

    @Px
    private fun calculatePercentageWidth(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return calculateWidthWithWindowMetrics()
        }
        return calculateWidthWithDisplayMetrics()
    }

    @Px
    private fun calculatePercentageHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return calculateHeightWithWindowMetrics()
        }
        return calculateHeightWithDisplayMetrics()
    }

    @RequiresApi(api = Build.VERSION_CODES.R)
    @Px
    private fun calculateWidthWithWindowMetrics(): Int {
        val windowManager =
            context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return calculateWidthWithDisplayMetrics()

        val metrics = windowManager.currentWindowMetrics
        val availableWidth =
            if (isFullscreen) {
                metrics.bounds.width()
            } else {
                val insets =
                    metrics.windowInsets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                    )
                metrics.bounds.width() - insets.left - insets.right
            }
        return (availableWidth * widthPercentage / 100f).toInt()
    }

    @RequiresApi(api = Build.VERSION_CODES.R)
    @Px
    private fun calculateHeightWithWindowMetrics(): Int {
        val windowManager =
            context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return calculateHeightWithDisplayMetrics()

        val metrics = windowManager.currentWindowMetrics
        val availableHeight =
            if (isFullscreen) {
                metrics.bounds.height()
            } else {
                val insets =
                    metrics.windowInsets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                    )
                metrics.bounds.height() - insets.top - insets.bottom
            }
        return (availableHeight * heightPercentage / 100f).toInt()
    }

    @Px
    private fun calculateWidthWithDisplayMetrics(): Int {
        val metrics = resources.displayMetrics
        return (metrics.widthPixels * widthPercentage / 100f).toInt()
    }

    @Px
    private fun calculateHeightWithDisplayMetrics(): Int {
        val metrics = resources.displayMetrics
        return (metrics.heightPixels * heightPercentage / 100f).toInt()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun setJavaScriptInterface(webInterface: CTWebInterface) {
        settings.javaScriptEnabled = true
        addJavascriptInterface(
            webInterface,
            JAVASCRIPT_INTERFACE_NAME,
        )
    }

    fun cleanup(isJsEnabled: Boolean) {
        removeAllViews()
        destroyDrawingCache()
        loadUrl("about:blank")
        if (isJsEnabled) {
            removeJavascriptInterface(JAVASCRIPT_INTERFACE_NAME)
        }
        clearHistory()
        destroy()
    }
}
