package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.text.Html
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.ImageBorderData
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.PTScaleType
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.Utils
import com.clevertap.android.pushtemplates.bakedInto
import com.clevertap.android.pushtemplates.isNotNullAndEmpty
import com.clevertap.android.pushtemplates.media.GifResult
import com.clevertap.android.pushtemplates.media.TemplateMediaManager
import com.clevertap.android.pushtemplates.usesNativeImageStyling

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal open class ContentView(
    internal var context: Context,
    layoutId: Int,
    internal val templateMediaManager: TemplateMediaManager,
) {

    internal var remoteView: RemoteViews = RemoteViews(context.packageName, layoutId)

    fun setCustomContentViewBasicKeys(subtitle: String?, metaColor: String?) {
        remoteView.setTextViewText(R.id.app_name, Utils.getApplicationName(context))
        remoteView.setTextViewText(R.id.timestamp, Utils.getTimeStamp(context, System.currentTimeMillis()))
        if (subtitle != null && subtitle.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                remoteView.setTextViewText(
                    R.id.subtitle,
                    Html.fromHtml(subtitle, Html.FROM_HTML_MODE_LEGACY),
                )
            } else {
                remoteView.setTextViewText(R.id.subtitle, Html.fromHtml(subtitle))
            }
        } else {
            remoteView.setViewVisibility(R.id.subtitle, View.GONE)
            remoteView.setViewVisibility(R.id.sep_subtitle, View.GONE)
        }

        listOf(R.id.app_name, R.id.timestamp, R.id.subtitle).forEach { resId -> setCustomTextColour(metaColor, resId) }

        setDotSep(metaColor)
    }

    private fun setDotSep(metaColor: String?) {
        try {
            Utils.setBitMapColour(
                context = context,
                resourceID = R.drawable.pt_dot_sep,
                clr = metaColor,
                defaultClr = PTConstants.PT_META_CLR_DEFAULTS,
            )
        } catch (_: NullPointerException) {
            PTLog.debug("NPE while setting dot sep color")
        }
    }

    fun setCustomContentViewTitle(title: String?) {
        if (title.isNotNullAndEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                remoteView.setTextViewText(
                    R.id.title,
                    Html.fromHtml(title, Html.FROM_HTML_MODE_LEGACY),
                )
            } else {
                remoteView.setTextViewText(R.id.title, Html.fromHtml(title))
            }
        }
    }

    fun setCustomContentViewMessage(message: String?) {
        if (message.isNotNullAndEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                remoteView.setTextViewText(
                    R.id.msg,
                    Html.fromHtml(message, Html.FROM_HTML_MODE_LEGACY),
                )
            } else {
                remoteView.setTextViewText(R.id.msg, Html.fromHtml(message))
            }
        }
    }

    fun setCustomContentViewSmallIcon(smallIconBitmap: Bitmap?, smallIconResourceID: Int) {
        if (smallIconBitmap != null) {
            remoteView.setImageViewBitmap(R.id.small_icon, smallIconBitmap)
        } else {
            remoteView.setImageViewResource(R.id.small_icon, smallIconResourceID)
        }
    }

    fun setCustomContentViewLargeIcon(ptLargeIcon: String?) {
        val shouldHide =
            ptLargeIcon?.takeIf { it.isNotBlank() }?.let { loadImageURLIntoRemoteView(R.id.large_icon, it, remoteView) }
                ?: true

        remoteView.setViewVisibility(
            R.id.large_icon,
            if (shouldHide) {
                View.GONE
            } else {
                View.VISIBLE
            },
        )
    }

    fun setCustomBackgroundColour(bgColor: String?, resId: Int) {
        bgColor
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                Utils.getColourOrNull(it)?.let { color ->
                    remoteView.setInt(
                        resId,
                        "setBackgroundColor",
                        color,
                    )
                }
            }
    }

    fun setCustomTextColour(textColor: String?, resId: Int) {
        textColor
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                Utils.getColourOrNull(it)?.let { color ->
                    remoteView.setTextColor(
                        resId,
                        color,
                    )
                }
            }
    }

    fun setCustomContentViewMedia(
        layoutId: Int,
        gifUrl: String?,
        bigImageUrl: String?,
        scaleType: PTScaleType,
        altText: String,
        gifFrames: Int,
        imageBorderData: ImageBorderData? = null,
    ): Boolean {
        // GIFs are not styled.
        val isGifLoaded =
            setCustomContentViewGIF(
                gifUrl = gifUrl,
                altText = altText,
                scaleType = scaleType,
                numberOfFrames = gifFrames,
                layoutId = layoutId,
            )
        return if (isGifLoaded) {
            true
        } else {
            setCustomContentViewBigImage(
                imageUrl = bigImageUrl,
                scaleType = scaleType,
                altText = altText,
                imageBorderData = imageBorderData,
            )
        }
    }

    fun setCustomContentViewBigImage(
        imageUrl: String?,
        scaleType: PTScaleType,
        altText: String,
        imageBorderData: ImageBorderData? = null,
    ): Boolean {
        if (imageUrl.isNullOrBlank()) {
            return false
        }

        val imageViewId =
            when (scaleType) {
                PTScaleType.FIT_CENTER -> R.id.big_image_fitCenter
                PTScaleType.CENTER_CROP -> R.id.big_image
            }

        val loaded =
            !loadImageURLIntoRemoteView(
                imageViewID = imageViewId,
                imageUrl = imageUrl,
                remoteViews = remoteView,
                altText = altText,
                imageBorderData = imageBorderData.bakedInto(scaleType),
            )

        if (loaded) {
            remoteView.setViewVisibility(imageViewId, View.VISIBLE)
            applyNativeImageStyling(
                remoteViews = remoteView,
                imageViewId = imageViewId,
                border = imageBorderData,
                scaleType = scaleType,
            )
            remoteView.setViewVisibility(R.id.big_image_configurable, View.VISIBLE)
        } else {
            remoteView.setViewVisibility(R.id.big_media_configurable, View.GONE)
        }
        return loaded
    }

    fun setCustomContentViewGIF(
        gifUrl: String?,
        altText: String,
        scaleType: PTScaleType,
        numberOfFrames: Int,
        layoutId: Int,
    ): Boolean {
        val gifResult = templateMediaManager.getGifFrames(gifUrl, numberOfFrames)

        if (gifResult is GifResult.Error) {
            PTLog.debug("${gifResult.reason}. Falling back to static image")
            return false
        }

        val (frames, duration) = gifResult as GifResult.Success

        val extractedFramesSize = frames.size
        val flipInterval = duration / extractedFramesSize
        PTLog.debug("Total duration: " + duration + "ms")
        PTLog.debug("Flip interval: " + flipInterval + "ms")

        val imageViewId =
            when (scaleType) {
                PTScaleType.FIT_CENTER -> R.id.big_image_fitCenter
                PTScaleType.CENTER_CROP -> R.id.big_image
            }

        for (frame in frames) {
            val frameRemoteViews = RemoteViews(context.getPackageName(), layoutId)
            frameRemoteViews.setImageViewBitmap(imageViewId, frame)
            frameRemoteViews.setViewVisibility(imageViewId, View.VISIBLE)
            remoteView.addView(R.id.view_flipper, frameRemoteViews)
        }

        if (!TextUtils.isEmpty(altText)) {
            remoteView.setContentDescription(R.id.view_flipper, altText)
        }

        remoteView.setInt(R.id.view_flipper, "setFlipInterval", flipInterval)
        remoteView.setViewVisibility(R.id.view_flipper, View.VISIBLE)

        return true
    }

    protected open val imageStyleReferenceDimen: Int
        get() = R.dimen.pt_image_style_reference

    /** Draws the corner radius and border with the views for CENTER_CROP images on API 31+. */
    fun applyNativeImageStyling(
        remoteViews: RemoteViews,
        imageViewId: Int,
        border: ImageBorderData?,
        scaleType: PTScaleType,
    ) {
        if (border == null || !border.isActive || !scaleType.usesNativeImageStyling()) {
            return
        }
        if (VERSION.SDK_INT >= VERSION_CODES.S) {
            applyNativeImageStylingS(remoteViews, imageViewId, border)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyNativeImageStylingS(
        remoteViews: RemoteViews,
        imageViewId: Int,
        border: ImageBorderData,
    ) {
        val referencePx = context.resources.getDimension(imageStyleReferenceDimen).toInt()
        val radiusPx =
            NotificationBitmapUtils.resolveCornerRadiusPx(
                referencePx,
                border.cornerRadiusPercent,
            )
        val borderPx =
            if (border.hasBorder) {
                NotificationBitmapUtils.resolveBorderWidthPx(referencePx, border.borderWidthValue)
            } else {
                0f
            }
        val borderColor = border.borderColor

        PTLog.debug(
            "Native image styling: corner radius ${border.cornerRadiusPercent}% -> ${radiusPx}px, " +
                "border width ${border.borderWidthValue} -> ${borderPx}px",
        )

        if (borderPx > 0f && borderColor != null) {
            remoteViews.setInt(R.id.big_image_frame, "setBackgroundColor", borderColor)
            remoteViews.setViewOutlinePreferredRadius(R.id.big_image_frame, radiusPx, TypedValue.COMPLEX_UNIT_PX)
            for (side in
                intArrayOf(
                    RemoteViews.MARGIN_LEFT,
                    RemoteViews.MARGIN_TOP,
                    RemoteViews.MARGIN_RIGHT,
                    RemoteViews.MARGIN_BOTTOM,
                )) {
                remoteViews.setViewLayoutMargin(imageViewId, side, borderPx, TypedValue.COMPLEX_UNIT_PX)
            }
        }
        val innerRadius = (radiusPx - borderPx).coerceAtLeast(0f)
        remoteViews.setViewOutlinePreferredRadius(imageViewId, innerRadius, TypedValue.COMPLEX_UNIT_PX)
    }

    /**
     * Loads an image URL into a RemoteView.
     *
     * @return true when the image could not be loaded and the view should fall back, false when it was set.
     *
     * INVARIANT: When this method returns false, the imageUrl parameter is guaranteed to be non-null, non-blank, and
     * start with "https". This invariant is enforced by getImageBitmap validation.
     */
    fun loadImageURLIntoRemoteView(
        imageViewID: Int,
        imageUrl: String?,
        remoteViews: RemoteViews,
        altText: String? = null,
        imageBorderData: ImageBorderData? = null,
    ): Boolean {
        val referencePx = context.resources.getDimension(imageStyleReferenceDimen).toInt()
        val image =
            templateMediaManager.getStyledImageBitmap(
                imageUrl,
                imageBorderData,
                NotificationBitmapUtils.resolveStyledImageMaxHeightPx(referencePx),
            )
        if (image != null) {
            remoteViews.setImageViewBitmap(imageViewID, image)
            if (!TextUtils.isEmpty(altText)) {
                remoteViews.setContentDescription(imageViewID, altText)
            }
            return false
        } else {
            PTLog.debug("Image was not perfect. URL:$imageUrl hiding image view")
            return true
        }
    }

    fun setCustomContentViewMessageSummary(messageSummary: String?) {
        if (messageSummary.isNotNullAndEmpty()) {
            if (VERSION.SDK_INT >= VERSION_CODES.N) {
                remoteView.setTextViewText(
                    R.id.msg,
                    Html.fromHtml(messageSummary, Html.FROM_HTML_MODE_LEGACY),
                )
            } else {
                remoteView.setTextViewText(R.id.msg, Html.fromHtml(messageSummary))
            }
        }
    }
}
