package com.clevertap.android.sdk.inapp.fragment

import android.content.res.Configuration
import android.os.Build
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.R
import kotlin.math.ceil

/**
 * Keeps native in-app text readable when the user raises the system font size (accessibility).
 *
 * - The font scale an in-app sees is capped at [MAX_FONT_SCALE] (200%). The cap applies from Android 10. Before that it
 *   is left out, because the theme of the app cannot be copied to the capped font size there.
 * - Above 100% the title and message use the space they have and end with "…" when they do not fit.
 * - Buttons show one line and end with "…".
 *
 * At 100% nothing here runs, so the in-apps look exactly as before.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object InAppTextScaling {

    const val MAX_FONT_SCALE = 2.0f
    private const val DEFAULT_FONT_SCALE = 1.0f
    private const val MAX_FIT_STEPS = 8
    private const val MIN_MESSAGE_LINES_BEFORE_TITLE = 2

    // The views are found by id and not by resource name: an app that shrinks or renames its resources
    // (R8 / resource optimization in a release build) would otherwise make the names unreadable.
    private val titleIds =
        setOf(
            R.id.cover_title,
            R.id.interstitial_title,
            R.id.half_interstitial_title,
            R.id.header_title,
            R.id.footer_title,
        )
    private val messageIds =
        setOf(
            R.id.cover_message,
            R.id.interstitial_message,
            R.id.half_interstitial_message,
            R.id.header_message,
            R.id.footer_message,
        )

    /** Buttons whose height can grow with the text. */
    private val flexibleButtonIds =
        setOf(
            R.id.cover_button1,
            R.id.cover_button2,
            R.id.interstitial_button1,
            R.id.interstitial_button2,
            R.id.half_interstitial_button1,
            R.id.half_interstitial_button2,
        )

    /** Header and footer buttons fill a fixed area, so only their lines are limited. */
    private val fixedAreaButtonIds =
        setOf(
            R.id.header_button_1,
            R.id.header_button_2,
            R.id.footer_button_1,
            R.id.footer_button_2,
        )

    /**
     * The footer buttons lose their top and bottom padding and the footer title and message halve their top margins,
     * because the bigger text does not fit the fixed footer area. The header is not changed: it fits.
     */
    private val footerButtonIds = setOf(R.id.footer_button_1, R.id.footer_button_2)
    private val footerTextIds = setOf(R.id.footer_title, R.id.footer_message)

    /** The next change to make when the message does not fit. A null value means "leave as is". */
    data class FitStep(val titleMaxLines: Int?, val messageMaxLines: Int?)

    fun cappedFontScale(fontScale: Float): Float = minOf(fontScale, MAX_FONT_SCALE)

    fun shouldScale(fontScale: Float): Boolean = fontScale > DEFAULT_FONT_SCALE

    /**
     * Returns an inflater whose views see at most [MAX_FONT_SCALE]. The inflater is returned as it is when the font
     * scale is already within the cap, and before Android 10 (see below). Only the views inflated with the returned
     * inflater are affected, the Activity and the rest of the app keep the real font scale.
     *
     * Before Android 10 a theme cannot be copied to a context that has its own resources: only the platform attributes
     * are copied and the app's own (AppCompat) attributes are lost, so inflating a layout in a host screen throws. On
     * those versions the cap is left out. The text still fits the space and ends with "..." as usual.
     */
    fun withCappedFontScale(inflater: LayoutInflater): LayoutInflater {
        val context = inflater.context
        val fontScale = context.resources.configuration.fontScale
        if (fontScale <= MAX_FONT_SCALE || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return inflater
        }

        val cappedConfig =
            Configuration(context.resources.configuration).apply { this.fontScale = cappedFontScale(fontScale) }
        val cappedContext =
            ContextThemeWrapper(context, 0).apply {
                applyOverrideConfiguration(cappedConfig)
                // Without a theme of its own the wrapper would put the platform default theme on top of the real one.
                theme.setTo(context.theme)
            }
        return inflater.cloneInContext(cappedContext)
    }

    /**
     * Decides what to take away when the message runs [overflowPx] pixels past its space: first message lines (down to
     * 2), then title lines (down to 1), then the message down to 1 line. Returns null when nothing is left to take
     * away.
     */
    fun nextStep(
        titleLines: Int,
        titleLineHeight: Int,
        messageLines: Int,
        messageLineHeight: Int,
        overflowPx: Int,
    ): FitStep? {
        if (overflowPx <= 0) {
            return null
        }
        if (messageLines > MIN_MESSAGE_LINES_BEFORE_TITLE) {
            val remove = linesToRemove(overflowPx, messageLineHeight)
            return FitStep(null, maxOf(MIN_MESSAGE_LINES_BEFORE_TITLE, messageLines - remove))
        }
        if (titleLines > 1) {
            val remove = linesToRemove(overflowPx, titleLineHeight)
            return FitStep(maxOf(1, titleLines - remove), null)
        }
        if (messageLines > 1) {
            return FitStep(null, 1)
        }
        return null
    }

    private fun linesToRemove(overflowPx: Int, lineHeight: Int): Int =
        if (lineHeight <= 0) {
            1
        } else {
            maxOf(1, ceil(overflowPx / lineHeight.toDouble()).toInt())
        }

    /** Applies the button limits and starts fitting the title and message. Call once after the view is created. */
    fun apply(root: View) {
        applyButtonLimits(root)
        halveFooterMargins(root)
        fitTextToSpace(root)
    }

    private fun halveFooterMargins(view: View) {
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) halveFooterMargins(view.getChildAt(i))
        }
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams
        if (view.id in footerTextIds && params != null) {
            params.topMargin /= 2
            view.layoutParams = params
        }
    }

    /** Buttons: 1 line and "...". The height grows with the text, except in Header/Footer where the area is fixed. */
    private fun applyButtonLimits(view: View) {
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyButtonLimits(view.getChildAt(i))
        }
        if (view !is TextView) {
            return
        }
        val flexible = view.id in flexibleButtonIds
        if (!flexible && view.id !in fixedAreaButtonIds) {
            return
        }
        view.maxLines = 1
        view.ellipsize = TextUtils.TruncateAt.END
        if (flexible) {
            // Only a height given in dp can become a minimum. match_parent, wrap_content and 0dp (weight) stay as they
            // are.
            val params = view.layoutParams ?: return
            if (params.height > 0) {
                view.minHeight = params.height
                // TextView.setMinHeight does not set View.minimumHeight, which the fit reads to know how much room the
                // buttons need even when the card has squeezed them.
                view.minimumHeight = params.height
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT
                view.layoutParams = params
            }
        } else {
            trimFooterButtonPadding(view)
        }
    }

    private fun trimFooterButtonPadding(view: View) {
        if (view.id in footerButtonIds) {
            // The footer button has a fixed height. Its own top and bottom padding would take room from the bigger
            // label and cut it, so only the sides keep their padding.
            view.setPadding(view.paddingLeft, 0, view.paddingRight, 0)
        }
    }

    /**
     * The title and message first get all the lines they want. Only when the message runs past its space (the buttons,
     * or the bottom of its parent) lines are taken away, and the text ends with "...".
     */
    private fun fitTextToSpace(root: View) {
        val title = findTextView(root, titleIds)
        val message = findTextView(root, messageIds) ?: return
        title?.let {
            it.maxLines = Int.MAX_VALUE
            it.ellipsize = TextUtils.TruncateAt.END
        }
        message.maxLines = Int.MAX_VALUE
        message.ellipsize = TextUtils.TruncateAt.END

        val fitter = TextFitter(root, message, title)
        // The layout can change after the first pass (for example text wrapping), so this runs on every layout pass. It
        // stays until the view is detached. A new view (for example after a fold or unfold recreates the Activity) is
        // fitted again from the start.
        val listener = ViewTreeObserver.OnGlobalLayoutListener { fitter.fit() }
        root.viewTreeObserver.addOnGlobalLayoutListener(listener)
        root.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    v.viewTreeObserver.removeOnGlobalLayoutListener(listener)
                }
            },
        )
    }

    /** Takes lines away from the message (and the title) one step at a time until the message fits. */
    private class TextFitter(private val root: View, private val message: TextView, private val title: TextView?) {
        private var steps = 0
        // Two states are reused on every pass, so a banner on the host screen does not allocate on each layout pass.
        // They are two different objects and swap after each pass. If they were the same object, every pass would
        // look unchanged and the fitting would stop.
        private var state = LayoutState()
        private var lastState = LayoutState()
        // Height of the card when lines were last taken away, or -1 when none were.
        private var cutCardHeight = -1

        fun fit() {
            // Skips the passes that changed nothing.
            state.update(root, message, title)
            if (state.sameAs(lastState)) {
                return
            }
            // Something changed: keep this state as the last one and reuse the old object for the next pass.
            val previous = lastState
            lastState = state
            state = previous
            val cardHeight = (message.parent as? ViewGroup)?.height ?: 0
            if (cutCardHeight >= 0 && cardHeight > cutCardHeight) {
                giveLinesBack()
                return
            }
            val step = nextStepFor(overflowPx(message))
            if (step == null || steps >= MAX_FIT_STEPS) {
                return
            }
            steps++
            cutCardHeight = cardHeight
            step.titleMaxLines?.let { title?.maxLines = it }
            step.messageMaxLines?.let { message.maxLines = it }
        }

        /**
         * The card became bigger after lines were taken away (for example the Interstitial sets its own height after
         * the first pass), so the text may fit again. Lines only ever go away, so they all come back and the fit starts
         * again. Cutting never makes the card bigger, so this cannot go back and forth.
         */
        private fun giveLinesBack() {
            title?.maxLines = Int.MAX_VALUE
            message.maxLines = Int.MAX_VALUE
            steps = 0
            cutCardHeight = -1
        }

        private fun nextStepFor(overflow: Int): FitStep? =
            if (overflow <= 0) {
                null
            } else {
                nextStep(
                    titleLines = title?.lineCount ?: 0,
                    titleLineHeight = title?.lineHeight ?: 0,
                    messageLines = message.lineCount,
                    messageLineHeight = message.lineHeight,
                    overflowPx = overflow,
                )
            }
    }

    /**
     * Everything the overflow depends on: the sizes, the lines, and where each view of the card sits. When it is the
     * same as in the last pass there is nothing new to check.
     */
    private class LayoutState {
        // False until the first update, so the first pass is never skipped as "unchanged".
        private var filled = false
        private var rootWidth = 0
        private var rootHeight = 0
        private var messageLines = 0
        private var messageMaxLines = 0
        private var titleLines = 0
        private var titleMaxLines = 0
        private var cardHeight = 0
        // The top and the bottom of each view of the card, one after the other.
        private var edges = IntArray(0)

        fun update(root: View, message: TextView, title: TextView?) {
            filled = true
            rootWidth = root.width
            rootHeight = root.height
            messageLines = message.lineCount
            messageMaxLines = message.maxLines
            titleLines = title?.lineCount ?: -1
            titleMaxLines = title?.maxLines ?: -1
            val card = message.parent as? ViewGroup
            cardHeight = card?.height ?: -1
            val count = card?.childCount ?: 0
            if (edges.size != count * 2) {
                edges = IntArray(count * 2)
            }
            card?.let { group ->
                for (i in 0 until count) {
                    val child = group.getChildAt(i)
                    edges[i * 2] = child.top
                    edges[i * 2 + 1] = child.bottom
                }
            }
        }

        fun sameAs(other: LayoutState): Boolean =
            filled && other.filled && sameSizes(other) && sameLines(other) && edges.contentEquals(other.edges)

        private fun sameSizes(other: LayoutState) =
            rootWidth == other.rootWidth && rootHeight == other.rootHeight && cardHeight == other.cardHeight

        private fun sameLines(other: LayoutState) =
            messageLines == other.messageLines &&
                messageMaxLines == other.messageMaxLines &&
                titleLines == other.titleLines &&
                titleMaxLines == other.titleMaxLines
    }

    /** Pixels the message goes below the space it has. Positive means it does not fit. */
    private fun overflowPx(message: TextView): Int {
        val parent = message.parent as? ViewGroup ?: return 0
        var limit = parent.height - parent.paddingBottom
        for (i in 0 until parent.childCount) {
            val sibling = parent.getChildAt(i)
            if (sibling is ViewGroup && sibling.top >= message.top && hasButton(sibling)) {
                // The buttons need their own space, even when a long message has pushed them down or squeezed them.
                val needed = naturalHeight(sibling) + verticalMargins(sibling)
                limit = minOf(limit, parent.height - parent.paddingBottom - needed)
            }
        }
        // The parent can squeeze the view, so use what the text itself needs, not where the view ends.
        val textLayout = message.layout ?: return message.bottom - limit
        val textBottom = message.top + message.totalPaddingTop + textLayout.height + message.totalPaddingBottom
        return maxOf(message.bottom, textBottom) - limit
    }

    /**
     * Height the buttons container wants when nobody squeezes it. It is worked out from the text size and not by
     * measuring, because measuring a child here would change the size it really has.
     */
    private fun naturalHeight(group: ViewGroup): Int {
        val vertical = (group as? LinearLayout)?.orientation != LinearLayout.HORIZONTAL
        val heights =
            (0 until group.childCount)
                .map { group.getChildAt(it) }
                .filter { it.visibility != View.GONE }
                .map { childHeight(it) + verticalMargins(it) }
        val padding = group.paddingTop + group.paddingBottom
        val content =
            if (vertical) {
                heights.sum()
            } else {
                heights.maxOrNull() ?: 0
            }
        return padding + content
    }

    private fun childHeight(child: View): Int {
        var height = child.minimumHeight
        if (child is TextView) {
            height = maxOf(height, child.lineHeight + child.totalPaddingTop + child.totalPaddingBottom)
        }
        val declared = child.layoutParams?.height ?: 0
        return if (declared > 0) {
            maxOf(height, declared)
        } else {
            height
        }
    }

    private fun verticalMargins(child: View): Int {
        val params = child.layoutParams as? ViewGroup.MarginLayoutParams
        return (params?.topMargin ?: 0) + (params?.bottomMargin ?: 0)
    }

    private fun hasButton(group: ViewGroup): Boolean = (0 until group.childCount).any { group.getChildAt(it) is Button }

    private fun findTextView(root: View, ids: Set<Int>): TextView? {
        if (root is TextView && root.id in ids) {
            return root
        }
        val group = root as? ViewGroup ?: return null
        return (0 until group.childCount).firstNotNullOfOrNull { findTextView(group.getChildAt(it), ids) }
    }
}
