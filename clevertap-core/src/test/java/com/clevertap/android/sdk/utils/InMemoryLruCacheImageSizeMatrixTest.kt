package com.clevertap.android.sdk.utils

import android.graphics.Bitmap
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Runs the in-app image cache with many realistic image sizes (decoded bitmap sizes, ARGB_8888, 4 bytes per pixel) and
 * checks, for each size, whether it is cached and how many fit in the limit. The cache stores the decoded bitmap, so
 * the image format (JPG, PNG, WebP) and the file size do not change the numbers, only width x height does.
 *
 * The limit is max(heap / 32, 20 MB): 20 MB on most phones, 32 MB on a 1 GB heap.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class InMemoryLruCacheImageSizeMatrixTest {

    private data class Sample(val name: String, val width: Int, val height: Int)

    private val samples =
        listOf(
            Sample("icon", 100, 100),
            Sample("logo / header 1:1", 512, 512),
            Sample("half interstitial 1.30:1", 1300, 1000),
            Sample("interstitial 16:9 (HD)", 1280, 720),
            Sample("interstitial 16:9 (Full HD)", 1920, 1080),
            Sample("cover 2:1", 2160, 1080),
            Sample("cover phone 9:16", 1080, 1920),
            Sample("cover tall phone 9:20", 1080, 2400),
            Sample("cover QHD+ phone", 1440, 3120),
            Sample("tablet landscape", 2560, 1600),
            Sample("4K 16:9", 3840, 2160),
            Sample("photo 12 MP", 4000, 3000),
            Sample("photo 48 MP", 8000, 6000),
        )

    private fun entryKb(sample: Sample): Int = sample.width * sample.height * 4 / 1024 + 1 // 1 KB for the file

    /** Adds [count] copies of the sample, returns (accepted, retained). */
    private fun run(sample: Sample, limitKb: Int, count: Int = 40): Pair<Boolean, Int> {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = limitKb)
        var accepted = true
        repeat(count) {
            val bitmap = Bitmap.createBitmap(sample.width, sample.height, Bitmap.Config.ARGB_8888)
            accepted = cache.add("k$it", Pair(bitmap, File("f"))) && accepted
        }
        return accepted to (0 until count).count { cache.get("k$it") != null }
    }

    @Test
    fun `every sample behaves as the size says at the 20 MB limit`() {
        val limitKb = 20 * 1024
        samples.forEach { sample ->
            val kb = entryKb(sample)
            val (accepted, retained) = run(sample, limitKb)
            if (kb > limitKb) {
                assertFalse(accepted, "${sample.name} should be rejected")
                assertEquals(0, retained, "${sample.name} should not be cached")
            } else {
                assertTrue(accepted, "${sample.name} should be accepted")
                assertEquals(minOf(40, limitKb / kb), retained, "${sample.name} count that fits")
            }
        }
    }

    @Test
    fun `every sample behaves as the size says at the 32 MB limit of a 1 GB heap`() {
        val limitKb = 32 * 1024
        samples.forEach { sample ->
            val kb = entryKb(sample)
            val (accepted, retained) = run(sample, limitKb)
            if (kb > limitKb) {
                assertFalse(accepted, "${sample.name} should be rejected")
                assertEquals(0, retained)
            } else {
                assertTrue(accepted, "${sample.name} should be accepted")
                assertEquals(minOf(40, limitKb / kb), retained, "${sample.name} count that fits")
            }
        }
    }

    @Test
    fun `size table for the pull request`() {
        val limits = listOf(20 * 1024, 32 * 1024)
        val lines = StringBuilder()
        lines.appendLine("| Image | Pixels | Bitmap in memory | Cached at 20 MB | Fit at 20 MB | Fit at 32 MB |")
        lines.appendLine("|---|---|---|---|---|---|")
        samples.forEach { sample ->
            val mb = sample.width * sample.height * 4 / 1024.0 / 1024.0
            val (accepted20, fit20) = run(sample, limits[0])
            val (_, fit32) = run(sample, limits[1])
            lines.appendLine(
                "| ${sample.name} | ${sample.width}x${sample.height} | ${"%.1f".format(mb)} MB | " +
                    "${if (accepted20) "yes" else "no (bigger than the limit)"} | $fit20 | $fit32 |",
            )
        }
        println("IMAGE_SIZE_TABLE_START\n$lines\nIMAGE_SIZE_TABLE_END")
    }

    @Test
    fun `gif and file caches with different payload sizes`() {
        // GIF limit 5 MB, file limit 15 MB (MemoryCreator minimums).
        val payloadsKb = listOf(100, 500, 1_024, 2_048, 5_000, 10_000)
        listOf("gif" to 5 * 1024, "file" to 15 * 1024).forEach { (type, limitKb) ->
            payloadsKb.forEach { payload ->
                val cache = InMemoryLruCache<Pair<ByteArray, File>>(maxSize = limitKb)
                var accepted = true
                repeat(40) { accepted = cache.add("k$it", Pair(ByteArray(payload * 1024), File("f"))) && accepted }
                val retained = (0 until 40).count { cache.get("k$it") != null }
                val entry = payload + 1
                if (entry > limitKb) {
                    assertFalse(accepted, "$type $payload KB should be rejected")
                    assertEquals(0, retained)
                } else {
                    assertTrue(accepted, "$type $payload KB should be accepted")
                    assertEquals(minOf(40, limitKb / entry), retained, "$type $payload KB count that fits")
                }
            }
        }
    }
}
