package com.clevertap.android.pushtemplates.content

import android.content.Context
import android.graphics.Bitmap
import android.os.Build.VERSION
import android.os.Build.VERSION_CODES
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import android.view.View
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.ButtonStyle
import com.clevertap.android.pushtemplates.PTConstants
import com.clevertap.android.pushtemplates.PTConstants.PT_ACTION_ID
import com.clevertap.android.pushtemplates.PTConstants.PT_NOTIF_ID
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.Utils
import com.clevertap.android.pushtemplates.VerticalImageButtonData
import com.clevertap.android.sdk.Constants

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
@Suppress("UnnecessaryAbstractClass") // base of the small/big vertical-image views, never built directly
internal abstract class VerticalImageContentView(
    context: Context,
    renderer: TemplateRenderer,
    layoutId: Int,
    private val extras: Bundle,
) : ActionButtonsContentView(context, renderer, layoutId) {

    protected fun setupButton(
        buttonData: VerticalImageButtonData?,
        notificationId: Int,
        isCollapsed: Boolean = false,
    ) {
        if (buttonData == null) {
            PTLog.debug("VerticalImageContentView: buttonData is null, skipping button setup")
            return
        }

        remoteView.setViewVisibility(R.id.vertical_img_btn_frame, View.VISIBLE)
        remoteView.setTextViewText(R.id.vertical_img_btn, buttonData.name)

        setCustomTextColour(buttonData.textColor, R.id.vertical_img_btn)

        // PROTOTYPE: radius and border are a percent of the button height:
        // radius = H * v / 100 (v 0..50), border = max(1, H * v / 100) (v 0..20).
        val density = context.resources.displayMetrics.density
        val heightPx = ((if (isCollapsed) BTN_HEIGHT_COLLAPSED_DP else BTN_HEIGHT_EXPANDED_DP) * density).toInt()
        val radiusPx = heightPx * buttonData.borderRadius.coerceIn(0f, MAX_RADIUS_PERCENT) / 100f
        val borderPx =
            if (buttonData.borderWidth > 0f) {
                maxOf(1f, heightPx * buttonData.borderWidth.coerceIn(0f, MAX_BORDER_PERCENT) / 100f)
            } else {
                0f
            }
        val borderColor = if (borderPx > 0f) colorOrNull(buttonData.borderColor) else null

        if (VERSION.SDK_INT >= VERSION_CODES.S) {
            // The system rounds the real view, so the bitmap is a plain rectangle fill.
            val bitmap = buttonBackgroundBitmap(buttonData, BTN_NATIVE_BITMAP_WIDTH, heightPx, 0f, 0f, null)
            bitmap?.let { remoteView.setImageViewBitmap(R.id.vertical_img_btn_bg, it) }
            applyNativeButtonOutline(radiusPx, if (borderColor != null) borderPx else 0f, borderColor)
        } else {
            val widthPx = (estimateButtonWidthDp(isCollapsed) * density).toInt().coerceAtLeast(heightPx)
            val bitmap = buttonBackgroundBitmap(buttonData, widthPx, heightPx, radiusPx, borderPx, borderColor)
            bitmap?.let { remoteView.setImageViewBitmap(R.id.vertical_img_btn_bg, it) }
        }

        setupButtonDeepLink(
            extras = extras,
            buttonDeepLink = buttonData.deepLink,
            notificationId = notificationId,
            isCollapsed = isCollapsed,
        )
    }

    /** Rounds the button frame and its fill on Android 12+, the way image styling does. */
    @RequiresApi(VERSION_CODES.S)
    private fun applyNativeButtonOutline(radiusPx: Float, borderPx: Float, borderColor: Int?) {
        val frame = R.id.vertical_img_btn_frame
        val fill = R.id.vertical_img_btn_bg
        remoteView.setViewOutlinePreferredRadius(frame, radiusPx, TypedValue.COMPLEX_UNIT_PX)
        if (borderPx > 0f && borderColor != null) {
            remoteView.setInt(frame, "setBackgroundColor", borderColor)
            for (side in intArrayOf(
                RemoteViews.MARGIN_LEFT,
                RemoteViews.MARGIN_TOP,
                RemoteViews.MARGIN_RIGHT,
                RemoteViews.MARGIN_BOTTOM,
            )) {
                remoteView.setViewLayoutMargin(fill, side, borderPx, TypedValue.COMPLEX_UNIT_PX)
            }
        }
        remoteView.setViewOutlinePreferredRadius(fill, (radiusPx - borderPx).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_PX)
    }

    /**
     * The button background for [buttonData]'s style, or `null` when a color that style needs is missing or invalid.
     */
    private fun buttonBackgroundBitmap(
        buttonData: VerticalImageButtonData,
        widthPx: Int,
        heightPx: Int,
        borderRadius: Float,
        borderWidth: Float,
        borderColor: Int?,
    ): Bitmap? {
        return when (buttonData.style) {
            ButtonStyle.GRADIENT_LINEAR -> {
                val color1 = colorOrNull(buttonData.gradientColor1)
                val color2 = colorOrNull(buttonData.gradientColor2)
                if (color1 != null && color2 != null) {
                    NotificationBitmapUtils.createLinearGradientBitmap(
                        color1 = color1,
                        color2 = color2,
                        direction = buttonData.gradientDirection,
                        width = widthPx,
                        height = heightPx,
                        cornerRadius = borderRadius,
                        borderColor = borderColor,
                        borderWidth = borderWidth,
                    )
                } else {
                    null
                }
            }
            ButtonStyle.GRADIENT_RADIAL -> {
                val color1 = colorOrNull(buttonData.gradientColor1)
                val color2 = colorOrNull(buttonData.gradientColor2)
                if (color1 != null && color2 != null) {
                    NotificationBitmapUtils.createRadialBitmap(
                        color1 = color1,
                        color2 = color2,
                        width = widthPx,
                        height = heightPx,
                        cornerRadius = borderRadius,
                        borderColor = borderColor,
                        borderWidth = borderWidth,
                    )
                } else {
                    null
                }
            }
            ButtonStyle.SOLID -> {
                val bgColor = colorOrNull(buttonData.buttonColor)
                bgColor?.let {
                    NotificationBitmapUtils.createSolidBitmap(
                        bgColor = it,
                        borderColor = borderColor,
                        width = widthPx,
                        height = heightPx,
                        cornerRadius = borderRadius,
                        borderWidth = borderWidth,
                    )
                }
            }
        }
    }

    /** The parsed [colour], or `null` when it is missing or invalid. */
    private fun colorOrNull(colour: String?): Int? = colour?.let { Utils.getColourOrNull(it) }

    private fun setupButtonDeepLink(
        extras: Bundle,
        buttonDeepLink: String?,
        notificationId: Int,
        isCollapsed: Boolean,
    ) {
        val btnExtras = extras.clone() as Bundle
        val actionId =
            if (isCollapsed) {
                PTConstants.PT_VT_C2A_COLLAPSED_KEY
            } else {
                PTConstants.PT_VT_C2A_KEY
            }

        btnExtras.putString(
            PT_ACTION_ID,
            actionId,
        )

        btnExtras.putString(
            Constants.KEY_C2A,
            actionId,
        )

        btnExtras.putInt(
            PT_NOTIF_ID,
            notificationId,
        )

        val pendingIntent =
            PendingIntentFactory.getPendingIntent(
                context = context,
                notificationId = notificationId,
                extras = btnExtras,
                isLauncher = false,
                identifier = VERTICAL_IMAGE_BUTTON_PENDING_INTENT,
                deepLink = buttonDeepLink,
            ) ?: return
        remoteView.setOnClickPendingIntent(R.id.vertical_img_btn_frame, pendingIntent)
    }

    /** Button width in dp, estimated from the screen width and the layout paddings (the real width is unknown here). */
    private fun estimateButtonWidthDp(isCollapsed: Boolean): Float {
        val dm = context.resources.displayMetrics
        val containerDp = dm.widthPixels / dm.density - SHADE_MARGINS_DP
        return if (isCollapsed) {
            // row = 32 padding, 40 thumbnail, 3 x 6 margins; the button gets 1 of 3 weight parts
            (containerDp - 32f - 40f - 18f) / 3f
        } else {
            // 32 padding, 16 body end padding, 120 image, 12 column start padding
            containerDp - 32f - 16f - 120f - 12f
        }
    }

    companion object {
        const val BTN_HEIGHT_EXPANDED_DP = 32f
        const val BTN_HEIGHT_COLLAPSED_DP = 28f
        private const val BTN_NATIVE_BITMAP_WIDTH = 100
        const val MAX_RADIUS_PERCENT = 50f
        const val MAX_BORDER_PERCENT = 20f
        private const val SHADE_MARGINS_DP = 16f
    }
}
