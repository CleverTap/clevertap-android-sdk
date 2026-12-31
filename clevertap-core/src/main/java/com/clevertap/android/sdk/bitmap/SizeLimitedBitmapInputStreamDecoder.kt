package com.clevertap.android.sdk.bitmap

import androidx.annotation.RestrictTo

/** Reads a download like [BitmapInputStreamDecoder], but stops it when it is bigger than [maxBytes]. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class SizeLimitedBitmapInputStreamDecoder(
    saveBitmap: Boolean,
    saveBytes: Boolean,
    override val maxBytes: Int,
) : BitmapInputStreamDecoder(saveBytes = saveBytes, saveBitmap = saveBitmap)
