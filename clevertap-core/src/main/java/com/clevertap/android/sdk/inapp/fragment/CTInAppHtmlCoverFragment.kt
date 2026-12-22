package com.clevertap.android.sdk.inapp.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.RelativeLayout
import android.widget.RelativeLayout.LayoutParams
import androidx.annotation.RestrictTo
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.updateLayoutParams
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.applyInsetsWithMarginAdjustment
import com.clevertap.android.sdk.inapp.InAppSafeAreaScript
import com.clevertap.android.sdk.inapp.SafeAreaInsetsCss
import com.clevertap.android.sdk.inapp.SafeAreaMode

/** The close button is inset from the corner by a quarter of its touch target. */
private const val CLOSE_BUTTON_MARGIN_DIVISOR = 4

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTInAppHtmlCoverFragment : CTInAppBaseFullHtmlFragment() {

    /** The latest system bar insets, in device pixels. Kept so a page that loads after they arrive still gets them. */
    private var systemInsets: Insets = Insets.NONE

    /** The safe-area mode when this in-app is drawn edge to edge, `null` when it keeps to the safe area. */
    private val edgeToEdgeMode: SafeAreaMode?
        get() = inAppNotification.safeAreaMode?.takeIf { it.drawsEdgeToEdge }

    override val fillsWindow: Boolean
        get() = edgeToEdgeMode != null

    override fun getLayoutParamsForCloseButton(webViewId: Int): LayoutParams {
        val closeIvLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        // Position it at the top right corner
        closeIvLp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
        closeIvLp.addRule(RelativeLayout.ALIGN_PARENT_TOP)

        val sub = closeButtonMargin()
        closeIvLp.setMargins(0, sub, sub, 0)
        return closeIvLp
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        val inAppView = super.onCreateView(inflater, container, savedInstanceState)
        if (fillsWindow) {
            inAppView?.let { trackSystemInsets(it) }
        } else if (!isFullscreen) {
            inAppView?.applyInsetsWithMarginAdjustment { insets, mlp ->
                mlp.leftMargin = insets.left
                mlp.rightMargin = insets.right
                mlp.topMargin = insets.top
                mlp.bottomMargin = insets.bottom
            }
        }
        return inAppView
    }

    override fun onInAppPageFinished(view: WebView) {
        pushSafeAreaToPage()
    }

    /**
     * An edge-to-edge in-app keeps the whole window and follows the system bar insets instead: the close button stays
     * inside them and the page gets them as CSS variables. Runs again on rotation, on a foldable changing screens and
     * when the navigation mode changes.
     *
     * The insets are consumed here: the page gets them from the CSS variables, so the WebView is kept from applying
     * them a second time.
     */
    private fun trackSystemInsets(inAppView: View) {
        ViewCompat.setOnApplyWindowInsetsListener(inAppView) { _, windowInsets ->
            val insets =
                windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            if (insets != systemInsets) {
                systemInsets = insets
                placeCloseButtonInsideInsets()
                pushSafeAreaToPage()
            }
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(inAppView)
    }

    private fun placeCloseButtonInsideInsets() {
        val margin = closeButtonMargin()
        closeImageView?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = systemInsets.top + margin
            rightMargin = systemInsets.right + margin
        }
    }

    private fun pushSafeAreaToPage() {
        if (!isAdded) {
            return
        }
        val mode = edgeToEdgeMode ?: return
        val webView = webView ?: return
        if (webView.width == 0 || webView.height == 0) {
            // Not laid out yet: the page needs the WebView's size to know when it has settled.
            webView.doOnLayout { pushSafeAreaToPage() }
            return
        }
        val insetsCss =
            SafeAreaInsetsCss.fromPixels(
                top = systemInsets.top,
                right = systemInsets.right,
                bottom = systemInsets.bottom,
                left = systemInsets.left,
                viewWidth = webView.width,
                viewHeight = webView.height,
                density = resources.displayMetrics.density,
            )
        webView.evaluateJavascript(InAppSafeAreaScript.build(mode = mode, insets = insetsCss), null)
    }

    private fun closeButtonMargin(): Int =
        getScaledPixels(Constants.INAPP_CLOSE_IV_TOUCH_TARGET_WIDTH) / CLOSE_BUTTON_MARGIN_DIVISOR
}
