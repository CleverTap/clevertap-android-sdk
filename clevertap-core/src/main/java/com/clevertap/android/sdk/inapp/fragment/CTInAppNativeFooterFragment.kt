package com.clevertap.android.sdk.inapp.fragment

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.annotation.RestrictTo
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.applyInsetsWithMarginAdjustment
import com.clevertap.android.sdk.inapp.media.InAppMediaConfig
import com.clevertap.android.sdk.inapp.media.InAppMediaHandler

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class CTInAppNativeFooterFragment : CTInAppBasePartialNativeFragment() {

    override fun createMediaHandler() =
        InAppMediaHandler.create(
            fragment = this,
            inAppNotification = inAppNotification,
            currentOrientation = currentOrientation,
            isTablet = false,
            resourceProvider = resourceProvider(),
            lockedMediaUrl = activeMediaUrl,
        )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        if (isOrphan) {
            return null
        }
        val inAppButtons = mutableListOf<Button>()
        val inAppView = inflater.inflate(R.layout.inapp_footer, container, false)
        this.inAppView = inAppView

        val fl = inAppView.findViewById<FrameLayout>(R.id.footer_frame_layout)
        val relativeLayout = fl.findViewById<RelativeLayout>(R.id.footer_relative_layout)
        relativeLayout.setBackgroundColor(inAppNotification.backgroundColor.toColorInt())
        val linearLayout1 = relativeLayout.findViewById<LinearLayout>(R.id.footer_linear_layout_1)
        val linearLayout2 = relativeLayout.findViewById<LinearLayout>(R.id.footer_linear_layout_2)
        val linearLayout3 = relativeLayout.findViewById<LinearLayout>(R.id.footer_linear_layout_3)

        val mainButton = linearLayout3.findViewById<Button>(R.id.footer_button_1)
        inAppButtons.add(mainButton)
        val secondaryButton = linearLayout3.findViewById<Button>(R.id.footer_button_2)
        inAppButtons.add(secondaryButton)

        val imageView = linearLayout1.findViewById<ImageView>(R.id.footer_icon)
        imageView.visibility = View.GONE

        mediaHandler.setup(
            relativeLayout,
            InAppMediaConfig(
                imageViewId = R.id.footer_icon,
                clickableMedia = false,
                gifImageId = R.id.gifImage,
            ),
        )

        ViewCompat.setScreenReaderFocusable(imageView, true)
        relativeLayout.findViewById<View>(R.id.gifImage)?.let { ViewCompat.setScreenReaderFocusable(it, true) }

        val textView1 = linearLayout2.findViewById<TextView>(R.id.footer_title)
        textView1.text = inAppNotification.title
        textView1.setTextColor(inAppNotification.titleColor.toColorInt())
        ViewCompat.setScreenReaderFocusable(textView1, true)

        val textView2 = linearLayout2.findViewById<TextView>(R.id.footer_message)
        textView2.text = inAppNotification.message
        textView2.setTextColor(inAppNotification.messageColor.toColorInt())
        ViewCompat.setScreenReaderFocusable(textView2, true)

        val buttons = inAppNotification.buttons
        if (!buttons.isEmpty()) {
            for (i in buttons.indices) {
                if (i >= 2) {
                    break // only show 2 buttons
                }
                val inAppNotificationButton = buttons[i]
                val button = inAppButtons[i]
                setupInAppButton(button, inAppNotificationButton, i)
            }
        }

        if (inAppNotification.buttonCount == 1) {
            hideSecondaryButton(mainButton, secondaryButton)
        }

        @SuppressLint("ClickableViewAccessibility")
        // Attach the swipe/pan gesture only when swipe-to-dismiss is enabled.
        if (isSwipeToDismissEnabled()) {
            inAppView.setOnTouchListener { v, event ->
                gd.onTouchEvent(event)
                true
            }
        }
        inAppView.applyInsetsWithMarginAdjustment { insets, mlp ->
            mlp.leftMargin = insets.left
            mlp.rightMargin = insets.right
            mlp.bottomMargin = insets.bottom
        }
        return inAppView
    }
}
