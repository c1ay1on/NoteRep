package com.NoteRep.layout

/** The one pen width used for all handwriting, in points. Strokes use round caps and joins. */
const val PEN_WIDTH_PT: Float = 1.6f

sealed class PathOp {
    data class MoveTo(val x: Float, val y: Float) : PathOp()
    data class LineTo(val x: Float, val y: Float) : PathOp()
    data class QuadTo(val cx: Float, val cy: Float, val x: Float, val y: Float) : PathOp()
}

/**
 * Turns a polyline into a smooth path: quadratic curves that use each inner point as
 * the control point and run between segment midpoints. A result with a single
 * [PathOp.MoveTo] is a dot.
 */
fun smoothPath(points: List<Pair<Float, Float>>): List<PathOp> {
    if (points.isEmpty()) return emptyList()
    val (x0, y0) = points.first()
    val ops = mutableListOf<PathOp>(PathOp.MoveTo(x0, y0))
    if (points.size == 1) return ops
    if (points.size > 2) {
        val (x1, y1) = points[1]
        ops += PathOp.LineTo((x0 + x1) / 2, (y0 + y1) / 2)
        for (i in 1 until points.size - 1) {
            val (cx, cy) = points[i]
            val (nx, ny) = points[i + 1]
            ops += PathOp.QuadTo(cx, cy, (cx + nx) / 2, (cy + ny) / 2)
        }
    }
    val (lx, ly) = points.last()
    ops += PathOp.LineTo(lx, ly)
    return ops
}
