package com.NoteRep.pdf

import com.NoteRep.layout.smoothPath
import com.NoteRep.model.Audience
import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Stroke
import com.NoteRep.model.Token
import com.NoteRep.model.WorkMeta

internal const val DISCLAIMER = "These are observations to support learning, not a diagnosis."

private const val PAGE_WIDTH = 595f
private const val PAGE_HEIGHT = 842f
private const val MARGIN = 48f
private const val CONTENT = PAGE_WIDTH - 2 * MARGIN
private const val BOTTOM = PAGE_HEIGHT - MARGIN - 8f
private const val LOW_CONFIDENCE = 0.7f
private const val CHILD_MAX_CHARS = 55
private const val MAX_BAND_HEIGHT = 60f // tallest a line of original writing may be drawn
private const val ORIGINAL_PEN = 1.2f

/** Flows content down pages, starting a new page whenever the next item does not fit. */
private class Flow(val measurer: TextMeasurer) {
    val pages = mutableListOf<Page>()
    var y = MARGIN
        private set

    val page: Page get() = pages.last()

    init {
        newPage()
    }

    fun newPage() {
        pages += Page(PAGE_WIDTH, PAGE_HEIGHT)
        y = MARGIN
    }

    fun ensure(height: Float) {
        if (y + height > BOTTOM && y > MARGIN) newPage()
    }

    fun space(height: Float) {
        y += height
    }

    /** One line of text inside a box [lineHeight] tall, shrunk if it is too wide. */
    fun line(text: String, style: TextStyle, lineHeight: Float, x: Float = MARGIN, width: Float = CONTENT) {
        ensure(lineHeight)
        put(text, style, x, y + style.size, width)
        y += lineHeight
    }

    fun put(text: String, style: TextStyle, x: Float, baseline: Float, width: Float) {
        if (text.isNotEmpty()) page.ops += Draw.Text(text, x, baseline, measurer.fit(text, style, width))
    }

    fun paragraph(text: String, style: TextStyle, lineHeight: Float, maxChars: Int = Int.MAX_VALUE) {
        for (line in measurer.wrap(text, style, CONTENT, maxChars)) line(line, style, lineHeight)
    }

    /** Two wrapped columns that stay together on one page when possible. */
    fun row(left: String, right: String, leftStyle: TextStyle, rightStyle: TextStyle, split: Float = 0.5f) {
        val gutter = 14f
        val leftWidth = CONTENT * split - gutter
        val rightX = MARGIN + CONTENT * split
        val a = measurer.wrap(left, leftStyle, leftWidth)
        val b = measurer.wrap(right, rightStyle, CONTENT * (1 - split))
        val lineHeight = maxOf(leftStyle.size, rightStyle.size) * 1.45f
        val count = maxOf(a.size, b.size)
        ensure(minOf(count * lineHeight + 4f, BOTTOM - MARGIN))
        for (i in 0 until count) {
            ensure(lineHeight)
            a.getOrNull(i)?.let { put(it, leftStyle, MARGIN, y + leftStyle.size, leftWidth) }
            b.getOrNull(i)?.let { put(it, rightStyle, rightX, y + rightStyle.size, CONTENT * (1 - split)) }
            y += lineHeight
        }
        page.ops += Draw.Line(MARGIN, y + 1f, MARGIN + CONTENT, y + 1f, Colours.DIVIDER, 0.5f)
        y += 5f
    }
}

internal class TranscriptComposer(private val measurer: TextMeasurer) {

    fun compose(
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        originalInk: List<Stroke>?,
        inkBounds: Box?,
        summary: PatternSummary?,
        syntheticChars: Set<Char> = emptySet(),
    ): List<Page> {
        val flow = Flow(measurer)
        if (audience == Audience.CHILD) {
            child(flow, correction, meta)
        } else {
            adult(flow, correction, meta, audience, originalInk.orEmpty(), inkBounds, summary, syntheticChars)
        }
        footers(flow.pages, audience)
        return flow.pages
    }

