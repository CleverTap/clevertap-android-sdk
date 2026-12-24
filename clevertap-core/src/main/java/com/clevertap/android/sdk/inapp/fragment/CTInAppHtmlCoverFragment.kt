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

    /**
     * Where the system UI covers the page, edge by edge, in device pixels; see [controlInsets]. Kept so a page that
     * loads after the insets arrive still gets them.
     */
    private var controlInsets: Insets = Insets.NONE

    /** The display cutout, in device pixels. */
    private var cutoutInsets: Insets = Insets.NONE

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
     * An edge-to-edge in-app keeps the whole window and follows the system insets instead: the close button stays
     * inside them and the page gets them as CSS variables. Runs again on rotation, on a foldable changing screens and
     * when the navigation mode changes.
     *
     * The insets are consumed here: the page gets them from the CSS variables, so the WebView is kept from applying
     * them a second time.
     */
    private fun trackSystemInsets(inAppView: View) {
        ViewCompat.setOnApplyWindowInsetsListener(inAppView) { _, windowInsets ->
            val controls = controlInsetsOf(windowInsets)
            val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
            if (controls != controlInsets || cutout != cutoutInsets) {
                controlInsets = controls
                cutoutInsets = cutout
                keepPageClearOfSideControls()
                placeCloseButtonInsideInsets()
                pushSafeAreaToPage()
            }
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(inAppView)
    }

    /**
     * Where the system UI covers the page, edge by edge, as the iOS safe area does: the status bar and camera cutout at
     * the top, and elsewhere only system controls that take taps (a 3-button navigation bar at the bottom, or on a side
     * in landscape). The gesture navigation handle lets taps through to the page, so it counts as 0, like the iOS home
     * indicator; so does a camera cutout on a side, which iOS leaves alone too.
     *
     * Example (portrait): gesture navigation → top 142, bottom 0; 3-button navigation → top 142, bottom 126.
     */
    private fun controlInsetsOf(windowInsets: WindowInsetsCompat): Insets {
        val tappable = windowInsets.getInsets(WindowInsetsCompat.Type.tappableElement())
        val statusBar = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())
        val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
        return Insets.of(
            tappable.left,
            maxOf(statusBar.top, tappable.top, cutout.top),
            tappable.right,
            tappable.bottom,
        )
    }

    /**
     * In [SafeAreaMode.CONTENT], keeps the WebView clear of a navigation bar on the left or right, where 3-button
     * navigation puts it in landscape; the page script only moves content clear of the top and bottom. The page then
     * lays out against the narrower width. [SafeAreaMode.FULL] keeps the whole width and gets the side insets as CSS
     * variables.
     *
     * Example: landscape with 3-button navigation on the right (126 px) → the WebView ends 126 px short of the right
     * edge; gesture navigation or portrait → no change.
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
            leftMargin = controlInsets.left
            rightMargin = controlInsets.right
        }
    }

    /** The SDK's close button also stays clear of a camera cutout on the right, as it does on iOS. */
    private fun placeCloseButtonInsideInsets() {
        val margin = closeButtonMargin()
        closeImageView?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = controlInsets.top + margin
            rightMargin = maxOf(controlInsets.right, cutoutInsets.right) + margin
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
                viewWidth = webView.width,
                viewHeight = webView.height,
                density = resources.displayMetrics.density,
            )
        webView.evaluateJavascript(InAppSafeAreaScript.build(mode = mode, insets = insetsCss), null)
    }

    /**
     * The insets the page gets. Content mode: the control insets, with 0 for the sides, which the WebView already sits
     * clear of. Full mode: the control insets plus any camera cutout, so the creative knows everything that covers it.
     */
    private fun publishedInsets(mode: SafeAreaMode): Insets =
        if (mode == SafeAreaMode.CONTENT) {
            Insets.of(0, controlInsets.top, 0, controlInsets.bottom)
        } else {
            Insets.max(controlInsets, cutoutInsets)
        }

    private fun closeButtonMargin(): Int =
        getScaledPixels(Constants.INAPP_CLOSE_IV_TOUCH_TARGET_WIDTH) / CLOSE_BUTTON_MARGIN_DIVISOR
}
