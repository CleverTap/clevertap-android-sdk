package com.clevertap.android.sdk.inapp

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.TypedValue
import androidx.annotation.RestrictTo
import com.clevertap.android.sdk.inapp.fragment.InAppTextScaling
import kotlin.math.roundToInt

/**
 * Hands the phone's font size to HTML and advanced-builder (AIB) in-apps as CSS. The app has to turn this on with the
 * `CLEVERTAP_INAPP_HTML_FONT_SCALE_ENABLED` manifest flag (see [CTInAppWebView.fontScalingEnabled]). Without it nothing
 * here runs, because the font scale also changes every `rem` length (padding, widths, heights) and could change a page
 * that was built with `rem`.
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

    private val COMMENT = Regex("<!--[\\s\\S]*?-->")
    // Comments are blanked out before this runs, so only spaces and a byte order mark can come before the DOCTYPE.
    private val DOCTYPE = Regex("^[\\s\uFEFF]*<!doctype[^>]*>", RegexOption.IGNORE_CASE)

    private const val BASE_FONT_SP = 16f

    /**
     * The style tag for the phone's current font size, or an empty string when the font scale is 100% or less. See
     * [rootScale] for how the size is worked out.
     */
    fun styleFor(context: Context): String {
        val fontScale = context.resources.configuration.fontScale
        if (!InAppTextScaling.shouldScale(fontScale)) {
            return ""
        }
        return styleFor(rootScale(context, fontScale))
    }

    /**
     * How much the page's root size (16 CSS px) should grow. The font scale is capped at 200% first.
     *
     * From Android 14 the system grows big text less than small text. Here the system itself is asked how big 16sp
     * gets, so the page body text matches the native in-apps. Before Android 14 text grows by the font scale, so the
     * capped font scale is used.
     */
    fun rootScale(context: Context, fontScale: Float, sdkInt: Int = Build.VERSION.SDK_INT): Float {
        val capped = InAppTextScaling.cappedFontScale(fontScale)
        if (sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return capped
        }
        val config = Configuration(context.resources.configuration).apply { this.fontScale = capped }
        val metrics = context.createConfigurationContext(config).resources.displayMetrics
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
     * written inside a comment are not real tags, so they are skipped.
     */
    fun addTo(html: String, fontScaleStyle: String): String {
        if (fontScaleStyle.isEmpty()) {
            return html
        }
        // Comments are blanked out with spaces of the same length, so the positions still match the real page.
        val searchable = COMMENT.replace(html) { " ".repeat(it.value.length) }
        val at =
            endOfOpeningTag(searchable, "head")
                ?: endOfOpeningTag(searchable, "html")
                ?: DOCTYPE.find(searchable)?.range?.last?.plus(1)
                ?: 0
        return html.substring(0, at) + fontScaleStyle + html.substring(at)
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
