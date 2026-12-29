package com.NoteRep.layout

import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.model.PlacedStroke
import java.util.Locale

/** Renders pages as one SVG image, stacked top to bottom. For debugging and tests. */
fun toSvg(pages: List<LaidOutPage>, spec: PageSpec): String {
    val pageGap = 16f
    val height = pages.size * spec.heightPt + (pages.size - 1).coerceAtLeast(0) * pageGap
    val out = StringBuilder()
    out.append(
        "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${f(spec.widthPt)}\" height=\"${f(height)}\" " +
            "viewBox=\"0 0 ${f(spec.widthPt)} ${f(height)}\">\n",
    )
    pages.forEachIndexed { i, page ->
        out.append("<g transform=\"translate(0 ${f(i * (spec.heightPt + pageGap))})\">\n")
        out.append("<rect width=\"${f(spec.widthPt)}\" height=\"${f(spec.heightPt)}\" fill=\"#FFF9EC\"/>\n")
        for (baseline in page.baselinesY) {
            fun rule(y: Float, colour: String, extra: String) {
                out.append(
                    "<line x1=\"${f(spec.marginPt)}\" x2=\"${f(spec.widthPt - spec.marginPt)}\" " +
                        "y1=\"${f(y)}\" y2=\"${f(y)}\" stroke=\"$colour\" $extra/>\n",
                )
            }
            rule(baseline - 1.6f * spec.xHeightPt, "#CFE0F5", "stroke-width=\"0.5\"")
            rule(baseline - spec.xHeightPt, "#9DBBE3", "stroke-width=\"0.5\" stroke-dasharray=\"4 3\"")
            rule(baseline, "#4A78C2", "stroke-width=\"0.8\"")
        }
        for (glyph in page.glyphs) {
            val name = if (glyph.char.code < 128) "&#${glyph.char.code};" else glyph.char.toString()
            out.append("<g data-char=\"$name\" data-synthetic=\"${glyph.synthetic}\">")
            for (stroke in glyph.strokes) appendStroke(out, stroke)
            out.append("</g>\n")
        }
        out.append("</g>\n")
    }
    return out.append("</svg>\n").toString()
}

private fun appendStroke(out: StringBuilder, stroke: PlacedStroke) {
    val ops = smoothPath(stroke.points)
    if (ops.isEmpty()) return
    if (ops.size == 1) {
        val dot = ops[0] as PathOp.MoveTo
        out.append("<circle cx=\"${f(dot.x)}\" cy=\"${f(dot.y)}\" r=\"${f(PEN_WIDTH_PT / 2)}\" fill=\"#2B2B2B\"/>")
        return
    }
    out.append("<path d=\"")
    for (op in ops) {
        when (op) {
            is PathOp.MoveTo -> out.append("M${f(op.x)} ${f(op.y)}")
            is PathOp.LineTo -> out.append("L${f(op.x)} ${f(op.y)}")
            is PathOp.QuadTo -> out.append("Q${f(op.cx)} ${f(op.cy)} ${f(op.x)} ${f(op.y)}")
        }
    }
    out.append("\" fill=\"none\" stroke=\"#2B2B2B\" stroke-width=\"$PEN_WIDTH_PT\" ")
    out.append("stroke-linecap=\"round\" stroke-linejoin=\"round\"/>")
}

private fun f(v: Float) = String.format(Locale.ROOT, "%.2f", v)
