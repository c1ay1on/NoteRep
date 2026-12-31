package com.NoteRep.pdf

import com.NoteRep.engine.RuleIntentEngine
import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.model.Audience
import com.NoteRep.model.Box
import com.NoteRep.model.EngineInput
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.RecognizedLine
import com.NoteRep.model.RecognizedWord
import com.NoteRep.model.PageSpec
import com.NoteRep.model.Stroke
import com.NoteRep.model.WorkMeta
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The app's recorded sample page (45 words) through engine -> layout -> the three PDF page compositions on
 * the JVM. Recognition is replayed from the recording. The Android PDF writer itself is covered by the
 * app's instrumented EndToEndTest; this test checks correctness and gives a timing budget.
 */
class PipelineTimingTest {
    private val root = Json.parseToJsonElement(File("../app/src/androidTest/assets/sample_ink.json").readText()).jsonObject
    private val strokes = Json.decodeFromJsonElement(ListSerializer(Stroke.serializer()), root.getValue("strokes"))
    private val glyphs = Json.decodeFromJsonElement(GlyphSet.serializer(), root.getValue("glyphs"))
    private val expected = root.getValue("expected").jsonPrimitive.content

    /** What ML Kit would return: one candidate per line, and words with their stroke boxes. */
    private fun recognised(): List<RecognizedLine> {
        val words = root.getValue("words").jsonArray.map { it.jsonObject }
        return words.groupBy { it.getValue("line").jsonPrimitive.int }.map { (line, ws) ->
            val recognised = ws.map { w ->
                val first = w.getValue("firstStroke").jsonPrimitive.int
                val count = w.getValue("strokeCount").jsonPrimitive.int
                val points = strokes.subList(first, first + count).flatMap { it.points }
                RecognizedWord(
                    w.getValue("text").jsonPrimitive.content,
                    (first until first + count).toList(),
                    Box(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y }),
                    line,
                )
            }
            RecognizedLine(line, listOf(recognised.joinToString(" ") { it.text }), recognised)
        }
    }

    @Test fun samplePageGoesThroughEveryStageWellInsideTheBudget() {
        val engine = RuleIntentEngine().apply { warmUp() } // the app warms up at start
        val measurer = TtfMeasurer()
        val spec = PageSpec()
        val meta = WorkMeta("e2e", "Asha", "2026-12-30", "My birthday")
        val summary = PatternSummary(emptyMap(), emptyList(), 45)
        val times = (1..5).map {
            val start = System.nanoTime()
            val correction = engine.correct(EngineInput(recognised(), childAge = 8))
            val pages = HandwritingLayouter().layout(correction.correctedText, glyphs, spec, 7L)
            val clean = CleanPageComposer(measurer).compose(pages, spec, meta)
            val child = TranscriptComposer(measurer).compose(correction, meta, Audience.CHILD, strokes, null, summary, emptySet())
            val adult = TranscriptComposer(measurer).compose(correction, meta, Audience.TEACHER, strokes, null, summary, emptySet())
            val ms = (System.nanoTime() - start) / 1_000_000
            assertEquals(expected, correction.correctedText)
            assertTrue(clean.isNotEmpty() && child.isNotEmpty() && adult.isNotEmpty())
            // The clean page is mostly ink, the adult transcript has the original ink and a change table.
            assertTrue(clean.sumOf { p -> p.ops.count { it is Draw.Ink } } > 10)
            assertTrue(adult.sumOf { it.ops.size } > 10)
            // The child transcript is short (a heading and a few big lines), so check it carries every word.
            val childWords = child.flatMap { p -> p.ops.filterIsInstance<Draw.Text>() }.joinToString(" ") { it.text }
                .split(' ').filter { it.isNotBlank() }.toSet()
            assertTrue(expected.split(' ').all { it in childWords })
            ms
        }
        val median = times.sorted()[times.size / 2]
        println("sample page (45 words): engine + layout + 3 PDF compositions, median ${median} ms, runs $times")
        // A mid-range phone is roughly 3-5x slower than this JVM; recognition and PDF writing add about 1 s.
        assertTrue("too slow: $median ms", median < 400)
    }
}
