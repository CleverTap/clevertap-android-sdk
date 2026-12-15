package com.clevertap.android.sdk.utils

import android.graphics.Bitmap
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test

class SizeInKbTest {

    private fun bitmapOf(bytes: Int): Bitmap = mockk<Bitmap>().also { every { it.byteCount } returns bytes }

    @Test
    fun `bitmap is counted by its bytes`() {
        assertEquals(8_100, bitmapOf(8_100 * 1024).sizeInKb())
    }

    @Test
    fun `byte array is counted by its length`() {
        assertEquals(300, ByteArray(300 * 1024).sizeInKb())
    }

    @Test
    fun `pair of bitmap and file counts the bitmap plus the file`() {
        // The file is counted as the 1 KB default, the bitmap by its bytes.
        assertEquals(8_100 + 1, Pair(bitmapOf(8_100 * 1024), File("a")).sizeInKb())
    }

    @Test
    fun `pair of byte array and file counts the bytes plus the file`() {
        assertEquals(2_048 + 1, Pair(ByteArray(2_048 * 1024), File("a")).sizeInKb())
    }

    @Test
    fun `pair is no longer counted as a flat 1 KB`() {
        assert(Pair(bitmapOf(10 * 1024 * 1024), File("a")).sizeInKb() > 1)
    }

    @Test
    fun `tiny bitmap in a pair still counts at least the file`() {
        assertEquals(1, Pair(bitmapOf(100), File("a")).sizeInKb())
    }

    @Test
    fun `nested pair adds all parts`() {
        val nested = Pair(Pair(ByteArray(10 * 1024), File("a")), ByteArray(5 * 1024))
        assertEquals(10 + 1 + 5, nested.sizeInKb())
    }

    @Test
    fun `other types and null keep the 1 KB default`() {
        assertEquals(1, "text".sizeInKb())
        assertEquals(1, File("a").sizeInKb())
        assertEquals(1, null.sizeInKb())
    }
}
