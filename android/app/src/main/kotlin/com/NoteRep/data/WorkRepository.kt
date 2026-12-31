package com.NoteRep.data

import android.content.Context
import com.NoteRep.logic.ConfirmResult
import com.NoteRep.logic.boundsOf
import com.NoteRep.model.Audience
import com.NoteRep.model.Correction
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageLayouter
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Stroke
import com.NoteRep.model.WorkMeta
import com.NoteRep.pdf.PdfService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID

class GeneratedWork(val work: WorkEntity, val pages: List<LaidOutPage>, val spec: PageSpec)

class WorkRepository(
    private val context: Context,
    private val dao: NoteRepDao,
    private val layouter: PageLayouter,
    private val pdf: PdfService,
) {
    val works: Flow<List<WorkEntity>> = dao.works()

    suspend fun saveInk(strokes: List<Stroke>) {
        dao.saveInkSession(InkSessionEntity(createdAt = System.currentTimeMillis(), strokesJson = encodeStrokes(strokes)))
    }

    /** Lays out the confirmed text, writes the three PDFs and records the work. */
    suspend fun generate(correction: Correction, glyphs: GlyphSet, strokes: List<Stroke>, childName: String): GeneratedWork =
        withContext(Dispatchers.Default) {
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val meta = WorkMeta(id, childName, LocalDate.now().toString(), ConfirmResult.title(correction.correctedText))
            val spec = PageSpec()
            val pages = layouter.layout(correction.correctedText, glyphs, spec, seed = now)
            val summary = ConfirmResult.summarise(correction)
            val bounds = boundsOf(strokes)

            val folder = File(context.filesDir, "works/$id").apply { mkdirs() }
            val clean = File(folder, "clean.pdf")
            val child = File(folder, "transcript_child.pdf")
            val adult = File(folder, "transcript_adult.pdf")
            write(clean) { pdf.renderCleanPage(pages, spec, meta, it) }
            write(child) { pdf.renderTranscript(correction, meta, Audience.CHILD, strokes, bounds, summary, it) }
            write(adult) { pdf.renderTranscript(correction, meta, Audience.TEACHER, strokes, bounds, summary, it) }

            val work = WorkEntity(
                workId = id,
                childName = childName,
                dateIso = meta.dateIso,
                createdAt = now,
                title = meta.title,
                correctionJson = Json.encodeToString(Correction.serializer(), correction),
                strokesJson = encodeStrokes(strokes),
                // Sent to the backend as is, so it uses snake_case like the rest of the API.
                summaryJson = com.NoteRep.net.ApiJson.encodeToString(PatternSummary.serializer(), summary),
                cleanPath = clean.absolutePath,
                childTranscriptPath = child.absolutePath,
                adultTranscriptPath = adult.absolutePath,
            )
            dao.saveWork(work)
            GeneratedWork(work, pages, spec)
        }

    fun deleteFiles() {
        File(context.filesDir, "works").deleteRecursively()
        File(context.cacheDir, "downloads").deleteRecursively()
    }

    // Drawing the PDF is CPU work, so it stays on Dispatchers.Default; the small file write rides along.
    private fun write(file: File, render: (OutputStream) -> Unit) {
        file.outputStream().buffered().use(render)
    }

    private fun encodeStrokes(strokes: List<Stroke>) = Json.encodeToString(ListSerializer(Stroke.serializer()), strokes)
}
