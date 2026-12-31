package com.NoteRep.logic

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.Token
import org.junit.Assert.assertEquals
import org.junit.Test

class TextAndConfirmTest {
    private fun token(text: String, original: String? = null, confidence: Float = 1f, vararg edits: EditType) =
        Token(text, original, emptyList(), confidence, edits.toList())

    @Test
    fun `punctuation joins the word before it and ranges match`() {
        val joined = TextJoiner.join(listOf(token("Hi"), token(","), token("Dad"), token("!")))
        assertEquals("Hi, Dad!", joined.text)
        assertEquals("Dad", joined.text.substring(joined.ranges[2]))
        assertEquals(2, TextJoiner.tokenAt(joined, joined.text.indexOf("Dad")))
    }

    @Test
    fun `tokenise keeps apostrophes inside words`() {
        assertEquals(listOf("I", "can't", "go", "."), TextJoiner.tokenise("I can't go."))
    }

    @Test
    fun `keeping the original undoes the change and leaves it out of the summary`() {
        val proposed = token("dog", "bog", 0.4f, EditType.REVERSAL)
        val words = listOf(ConfirmWord(proposed).keepOriginal(), ConfirmWord(token("a", edits = arrayOf(EditType.MISSING_WORD))).keepOriginal())
        val result = ConfirmResult.finalise(Correction("bog", listOf(proposed), "dog", "rules"), words)
        assertEquals("bog", result.correctedText)
        assertEquals(emptyMap<EditType, Int>(), ConfirmResult.summarise(result).counts)
    }

    @Test
    fun `accepted changes are counted`() {
        val words = listOf(ConfirmWord(token("panic", "parnick", 0.5f, EditType.PHONETIC)), ConfirmWord(token(".")))
        val result = ConfirmResult.finalise(Correction("parnick.", emptyList(), "", "rules"), words)
        val summary = ConfirmResult.summarise(result)
        assertEquals(mapOf(EditType.PHONETIC to 1), summary.counts)
        assertEquals(1, summary.wordCount)
        assertEquals(listOf("panic"), summary.lowConfidenceWords)
    }
}
