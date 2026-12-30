package com.NoteRep.engine

import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import com.NoteRep.model.RecognizedLine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class Case(val id: String, val control: Boolean, val lines: List<List<String>>, val expected: String) {
    val input get() = EngineInput(lines.mapIndexed { i, c -> RecognizedLine(i, c, emptyList()) })
}

class Outcome(val case: Case, val correction: Correction) {
    val exact get() = correction.correctedText == case.expected

    /** Words of the expected text that appear, in order, in the output (longest common subsequence). */
    val wordsRight: Int
    val wordsExpected: Int

    init {
        val want = case.expected.split(' ')
        val got = correction.correctedText.split(' ')
        val table = Array(want.size + 1) { IntArray(got.size + 1) }
        for (i in 1..want.size) for (j in 1..got.size) {
            table[i][j] = if (want[i - 1] == got[j - 1]) table[i - 1][j - 1] + 1
            else maxOf(table[i - 1][j], table[i][j - 1])
        }
        wordsRight = table[want.size][got.size]
        // Extra words in the output count against accuracy too.
        wordsExpected = maxOf(want.size, got.size)
    }
}

object Cases {
    fun load(name: String): List<Case> {
        val text = requireNotNull(Cases::class.java.getResourceAsStream("/$name")) { "missing $name" }
            .bufferedReader().readText()
        return Json.parseToJsonElement(text).jsonArray.map { element ->
            val o = element.jsonObject
            Case(
                o.getValue("id").jsonPrimitive.content,
                o.getValue("control").jsonPrimitive.boolean,
                o.getValue("lines").jsonArray.map { line -> line.jsonArray.map { it.jsonPrimitive.content } },
                o.getValue("expected").jsonPrimitive.content,
            )
        }
    }

    fun run(engine: RuleIntentEngine, cases: List<Case>) = cases.map { Outcome(it, engine.correct(it.input)) }

    fun report(label: String, outcomes: List<Outcome>): String {
        val words = outcomes.sumOf { it.wordsRight }.toDouble() / outcomes.sumOf { it.wordsExpected }
        val exact = outcomes.count { it.exact }
        val controls = outcomes.filter { it.case.control }
        return "%s: %d cases, sentence accuracy %d/%d (%.1f%%), word accuracy %.1f%%, controls unchanged %d/%d".format(
            label, outcomes.size, exact, outcomes.size, 100.0 * exact / outcomes.size, 100 * words,
            controls.count { it.exact }, controls.size,
        )
    }
}
