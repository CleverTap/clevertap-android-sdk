package com.clevertap.android.sdk.inapp.fragment

import android.content.res.Configuration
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

    /**
     * Everything that covers the window, edge by edge, in device pixels: the system bars (gesture handle included) and
     * the display cutout, like the iOS safe area. Kept so a page that loads after the insets arrive still gets them.
     */
    private var safeInsets: Insets = Insets.NONE

    /** The system UI that takes taps (a 3-button navigation bar), in device pixels; 0 with gesture navigation. */
    private var tappableInsets: Insets = Insets.NONE

    /**
     * The safe-area mode when this in-app is drawn edge to edge, `null` when it keeps to the safe area. Rotation
     * recreates the activity, so the orientation is fixed for the fragment's life.
     */
    private val edgeToEdgeMode: SafeAreaMode?
        get() {
            val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            return inAppNotification.safeAreaMode?.takeIf { it.drawsEdgeToEdge(landscape = landscape) }
        }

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
     * An edge-to-edge in-app keeps the whole window and follows the system insets instead: the close button stays
     * inside them and the page gets them as CSS variables. Runs again on a foldable changing screens and when the
     * navigation mode changes.
     *
     * The insets are consumed here: the page gets them from the CSS variables, so the WebView is kept from applying
     * them a second time.
     */
    private fun trackSystemInsets(inAppView: View) {
        ViewCompat.setOnApplyWindowInsetsListener(inAppView) { _, windowInsets ->
            val safe =
                windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val tappable = visibleControlInsets(windowInsets)
            if (safe != safeInsets || tappable != tappableInsets) {
                safeInsets = safe
                tappableInsets = tappable
                keepPageClearOfSideControls()
                placeCloseButtonInsideInsets()
                pushSafeAreaToPage()
            }
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(inAppView)
    }

    /**
     * In [SafeAreaMode.CONTENT], keeps the WebView clear of a 3-button navigation bar on the left or right, where
     * landscape can put it; the page script never moves content sideways, as on iOS. The page then lays out against the
     * narrower width. The other modes keep the whole width and get the side insets as CSS variables.
     *
     * Example: 3-button navigation on the right (126 px) → the WebView ends 126 px short of the right edge; gesture
     * navigation or portrait → no change.
     */
    private fun keepPageClearOfSideControls() {
        if (edgeToEdgeMode != SafeAreaMode.CONTENT) {
            return
        }
        webView?.updateLayoutParams<RelativeLayout.LayoutParams> {
            // CENTER_IN_PARENT ignores margins and would centre the narrower WebView back under the bar.
            removeRule(RelativeLayout.CENTER_IN_PARENT)
            addRule(RelativeLayout.ALIGN_PARENT_LEFT)
            addRule(RelativeLayout.ALIGN_PARENT_TOP)
            leftMargin = tappableInsets.left
            rightMargin = tappableInsets.right
        }
    }

    /** Pins the SDK's close button inside the top and right safe-area edges, as iOS does. */
    private fun placeCloseButtonInsideInsets() {
        val margin = closeButtonMargin()
        closeImageView?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = safeInsets.top + margin
            rightMargin = safeInsets.right + margin
        }
    }

    private fun pushSafeAreaToPage() {
        if (!isAdded) {
            return
        }
        val mode = edgeToEdgeMode ?: return
        val webView = webView ?: return
        if (webView.width == 0 || webView.height == 0 || webView.isLayoutRequested) {
            // Not laid out at its current margins yet: the page needs the WebView's final size to know when it has
            // settled. Posted, because layout listeners run before View.layout() clears the layout-requested flag:
            // pushing from inside the listener would see the flag still set and wait again, for a layout that may
            // never come.
            webView.doOnLayout { webView.post { pushSafeAreaToPage() } }
            return
        }
        val published = publishedInsets(mode)
        val insetsCss =
            SafeAreaInsetsCss.fromPixels(
                top = published.top,
                right = published.right,
                bottom = published.bottom,
                left = published.left,
                controlBottom = tappableInsets.bottom,
                viewWidth = webView.width,
                viewHeight = webView.height,
                density = resources.displayMetrics.density,
            )
        webView.evaluateJavascript(InAppSafeAreaScript.build(mode = mode, insets = insetsCss), null)
    }

    private fun publishedInsets(mode: SafeAreaMode): Insets =
        publishedInsets(mode = mode, safe = safeInsets, controls = tappableInsets)

    private fun closeButtonMargin(): Int =
        getScaledPixels(Constants.INAPP_CLOSE_IV_TOUCH_TARGET_WIDTH) / CLOSE_BUTTON_MARGIN_DIVISOR

    internal companion object {
        /**
         * The system controls that take taps (a 3-button navigation bar), or none while the navigation bar is hidden.
         * In landscape the activity hides the system bars, but `tappableElement` still reports the hidden bar's size.
         *
         * Example: landscape, 3-button navigation, bars hidden → [Insets.NONE]; portrait, 3-button navigation → the
         * bar's 126 px at the bottom.
         */
        fun visibleControlInsets(windowInsets: WindowInsetsCompat): Insets =
            if (windowInsets.isVisible(WindowInsetsCompat.Type.navigationBars())) {
                windowInsets.getInsets(WindowInsetsCompat.Type.tappableElement())
            } else {
                Insets.NONE
            }

        /**
         * The safe-area insets as the WebView sees them, like the iOS `webView.safeAreaInsets`. In content mode the
         * WebView already sits clear of a side 3-button navigation bar, so that part of the side inset is left out.
         * Never below 0, so a creative's `padding: var(--ct-safe-area-inset-right)` stays valid.
         */
        fun publishedInsets(mode: SafeAreaMode, safe: Insets, controls: Insets): Insets =
            if (mode == SafeAreaMode.CONTENT) {
                Insets.max(Insets.NONE, Insets.subtract(safe, Insets.of(controls.left, 0, controls.right, 0)))
            } else {
                safe
            }
    }
}
