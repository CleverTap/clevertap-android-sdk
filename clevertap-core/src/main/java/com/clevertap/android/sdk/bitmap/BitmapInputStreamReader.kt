package com.clevertap.android.sdk.bitmap

import android.graphics.BitmapFactory
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmap.Status.DOWNLOAD_FAILED
import com.clevertap.android.sdk.network.DownloadedBitmapFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection

/** 16 KiB read buffer for the image stream. */
private const val STREAM_BUFFER_SIZE = 16384

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class BitmapInputStreamReader(
    private val nextBitmapInputStreamReader: IBitmapInputStreamReader? = null,
    private val checkDownloadCompleteness: Boolean = false,
) : IBitmapInputStreamReader {

    override fun readInputStream(
        inputStream: InputStream,
        connection: HttpURLConnection,
        downloadStartTimeInMilliseconds: Long,
    ): DownloadedBitmap {

        Logger.v("reading bitmap input stream in BitmapInputStreamReader....")
        val bufferForHttpInputStream = ByteArray(STREAM_BUFFER_SIZE)
        val finalDataFromHttpInputStream = ByteArrayOutputStream()

        var totalBytesRead = 0
        var bytesRead: Int

        // Read data from input stream
        while (inputStream.read(bufferForHttpInputStream).also { bytesRead = it } != -1) {
            totalBytesRead += bytesRead
            finalDataFromHttpInputStream.write(bufferForHttpInputStream, 0, bytesRead)
            Logger.v("Downloaded $totalBytesRead bytes")
        }
        Logger.v("Total download size for bitmap = $totalBytesRead")

        if (checkDownloadCompleteness) {
            // might be -1: server did not report the length
            val fileLength = connection.contentLength
            if (fileLength != -1 && fileLength != totalBytesRead) {
                val reason = "Incomplete Download"
                Logger.d("File not loaded completely not going forward. URL was: ${connection.url}, Reason: $reason")
                return DownloadedBitmapFactory.nullBitmapWithStatus(DOWNLOAD_FAILED, reason)
            }
        }

        return nextBitmapInputStreamReader?.readInputStream(
            inputStream = ByteArrayInputStream(finalDataFromHttpInputStream.toByteArray()),
            connection = connection,
            downloadStartTimeInMilliseconds = downloadStartTimeInMilliseconds,
        )
            ?: getDownloadedBitmapFromStream(
                dataReadFromStream = finalDataFromHttpInputStream,
                downloadStartTimeInMilliseconds = downloadStartTimeInMilliseconds,
            )
    }

    private fun getDownloadedBitmapFromStream(
        dataReadFromStream: ByteArrayOutputStream,
        downloadStartTimeInMilliseconds: Long,
    ): DownloadedBitmap {

        val dataReadFromStreamInByteArray = dataReadFromStream.toByteArray()
        // Decode the bitmap from decompressed data
        val bitmap =
            BitmapFactory.decodeByteArray(
                dataReadFromStreamInByteArray,
                0,
                dataReadFromStreamInByteArray.size,
            )

        return DownloadedBitmapFactory.successBitmap(
            bitmap = bitmap,
            downloadTime = Utils.getNowInMillis() - downloadStartTimeInMilliseconds,
        )
    }
}
