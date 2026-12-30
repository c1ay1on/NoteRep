package com.NoteRep.logic

import com.NoteRep.engine.RuleIntentEngine
import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.model.EngineInput
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.PageSpec
import com.NoteRep.model.RecognizedLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the app's view of the real :engine and :layout modules it is wired to. */
class ModulesTest {
    @Test
    fun `layouter wraps whole words inside the margins across pages`() {
        val spec = PageSpec()
        val pages = HandwritingLayouter().layout("elephant ".repeat(200), GlyphSet("c", emptyMap()), spec, 1L)
        assertTrue(pages.size > 1)
        assertEquals(1600, pages.sumOf { it.glyphs.size })
        val xs = pages.flatMap { p -> p.glyphs.flatMap { g -> g.strokes.flatMap { s -> s.points.map { it.first } } } }
        assertTrue(xs.all { it >= spec.marginPt - 0.01f && it <= spec.widthPt - spec.marginPt + 0.01f })
        // Every page holds complete words only.
        assertTrue(pages.all { it.glyphs.size % 8 == 0 })
    }

    @Test
    fun `rule engine joins a word split across two ruled lines`() = runBlocking {
        val input = EngineInput(listOf(RecognizedLine(0, listOf("my big brothe"), emptyList()), RecognizedLine(1, listOf("r"), emptyList())))
        assertEquals("my big brother", RuleIntentEngine().infer(input).correctedText)
    }

    @Test
    fun `calibration covers the required characters`() {
        assertEquals(26 * 3 + 10 + 5, CalibrationPlan.steps.size)
    }
}
