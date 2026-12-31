package com.NoteRep

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.NoteRep.engine.RuleIntentEngine
import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.logic.ConfirmResult
import com.NoteRep.logic.boundsOf
import com.NoteRep.model.Audience
import com.NoteRep.model.EngineInput
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.PageSpec
import com.NoteRep.model.Stroke
import com.NoteRep.model.WorkMeta
import com.NoteRep.pdf.InkPdf
import com.NoteRep.recognition.HandwritingRecognizer
import com.NoteRep.recognition.PageRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The recorded sample page (45 words, androidTest/assets/sample_ink.json) through the app's real pipeline:
 * PageRecognizer -> RuleIntentEngine -> HandwritingLayouter -> InkPdf, writing the three PDFs with Android's
 * PdfDocument. Only the ML Kit call is replayed from the recording, so the test runs offline on any emulator.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTest {

    /**
     * Answers like ML Kit would, from the recording. Each sample point's `t` is
     * `line * 1_000_000 + word * 10_000 + point`, so the words behind any group of strokes are known.
     */
    private class ReplayRecognizer(private val wordText: Map<Pair<Int, Int>, String>) : HandwritingRecognizer {
        override suspend fun prepare() = Unit
        override suspend fun recognize(strokes: List<Stroke>, preContext: String, areaWidth: Float, areaHeight: Float): List<String> {
            val keys = strokes.mapNotNull { it.points.firstOrNull()?.t }
                .map { t -> (t / 1_000_000).toInt() to ((t % 1_000_000) / 10_000).toInt() }
                .distinct()
            return listOf(keys.mapNotNull { wordText[it] }.joinToString(" "))
        }
    }

    @Test fun samplePageMakesThreeNonEmptyPdfs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val root = Json.parseToJsonElement(assets.open("sample_ink.json").bufferedReader().use { it.readText() }).jsonObject
        val strokes = Json.decodeFromJsonElement(ListSerializer(Stroke.serializer()), root.getValue("strokes"))
        val glyphs = Json.decodeFromJsonElement(GlyphSet.serializer(), root.getValue("glyphs"))
        val expected = root.getValue("expected").jsonPrimitive.content
        val padWidth = root.getValue("padWidth").jsonPrimitive.content.toFloat()

        // Word index within its line, as encoded in the recording.
        val wordText = root.getValue("words").jsonArray.map { it.jsonObject }
            .groupBy { it.getValue("line").jsonPrimitive.int }
            .flatMap { (line, words) -> words.mapIndexed { i, w -> (line to i) to w.getValue("text").jsonPrimitive.content } }
            .toMap()

        val engine = RuleIntentEngine()
        withContext(Dispatchers.Default) { engine.warmUp() } // the app warms up at start
        val folder = File(context.cacheDir, "e2e").apply { deleteRecursively(); mkdirs() }
        val files = listOf("clean.pdf", "transcript_child.pdf", "transcript_adult.pdf").map { File(folder, it) }

        val start = System.nanoTime()
        val lines = PageRecognizer(ReplayRecognizer(wordText)).recognize(strokes, padWidth)
        val correction = withContext(Dispatchers.Default) { engine.infer(EngineInput(lines, childAge = 8)) }
        withContext(Dispatchers.Default) {
            val spec = PageSpec()
            val meta = WorkMeta("e2e", "Asha", "2026-12-31", ConfirmResult.title(correction.correctedText))
            val summary = ConfirmResult.summarise(correction)
            val pages = HandwritingLayouter().layout(correction.correctedText, glyphs, spec, 7L)
            files[0].outputStream().use { InkPdf.renderCleanPage(pages, spec, meta, it) }
            files[1].outputStream().use { InkPdf.renderTranscript(correction, meta, Audience.CHILD, strokes, boundsOf(strokes), summary, it) }
            files[2].outputStream().use { InkPdf.renderTranscript(correction, meta, Audience.TEACHER, strokes, boundsOf(strokes), summary, it) }
        }
        val ms = (System.nanoTime() - start) / 1_000_000
        Log.i("NoteRepE2E", "sample page (45 words): recognition (replayed) + engine + layout + 3 PDFs in $ms ms")

        assertEquals(expected, correction.correctedText)
        for (file in files) {
            assertTrue("${file.name} missing", file.exists())
            assertTrue("${file.name} too small: ${file.length()} bytes", file.length() > 1_000)
            assertEquals("${file.name} is not a PDF", "%PDF", file.inputStream().use { String(it.readNBytesCompat(4)) })
        }
        // Budget for the whole pipeline on a phone is 3 s; replayed recognition leaves room for ML Kit.
        assertTrue("too slow: $ms ms", ms < 3_000)
    }

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val out = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(out, read, n - read)
            if (r < 0) break
            read += r
        }
        return out.copyOf(read)
    }
}
