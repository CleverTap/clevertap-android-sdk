package com.clevertap.android.sdk.inapp

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.os.Build
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import java.lang.ref.WeakReference

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppWebViewClient(
    host: InAppWebInteraction,
    private val onPageFinished: ((WebView) -> Unit)? = null,
) : WebViewClient() {
    private val hostWr = WeakReference(host)

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        onPageFinished?.invoke(view)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
        hostWr.get()?.openActionUrl(url) ?: Logger.v("InAppWebViewClient : Android view is gone, not opening url")
        return true
    }

    @SuppressLint("UseRequiresApi")
    @TargetApi(Build.VERSION_CODES.N)
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        request.url?.toString()?.let { url ->
            hostWr.get()?.openActionUrl(url) ?: Logger.v("InAppWebViewClient : Android view is gone, not opening url")
        } ?: Logger.v("InAppWebViewClient : Url to open is null; not processing")
        return true
    }
}
