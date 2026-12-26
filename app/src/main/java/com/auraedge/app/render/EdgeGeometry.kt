package com.auraedge.app.render

import com.auraedge.app.model.OriginEdge
import kotlin.math.PI
import kotlin.math.max

/**
 * Pure geometry math for arc-length normalized perimeter coordinates around
 * a rounded rectangle with independent corner radii (TL, TR, BR, BL).
 */
object EdgeGeometry {

    private const val HALF_PI = (PI / 2.0).toFloat()

    /**
     * Computes total perimeter in pixels (or dp, matching the units of width, height, and radii).
     * radii order: [topLeft, topRight, bottomRight, bottomLeft].
     */
    fun totalPerimeter(width: Float, height: Float, radii: FloatArray): Float {
        val tl = radii[0].coerceAtLeast(0f)
        val tr = radii[1].coerceAtLeast(0f)
        val br = radii[2].coerceAtLeast(0f)
        val bl = radii[3].coerceAtLeast(0f)

        val lTop = max(0f, width - tl - tr)
        val lRight = max(0f, height - tr - br)
        val lBottom = max(0f, width - br - bl)
        val lLeft = max(0f, height - bl - tl)

        val arcs = (tl + tr + br + bl) * HALF_PI
        return max(1f, lTop + lRight + lBottom + lLeft + arcs)
    }

    /**
     * Maps an edge + normalized position [0..1] along that edge to the clockwise
     * arc-length coordinate u in [0, 1), where u = 0 starts right after the top-left corner.
     */
    fun originCoordinate(
        edge: OriginEdge,
        edgePos: Float,
        width: Float,
        height: Float,
        radii: FloatArray
    ): Float {
        val t = edgePos.coerceIn(0f, 1f)
        val tl = radii[0].coerceAtLeast(0f)
        val tr = radii[1].coerceAtLeast(0f)
        val br = radii[2].coerceAtLeast(0f)
        val bl = radii[3].coerceAtLeast(0f)

        val lTop = max(0f, width - tl - tr)
        val lRight = max(0f, height - tr - br)
        val lBottom = max(0f, width - br - bl)
        val lLeft = max(0f, height - bl - tl)

        val arcTR = tr * HALF_PI
        val arcBR = br * HALF_PI
        val arcBL = bl * HALF_PI
        val arcTL = tl * HALF_PI
        val total = max(1f, lTop + arcTR + lRight + arcBR + lBottom + arcBL + lLeft + arcTL)

        val s = when (edge) {
            OriginEdge.TOP -> t * lTop
            OriginEdge.RIGHT, OriginEdge.AUTO -> lTop + arcTR + t * lRight
            OriginEdge.BOTTOM -> lTop + arcTR + lRight + arcBR + (1f - t) * lBottom
            OriginEdge.LEFT -> lTop + arcTR + lRight + arcBR + lBottom + arcBL + (1f - t) * lLeft
        }
        val wrapped = (s / total) % 1f
        return if (wrapped < 0f) wrapped + 1f else wrapped
    }

    /**
     * Normalized coordinates [-1..1] of the origin point on the screen perimeter,
     * plus inward sweep unit vector and axis indicator (0 = vertical edge, 1 = horizontal edge).
     */
    data class FilmOriginGeometry(
        val originX: Float,
        val originY: Float,
        val sweepDirX: Float,
        val sweepDirY: Float,
        val axis: Float,
        val originPos: Float,
        val colorSpan: Float,
        val maxRadiusDp: Float
    )

    fun computeFilmGeometry(
        edge: OriginEdge,
        edgePos: Float,
        widthDp: Float,
        heightDp: Float
    ): FilmOriginGeometry {
        val pos = edgePos.coerceIn(0.05f, 0.95f)
        val halfW = max(1f, widthDp * 0.5f)
        val halfH = max(1f, heightDp * 0.5f)

        val ox: Float
        val oy: Float
        val sx: Float
        val sy: Float
        val axis: Float
        val span: Float

        when (edge) {
            OriginEdge.TOP -> {
                ox = pos * 2f - 1f
                oy = -1f
                sx = 0f
                sy = 1f
                axis = 1f
                span = 0.24f
            }
            OriginEdge.BOTTOM -> {
                ox = pos * 2f - 1f
                oy = 1f
                sx = 0f
                sy = -1f
                axis = 1f
                span = -0.24f
            }
            OriginEdge.LEFT -> {
                ox = -1f
                oy = pos * 2f - 1f
                sx = 1f
                sy = 0f
                axis = 0f
                span = -0.34f
            }
            OriginEdge.RIGHT, OriginEdge.AUTO -> {
                ox = 1f
                oy = pos * 2f - 1f
                sx = -1f
                sy = 0f
                axis = 0f
                span = 0.34f
            }
        }

        // Distance in dp from origin to farthest screen corner
        val px = ox * halfW
        val py = oy * halfH
        val dx = max(kotlin.math.abs(-halfW - px), kotlin.math.abs(halfW - px))
        val dy = max(kotlin.math.abs(-halfH - py), kotlin.math.abs(halfH - py))
        val maxRadius = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()

        return FilmOriginGeometry(
            originX = ox,
            originY = oy,
            sweepDirX = sx,
            sweepDirY = sy,
            axis = axis,
            originPos = pos,
            colorSpan = span,
            maxRadiusDp = max(60f, maxRadius)
        )
    }
}
