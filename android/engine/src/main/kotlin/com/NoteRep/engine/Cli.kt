package com.NoteRep.engine

import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import com.NoteRep.model.RecognizedLine
import kotlin.system.measureNanoTime

/** Text typed on the command line, as engine input. "/" starts a new ruled line, "|" adds a candidate. */
internal fun textInput(text: String): EngineInput = EngineInput(
    text.split('\n', '/').mapIndexed { i, line ->
        RecognizedLine(i, line.split('|').map { it.trim() }.filter { it.isNotEmpty() }, emptyList())
    },
)

internal fun describe(correction: Correction): String = buildString {
    appendLine("wrote:     ${correction.originalText.replace("\n", " / ")}")
    appendLine("meant:     ${correction.correctedText}")
    val changes = correction.tokens.filter { it.original != null }
    if (changes.isEmpty()) appendLine("edits:     none")
    for (t in changes) {
        val from = t.original!!.ifEmpty { "(nothing)" }
        val alternatives = if (t.alternatives.isEmpty()) "" else "  also: ${t.alternatives.joinToString(", ")}"
        appendLine("  $from -> ${t.text}  ${t.editTypes.joinToString(",")}  ${"%.2f".format(t.confidence)}$alternatives")
    }
}

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        println("usage: ./gradlew :engine:run --args=\"I wud ask my Dad\"   (\"/\" = new line, \"|\" = another candidate)")
        return
    }
    val engine = RuleIntentEngine()
    val load = measureNanoTime { engine.warmUp() }
    lateinit var result: Correction
    val time = measureNanoTime { result = engine.correct(textInput(args.joinToString(" "))) }
    print(describe(result))
    println("time:      ${time / 1_000_000} ms (plus ${load / 1_000_000} ms loading data once)")
}
