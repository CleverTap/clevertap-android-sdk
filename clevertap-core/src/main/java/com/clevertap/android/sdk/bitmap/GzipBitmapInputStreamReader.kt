package com.clevertap.android.sdk.bitmap

import android.graphics.BitmapFactory
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.Utils
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmapFactory
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.zip.GZIPInputStream

/** 16 KiB read buffer for the image stream. */
private const val STREAM_BUFFER_SIZE = 16384

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class GzipBitmapInputStreamReader(
    saveBytes: Boolean = false,
    logger: Logger? = null,
) : BitmapInputStreamDecoder(saveBytes = saveBytes, logger = logger) {

    override fun readInputStream(
        inputStream: InputStream,
        connection: HttpURLConnection,
        downloadStartTimeInMilliseconds: Long,
    ): DownloadedBitmap {

        Logger.v("reading bitmap input stream in GzipBitmapInputStreamReader....")

        val isGZipEncoded = connection.contentEncoding?.contains("gzip") ?: false

        return if (isGZipEncoded) {
            val gzipInputStream = GZIPInputStream(inputStream)

            val bufferForGzipInputStream = ByteArray(STREAM_BUFFER_SIZE)
            val decompressedFile = ByteArrayOutputStream()

            var totalBytesRead = 0
            var bytesRead: Int

            // Read data from input stream
            while (gzipInputStream.read(bufferForGzipInputStream).also { bytesRead = it } != -1) {
                totalBytesRead += bytesRead
                decompressedFile.write(bufferForGzipInputStream, 0, bytesRead)
            }

            logger?.verbose(
                "Total decompressed download size for bitmap from output stream = ${decompressedFile.size()}",
            )

            return getDownloadedBitmapFromStream(
                dataReadFromStream = decompressedFile,
                downloadStartTimeInMilliseconds = downloadStartTimeInMilliseconds,
            )
        } else {
            super.readInputStream(
                inputStream = inputStream,
                connection = connection,
                downloadStartTimeInMilliseconds = downloadStartTimeInMilliseconds,
            )
        }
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
