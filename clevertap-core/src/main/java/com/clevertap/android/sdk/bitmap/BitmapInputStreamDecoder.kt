package com.clevertap.android.sdk.bitmap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmap.Status.DOWNLOAD_FAILED
import com.clevertap.android.sdk.network.DownloadedBitmap.Status.SIZE_LIMIT_EXCEEDED
import com.clevertap.android.sdk.network.DownloadedBitmapFactory
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection

/** 16 KiB read buffer for the image stream. */
private const val STREAM_BUFFER_SIZE = 16384

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
public open class BitmapInputStreamDecoder(
    public val saveBytes: Boolean = false,
    public val saveBitmap: Boolean = true,
    public val logger: Logger? = null,
) : IBitmapInputStreamReader {

    /**
     * The most bytes this reader accepts. A bigger download is stopped while it is read, within one buffer of the
     * limit.
     */
    protected open val maxBytes: Int = Int.MAX_VALUE

    override fun readInputStream(
        inputStream: InputStream,
        connection: HttpURLConnection,
        downloadStartTimeInMilliseconds: Long,
    ): DownloadedBitmap {
        logger?.verbose("reading bitmap input stream in BitmapInputStreamDecoder....")

        val bufferForHttpInputStream = ByteArray(STREAM_BUFFER_SIZE)
        val finalDataFromHttpInputStream = ByteArrayOutputStream()

        var totalBytesRead = 0
        var bytesRead: Int

        // Read data from input stream
        while (inputStream.read(bufferForHttpInputStream).also { bytesRead = it } != -1) {
            totalBytesRead += bytesRead
            if (totalBytesRead > maxBytes) {
                Logger.v("Download of ${connection.url} is larger than $maxBytes bytes. Cancelling download!")
                return DownloadedBitmapFactory.nullBitmapWithStatus(SIZE_LIMIT_EXCEEDED)
            }
            finalDataFromHttpInputStream.write(bufferForHttpInputStream, 0, bytesRead)
            logger?.verbose("Downloaded $totalBytesRead bytes")
        }
        logger?.verbose("Total download size for bitmap = $totalBytesRead")

        val dataReadFromStreamInByteArray = finalDataFromHttpInputStream.toByteArray()

        val fileLength = connection.contentLength
        if (fileLength != -1 && fileLength != totalBytesRead) {
            val reason = "Incomplete Download"
            logger?.debug("File not loaded completely not going forward. URL was: ${connection.url}, Reason: $reason")
            return DownloadedBitmapFactory.nullBitmapWithStatus(DOWNLOAD_FAILED, reason)
        }

        val downloadedBitmap: DownloadedBitmap
        if (saveBitmap) {
            // Decode the bitmap from decompressed data
            val bitmap = decodeBitmap(dataReadFromStreamInByteArray)

            downloadedBitmap =
                if (bitmap != null) {
                    DownloadedBitmapFactory.successBitmap(
                        bitmap = bitmap,
                        downloadTime = Utils.getNowInMillis() - downloadStartTimeInMilliseconds,
                        data =
                            if (saveBytes) {
                                dataReadFromStreamInByteArray
                            } else {
                                null
                            },
                    )
                } else {
                    val reason = "DecodeByteArray error"
                    logger?.debug(reason)
                    DownloadedBitmapFactory.nullBitmapWithStatus(DOWNLOAD_FAILED, reason)
                }
        } else {
            downloadedBitmap =
                DownloadedBitmapFactory.successBytes(
                    downloadTime = Utils.getNowInMillis() - downloadStartTimeInMilliseconds,
                    data = dataReadFromStreamInByteArray,
                )
        }
        return downloadedBitmap
    }

    /** Decodes the downloaded bytes. Subclasses can decode a smaller bitmap. */
    protected open fun decodeBitmap(data: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(data, 0, data.size)
}
