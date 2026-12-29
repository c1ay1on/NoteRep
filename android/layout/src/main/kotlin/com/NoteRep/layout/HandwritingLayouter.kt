package com.NoteRep.layout

import com.NoteRep.model.GlyphSet
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageLayouter
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PlacedGlyph
import com.NoteRep.model.PlacedStroke
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rebuilds text in the child's own letters on ruled pages: letters on the baseline,
 * even spacing, clear word gaps and whole-word wrapping. Output depends only on the
 * arguments, so the same seed always gives the same page.
 */
class HandwritingLayouter : PageLayouter {

    override fun layout(text: String, glyphs: GlyphSet, spec: PageSpec, seed: Long): List<LaidOutPage> {
        val baselines = baselines(spec)
        val perPage = baselines.size
        val random = Random(seed)
        val source = GlyphSource(glyphs, random)

        val xh = spec.xHeightPt
        val left = spec.marginPt
        val right = spec.widthPt - spec.marginPt
        val full = right - left
        require(full > 0 && xh > 0) { "PageSpec leaves no room to write: $spec" }

        val pages = mutableListOf<MutableList<PlacedGlyph>>()
        var line = 0
        var x = left
        var previous: String? = null // last word on the current line

        fun newLine() {
            line++
            x = left
            previous = null
        }

        fun place(word: Word, scale: Float, squeeze: Float) {
            while (pages.size <= line / perPage) pages += mutableListOf<PlacedGlyph>()
            val baseline = baselines[line % perPage]
            var cursor = 0f
            for (glyph in word.glyphs) {
                val originX = cursor + PEN_WIDTH_PT / 2
                val strokes = glyph.shape.strokes.map { stroke ->
                    val points = stroke.map {
                        Pair(x + (originX + it.x * xh * scale) * squeeze, baseline + it.y * xh * scale)
                    }
                    PlacedStroke(densify(points))
                }
                pages[line / perPage] += PlacedGlyph(glyph.char, strokes, glyph.synthetic)
                cursor += glyph.shape.maxX * xh * scale + PEN_WIDTH_PT + LETTER_GAP * xh * scale
            }
        }

        paragraphs(text).forEachIndexed { index, words ->
            // A blank line is not carried over to the top of a new page.
            if (index > 0 && !(words.isEmpty() && x == left && line % perPage == 0)) newLine()

            for (raw in words) {
                val word = prepare(raw, source, random, xh)
                // Word width in points = slope * scale + fixed (pen width does not scale).
                val fixed = word.glyphs.size * PEN_WIDTH_PT
                val slope = xh * (
                    word.glyphs.sumOf { it.shape.maxX.toDouble() }.toFloat() +
                        LETTER_GAP * (word.glyphs.size - 1)
                    )
                val natural = slope + fixed
                val gap = previous?.let { gapAfter(it) * xh } ?: 0f
                var scale = 1f
                var squeeze = 1f

                if (natural <= full) {
                    if (x + gap + natural > right + EPSILON) newLine() else x += gap
                } else {
                    // Longer than a whole line: shrink this word only.
                    val here = (right - x - gap - fixed) / slope
                    if (here >= MIN_SCALE_IN_PLACE) {
                        x += gap
                        scale = here
                    } else {
                        if (previous != null) newLine()
                        scale = if (slope > 0f) (full - fixed) / slope else 0f
                        if (scale < MIN_LEGIBLE_SCALE) {
                            // Absurdly long (hundreds of characters): compress, never break.
                            scale = MIN_LEGIBLE_SCALE
                            squeeze = (full - PEN_WIDTH_PT) / (slope * scale + fixed)
                        }
                    }
                }
                place(word, scale, squeeze)
                x += (slope * scale + fixed) * squeeze
                previous = raw
            }
        }

        if (pages.isEmpty()) pages += mutableListOf<PlacedGlyph>()
        return pages.mapIndexed { i, placed -> LaidOutPage(i, baselines, placed) }
    }

    private class Prepared(val char: Char, val shape: Shape, val synthetic: Boolean)
    private class Word(val glyphs: List<Prepared>)

    /** Chooses and jitters each glyph. Result shapes start at x = 0 with y = 0 on the baseline. */
    private fun prepare(raw: String, source: GlyphSource, random: Random, xh: Float): Word =
        Word(
            raw.map { char ->
                val resolved = source.resolve(char)
                Prepared(char, jitter(char, resolved.shape, random), resolved.synthetic)
            },
        )

