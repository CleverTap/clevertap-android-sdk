package com.clevertap.android.sdk.bitmap

import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Constants
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_BYTES
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_INAPP_BITMAP
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_INAPP_GIF
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_INAPP_IMAGE
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_NOTIFICATION_BITMAP
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation.DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT
import com.clevertap.android.sdk.inapp.images.memory.MemoryCreator
import com.clevertap.android.sdk.network.DownloadedBitmap

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public object HttpBitmapLoader {

    private const val RESOURCE_CONNECTION_TIMEOUT = 5000
    private const val RESOURCE_READ_TIMEOUT = 15000

    private val standardGzipHttpUrlConnectionParams =
        HttpUrlConnectionParams(
            connectTimeout = Constants.PN_IMAGE_CONNECTION_TIMEOUT_IN_MILLIS,
            readTimeout = Constants.PN_IMAGE_READ_TIMEOUT_IN_MILLIS,
            useCaches = true,
            doInput = true,
            requestMap =
                mapOf(
                    "Accept-Encoding" to "gzip, deflate",
                ),
        )
    private val inAppStandardHttpUrlConnectionParams =
        HttpUrlConnectionParams(
            connectTimeout = RESOURCE_CONNECTION_TIMEOUT,
            readTimeout = RESOURCE_READ_TIMEOUT,
            useCaches = true,
            doInput = true,
        )

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public enum class HttpBitmapOperation {
        DOWNLOAD_NOTIFICATION_BITMAP,
        DOWNLOAD_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT,
        DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP,
        DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT,
        DOWNLOAD_INAPP_BITMAP,
        DOWNLOAD_ANY_BITMAP,
        DOWNLOAD_BYTES,
        DOWNLOAD_BYTES_WITH_TIME_LIMIT,
        /** Same as [DOWNLOAD_INAPP_BITMAP], but the bitmap is decoded no bigger than the screen needs. */
        DOWNLOAD_INAPP_IMAGE,
        /** Same as [DOWNLOAD_INAPP_BITMAP], but the download is stopped at the size the GIF disk cache accepts. */
        DOWNLOAD_INAPP_GIF,
    }

    @JvmStatic
    public fun getHttpBitmap(
        bitmapOperation: HttpBitmapOperation,
        bitmapDownloadRequest: BitmapDownloadRequest,
    ): DownloadedBitmap {
        return when (bitmapOperation) {
            DOWNLOAD_NOTIFICATION_BITMAP -> {
                NotificationBitmapDownloadRequestHandler(
                        iBitmapDownloadRequestHandler =
                            BitmapDownloadRequestHandler(
                                bitmapDownloader =
                                    BitmapDownloader(
                                        httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                        bitmapInputStreamReader = BitmapInputStreamDecoder(),
                                    ),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            DOWNLOAD_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT -> {
                BitmapDownloadRequestHandlerWithTimeLimit(
                        iBitmapDownloadRequestHandler =
                            NotificationBitmapDownloadRequestHandler(
                                iBitmapDownloadRequestHandler =
                                    BitmapDownloadRequestHandler(
                                        bitmapDownloader =
                                            BitmapDownloader(
                                                httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                                bitmapInputStreamReader = GzipBitmapInputStreamReader(),
                                            ),
                                    ),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP -> {
                NotificationBitmapDownloadRequestHandler(
                        iBitmapDownloadRequestHandler =
                            BitmapDownloadRequestHandler(
                                bitmapDownloader =
                                    BitmapDownloader(
                                        httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                        bitmapInputStreamReader = GzipBitmapInputStreamReader(),
                                        sizeConstrainedPair =
                                            Pair(true, bitmapDownloadRequest.downloadSizeLimitInBytes),
                                    ),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            DOWNLOAD_SIZE_CONSTRAINED_GZIP_NOTIFICATION_BITMAP_WITH_TIME_LIMIT -> {
                BitmapDownloadRequestHandlerWithTimeLimit(
                        iBitmapDownloadRequestHandler =
                            NotificationBitmapDownloadRequestHandler(
                                iBitmapDownloadRequestHandler =
                                    BitmapDownloadRequestHandler(
                                        bitmapDownloader =
                                            BitmapDownloader(
                                                httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                                bitmapInputStreamReader = GzipBitmapInputStreamReader(),
                                                sizeConstrainedPair =
                                                    Pair(true, bitmapDownloadRequest.downloadSizeLimitInBytes),
                                            ),
                                    ),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            DOWNLOAD_INAPP_BITMAP,
            DOWNLOAD_INAPP_IMAGE,
            DOWNLOAD_INAPP_GIF,
            DOWNLOAD_BYTES -> {
                BitmapDownloadRequestHandler(
                        bitmapDownloader =
                            BitmapDownloader(
                                httpUrlConnectionParams = inAppStandardHttpUrlConnectionParams,
                                bitmapInputStreamReader = inAppBitmapReader(bitmapOperation),
                                sizeConstrainedPair = inAppSizeLimit(bitmapOperation),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            HttpBitmapOperation.DOWNLOAD_ANY_BITMAP -> {
                BitmapDownloadRequestHandler(
                        bitmapDownloader =
                            BitmapDownloader(
                                httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                bitmapInputStreamReader = GzipBitmapInputStreamReader(),
                            ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }

            HttpBitmapOperation.DOWNLOAD_BYTES_WITH_TIME_LIMIT -> {
                BitmapDownloadRequestHandlerWithTimeLimit(
                        BitmapDownloadRequestHandler(
                            bitmapDownloader =
                                BitmapDownloader(
                                    httpUrlConnectionParams = standardGzipHttpUrlConnectionParams,
                                    bitmapInputStreamReader =
                                        BitmapInputStreamDecoder(saveBitmap = false, saveBytes = true),
                                ),
                        ),
                    )
                    .handleRequest(bitmapDownloadRequest)
            }
        }
    }

    /** In-app images, GIFs and files have the size limit of their disk cache. Nothing else has a limit. */
    internal fun inAppSizeLimit(bitmapOperation: HttpBitmapOperation): Pair<Boolean, Int> =
        when (bitmapOperation) {
            DOWNLOAD_INAPP_IMAGE -> Pair(true, MemoryCreator.IN_APP_IMAGE_MAX_BYTES)
            DOWNLOAD_INAPP_GIF -> Pair(true, MemoryCreator.IN_APP_GIF_MAX_BYTES)
            DOWNLOAD_BYTES -> Pair(true, MemoryCreator.IN_APP_FILE_MAX_BYTES)
            else -> Pair(false, 0)
        }

    internal fun inAppBitmapReader(bitmapOperation: HttpBitmapOperation): IBitmapInputStreamReader =
        when (bitmapOperation) {
            DOWNLOAD_INAPP_IMAGE -> InAppBitmapInputStreamDecoder()
            DOWNLOAD_INAPP_GIF ->
                SizeLimitedBitmapInputStreamDecoder(
                    saveBitmap = true,
                    saveBytes = true,
                    maxBytes = MemoryCreator.IN_APP_GIF_MAX_BYTES,
                )
            DOWNLOAD_BYTES ->
                SizeLimitedBitmapInputStreamDecoder(
                    saveBitmap = false,
                    saveBytes = true,
                    maxBytes = MemoryCreator.IN_APP_FILE_MAX_BYTES,
                )
            else -> BitmapInputStreamDecoder(saveBytes = true)
        }
}
