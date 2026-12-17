package com.clevertap.android.sdk.bitmap

import android.graphics.Bitmap
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.inapp.images.memory.MemoryCreator

/**
 * Downloads an in-app image, keeps the original bytes for the disk cache and decodes a bitmap no bigger than needed.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class InAppBitmapInputStreamDecoder : BitmapInputStreamDecoder(saveBytes = true) {
    override val maxBytes: Int = MemoryCreator.IN_APP_IMAGE_MAX_BYTES

    override fun decodeBitmap(data: ByteArray): Bitmap? = BitmapSampling.decodeBytes(data)
}
