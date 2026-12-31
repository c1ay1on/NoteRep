package com.NoteRep.logic

import com.NoteRep.model.Glyph
import com.NoteRep.model.GlyphSet

/** One character to write. [variant] is its position in GlyphSet.glyphs[char]. */
data class CalibrationStep(val char: Char, val variant: Int) {
    val prompt: String get() = "Write " + spokenName(char)
}

fun spokenName(char: Char): String = when {
    char in 'a'..'z' -> "the letter $char"
    char in 'A'..'Z' -> "the capital letter $char"
    char in '0'..'9' -> "the number $char"
    char == '.' -> "a full stop"
    char == ',' -> "a comma"
    char == '?' -> "a question mark"
    char == '!' -> "an exclamation mark"
    char == '\'' -> "an apostrophe"
    else -> char.toString()
}

object CalibrationPlan {
    val steps: List<CalibrationStep> = buildList {
        ('a'..'z').forEach { add(CalibrationStep(it, 0)) }
        ('a'..'z').forEach { add(CalibrationStep(it, 1)) }
        ('A'..'Z').forEach { add(CalibrationStep(it, 0)) }
        ('0'..'9').forEach { add(CalibrationStep(it, 0)) }
        ".,?!'".forEach { add(CalibrationStep(it, 0)) }
    }

    /** Stores [glyph] for [step], replacing an earlier attempt at the same variant. */
    fun put(set: GlyphSet, step: CalibrationStep, glyph: Glyph): GlyphSet {
        val variants = set.glyphs[step.char].orEmpty().toMutableList()
        if (step.variant < variants.size) variants[step.variant] = glyph else variants.add(glyph)
        return set.copy(glyphs = set.glyphs + (step.char to variants))
    }
}
