package com.NoteRep.fake

import com.NoteRep.model.Glyph
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.InkPoint
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageLayouter
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PlacedGlyph
import com.NoteRep.model.PlacedStroke
import com.NoteRep.model.Stroke
import kotlin.math.abs
import kotlin.random.Random

/** Stand-in for :layout. Places the child's glyphs left to right with simple whole-word wrapping. */
class FakeLayouter : PageLayouter {
    override fun layout(text: String, glyphs: GlyphSet, spec: PageSpec, seed: Long): List<LaidOutPage> {
        val random = Random(seed)
        val unit = spec.xHeightPt
        val letterGap = unit * 0.18f
        val wordGap = unit * 0.9f
        val lineWidth = spec.widthPt - 2 * spec.marginPt

        val baselines = buildList {
            var y = spec.marginPt + spec.headerPt + spec.linePitchPt * 0.75f
            while (y <= spec.heightPt - spec.marginPt) {
                add(y)
                y += spec.linePitchPt
            }
        }
        require(baselines.isNotEmpty()) { "Page too small for a single line" }

        val pages = mutableListOf<LaidOutPage>()
        var placed = mutableListOf<PlacedGlyph>()
        var line = 0
        var x = 0f

        fun newLine() {
            x = 0f
            line++
            if (line == baselines.size) {
                pages.add(LaidOutPage(pages.size, baselines, placed))
                placed = mutableListOf()
                line = 0
            }
        }

        text.split('\n').forEachIndexed { paragraph, content ->
            if (paragraph > 0 && x > 0f) newLine()
            for (word in content.split(' ').filter { it.isNotEmpty() }) {
                val chosen = word.map { pick(it, glyphs, random) }
                val natural = chosen.sumOf { (it.first.advance * unit).toDouble() }.toFloat() + letterGap * (chosen.size - 1)
                // A word is never split, so one wider than the page is shrunk to fit.
                val scale = if (natural > lineWidth) lineWidth / natural else 1f
                if (x > 0f && x + wordGap + natural * scale > lineWidth) newLine()
                if (x > 0f) x += wordGap
                chosen.forEachIndexed { i, (glyph, synthetic) ->
                    if (i > 0) x += letterGap * scale
                    val originX = spec.marginPt + x
                    val originY = baselines[line]
                    val strokes = glyph.strokes.map { s ->
                        PlacedStroke(s.points.map { (originX + it.x * unit * scale) to (originY + it.y * unit * scale) })
                    }
                    placed.add(PlacedGlyph(glyph.char, strokes, synthetic))
                    x += glyph.advance * unit * scale
                }
            }
        }
        if (placed.isNotEmpty() || pages.isEmpty()) pages.add(LaidOutPage(pages.size, baselines, placed))
        return pages
    }

    /** The child's own glyph (either case), else a synthetic box. */
    private fun pick(char: Char, set: GlyphSet, random: Random): Pair<Glyph, Boolean> {
        val exact = set.glyphs[char].orEmpty()
        if (exact.isNotEmpty()) return exact[abs(random.nextInt() % exact.size)] to false
        val otherCase = if (char.isUpperCase()) char.lowercaseChar() else char.uppercaseChar()
        val fallback = set.glyphs[otherCase]?.firstOrNull()
        if (fallback != null) return fallback.copy(char = char) to true
        return placeholder(char) to true
    }

    private fun placeholder(char: Char): Glyph {
        val width = if (char.isLetterOrDigit()) 0.8f else 0.3f
        val height = if (char.isLetterOrDigit()) 1f else 0.3f
        val corners = listOf(0f to 0f, width to 0f, width to -height, 0f to -height, 0f to 0f)
        return Glyph(char, listOf(Stroke(corners.map { InkPoint(it.first, it.second, 0L) })), width)
    }
}
