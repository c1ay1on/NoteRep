package com.NoteRep.pdf

import com.NoteRep.model.Audience
import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Stroke
import com.NoteRep.model.WorkMeta
import java.io.OutputStream

object InkPdf {
    // The contract's renderTranscript is not given the laid-out glyphs, so remember which
    // characters were synthetic when the clean page for a work was rendered.
    private val syntheticByWork = object : LinkedHashMap<String, Set<Char>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Set<Char>>) = size > 32
    }

    fun renderCleanPage(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta, out: OutputStream) {
        val synthetic = pages.flatMap { it.glyphs }.filter { it.synthetic }.map { it.char }.toSet()
        synchronized(syntheticByWork) { syntheticByWork[meta.workId] = synthetic }
        AndroidPdfWriter.write(CleanPageComposer(AndroidTextMeasurer).compose(pages, spec, meta), out)
    }

    /**
     * The PARENT and TEACHER transcripts also list the letters that were filled in, if
     * [renderCleanPage] was called for the same workId earlier in this process.
     */
    fun renderTranscript(
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        originalInk: List<Stroke>?,
        inkBounds: Box?,
        summary: PatternSummary?,
        out: OutputStream,
    ) {
        val synthetic = synchronized(syntheticByWork) { syntheticByWork[meta.workId] }.orEmpty()
        val pages = TranscriptComposer(AndroidTextMeasurer)
            .compose(correction, meta, audience, originalInk, inkBounds, summary, synthetic)
        AndroidPdfWriter.write(pages, out)
    }
}
