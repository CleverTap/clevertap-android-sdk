package com.clevertap.android.pushtemplates.styles

import android.app.PendingIntent
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import androidx.annotation.RestrictTo
import androidx.core.app.NotificationCompat
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.TimerTemplateData
import com.clevertap.android.pushtemplates.content.PendingIntentFactory
import com.clevertap.android.pushtemplates.content.TIMER_CONTENT_PENDING_INTENT
import com.clevertap.android.pushtemplates.content.TimerBigContentView
import com.clevertap.android.pushtemplates.content.TimerSmallContentView

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class TimerStyle(
    private val data: TimerTemplateData,
    renderer: TemplateRenderer,
) : Style(data.baseContent, renderer) {

    private val actionButtonsHandler = ActionButtonsHandler(renderer)

    override fun makeSmallContentRemoteView(context: Context, renderer: TemplateRenderer): RemoteViews? {
        return data.baseContent.notificationBehavior.dismissAfter?.let { dismissAfter ->
            TimerSmallContentView(
                    context = context,
                    timerEnd = dismissAfter,
                    renderer = renderer,
                    data = data,
                )
                .remoteView
        }
    }

    override fun makeBigContentRemoteView(context: Context, renderer: TemplateRenderer): RemoteViews? {
        return data.baseContent.notificationBehavior.dismissAfter?.let { dismissAfter ->
            TimerBigContentView(context = context, timerEnd = dismissAfter, renderer = renderer, data = data).remoteView
        }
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
            identifier = TIMER_CONTENT_PENDING_INTENT,
            deepLink = data.baseContent.deepLinkList.getOrNull(0),
        )
    }

    override fun makeDismissIntent(
        context: Context,
        extras: Bundle,
        notificationId: Int,
    ): PendingIntent? {
        return null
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
