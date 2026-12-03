package com.clevertap.android.sdk.inapp.fragment

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.annotation.RestrictTo
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.customviews.CloseImageView
import com.clevertap.android.sdk.inapp.media.InAppMediaConfig
import com.clevertap.android.sdk.inapp.media.InAppMediaHandler

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTInAppNativeInterstitialFragment : CTInAppBaseFullNativeFragment() {

    private var relativeLayout: RelativeLayout? = null

    override fun createMediaHandler() =
        InAppMediaHandler.create(
            fragment = this,
            inAppNotification = inAppNotification,
            currentOrientation = currentOrientation,
            isTablet = inAppNotification.isTablet && isTablet(),
            resourceProvider = resourceProvider(),
            supportsStreamMedia = true,
            lockedMediaUrl = activeMediaUrl,
        )

    @SuppressLint("ResourceType")
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {

        val inAppView =
            if (inAppNotification.isTablet && isTablet()) {
                inflater.inflate(R.layout.tab_inapp_interstitial, container, false)
            } else {
                inflater.inflate(R.layout.inapp_interstitial, container, false)
            }

        // Find views
        val fl = inAppView.findViewById<FrameLayout>(R.id.inapp_interstitial_frame_layout)
        closeImageView = fl.findViewById(CloseImageView.VIEW_ID)
        relativeLayout = fl.findViewById(R.id.interstitial_relative_layout)

        // Container backgrounds
        relativeLayout?.setBackgroundColor(inAppNotification.backgroundColor.toColorInt())
        fl.background = ColorDrawable(0xBB000000.toInt())

        // Container size
        resizeContainer(fl, closeImageView!!)

        // Inapps data binding
        mediaHandler.setup(
            relativeLayout,
            InAppMediaConfig(
                imageViewId = R.id.backgroundImage,
                clickableMedia = false,
                videoFrameId = R.id.video_frame,
                gifImageId = R.id.gifImage,
            ),
        )

        relativeLayout?.findViewById<View>(R.id.backgroundImage)?.let { ViewCompat.setScreenReaderFocusable(it, true) }
        relativeLayout?.findViewById<View>(R.id.gifImage)?.let { ViewCompat.setScreenReaderFocusable(it, true) }
        relativeLayout?.findViewById<View>(R.id.video_frame)?.let { ViewCompat.setScreenReaderFocusable(it, true) }

        setTitleAndMessage()
        setButtons()
        setupCloseButton(closeImageView!!)

        return inAppView
    }

    private fun setButtons() {
        val buttonViews = mutableListOf<Button>()
        val linearLayout = relativeLayout?.findViewById<LinearLayout>(R.id.interstitial_linear_layout)
        val mainButton = linearLayout?.findViewById<Button>(R.id.interstitial_button1)
        mainButton?.let { buttonViews.add(it) }
        val secondaryButton = linearLayout?.findViewById<Button>(R.id.interstitial_button2)
        secondaryButton?.let { buttonViews.add(it) }

        val buttons = inAppNotification.buttons
        if (buttons.size == 1) {
            if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                mainButton?.visibility = View.GONE
            } else if (currentOrientation == Configuration.ORIENTATION_PORTRAIT) {
                mainButton?.visibility = View.INVISIBLE
            }
            secondaryButton?.let { setupInAppButton(it, buttons[0], 0) }
        } else if (!buttons.isEmpty()) {
            for (i in buttons.indices) {
                if (i >= 2) {
                    break // only show 2 buttons
                }
                val inAppNotificationButton = buttons[i]
                val button = buttonViews[i]
                setupInAppButton(button, inAppNotificationButton, i)
            }
        }
    }

    private fun setTitleAndMessage() {
        val textView1 = relativeLayout?.findViewById<TextView>(R.id.interstitial_title)
        textView1?.text = inAppNotification.title
        textView1?.setTextColor(inAppNotification.titleColor.toColorInt())
        textView1?.let { ViewCompat.setScreenReaderFocusable(it, true) }

        val textView2 = relativeLayout?.findViewById<TextView>(R.id.interstitial_message)
        textView2?.text = inAppNotification.message
        textView2?.setTextColor(inAppNotification.messageColor.toColorInt())
        textView2?.let { ViewCompat.setScreenReaderFocusable(it, true) }
    }

    private fun resizeContainer(fl: FrameLayout, closeImageView: CloseImageView) {
        when (currentOrientation) {
            Configuration.ORIENTATION_PORTRAIT ->
                relativeLayout
                    ?.getViewTreeObserver()
                    ?.addOnGlobalLayoutListener(
                        object : ViewTreeObserver.OnGlobalLayoutListener {
                            override fun onGlobalLayout() {
                                val relativeLayout = relativeLayout ?: return
                                val layoutParams = relativeLayout.layoutParams as FrameLayout.LayoutParams
                                if (inAppNotification.isTablet && isTablet()) {
                                    // tablet layout on tablet
                                    redrawInterstitialTabletInApp(
                                        relativeLayout,
                                        layoutParams,
                                        fl,
                                        closeImageView,
                                    )
                                } else {
                                    // mobile layout
                                    if (isTablet()) {
                                        // mobile layout on tablet
                                        redrawInterstitialMobileInAppOnTablet(
                                            relativeLayout,
                                            layoutParams,
                                            fl,
                                            closeImageView,
                                        )
                                    } else {
                                        // mobile layout on mobile
                                        redrawInterstitialInApp(
                                            relativeLayout,
                                            layoutParams,
                                            closeImageView,
                                        )
                                    }
                                }

                                relativeLayout.getViewTreeObserver().removeOnGlobalLayoutListener(this)
                            }
                        },
                    )

            Configuration.ORIENTATION_LANDSCAPE ->
                relativeLayout
                    ?.getViewTreeObserver()
                    ?.addOnGlobalLayoutListener(
                        object : ViewTreeObserver.OnGlobalLayoutListener {
                            override fun onGlobalLayout() {
                                val relativeLayout = relativeLayout ?: return
                                val layoutParams = relativeLayout.layoutParams as FrameLayout.LayoutParams
                                if (inAppNotification.isTablet && isTablet()) {
                                    // tablet layout on tablet
                                    redrawLandscapeInterstitialTabletInApp(
                                        relativeLayout,
                                        layoutParams,
                                        fl,
                                        closeImageView,
                                    )
                                } else {
                                    // mobile layout
                                    if (isTablet()) {
                                        // mobile layout on tablet
                                        redrawLandscapeInterstitialMobileInAppOnTablet(
                                            relativeLayout,
                                            layoutParams,
                                            fl,
                                            closeImageView,
                                        )
                                    } else {
                                        // mobile layout on mobile
                                        redrawLandscapeInterstitialInApp(
                                            relativeLayout,
                                            layoutParams,
                                            closeImageView,
                                        )
                                    }
                                }
                                relativeLayout.getViewTreeObserver().removeOnGlobalLayoutListener(this)
                            }
                        },
                    )
        }
    }
}
