package com.clevertap.android.pushtemplates.styles

import android.app.PendingIntent
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.FiveIconsTemplateData
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.content.ContentView
import com.clevertap.android.pushtemplates.content.FIVE_ICON_CONTENT_PENDING_INTENT
import com.clevertap.android.pushtemplates.content.FiveIconBigContentView
import com.clevertap.android.pushtemplates.content.FiveIconSmallContentView
import com.clevertap.android.pushtemplates.content.PendingIntentFactory
import com.clevertap.android.sdk.Constants

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class FiveIconStyle(
    private val data: FiveIconsTemplateData,
    renderer: TemplateRenderer,
    private var extras: Bundle,
) : Style(data.baseContent, renderer) {

    lateinit var fiveIconSmallContentView: ContentView
    lateinit var fiveIconBigContentView: ContentView

    override fun makeSmallContentRemoteView(context: Context, renderer: TemplateRenderer): RemoteViews {
        fiveIconSmallContentView = FiveIconSmallContentView(context, renderer, data, extras)
        return fiveIconSmallContentView.remoteView
    }

    override fun makeBigContentRemoteView(context: Context, renderer: TemplateRenderer): RemoteViews {
        fiveIconBigContentView = FiveIconBigContentView(context, renderer, data, extras)
        return fiveIconBigContentView.remoteView
    }

    override fun makePendingIntent(
        context: Context,
        extras: Bundle,
        notificationId: Int,
    ): PendingIntent? {
        return PendingIntentFactory.getPendingIntent(
            context = context,
            notificationId = notificationId,
            extras = extras,
            isLauncher = true,
            identifier = FIVE_ICON_CONTENT_PENDING_INTENT,
            deepLink = extras.getString(Constants.DEEP_LINK_KEY),
        )
    }

    override fun makeDismissIntent(
        context: Context,
        extras: Bundle,
        notificationId: Int,
    ): PendingIntent? {
        return null
    }
}
