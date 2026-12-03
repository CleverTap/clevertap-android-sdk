package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.VerticalImageTemplateData

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class VerticalImageSmallContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: VerticalImageTemplateData,
    extras: Bundle,
) : VerticalImageContentView(context, renderer, R.layout.vertical_image_small, extras) {

    /** The collapsed thumbnail is far smaller than the expanded picture, so it has its own reference. */
    override val imageStyleReferenceDimen: Int
        get() = R.dimen.pt_image_style_reference_vertical_collapsed

    init {
        setCustomContentViewBasicKeys(data.baseContent.textData.subtitle, data.baseContent.colorData.metaColor)
        setCustomContentViewSmallIcon(renderer.smallIconBitmap, renderer.smallIcon)
        setCustomContentViewTitle(data.baseContent.textData.title)
        setCustomTextColour(data.baseContent.colorData.titleColor, R.id.title)
        setCustomContentViewMessage(data.baseContent.textData.message)
        setCustomTextColour(data.baseContent.colorData.messageColor, R.id.msg)
        setCustomBackgroundColour(data.baseContent.colorData.backgroundColor, R.id.content_view_small)

        val mediaData = data.collapsedMediaData
        if (mediaData != null) {
            setCustomContentViewMedia(
                layoutId = R.layout.image_view_dynamic_relative,
                gifUrl = mediaData.gif.url,
                bigImageUrl = mediaData.bigImage.url,
                scaleType = mediaData.scaleType,
                altText = mediaData.bigImage.altText,
                gifFrames = mediaData.gif.numberOfFrames,
                imageBorderData = mediaData.imageBorderData,
            )
        } else {
            remoteView.setViewVisibility(R.id.big_media_configurable, View.GONE)
        }

        setupButton(data.collapsedButtonData, renderer.notificationId, isCollapsed = true)
    }
}
