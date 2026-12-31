package com.NoteRep.logic

import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlyphNormaliserTest {
    private val guides = GuideLines(ascender = 40f, xHeight = 100f, baseline = 200f, descender = 260f)

    @Test
    fun `baseline maps to zero and x height to minus one`() {
        val glyph = GlyphNormaliser.normalise('a', listOf(stroke(50f, 100f, 130f, 200f, t = 500L)), guides)!!
        val (first, last) = glyph.strokes.single().points
        assertEquals(InkPoint(0f, -1f, 0L), first)
        assertEquals(InkPoint(0.8f, 0f, 10L), last)
        assertEquals(0.8f, glyph.advance, 0.0001f)
    }

    @Test
    fun `descenders are positive`() {
        val glyph = GlyphNormaliser.normalise('p', listOf(stroke(0f, 100f, 10f, 260f)), guides)!!
        assertEquals(0.6f, glyph.strokes[0].points[1].y, 0.0001f)
    }

    @Test
    fun `left edge is taken across all strokes`() {
        val glyph = GlyphNormaliser.normalise('t', listOf(stroke(60f, 50f, 60f, 200f), stroke(40f, 100f, 90f, 100f)), guides)!!
        assertEquals(0.2f, glyph.strokes[0].points[0].x, 0.0001f)
        assertEquals(0f, glyph.strokes[1].points[0].x, 0.0001f)
        assertEquals(0.5f, glyph.advance, 0.0001f)
    }

    @Test
    fun `a single dot has zero width`() {
        val dot = Stroke(listOf(InkPoint(70f, 200f, 3L)))
        assertEquals(0f, GlyphNormaliser.normalise('.', listOf(dot), guides)!!.advance, 0f)
    }

    @Test
    fun `no ink gives null`() {
        assertNull(GlyphNormaliser.normalise('a', emptyList(), guides))
    }

    @Test
    fun `box guides keep glyph unit proportions`() {
        val g = GuideLines.forBox(400f)
        val unit = g.baseline - g.xHeight
        assertEquals(1.6f, (g.baseline - g.ascender) / unit, 0.001f)
        assertEquals(0.6f, (g.descender - g.baseline) / unit, 0.001f)
    }
}
