package com.NoteRep.fake

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.NoteRep.model.Audience
import com.NoteRep.model.Box
import com.NoteRep.model.Correction
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Stroke
import com.NoteRep.model.WorkMeta
import com.NoteRep.pdf.PdfService
import java.io.OutputStream

/** Stand-in for :pdf. Writes a one-page PDF with the text. */
class FakePdf : PdfService {
    override fun renderCleanPage(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta, out: OutputStream) {
        onePage(spec, out) { canvas ->
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f }
            canvas.drawText("${meta.childName}  ${meta.dateIso}", spec.marginPt, spec.marginPt, text)
            val rule = Paint().apply { color = 0xFF9DB0CC.toInt(); strokeWidth = 0.8f }
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val fallback = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = spec.xHeightPt * 1.8f }
            val page = pages.firstOrNull() ?: return@onePage
            page.baselinesY.forEach { canvas.drawLine(spec.marginPt, it, spec.widthPt - spec.marginPt, it, rule) }
            for (glyph in page.glyphs) {
                val points = glyph.strokes.flatMap { it.points }
                if (points.isEmpty()) continue
                if (glyph.synthetic) {
                    val x = points.minOf { it.first }
                    canvas.drawText(glyph.char.toString(), x, points.maxOf { it.second }, fallback)
                    continue
                }
                for (stroke in glyph.strokes) {
                    val (x0, y0) = stroke.points.firstOrNull() ?: continue
                    val path = Path().apply { moveTo(x0, y0); stroke.points.forEach { lineTo(it.first, it.second) } }
                    canvas.drawPath(path, ink)
                }
            }
        }
    }

    override fun renderTranscript(
        correction: Correction,
        meta: WorkMeta,
        audience: Audience,
        originalInk: List<Stroke>?,
        inkBounds: Box?,
        summary: PatternSummary?,
        out: OutputStream,
    ) {
        val spec = PageSpec()
        val body = buildString {
            appendLine("${meta.childName}  ${meta.dateIso}")
            appendLine()
            appendLine(correction.correctedText)
            if (audience != Audience.CHILD) {
                appendLine()
                appendLine("As written:")
                appendLine(correction.originalText)
                if (summary != null) {
                    appendLine()
                    appendLine("Observations (${summary.wordCount} words):")
                    summary.counts.forEach { (type, count) -> appendLine("${type.name.lowercase().replace('_', ' ')}: $count") }
                }
            }
        }
        onePage(spec, out) { canvas ->
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f }
            val width = (spec.widthPt - 2 * spec.marginPt).toInt()
            canvas.translate(spec.marginPt, spec.marginPt)
            StaticLayout.Builder.obtain(body, 0, body.length, paint, width).build().draw(canvas)
        }
    }

    private fun onePage(spec: PageSpec, out: OutputStream, draw: (Canvas) -> Unit) {
        val document = PdfDocument()
        try {
            val info = PdfDocument.PageInfo.Builder(spec.widthPt.toInt(), spec.heightPt.toInt(), 1).create()
            val page = document.startPage(info)
            draw(page.canvas)
            document.finishPage(page)
            document.writeTo(out)
        } finally {
            document.close()
        }
    }
}
