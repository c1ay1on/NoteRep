package com.NoteRep.logic

import com.NoteRep.model.Box
import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke
import kotlin.math.hypot

/** Bounding box of all points, or null when there are none. */
fun boundsOf(strokes: List<Stroke>): Box? {
    var left = Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    var bottom = -Float.MAX_VALUE
    var any = false
    for (stroke in strokes) {
        for (p in stroke.points) {
            any = true
            left = minOf(left, p.x)
            top = minOf(top, p.y)
            right = maxOf(right, p.x)
            bottom = maxOf(bottom, p.y)
        }
    }
    return if (any) Box(left, top, right, bottom) else null
}

/** True when [next] is far enough from [last] to be worth keeping. */
fun farEnough(last: InkPoint, next: InkPoint, minDistance: Float = PadMetrics.MIN_POINT_DISTANCE): Boolean =
    hypot(next.x - last.x, next.y - last.y) >= minDistance

/** Index of the stroke closest to (x, y) within [radius], or null. Used by the eraser. */
fun hitStroke(strokes: List<Stroke>, x: Float, y: Float, radius: Float = PadMetrics.ERASER_RADIUS): Int? {
    var best: Int? = null
    var bestDistance = radius
    strokes.forEachIndexed { index, stroke ->
        val points = stroke.points
        for (i in points.indices) {
            val a = points[i]
            val b = points.getOrElse(i + 1) { a }
            val d = distanceToSegment(x, y, a.x, a.y, b.x, b.y)
            if (d <= bestDistance) {
                bestDistance = d
                best = index
            }
        }
    }
    return best
}

private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val lengthSquared = dx * dx + dy * dy
    val t = if (lengthSquared == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0f, 1f)
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
}
