package com.NoteRep.logic

import com.NoteRep.model.Stroke
import kotlin.math.floor

data class LineStrokes(val lineIndex: Int, val strokeIndices: List<Int>)

object LineGrouper {
    /**
     * A stroke belongs to the ruled line its vertical centre falls in.
     * Returns non-empty lines, top first. Indices keep their drawing order.
     */
    fun group(strokes: List<Stroke>, pitch: Float = PadMetrics.PITCH): List<LineStrokes> {
        require(pitch > 0f)
        val lines = sortedMapOf<Int, MutableList<Int>>()
        strokes.forEachIndexed { index, stroke ->
            val box = boundsOf(listOf(stroke)) ?: return@forEachIndexed
            val line = floor((box.top + box.bottom) / 2f / pitch).toInt().coerceAtLeast(0)
            lines.getOrPut(line) { mutableListOf() }.add(index)
        }
        return lines.map { (line, indices) -> LineStrokes(line, indices) }
    }
}
