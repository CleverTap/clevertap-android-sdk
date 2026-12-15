package com.clevertap.android.sdk.utils

import android.graphics.Bitmap
import com.clevertap.android.sdk.inapp.images.memory.Memory
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import org.junit.After
import org.junit.Test

class CTCachesTest {
    @After
    fun tearDown() {
        CTCaches.clear() // Clear the singleton instance after each test
    }

    @Test
    fun `instance returns the same instance on multiple calls`() {
        val mockImageMemory = mockk<Memory<Bitmap>>()
        val mockGifMemory = mockk<Memory<ByteArray>>()
        val mockFileMemory = mockk<Memory<ByteArray>>()

        val instance1 = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)
        val instance2 = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)
        assertSame(instance1, instance2)
    }

    @Test
    fun `clear resets the singleton instance`() {
        val mockImageMemory = mockk<Memory<Bitmap>>()
        val mockGifMemory = mockk<Memory<ByteArray>>()
        val mockFileMemory = mockk<Memory<ByteArray>>()

        val instance1 = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)
        CTCaches.clear()
        val instance2 = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)

        assertNotSame(instance1, instance2)
    }

    @Test
    fun `cache access methods return correct caches`() {
        val mockImageMemory = mockk<Memory<Bitmap>>()
        val mockGifMemory = mockk<Memory<ByteArray>>()
        val mockFileMemory = mockk<Memory<ByteArray>>()
        val mockImageInMemoryLruCache = mockk<InMemoryLruCache<Pair<Bitmap, File>>>()
        val mockGifInMemoryLruCache = mockk<InMemoryLruCache<Pair<ByteArray, File>>>()
        val mockFileInMemoryLruCache = mockk<InMemoryLruCache<Pair<ByteArray, File>>>()
        val mockImageDiskMemory = mockk<DiskMemory>()
        val mockGifDiskMemory = mockk<DiskMemory>()
        val mockFileDiskMemory = mockk<DiskMemory>()

        every { mockImageMemory.createInMemory() } returns mockImageInMemoryLruCache
        every { mockGifMemory.createInMemory() } returns mockGifInMemoryLruCache
        every { mockFileMemory.createInMemory() } returns mockFileInMemoryLruCache
        every { mockImageMemory.createDiskMemory() } returns mockImageDiskMemory
        every { mockGifMemory.createDiskMemory() } returns mockGifDiskMemory
        every { mockFileMemory.createDiskMemory() } returns mockFileDiskMemory

        val ctCaches = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)

        assertEquals(mockImageInMemoryLruCache, ctCaches.imageInMemory())
        assertEquals(mockGifInMemoryLruCache, ctCaches.gifInMemory())
        assertEquals(mockFileInMemoryLruCache, ctCaches.fileInMemory())
        assertEquals(mockImageDiskMemory, ctCaches.imageDiskMemory())
        assertEquals(mockGifDiskMemory, ctCaches.gifDiskMemory())
        assertEquals(mockFileDiskMemory, ctCaches.fileDiskMemory())
    }

    @Test
    fun `freeInMemory frees the image, gif and file caches`() {
        val mockImageMemory = mockk<Memory<Bitmap>>(relaxed = true)
        val mockGifMemory = mockk<Memory<ByteArray>>(relaxed = true)
        val mockFileMemory = mockk<Memory<ByteArray>>(relaxed = true)
        val caches = CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)

        caches.freeInMemory()

        verify(exactly = 1) { mockImageMemory.freeInMemory() }
        verify(exactly = 1) { mockGifMemory.freeInMemory() }
        verify(exactly = 1) { mockFileMemory.freeInMemory() }
    }

    @Test
    fun `companion freeInMemory frees the existing instance and is safe to repeat`() {
        val mockImageMemory = mockk<Memory<Bitmap>>(relaxed = true)
        val mockGifMemory = mockk<Memory<ByteArray>>(relaxed = true)
        val mockFileMemory = mockk<Memory<ByteArray>>(relaxed = true)
        CTCaches.instance(mockImageMemory, mockGifMemory, mockFileMemory)

        CTCaches.freeInMemory()
        CTCaches.freeInMemory()

        verify(exactly = 2) { mockImageMemory.freeInMemory() }
    }

    @Test
    fun `companion freeInMemory does nothing before the caches exist`() {
        CTCaches.clear()
        CTCaches.freeInMemory()
    }
}
