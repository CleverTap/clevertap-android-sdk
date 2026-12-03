package com.clevertap.android.pushtemplates.content

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.BasicTemplateData
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal open class BigImageContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: BasicTemplateData,
    layoutId: Int = R.layout.image_only_big,
) : ActionButtonsContentView(context, renderer, layoutId) {

    init {
        setCustomContentViewBasicKeys(
            data.baseContent.textData.subtitle,
            data.baseContent.colorData.metaColor,
        )
        setCustomContentViewTitle(data.baseContent.textData.title)
        setCustomContentViewMessage(data.baseContent.textData.message)
        setCustomBackgroundColour(data.baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomTextColour(data.baseContent.colorData.titleColor, R.id.title)
        setCustomTextColour(data.baseContent.colorData.messageColor, R.id.msg)
        setCustomContentViewMessageSummary(data.baseContent.textData.messageSummary)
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
        setCustomContentViewLargeIcon(data.baseContent.iconData.largeIcon)
    }
}
