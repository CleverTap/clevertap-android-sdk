package com.clevertap.android.pushtemplates.content

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import com.clevertap.android.pushtemplates.ImageBorderData
import com.clevertap.android.pushtemplates.R
import com.clevertap.android.pushtemplates.TemplateDataFactory
import com.clevertap.android.pushtemplates.TemplateRenderer
import com.clevertap.android.pushtemplates.TemplateType
import com.clevertap.android.pushtemplates.VerticalImageTemplateData
import com.clevertap.android.pushtemplates.media.GifResult
import com.clevertap.android.pushtemplates.media.TemplateMediaManager
import com.clevertap.android.sdk.pushnotification.LaunchPendingIntentFactory
import io.mockk.every
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The collapsed image of the Vertical Image template gets the same corner radius and border as the expanded one. This
 * guards the view, which the data-only factory test cannot see.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.S]) // image styling is an API 31+ feature
class VerticalImageSmallContentViewTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val collapsedUrl = "https://example.com/collapsed.jpg"

    @Before
    fun setUp() {
        context.applicationInfo.nonLocalizedLabel = "Test App"
        mockkObject(LaunchPendingIntentFactory.Companion)
        every { LaunchPendingIntentFactory.getLaunchPendingIntent(any(), any()) } returns
            PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        mockkConstructor(TemplateMediaManager::class)
        every { anyConstructed<TemplateMediaManager>().getGifFrames(any(), any()) } returns GifResult.Error("no gif")
    }

    @After fun tearDown() = unmockkAll()

    @Test
    fun `fit center collapsed image is loaded with the border from the payload`() {
        val border = slot<ImageBorderData>()
        every {
            anyConstructed<TemplateMediaManager>().getStyledImageBitmap(collapsedUrl, capture(border), any())
        } returns Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

        VerticalImageSmallContentView(context, renderer(), data("fit_center"), Bundle())

        assertTrue(border.isCaptured)
        assertTrue(border.captured.isActive)
        assertEquals(12f, border.captured.cornerRadiusPercent)
        assertEquals(6f, border.captured.borderWidthValue)
        assertEquals(Color.RED, border.captured.borderColor)
    }

    @Test
    fun `center crop collapsed image draws the border colour on the frame`() {
        every { anyConstructed<TemplateMediaManager>().getStyledImageBitmap(collapsedUrl, any(), any()) } returns
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

        val view = VerticalImageSmallContentView(context, renderer(), data("center_crop"), Bundle())
        val root = view.remoteView.apply(context, FrameLayout(context))

        val frame = root.findViewById<View>(R.id.big_image_frame)
        assertNotNull(frame)
        assertEquals(Color.RED, (frame.background as ColorDrawable).color)
    }

    private fun renderer() = TemplateRenderer(context, Bundle()).apply { notificationId = 1 }

    private fun data(collapsedScaleType: String) =
        TemplateDataFactory.createTemplateData(
            TemplateType.VERTICAL_IMAGE,
            payload(collapsedScaleType),
            false,
            "alt",
        ) {
            arrayListOf()
        } as VerticalImageTemplateData

    private fun payload(collapsedScaleType: String) =
        Bundle().apply {
            putString("pt_id", "pt_vertical_img")
            putString("nt", "base title")
            putString("nm", "base message")
            putString("pt_title", "Title")
            putString("pt_msg", "Message")
            putString("pt_big_img", "https://example.com/expanded.jpg")
            putString("pt_big_img_collapsed", collapsedUrl)
            putString("pt_scale_type_collapsed", collapsedScaleType)
            putString("pt_img_corner_radius", "12")
            putString("pt_img_border_width", "6")
            putString("pt_img_border_clr", "#FF0000")
            putString("pt_dl1", "myapp://s1")
        }
}
