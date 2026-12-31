package com.NoteRep.pdf

import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.layout.PathOp
import com.NoteRep.model.Audience
import com.NoteRep.model.PageSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerTest {
    private val measurer = TtfMeasurer()
    private val composer = TranscriptComposer(measurer)
    private val spec = PageSpec()

    private fun transcript(
        audience: Audience,
        text: String = SampleWork.correction.correctedText,
        inkLines: Int = 3,
    ): List<Page> {
        val ink = SampleWork.ink(inkLines)
        return composer.compose(
            SampleWork.correction.copy(correctedText = text), SampleWork.meta, audience,
            ink, SampleWork.bounds(ink), SampleWork.summary, setOf('q', 'z'),
        )
    }

    private fun cleanPages() = CleanPageComposer(measurer).compose(
        HandwritingLayouter().layout(SampleWork.correction.correctedText, SampleWork.glyphs, spec, 1),
        spec, SampleWork.meta,
    )

    private fun texts(pages: List<Page>) = pages.flatMap { it.ops }.filterIsInstance<Draw.Text>()
    private fun allText(pages: List<Page>) = texts(pages).joinToString("\n") { it.text }

    private fun assertOnPage(pages: List<Page>) {
        for (page in pages) for (op in page.ops) {
            val points = when (op) {
                is Draw.Text -> listOf(
                    op.x to op.baseline - op.style.size,
                    op.x + measurer.width(op.text, op.style) to op.baseline + op.style.size * 0.3f,
                )
                is Draw.Line -> listOf(op.x1 to op.y1, op.x2 to op.y2)
                is Draw.Ink -> op.ops.map {
                    when (it) {
                        is PathOp.MoveTo -> it.x to it.y
                        is PathOp.LineTo -> it.x to it.y
                        is PathOp.QuadTo -> it.x to it.y
                    }
                }
            }
            for ((x, y) in points) {
                assertTrue("off page: $op", x >= 24f && x <= page.width - 47f && y >= 24f && y <= page.height - 12f)
            }
        }
    }

    @Test fun cleanPageHasHeaderRulesInkAndFooter() {
        val pages = cleanPages()
        assertOnPage(pages)
        val text = allText(pages)
        for (expected in listOf("Asha", "2026-12-30", "My birthday", "Written by Asha with NoteRep", "Page 1 of 1")) {
            assertTrue(expected, expected in text)
        }
        assertEquals(Colours.CREAM, pages[0].background)
        val lines = pages[0].ops.filterIsInstance<Draw.Line>()
        assertEquals(HandwritingLayouter.baselines(spec).size, lines.count { it.dashed })
        assertTrue(pages[0].ops.any { it is Draw.Ink })
    }

    @Test fun childTranscriptIsOnlyTheCorrectedText() {
        val pages = transcript(Audience.CHILD)
        assertOnPage(pages)
        val body = texts(pages).filter { it.style.size == 20f }
        assertEquals(SampleWork.correction.correctedText, body.joinToString(" ") { it.text })
        assertTrue(body.all { it.text.length <= 55 && it.style.letterSpacing > 0f })
        body.zipWithNext { a, b -> assertEquals(32f, b.baseline - a.baseline, 0.01f) }
        val text = allText(pages)
        assertFalse("diagnosis" in text)
        assertFalse("->" in text)
        assertTrue(pages.flatMap { it.ops }.none { it is Draw.Ink })
    }

    @Test fun adultTranscriptHasEverySection() {
        for (audience in listOf(Audience.PARENT, Audience.TEACHER)) {
            val pages = transcript(audience)
            assertOnPage(pages)
            val text = allText(pages)
            for (expected in listOf(
                "Corrected text", "What changed", "wud -> would", "(not written) -> a", "qig -> pig",
                "letter flipped", "sounds-like spelling", "word split across lines", "word split into parts",
                "words joined together", "please check", "Pattern summary", "Words in this piece", "23",
                "Letters filled in", "q, z", "Original writing", DISCLAIMER,
            )) {
                assertTrue("$audience missing $expected", expected in text)
            }
            assertTrue(pages.flatMap { it.ops }.any { it is Draw.Ink })
        }
    }

    @Test fun longTranscriptsFlowOntoNewPagesWithoutLosingWords() {
        val long = List(900) { "word$it" }.joinToString(" ") + " " + "x".repeat(200)
        for (audience in Audience.entries) {
            val pages = transcript(audience, long, inkLines = 40)
            assertTrue("$audience", pages.size > 1)
            assertOnPage(pages)
            val words = texts(pages).filter { Regex("^(word\\d|xx)").containsMatchIn(it.text) }
                .joinToString(" ") { it.text }
            assertEquals(long, words)
            assertTrue("Page ${pages.size} of ${pages.size}" in allText(pages))
        }
    }

    @Test fun veryLongNamesAndTitlesStayOnThePage() {
        val meta = SampleWork.meta.copy(childName = "Aleksandrina ".repeat(12), title = "A very long title ".repeat(12))
        assertOnPage(CleanPageComposer(measurer).compose(emptyList(), spec, meta))
        for (audience in Audience.entries) {
            assertOnPage(composer.compose(SampleWork.correction, meta, audience, null, null, null))
        }
    }

    @Test fun inkAndSummaryAreOptional() {
        val pages = composer.compose(SampleWork.correction, SampleWork.meta, Audience.PARENT, null, null, null)
        val text = allText(pages)
        assertFalse("Original writing" in text)
        assertTrue("Words in this piece" in text && "letter flipped" in text)
    }

    @Test fun writePreviews() {
        writePreview("clean", cleanPages())
        writePreview("transcript_child", transcript(Audience.CHILD))
        writePreview("transcript_parent", transcript(Audience.PARENT))
    }
}
