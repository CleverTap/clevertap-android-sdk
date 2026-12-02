package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.BaseContent
import com.clevertap.android.pushtemplates.ManualCarouselTemplateData
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.PTScaleType
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.bakedInto
import com.clevertap.android.sdk.Constants
import java.util.ArrayList

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class ManualCarouselContentView(
    context: Context,
    private val renderer: TemplateRenderer,
    data: ManualCarouselTemplateData,
    extras: Bundle,
) :
    ActionButtonsContentView(
        context,
        renderer,
        R.layout.manual_carousel,
    ) {

    init {
        val baseContent = data.carouselData.baseContent
        setupBaseContent(baseContent, renderer)

        val scaleType = data.carouselData.scaleType
        val deepLinkList = baseContent.deepLinkList

        remoteView.setViewVisibility(R.id.leftArrowPos0, View.VISIBLE)
        remoteView.setViewVisibility(R.id.rightArrowPos0, View.VISIBLE)

        var imageCounter = 0
        var isFirstImageOk = false
        var currentPosition = 0
        val tempImageList = ArrayList<String>()
        val imageViewId =
            when (scaleType) {
                PTScaleType.FIT_CENTER -> R.id.big_image_fitCenter
                PTScaleType.CENTER_CROP -> R.id.big_image
            }

        data.carouselData.imageList.forEachIndexed { index, imageData ->
            val imageUrl = imageData.url
            val altText = imageData.altText
            val tempRemoteView = RemoteViews(context.packageName, R.layout.image_view_dynamic_relative)

            val fallback =
                loadImageURLIntoRemoteView(
                    imageViewID = imageViewId,
                    imageUrl = imageUrl,
                    remoteViews = tempRemoteView,
                    altText = null,
                    imageBorderData = data.carouselData.imageBorderData.bakedInto(scaleType),
                )

            if (!fallback) {
                if (!isFirstImageOk) {
                    currentPosition = index
                    isFirstImageOk = true
                }

                tempRemoteView.setViewVisibility(imageViewId, View.VISIBLE)
                applyNativeImageStyling(
                    remoteViews = tempRemoteView,
                    imageViewId = imageViewId,
                    border = data.carouselData.imageBorderData,
                    scaleType = scaleType,
                )
                val centerRemoteView = tempRemoteView.clone()
                val rightRemoteView = tempRemoteView.clone()
                val leftRemoteView = tempRemoteView.clone()

                centerRemoteView.setContentDescription(imageViewId, altText)
                rightRemoteView.setContentDescription(imageViewId, altText)
                leftRemoteView.setContentDescription(imageViewId, altText)

                remoteView.addView(R.id.carousel_image_right, rightRemoteView)
                remoteView.addView(R.id.carousel_image_left, leftRemoteView)
                remoteView.addView(R.id.carousel_image, centerRemoteView)

                imageCounter++
                tempImageList.add(imageUrl!!)
            } else {
                if (imageCounter < deepLinkList.size) {
                    deepLinkList.removeAt(imageCounter)
                }
                PTLog.debug("Skipping Image in Manual Carousel.")
            }
        }

        if (imageCounter == 0) {
            PTLog.debug("Download failed for all images in Manual Carousel. Not showing the image")
            remoteView.setViewVisibility(R.id.view_flipper, View.GONE)
        } else {
            setupCarouselNavigation(context, data, extras, currentPosition, tempImageList, deepLinkList)
        }
    }

    private fun setupBaseContent(baseContent: BaseContent, renderer: TemplateRenderer) {
        setCustomContentViewBasicKeys(
            baseContent.textData.subtitle,
            baseContent.colorData.metaColor,
        )
        setCustomContentViewTitle(baseContent.textData.title)
        setCustomContentViewMessage(baseContent.textData.message)
        setCustomContentViewMessageSummary(baseContent.textData.messageSummary)
        setCustomBackgroundColour(baseContent.colorData.backgroundColor, R.id.content_view_big)
        setCustomTextColour(baseContent.colorData.titleColor, R.id.title)
        setCustomTextColour(baseContent.colorData.messageColor, R.id.msg)
        setCustomContentViewSmallIcon(renderer.smallIconBitmap, renderer.smallIcon)
        setCustomContentViewLargeIcon(baseContent.iconData.largeIcon)
    }

    private fun setupCarouselNavigation(
        context: Context,
        data: ManualCarouselTemplateData,
        extras: Bundle,
        currentPosition: Int,
        tempImageList: ArrayList<String>,
        deepLinkList: ArrayList<String>,
    ) {
        if (
            data.carouselType == null ||
                !data.carouselType.equals(
                    PTConstants.PT_MANUAL_CAROUSEL_FILMSTRIP,
                    ignoreCase = true,
                )
        ) {
            remoteView.setViewVisibility(R.id.carousel_image_right, View.GONE)
            remoteView.setViewVisibility(R.id.carousel_image_left, View.GONE)
        }

        if (extras.containsKey(PTConstants.PT_RIGHT_SWIPE)) {
            val rightSwipe = extras.getBoolean(PTConstants.PT_RIGHT_SWIPE)
            val currPosition = extras.getInt(PTConstants.PT_MANUAL_CAROUSEL_CURRENT)
            val newPosition: Int

            val nextPosition: Int =
                if (currPosition == tempImageList.size - 1) {
                    0
                } else {
                    currPosition + 1
                }

            val prevPosition: Int =
                if (currPosition == 0) {
                    tempImageList.size - 1
                } else {
                    currPosition - 1
                }

            remoteView.setDisplayedChild(R.id.carousel_image, currPosition)
            remoteView.setDisplayedChild(R.id.carousel_image_right, nextPosition)
            remoteView.setDisplayedChild(R.id.carousel_image_left, prevPosition)

            if (rightSwipe) {
                newPosition = nextPosition
                remoteView.showNext(R.id.carousel_image)
                remoteView.showNext(R.id.carousel_image_right)
                remoteView.showNext(R.id.carousel_image_left)
            } else {
                newPosition = prevPosition
                remoteView.showPrevious(R.id.carousel_image)
                remoteView.showPrevious(R.id.carousel_image_right)
                remoteView.showPrevious(R.id.carousel_image_left)
            }

            val dl: String =
                when {
                    deepLinkList.isEmpty() -> ""
                    newPosition < deepLinkList.size -> deepLinkList[newPosition]
                    else -> deepLinkList.first()
                }

            extras.putInt(PTConstants.PT_MANUAL_CAROUSEL_CURRENT, newPosition)
            extras.remove(PTConstants.PT_RIGHT_SWIPE)
            extras.putString(Constants.DEEP_LINK_KEY, dl)
            extras.putInt(PTConstants.PT_MANUAL_CAROUSEL_FROM, currPosition)

            remoteView.setOnClickPendingIntent(
                R.id.rightArrowPos0,
                PendingIntentFactory.getPendingIntent(
                    context = context,
                    notificationId = renderer.notificationId,
                    extras = extras,
                    isLauncher = false,
                    identifier = MANUAL_CAROUSEL_RIGHT_ARROW_PENDING_INTENT,
                ),
            )

            remoteView.setOnClickPendingIntent(
                R.id.leftArrowPos0,
                PendingIntentFactory.getPendingIntent(
                    context = context,
                    notificationId = renderer.notificationId,
                    extras = extras,
                    isLauncher = false,
                    identifier = MANUAL_CAROUSEL_LEFT_ARROW_PENDING_INTENT,
                ),
            )
        } else {
            remoteView.setDisplayedChild(R.id.carousel_image_right, 1)
            remoteView.setDisplayedChild(R.id.carousel_image, 0)
            remoteView.setDisplayedChild(
                R.id.carousel_image_left,
                tempImageList.size - 1,
            )

            extras.putInt(
                PTConstants.PT_MANUAL_CAROUSEL_CURRENT,
                currentPosition,
            )
            extras.putStringArrayList(PTConstants.PT_IMAGE_LIST, tempImageList)
            extras.putStringArrayList(PTConstants.PT_DEEPLINK_LIST, deepLinkList)

            if (deepLinkList.isNotEmpty()) {
                extras.putString(Constants.DEEP_LINK_KEY, deepLinkList[0])
            }
            extras.putInt(PTConstants.PT_MANUAL_CAROUSEL_FROM, 0)
            remoteView.setOnClickPendingIntent(
                R.id.rightArrowPos0,
                PendingIntentFactory.getPendingIntent(
                    context = context,
                    notificationId = renderer.notificationId,
                    extras = extras,
                    isLauncher = false,
                    identifier = MANUAL_CAROUSEL_RIGHT_ARROW_PENDING_INTENT,
                ),
            )

            remoteView.setOnClickPendingIntent(
                R.id.leftArrowPos0,
                PendingIntentFactory.getPendingIntent(
                    context = context,
                    notificationId = renderer.notificationId,
                    extras = extras,
                    isLauncher = false,
                    identifier = MANUAL_CAROUSEL_LEFT_ARROW_PENDING_INTENT,
                ),
            )
        }
    }
}
