package com.NoteRep.pdf

import com.NoteRep.layout.PEN_WIDTH_PT
import com.NoteRep.layout.smoothPath
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.model.WorkMeta

internal class CleanPageComposer(private val measurer: TextMeasurer) {

    fun compose(pages: List<LaidOutPage>, spec: PageSpec, meta: WorkMeta): List<Page> {
        // A PDF needs at least one page.
        val source = pages.ifEmpty { listOf(LaidOutPage(0, emptyList(), emptyList())) }
        return source.mapIndexed { index, laidOut ->
            Page(spec.widthPt, spec.heightPt).also {
                header(it, spec, meta)
                ruledLines(it, spec, laidOut.baselinesY)
                for (glyph in laidOut.glyphs) {
                    for (stroke in glyph.strokes) {
                        val ops = smoothPath(stroke.points)
                        if (ops.isNotEmpty()) it.ops += Draw.Ink(ops, Colours.GRAPHITE, PEN_WIDTH_PT)
                    }
                }
                footer(it, spec, meta, index + 1, source.size)
            }
        }
    }

    private fun header(page: Page, spec: PageSpec, meta: WorkMeta) {
        val left = spec.marginPt
        val right = spec.widthPt - spec.marginPt
        val width = right - left
        val date = measurer.fit(meta.dateIso, TextStyle(12f, colour = Colours.MUTED), width / 3)
        val dateWidth = measurer.width(meta.dateIso, date)
        val name = measurer.fit(meta.childName, TextStyle(18f, bold = true), width - dateWidth - 16f)
        val title = measurer.fit(meta.title, TextStyle(14f, colour = Colours.HEADING), width)

        page.ops += Draw.Text(meta.childName, left, spec.marginPt + 18f, name)
        page.ops += Draw.Text(meta.dateIso, right - dateWidth, spec.marginPt + 18f, date)
        page.ops += Draw.Text(meta.title, left, spec.marginPt + 40f, title)
        val y = spec.marginPt + spec.headerPt - 14f
        page.ops += Draw.Line(left, y, right, y, Colours.DIVIDER, 0.8f)
    }

    private fun ruledLines(page: Page, spec: PageSpec, baselines: List<Float>) {
        val left = spec.marginPt
        val right = spec.widthPt - spec.marginPt
        for (y in baselines) {
            val top = y - 1.6f * spec.xHeightPt
            val mid = y - spec.xHeightPt
            page.ops += Draw.Line(left, top, right, top, Colours.TOPLINE, 0.5f)
            page.ops += Draw.Line(left, mid, right, mid, Colours.MIDLINE, 0.6f, dashed = true)
            page.ops += Draw.Line(left, y, right, y, Colours.BASELINE, 0.8f)
        }
    }

    private fun footer(page: Page, spec: PageSpec, meta: WorkMeta, number: Int, total: Int) {
        val width = spec.widthPt - 2 * spec.marginPt
        val y = spec.heightPt - spec.marginPt / 2
        val base = TextStyle(9f, colour = Colours.MUTED)
        val count = "Page $number of $total"
        val countWidth = measurer.width(count, base)
        val written = "Written by ${meta.childName} with NoteRep"
        page.ops += Draw.Text(written, spec.marginPt, y, measurer.fit(written, base, width - countWidth - 16f))
        page.ops += Draw.Text(count, spec.widthPt - spec.marginPt - countWidth, y, base)
    }
}
