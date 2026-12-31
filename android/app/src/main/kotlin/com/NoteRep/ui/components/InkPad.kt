package com.NoteRep.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.NoteRep.logic.farEnough
import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke
import com.NoteRep.ui.theme.Ink

/** A second finger this soon after the first means "scroll", not a resting palm. */
private const val SCROLL_DECISION_MS = 300L

/**
 * A drawing surface. Points are reported in dp so writing is the same size on every screen.
 *
 * @param scrollY how far the page is scrolled, in dp.
 * @param onScroll called with a dp delta on two-finger drags. Null means the pad does not scroll.
 * @param onTap when set, a touch is reported here instead of drawing (used by the eraser).
 * @param background draws guide lines; receives the scroll offset in pixels.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InkPad(
    strokes: List<Stroke>,
    onStroke: (Stroke) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    scrollY: Float = 0f,
    onScroll: ((Float) -> Unit)? = null,
    onTap: ((x: Float, y: Float) -> Unit)? = null,
    onSize: (widthDp: Float, heightDp: Float) -> Unit = { _, _ -> },
    background: DrawScope.(scrollPx: Float) -> Unit,
) {
    val density = LocalDensity.current.density
    val live = remember { mutableStateListOf<InkPoint>() }
    val currentScroll by rememberUpdatedState(scrollY)
    val currentOnStroke by rememberUpdatedState(onStroke)
    val currentOnScroll by rememberUpdatedState(onScroll)
    val currentOnTap by rememberUpdatedState(onTap)

    Canvas(
        modifier
            .clipToBounds()
            .semantics { contentDescription = description }
            .onSizeChanged { size: IntSize -> onSize(size.width / density, size.height / density) }
            .pointerInput(density) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    fun toInk(position: Offset, time: Long) =
                        InkPoint(position.x / density, position.y / density + currentScroll, time)

                    val tap = currentOnTap
                    live.clear()
                    if (tap == null) live.add(toInk(down.position, down.uptimeMillis))
                    var scrolling = false

                    fun add(change: PointerInputChange) {
                        val points = change.historical.map { toInk(it.position, it.uptimeMillis) } +
                            toInk(change.position, change.uptimeMillis)
                        for (p in points) if (live.isEmpty() || farEnough(live.last(), p)) live.add(p)
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val first = event.changes.firstOrNull { it.id == down.id }
                        if (!scrolling && currentOnScroll != null && pressed >= 2 &&
                            event.changes.maxOf { it.uptimeMillis } - down.uptimeMillis < SCROLL_DECISION_MS
                        ) {
                            scrolling = true
                            live.clear()
                        }
                        if (scrolling) {
                            currentOnScroll?.invoke(-event.calculatePan().y / density)
                        } else if (tap == null && first != null && first.pressed) {
                            add(first)
                        }
                        event.changes.forEach { it.consume() }
                        val finished = if (scrolling) pressed == 0 else first == null || !first.pressed
                        if (finished) break
                    }

                    if (!scrolling) {
                        if (tap != null) {
                            val p = toInk(down.position, down.uptimeMillis)
                            tap(p.x, p.y)
                        } else if (live.isNotEmpty()) {
                            currentOnStroke(Stroke(live.toList()))
                        }
                    }
                    live.clear()
                }
            },
    ) {
        val scrollPx = scrollY * density
        background(scrollPx)
        strokes.forEach { drawInk(it.points, density, scrollPx) }
        drawInk(live, density, scrollPx)
    }
}

/** Thick rounded ink, smoothed with quadratic curves through the midpoints. */
private fun DrawScope.drawInk(points: List<InkPoint>, density: Float, scrollPx: Float) {
    if (points.isEmpty()) return
    val width = 7.dp.toPx()
    fun x(p: InkPoint) = p.x * density
    fun y(p: InkPoint) = p.y * density - scrollPx
    if (points.size == 1) {
        drawCircle(Ink, width / 2, Offset(x(points[0]), y(points[0])))
        return
    }
    val path = Path()
    path.moveTo(x(points[0]), y(points[0]))
    for (i in 1 until points.size - 1) {
        val p = points[i]
        val next = points[i + 1]
        path.quadraticTo(x(p), y(p), (x(p) + x(next)) / 2, (y(p) + y(next)) / 2)
    }
    path.lineTo(x(points.last()), y(points.last()))
    drawPath(path, Ink, style = DrawStroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
