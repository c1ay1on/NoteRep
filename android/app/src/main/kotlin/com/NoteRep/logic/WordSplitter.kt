package com.NoteRep.logic

import com.NoteRep.model.Box
import com.NoteRep.model.Stroke

data class WordStrokes(val strokeIndices: List<Int>, val box: Box)

object WordSplitter {
    private const val MIN_GAP_FRACTION = 0.18f
    private const val MAX_GAP_FRACTION = 0.30f
    private const val GAP_PER_LETTER_HEIGHT = 0.5f

    /**
     * Splits one line into words at wide horizontal gaps. Strokes that overlap
     * horizontally (i-dots, t-crosses) always stay together. The gap needed for a
     * new word grows with the size of the child's writing.
     */
    fun split(strokes: List<Stroke>, lineIndices: List<Int>, pitch: Float = PadMetrics.PITCH): List<WordStrokes> {
        val boxes = lineIndices.mapNotNull { i -> boundsOf(listOf(strokes[i]))?.let { i to it } }
            .sortedBy { it.second.left }
        if (boxes.isEmpty()) return emptyList()
        val threshold = gapThreshold(boxes.map { it.second }, pitch)

        val words = mutableListOf<WordStrokes>()
        var indices = mutableListOf(boxes[0].first)
        var box = boxes[0].second
        for ((index, next) in boxes.drop(1)) {
            if (next.left - box.right > threshold) {
                words.add(WordStrokes(indices.sorted(), box))
                indices = mutableListOf(index)
                box = next
            } else {
                indices.add(index)
                box = Box(box.left, minOf(box.top, next.top), maxOf(box.right, next.right), maxOf(box.bottom, next.bottom))
            }
        }
        words.add(WordStrokes(indices.sorted(), box))
        return words
    }

    fun gapThreshold(boxes: List<Box>, pitch: Float = PadMetrics.PITCH): Float {
        // Dots and dashes would drag the typical letter height down, so ignore them.
        val heights = boxes.map { it.bottom - it.top }.filter { it > pitch * 0.1f }.sorted()
        val typical = if (heights.isEmpty()) pitch * PadMetrics.X_HEIGHT_FRACTION else heights[heights.size / 2]
        return (typical * GAP_PER_LETTER_HEIGHT).coerceIn(pitch * MIN_GAP_FRACTION, pitch * MAX_GAP_FRACTION)
    }
}
