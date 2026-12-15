package com.clevertap.android.sdk.bitmap

import com.clevertap.android.sdk.bitmap.HttpBitmapLoader.HttpBitmapOperation
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** Checks which decoder the in-app download operations use. */
class HttpBitmapLoaderTest {

    @Test
    fun `in-app image operation uses the decoder that makes a smaller bitmap`() {
        val reader = HttpBitmapLoader.inAppBitmapReader(HttpBitmapOperation.DOWNLOAD_INAPP_IMAGE)

        assertTrue(reader is InAppBitmapInputStreamDecoder)
    }

    @Test
    fun `in-app bitmap operation, used by Utils getBitmapFromURL and gifs, keeps the plain full size decoder`() {
        val reader = HttpBitmapLoader.inAppBitmapReader(HttpBitmapOperation.DOWNLOAD_INAPP_BITMAP)

        assertEquals(BitmapInputStreamDecoder::class, reader::class)
        assertTrue((reader as BitmapInputStreamDecoder).saveBytes)
    }
}