    private fun jitter(char: Char, shape: Shape, random: Random): Shape {
        val angle = (random.nextFloat() * 2 - 1) * MAX_ROTATION_DEG * (PI.toFloat() / 180f)
        val lift = (random.nextFloat() * 2 - 1) * MAX_BASELINE_JITTER
        val size = 1f + (random.nextFloat() * 2 - 1) * MAX_SCALE_JITTER

        val sits = sitsOnBaseline(char, shape)
        // Snap the raw glyph so its lowest ink is on the baseline, then turn it about that point.
        val down = if (sits) -shape.maxY else 0f
        val centre = (shape.minX + shape.maxX) / 2
        val c = cos(angle)
        val s = sin(angle)
        val turned = shape.map {
            val dx = (it.x - centre) * size
            val dy = (it.y + down) * size
            Pt(dx * c - dy * s, dx * s + dy * c)
        }
        // Rotation moves the lowest point slightly, so seat it again before adding the jitter.
        val seat = (if (sits) -turned.maxY else 0f) + lift
        return turned.map { Pt(it.x - turned.minX, it.y + seat) }
    }

    private fun sitsOnBaseline(char: Char, shape: Shape): Boolean = when {
        // Some children give f and z a real tail; leave that hanging.
        char == 'f' || char == 'z' -> shape.maxY <= 0.35f
        char in GlyphSource.DESCENDERS || char == 'J' || char == 'Q' -> false
        char.isLetterOrDigit() -> true
        else -> char in ".!?:"
    }

    private fun gapAfter(word: String): Float {
        val last = word.trimEnd('"', '\'', ')', ']', '}').lastOrNull()
        return if (last != null && last in ".!?") SENTENCE_GAP else WORD_GAP
    }

    private fun paragraphs(text: String): List<List<String>> {
        val clean = Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace("\r\n", "\n")
            .replace('\u2018', '\'').replace('\u2019', '\'')
            .replace('\u201C', '"').replace('\u201D', '"')
            .replace('\u2013', '-').replace('\u2014', '-')
            .replace("\u2026", "...")
            .replace('\u00A0', ' ')
            .trim()
        return clean.split('\n').map { p ->
            p.split(WHITESPACE)
                .map { w -> w.filterNot { it.isSurrogate() || it.isISOControl() } }
                .filter { it.isNotEmpty() }
        }
    }

    /** Adds points along long segments so curve smoothing cannot round off corners. */
    private fun densify(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val out = mutableListOf(points.first())
        for (i in 1 until points.size) {
            val (ax, ay) = points[i - 1]
            val (bx, by) = points[i]
            val length = hypot(bx - ax, by - ay)
            if (length < 0.01f) continue
            val steps = ceil(length / MAX_SEGMENT_PT).toInt()
            for (s in 1..steps) {
                val t = s.toFloat() / steps
                out += Pair(ax + (bx - ax) * t, ay + (by - ay) * t)
            }
        }
        return out
    }

    companion object {
        const val LETTER_GAP = 0.18f // all gaps are in x-heights
        const val WORD_GAP = 0.9f
        const val SENTENCE_GAP = 1.4f
        const val MAX_ROTATION_DEG = 2f
        const val MAX_BASELINE_JITTER = 0.04f
        const val MAX_SCALE_JITTER = 0.03f

        private const val MIN_SCALE_IN_PLACE = 0.7f
        private const val MIN_LEGIBLE_SCALE = 0.1f
        private const val MAX_SEGMENT_PT = 1.2f
        private const val EPSILON = 0.001f
        private val WHITESPACE = Regex("\\s+")

        /** Ruled line positions on one page. */
        fun baselines(spec: PageSpec): List<Float> {
            require(spec.linePitchPt > 0) { "linePitchPt must be positive" }
            val first = spec.marginPt + spec.headerPt + spec.linePitchPt
            // Leave room below the last line for the deepest jittered descender.
            val last = spec.heightPt - spec.marginPt - 1.2f * spec.xHeightPt
            val count = if (last < first) 1 else ((last - first) / spec.linePitchPt).toInt() + 1
            return List(count) { first + it * spec.linePitchPt }
        }
    }
}
