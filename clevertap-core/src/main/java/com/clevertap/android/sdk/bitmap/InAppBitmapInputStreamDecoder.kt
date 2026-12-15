package com.clevertap.android.sdk.bitmap

import android.graphics.Bitmap
import androidx.annotation.RestrictTo

/**
 * Downloads an in-app image, keeps the original bytes for the disk cache and decodes a bitmap no bigger than needed.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppBitmapInputStreamDecoder : BitmapInputStreamDecoder(saveBytes = true) {
    override fun decodeBitmap(data: ByteArray): Bitmap? = BitmapSampling.decodeBytes(data)
}
