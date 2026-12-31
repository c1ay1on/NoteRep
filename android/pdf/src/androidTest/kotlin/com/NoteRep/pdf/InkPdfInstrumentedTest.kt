package com.NoteRep.pdf

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.NoteRep.layout.BuiltInAlphabet
import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.model.Audience
import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Token
import com.NoteRep.model.WorkMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.OutputStream

/** Renders all the PDFs for a sample work on a device and opens each one again. */
@RunWith(AndroidJUnit4::class)
class InkPdfInstrumentedTest {
    private val meta = WorkMeta("work-1", "Asha", "2026-12-30", "My birthday")
    private val corrected = "I would ask my Dad to get a pen and make a card."
    private val correction = Correction(
        originalText = "I wud ask my Dad to get pen and mak a card",
        tokens = listOf(
            Token("would", "wud", emptyList(), 0.95f, listOf(EditType.PHONETIC)),
            Token("a", null, emptyList(), 0.6f, listOf(EditType.MISSING_WORD)),
            Token("make", "mak", emptyList(), 0.95f, listOf(EditType.MISSING_LETTER)),
        ),
        correctedText = corrected,
        source = "rules",
    )
    private val summary = PatternSummary(correction.tokens.flatMap { it.editTypes }.associateWith { 1 }, listOf("a"), 13)

    private fun outputDir(): File {
        // With additional test output on, Gradle copies these files back to the computer.
        val path = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val dir = path?.let(::File) ?: InstrumentationRegistry.getInstrumentation().targetContext.externalCacheDir!!
        return dir.apply { mkdirs() }
    }

    private fun render(name: String, write: (OutputStream) -> Unit) {
        val file = File(outputDir(), name)
        file.outputStream().use(write)
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertTrue("$name has no pages", pdf.pageCount >= 1)
            pdf.openPage(0).use { assertEquals(595, it.width) }
        }
    }

    @Test fun bundledFontLoads() {
        assertNotEquals(android.graphics.Typeface.DEFAULT, Fonts.regular)
        assertNotEquals(Fonts.regular, Fonts.semiBold)
    }

    @Test fun writesAllPdfsForASampleWork() {
        val glyphs = GlyphSet(
            "child-1",
            ('a'..'y').filter { it != 'q' }.associateWith { listOf(BuiltInAlphabet.glyph(it)!!) },
        )
        val spec = PageSpec()
        val pages = HandwritingLayouter().layout(corrected, glyphs, spec, 1)
        // Built-in shapes stand in for the raw finger strokes.
        val ink = BuiltInAlphabet.glyph('a')!!.strokes
        val bounds = Box(0f, -1f, 0.64f, 0f)

        render("clean.pdf") { InkPdf.renderCleanPage(pages, spec, meta, it) }
        for (audience in Audience.entries) {
            render("transcript_${audience.name.lowercase()}.pdf") {
                InkPdf.renderTranscript(correction, meta, audience, ink, bounds, summary, it)
            }
        }
    }
}
