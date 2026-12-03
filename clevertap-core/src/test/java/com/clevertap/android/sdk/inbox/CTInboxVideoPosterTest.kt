package com.clevertap.android.sdk.inbox

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import androidx.fragment.app.FragmentActivity
import com.clevertap.android.sdk.R
import com.clevertap.android.shared.test.BaseTestCase
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.spyk
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The area of a video that has a poster shows the grey of the placeholder until the poster is there. */
@RunWith(RobolectricTestRunner::class)
class CTInboxVideoPosterTest : BaseTestCase() {

    private lateinit var fragmentSpy: CTInboxListViewFragment

    @Before
    @Throws(Exception::class)
    override fun setUp() {
        super.setUp()
        val activity = mockk<FragmentActivity>(relaxed = true)
        fragmentSpy = spyk(CTInboxListViewFragment())
        every { fragmentSpy.activity } returns activity
        every { fragmentSpy.context } returns appCtx
        justRun { fragmentSpy.didShow(any(), any()) }
        fragmentSpy.haveVideoPlayerSupport = true
    }

    private fun message(orientation: String, type: String, poster: String?): CTInboxMessage {
        val posterPart = if (poster != null) ",\"poster\":\"$poster\"" else ""
        val json =
            """{"id":"1674122920_1674457409","msg":{"bg":"#ECEDF2","orientation":"$orientation",
            |"content":[{"key":5385896764,
            |"message":{"replacements":"SampleMessage","text":"SampleMessage","color":"#434761"},
            |"title":{"replacements":"SampleTitle","text":"SampleTitle","color":"#434761"},
            |"action":{"hasUrl":false,"hasLinks":false,"url":{},"links":[]},
            |"media":{"url":"https://example.com/clip.mp4","content_type":"video/mp4"$posterPart},"icon":{}}],
            |"type":"$type","tags":[],"enableTags":false},"isRead":false,"date":1674457409,
            |"wzrk_ttl":1675062209,"tags":[""],"wzrk_id":"1674122920_20230123",
            |"wzrkParams":{"wzrk_ttl":1675062209,"wzrk_id":"1674122920_20230123","wzrk_pivot":"wzrk_default"}}"""
                .trimMargin()
        return CTInboxMessage(JSONObject(json))
    }

    private class Row(val holder: CTInboxBaseMessageViewHolder, val images: List<ImageView>)

    private fun simpleRow(): Row {
        val view = LayoutInflater.from(appCtx).inflate(R.layout.inbox_simple_message_layout, null)
        val holder = CTSimpleMessageViewHolder(view)
        return Row(
            holder,
            listOf(R.id.media_image, R.id.square_media_image, R.id.default_media_image).map { view.findViewById(it) },
        )
    }

    private fun iconRow(): Row {
        val view = LayoutInflater.from(appCtx).inflate(R.layout.inbox_icon_message_layout, null)
        val holder = CTIconMessageViewHolder(view)
        return Row(
            holder,
            listOf(R.id.media_image, R.id.square_media_image, R.id.default_media_image).map { view.findViewById(it) },
        )
    }

    private fun shownImage(row: Row): ImageView {
        val shown = row.images.filter { it.visibility == View.VISIBLE }
        assertEquals(1, shown.size, "exactly one image shows the media")
        return shown.single()
    }

    private fun backgroundOf(image: ImageView) = (image.background as ColorDrawable).color

    private fun bindAndCheck(row: Row, type: String, orientation: String, poster: String?) {
        row.holder.configureWithMessage(message(orientation, type, poster), fragmentSpy, 0)
        assertEquals(GREY, backgroundOf(shownImage(row)), "$type row, orientation $orientation")
    }

    @Test
    fun `a simple row with a poster shows the grey until the poster is there`() {
        for (orientation in listOf("l", "p", "x")) {
            bindAndCheck(simpleRow(), "simple", orientation, "https://example.com/poster.png")
        }
    }

    @Test
    fun `an icon row with a poster shows the grey until the poster is there`() {
        for (orientation in listOf("l", "p", "x")) {
            bindAndCheck(iconRow(), "icon", orientation, "https://example.com/poster.png")
        }
    }

    @Test
    fun `a row without a poster shows the grey of its placeholder`() {
        bindAndCheck(simpleRow(), "simple", "l", null)
        bindAndCheck(iconRow(), "icon", "l", null)
    }

    @Test
    fun `a row bound again to a message without video gets its own background back`() {
        val row = simpleRow()
        row.holder.configureWithMessage(message("l", "simple", "https://example.com/poster.png"), fragmentSpy, 0)
        val image = shownImage(row)

        row.holder.configureWithMessage(
            CTInboxMessage(JSONObject(MESSAGE_WITHOUT_MEDIA)),
            fragmentSpy,
            0,
        )

        assertEquals(Color.parseColor("#ECEDF2"), backgroundOf(image))
    }

    @Test
    fun `the area gets its own background back when the poster is there and keeps the grey when it fails`() {
        val image = ImageView(appCtx).apply { setBackgroundColor(GREY) }
        val row = simpleRow()
        val listener = row.holder.posterListener(image, Color.parseColor("#ECEDF2"))

        assertFalse(listener.onLoadFailed(null, null, null, true))
        assertEquals(GREY, backgroundOf(image), "the error image stays on the grey")

        assertFalse(listener.onResourceReady(null, null, null, null, true))
        assertEquals(Color.parseColor("#ECEDF2"), backgroundOf(image))
    }

    @Test
    fun `the color that a row gave to the area is read from its background`() {
        val colored = ImageView(appCtx).apply { setBackgroundColor(Color.parseColor("#123456")) }
        val bare = ImageView(appCtx)

        assertEquals(Color.parseColor("#123456"), backgroundColorOf(colored))
        assertEquals(Color.TRANSPARENT, backgroundColorOf(bare))
    }

    @Test
    fun `the poster loader puts the grey on the area at once`() {
        val row = simpleRow()
        row.holder.context = appCtx
        val image = ImageView(appCtx).apply { setBackgroundColor(Color.parseColor("#123456")) }

        row.holder.loadVideoPoster(image, "https://example.com/poster.png")

        assertEquals(GREY, backgroundOf(image))
    }

    companion object {

        private const val GREY = 0xFFDDDDDD.toInt()
        private val MESSAGE_WITHOUT_MEDIA =
            """
            |{"id":"1674122920_1674457410","msg":{"bg":"#ECEDF2","orientation":"l",
            |"content":[{"key":5385896764,
            |"message":{"replacements":"SampleMessage","text":"SampleMessage","color":"#434761"},
            |"title":{"replacements":"SampleTitle","text":"SampleTitle","color":"#434761"},
            |"action":{"hasUrl":false,"hasLinks":false,"url":{},"links":[]},"media":{},"icon":{}}],
            |"type":"simple","tags":[],"enableTags":false},"isRead":false,"date":1674457409,
            |"wzrk_ttl":1675062209,"tags":[""],"wzrk_id":"1674122920_20230123",
            |"wzrkParams":{"wzrk_ttl":1675062209,"wzrk_id":"1674122920_20230123","wzrk_pivot":"wzrk_default"}}
            """
                .trimMargin()
    }
}
