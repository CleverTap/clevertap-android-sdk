package com.clevertap.android.sdk.utils

import androidx.annotation.RestrictTo
import androidx.core.graphics.toColorInt
import com.clevertap.android.sdk.Constants

/**
 * Safely validates a color string and returns a valid color string.
 *
 * - If [this] is a valid color (e.g. "#RRGGBB" or "#AARRGGBB"), it's returned as-is.
 * - If [this] is null, blank, or invalid, [fallback] is validated and returned if valid.
 * - If both are invalid or null, "#FFFFFF" is returned as the ultimate safe fallback.
 *
 * @param fallback The fallback color string if this is invalid.
 * @return A valid color string (guaranteed non-null).
 * @receiver The color string to validate.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun String?.toValidColorOrFallback(fallback: String): String {

    // Validate fallback using toColorInt()
    val safeFallback =
        fallback
            .takeIf { it.startsWith("#") } // minimal structure check
            .let { candidate ->
                try {
                    candidate?.toColorInt() // authoritative validation
                    candidate
                } catch (_: Exception) {
                    null
                }
            } ?: Constants.FALLBACK_COLOR

    // Validate main input
    val value = this ?: return safeFallback
    if (!value.startsWith("#")) {
        return safeFallback
    }

    return try {
        value.toColorInt()
        value
    } catch (e: Exception) {
        safeFallback
    }
}
