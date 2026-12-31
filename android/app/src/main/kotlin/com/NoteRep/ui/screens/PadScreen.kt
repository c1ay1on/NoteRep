package com.NoteRep.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.NoteRep.logic.PadMetrics
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.components.ErrorNote
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.InkPad
import com.NoteRep.ui.components.ruledPage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PadScreen(vm: AppViewModel) {
    var erasing by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("← Back", vm::back, outlined = true)
            BigButton("Undo", vm::undo, enabled = vm.canUndo, outlined = true)
            BigButton(
                if (erasing) "Eraser: on" else "Eraser",
                { erasing = !erasing },
                Modifier.semantics { contentDescription = if (erasing) "Eraser is on. Tap a line to remove it." else "Eraser" },
                outlined = !erasing,
            )
            BigButton("Clear", vm::clearPad, enabled = vm.strokes.isNotEmpty(), outlined = true)
            // Buttons as well as two fingers, for anyone who finds the gesture hard.
            BigButton("↑", { vm.scrollBy(-PadMetrics.PITCH) }, Modifier.semantics { contentDescription = "Scroll up one line" }, outlined = true)
            BigButton("↓", { vm.scrollBy(PadMetrics.PITCH) }, Modifier.semantics { contentDescription = "Scroll down one line" }, outlined = true)
            BigButton("Done", vm::done, enabled = vm.busy == null)
        }
        vm.message?.let {
            Box(Modifier.padding(horizontal = 16.dp)) { ErrorNote(it) }
        }
        InkPad(
            strokes = vm.strokes,
            onStroke = vm::addStroke,
            description = "Writing page. Write with one finger. Scroll with two fingers.",
            modifier = Modifier.fillMaxWidth().weight(1f),
            scrollY = vm.scrollY,
            onScroll = vm::scrollBy,
            onTap = if (erasing) vm::eraseAt else null,
            onSize = vm::setPadSize,
            background = { ruledPage(it) },
        )
    }
}
