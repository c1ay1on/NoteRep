package com.NoteRep.engine

import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.EngineInput
import com.NoteRep.model.RecognizedLine
import com.NoteRep.model.RecognizedWord
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val engine = RuleIntentEngine()

private fun correct(text: String): Correction = engine.correct(textInput(text))

private fun Correction.changed(word: String) = tokens.single { it.text == word && it.original != null }

class RuleIntentEngineTest {

    @Test fun everyContractSentence() {
        val wrong = Cases.run(engine, Cases.load("cases.json").filter { it.id <= "c08" }).filter { !it.exact }
        assertTrue(wrong.isEmpty(), wrong.joinToString { "${it.case.id}: ${it.correction.correctedText}" })
    }

    @Test fun developmentSetMeetsTargets() {
        val cases = Cases.load("cases.json")
        assertTrue(cases.size >= 60)
        val outcomes = Cases.run(engine, cases)
        println(Cases.report("cases.json", outcomes))
        assertTrue(outcomes.count { it.exact } >= 0.85 * outcomes.size, "sentence accuracy below 85%")
        val controls = outcomes.filter { it.case.control }
        assertEquals(15, controls.size)
        assertEquals(emptyList(), controls.filter { !it.exact }.map { it.correction.correctedText })
    }

    /**
     * Sentences written by someone who had not seen the engine. Reported, not asserted: they exist to show how
     * well it does on text it was not tuned for. Please do not tune against them.
     */
    @Test fun reportUnseenSentences() {
        println(Cases.report("heldout.json", Cases.run(engine, Cases.load("heldout.json"))))
    }

    @Test fun cleanSentencesAreLeftAlone() {
        val lines = javaClass.getResource("/clean.txt")!!.readText().lines().filter { it.isNotBlank() }
        val changed = lines.map { it to correct(it).correctedText }.filter { (before, after) -> before != after }
        assertEquals(emptyList(), changed)
    }

    @Test fun recordsWhatTheChildWroteAndWhy() {
        val c = correct("I saw a qig")
        assertEquals("I saw a qig", c.originalText)
        assertEquals("rules", c.source)
        val pig = c.changed("pig")
        assertEquals("qig", pig.original)
        assertEquals(listOf(EditType.REVERSAL), pig.editTypes)
        assertTrue(pig.confidence in 0f..1f)
        assertTrue(pig.alternatives.size <= 3)
        assertNull(c.tokens.first().original)
    }

    @Test fun editTypes() {
        assertEquals(listOf(EditType.PHONETIC), correct("she sed hello").changed("said").editTypes)
        assertEquals(listOf(EditType.LETTER_ORDER), correct("look at taht bird").changed("that").editTypes)
        assertEquals(listOf(EditType.MISSING_LETTER), correct("the litle girl").changed("little").editTypes)
        assertEquals(listOf(EditType.CASE_FIX), correct("heLlo my name is Sam").changed("hello").editTypes)

        val joined = correct("a tor nado struck").changed("tornado")
        assertEquals("tor nado", joined.original)
        assertTrue(EditType.JOINED_SPLIT_WORD in joined.editTypes)

        val split = correct("I was playingon it").tokens.filter { it.original == "playingon" }
        assertEquals(listOf("playing", "on"), split.map { it.text })
        assertTrue(split.all { EditType.SPLIT_MERGED_WORDS in it.editTypes })
    }

    @Test fun insertedArticleIsMarkedUncertain() {
        val a = correct("I wud ask my Dad to get pen and mak a card").tokens.single { EditType.MISSING_WORD in it.editTypes }
        assertEquals("a", a.text)
        assertEquals("", a.original)
        assertTrue(a.confidence <= 0.6f)
    }

    @Test fun joinsAcrossLines() {
        assertEquals("my big brother", correct("my big brothe/r").correctedText)
        assertEquals("a tornado struck", correct("a tor-/nado struck").correctedText)
        assertEquals("my big brothe\nr", correct("my big brothe/r").originalText)
    }

    @Test fun usesLowerRankedCandidatesWithoutBlamingTheChildForRecogniserSlips() {
        val c = correct("my cot likes fish|my cat likes fish")
        assertEquals("my cat likes fish", c.correctedText)
        assertNull(c.tokens[1].original, "o/a is a recogniser slip, not the child's spelling")
    }

    @Test fun wordBoxesMakeAClosePairEasierToJoin() {
        val boxes = listOf(Box(0f, 0f, 90f, 60f), Box(95f, 0f, 200f, 60f))
        val line = RecognizedLine(
            0, listOf("butter fly"),
            listOf(RecognizedWord("butter", listOf(0), boxes[0], 0), RecognizedWord("fly", listOf(1), boxes[1], 0)),
        )
        assertEquals("butterfly", engine.correct(EngineInput(listOf(line))).correctedText)
    }

    @Test fun punctuationAndCapitals() {
        assertEquals("The sun is hot. I like it.", correct("the sun is hot. i like it.").correctedText)
        assertEquals("when I was there", correct("when i was there").correctedText)
    }

    @Test fun namesAreNotRenamed() {
        for (text in listOf("Meera was sad", "my friend Meera came", "Ishaan has a dog", "Priya and Aarav ran home.")) {
            assertEquals(text, correct(text).correctedText)
        }
        assertEquals("The dog ran.", correct("Teh dog ran.").correctedText)
    }

    @Test fun oddInputDoesNotCrash() {
        assertEquals("", engine.correct(EngineInput(emptyList())).correctedText)
        assertEquals("", correct("   ").correctedText)
        assertEquals("?!", correct("?!").correctedText)
        correct("zzzzqqqqxxxxzzzzqqqqxxxxzzzzqqqqxxxx 12345 a1b2 ' - \"")
    }

    @Test fun inferIsTheSameAsCorrect() {
        var result: Result<Correction>? = null
        suspend { engine.infer(textInput("a tor nado struck")) }
            .startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
        assertEquals("a tornado struck", result!!.getOrThrow().correctedText)
    }
}
