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

/**
 * Same signatures as InkPdf in :pdf, as an interface so the app can run without it.
 * When :pdf is merged, add a PdfService that forwards to InkPdf and use it in AppContainer.
 */
interface PdfService {
    fun renderCleanPage(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta, out: OutputStream)

    fun renderTranscript(
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        originalInk: List<Stroke>?,
        inkBounds: Box?,
        summary: PatternSummary?,
        out: OutputStream,
    )
}
