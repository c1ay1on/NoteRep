package com.NoteRep.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.NoteRep.logic.GuideLines
import com.NoteRep.logic.PadMetrics
import com.NoteRep.ui.theme.RuleBlue

private fun DrawScope.rule(y: Float, dashed: Boolean, width: Float) {
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())) else null
    drawLine(RuleBlue, Offset(0f, y), Offset(size.width, y), width, pathEffect = dash)
}

/** Primary-school ruled paper: solid baseline, dashed midline. */
fun DrawScope.ruledPage(scrollPx: Float) {
    val pitch = PadMetrics.PITCH.dp.toPx()
    var line = (scrollPx / pitch).toInt()
    while (line * pitch - scrollPx < size.height) {
        rule(PadMetrics.midlineY(line).dp.toPx() - scrollPx, dashed = true, width = 1.5.dp.toPx())
        rule(PadMetrics.baselineY(line).dp.toPx() - scrollPx, dashed = false, width = 2.5.dp.toPx())
        line++
    }
}

/** The calibration box's four lines: ascender, x-height, baseline, descender. */
fun DrawScope.fourGuides(guidesDp: GuideLines) {
    rule(guidesDp.ascender.dp.toPx(), dashed = false, width = 1.dp.toPx())
    rule(guidesDp.xHeight.dp.toPx(), dashed = true, width = 1.5.dp.toPx())
    rule(guidesDp.baseline.dp.toPx(), dashed = false, width = 3.dp.toPx())
    rule(guidesDp.descender.dp.toPx(), dashed = false, width = 1.dp.toPx())
}
