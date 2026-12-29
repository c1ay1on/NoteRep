package com.NoteRep.logic

import com.NoteRep.model.Glyph
import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke

/** The four guide lines of the calibration box, in the same units as the captured strokes. */
data class GuideLines(val ascender: Float, val xHeight: Float, val baseline: Float, val descender: Float) {
    companion object {
        /** Guides inside a box of [height], keeping the glyph-unit proportions -1.6 / -1.0 / 0 / +0.6. */
        fun forBox(height: Float, padding: Float = 0.08f): GuideLines {
            val top = height * padding
            val unit = height * (1f - 2f * padding) / 2.2f
            val baseline = top + 1.6f * unit
            return GuideLines(top, baseline - unit, baseline, baseline + 0.6f * unit)
        }
    }
}

object GlyphNormaliser {
    /**
     * Converts captured strokes to glyph units: baseline = 0, x-height line = -1,
     * left edge of the ink = 0. Times become relative to the first point.
     * Returns null when there is no ink.
     */
    fun normalise(char: Char, strokes: List<Stroke>, guides: GuideLines): Glyph? {
        val inked = strokes.filter { it.points.isNotEmpty() }
        val box = boundsOf(inked) ?: return null
        val unit = guides.baseline - guides.xHeight
        require(unit > 0f) { "x-height line must be above the baseline" }
        val start = inked.minOf { it.points.first().t }
        val normalised = inked.map { stroke ->
            Stroke(stroke.points.map { InkPoint((it.x - box.left) / unit, (it.y - guides.baseline) / unit, it.t - start) })
        }
        return Glyph(char, normalised, (box.right - box.left) / unit)
    }
}
