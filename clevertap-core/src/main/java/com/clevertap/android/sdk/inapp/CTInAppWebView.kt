package com.clevertap.android.sdk.inapp

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.os.Build
import android.util.DisplayMetrics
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
        private val VIEWPORT_META = Regex("<meta[^>]*name\\s*=\\s*[\"']viewport[\"'][^>]*>", RegexOption.IGNORE_CASE)
        private val CONTENT_ATTRIBUTE = Regex("content\\s*=\\s*([\"'])(.*?)\\1", RegexOption.IGNORE_CASE)
        private const val VIEWPORT_FIT_COVER = "viewport-fit=cover"

        /**
         * The style the SDK puts at the top of the page's head to size its body. An edge-to-edge page follows the
         * WebView's size as it changes (insets arrive after the page loads), so its body is sized relative to the
         * viewport rather than pinned to the size at load time; the root gets a height too, or a percentage body height
         * has nothing to resolve against and a page that does not size its root itself collapses to nothing. The page's
         * own styles come after this one, so they still win.
         *
         * Example: edge to edge → `html{height:100%}body{width:100%;height:100%;...}`; otherwise → `body{width: 411px;
         * height: 891px; ...}`.
         */
        internal fun sizingStyle(fillsWindow: Boolean, widthCss: Int, heightCss: Int): String =
            if (fillsWindow) {
                "<style>html{height:100%}body{width:100%;height:100%;margin:0;padding:0;}</style>"
            } else {
                "<style>body{width: ${widthCss}px; height: ${heightCss}px; margin: 0; padding:0;}</style>"
            }

        /**
         * Adds `viewport-fit=cover` to the page's viewport meta, or adds a viewport meta that has it, so a page drawn
         * edge to edge lays out under the system bars rather than inside the safe area. The iOS SDK does the same.
         *
         * Example: `<meta name="viewport" content="width=device-width, initial-scale=1">` becomes `<meta
         * name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">`.
         */
        internal fun withViewportFitCover(html: String): String {
            val meta = VIEWPORT_META.find(html)
            if (meta == null) {
                val added =
                    "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, $VIEWPORT_FIT_COVER\">"
                return html.replaceFirst("<head>", "<head>$added")
            }
            val content =
                CONTENT_ATTRIBUTE.find(meta.value)?.takeUnless {
                    meta.value.contains("viewport-fit", ignoreCase = true)
                } ?: return html
            val quote = content.groupValues[1]
            val value = content.groupValues[2].trim().trimEnd(',')
            val updatedContent = "content=$quote$value, $VIEWPORT_FIT_COVER$quote"
            val updatedMeta = meta.value.replaceRange(content.range, updatedContent)
            return html.replaceRange(meta.range, updatedMeta)
        }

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

    /**
     * True for a full-screen in-app drawn edge to edge, behind the system bars. Its size is then the whole window, not
     * the window minus the bars.
     */
    var fillsWindow = false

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
        if (fillsWindow) {
            // An edge-to-edge in-app takes the space its parent gives it, so margins that keep it clear of a side
            // cutout narrow it instead of pushing it off the screen.
            dim.x = MeasureSpec.getSize(widthMeasureSpec).takeIf { it > 0 } ?: dim.x
            dim.y = MeasureSpec.getSize(heightMeasureSpec).takeIf { it > 0 } ?: dim.y
        }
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

        val style = sizingStyle(fillsWindow = fillsWindow, widthCss = mWidth, heightCss = mHeight)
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
        val withFontScale =
            if (fontScaleStyle.isEmpty()) {
                withBodyStyle
            } else {
                InAppWebFontScale.addTo(withBodyStyle, fontScaleStyle)
            }
        // An edge-to-edge page lays out under the system bars (see SafeAreaMode); every other page is unchanged.
        val inAppHtml =
            if (fillsWindow) {
                withViewportFitCover(withFontScale)
            } else {
                withFontScale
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
            if (isFullscreen || fillsWindow) {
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
            if (isFullscreen || fillsWindow) {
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
        val metrics = displayMetricsForSizing()
        return (metrics.widthPixels * widthPercentage / 100f).toInt()
    }

    @Px
    private fun calculateHeightWithDisplayMetrics(): Int {
        val metrics = displayMetricsForSizing()
        return (metrics.heightPixels * heightPercentage / 100f).toInt()
    }

    /**
     * Below Android 11 the resources' display metrics leave out the navigation bar, so an in-app drawn behind it uses
     * the display's real size instead.
     */
    @Suppress("DEPRECATION") // defaultDisplay and getRealMetrics are the only way to get the real size below API 30
    private fun displayMetricsForSizing(): DisplayMetrics {
        if (!fillsWindow) {
            return resources.displayMetrics
        }
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val display = windowManager?.defaultDisplay ?: return resources.displayMetrics
        return DisplayMetrics().also { display.getRealMetrics(it) }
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
