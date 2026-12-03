package com.clevertap.android.pushtemplates.content

import android.content.Context
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.TimerTemplateData

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class TimerBigContentView(
    context: Context,
    timerEnd: Long?,
    renderer: TemplateRenderer,
    data: TimerTemplateData,
) : TimerSmallContentView(context, timerEnd, renderer, data, R.layout.timer) {

    init {
        val baseContent = data.baseContent
        setCustomBackgroundColour(baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomContentViewMessageSummary(baseContent.textData.messageSummary)
        setCustomContentViewMedia(
            layoutId = R.layout.image_view_dynamic_linear,
            gifUrl = data.mediaData.gif.url,
            bigImageUrl = data.mediaData.bigImage.url,
            scaleType = data.mediaData.scaleType,
            altText = data.mediaData.bigImage.altText,
            gifFrames = data.mediaData.gif.numberOfFrames,
            imageBorderData = data.mediaData.imageBorderData,
        )
    }
}
