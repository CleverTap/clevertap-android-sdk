package com.clevertap.android.sdk.bitmap

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clevertap.android.sdk.inapp.images.memory.fileToBitmap
import com.clevertap.android.sdk.inapp.images.memory.fileToSampledBitmap
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [28])
class BitmapSamplingTest {

    // Screen sizes used below: 2400 is the longer side of a 1080x2400 phone.
    private val phone = 2400

    @Test
    fun `no change when the image is smaller than the screen`() {
        assertEquals(1, BitmapSampling.inSampleSize(1080, 1920, phone))
    }

    @Test
    fun `no change when the image is bigger than the screen but less than twice as big`() {
        assertEquals(1, BitmapSampling.inSampleSize(3840, 2160, phone)) // 4K
        assertEquals(1, BitmapSampling.inSampleSize(4000, 3000, phone)) // 12 MP
        assertEquals(1, BitmapSampling.inSampleSize(4799, 100, phone)) // just below 2x
    }

    @Test
    fun `halves the image when it is exactly twice the screen`() {
        assertEquals(2, BitmapSampling.inSampleSize(4800, 2000, phone))
    }

    @Test
    fun `48 MP photo is made 2 times smaller`() {
        // 8000: 8000/2 = 4000 is at least 2400, 8000/4 = 2000 is below 2400, so the size is 2
        assertEquals(2, BitmapSampling.inSampleSize(8000, 6000, phone))
    }

    @Test
    fun `very big image gets a bigger power of two and the result is still at least the screen`() {
        val size = BitmapSampling.inSampleSize(16000, 12000, phone)
        assertEquals(4, size)
        assert(16000 / size >= phone)
    }

    @Test
    fun `result is always a power of two and never goes below the screen size`() {
        for (longer in 100..20000 step 137) {
            val size = BitmapSampling.inSampleSize(longer, longer / 2, phone)
            assert(size and (size - 1) == 0) { "$size is not a power of two for $longer" }
            if (size > 1) assert(longer / size >= phone) { "$longer / $size is below $phone" }
        }
    }

    @Test
    fun `the longer side is used, so portrait and landscape give the same result`() {
        assertEquals(
            BitmapSampling.inSampleSize(6000, 3000, phone),
            BitmapSampling.inSampleSize(3000, 6000, phone),
        )
    }

    @Test
    fun `unknown sizes change nothing`() {
        assertEquals(1, BitmapSampling.inSampleSize(0, 0, phone))
        assertEquals(1, BitmapSampling.inSampleSize(-1, -1, phone))
        assertEquals(1, BitmapSampling.inSampleSize(8000, 6000, 0))
    }

    @Test
    fun `decodeBytes gives a smaller bitmap for a very big image`() {
        val bitmap = assertNotNull(BitmapSampling.decodeBytes(png(5000, 2500), targetLongerSide = 1000))
        assertEquals(1250, bitmap.width) // sample size 4: 5000/4 = 1250 >= 1000, 5000/8 = 625 < 1000
        assertEquals(625, bitmap.height)
    }

    @Test
    fun `decodeBytes keeps the original size for an image under twice the screen`() {
        val bitmap = assertNotNull(BitmapSampling.decodeBytes(png(1900, 1000), targetLongerSide = 1000))
        assertEquals(1900, bitmap.width)
        assertEquals(1000, bitmap.height)
    }

    @Test
    fun `decodeFile gives a smaller bitmap for a very big image and the file is not changed`() {
        val bytes = png(3000, 1500)
        val file = File.createTempFile("big", ".png").apply { writeBytes(bytes) }
        try {
            val bitmap = assertNotNull(BitmapSampling.decodeFile(file.absolutePath, targetLongerSide = 1000))
            assertEquals(1500, bitmap.width) // sample size 2
            assertEquals(750, bitmap.height)
            assertEquals(bytes.size.toLong(), file.length())
        } finally {
            file.delete()
        }
    }

    @Test
    fun `fileToSampledBitmap gives a smaller bitmap for a very big file`() {
        val screen = BitmapSampling.screenLongerSide()
        val width = screen * 5
        val expected = BitmapSampling.inSampleSize(width, width / 2, screen)
        assert(expected > 1) { "the test image must be big enough to be made smaller" }
        val file = File.createTempFile("big", ".png").apply { writeBytes(png(width, width / 2)) }
        try {
            val bitmap = assertNotNull(fileToSampledBitmap(file))
            assertEquals(width / expected, bitmap.width)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `fileToBitmap for the gif and file caches still gives the full size bitmap`() {
        val screen = BitmapSampling.screenLongerSide()
        val width = screen * 5
        val file = File.createTempFile("big", ".png").apply { writeBytes(png(width, width / 2)) }
        try {
            assertEquals(width, assertNotNull(fileToBitmap(file)).width)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `fileToSampledBitmap returns null for null`() {
        assertEquals(null, fileToSampledBitmap(null))
    }

    @Test
    fun `the in-app decoder gives a smaller bitmap for a very big image and keeps the original bytes`() {
        val screen = BitmapSampling.screenLongerSide()
        val width = screen * 5
        val bytes = png(width, width / 2)
        val expected = BitmapSampling.inSampleSize(width, width / 2, screen)
        assert(expected > 1)

        val result = InAppBitmapInputStreamDecoder().readInputStream(ByteArrayInputStream(bytes), connection(), 0L)

        assertEquals(width / expected, result.bitmap?.width)
        assert(result.bytes.contentEquals(bytes)) { "the original bytes must be kept for the disk cache" }
    }

    @Test
    fun `the plain decoder still gives the full size bitmap`() {
        val screen = BitmapSampling.screenLongerSide()
        val width = screen * 5
        val bytes = png(width, width / 2)

        val result =
            BitmapInputStreamDecoder(saveBytes = true).readInputStream(ByteArrayInputStream(bytes), connection(), 0L)

        assertEquals(width, result.bitmap?.width)
    }

    private fun connection(): HttpURLConnection = mockk(relaxed = true) { every { contentLength } returns -1 }

    /** A valid 1-bit grey PNG of the given size. It is small in bytes even when the size is big. */
    private fun png(width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val header =
            ByteArrayOutputStream().also {
                DataOutputStream(it).apply {
                    writeInt(width)
                    writeInt(height)
                    write(byteArrayOf(1, 0, 0, 0, 0)) // 1 bit, grey, default compression, filter, no interlace
                }
            }
        chunk(out, "IHDR", header.toByteArray())
        val rowBytes = (width + 7) / 8
        val data = ByteArrayOutputStream()
        DeflaterOutputStream(data).use { z ->
            val row = ByteArray(rowBytes + 1) // first byte 0 = no filter
            repeat(height) { z.write(row) }
        }
        chunk(out, "IDAT", data.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val dos = DataOutputStream(out)
        dos.writeInt(data.size)
        val typeAndData = type.toByteArray(Charsets.US_ASCII) + data
        dos.write(typeAndData)
        dos.writeInt(CRC32().also { it.update(typeAndData) }.value.toInt())
    }
}