    private fun child(flow: Flow, correction: Correction, meta: WorkMeta) {
        flow.line("Great writing, ${meta.childName}!", TextStyle(26f, bold = true, colour = Colours.HEADING), 38f)
        flow.line("${meta.title}  |  ${meta.dateIso}", TextStyle(13f, colour = Colours.MUTED), 20f)
        flow.space(22f)
        // At 20 pt the page width usually limits lines before the 55 character cap does.
        flow.paragraph(correction.correctedText, TextStyle(20f, letterSpacing = 0.08f), 20f * 1.6f, CHILD_MAX_CHARS)
    }

    private fun adult(
        flow: Flow,
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        ink: List<Stroke>,
        inkBounds: Box?,
        summary: PatternSummary?,
        syntheticChars: Set<Char>,
    ) {
        val body = TextStyle(13f)
        val small = TextStyle(11f, colour = Colours.MUTED)
        val who = if (audience == Audience.TEACHER) "For teachers" else "For parents"

        flow.line("Writing transcript", TextStyle(20f, bold = true, colour = Colours.HEADING), 30f)
        flow.paragraph("${meta.childName}  |  ${meta.title}  |  ${meta.dateIso}  |  $who", small, 17f)

        section(flow, "Corrected text")
        flow.paragraph(correction.correctedText, body, 13f * 1.5f)

        section(flow, "What changed")
        val doubtful = summary?.lowConfidenceWords.orEmpty().toSet()
        val rows = correction.tokens.filter { it.changed() || it.needsCheck(doubtful) }
        if (rows.isEmpty()) flow.line("No changes were needed.", body, 20f)
        for (token in rows) {
            val notes = mutableListOf<String>()
            notes += token.editTypes.distinct().map { plainName(it, token, correction) }
            if (token.needsCheck(doubtful)) notes += "please check"
            if (token.accepted == false) notes += "not accepted by the writer"
            val what = if (token.changed()) {
                "${token.original?.replace('\n', ' ') ?: "(not written)"} -> ${token.text}"
            } else {
                token.text
            }
            flow.row(what, notes.joinToString(", "), body, TextStyle(12f, colour = Colours.MUTED))
        }

        section(flow, "Pattern summary")
        val counts = summary?.counts ?: correction.tokens.flatMap { it.editTypes }.groupingBy { it }.eachCount()
        val words = summary?.wordCount ?: correction.tokens.count { t -> t.text.any { it.isLetterOrDigit() } }
        val present = EditType.entries.filter { (counts[it] ?: 0) > 0 }
        flow.row("Type of change", "Count", body.copy(bold = true), body.copy(bold = true), 0.75f)
        for (type in present) flow.row(summaryName(type), counts.getValue(type).toString(), body, body, 0.75f)
        flow.row("Words in this piece", words.toString(), body.copy(bold = true), body.copy(bold = true), 0.75f)

        if (syntheticChars.isNotEmpty()) {
            section(flow, "Letters filled in for the clean page")
            flow.paragraph(
                "There was no handwritten sample for these yet: " +
                    syntheticChars.sorted().joinToString(", "),
                body, 19f,
            )
        }

        originalWriting(flow, ink, inkBounds)
    }

    private fun section(flow: Flow, title: String) {
        flow.space(14f)
        flow.ensure(60f) // keep a heading with the start of its content
        flow.line(title, TextStyle(14f, bold = true, colour = Colours.HEADING), 24f)
    }

    private fun Token.changed() = original != null || editTypes.isNotEmpty()

    private fun Token.needsCheck(doubtful: Set<String>) =
        text.any { it.isLetterOrDigit() } && (confidence < LOW_CONFIDENCE || text in doubtful)

    private fun plainName(type: EditType, token: Token, correction: Correction): String = when (type) {
        EditType.JOINED_SPLIT_WORD ->
            if (acrossLines(token, correction)) "word split across lines" else "word split into parts"
        else -> summaryName(type)
    }

    private fun acrossLines(token: Token, correction: Correction): Boolean {
        val original = token.original ?: return false
        if ('\n' in original) return true
        val parts = original.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
        return Regex(parts).findAll(correction.originalText).any { '\n' in it.value }
    }

