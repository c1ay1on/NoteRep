package com.NoteRep.model

import kotlinx.serialization.Serializable

@Serializable data class InkPoint(val x: Float, val y: Float, val t: Long)
@Serializable data class Stroke(val points: List<InkPoint>)
@Serializable data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

@Serializable data class Glyph(val char: Char, val strokes: List<Stroke>, val advance: Float)   // glyph units
@Serializable data class GlyphSet(val childId: String, val glyphs: Map<Char, List<Glyph>>)       // 1-3 variants per char

@Serializable data class RecognizedWord(val text: String, val strokeIndices: List<Int>, val box: Box, val lineIndex: Int)
@Serializable data class RecognizedLine(val lineIndex: Int, val candidates: List<String>, val words: List<RecognizedWord>)
// candidates: ML Kit candidates for this line, best first (up to 10)

@Serializable enum class EditType { REVERSAL, PHONETIC, JOINED_SPLIT_WORD, SPLIT_MERGED_WORDS, MISSING_LETTER, EXTRA_LETTER, LETTER_ORDER, MISSING_WORD, CASE_FIX, OTHER }

@Serializable data class Token(
    val text: String,              // corrected word as proposed
    val original: String?,         // what the child wrote, null if unchanged
    val alternatives: List<String>,// other plausible words, best first
    val confidence: Float,         // 0..1
    val editTypes: List<EditType>,
    val accepted: Boolean? = null  // set by the child on the confirm screen
)

@Serializable data class Correction(
    val originalText: String,      // raw recognised text, lines joined with \n
    val tokens: List<Token>,       // includes punctuation tokens
    val correctedText: String,     // tokens joined with correct spacing
    val source: String             // "rules" or "rules+llm"
)

@Serializable data class EngineInput(val lines: List<RecognizedLine>, val language: String = "en", val childAge: Int? = null)

interface IntentEngine { suspend fun infer(input: EngineInput): Correction }

@Serializable data class PageSpec(
    val widthPt: Float = 595f, val heightPt: Float = 842f,   // A4
    val marginPt: Float = 48f, val headerPt: Float = 70f,
    val linePitchPt: Float = 48f, val xHeightPt: Float = 14f
)
@Serializable data class PlacedStroke(val points: List<Pair<Float, Float>>)       // page points (pt)
@Serializable data class PlacedGlyph(val char: Char, val strokes: List<PlacedStroke>, val synthetic: Boolean)
// synthetic = true if the child has no glyph for this char and a fallback was used
@Serializable data class LaidOutPage(val pageIndex: Int, val baselinesY: List<Float>, val glyphs: List<PlacedGlyph>)

interface PageLayouter { fun layout(text: String, glyphs: GlyphSet, spec: PageSpec, seed: Long): List<LaidOutPage> }

@Serializable enum class Audience { CHILD, PARENT, TEACHER }
@Serializable data class WorkMeta(val workId: String, val childName: String, val dateIso: String, val title: String)
@Serializable data class PatternSummary(val counts: Map<EditType, Int>, val lowConfidenceWords: List<String>, val wordCount: Int)
