package com.NoteRep.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.NoteRep.model.LaidOutPage
import com.NoteRep.model.PageSpec
import com.NoteRep.ui.theme.Ink
import com.NoteRep.ui.theme.RuleBlue

/** The clean page, drawn from the layout data. */
@Composable
fun PagePreview(page: LaidOutPage, spec: PageSpec, text: String) {
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(spec.widthPt / spec.heightPt)
            .background(Color.White).border(1.dp, RuleBlue)
            .semantics { contentDescription = "Your clean page. It says: $text" },
    ) {
        val factor = size.width / spec.widthPt
        scale(factor, factor, pivot = Offset.Zero) {
            page.baselinesY.forEach {
                drawLine(RuleBlue, Offset(spec.marginPt, it), Offset(spec.widthPt - spec.marginPt, it), 0.8f)
            }
            val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = spec.xHeightPt * 1.8f; color = 0xFF14213D.toInt() }
            for (glyph in page.glyphs) {
                val points = glyph.strokes.flatMap { it.points }
                if (points.isEmpty()) continue
                if (glyph.synthetic) {
                    drawIntoCanvas {
                        it.nativeCanvas.drawText(glyph.char.toString(), points.minOf { p -> p.first }, points.maxOf { p -> p.second }, letters)
                    }
                    continue
                }
                for (stroke in glyph.strokes) {
                    val (x0, y0) = stroke.points.firstOrNull() ?: continue
                    if (stroke.points.size == 1) {
                        drawCircle(Ink, 1.2f, Offset(x0, y0))
                        continue
                    }
                    val path = Path().apply {
                        moveTo(x0, y0)
                        stroke.points.forEach { lineTo(it.first, it.second) }
                    }
                    drawPath(path, Ink, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
