import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.view.View
import android.util.Log
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.clevertap.android.sdk.bitmap.BitmapSampling
import com.clevertap.android.sdk.inapp.images.memory.fileToSampledBitmap
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real device look check for the in-app image decode. It writes a real JPEG file, decodes it the old way (full size)
 * and the new way (`fileToBitmap`), draws both at the size the screen can show, saves both as PNG and logs how much
 * they differ. Rows are logged with the tag DOWNSAMPLE_ROW.
 */
@RunWith(AndroidJUnit4::class)
class InAppImageDownsampleInstrumentationTest {

    private val tag = "DOWNSAMPLE_ROW"
    private val dir: File
        get() = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    @After
    fun deleteGeneratedFiles() {
        dir.listFiles { f -> f.name.matches(Regex("(big|mid_.*)\\.jpg|(shown|crop)_.*\\.png")) }?.forEach { it.delete() }
    }

    private fun detailedImage(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), Color.rgb(250, 140, 40), Color.rgb(20, 60, 150), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        val random = Random(7)
        // fine detail: many thin lines, small circles and text, like a real photo with texture
        repeat(1500) {
            paint.color = Color.argb(160, random.nextInt(256), random.nextInt(256), random.nextInt(256))
            paint.strokeWidth = 1f + random.nextInt(3)
            canvas.drawLine(random.nextInt(width).toFloat(), random.nextInt(height).toFloat(), random.nextInt(width).toFloat(), random.nextInt(height).toFloat(), paint)
        }
        repeat(800) {
            paint.color = Color.argb(200, random.nextInt(256), random.nextInt(256), random.nextInt(256))
            canvas.drawCircle(random.nextInt(width).toFloat(), random.nextInt(height).toFloat(), 4f + random.nextInt(60), paint)
        }
        paint.color = Color.WHITE
        paint.textSize = height / 14f
        canvas.drawText("CleverTap in-app image $width x $height", width / 20f, height / 2f, paint)
        paint.textSize = height / 60f
        canvas.drawText("small print: the quick brown fox jumps over the lazy dog 0123456789", width / 20f, height / 2f + height / 12f, paint)
        return bitmap
    }

    /** Draws [source] scaled to [width] x [height], the same way an ImageView with fitCenter shows it. */
    private fun showAt(source: Bitmap, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        Canvas(out).drawBitmap(source, Rect(0, 0, source.width, source.height), Rect(0, 0, width, height), paint)
        return out
    }

    private fun meanDifference(a: Bitmap, b: Bitmap): Double {
        val pa = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val pb = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        var sum = 0L
        for (i in pa.indices) {
            sum += abs(Color.red(pa[i]) - Color.red(pb[i])) + abs(Color.green(pa[i]) - Color.green(pb[i])) + abs(Color.blue(pa[i]) - Color.blue(pb[i]))
        }
        return sum / (pa.size * 3.0)
    }

    private fun save(bitmap: Bitmap, name: String) {
        FileOutputStream(File(dir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun big_image_is_smaller_in_memory_and_looks_the_same_on_screen() {
        val metrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        val longer = maxOf(metrics.widthPixels, metrics.heightPixels)
        val shorter = minOf(metrics.widthPixels, metrics.heightPixels)
        assertEquals(longer, BitmapSampling.screenLongerSide())

        // just over twice the screen's longer side (the smallest size that is made smaller), 3:2 like a photo.
        // A bigger image would need a lot of memory on small devices.
        val width = (longer * 2.2).toInt()
        val height = width * 2 / 3
        val file = File(dir, "big.jpg")
        detailedImage(width, height).also { src ->
            FileOutputStream(file).use { src.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            src.recycle()
        }

        val full = BitmapFactory.decodeFile(file.absolutePath)
        assertNotNull(full)
        val sdk = fileToSampledBitmap(file)
        assertNotNull(sdk)
        sdk!!

        Log.i(tag, "screen=${metrics.widthPixels}x${metrics.heightPixels} file=${file.length() / 1024} KB image=${width}x$height")
        Log.i(tag, "old decode ${full.width}x${full.height} = ${full.byteCount / 1048576.0} MB")
        Log.i(tag, "new decode ${sdk.width}x${sdk.height} = ${sdk.byteCount / 1048576.0} MB")
        assertTrue(sdk.byteCount < full.byteCount)
        assertTrue("never smaller than the screen's longer side", maxOf(sdk.width, sdk.height) >= longer)

        // shown on the whole screen width (full screen in-app) and as a half-width card
        for ((label, showWidth) in listOf("full-width" to shorter, "half-width" to shorter / 2)) {
            val showHeight = showWidth * height / width
            val oldShown = showAt(full, showWidth, showHeight)
            val newShown = showAt(sdk, showWidth, showHeight)
            val diff = meanDifference(oldShown, newShown)
            Log.i(tag, "$label ${showWidth}x$showHeight: mean colour difference old vs new = ${"%.3f".format(diff)} (0 to 255)")
            save(oldShown, "shown_old_$label.png")
            save(newShown, "shown_new_$label.png")
            assertTrue("looks the same: difference $diff", diff < 5.0)
        }

        // a 1:1 crop of the small print at the size the screen shows it
        val showWidth = shorter
        val showHeight = showWidth * height / width
        save(Bitmap.createBitmap(showAt(full, showWidth, showHeight), 0, showHeight / 2 - 40, showWidth, 160), "crop_old.png")
        save(Bitmap.createBitmap(showAt(sdk, showWidth, showHeight), 0, showHeight / 2 - 40, showWidth, 160), "crop_new.png")
        full.recycle()
    }

    /** Draws [bitmap] into a [width] x [height] ImageView with centerCrop, the way the in-app cover layouts show it. */
    private fun renderCenterCrop(bitmap: Bitmap, width: Int, height: Int): Bitmap {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = ImageView(context)
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.setImageBitmap(bitmap)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(out))
        return out
    }

    /** Mean absolute Laplacian of the brightness. A higher number means sharper edges and finer detail. */
    private fun sharpness(bitmap: Bitmap): Double {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val luma = IntArray(pixels.size) { (Color.red(pixels[it]) * 3 + Color.green(pixels[it]) * 6 + Color.blue(pixels[it])) / 10 }
        var sum = 0L
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                sum += abs(4 * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - w] - luma[i + w])
            }
        }
        return sum.toDouble() / ((w - 2).toLong() * (h - 2))
    }

    /**
     * A wide image on a tall screen is the case where the sampled bitmap is stretched when it fills the view with
     * centerCrop. This draws the old (full size) and the new (sampled) bitmap in a real ImageView on the real screen
     * size, measures the sharpness of both and saves both pictures. Rows are logged with the tag SOFTNESS_ROW.
     */
    @Test
    fun wide_images_in_centerCrop_views_sharpness() {
        val metrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        val longer = maxOf(metrics.widthPixels, metrics.heightPixels)
        val shorter = minOf(metrics.widthPixels, metrics.heightPixels)

        for ((label, ratioW, ratioH) in listOf(Triple("3x2", 3, 2), Triple("16x9", 16, 9), Triple("2x1", 2, 1))) {
            val width = (longer * 2.2).toInt()
            val height = width * ratioH / ratioW
            val file = File(dir, "soft_src_$label.jpg")
            detailedImage(width, height).also { src ->
                FileOutputStream(file).use { src.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                src.recycle()
            }

            val old = BitmapFactory.decodeFile(file.absolutePath)
            val oldWidth = old.width
            val oldHeight = old.height
            val sampled = fileToSampledBitmap(file)!!
            assertTrue("sampling did not happen for $label", sampled.width < oldWidth)

            // the three places an in-app image fills a view with centerCrop. The card sizes follow the in-app
            // fragments: interstitial is the screen width minus 35dp on both sides and 1.78 times as tall, half
            // interstitial is the screen width minus 30dp on both sides and 1.3 times as tall (never taller than the screen).
            val interstitialWidth = shorter - (70 * metrics.density).toInt()
            val halfWidth = shorter - (60 * metrics.density).toInt()
            val views =
                listOf(
                    Triple("cover", shorter, longer),
                    Triple("interstitial", interstitialWidth, minOf((interstitialWidth * 1.78f).toInt(), longer)),
                    Triple("half", halfWidth, minOf((halfWidth * 1.3f).toInt(), longer)),
                )
            for ((view, viewWidth, viewHeight) in views) {
                val oldShown = renderCenterCrop(old, viewWidth, viewHeight)
                val newShown = renderCenterCrop(sampled, viewWidth, viewHeight)
                val oldScale = maxOf(viewWidth.toDouble() / oldWidth, viewHeight.toDouble() / oldHeight)
                val newScale = maxOf(viewWidth.toDouble() / sampled.width, viewHeight.toDouble() / sampled.height)
                val sharpOld = sharpness(oldShown)
                val sharpNew = sharpness(newShown)
                Log.i(
                    tag,
                    "SOFTNESS $view $label view=${viewWidth}x$viewHeight image=${oldWidth}x$oldHeight " +
                        "sampled=${sampled.width}x${sampled.height} " +
                        "scale old=${"%.2f".format(oldScale)} new=${"%.2f".format(newScale)} " +
                        "sharpness old=${"%.2f".format(sharpOld)} new=${"%.2f".format(sharpNew)} " +
                        "ratio=${"%.2f".format(sharpNew / sharpOld)} " +
                        "meanDiff=${"%.2f".format(meanDifference(oldShown, newShown))}",
                )
                save(oldShown, "softness_${view}_${label}_develop.png")
                save(newShown, "softness_${view}_${label}_downscale.png")
                // not a strict quality bar: it only catches a bitmap that is badly broken (blank or very blurry)
                assertTrue("$view $label is far too soft: ${sharpNew / sharpOld}", sharpNew / sharpOld > 0.3)
                oldShown.recycle()
                newShown.recycle()
            }
            old.recycle()

            sampled.recycle()
            file.delete()
        }
    }

    @Test
    fun normal_and_mid_size_images_are_decoded_exactly_as_before() {
        val metrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        val longer = maxOf(metrics.widthPixels, metrics.heightPixels)
        for (factor in listOf(0.5, 1.0, 1.5, 1.9)) {
            val width = (longer * factor).toInt()
            val height = width * 2 / 3
            val file = File(dir, "mid_$factor.jpg")
            detailedImage(width, height).also { src ->
                FileOutputStream(file).use { src.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                src.recycle()
            }
            val old = BitmapFactory.decodeFile(file.absolutePath)
            val new = fileToSampledBitmap(file)!!
            Log.i(tag, "factor $factor: old ${old.width}x${old.height} new ${new.width}x${new.height} same pixels=${old.sameAs(new)}")
            assertEquals(old.width, new.width)
            assertEquals(old.height, new.height)
            assertTrue(old.sameAs(new))
        }
    }
}
