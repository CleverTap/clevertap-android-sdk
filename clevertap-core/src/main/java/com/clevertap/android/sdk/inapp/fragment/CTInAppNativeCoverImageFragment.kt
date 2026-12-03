package com.clevertap.android.sdk.inapp.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.annotation.RestrictTo
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.applyInsetsWithMarginAdjustment
import com.clevertap.android.sdk.customviews.CloseImageView
import com.clevertap.android.sdk.inapp.media.InAppMediaConfig
import com.clevertap.android.sdk.inapp.media.InAppMediaHandler

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTInAppNativeCoverImageFragment : CTInAppBaseFullFragment() {

    override fun createMediaHandler() =
        InAppMediaHandler.create(
            fragment = this,
            inAppNotification = inAppNotification,
            currentOrientation = currentOrientation,
            isTablet = inAppNotification.isTablet && isTablet(),
            resourceProvider = resourceProvider(),
            supportsStreamMedia = true,
            onActionClick =
                if (inAppNotification.buttons.isNotEmpty()) {
                    { handleButtonClickAtIndex(0) }
                } else {
                    null
                },
            lockedMediaUrl = activeMediaUrl,
        )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        val inAppView = inflater.inflate(R.layout.inapp_cover_image, container, false)
        inAppView.applyInsetsWithMarginAdjustment { insets, mlp ->
            mlp.leftMargin = insets.left
            mlp.rightMargin = insets.right
            mlp.topMargin = insets.top
            mlp.bottomMargin = insets.bottom
        }

        val fl = inAppView.findViewById<FrameLayout>(R.id.inapp_cover_image_frame_layout)
        fl.setBackgroundColor(inAppNotification.backgroundColor.toColorInt())

        val relativeLayout = fl.findViewById<RelativeLayout>(R.id.cover_image_relative_layout)

        mediaHandler.setup(
            relativeLayout,
            InAppMediaConfig(
                imageViewId = R.id.cover_image,
                clickableMedia = true,
                videoFrameId = R.id.video_frame,
                gifImageId = R.id.gifImage,
            ),
            CTInAppNativeButtonClickListener(),
        )

        relativeLayout.findViewById<View>(R.id.gifImage)?.let { ViewCompat.setScreenReaderFocusable(it, true) }
        relativeLayout.findViewById<View>(R.id.video_frame)?.let { ViewCompat.setScreenReaderFocusable(it, true) }

        val closeImageView = fl.findViewById<CloseImageView>(CloseImageView.VIEW_ID)
        setupCloseButton(closeImageView)

        return inAppView
    }
}