    private fun summaryName(type: EditType) = when (type) {
        EditType.REVERSAL -> "letter flipped"
        EditType.PHONETIC -> "sounds-like spelling"
        EditType.JOINED_SPLIT_WORD -> "word split apart"
        EditType.SPLIT_MERGED_WORDS -> "words joined together"
        EditType.MISSING_LETTER -> "missing letter"
        EditType.EXTRA_LETTER -> "extra letter"
        EditType.LETTER_ORDER -> "letters in a different order"
        EditType.MISSING_WORD -> "missing word"
        EditType.CASE_FIX -> "capital letter"
        EditType.OTHER -> "other change"
    }

    private class Band(var top: Float, var bottom: Float, val strokes: MutableList<Stroke>)

    /** The raw strokes scaled to fit the page width. Pages only break between lines of writing. */
    private fun originalWriting(flow: Flow, ink: List<Stroke>, inkBounds: Box?) {
        val strokes = ink.filter { it.points.isNotEmpty() }
        if (strokes.isEmpty()) return

        val xs = strokes.flatMap { s -> s.points.map { it.x } }
        val left = minOf(xs.min(), inkBounds?.left ?: Float.MAX_VALUE)
        val right = maxOf(xs.max(), inkBounds?.right ?: -Float.MAX_VALUE)

        // Group strokes that overlap or nearly touch vertically (i dots stay with their line).
        val boxes = strokes.map { s -> Triple(s.points.minOf { it.y }, s.points.maxOf { it.y }, s) }.sortedBy { it.first }
        val heights = boxes.map { it.second - it.first }.sorted()
        val reach = 0.35f * heights[heights.size / 2]
        val bands = mutableListOf<Band>()
        for ((top, bottom, stroke) in boxes) {
            val last = bands.lastOrNull()
            if (last != null && top <= last.bottom + reach) {
                last.bottom = maxOf(last.bottom, bottom)
                last.strokes += stroke
            } else {
                bands += Band(top, bottom, mutableListOf(stroke))
            }
        }

        val inset = ORIGINAL_PEN
        val headingHeight = 38f
        val tallest = bands.maxOf { it.bottom - it.top }.coerceAtLeast(1f)
        var scale = (CONTENT - 2 * inset) / (right - left).coerceAtLeast(1f)
        scale = minOf(scale, MAX_BAND_HEIGHT / tallest, (BOTTOM - MARGIN - headingHeight - 2 * inset) / tallest)

        // Move the heading to a new page if the first line would not fit under it.
        flow.space(14f)
        flow.ensure(headingHeight + (bands[0].bottom - bands[0].top) * scale + 2 * inset)
        flow.line("Original writing", TextStyle(14f, bold = true, colour = Colours.HEADING), 24f)

        var previousBottom: Float? = null
        for (band in bands) {
            val height = (band.bottom - band.top) * scale + 2 * inset
            var gap = previousBottom?.let { (band.top - it).coerceAtLeast(0f) * scale } ?: 0f
            if (flow.y + gap + height > BOTTOM) {
                flow.newPage()
                gap = 0f
            }
            flow.space(gap)
            for (stroke in band.strokes) {
                val points = stroke.points.map {
                    Pair(MARGIN + inset + (it.x - left) * scale, flow.y + inset + (it.y - band.top) * scale)
                }
                flow.page.ops += Draw.Ink(smoothPath(points), Colours.GRAPHITE, ORIGINAL_PEN)
            }
            flow.space(height)
            previousBottom = band.bottom
        }
    }

    private fun footers(pages: List<Page>, audience: Audience) {
        val style = TextStyle(9f, colour = Colours.MUTED)
        val y = PAGE_HEIGHT - MARGIN / 2
        pages.forEachIndexed { i, page ->
            val count = "Page ${i + 1} of ${pages.size}"
            val width = measurer.width(count, style)
            page.ops += Draw.Text(count, PAGE_WIDTH - MARGIN - width, y, style)
            if (audience != Audience.CHILD) page.ops += Draw.Text(DISCLAIMER, MARGIN, y, style)
        }
    }
}
