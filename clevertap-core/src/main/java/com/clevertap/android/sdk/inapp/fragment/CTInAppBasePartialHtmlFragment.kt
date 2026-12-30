package com.clevertap.android.sdk.inapp.fragment

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnLongClickListener
import android.view.View.OnTouchListener
import android.view.ViewGroup
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.CTWebInterface
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.inapp.CTInAppWebView
import com.clevertap.android.sdk.inapp.InAppWebViewClient
import com.clevertap.android.sdk.inapp.PartialHtmlInAppGestureListener

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal abstract class CTInAppBasePartialHtmlFragment :
    CTInAppBasePartialFragment(), OnTouchListener, OnLongClickListener {

    private lateinit var gd: GestureDetector

    private var webView: CTInAppWebView? = null

    abstract fun getLayout(view: View?): ViewGroup?

    abstract fun getView(inflater: LayoutInflater, container: ViewGroup?): View

    override fun onAttach(context: Context) {
        super.onAttach(context)
        val gestureListener =
            PartialHtmlInAppGestureListener(
                webViewProvider = { webView },
                scaledPixels = ::getScaledPixels,
                onSwipeDismiss = ::triggerSwipeDismissAction,
            )
        gd = GestureDetector(context, gestureListener)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        if (isOrphan) {
            return null
        }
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
        reDrawInApp()
    }

    override fun onLongClick(v: View?): Boolean {
        return true
    }

    override fun onTouch(v: View?, event: MotionEvent): Boolean {
        return gd.onTouchEvent(event) || (event.action == MotionEvent.ACTION_MOVE)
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

    // The touch listener only detects a swipe to dismiss, it is not a click, so performClick is not needed
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun displayHTMLView(inflater: LayoutInflater, container: ViewGroup?): View? {
        try {
            val inAppView = getView(inflater, container)
            val layout = getLayout(inAppView)
            val webView =
                CTInAppWebView(
                    context = inflater.context,
                    widthDp = inAppNotification.width,
                    heightDp = inAppNotification.height,
                    widthPercentage = inAppNotification.widthPercentage,
                    heightPercentage = inAppNotification.heightPercentage,
                    aspectRatio = inAppNotification.aspectRatio,
                    fontScalingEnabled = config.isInAppFontScalingEnabled(),
                )
            this.webView = webView
            val webViewClient = InAppWebViewClient(this)
            webView.setWebViewClient(webViewClient)
            // Attach the swipe/pan gesture only when swipe-to-dismiss is enabled and there is no close
            // button. When swipeToDismiss == false, the gesture is not attached at all.
            if (isSwipeToDismissEnabled()) {
                webView.setOnTouchListener(this)
            }
            webView.setOnLongClickListener(this)

            if (inAppNotification.isJsEnabled) {
                // Application context, not the Fragment's Activity: instanceWithConfig may retain
                // the Context for the instance's lifetime, which would leak the Activity.
                val instance = CleverTapAPI.instanceWithConfig(activity?.applicationContext, config)
                val ctWebInterface = CTWebInterface(instance, this)
                webView.setJavaScriptInterface(ctWebInterface)
            }

            layout?.addView(webView)
            return inAppView
        } catch (t: Throwable) {
            config.logger.verbose(config.accountId, "Fragment view not created", t)
            return null
        }
    }

    private fun reDrawInApp() {
        val webView = this.webView ?: return
        webView.updateDimension()
        val html = inAppNotification.html ?: return
        webView.loadInAppHtml(html)
    }
}
