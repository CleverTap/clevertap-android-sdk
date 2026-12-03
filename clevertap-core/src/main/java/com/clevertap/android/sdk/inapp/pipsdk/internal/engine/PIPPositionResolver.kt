package com.clevertap.android.sdk.inapp.pipsdk.internal.engine

import android.graphics.PointF
import androidx.annotation.RestrictTo
import androidx.core.graphics.Insets
import com.clevertap.android.sdk.inapp.pipsdk.PIPPosition

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object PIPPositionResolver {

    /** Returns pixel (x, y) top-left coordinates for the PIP view at each position. */
    fun resolveAnchors(
        containerWidth: Int,
        containerHeight: Int,
        pipWidth: Int,
        pipHeight: Int,
        horizontalMarginPx: Int,
        verticalMarginPx: Int,
        safeInsets: Insets = Insets.NONE,
        bottomOffsetPx: Int = 0,
    ): Map<PIPPosition, PointF> = buildMap {
        val left = (horizontalMarginPx + safeInsets.left).toFloat()
        val top = (verticalMarginPx + safeInsets.top).toFloat()
        // Why coerceAtLeast?
        // 'right' and 'bottom' represent the farthest edge where the PIP's top-left corner
        // can be placed. When the PIP is very tall (e.g., 9:16 in landscape), subtracting
        // pipHeight + margins + bottomOffset + insets from containerHeight can make 'bottom'
        // smaller than 'top'. This inverts the 9-point grid: TOP_CENTER would get a larger
        // y-value than BOTTOM_CENTER, causing positions to flip after rotation.
        //
        // coerceAtLeast(top/left) collapses the grid axis instead of inverting it — all
        // vertical (or horizontal) positions share the same coordinate, so the PIP stays
        // at the correct edge rather than jumping to the opposite one.
        val right = (containerWidth - pipWidth - horizontalMarginPx - safeInsets.right).toFloat().coerceAtLeast(left)
        val bottom =
            (containerHeight - pipHeight - verticalMarginPx - bottomOffsetPx - safeInsets.bottom)
                .toFloat()
                .coerceAtLeast(top)
        val midX = (left + right) / 2f
        val midY = (top + bottom) / 2f

        put(PIPPosition.TOP_LEFT, PointF(left, top))
        put(PIPPosition.TOP_CENTER, PointF(midX, top))
        put(PIPPosition.TOP_RIGHT, PointF(right, top))
        put(PIPPosition.LEFT_CENTER, PointF(left, midY))
        put(PIPPosition.CENTER, PointF(midX, midY))
        put(PIPPosition.RIGHT_CENTER, PointF(right, midY))
        put(PIPPosition.BOTTOM_LEFT, PointF(left, bottom))
        put(PIPPosition.BOTTOM_CENTER, PointF(midX, bottom))
        put(PIPPosition.BOTTOM_RIGHT, PointF(right, bottom))
    }

    /** Finds the position whose anchor centre is closest to (pipCenterX, pipCenterY). */
    fun nearestPosition(
        pipCenterX: Float,
        pipCenterY: Float,
        anchors: Map<PIPPosition, PointF>,
        pipWidth: Int,
        pipHeight: Int,
    ): PIPPosition {
        return anchors
            .minByOrNull { (_, anchor) ->
                val dx = pipCenterX - (anchor.x + pipWidth / 2f)
                val dy = pipCenterY - (anchor.y + pipHeight / 2f)
                dx * dx + dy * dy // squared distance — no sqrt needed
            }
            ?.key ?: PIPPosition.BOTTOM_RIGHT
    }
}
