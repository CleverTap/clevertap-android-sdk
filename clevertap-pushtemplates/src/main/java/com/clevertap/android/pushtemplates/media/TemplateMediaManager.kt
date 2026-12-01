package com.clevertap.android.pushtemplates.media

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.RestrictTo
import com.clevertap.android.pushtemplates.ImageBorderData
import com.clevertap.android.pushtemplates.PTLog
import com.clevertap.android.pushtemplates.Utils
import com.clevertap.android.pushtemplates.content.NotificationBitmapUtils
import com.clevertap.android.sdk.network.DownloadedBitmap
import kotlin.system.measureTimeMillis

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class TemplateMediaManager(
    private val templateRepository: TemplateRepository,
    private val gifDecoder: GifDecoderImpl = GifDecoderImpl(),
) {

    // Simple in-memory cache to avoid duplicate downloads of successful results
    private val bitmapCache = mutableMapOf<String, Bitmap>()
    private val bytesCache = mutableMapOf<String, ByteArray>()

    fun getGifFrames(gifUrl: String?, maxFrames: Int): GifResult {
        if (gifUrl.isNullOrBlank() || !gifUrl.startsWith("https") || !gifUrl.lowercase().endsWith(".gif")) {
            return GifResult.Error("Invalid GIF URL: $gifUrl")
        }

        // Check if already downloaded and successful
        val cachedBytes = bytesCache[gifUrl]
        val rawBytes =
            if (cachedBytes != null) {
                PTLog.verbose("GIF loaded from cache: $gifUrl")
                cachedBytes
            } else {
                // Download (or re-download if previous attempt failed)
                val downloadedBitmap = templateRepository.getBytes(gifUrl)
                val bytes =
                    if (downloadedBitmap.status == DownloadedBitmap.Status.SUCCESS) {
                        downloadedBitmap.bytes
                    } else {
                        PTLog.verbose(
                            "Network call for GIF failed with URL: $gifUrl, HTTP status: ${downloadedBitmap.status}",
                        )
                        null
                    }
                // Only cache successful downloads
                if (bytes != null) {
                    bytesCache[gifUrl] = bytes
                }
                bytes
            }

        return if (rawBytes != null) {
            gifDecoder.decode(bytes = rawBytes, maxFrames = maxFrames)
        } else {
            GifResult.Error("Failed to download GIF from URL: $gifUrl")
        }
    }

    @Throws(NullPointerException::class)
    fun getNotificationBitmap(
        icoPath: String?,
        fallbackToAppIcon: Boolean,
        context: Context?,
    ): Bitmap? {
        if (icoPath.isNullOrEmpty()) {
            return if (fallbackToAppIcon) {
                Utils.getAppIcon(context)
            } else {
                null
            }
        }

        return getImageBitmap(icoPath)
            ?: if (fallbackToAppIcon) {
                Utils.getAppIcon(context)
            } else {
                null
            }
    }

    fun getImageBitmap(imageUrl: String?): Bitmap? {
        if (imageUrl.isNullOrBlank() || !imageUrl.startsWith("https")) {
            PTLog.debug("Invalid IMAGE URL: $imageUrl")
            return null
        }

        // Check if already downloaded and successful
        // Download (or re-download if previous attempt failed or bitmap was recycled)
        val cachedBitmap = bitmapCache[imageUrl]
        if (cachedBitmap != null) {
            if (!cachedBitmap.isRecycled) {
                PTLog.verbose("IMAGE loaded from cache: $imageUrl")
                return cachedBitmap
            } else {
                PTLog.debug("Recycled bitmap found in cache for $imageUrl; evicting and re-fetching")
                bitmapCache.remove(imageUrl)
            }
        }
        var downloadedBitmap: DownloadedBitmap
        val downloadTime = measureTimeMillis { downloadedBitmap = templateRepository.getBitmap(imageUrl) }

        val bitmap =
            when (downloadedBitmap.status) {
                DownloadedBitmap.Status.SUCCESS -> {
                    PTLog.verbose("Fetched IMAGE $imageUrl in $downloadTime ms")
                    downloadedBitmap.bitmap
                }

                else -> {
                    PTLog.verbose("Bitmap download failed. URL: $imageUrl, Status: ${downloadedBitmap.status}")
                    null
                }
            }

        // Only cache successful downloads
        if (bitmap != null) {
            bitmapCache[imageUrl] = bitmap
        }
        return bitmap
    }

    /** Returns the image for [imageUrl] with [border] applied, or the plain image when there is no styling. */
    fun getStyledImageBitmap(
        imageUrl: String?,
        border: ImageBorderData?,
        maxHeightPx: Int = 0,
    ): Bitmap? {
        val url = imageUrl ?: return null
        val rawBitmap = getImageBitmap(url) ?: return null
        if (border == null || !border.isActive) {
            return rawBitmap
        }

        return NotificationBitmapUtils.applyRoundedBorderToBitmap(rawBitmap, border, maxHeightPx)
    }

    /** Clears all caches. Useful for cleanup after template processing. */
    fun clearCaches() {
        bitmapCache.clear()
        bytesCache.clear()
        PTLog.verbose("Media caches cleared")
    }
}
