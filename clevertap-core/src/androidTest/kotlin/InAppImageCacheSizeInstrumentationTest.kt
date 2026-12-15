import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.clevertap.android.sdk.inapp.images.memory.fileToBitmap
import com.clevertap.android.sdk.utils.InMemoryLruCache
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real device check of the in-app image cache size limit. It writes real JPEG, PNG and WebP files of different
 * resolutions, decodes them with the same function the SDK uses for in-app images (`fileToBitmap`), and puts the
 * result in the real [InMemoryLruCache] with the 20 MB in-app image limit.
 *
 * Each result is logged with the tag IMAGE_CACHE_ROW so it can be copied into a pull request.
 */
@RunWith(AndroidJUnit4::class)
class InAppImageCacheSizeInstrumentationTest {

    private data class Sample(val name: String, val width: Int, val height: Int, val formats: List<String>)

    private val allFormats = listOf("JPEG", "PNG", "WEBP")
    private val limitKb = 20 * 1024 // MemoryCreator IMAGE_CACHE_MIN_KB

    private val samples =
        listOf(
            Sample("icon", 100, 100, allFormats),
            Sample("logo 1:1", 512, 512, allFormats),
            Sample("half interstitial 1.30:1", 1300, 1000, allFormats),
            Sample("interstitial 16:9 HD", 1280, 720, allFormats),
            Sample("interstitial 16:9 Full HD", 1920, 1080, allFormats),
            Sample("cover 2:1", 2160, 1080, allFormats),
            Sample("cover phone 9:16", 1080, 1920, allFormats),
            Sample("cover tall phone 9:20", 1080, 2400, allFormats),
            Sample("cover QHD+ phone", 1440, 3120, listOf("JPEG", "PNG")),
            Sample("tablet landscape", 2560, 1600, listOf("JPEG", "PNG")),
            Sample("4K 16:9", 3840, 2160, listOf("JPEG")),
            Sample("photo 12 MP", 4000, 3000, listOf("JPEG")),
        )

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "image-size-test")
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** A photo-like picture: smooth gradient plus some noise, so the compressed file is not unrealistically small. */
    private fun picture(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), Color.RED, Color.BLUE, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val random = Random(width * 31 + height)
        paint.shader = null
        repeat(400) {
            paint.color = Color.argb(255, random.nextInt(256), random.nextInt(256), random.nextInt(256))
            val x = random.nextInt(width).toFloat()
            val y = random.nextInt(height).toFloat()
            canvas.drawCircle(x, y, (minOf(width, height) / 20f) + random.nextInt(20), paint)
        }
        return bitmap
    }

    private fun format(name: String): Bitmap.CompressFormat =
        when (name) {
            "JPEG" -> Bitmap.CompressFormat.JPEG
            "PNG" -> Bitmap.CompressFormat.PNG
            else -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        }

    private fun writeFile(source: Bitmap, formatName: String, name: String): File {
        val file = File(dir, "$name.$formatName")
        FileOutputStream(file).use { source.compress(format(formatName), 85, it) }
        return file
    }

    @Test
    fun realFilesOfDifferentResolutionsAndFormats() {
        samples.forEach { sample ->
            val source = picture(sample.width, sample.height)
            sample.formats.forEach { formatName ->
                val file = writeFile(source, formatName, "${sample.width}x${sample.height}")

                // The same decode as the SDK uses for in-app images.
                val decoded = fileToBitmap(file)
                assertNotNull("${sample.name} $formatName should decode", decoded)
                decoded!!

                assertEquals(sample.width, decoded.width)
                assertEquals(sample.height, decoded.height)
                // Format and file size do not change the memory: decoded size is width x height x 4 bytes.
                assertEquals(
                    "${sample.name} $formatName bitmap bytes",
                    sample.width * sample.height * 4,
                    decoded.byteCount,
                )

                val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = limitKb)
                var accepted = true
                // A new copy each time, as if 12 different campaigns showed images of this size.
                repeat(12) {
                    val copy = fileToBitmap(file)!!
                    accepted = cache.add("k$it", Pair(copy, file)) && accepted
                }
                val retained = (0 until 12).count { cache.get("k$it") != null }
                val entryKb = decoded.byteCount / 1024 + 1
                val fitsAtAll = entryKb <= limitKb
                assertEquals("${sample.name} $formatName accepted", fitsAtAll, accepted)
                assertEquals(
                    "${sample.name} $formatName retained",
                    if (fitsAtAll) minOf(12, limitKb / entryKb) else 0,
                    retained,
                )

                Log.i(
                    "IMAGE_CACHE_ROW",
                    "${sample.name} | ${sample.width}x${sample.height} | $formatName | file ${file.length() / 1024} KB | " +
                        "bitmap ${decoded.byteCount / 1024 / 1024.0} MB | cached=${fitsAtAll} | fit at 20 MB = $retained",
                )
                decoded.recycle()
            }
            source.recycle()
        }
    }

    @Test
    fun cacheStaysWithinTheLimitWhenManyDifferentImagesAreShown() {
        val cache = InMemoryLruCache<Pair<Bitmap, File>>(maxSize = limitKb)
        val shown = mutableListOf<String>()
        // A mixed session: small, medium and full-screen images in turn.
        val mix = listOf(512 to 512, 1080 to 1920, 1920 to 1080, 100 to 100, 1080 to 2400, 1300 to 1000)

        repeat(30) { index ->
            val (w, h) = mix[index % mix.size]
            val file = writeFile(picture(w, h), "JPEG", "mix$index")
            val bitmap = fileToBitmap(file)!!
            cache.add("k$index", Pair(bitmap, file))
            shown.add("k$index")
        }

        var totalKb = 0
        shown.forEach { key ->
            cache.get(key)?.let { totalKb += it.first.byteCount / 1024 + 1 }
        }
        Log.i("IMAGE_CACHE_ROW", "mixed session of 30 images: cached ${totalKb / 1024.0} MB of a 20 MB limit")
        assertTrue("cache must stay within the limit, was $totalKb KB", totalKb <= limitKb)
        assertTrue("the newest image should be cached", cache.get("k29") != null)
        assertFalse("the oldest image should be evicted", cache.get("k0") != null)
    }
}
