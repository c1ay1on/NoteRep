package com.NoteRep.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class LineGrouperTest {
    @Test
    fun `groups by vertical centre and orders lines top first`() {
        val strokes = listOf(
            stroke(0f, 150f, 20f, 190f), // line 1
            stroke(0f, 40f, 20f, 80f), // line 0
            stroke(40f, 160f, 60f, 180f), // line 1
        )
        val lines = LineGrouper.group(strokes)
        assertEquals(listOf(0, 1), lines.map { it.lineIndex })
        assertEquals(listOf(1), lines[0].strokeIndices)
        assertEquals(listOf(0, 2), lines[1].strokeIndices)
    }

    @Test
    fun `descender crossing the boundary stays with its own line`() {
        val lines = LineGrouper.group(listOf(stroke(0f, 45f, 20f, 125f)))
        assertEquals(0, lines.single().lineIndex)
    }

    @Test
    fun `empty lines are skipped and ink above the page is line zero`() {
        val lines = LineGrouper.group(listOf(stroke(0f, -30f, 5f, -10f), stroke(0f, 350f, 5f, 370f)))
        assertEquals(listOf(0, 3), lines.map { it.lineIndex })
    }

    @Test
    fun `no strokes gives no lines`() {
        assertEquals(0, LineGrouper.group(emptyList()).size)
    }
}
