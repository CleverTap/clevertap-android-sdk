package com.clevertap.android.sdk.bitmap

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.RestrictTo
import kotlin.math.max

/**
 * Decodes in-app images no bigger than needed.
 *
 * The needed size is the longer side of the screen. An image is made smaller only when it is at least twice that size,
 * so an image that is only a little bigger than the screen is decoded as it is and looks the same.
 *
 * Only the longer sides are compared, so an image is never made smaller than the screen's longer side.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object BitmapSampling {

    /** The longer side of the screen in pixels, or 0 if it is not known (then nothing is made smaller). */
    fun screenLongerSide(): Int {
        val metrics = Resources.getSystem().displayMetrics
        return max(metrics.widthPixels, metrics.heightPixels)
    }

    /**
     * Returns the power of two to use as `inSampleSize`.
     *
     * The size is doubled only while the longer side of the image, after the next halving, is still at least
     * [targetLongerSide]. This means the image is made smaller only when its longer side is at least twice the target.
     *
     * @return 1 (no change) when the size of the image or the target is not known.
     */
    fun inSampleSize(width: Int, height: Int, targetLongerSide: Int): Int {
        if (width <= 0 || height <= 0 || targetLongerSide <= 0) {
            return 1
        }
        val longerSide = max(width, height)
        var sampleSize = 1
        while (longerSide / (sampleSize * 2) >= targetLongerSide) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun decodeFile(path: String, targetLongerSide: Int = screenLongerSide()): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = inSampleSize(bounds.outWidth, bounds.outHeight, targetLongerSide)
            }
        return BitmapFactory.decodeFile(path, options)
    }

    fun decodeBytes(bytes: ByteArray, targetLongerSide: Int = screenLongerSide()): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = inSampleSize(bounds.outWidth, bounds.outHeight, targetLongerSide)
            }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}
