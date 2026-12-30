package com.NoteRep.engine

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.Token
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun plain(text: String, confidence: Float = 0.99f) = Token(text, null, emptyList(), confidence, emptyList())

private fun fixed(text: String, original: String, type: EditType, confidence: Float = 0.9f) =
    Token(text, original, emptyList(), confidence, listOf(type))

private fun correction(vararg tokens: Token, source: String = "rules") =
    Correction("raw", tokens.toList(), tokens.joinToString(" ") { it.text }, source)

class EngineMergeTest {

    @Test fun llmChangeKeepsTheChildsOriginalAndCapsConfidence() {
        val rule = correction(plain("the"), fixed("dog", "bog", EditType.REVERSAL), plain("ran"))
        val llm = correction(plain("the"), plain("frog", 1f), plain("ran"))
        val merged = EngineMerge.mergeLlm(rule, llm)
        assertEquals("rules+llm", merged.source)
        assertEquals("raw", merged.originalText)
        assertEquals("the frog ran", merged.correctedText)
        val word = merged.tokens[1]
        assertEquals("bog", word.original)
        assertEquals(listOf(EditType.REVERSAL), word.editTypes)
        assertEquals(0.9f, word.confidence)
        assertEquals("dog", word.alternatives.first())
    }

    @Test fun llmCanChangeAWordTheRulesLeftAlone() {
        val merged = EngineMerge.mergeLlm(correction(plain("he"), plain("saw")), correction(plain("he"), plain("was")))
        assertEquals("saw", merged.tokens[1].original)
        assertEquals(listOf(EditType.OTHER), merged.tokens[1].editTypes)
    }

    @Test fun llmCanAddAWordButNotDeleteOne() {
        val added = EngineMerge.mergeLlm(correction(plain("get"), plain("pen")), correction(plain("get"), plain("a"), plain("pen")))
        assertEquals("get a pen", added.correctedText)
        assertEquals("", added.tokens[1].original)
        assertTrue(EditType.MISSING_WORD in added.tokens[1].editTypes)

        val deleted = EngineMerge.mergeLlm(correction(plain("my"), plain("big"), plain("dog")), correction(plain("my"), plain("dog")))
        assertEquals("my big dog", deleted.correctedText)
    }

    @Test fun llmJoinKeepsBothPieces() {
        val merged = EngineMerge.mergeLlm(
            correction(plain("a"), plain("tor"), plain("nado")),
            correction(plain("a"), plain("tornado")),
        )
        assertEquals("tor nado", merged.tokens[1].original)
        assertTrue(EditType.JOINED_SPLIT_WORD in merged.tokens[1].editTypes)
    }

    @Test fun returningToWhatTheChildWroteIsNotAChange() {
        val merged = EngineMerge.mergeLlm(
            correction(fixed("dog", "bog", EditType.REVERSAL)),
            correction(plain("bog")),
        )
        assertNull(merged.tokens[0].original)
        assertEquals(emptyList(), merged.tokens[0].editTypes)
    }

    @Test fun offensiveSuggestionsAreRefused() {
        val merged = EngineMerge.mergeLlm(correction(plain("the"), plain("duck")), correction(plain("the"), plain("porn")))
        assertEquals("the duck", merged.correctedText)
    }
}
