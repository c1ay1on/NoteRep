package com.NoteRep.pdf

import com.NoteRep.layout.BuiltInAlphabet
import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.InkPoint
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Stroke
import com.NoteRep.model.Token
import com.NoteRep.model.WorkMeta

internal object SampleWork {
    val meta = WorkMeta("work-1", "Asha", "2026-12-30", "My birthday")

    // q and z are missing on purpose.
    val glyphs = GlyphSet(
        "child-1",
        ('!'..'~').filter { it !in "qzQZ" }.mapNotNull { c -> BuiltInAlphabet.glyph(c)?.let { c to listOf(it) } }.toMap(),
    )

    private fun same(text: String) = Token(text, null, emptyList(), 1f, emptyList())

    private fun changed(text: String, original: String?, type: EditType, confidence: Float = 0.95f) =
        Token(text, original, emptyList(), confidence, listOf(type))

    val tokens = listOf(
        same("I"), changed("would", "wud", EditType.PHONETIC), same("ask"), same("my"), same("Dad"),
        same("to"), same("get"), changed("a", null, EditType.MISSING_WORD), same("pen"), same("and"),
        changed("make", "mak", EditType.MISSING_LETTER), same("a"), same("card"), same("."),
        same("My"), same("big"), changed("brother", "brothe r", EditType.JOINED_SPLIT_WORD), same("saw"),
        same("a"), changed("pig", "qig", EditType.REVERSAL, 0.55f), changed("playing on", "playingon", EditType.SPLIT_MERGED_WORDS),
        same("the"), changed("tornado", "tor nado", EditType.JOINED_SPLIT_WORD), same("day"), same("."),
    )

    val correction = Correction(
        originalText = "I wud ask my Dad to get pen and mak a card. My big brothe\nr saw a qig playingon the tor nado day.",
        tokens = tokens,
        correctedText = "I would ask my Dad to get a pen and make a card. My big brother saw a pig playing on the tornado day.",
        source = "rules",
    )

    val summary = PatternSummary(
        counts = tokens.flatMap { it.editTypes }.groupingBy { it }.eachCount(),
        lowConfidenceWords = listOf("pig"),
        wordCount = 23,
    )

    /** Three lines of "finger writing" in screen pixels, 110 px apart. */
    fun ink(lines: Int = 3): List<Stroke> = (0 until lines).flatMap { line ->
        "I wud ask my Dad".split(' ').flatMapIndexed { w, word ->
            word.flatMapIndexed { i, c ->
                val x = 20f + w * 150f + i * 34f
                BuiltInAlphabet.glyph(c)!!.strokes.map { s ->
                    Stroke(s.points.map { InkPoint(x + it.x * 36f, 100f + line * 110f + it.y * 36f, it.t) })
                }
            }
        }
    }

    fun bounds(strokes: List<Stroke>): Box {
        val points = strokes.flatMap { it.points }
        return Box(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
    }
}
