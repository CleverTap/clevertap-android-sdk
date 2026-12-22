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
        // set the text zoom in order to ignore device font size changes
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
        // Literal (non-regex) replacement: avoids compiling a Regex per render and avoids treating
        // any $/\ in the replacement as regex back-references.
        val inAppHtml = html.replaceFirst("<head>", "<head>$style")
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
