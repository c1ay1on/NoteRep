package com.NoteRep.layout

import com.NoteRep.model.Glyph
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.InkPoint
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PlacedGlyph
import com.NoteRep.model.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class HandwritingLayouterTest {
    private val spec = PageSpec()
    private val layouter = HandwritingLayouter()
    private val child = FakeGlyphs.set()
    private val none = GlyphSet("empty", emptyMap())
    private val half = PEN_WIDTH_PT / 2

    private val essay = List(14) {
        "I would ask my Dad to get a pen and make a card. When I was playing on my birthday, " +
            "it was not big enough! Did a tornado struck? My big brother started to panic."
    }.joinToString(" ")

    private class Placed(val glyph: PlacedGlyph, val page: Int, val line: Int) {
        private val points = glyph.strokes.flatMap { it.points }
        val left = points.minOf { it.first } - PEN_WIDTH_PT / 2
        val right = points.maxOf { it.first } + PEN_WIDTH_PT / 2
        val top = points.minOf { it.second }
        val bottom = points.maxOf { it.second }
    }

    private fun flatten(pages: List<LaidOutPage>): List<Placed> = pages.flatMap { page ->
        page.glyphs.map { g ->
            val ys = g.strokes.flatMap { s -> s.points.map { it.second } }
            val middle = (ys.min() + ys.max()) / 2
            val line = page.baselinesY.indices.minBy { abs(page.baselinesY[it] - spec.xHeightPt / 2 - middle) }
            Placed(g, page.pageIndex, line)
        }
    }

    /** Splits the placed glyphs back into the words of [text]. */
    private fun words(text: String, pages: List<LaidOutPage>): List<Pair<String, List<Placed>>> {
        val all = flatten(pages)
        var next = 0
        val result = text.trim().split(Regex("\\s+")).map { word ->
            val glyphs = all.subList(next, next + word.length)
            next += word.length
            assertEquals(word, glyphs.joinToString("") { it.glyph.char.toString() })
            word to glyphs
        }
        assertEquals(all.size, next)
        return result
    }

    private fun assertInsideMargins(pages: List<LaidOutPage>, s: PageSpec = spec) {
        for (page in pages) for (g in page.glyphs) for (stroke in g.strokes) for ((x, y) in stroke.points) {
            assertTrue("x=$x of ${g.char}", x - half >= s.marginPt - 0.01f && x + half <= s.widthPt - s.marginPt + 0.01f)
            assertTrue("y=$y of ${g.char}", y - half >= s.marginPt && y + half <= s.heightPt - s.marginPt)
        }
    }

    private fun assertNoWordSplit(text: String, pages: List<LaidOutPage>) {
        for ((word, glyphs) in words(text, pages)) {
            assertEquals("'$word' was split", 1, glyphs.map { it.page to it.line }.toSet().size)
            glyphs.zipWithNext { a, b -> assertTrue("'$word' out of order", b.left > a.left) }
        }
    }

    @Test fun wordsAreNeverSplit() {
        for (seed in 0L..20L) assertNoWordSplit(essay, layouter.layout(essay, child, spec, seed))
    }

    @Test fun wordsAreNeverSplitForRandomText() {
        val random = Random(1)
        repeat(40) {
            val text = List(80) {
                val length = if (random.nextInt(15) == 0) random.nextInt(30, 120) else random.nextInt(1, 12)
                String(CharArray(length) { FakeGlyphs.CHARS[random.nextInt(62)] })
            }.joinToString(" ")
            val pages = layouter.layout(text, child, spec, it.toLong())
            assertNoWordSplit(text, pages)
            assertInsideMargins(pages)
        }
    }

    @Test fun lettersSitOnTheBaseline() {
        val text = "$essay 0123456789 ABCDEFGHIKLMNOPRSTUVWXYZ abcdefhiklmnorstuvwxz"
        val tolerance = HandwritingLayouter.MAX_BASELINE_JITTER * spec.xHeightPt + 0.01f
        for (set in listOf(child, none)) {
            val pages = layouter.layout(text, set, spec, 3)
            for (p in flatten(pages)) {
                val c = p.glyph.char
                val baseline = pages[p.page].baselinesY[p.line]
                if (c in "gjpqy") {
                    assertTrue("$c should hang below the line", p.bottom > baseline + 0.3f * spec.xHeightPt)
                } else if (c.isLetterOrDigit() && c !in "JQ" || c in ".!?") {
                    assertEquals("$c off the baseline", baseline, p.bottom, tolerance)
                }
            }
        }
    }

    @Test fun nothingLeavesTheMargins() {
        assertInsideMargins(layouter.layout(essay, child, spec, 5))
        assertInsideMargins(layouter.layout("m".repeat(70) + " " + "W".repeat(600), child, spec, 5))
    }

    @Test fun sameSeedGivesSameOutput() {
        assertEquals(layouter.layout(essay, child, spec, 42), HandwritingLayouter().layout(essay, child, spec, 42))
        assertNotEquals(layouter.layout(essay, child, spec, 42), layouter.layout(essay, child, spec, 43))
    }

    @Test fun baselinesAndPaging() {
        val pages = layouter.layout(essay, child, spec, 1)
        assertTrue(pages.size > 1)
        assertEquals(pages.indices.toList(), pages.map { it.pageIndex })
        assertEquals(spec.marginPt + spec.headerPt + spec.linePitchPt, pages[0].baselinesY.first(), 0.001f)
        pages[0].baselinesY.zipWithNext { a, b -> assertEquals(spec.linePitchPt, b - a, 0.001f) }
        assertTrue(pages.all { it.glyphs.isNotEmpty() })
    }

    @Test fun gapsAreEven() {
        val text = "cat dog. sun! hat? \"yes.\" no, ok"
        val xh = spec.xHeightPt
        val words = words(text, layouter.layout(text, child, spec, 9))
        for ((_, glyphs) in words) {
            glyphs.zipWithNext { a, b -> assertEquals(0.18f * xh, b.left - a.right, 0.01f) }
        }
        words.zipWithNext { (word, a), (_, b) ->
            if (a.last().line == b.first().line) {
                val sentenceEnd = word.trimEnd('"').last() in ".!?"
                assertEquals(word, (if (sentenceEnd) 1.4f else 0.9f) * xh, b.first().left - a.last().right, 0.01f)
            }
        }
    }

    @Test fun variantsNeverRepeatBackToBack() {
        fun bars(n: Int) = Glyph(
            'a',
            List(n) { Stroke(listOf(InkPoint(it * 0.3f, -1f, 0), InkPoint(it * 0.3f, 0f, 0))) },
            (n - 1) * 0.3f,
        )
        for (count in 2..3) {
            val set = GlyphSet("v", mapOf('a' to List(count) { bars(it + 1) }))
            val used = layouter.layout("a".repeat(30) + " aaa aaa", set, spec, 11)[0].glyphs.map { it.strokes.size }
            used.zipWithNext { a, b -> assertNotEquals(a, b) }
            assertEquals(count, used.toSet().size)
        }
    }

    @Test fun jitterMakesLettersDiffer() {
        val glyphs = layouter.layout("ooo", FakeGlyphs.set(variants = 1), spec, 2)[0].glyphs
        val shapes = glyphs.map { g ->
            val points = g.strokes[0].points
            points.map { (it.first - points[0].first) to (it.second - points[0].second) }
        }
        assertEquals(3, shapes.toSet().size)
    }

    @Test fun longWordShrinksButOtherWordsDoNot() {
        val long = "m".repeat(45)
        val words = words("see $long now", layouter.layout("see $long now", none, spec, 4))
        fun height(i: Int) = words[i].second[0].let { it.bottom - it.top }
        assertTrue(height(1) < spec.xHeightPt * 0.97f)
        assertEquals(spec.xHeightPt, height(2), spec.xHeightPt * 0.15f)
        assertEquals(1, words[1].second.map { it.line }.toSet().size)
    }

    @Test fun slightlyTooLongWordStaysOnTheLineWhenSeventyPercentFits() {
        // "m" is 14 pt of ink: 30 of them are a little wider than one line.
        val long = "m".repeat(30)
        val words = words("I $long", layouter.layout("I $long", none, spec, 4))
        assertEquals(0, words[1].second.first().line)
    }

    @Test fun caseFallbackUsesTheChildsOtherCase() {
        val lower = layouter.layout("A", FakeGlyphs.set(chars = "a"), spec, 1)
        val capital = flatten(lower).single()
        assertTrue(capital.glyph.synthetic)
        assertEquals(1.6f * spec.xHeightPt, capital.bottom - capital.top, 2f)

        val upper = flatten(layouter.layout("a", FakeGlyphs.set(chars = "A"), spec, 1)).single()
        assertTrue(upper.glyph.synthetic)
        assertEquals(spec.xHeightPt, upper.bottom - upper.top, 2f)

        assertFalse(layouter.layout("a", child, spec, 1)[0].glyphs.single().synthetic)
    }

    @Test fun builtInAlphabetCoversPrintableAscii() {
        val missing = (33..126).map { it.toChar() }.filter { it !in BuiltInAlphabet.characters }
        assertEquals(emptyList<Char>(), missing)
        val text = (33..126).map { it.toChar() }.joinToString(" ")
        val pages = layouter.layout(text, none, spec, 1)
        assertTrue(pages.flatMap { it.glyphs }.all { it.synthetic })
        assertInsideMargins(pages)
    }

    @Test fun typographicPunctuationUsesTheChildsOwnMarks() {
        val glyphs = layouter.layout("don\u2019t \u201Cgo\u201D", child, spec, 1)[0].glyphs
        assertEquals("don't\"go\"", glyphs.joinToString("") { it.char.toString() })
        assertTrue(glyphs.none { it.synthetic })
    }

    @Test fun unknownAndAccentedCharactersStillDraw() {
        val glyphs = layouter.layout("caf\u00E9 \u4E00 ok\uD83D\uDE00", child, spec, 1)[0].glyphs
        assertEquals("caf\u00E9\u4E00ok", glyphs.joinToString("") { it.char.toString() })
        assertEquals(listOf(false, false, false, true, true, false, false), glyphs.map { it.synthetic })
    }

    @Test fun newlinesAreKeptAndEmptyTextGivesOneBlankPage() {
        val glyphs = flatten(layouter.layout("one\ntwo\n\nsix", child, spec, 1))
        assertEquals(listOf(0, 1, 3), glyphs.map { it.line }.distinct())
        for (blank in listOf("", "  \n ")) {
            val pages = layouter.layout(blank, child, spec, 1)
            assertEquals(1, pages.size)
            assertTrue(pages[0].glyphs.isEmpty())
            assertTrue(pages[0].baselinesY.isNotEmpty())
        }
    }
}
