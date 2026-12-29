package com.clevertap.android.sdk.inapp.fragment

import android.content.Context
import android.content.res.Configuration
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.clevertap.android.sdk.R
import com.clevertap.android.sdk.inapp.fragment.InAppTextScaling.FitStep
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Text scaling for native in-apps: the 200% cap, when the changes run, and which lines are taken away first when the
 * message does not fit.
 */
@RunWith(RobolectricTestRunner::class)
class InAppTextScalingTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // ---------------------------------------------------------------------------------------
    // The 200% cap
    // ---------------------------------------------------------------------------------------

    @Test
    fun `font scale up to 200 percent is kept as it is`() {
        assertEquals(0.85f, InAppTextScaling.cappedFontScale(0.85f))
        assertEquals(1.0f, InAppTextScaling.cappedFontScale(1.0f))
        assertEquals(1.5f, InAppTextScaling.cappedFontScale(1.5f))
        assertEquals(2.0f, InAppTextScaling.cappedFontScale(2.0f))
    }

    @Test
    fun `font scale above 200 percent is capped at 200 percent`() {
        assertEquals(2.0f, InAppTextScaling.cappedFontScale(2.01f))
        assertEquals(2.0f, InAppTextScaling.cappedFontScale(3.0f))
        assertEquals(2.0f, InAppTextScaling.cappedFontScale(4.0f))
    }

    // ---------------------------------------------------------------------------------------
    // When the changes run: only above 100%, so 100% looks exactly as before
    // ---------------------------------------------------------------------------------------

    @Test
    fun `nothing runs at 100 percent or when the font is made smaller`() {
        assertFalse(InAppTextScaling.shouldScale(1.0f))
        assertFalse(InAppTextScaling.shouldScale(0.85f))
    }

    @Test
    fun `changes run for any font scale above 100 percent`() {
        assertTrue(InAppTextScaling.shouldScale(1.01f))
        assertTrue(InAppTextScaling.shouldScale(1.3f))
        assertTrue(InAppTextScaling.shouldScale(2.0f))
        assertTrue(InAppTextScaling.shouldScale(4.0f))
    }

    // ---------------------------------------------------------------------------------------
    // Which lines are taken away when the message does not fit
    // ---------------------------------------------------------------------------------------

    @Test
    fun `no step when the message fits`() {
        assertNull(InAppTextScaling.nextStep(2, 40, 6, 30, 0))
        assertNull(InAppTextScaling.nextStep(2, 40, 6, 30, -50))
    }

    @Test
    fun `a message that is one line too long loses one line`() {
        assertEquals(FitStep(null, 5), InAppTextScaling.nextStep(2, 40, 6, 30, 20))
        assertEquals(FitStep(null, 5), InAppTextScaling.nextStep(2, 40, 6, 30, 30))
    }

    @Test
    fun `a message loses as many lines as the overflow needs`() {
        assertEquals(FitStep(null, 3), InAppTextScaling.nextStep(2, 40, 6, 30, 90))
        assertEquals(FitStep(null, 2), InAppTextScaling.nextStep(2, 40, 6, 30, 91))
    }

    @Test
    fun `the message is never cut below 2 lines before the title is touched`() {
        assertEquals(FitStep(null, 2), InAppTextScaling.nextStep(2, 40, 6, 30, 1000))
        assertEquals(FitStep(null, 2), InAppTextScaling.nextStep(1, 40, 3, 30, 1000))
    }

    @Test
    fun `when the message is down to 2 lines the title loses its lines`() {
        assertEquals(FitStep(1, null), InAppTextScaling.nextStep(2, 40, 2, 30, 10))
        assertEquals(FitStep(1, null), InAppTextScaling.nextStep(3, 40, 2, 30, 80))
        assertEquals(FitStep(3, null), InAppTextScaling.nextStep(4, 40, 2, 30, 40))
        assertEquals(FitStep(2, null), InAppTextScaling.nextStep(4, 40, 2, 30, 80))
    }

    @Test
    fun `the title is never cut below 1 line`() {
        assertEquals(FitStep(1, null), InAppTextScaling.nextStep(2, 40, 2, 30, 5000))
    }

    @Test
    fun `last the message goes down to 1 line`() {
        assertEquals(FitStep(null, 1), InAppTextScaling.nextStep(1, 40, 2, 30, 10))
        assertEquals(FitStep(null, 1), InAppTextScaling.nextStep(0, 0, 2, 30, 10))
    }

    @Test
    fun `no step when nothing is left to take away`() {
        assertNull(InAppTextScaling.nextStep(1, 40, 1, 30, 10))
        assertNull(InAppTextScaling.nextStep(0, 0, 1, 30, 10))
    }

    @Test
    fun `a line height of zero does not crash and removes one line`() {
        assertEquals(FitStep(null, 5), InAppTextScaling.nextStep(2, 0, 6, 0, 100))
    }

    // ---------------------------------------------------------------------------------------
    // The views: buttons, and the title and message
    // ---------------------------------------------------------------------------------------

    private fun inflate(layout: Int): View = LayoutInflater.from(context).inflate(layout, null, false)

    private fun TextView.assertEndsWithDots(maxLines: Int) {
        assertEquals(maxLines, this.maxLines)
        assertEquals(TextUtils.TruncateAt.END, this.ellipsize)
    }

    @Test
    fun `interstitial buttons get one line, dots and a height that grows with the text`() {
        val root = inflate(R.layout.inapp_interstitial)
        val button = root.findViewById<Button>(R.id.interstitial_button1)
        val designHeight = button.layoutParams.height

        InAppTextScaling.apply(root)

        button.assertEndsWithDots(1)
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, button.layoutParams.height)
        assertEquals(designHeight, button.minHeight)
        // The fit reads View.minimumHeight, so a button the card has squeezed still counts with its design height.
        assertEquals(designHeight, button.minimumHeight)
    }

    @Test
    fun `both buttons of every card template are changed`() {
        val buttons =
            listOf(
                R.layout.inapp_cover to listOf(R.id.cover_button1, R.id.cover_button2),
                R.layout.inapp_interstitial to listOf(R.id.interstitial_button1, R.id.interstitial_button2),
                R.layout.inapp_half_interstitial to
                    listOf(R.id.half_interstitial_button1, R.id.half_interstitial_button2),
            )
        buttons.forEach { (layout, ids) ->
            val root = inflate(layout)
            InAppTextScaling.apply(root)
            ids.forEach { id ->
                val button = root.findViewById<Button>(id)
                button.assertEndsWithDots(1)
                assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, button.layoutParams.height)
            }
        }
    }

    @Test
    fun `header and footer buttons keep their fixed area but get one line and dots`() {
        val header = inflate(R.layout.inapp_header)
        InAppTextScaling.apply(header)
        val headerButton = header.findViewById<Button>(R.id.header_button_1)
        headerButton.assertEndsWithDots(1)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, headerButton.layoutParams.height)

        val footer = inflate(R.layout.inapp_footer)
        InAppTextScaling.apply(footer)
        val footerButton = footer.findViewById<Button>(R.id.footer_button_1)
        footerButton.assertEndsWithDots(1)
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, footerButton.layoutParams.height)
    }

    @Test
    fun `footer buttons lose their top and bottom padding but keep the sides`() {
        val root = inflate(R.layout.inapp_footer)
        val ids = listOf(R.id.footer_button_1, R.id.footer_button_2)
        ids.forEach { root.findViewById<Button>(it).setPadding(30, 12, 40, 14) }

        InAppTextScaling.apply(root)

        ids.forEach { id ->
            val button = root.findViewById<Button>(id)
            assertEquals(
                listOf(30, 0, 40, 0),
                listOf(button.paddingLeft, button.paddingTop, button.paddingRight, button.paddingBottom),
                "button $id",
            )
        }
    }

    @Test
    fun `header buttons keep all their padding but still get one line and dots`() {
        val root = inflate(R.layout.inapp_header)
        val ids = listOf(R.id.header_button_1, R.id.header_button_2)
        ids.forEach { root.findViewById<Button>(it).setPadding(30, 12, 40, 14) }

        InAppTextScaling.apply(root)

        ids.forEach { id ->
            val button = root.findViewById<Button>(id)
            assertEquals(
                listOf(30, 12, 40, 14),
                listOf(button.paddingLeft, button.paddingTop, button.paddingRight, button.paddingBottom),
                "button $id",
            )
            button.assertEndsWithDots(1)
        }
    }

    @Test
    fun `footer title and message top margins are halved`() {
        val root = inflate(R.layout.inapp_footer)
        val ids = listOf(R.id.footer_title, R.id.footer_message)
        val before = ids.map { topMargin(root, it) }

        InAppTextScaling.apply(root)

        assertEquals(before.map { it / 2 }, ids.map { topMargin(root, it) })
        assertTrue(before.all { it > 0 })
    }

    @Test
    fun `header title and message margins are not changed`() {
        val root = inflate(R.layout.inapp_header)
        val ids = listOf(R.id.header_title, R.id.header_message)
        val before = ids.map { topMargin(root, it) }

        InAppTextScaling.apply(root)

        assertEquals(before, ids.map { topMargin(root, it) })
    }

    private fun topMargin(root: View, id: Int) =
        (root.findViewById<TextView>(id).layoutParams as ViewGroup.MarginLayoutParams).topMargin

    @Test
    fun `interstitial title and message margins are not changed`() {
        val root = inflate(R.layout.inapp_interstitial)
        val ids = listOf(R.id.interstitial_title, R.id.interstitial_message)
        fun margins() = ids.map {
            (root.findViewById<TextView>(it).layoutParams as ViewGroup.MarginLayoutParams).topMargin
        }
        val before = margins()

        InAppTextScaling.apply(root)

        assertEquals(before, margins())
    }

    @Test
    fun `buttons that can grow keep all their padding`() {
        val root = inflate(R.layout.inapp_interstitial)
        val button = root.findViewById<Button>(R.id.interstitial_button1)
        button.setPadding(30, 12, 40, 14)

        InAppTextScaling.apply(root)

        assertEquals(
            listOf(30, 12, 40, 14),
            listOf(button.paddingLeft, button.paddingTop, button.paddingRight, button.paddingBottom),
        )
    }

    @Test
    fun `the old layout limits on title and message are lifted so the text can use the space`() {
        // The interstitial layout limits the title to 1 line and the message to 3 lines.
        val root = inflate(R.layout.inapp_interstitial)
        val title = root.findViewById<TextView>(R.id.interstitial_title)
        val message = root.findViewById<TextView>(R.id.interstitial_message)
        assertEquals(1, title.maxLines)
        assertEquals(3, message.maxLines)

        InAppTextScaling.apply(root)

        title.assertEndsWithDots(Int.MAX_VALUE)
        message.assertEndsWithDots(Int.MAX_VALUE)
    }

    @Test
    fun `cover message keeps no line limit and gets dots for the case it does not fit`() {
        val root = inflate(R.layout.inapp_cover)
        InAppTextScaling.apply(root)

        root.findViewById<TextView>(R.id.cover_message).assertEndsWithDots(Int.MAX_VALUE)
        root.findViewById<TextView>(R.id.cover_title).assertEndsWithDots(Int.MAX_VALUE)
    }

    @Test
    fun `header and footer title and message get dots`() {
        val header = inflate(R.layout.inapp_header)
        InAppTextScaling.apply(header)
        header.findViewById<TextView>(R.id.header_title).assertEndsWithDots(Int.MAX_VALUE)
        header.findViewById<TextView>(R.id.header_message).assertEndsWithDots(Int.MAX_VALUE)

        val footer = inflate(R.layout.inapp_footer)
        InAppTextScaling.apply(footer)
        footer.findViewById<TextView>(R.id.footer_title).assertEndsWithDots(Int.MAX_VALUE)
        footer.findViewById<TextView>(R.id.footer_message).assertEndsWithDots(Int.MAX_VALUE)
    }

    @Test
    fun `a layout without a message is left alone`() {
        val root = android.widget.FrameLayout(context)
        val other =
            TextView(context).apply {
                id = View.generateViewId()
                maxLines = 3
            }
        root.addView(other)

        InAppTextScaling.apply(root)

        assertEquals(3, other.maxLines)
        assertNull(other.ellipsize)
    }

    // ---------------------------------------------------------------------------------------
    // The 200% cap on the inflater
    // ---------------------------------------------------------------------------------------

    private fun inflaterWithFontScale(fontScale: Float): LayoutInflater {
        val config = Configuration(context.resources.configuration).apply { this.fontScale = fontScale }
        return LayoutInflater.from(context.createConfigurationContext(config))
    }

    @Test
    @Config(sdk = [33])
    fun `an inflater above 200 percent sees 200 percent`() {
        listOf(2.01f, 3.0f, 4.0f).forEach { scale ->
            val capped = InAppTextScaling.withCappedFontScale(inflaterWithFontScale(scale))
            assertEquals(2.0f, capped.context.resources.configuration.fontScale)
        }
    }

    @Test
    fun `the cap does not change the real font scale of the app`() {
        val original = inflaterWithFontScale(4.0f)
        InAppTextScaling.withCappedFontScale(original)
        assertEquals(4.0f, original.context.resources.configuration.fontScale)
    }

    @Test
    fun `an inflater up to 200 percent is returned as it is`() {
        listOf(0.85f, 1.0f, 1.3f, 2.0f).forEach { scale ->
            val inflater = inflaterWithFontScale(scale)
            assertSame(inflater, InAppTextScaling.withCappedFontScale(inflater))
        }
    }

    @Test
    @Config(sdk = [33])
    fun `text inflated with the capped inflater is not larger than at 200 percent`() {
        val at4 = InAppTextScaling.withCappedFontScale(inflaterWithFontScale(4.0f))
        val at2 = inflaterWithFontScale(2.0f)
        val size4 = at4.inflate(R.layout.inapp_cover, null, false).findViewById<TextView>(R.id.cover_message).textSize
        val size2 = at2.inflate(R.layout.inapp_cover, null, false).findViewById<TextView>(R.id.cover_message).textSize
        assertEquals(size2, size4)
    }

    // ---------------------------------------------------------------------------------------
    // Button height guard: only a height in dp becomes a minimum
    // ---------------------------------------------------------------------------------------

    private fun buttonWithHeight(id: Int, height: Int): Button {
        val button =
            Button(context).apply {
                this.id = id
                layoutParams = ViewGroup.LayoutParams(0, height)
            }
        FrameLayout(context).addView(button)
        return button
    }

    @Test
    fun `a button with wrap_content or match_parent height keeps its height and gets no minimum`() {
        listOf(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, 0).forEach { height ->
            val button = buttonWithHeight(R.id.cover_button1, height)
            val minHeightBefore = button.minHeight
            InAppTextScaling.apply(button.parent as View)
            assertEquals(height, button.layoutParams.height)
            assertEquals(minHeightBefore, button.minHeight)
            button.assertEndsWithDots(1)
        }
    }

    @Test
    fun `a button with a height in dp keeps that height as its minimum`() {
        val button = buttonWithHeight(R.id.cover_button1, 126)
        InAppTextScaling.apply(button.parent as View)
        assertEquals(126, button.minHeight)
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, button.layoutParams.height)
    }

    @Test
    fun `a button without one of the in-app ids is not touched even if its name looks like one`() {
        val button =
            Button(context).apply {
                id = View.generateViewId()
                maxLines = 4
            }
        FrameLayout(context).addView(button)
        InAppTextScaling.apply(button.parent as View)
        assertEquals(4, button.maxLines)
        assertNull(button.ellipsize)
    }

    // ---------------------------------------------------------------------------------------
    // The fitting itself: a message that does not fit loses lines, one that fits keeps all of them
    // ---------------------------------------------------------------------------------------

    // The header is 170dp high; Robolectric uses a density of 1.
    private val headerHeightPx = (170 * context.resources.displayMetrics.density).toInt()

    private fun measureAndLayout(root: View, widthPx: Int, heightPx: Int) {
        root.measure(
            MeasureSpec.makeMeasureSpec(widthPx, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    }

    @Test
    fun `a message that does not fit in the header loses lines and ends with dots`() {
        val root = inflate(R.layout.inapp_header)
        val message = root.findViewById<TextView>(R.id.header_message)
        val title = root.findViewById<TextView>(R.id.header_title)
        // Robolectric does not wrap long text, so the lines are made with line breaks.
        title.text = "Festive offer\nfor you now"
        message.text =
            "Get flat 20% off\non your first order\nabove 499 and enjoy\nfree delivery, extra\ncashback and rewards"
        title.textSize = 40f
        message.textSize = 40f

        InAppTextScaling.apply(root)
        repeat(10) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }

        assertTrue(
            message.maxLines < 5,
            "the message must lose lines when it does not fit, but has ${message.maxLines}",
        )
        assertTrue(message.maxLines >= 1)
        assertEquals(TextUtils.TruncateAt.END, message.ellipsize)
    }

    @Test
    fun `a short message that fits keeps every line`() {
        val root = inflate(R.layout.inapp_header)
        val message = root.findViewById<TextView>(R.id.header_message)
        message.text = "Hi"
        root.findViewById<TextView>(R.id.header_title).text = "Hi"

        InAppTextScaling.apply(root)
        repeat(3) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }

        assertEquals(Int.MAX_VALUE, message.maxLines)
    }

    @Test
    fun `a card that shrinks after the first pass is checked again even when the screen size did not change`() {
        val root = inflate(R.layout.inapp_header)
        val message = root.findViewById<TextView>(R.id.header_message)
        val card = message.parent as ViewGroup
        root.findViewById<TextView>(R.id.header_title).text = "Hi"
        message.text = "one\ntwo\nthree\nfour\nfive\nsix"
        message.textSize = 30f
        val cardHeightPx = card.layoutParams.height

        // First pass: the card is tall, everything fits.
        card.layoutParams = card.layoutParams.apply { height = 1500 }
        InAppTextScaling.apply(root)
        measureAndLayout(root, 1080, headerHeightPx)
        root.viewTreeObserver.dispatchOnGlobalLayout()
        assertEquals(Int.MAX_VALUE, message.maxLines)

        // Second pass: same screen size, but the card became small (for example the image was decoded).
        card.layoutParams = card.layoutParams.apply { height = cardHeightPx }
        repeat(6) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }

        assertTrue(
            message.maxLines < 6,
            "the message must lose lines once the card is small, but has ${message.maxLines}",
        )
    }

    @Test
    fun `a card that grows after lines were taken away gets its lines back`() {
        val root = inflate(R.layout.inapp_header)
        val message = root.findViewById<TextView>(R.id.header_message)
        val card = message.parent as ViewGroup
        root.findViewById<TextView>(R.id.header_title).text = "Hi"
        message.text = "one\ntwo\nthree\nfour\nfive\nsix"
        message.textSize = 30f

        // First pass: the card is small, so the message loses lines.
        InAppTextScaling.apply(root)
        repeat(8) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }
        assertTrue(message.maxLines < 6, "the message must lose lines in a small card, but has ${message.maxLines}")

        // Later the card becomes big (for example the Interstitial sets its own height): all lines fit again.
        card.layoutParams = card.layoutParams.apply { height = 1500 }
        repeat(8) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }

        assertEquals(Int.MAX_VALUE, message.maxLines)
    }

    @Test
    fun `a card that stays the same size does not get its lines back`() {
        val root = inflate(R.layout.inapp_header)
        val message = root.findViewById<TextView>(R.id.header_message)
        root.findViewById<TextView>(R.id.header_title).text = "Hi"
        message.text = "one\ntwo\nthree\nfour\nfive\nsix"
        message.textSize = 30f

        InAppTextScaling.apply(root)
        repeat(8) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }
        val cutTo = message.maxLines
        repeat(8) {
            measureAndLayout(root, 1080, headerHeightPx)
            root.viewTreeObserver.dispatchOnGlobalLayout()
        }

        assertTrue(cutTo < 6)
        assertEquals(cutTo, message.maxLines)
    }
}
