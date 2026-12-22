package com.clevertap.android.sdk.inapp.fragment

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.RelativeLayout
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CTWebInterface
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.customviews.CloseImageView
import com.clevertap.android.sdk.inapp.CTInAppWebView
import com.clevertap.android.sdk.inapp.InAppWebViewClient

@Suppress("UnnecessaryAbstractClass") // shared base of the full-screen HTML in-app fragments; only subclasses are shown
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal abstract class CTInAppBaseFullHtmlFragment : CTInAppBaseFullFragment() {

    protected var webView: CTInAppWebView? = null
    protected var isFullscreen = false
        private set

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        updateFullscreenInfo()
        return displayHTMLView(inflater, container)
    }

    override fun onDestroyView() {
        cleanupWebView()
        super.onDestroyView()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        reDrawInApp()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateFullscreenInfo()
        reDrawInApp()
    }

    /** True when the in-app is drawn edge to edge, so its WebView takes the whole window rather than the safe area. */
    protected open val fillsWindow: Boolean
        get() = false

    /** Called each time the in-app's page finishes loading, including the reload after a configuration change. */
    protected open fun onInAppPageFinished(view: WebView) {}

    protected open fun getLayoutParamsForCloseButton(webViewId: Int): RelativeLayout.LayoutParams {
        val closeIvLp =
            RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT,
            )
        // Position it at the top right corner
        closeIvLp.addRule(RelativeLayout.ABOVE, webViewId)
        closeIvLp.addRule(RelativeLayout.RIGHT_OF, webViewId)

        val sub = getScaledPixels(Constants.INAPP_CLOSE_IV_TOUCH_TARGET_WIDTH) / 2
        closeIvLp.setMargins(-sub, 0, 0, -sub)
        return closeIvLp
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun displayHTMLView(inflater: LayoutInflater, container: ViewGroup?): View? {
        val inAppView: View
        try {
            inAppView = inflater.inflate(R.layout.inapp_html_full, container, false)
            val rl = inAppView.findViewById<RelativeLayout>(R.id.inapp_html_full_relative_layout)
            val webViewLp =
                RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.MATCH_PARENT,
                    RelativeLayout.LayoutParams.MATCH_PARENT,
                )
            webViewLp.addRule(RelativeLayout.CENTER_IN_PARENT)

            initWebViewLayoutParams(webViewLp)
            val webView =
                CTInAppWebView(
                    context = requireContext(),
                    widthDp = inAppNotification.width,
                    heightDp = inAppNotification.height,
                    widthPercentage = inAppNotification.widthPercentage,
                    heightPercentage = inAppNotification.heightPercentage,
                )
            webView.isFullscreen = isFullscreen
            webView.fillsWindow = fillsWindow
            this.webView = webView
            val webViewClient = InAppWebViewClient(host = this, onPageFinished = { onInAppPageFinished(it) })
            webView.setWebViewClient(webViewClient)

            if (inAppNotification.isJsEnabled) {
                // Application context, not the Fragment's Activity: instanceWithConfig may retain
                // the Context for the instance's lifetime, which would leak the Activity.
                val instance = CleverTapAPI.instanceWithConfig(activity?.applicationContext, config)
                val ctWebInterface = CTWebInterface(instance, this)
                webView.setJavaScriptInterface(ctWebInterface)
            }

            if (isDarkenEnabled()) {
                rl.background = ColorDrawable(0xBB000000.toInt())
            } else {
                rl.background = ColorDrawable(0x00000000)
            }

            rl.addView(webView, webViewLp)

            if (isCloseButtonEnabled()) {
                val context = inflater.context
                val closeImageView = CloseImageView(context)
                val closeIvLp = getLayoutParamsForCloseButton(webView.id)
                closeImageView.setOnClickListener { triggerCloseButtonAction() }
                closeImageView.contentDescription = context.getString(R.string.ct_inapp_close_btn)
                this.closeImageView = closeImageView
                rl.addView(closeImageView, closeIvLp)
            }
        } catch (t: Throwable) {
            config.logger.verbose(config.accountId, "Fragment view not created", t)
            return null
        }
        return inAppView
    }

    private fun initWebViewLayoutParams(params: RelativeLayout.LayoutParams) {
        val pos = inAppNotification.position
        when (pos) {
            Constants.INAPP_POSITION_TOP -> params.addRule(RelativeLayout.ALIGN_PARENT_TOP)
            Constants.INAPP_POSITION_LEFT -> params.addRule(RelativeLayout.ALIGN_PARENT_LEFT)
            Constants.INAPP_POSITION_BOTTOM -> params.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            Constants.INAPP_POSITION_RIGHT -> params.addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
            Constants.INAPP_POSITION_CENTER -> params.addRule(RelativeLayout.CENTER_IN_PARENT)
        }
        params.setMargins(0, 0, 0, 0)
    }

    private fun isCloseButtonEnabled(): Boolean {
        return inAppNotification.isShowClose
    }

    private fun isDarkenEnabled(): Boolean {
        return inAppNotification.isDarkenScreen
    }

    private fun reDrawInApp() {
        val webView = this.webView ?: return
        webView.isFullscreen = isFullscreen
        webView.fillsWindow = fillsWindow
        webView.updateDimension()

        val customUrl = inAppNotification.customInAppUrl
        if (customUrl.isNullOrEmpty()) {
            val html = inAppNotification.html ?: return
            webView.loadInAppHtml(html)
        } else {
            webView.setWebViewClient(WebViewClient())
            webView.loadUrl(customUrl)
        }
    }

    private fun cleanupWebView() {
        try {
            webView?.cleanup(inAppNotification.isJsEnabled)
            webView = null
        } catch (e: Exception) {
            config.logger.verbose("cleanupWebView -> there was a crash in cleanup", e)
            // no-op; we are anyway destroying everything. This is just for safety.
        }
    }

    private fun updateFullscreenInfo() {
        isFullscreen = (activity?.window?.attributes?.flags?.and(FLAG_FULLSCREEN) ?: 0) != 0
    }
}
