package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.ZeroBezelTemplateData

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ZeroBezelBigContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: ZeroBezelTemplateData,
) : ActionButtonsContentView(context, renderer, R.layout.zero_bezel) {

    init {
        setCustomContentViewBasicKeys(data.baseContent.textData.subtitle, data.baseContent.colorData.metaColor)
        setCustomContentViewTitle(data.baseContent.textData.title)
        setCustomContentViewMessage(data.baseContent.textData.message)
        setCustomContentViewMessageSummary(data.baseContent.textData.messageSummary)
        setCustomTextColour(data.baseContent.colorData.titleColor, R.id.title)
        setCustomBackgroundColour(data.baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomTextColour(data.baseContent.colorData.messageColor, R.id.msg)
        setCustomContentViewSmallIcon(renderer.smallIconBitmap, renderer.smallIcon)

        val isMediaLoaded =
            setCustomContentViewMedia(
                layoutId = R.layout.image_view_dynamic_relative,
                gifUrl = data.mediaData.gif.url,
                bigImageUrl = data.mediaData.bigImage.url,
                scaleType = data.mediaData.scaleType,
                altText = data.mediaData.bigImage.altText,
                gifFrames = data.mediaData.gif.numberOfFrames,
            )
        if (!isMediaLoaded) {
            PTLog.debug("Download failed for all media in ZeroBezel Expanded Notification. Not showing the image")
            remoteView.setViewVisibility(R.id.zero_bezel_scrim, View.GONE)
        }
    }
}
