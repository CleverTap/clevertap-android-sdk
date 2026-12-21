package com.clevertap.android.sdk.inapp

import com.clevertap.android.sdk.inapp.fragment.InAppTextScaling
import kotlin.math.roundToInt

/**
 * Hands the phone's font size to HTML and advanced-builder (AIB) in-apps as CSS.
 *
 * When the phone's font scale is above 100%, the page gets `:root{--ct-font-scale:1.5}html{font-size:150%}`, capped at
 * 200%. Text sized in `rem`/`em`, or with `var(--ct-font-scale)`, then follows the phone's font size. Text sized in
 * `px` does not change. At 100% or less nothing is added, so these in-apps look exactly as before. A scale that rounds
 * to 100% (for example 1.004) also adds nothing. The WebView `textZoom` stays at 100.
 *
 * The style goes right after a plain `<head>` tag. [addTo] places it in pages that do not have one.
 */
internal object InAppWebFontScale {

    private const val PERCENT = 100

    private val HEAD_TAG = Regex("<head(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    private val HTML_TAG = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    private val DOCTYPE = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE)

    /** The style tag to add to the page, or an empty string when the font scale is 100% or less. */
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
     * very start. It never goes before a DOCTYPE, because that would put the page in quirks mode.
     */
    fun addTo(html: String, fontScaleStyle: String): String {
        if (fontScaleStyle.isEmpty()) {
            return html
        }
        val tag = HEAD_TAG.find(html) ?: HTML_TAG.find(html) ?: DOCTYPE.find(html)
        val at = tag?.range?.last?.plus(1) ?: 0
        return html.substring(0, at) + fontScaleStyle + html.substring(at)
    }
}
