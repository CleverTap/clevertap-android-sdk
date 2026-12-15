package com.clevertap.android.sdk.inapp.images

import com.clevertap.android.sdk.bitmap.HttpBitmapLoader
import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation
import com.clevertap.android.sdk.inapp.data.CtCacheType
import com.clevertap.android.sdk.network.DownloadedBitmap
import com.clevertap.android.sdk.network.DownloadedBitmapFactory
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Checks which download operation each in-app cache type uses. Only the IMAGE type may decode a smaller bitmap. */
class FileFetchApiTest {

    private val url = "https://example.com/image.jpg"

    @Before
    fun setUp() {
        mockkStatic(HttpBitmapLoader::class)
        every { HttpBitmapLoader.getHttpBitmap(any(), any()) } returns
            DownloadedBitmapFactory.nullBitmapWithStatus(DownloadedBitmap.Status.DOWNLOAD_FAILED)
    }

    @After
    fun tearDown() {
        unmockkStatic(HttpBitmapLoader::class)
    }

    private fun operationFor(type: CtCacheType): HttpBitmapOperation {
        FileFetchApi().makeApiCallForFile(Pair(url, type))
        val operation = slot<HttpBitmapOperation>()
        verify { HttpBitmapLoader.getHttpBitmap(capture(operation), any()) }
        return operation.captured
    }

    @Test
    fun `image uses the operation that decodes a smaller bitmap`() {
        assertEquals(HttpBitmapOperation.DOWNLOAD_INAPP_IMAGE, operationFor(CtCacheType.IMAGE))
    }

    @Test
    fun `gif keeps the full size bitmap operation`() {
        assertEquals(HttpBitmapOperation.DOWNLOAD_INAPP_BITMAP, operationFor(CtCacheType.GIF))
    }

    @Test
    fun `files keep the bytes only operation`() {
        assertEquals(HttpBitmapOperation.DOWNLOAD_BYTES, operationFor(CtCacheType.FILES))
    }
}
