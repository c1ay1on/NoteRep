package com.NoteRep.logic

import com.NoteRep.fake.FakeLayouter
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.PageSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakesTest {
    @Test
    fun `layouter wraps whole words inside the margins across pages`() {
        val spec = PageSpec()
        val pages = FakeLayouter().layout("elephant ".repeat(200), GlyphSet("c", emptyMap()), spec, 1L)
        assertTrue(pages.size > 1)
        assertEquals(1600, pages.sumOf { it.glyphs.size })
        val xs = pages.flatMap { p -> p.glyphs.flatMap { g -> g.strokes.flatMap { s -> s.points.map { it.first } } } }
        assertTrue(xs.all { it >= spec.marginPt - 0.01f && it <= spec.widthPt - spec.marginPt + 0.01f })
        // Every page holds complete words only.
        assertTrue(pages.all { it.glyphs.size % 8 == 0 })
    }

    @Test
    fun `calibration covers the required characters`() {
        assertEquals(26 * 3 + 10 + 5, CalibrationPlan.steps.size)
    }
}
