package com.clevertap.android.sdk.bitmap

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation
import com.clevertap.android.sdk.inapp.images.memory.MemoryCreator
import com.clevertap.android.sdk.network.DownloadedBitmap.Status
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Checks that only in-app images are stopped when they are bigger than the disk cache accepts. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class InAppDownloadSizeLimitTest {

    @get:Rule val temp = TemporaryFolder()

    private val connection =
        mockk<HttpURLConnection> {
            every { contentLength } returns -1
            every { url } returns URL("https://example.com/image.jpg")
        }

    /** Gives the same byte again and again and counts how many bytes were read. */
    private class EndlessStream : InputStream() {
        var bytesGiven = 0L

        override fun read(): Int {
            bytesGiven++
            return 0
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            bytesGiven += len
            return len
        }
    }

    private class SmallLimitDecoder(override val maxBytes: Int) : BitmapInputStreamDecoder(saveBitmap = false)

    @Test
    fun `limit is the same as the disk cache rule, whole KB rounded down`() {
        val max = MemoryCreator.IN_APP_IMAGE_MAX_BYTES

        assertEquals(5120, max / 1024)
        assertEquals(5121, (max + 1) / 1024)
    }

    @Test
    fun `limit is the biggest size the real in-app image disk cache accepts`() {
        val disk = MemoryCreator.createInAppImageMemoryV1(temp.newFolder(), null).createDiskMemory()

        disk.addAndReturnFileInstance("at-limit", ByteArray(MemoryCreator.IN_APP_IMAGE_MAX_BYTES))
        assertFailsWith<IllegalArgumentException> {
            disk.addAndReturnFileInstance("over-limit", ByteArray(MemoryCreator.IN_APP_IMAGE_MAX_BYTES + 1))
        }
    }

    @Test
    fun `only the in-app image operation has a size limit`() {
        assertEquals(
            Pair(true, MemoryCreator.IN_APP_IMAGE_MAX_BYTES),
            HttpBitmapLoader.inAppSizeLimit(HttpBitmapOperation.DOWNLOAD_INAPP_IMAGE),
        )
        assertEquals(Pair(false, 0), HttpBitmapLoader.inAppSizeLimit(HttpBitmapOperation.DOWNLOAD_INAPP_BITMAP))
        assertEquals(Pair(false, 0), HttpBitmapLoader.inAppSizeLimit(HttpBitmapOperation.DOWNLOAD_BYTES))
    }

    @Test
    fun `download stops at the limit when the server never says the length`() {
        val stream = EndlessStream()

        val result = InAppBitmapInputStreamDecoder().readInputStream(stream, connection, 0L)

        assertEquals(Status.SIZE_LIMIT_EXCEEDED, result.status)
        assertNull(result.bitmap)
        assertNull(result.bytes)
        // It stopped about one buffer after the limit, it did not keep reading
        assertTrue(stream.bytesGiven <= MemoryCreator.IN_APP_IMAGE_MAX_BYTES + 16384L)
    }

    @Test
    fun `a download of exactly the limit is not stopped`() {
        val data = ByteArray(MemoryCreator.IN_APP_IMAGE_MAX_BYTES)

        val result = InAppBitmapInputStreamDecoder().readInputStream(ByteArrayInputStream(data), connection, 0L)

        // The bytes are not an image, so decoding fails, but the size check did not stop it
        assertNotEquals(Status.SIZE_LIMIT_EXCEEDED, result.status)
    }

    @Test
    fun `a download one byte over the limit is stopped`() {
        val data = ByteArray(MemoryCreator.IN_APP_IMAGE_MAX_BYTES + 1)

        val result = InAppBitmapInputStreamDecoder().readInputStream(ByteArrayInputStream(data), connection, 0L)

        assertEquals(Status.SIZE_LIMIT_EXCEEDED, result.status)
    }

    @Test
    fun `reader limit works at its own value`() {
        val atLimit = SmallLimitDecoder(10).readInputStream(ByteArrayInputStream(ByteArray(10)), connection, 0L)
        val overLimit = SmallLimitDecoder(10).readInputStream(ByteArrayInputStream(ByteArray(11)), connection, 0L)

        assertEquals(Status.SUCCESS, atLimit.status)
        assertEquals(10, atLimit.bytes?.size)
        assertEquals(Status.SIZE_LIMIT_EXCEEDED, overLimit.status)
    }

    @Test
    fun `plain readers used by gifs and files have no limit`() {
        val big = ByteArray(MemoryCreator.IN_APP_IMAGE_MAX_BYTES + 100_000)

        val result =
            BitmapInputStreamDecoder(saveBitmap = false, saveBytes = true)
                .readInputStream(ByteArrayInputStream(big), connection, 0L)

        assertEquals(Status.SUCCESS, result.status)
        assertFalse(result.bytes == null)
        assertEquals(big.size, result.bytes?.size)
    }
}
