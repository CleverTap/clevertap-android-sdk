package com.clevertap.android.sdk.inapp.fragment

import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.annotation.RestrictTo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.clevertap.android.sdk.InAppNotificationActivity
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.customviews.CloseImageView
import com.clevertap.android.sdk.inapp.InAppListener
import com.clevertap.android.sdk.inapp.media.NoOpMediaHandler

@Suppress("UnnecessaryAbstractClass") // shared base of the full-screen in-app fragments; only subclasses are shown
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal abstract class CTInAppBaseFullFragment : CTInAppBaseFragment() {

    fun addCloseImageView(relativeLayout: RelativeLayout, closeImageView: CloseImageView) {
        relativeLayout.post {
            val margin = closeImageView.measuredWidth / 2
            closeImageView.x = (relativeLayout.right - margin).toFloat()
            closeImageView.y = (relativeLayout.top - margin).toFloat()
        }
    }

    /**
     * Sets up the close button of a full screen in-app: it dismisses the in-app when clicked, and it is shown only when
     * the in-app asks for it. The host activity finishes itself when it gets the dismiss.
     * [CTInAppNotification.showCloseButton] is read from the "close" key of the in-app.
     */
    fun setupCloseButton(closeImageView: CloseImageView) {
        closeImageView.setOnClickListener { triggerCloseButtonAction() }

        closeImageView.visibility =
            if (inAppNotification.showCloseButton) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    override fun cleanup() {
        if (mediaHandler !is NoOpMediaHandler) {
            lifecycle.removeObserver(mediaHandler)
            mediaHandler.cleanup()
        }
    }

    override fun generateListener() {
        val context = context
        if (context is InAppNotificationActivity) {
            setListener(context as InAppListener)
        }
    }

    /**
     * Checks if a devices is a tablet or a handset based on smallest width qualifier which specifies the smallest of
     * the screen's two sides, regardless of the device's current orientation.<br></br> for example,<br></br> 600dp: a
     * 7” tablet (600x1024 mdpi) <br></br>480dp: a large phone screen ~5" (480x800 mdpi)
     *
     * Adopting this method to determine if a device is tablet over manually calculating diagonal of device due to some
     * OEM issues. [#116](https://github.com/CleverTap/clevertap-android-sdk/issues/116)
     *
     * @return true if device screen's smallest width, independent of orientation is >= 600dp else false
     */
    fun isTablet(): Boolean {
        if (Utils.isActivityDead(activity)) {
            return false
        }

        try {
            return resources.getBoolean(R.bool.ctIsTablet)
        } catch (_: Exception) {
            // resource not found
            Logger.d("Failed to decide whether device is a smart phone or tablet!")
            return false
        }
    }

    /**
     * Sizes a half-interstitial card in portrait once it has been laid out. [isTabletInApp] is read at layout time and
     * says whether the in-app was made for tablets.
     *
     * The card is sized once, with the screen size at that time. This is correct because `InAppNotificationActivity`
     * declares only `configChanges="keyboardHidden"`, so a rotation, resize or fold change recreates the activity and
     * the fragment. If the activity starts to handle `orientation` or `screenSize` itself, the card must be sized again
     * on such a change.
     */
    fun addHalfInterstitialPortraitLayoutListener(
        relativeLayout: RelativeLayout?,
        closeImageView: CloseImageView,
        isTabletInApp: () -> Boolean,
    ) {
        relativeLayout
            ?.viewTreeObserver
            ?.addOnGlobalLayoutListener(
                object : OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        val layoutParams = relativeLayout.layoutParams as FrameLayout.LayoutParams
                        val isTablet = isTablet()
                        when {
                            isTabletInApp() && isTablet ->
                                redrawHalfInterstitialInApp(
                                    relativeLayout,
                                    layoutParams,
                                    closeImageView,
                                )
                            isTablet ->
                                redrawHalfInterstitialMobileInAppOnTablet(
                                    relativeLayout,
                                    layoutParams,
                                    closeImageView,
                                )
                            else -> redrawHalfInterstitialInApp(relativeLayout, layoutParams, closeImageView)
                        }
                        relativeLayout.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    }
                },
            )
    }

    /**
     * Sizes a half-interstitial card in landscape once it has been laid out. [isTabletInApp] is read at layout time and
     * says whether the in-app was made for tablets.
     *
     * Like the portrait helper, it sizes the card only once (see there for why this is enough).
     */
    fun addHalfInterstitialLandscapeLayoutListener(
        relativeLayout: RelativeLayout?,
        closeImageView: CloseImageView,
        isTabletInApp: () -> Boolean,
    ) {
        relativeLayout
            ?.viewTreeObserver
            ?.addOnGlobalLayoutListener(
                object : OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        val layoutParams = relativeLayout.layoutParams as FrameLayout.LayoutParams
                        val isTablet = isTablet()
                        when {
                            isTabletInApp() && isTablet ->
                                redrawLandscapeHalfInterstitialTabletInApp(
                                    relativeLayout,
                                    layoutParams,
                                    closeImageView,
                                )
                            isTablet ->
                                redrawLandscapeHalfInterstitialMobileInAppOnTablet(
                                    relativeLayout,
                                    layoutParams,
                                    closeImageView,
                                )
                            else ->
                                redrawLandscapeHalfInterstitialInApp(
                                    relativeLayout,
                                    layoutParams,
                                    closeImageView,
                                )
                        }
                        relativeLayout.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    }
                },
            )
    }

    fun redrawHalfInterstitialInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        val fittedHeight =
            fittedHalfInterstitialHeight(
                cardWidth = relativeLayout.measuredWidth,
                cardHeight = relativeLayout.measuredHeight,
                barHeight = systemBarOverlap(relativeLayout),
            )
        if (fittedHeight != null) {
            // The card would be taller than the screen, so fit the height and make it narrower.
            layoutParams.height = fittedHeight
            layoutParams.width = (fittedHeight / HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        } else {
            layoutParams.height = (relativeLayout.measuredWidth * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        }
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawHalfInterstitialMobileInAppOnTablet(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.setMargins(
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
        )
        layoutParams.width = relativeLayout.measuredWidth - getScaledPixels(HALF_MOBILE_ON_TABLET_WIDTH_INSET)
        layoutParams.height = (layoutParams.width * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeHalfInterstitialInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.width = (relativeLayout.measuredHeight * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        layoutParams.gravity = Gravity.CENTER_HORIZONTAL
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeHalfInterstitialMobileInAppOnTablet(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.setMargins(
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_MARGIN),
        )
        layoutParams.height = relativeLayout.measuredHeight - getScaledPixels(HALF_MOBILE_ON_TABLET_HEIGHT_INSET)
        layoutParams.width = (layoutParams.height * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        layoutParams.gravity = Gravity.CENTER
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeHalfInterstitialTabletInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.width = (relativeLayout.measuredHeight * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
        layoutParams.gravity = Gravity.CENTER
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawInterstitialInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.height = (relativeLayout.measuredWidth * INTERSTITIAL_ASPECT_RATIO).toInt()
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawInterstitialMobileInAppOnTablet(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        fl: FrameLayout,
        closeImageView: CloseImageView,
    ) {
        val aspectHeight =
            ((relativeLayout.measuredWidth - getScaledPixels(MOBILE_ON_TABLET_WIDTH_INSET)) * INTERSTITIAL_ASPECT_RATIO)
                .toInt()
        val requiredHeight = fl.measuredHeight - getScaledPixels(MOBILE_ON_TABLET_FRAME_INSET)

        if (aspectHeight > requiredHeight) {
            layoutParams.height = requiredHeight
            layoutParams.width = (requiredHeight / INTERSTITIAL_ASPECT_RATIO).toInt()
        } else {
            layoutParams.height = aspectHeight
            layoutParams.width = relativeLayout.measuredWidth - getScaledPixels(MOBILE_ON_TABLET_WIDTH_INSET)
        }

        layoutParams.setMargins(
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
        )

        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawInterstitialTabletInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        fl: FrameLayout,
        closeImageView: CloseImageView,
    ) {
        val aspectHeight = (relativeLayout.measuredWidth * INTERSTITIAL_ASPECT_RATIO).toInt()
        val requiredHeight = fl.measuredHeight - getScaledPixels(TABLET_FRAME_INSET)

        if (aspectHeight > requiredHeight) {
            layoutParams.height = requiredHeight
            layoutParams.width = (requiredHeight / INTERSTITIAL_ASPECT_RATIO).toInt()
        } else {
            layoutParams.height = aspectHeight
        }

        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeInterstitialInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        closeImageView: CloseImageView,
    ) {
        layoutParams.width = (relativeLayout.measuredHeight * INTERSTITIAL_ASPECT_RATIO).toInt()
        layoutParams.gravity = Gravity.CENTER_HORIZONTAL
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeInterstitialMobileInAppOnTablet(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        fl: FrameLayout,
        closeImageView: CloseImageView,
    ) {
        val aspectWidth =
            ((relativeLayout.measuredHeight - getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_HEIGHT_INSET)) *
                    INTERSTITIAL_ASPECT_RATIO)
                .toInt()
        val requiredWidth = fl.measuredWidth - getScaledPixels(MOBILE_ON_TABLET_FRAME_INSET)

        if (aspectWidth > requiredWidth) {
            layoutParams.width = requiredWidth
            layoutParams.height = (requiredWidth / INTERSTITIAL_ASPECT_RATIO).toInt()
        } else {
            layoutParams.width = aspectWidth
            layoutParams.height =
                (relativeLayout.measuredHeight - getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_HEIGHT_INSET))
        }

        layoutParams.setMargins(
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_MARGIN),
            getScaledPixels(MOBILE_ON_TABLET_LANDSCAPE_MARGIN),
        )
        layoutParams.gravity = Gravity.CENTER
        relativeLayout.setLayoutParams(layoutParams)

        addCloseImageView(relativeLayout, closeImageView)
    }

    fun redrawLandscapeInterstitialTabletInApp(
        relativeLayout: RelativeLayout,
        layoutParams: FrameLayout.LayoutParams,
        fl: FrameLayout,
        closeImageView: CloseImageView,
    ) {
        val aspectWidth = (relativeLayout.measuredHeight * INTERSTITIAL_ASPECT_RATIO).toInt()
        val requiredWidth = fl.measuredWidth - getScaledPixels(TABLET_FRAME_INSET)

        if (aspectWidth > requiredWidth) {
            layoutParams.width = requiredWidth
            layoutParams.height = (requiredWidth / INTERSTITIAL_ASPECT_RATIO).toInt()
        } else {
            layoutParams.width = aspectWidth
        }

        layoutParams.gravity = Gravity.CENTER
        relativeLayout.setLayoutParams(layoutParams)
        addCloseImageView(relativeLayout, closeImageView)
    }

    companion object {
        internal const val HALF_INTERSTITIAL_ASPECT_RATIO = 1.3f
        internal const val INTERSTITIAL_ASPECT_RATIO = 1.78f

        // Insets (in dp, scaled by getScaledPixels) used when the in-app is drawn on a tablet.
        private const val MOBILE_ON_TABLET_MARGIN = 140
        private const val MOBILE_ON_TABLET_LANDSCAPE_MARGIN = 100
        private const val HALF_MOBILE_ON_TABLET_WIDTH_INSET = 210
        private const val HALF_MOBILE_ON_TABLET_HEIGHT_INSET = 130
        private const val MOBILE_ON_TABLET_WIDTH_INSET = 200
        private const val MOBILE_ON_TABLET_LANDSCAPE_HEIGHT_INSET = 120
        private const val MOBILE_ON_TABLET_FRAME_INSET = 280
        private const val TABLET_FRAME_INSET = 80

        /**
         * Returns the height the half-interstitial card must be reduced to so that it fits the screen, or null when it
         * fits and keeps its usual height of width x 1.3.
         *
         * The card is centered, so the bars cover its container on both sides and [barHeight] is removed twice. When no
         * height is left, null is returned and the usual size is kept.
         *
         * @param cardWidth width of the card before resizing
         * @param cardHeight height of the card before resizing
         * @param barHeight how much the taller bar covers the container of the card
         */
        internal fun fittedHalfInterstitialHeight(cardWidth: Int, cardHeight: Int, barHeight: Int): Int? {
            val aspectHeight = (cardWidth * HALF_INTERSTITIAL_ASPECT_RATIO).toInt()
            val availableHeight = cardHeight - 2 * barHeight
            return if (availableHeight > 0 && aspectHeight > availableHeight) {
                availableHeight
            } else {
                null
            }
        }

        /**
         * Returns how much the status bar, the navigation bar or the display cutout covers the container of
         * [relativeLayout], or 0 when it is not covered.
         *
         * An app that is drawn behind these bars (edge to edge, forced on Android 15 and above for apps that target API
         * 35 or higher) is covered by them. Otherwise the system already keeps the content clear of the bars and
         * nothing is covered, so the bars must not be removed again.
         */
        private fun systemBarOverlap(relativeLayout: RelativeLayout): Int {
            val bars =
                ViewCompat.getRootWindowInsets(relativeLayout)
                    ?.getInsets(
                        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                    )
            val container = relativeLayout.parent as? View
            if (bars == null || container == null) {
                return 0
            }
            val containerTop = IntArray(2).also { container.getLocationInWindow(it) }[1]
            val windowHeight = relativeLayout.rootView.height
            val overlapTop = maxOf(0, bars.top - containerTop)
            val overlapBottom = maxOf(0, containerTop + container.height - (windowHeight - bars.bottom))
            return maxOf(overlapTop, overlapBottom)
        }
    }
}
