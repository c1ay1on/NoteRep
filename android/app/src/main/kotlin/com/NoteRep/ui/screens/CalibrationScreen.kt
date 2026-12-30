package com.NoteRep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.NoteRep.logic.GuideLines
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.CalibrationViewModel
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.InkPad
import com.NoteRep.ui.components.Mascot
import com.NoteRep.ui.components.ScreenColumn
import com.NoteRep.ui.components.fourGuides
import com.NoteRep.ui.theme.RuleBlue

private const val BOX_HEIGHT_DP = 300f

@Composable
fun CalibrationScreen(vm: AppViewModel, readAloud: Boolean, calibration: CalibrationViewModel = viewModel()) {
    LaunchedEffect(Unit) { calibration.load() }
    val index = calibration.index ?: return
    val step = calibration.step
    val guides = remember { GuideLines.forBox(BOX_HEIGHT_DP) }

    LaunchedEffect(index, readAloud) {
        if (readAloud && step != null) vm.container.speaker.say(step.prompt)
    }

    ScreenColumn("Teach NoteRep your letters", onBack = vm::back) {
        LinearProgressIndicator(progress = { index / calibration.total.toFloat() }, Modifier.fillMaxWidth().height(12.dp))
        Text("${minOf(index + 1, calibration.total)} of ${calibration.total}")

        if (step == null) {
            Mascot()
            Text("All done. Thank you for teaching me!", style = MaterialTheme.typography.titleLarge)
            BigButton("Finish", vm::back, Modifier.fillMaxWidth())
            BigButton("Go back one", calibration::previous, Modifier.fillMaxWidth(), outlined = true)
            return@ScreenColumn
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mascot(size = 72.dp)
            Text(step.prompt, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        Text(step.char.toString(), style = MaterialTheme.typography.headlineLarge)
        InkPad(
            strokes = calibration.strokes,
            onStroke = calibration::add,
            description = "Writing box. ${step.prompt}",
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(BOX_HEIGHT_DP.dp)
                .background(Color.White).border(2.dp, RuleBlue),
            background = { fourGuides(guides) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Hear it", { vm.container.speaker.say(step.prompt) }, Modifier.weight(1f), outlined = true)
            BigButton("Rub out", calibration::clear, Modifier.weight(1f), enabled = calibration.strokes.isNotEmpty(), outlined = true)
        }
        BigButton("Next", { calibration.save(guides) }, Modifier.fillMaxWidth(), enabled = calibration.strokes.isNotEmpty())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Go back one", calibration::previous, Modifier.weight(1f), enabled = index > 0, outlined = true)
            BigButton("Skip", calibration::skip, Modifier.weight(1f), outlined = true)
        }
        BigButton("Stop for now", vm::back, Modifier.fillMaxWidth(), outlined = true)
    }
}
