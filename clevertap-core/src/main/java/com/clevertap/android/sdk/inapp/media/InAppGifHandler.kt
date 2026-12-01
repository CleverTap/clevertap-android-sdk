package com.clevertap.android.sdk.inapp.media

import android.view.View
import android.widget.ImageView
import android.widget.RelativeLayout
import androidx.annotation.RestrictTo
import androidx.lifecycle.LifecycleOwner
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.gif.GifImageView
import com.clevertap.android.sdk.inapp.CTInAppNotificationMedia
import com.clevertap.android.sdk.inapp.images.FileResourceProvider

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppGifHandler(
    private val media: CTInAppNotificationMedia,
    private val resourceProvider: FileResourceProvider,
) : InAppMediaHandler {

    private var gifImageView: GifImageView? = null

    override fun setup(
        relativeLayout: RelativeLayout?,
        config: InAppMediaConfig,
        clickListener: View.OnClickListener?,
    ) {
        if (config.gifImageId == 0) {
            return
        }
        val gifByteArray = resourceProvider.cachedInAppGifV1(media.mediaUrl) ?: return
        gifImageView = relativeLayout?.findViewById(config.gifImageId)
        gifImageView?.let { view ->
            view.setContentDescriptionOrDefault(
                media.contentDescription,
                view.context.getString(R.string.ct_inapp_gif),
            )
        }
        gifImageView?.visibility = View.VISIBLE
        gifImageView?.setBytes(gifByteArray)
        gifImageView?.startAnimation()
        if (config.clickableMedia && clickListener != null) {
            gifImageView?.tag = 0
            gifImageView?.setOnClickListener(clickListener)
        }
        relativeLayout?.findViewById<ImageView>(config.imageViewId)?.visibility = View.GONE
    }

    override fun onStart(owner: LifecycleOwner) {
        gifImageView?.let { view ->
            view.setBytes(resourceProvider.cachedInAppGifV1(media.mediaUrl))
            view.startAnimation()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        gifImageView?.clear()
    }

    override fun cleanup() {
        gifImageView?.clear()
        gifImageView = null
    }
}
