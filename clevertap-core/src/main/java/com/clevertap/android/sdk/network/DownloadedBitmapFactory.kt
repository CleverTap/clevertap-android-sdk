package com.clevertap.android.sdk.network

import android.graphics.Bitmap
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.network.DownloadedBitmap.Status
import com.clevertap.android.sdk.network.DownloadedBitmap.Status.SUCCESS

/** Factory class for creating instances of DownloadedBitmap. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public object DownloadedBitmapFactory {

    /**
     * Creates a DownloadedBitmap instance with a null bitmap and the provided status.
     *
     * @param status The status indicating the result of the download operation.
     * @param failureReason Optional reason describing why the download failed.
     * @return A DownloadedBitmap instance with a null bitmap and the provided status.
     */
    @JvmOverloads
    public fun nullBitmapWithStatus(status: Status, failureReason: String? = null): DownloadedBitmap {
        return DownloadedBitmap(
            bitmap = null,
            status = status,
            downloadTime = -1,
            bytes = null,
            failureReason = failureReason,
        )
    }

    /**
     * Creates a DownloadedBitmap object with the specified bitmap, success status, and download time.
     *
     * @param bitmap The downloaded bitmap.
     * @param downloadTime The time taken for the download operation in millis.
     * @return The DownloadedBitmap object with the specified bitmap, success status, and download time.
     */
    public fun successBitmap(
        bitmap: Bitmap,
        downloadTime: Long,
        data: ByteArray? = null,
    ): DownloadedBitmap {
        return DownloadedBitmap(
            bitmap = bitmap,
            status = SUCCESS,
            downloadTime = downloadTime,
            bytes = data,
        )
    }

    public fun successBytes(
        downloadTime: Long,
        data: ByteArray,
    ): DownloadedBitmap {
        return DownloadedBitmap(
            bitmap = null,
            status = SUCCESS,
            downloadTime = downloadTime,
            bytes = data,
        )
    }
}
