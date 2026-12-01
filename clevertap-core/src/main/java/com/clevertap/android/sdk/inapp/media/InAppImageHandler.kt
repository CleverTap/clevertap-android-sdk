package com.clevertap.android.sdk.inapp.media

import android.view.View
import android.widget.ImageView
import android.widget.RelativeLayout
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.CTInAppNotificationMedia
import com.clevertap.android.sdk.inapp.images.FileResourceProvider

/**
 * Handler for static image media in InApp notifications. Stateless — only [setup] is meaningful; all lifecycle methods
 * are no-ops.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppImageHandler(
    private val media: CTInAppNotificationMedia,
    private val resourceProvider: FileResourceProvider,
) : InAppMediaHandler {

    override fun setup(
        relativeLayout: RelativeLayout?,
        config: InAppMediaConfig,
        clickListener: View.OnClickListener?,
    ) {
        val bitmap = resourceProvider.cachedInAppImageV1(media.mediaUrl) ?: return
        val layout = relativeLayout ?: return
        val imageView = layout.findViewById<ImageView>(config.imageViewId) ?: return
        imageView.setContentDescriptionOrDefault(
            media.contentDescription,
            imageView.context.getString(R.string.ct_inapp_img),
        )
        imageView.setImageBitmap(bitmap)
        imageView.visibility = View.VISIBLE
        if (config.clickableMedia && clickListener != null) {
            imageView.tag = 0
            imageView.setOnClickListener(clickListener)
        }
    }
}
