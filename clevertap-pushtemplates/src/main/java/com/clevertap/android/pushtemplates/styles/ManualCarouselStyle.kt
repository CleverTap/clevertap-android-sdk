package com.clevertap.android.pushtemplates.styles

import android.app.PendingIntent
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.RestrictTo
import androidx.core.app.NotificationCompat
import com.clevertap.android.pushtemplates.ManualCarouselTemplateData
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.content.MANUAL_CAROUSEL_CONTENT_PENDING_INTENT
import com.clevertap.android.pushtemplates.content.MANUAL_CAROUSEL_DISMISS_PENDING_INTENT
import com.clevertap.android.pushtemplates.content.ManualCarouselContentView
import com.clevertap.android.pushtemplates.content.PendingIntentFactory
import com.clevertap.android.pushtemplates.content.SmallContentView

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ManualCarouselStyle(
    private val data: ManualCarouselTemplateData,
    renderer: TemplateRenderer,
    private var extras: Bundle,
) : Style(data.carouselData.baseContent, renderer) {

    private val actionButtonsHandler = ActionButtonsHandler(renderer)

    override fun makeSmallContentRemoteView(
        context: Context,
        renderer: TemplateRenderer,
    ): RemoteViews {
        return SmallContentView(context, renderer, data.carouselData.baseContent).remoteView
    }

    override fun makeBigContentRemoteView(
        context: Context,
        renderer: TemplateRenderer,
    ): RemoteViews {
        return ManualCarouselContentView(context, renderer, data, extras).remoteView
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
            identifier = MANUAL_CAROUSEL_CONTENT_PENDING_INTENT,
            deepLink = data.carouselData.baseContent.deepLinkList.getOrNull(0),
        )
    }

    override fun makeDismissIntent(
        context: Context,
        extras: Bundle,
        notificationId: Int,
    ): PendingIntent? {
        return PendingIntentFactory.getPendingIntent(
            context = context,
            notificationId = notificationId,
            extras = extras,
            isLauncher = false,
            identifier = MANUAL_CAROUSEL_DISMISS_PENDING_INTENT,
        )
    }

    override fun builderFromStyle(
        context: Context,
        extras: Bundle,
        notificationId: Int,
        nb: NotificationCompat.Builder,
    ): NotificationCompat.Builder {
        val builder = super.builderFromStyle(context, extras, notificationId, nb)
        return actionButtonsHandler.addActionButtons(context, extras, notificationId, builder)
    }
}
