package com.NoteRep.logic

import com.NoteRep.model.Stroke
import org.junit.Assert.assertEquals
import org.junit.Test

class WordSplitterTest {
    private fun words(strokes: List<Stroke>) = WordSplitter.split(strokes, strokes.indices.toList()).map { it.strokeIndices }

    @Test
    fun `splits at wide gaps only`() {
        val strokes = listOf(
            stroke(0f, 40f, 25f, 80f),
            stroke(32f, 40f, 55f, 80f), // 7dp gap: same word
            stroke(95f, 40f, 120f, 80f), // 40dp gap: new word
        )
        assertEquals(listOf(listOf(0, 1), listOf(2)), words(strokes))
    }

    @Test
    fun `sorts by x and keeps a late i dot with its word`() {
        val strokes = listOf(
            stroke(100f, 45f, 104f, 80f), // second word: stem of i
            stroke(0f, 40f, 30f, 80f), // first word
            stroke(101f, 30f, 103f, 32f), // the dot, drawn last
        )
        assertEquals(listOf(listOf(1), listOf(0, 2)), words(strokes))
    }

    @Test
    fun `stroke inside another never splits the word`() {
        val strokes = listOf(stroke(0f, 40f, 100f, 80f), stroke(10f, 50f, 20f, 60f), stroke(70f, 50f, 90f, 60f))
        assertEquals(1, words(strokes).size)
    }

    @Test
    fun `bigger writing needs a bigger gap`() {
        val small = listOf(stroke(0f, 60f, 20f, 80f), stroke(45f, 60f, 65f, 80f))
        val big = listOf(stroke(0f, 10f, 40f, 90f), stroke(65f, 10f, 105f, 90f))
        assertEquals(2, words(small).size)
        assertEquals(1, words(big).size)
    }

    @Test
    fun `word box covers all its strokes`() {
        val strokes = listOf(stroke(0f, 40f, 25f, 80f), stroke(20f, 20f, 50f, 100f))
        val box = WordSplitter.split(strokes, listOf(0, 1)).single().box
        assertEquals(listOf(0f, 20f, 50f, 100f), listOf(box.left, box.top, box.right, box.bottom))
    }
}
