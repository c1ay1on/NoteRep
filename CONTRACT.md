INKMATE SHARED CONTRACT (all agents must follow this exactly)

PRODUCT
InkMate is an Android app for dyslexic children aged 6 to 12. The child writes with a FINGER on the phone screen, on primary-school ruled lines. The app:
1. recognises the handwriting,
2. works out what the child meant to write (fixing reversals, phonetic spellings, words split across lines, run-together words, missing letters),
3. asks the child to confirm, reading it aloud,
4. rebuilds the text in the CHILD'S OWN LETTERS on a clean ruled page, with even letter sizing, clear word gaps, and whole-word wrapping (a word is never split across lines),
5. produces two PDFs: the Clean Page and the Transcript,
6. shares both with the child, their parents and their teacher.
English first. Offline first. No diagnosis claims anywhere: we report observations only.

REPO LAYOUT (monorepo)
inkmate/
  docs/CONTRACT.md            this file
  android/                    Gradle multi-module project (Kotlin 2.x, JDK 17)
    settings.gradle.kts       includes :app, :core-model, :engine, :layout, :pdf
    core-model/               pure Kotlin JVM module: data classes below (no Android deps)
    engine/                   pure Kotlin JVM module: intent/correction engine (Agent 2)
    layout/                   pure Kotlin JVM module: page layout engine (Agent 3)
    pdf/                      Android library module: PDF rendering (Agent 3)
    app/                      Android app (Agent 1)
  backend/                    FastAPI service (Agent 4)
  .github/workflows/          CI (Agent 1)

GIT RULES
- Each agent works on its own branch: feat/app, feat/engine, feat/layout-pdf, feat/backend.
- Commit small and often, with clear messages. Hackathon judges review commit history.
- core-model content is defined below. Any agent that needs it and cannot find it creates it EXACTLY as written, so merges are trivial. Never change core-model without writing the change in docs/CONTRACT-CHANGES.md.
- Never commit secrets. No API keys inside the Android app, ever.

COORDINATE SYSTEM FOR GLYPHS ("glyph units")
- y increases downward (screen style).
- Baseline is y = 0. The x-height line is y = -1.0. The ascender/cap line is y = -1.6. The descender line is y = +0.6.
- x starts at 0 at the left edge of the glyph's ink. The advance width is the ink width.
- All glyph strokes are stored in glyph units.

CORE-MODEL (package com.inkmate.model, file android/core-model/src/main/kotlin/com/inkmate/model/Model.kt)
Use kotlinx.serialization (@Serializable) on every class.

data class InkPoint(val x: Float, val y: Float, val t: Long)
data class Stroke(val points: List<InkPoint>)
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class Glyph(val char: Char, val strokes: List<Stroke>, val advance: Float)   // glyph units
data class GlyphSet(val childId: String, val glyphs: Map<Char, List<Glyph>>)       // 1-3 variants per char

data class RecognizedWord(val text: String, val strokeIndices: List<Int>, val box: Box, val lineIndex: Int)
data class RecognizedLine(val lineIndex: Int, val candidates: List<String>, val words: List<RecognizedWord>)
// candidates: ML Kit candidates for this line, best first (up to 10)

enum class EditType { REVERSAL, PHONETIC, JOINED_SPLIT_WORD, SPLIT_MERGED_WORDS, MISSING_LETTER, EXTRA_LETTER, LETTER_ORDER, MISSING_WORD, CASE_FIX, OTHER }

data class Token(
  val text: String,              // corrected word as proposed
  val original: String?,         // what the child wrote, null if unchanged
  val alternatives: List<String>,// other plausible words, best first
  val confidence: Float,         // 0..1
  val editTypes: List<EditType>,
  val accepted: Boolean? = null  // set by the child on the confirm screen
)

data class Correction(
  val originalText: String,      // raw recognised text, lines joined with \n
  val tokens: List<Token>,       // includes punctuation tokens
  val correctedText: String,     // tokens joined with correct spacing
  val source: String             // "rules" or "rules+llm"
)

data class EngineInput(val lines: List<RecognizedLine>, val language: String = "en", val childAge: Int? = null)

interface IntentEngine { suspend fun infer(input: EngineInput): Correction }

data class PageSpec(
  val widthPt: Float = 595f, val heightPt: Float = 842f,   // A4
  val marginPt: Float = 48f, val headerPt: Float = 70f,
  val linePitchPt: Float = 48f, val xHeightPt: Float = 14f
)
data class PlacedStroke(val points: List<Pair<Float, Float>>)       // page points (pt)
data class PlacedGlyph(val char: Char, val strokes: List<PlacedStroke>, val synthetic: Boolean)
// synthetic = true if the child has no glyph for this char and a fallback was used
data class LaidOutPage(val pageIndex: Int, val baselinesY: List<Float>, val glyphs: List<PlacedGlyph>)

interface PageLayouter { fun layout(text: String, glyphs: GlyphSet, spec: PageSpec, seed: Long): List<LaidOutPage> }

enum class Audience { CHILD, PARENT, TEACHER }
data class WorkMeta(val workId: String, val childName: String, val dateIso: String, val title: String)
data class PatternSummary(val counts: Map<EditType, Int>, val lowConfidenceWords: List<String>, val wordCount: Int)

PDF API (module :pdf, package com.inkmate.pdf), implemented by Agent 3, called by the app:
object InkPdf {
  fun renderCleanPage(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta, out: java.io.OutputStream)
  fun renderTranscript(correction: Correction, meta: WorkMeta, audience: Audience, originalInk: List<Stroke>?, inkBounds: Box?, summary: PatternSummary?, out: java.io.OutputStream)
}

BACKEND API (Agent 4). Base URL comes from the app's BuildConfig.BACKEND_URL. JSON uses snake_case.
POST /api/teachers            {name, pin}  -> {teacher_id, teacher_token}
POST /api/classes             (Bearer teacher_token) {name} -> {class_id, class_code}  (6 chars)
POST /api/children/join       {class_code?, first_name, age} -> {child_id, child_token, family_code}  (class optional)
POST /api/parents/join        {family_code} -> {parent_token, child_id, first_name}
POST /api/works               (Bearer child_token) multipart: meta json + clean_pdf + transcript_child_pdf + transcript_adult_pdf + summary json -> {work_id}
GET  /api/works?child_id=..   (Bearer child/parent/teacher token) -> list
GET  /api/works/{id}/pdf/{kind}   kind = clean | transcript_child | transcript_adult
POST /api/intent/refine       (Bearer child_token) {engine_input, rule_correction} -> Correction JSON (same schema as core-model)
GET  /health
Teacher dashboard (web): /teacher, login with class_code + PIN.

FINGER INPUT FACTS
- Ruled line pitch on the pad is about 110dp. Children write big with fingers.
- One finger draws. Two fingers scroll or zoom. Landscape is allowed.
- Each stroke's lineIndex = the ruled line its vertical centre falls in.

TEST SENTENCES (every agent can use these)
"I wud ask my Dad to get pen and mak a card" -> "I would ask my Dad to get a pen and make a card"
"when I was playingon my birthday" -> "when I was playing on my birthday"
"it was not big enoph" -> "it was not big enough"
"a tor nado struck" -> "a tornado struck"
"my big brothe r" (split across lines) -> "my big brother"
"I started to parnick" -> "I started to panic"
"the bog ran to the bark" -> "the dog ran to the park"
"I saw a qig" -> "I saw a pig"
