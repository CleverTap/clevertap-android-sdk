package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.ZeroBezelTemplateData

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal open class ZeroBezelSmallContentView(
    context: Context,
    renderer: TemplateRenderer,
    data: ZeroBezelTemplateData,
    layoutId: Int = R.layout.cv_small_zero_bezel,
) : SmallContentView(context, renderer, data.baseContent, layoutId) {

    init {
        val isMediaLoaded =
            data.showCollapsedBackgroundImage &&
                setCustomContentViewMedia(
                    layoutId = R.layout.image_view_dynamic_relative,
                    gifUrl = data.collapsedMediaData.gif.url,
                    bigImageUrl = data.collapsedMediaData.bigImage.url,
                    scaleType = data.collapsedMediaData.scaleType,
                    altText = data.collapsedMediaData.bigImage.altText,
                    gifFrames = data.collapsedMediaData.gif.numberOfFrames,
                )
        if (!isMediaLoaded) {
            if (data.showCollapsedBackgroundImage) {
                PTLog.debug("Download failed for all media in ZeroBezel Collapsed Notification. Not showing the image")
            }
            remoteView.setViewVisibility(R.id.big_media_configurable, View.GONE)
            remoteView.setViewVisibility(R.id.zero_bezel_scrim, View.GONE)
        }
    }
}
