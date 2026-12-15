package com.clevertap.android.sdk.utils

import android.graphics.Bitmap
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Uses real bitmaps and the real LruCache, the same way the in-app image cache is built, to check that the size limit
 * is applied to the data inside each entry.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class InMemoryLruCacheBitmapTest {

    /** The minimum in-app image cache limit (MemoryCreator IMAGE_CACHE_MIN_KB). */
    private val imageLimitKb = 20 * 1024

    private fun fullScreenBitmap() = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888) // about 8 MB

    private fun entry(bitmap: Bitmap, name: String = "f") = Pair(bitmap, File(name))

    @Test
    fun `full screen bitmaps are evicted when the limit is reached`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)

        repeat(50) { cache.add("k$it", entry(fullScreenBitmap())) }

        val retained = (0 until 50).count { cache.get("k$it") != null }
        // 8100 KB + 1 KB per entry: two fit in 20480 KB, a third does not.
        assertEquals(2, retained)
    }

    @Test
    fun `the newest entries are the ones kept`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)

        repeat(10) { cache.add("k$it", entry(fullScreenBitmap())) }

        assertNull(cache.get("k0"))
        assertNull(cache.get("k7"))
        assertNotNull(cache.get("k8"))
        assertNotNull(cache.get("k9"))
    }

    @Test
    fun `recently used entry survives and the unused one is evicted`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)
        cache.add("a", entry(fullScreenBitmap()))
        cache.add("b", entry(fullScreenBitmap()))

        cache.get("a") // a is now the most recently used

        cache.add("c", entry(fullScreenBitmap()))

        assertNotNull(cache.get("a"))
        assertNull(cache.get("b"))
        assertNotNull(cache.get("c"))
    }

    @Test
    fun `a bitmap larger than the whole limit is rejected and the old entry of that key is removed`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)
        cache.add("big", entry(Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)))
        assertNotNull(cache.get("big"))

        // 3000 x 2000 x 4 bytes is about 23 MB, more than the 20 MB limit.
        val tooBig = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888)
        val added = cache.add("big", entry(tooBig))

        assertFalse(added)
        assertNull(cache.get("big"))
    }

    @Test
    fun `a bitmap just under the limit is accepted`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)

        // 2500 x 2000 x 4 = 20,000,000 bytes, about 19,531 KB, plus 1 KB for the file, under 20,480 KB.
        val added = cache.add("k", entry(Bitmap.createBitmap(2500, 2000, Bitmap.Config.ARGB_8888)))

        assertTrue(added)
        assertNotNull(cache.get("k"))
    }

    @Test
    fun `many small images all stay cached`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)

        // 100 x 100 x 4 = 40,000 bytes, about 39 KB each. 200 of them are about 7.8 MB.
        repeat(200) { cache.add("k$it", entry(Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888))) }

        assertEquals(200, (0 until 200).count { cache.get("k$it") != null })
    }

    @Test
    fun `replacing a key does not keep two copies`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)

        cache.add("same", entry(fullScreenBitmap()))
        cache.add("same", entry(fullScreenBitmap()))
        cache.add("other", entry(fullScreenBitmap()))

        // If the replaced bitmap was still counted, only one of the two keys would remain.
        assertNotNull(cache.get("same"))
        assertNotNull(cache.get("other"))
    }

    @Test
    fun `gif and file caches count the bytes in each entry`() {
        val gifLimitKb = 5 * 1024
        val cache = InMemoryLruCache<Pair<ByteArray, File>>(maxSize = gifLimitKb)

        // 2 MB each plus 1 KB for the file: two fit in 5 MB, a third does not.
        repeat(5) { cache.add("g$it", Pair(ByteArray(2 * 1024 * 1024), File("g"))) }

        assertEquals(2, (0 until 5).count { cache.get("g$it") != null })
    }

    @Test
    fun `a byte array larger than the limit is rejected`() {
        val cache = InMemoryLruCache<Pair<ByteArray, File>>(maxSize = 5 * 1024)

        assertFalse(cache.add("big", Pair(ByteArray(6 * 1024 * 1024), File("g"))))
        assertNull(cache.get("big"))
    }

    @Test
    fun `empty clears the bitmap entries`() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = imageLimitKb)
        cache.add("a", entry(fullScreenBitmap()))

        cache.empty()

        assertTrue(cache.isEmpty())
        assertNull(cache.get("a"))
    }
}
