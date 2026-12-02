package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.os.Bundle
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.RatingTemplateData
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.sdk.pushnotification.LaunchPendingIntentFactory
import java.util.Random

/** Number of rating stars; one request code is generated per star. */
private const val STAR_COUNT = 5

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class RatingContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: RatingTemplateData,
    extras: Bundle,
) : ContentView(context, R.layout.rating, renderer.templateMediaManager) {

    init {
        val baseContent = data.baseContent
        setCustomContentViewBasicKeys(
            baseContent.textData.subtitle,
            baseContent.colorData.metaColor,
        )
        setCustomContentViewTitle(baseContent.textData.title)
        setCustomContentViewMessage(baseContent.textData.message)
        setCustomBackgroundColour(baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomTextColour(baseContent.colorData.titleColor, R.id.title)
        setCustomTextColour(baseContent.colorData.messageColor, R.id.msg)
        setCustomContentViewMessageSummary(baseContent.textData.messageSummary)
        setCustomContentViewSmallIcon(renderer.smallIconBitmap, renderer.smallIcon)
        setCustomContentViewMedia(
            layoutId = R.layout.image_view_dynamic_linear,
            gifUrl = data.mediaData.gif.url,
            bigImageUrl = data.mediaData.bigImage.url,
            scaleType = data.mediaData.scaleType,
            altText = data.mediaData.bigImage.altText,
            gifFrames = data.mediaData.gif.numberOfFrames,
            imageBorderData = data.mediaData.imageBorderData,
        )
        setCustomContentViewLargeIcon(baseContent.iconData.largeIcon)

        // Set rating stars
        remoteView.setImageViewResource(R.id.star1, R.drawable.pt_star_outline)
        remoteView.setImageViewResource(R.id.star2, R.drawable.pt_star_outline)
        remoteView.setImageViewResource(R.id.star3, R.drawable.pt_star_outline)
        remoteView.setImageViewResource(R.id.star4, R.drawable.pt_star_outline)
        remoteView.setImageViewResource(R.id.star5, R.drawable.pt_star_outline)

        // Request Codes for all stars are passed as an extra to cancel all pending intents when any of the star is
        // clicked
        extras.putIntArray(
            PTConstants.KEY_REQUEST_CODES,
            IntArray(STAR_COUNT) { Random().nextInt() },
        )

        remoteView.setOnClickPendingIntent(
            R.id.star1,
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = renderer.notificationId,
                extras = extras,
                isLauncher = false,
                identifier = RATING_CLICK1_PENDING_INTENT,
                config = renderer.config,
            ),
        )
        remoteView.setOnClickPendingIntent(
            R.id.star2,
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = renderer.notificationId,
                extras = extras,
                isLauncher = false,
                identifier = RATING_CLICK2_PENDING_INTENT,
                config = renderer.config,
            ),
        )
        remoteView.setOnClickPendingIntent(
            R.id.star3,
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = renderer.notificationId,
                extras = extras,
                isLauncher = false,
                identifier = RATING_CLICK3_PENDING_INTENT,
                config = renderer.config,
            ),
        )
        remoteView.setOnClickPendingIntent(
            R.id.star4,
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = renderer.notificationId,
                extras = extras,
                isLauncher = false,
                identifier = RATING_CLICK4_PENDING_INTENT,
                config = renderer.config,
            ),
        )
        remoteView.setOnClickPendingIntent(
            R.id.star5,
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = renderer.notificationId,
                extras = extras,
                isLauncher = false,
                identifier = RATING_CLICK5_PENDING_INTENT,
                config = renderer.config,
            ),
        )

        if (VERSION.SDK_INT >= VERSION_CODES.S) {
            remoteView.setViewVisibility(R.id.tVRatingConfirmation, View.VISIBLE)
            extras.putInt(PTConstants.PT_NOTIF_ID, renderer.notificationId)
            remoteView.setOnClickPendingIntent(
                R.id.tVRatingConfirmation,
                LaunchPendingIntentFactory.getActivityIntent(extras, context),
            )
        } else {
            remoteView.setViewVisibility(R.id.tVRatingConfirmation, View.GONE)
        }
    }
}
