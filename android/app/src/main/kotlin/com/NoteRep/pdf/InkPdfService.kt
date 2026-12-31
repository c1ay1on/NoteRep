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

/** Forwards to [InkPdf] in the :pdf module. */
object InkPdfService : PdfService {
    override fun renderCleanPage(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta, out: OutputStream) =
        InkPdf.renderCleanPage(pages, spec, meta, out)

    override fun renderTranscript(
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        originalInk: List<Stroke>?,
        inkBounds: Box?,
        summary: PatternSummary?,
        out: OutputStream,
    ) = InkPdf.renderTranscript(correction, meta, audience, originalInk, inkBounds, summary, out)
}
