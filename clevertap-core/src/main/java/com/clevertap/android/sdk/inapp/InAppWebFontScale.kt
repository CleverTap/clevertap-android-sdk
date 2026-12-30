package com.clevertap.android.sdk.inapp

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.TypedValue
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.Logger
import com.clevertap.android.sdk.inapp.fragment.InAppTextScaling
import kotlin.math.roundToInt

/**
 * Hands the phone's font size to HTML and advanced-builder (AIB) in-apps as CSS. It is on by default and the app can
 * turn it off with the `CLEVERTAP_INAPP_FONT_SCALE_ENABLED` manifest flag set to `0` or `false` (see
 * [CTInAppWebView.fontScalingEnabled]). When it is off nothing here runs. When it is on, the font scale also changes
 * every `rem` length (padding, widths, heights), which can change a page that was built with `rem`.
 *
 * When the phone's font scale is above 100%, the page gets `:root{--ct-font-scale:1.5}html{font-size:150%}`, capped at
 * 200%. On Android 14+ the number follows the system's own curve (see [rootScale]), for example 1.75 at 200%. Text
 * sized in `rem`/`em`, or with `var(--ct-font-scale)`, then follows the phone's font size. Text sized in `px` does not
 * change. At 100% or less nothing is added, so these in-apps look exactly as before. A scale that rounds to 100% (for
 * example 1.004) also adds nothing. The WebView `textZoom` stays at 100.
 *
 * The style goes right after a plain `<head>` tag. [addTo] places it in pages that do not have one.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object InAppWebFontScale {

    private const val PERCENT = 100
    private const val COMMENT_START = "<!--"
    private const val COMMENT_END = "-->"
    // "<!-->" and "<!--->" are comments that end at once, so the closing "-->" may share its "--" with the opening.
    private const val COMMENT_OVERLAP = 2

    // Only the start of a page is searched for the head and html tags. A real head comes long before this.
    private const val SCAN_LIMIT = 64 * 1024

    // Comments are blanked out before this runs, so only spaces and a byte order mark can come before the DOCTYPE.
    private val DOCTYPE = Regex("^[\\s\uFEFF]*<!doctype[^>]*>", RegexOption.IGNORE_CASE)

    private const val BASE_FONT_SP = 16f

    /**
     * The style tag for the phone's current font size, or an empty string when the font scale is 100% or less. See
     * [rootScale] for how the size is worked out.
     */
    fun styleFor(context: Context): String =
        try {
            val fontScale = context.resources.configuration.fontScale
            if (InAppTextScaling.shouldScale(fontScale)) {
                styleFor(rootScale(context, fontScale))
            } else {
                ""
            }
        } catch (t: Throwable) {
            // The page is drawn as before. The font size must never stop an in-app from showing.
            Logger.d("InAppWebFontScale: the font scale could not be read, the page is drawn as before")
            ""
        }

    /**
     * How much the page's root size (16 CSS px) should grow. The font scale is capped at 200% first.
     *
     * From Android 14 the system grows big text less than small text. Here the system itself is asked how big 16sp
     * gets, so the page body text matches the native in-apps. Before Android 14 text grows by the font scale, so the
     * capped font scale is used.
     *
     * A new context is built only when the font scale has to be capped. Otherwise the context already shows the right
     * font scale, and its own metrics have the right curve.
     */
    fun rootScale(context: Context, fontScale: Float, sdkInt: Int = Build.VERSION.SDK_INT): Float {
        val capped = InAppTextScaling.cappedFontScale(fontScale)
        if (sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return capped
        }
        val resources = context.resources
        val metrics =
            if (resources.configuration.fontScale == capped) {
                resources.displayMetrics
            } else {
                val config = Configuration(resources.configuration).apply { this.fontScale = capped }
                context.createConfigurationContext(config).resources.displayMetrics
            }
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, BASE_FONT_SP, metrics) /
            (BASE_FONT_SP * metrics.density)
    }

    /** The style tag to add to the page for a root [fontScale], or an empty string when it is 100% or less. */
    fun styleFor(fontScale: Float): String {
        if (!InAppTextScaling.shouldScale(fontScale)) {
            return ""
        }
        val scale = InAppTextScaling.cappedFontScale(fontScale)
        val percent = (scale * PERCENT).roundToInt()
        // A scale like 1.004 rounds to 100%, which means no change, so the page gets no style at all.
        if (percent <= PERCENT) {
            return ""
        }
        return "<style>:root{--ct-font-scale:${percent / PERCENT.toFloat()}}html{font-size:$percent%}</style>"
    }

    /**
     * Adds [fontScaleStyle] to a page that has no plain `<head>` tag, such as `<HEAD>`, `<head lang="en">` or a page
     * with no head at all. It goes after the head tag, else after the html tag, else after the DOCTYPE, else at the
     * very start. It never goes before a DOCTYPE, because that would put the page in quirks mode. Tags that are only
     * written inside a comment are not real tags, so they are skipped. Only the part of the page before the first
     * `<script` or `<body` (and at most the first 64 KB) is searched, so a script such as `if (i<html && j>2)` is never
     * cut, and a broken page cannot make the search slow.
     */
    fun addTo(html: String, fontScaleStyle: String): String {
        if (fontScaleStyle.isEmpty()) {
            return html
        }
        val searchable = startOfPage(html)
        val at =
            endOfOpeningTag(searchable, "head")
                ?: endOfOpeningTag(searchable, "html")
                ?: DOCTYPE.find(searchable)?.range?.last?.plus(1)
                ?: 0
        return html.substring(0, at) + fontScaleStyle + html.substring(at)
    }

    /**
     * The part of the page in which the head and html tags are looked for. Comments are blanked out with spaces of the
     * same length, so the positions still match the real page.
     */
    private fun startOfPage(html: String): String {
        val text = blankComments(html.take(SCAN_LIMIT))
        return text.substring(0, minOf(startOfTag(text, "script"), startOfTag(text, "body")))
    }

    /** The position of the first opening tag called [name] (like `<script>` or `<body class="x">`), or the end. */
    private fun startOfTag(text: String, name: String): Int {
        var start = text.indexOf("<$name", ignoreCase = true)
        while (start >= 0) {
            if (endsTagName(text.getOrNull(start + name.length + 1))) {
                return start
            }
            start = text.indexOf("<$name", start + 1, ignoreCase = true)
        }
        return text.length
    }

    /** [next] is the character after a tag name. A name that goes on, like "<bodyguard", is not that tag. */
    private fun endsTagName(next: Char?): Boolean = next == null || next == '>' || next == '/' || next.isWhitespace()

    /** Replaces each comment with spaces. A comment that never ends goes to the end of the page, as in a browser. */
    private fun blankComments(text: String): String {
        var open = text.indexOf(COMMENT_START)
        if (open < 0) {
            return text
        }
        val chars = text.toCharArray()
        while (open >= 0) {
            val close = text.indexOf(COMMENT_END, open + COMMENT_START.length - COMMENT_OVERLAP)
            val end =
                if (close < 0) {
                    text.length
                } else {
                    close + COMMENT_END.length
                }
            chars.fill(' ', open, end)
            open =
                if (close < 0) {
                    -1
                } else {
                    text.indexOf(COMMENT_START, end)
                }
        }
        return String(chars)
    }

    /**
     * The position right after the first opening tag called [name] (like `<head>` or `<HTML lang="en">`), or null when
     * there is none. A ">" inside quotes (for example `data-note=">"`) does not end the tag. This is a loop and not a
     * regex, so a very long tag cannot overflow the stack.
     */
    private fun endOfOpeningTag(html: String, name: String): Int? {
        var start = html.indexOf("<$name", ignoreCase = true)
        while (start >= 0) {
            endOfTagAt(html, start + name.length + 1)?.let {
                return it
            }
            start = html.indexOf("<$name", start + 1, ignoreCase = true)
        }
        return null
    }

    /**
     * [afterName] is the position right after "<head" or "<html". A name that goes on, like "<header>", is no match.
     */
    private fun endOfTagAt(html: String, afterName: Int): Int? {
        val next = html.getOrNull(afterName)
        return when {
            next == '>' -> afterName + 1
            next != null && next.isWhitespace() -> endOfAttributes(html, afterName)
            else -> null
        }
    }

    /**
     * The position right after the ">" that ends a tag whose attributes start at [from], or null when it never ends.
     */
    private fun endOfAttributes(html: String, from: Int): Int? {
        var quote: Char? = null
        for (i in from until html.length) {
            val c = html[i]
            quote = quoteAfter(quote, c)
            if (quote == null && c == '>') {
                return i + 1
            }
        }
        return null
    }

    /** The quote that is open after reading [c], given the quote [open] before it (null when none is open). */
    private fun quoteAfter(open: Char?, c: Char): Char? =
        when {
            open == null && (c == '"' || c == '\'') -> c
            open == c -> null
            else -> open
        }
}
