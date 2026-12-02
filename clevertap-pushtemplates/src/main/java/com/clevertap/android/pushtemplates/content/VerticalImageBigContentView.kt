package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.text.Html
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.VerticalImageTemplateData
import com.clevertap.android.pushtemplates.isNotNullAndEmpty

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class VerticalImageBigContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: VerticalImageTemplateData,
    extras: Bundle,
) : VerticalImageContentView(context, renderer, R.layout.vertical_image_big, extras) {

    /** This template's picture has a declared size, so the reference comes from the layout. */
    override val imageStyleReferenceDimen: Int
        get() = R.dimen.pt_image_style_reference_vertical

    init {
        setCustomContentViewBasicKeys(data.baseContent.textData.subtitle, data.baseContent.colorData.metaColor)
        setCustomContentViewSmallIcon(renderer.smallIconBitmap, renderer.smallIcon)
        setCustomContentViewTitle(data.baseContent.textData.title)
        setCustomContentViewMessage(data.baseContent.textData.message)
        setCustomContentViewMessageSummary(data.baseContent.textData.messageSummary)
        setCustomTextColour(data.baseContent.colorData.titleColor, R.id.title)
        setCustomBackgroundColour(data.baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomTextColour(data.baseContent.colorData.messageColor, R.id.msg)

        setCustomContentViewMedia(
            layoutId = R.layout.image_view_dynamic_linear,
            gifUrl = data.mediaData.gif.url,
            bigImageUrl = data.mediaData.bigImage.url,
            scaleType = data.mediaData.scaleType,
            altText = data.mediaData.bigImage.altText,
            gifFrames = data.mediaData.gif.numberOfFrames,
            imageBorderData = data.mediaData.imageBorderData,
        )

        setAdditionalText(data.text1, R.id.vertical_img_text1, data.text1Color)
        setAdditionalText(data.text2, R.id.vertical_img_text2, data.text2Color)

        setupButton(data.buttonData, renderer.notificationId)
    }

    private fun setAdditionalText(text: String?, viewId: Int, color: String?) {
        if (text.isNotNullAndEmpty()) {
            remoteView.setViewVisibility(viewId, View.VISIBLE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                remoteView.setTextViewText(viewId, Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY))
            } else {
                remoteView.setTextViewText(viewId, Html.fromHtml(text))
            }
            setCustomTextColour(color, viewId)
        }
    }
}
