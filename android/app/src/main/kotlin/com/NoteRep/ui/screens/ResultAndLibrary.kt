package com.NoteRep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.NoteRep.data.SyncState
import com.NoteRep.data.WorkEntity
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.Screen
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.PagePreview
import com.NoteRep.ui.components.ScreenColumn
import com.NoteRep.ui.openPdf
import com.NoteRep.ui.sharePdf
import java.io.File

@Composable
fun ResultScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val result = vm.generated
    ScreenColumn("Look what you wrote!", onBack = vm::back) {
        if (result == null) {
            Text("Your page is saved in My work.")
        } else {
            result.pages.forEach { PagePreview(it, result.spec, result.work.title) }
            BigButton("Open my page", { context.openPdf(File(result.work.cleanPath)) }, Modifier.fillMaxWidth())
            BigButton("Share my page", { context.sharePdf(File(result.work.cleanPath)) }, Modifier.fillMaxWidth(), outlined = true)
        }
        BigButton("Write some more", { vm.replace(Screen.Pad) }, Modifier.fillMaxWidth(), outlined = true)
        BigButton("My work", { vm.replace(Screen.Library) }, Modifier.fillMaxWidth(), outlined = true)
    }
}

@Composable
fun LibraryScreen(vm: AppViewModel) {
    val works by vm.container.works.works.collectAsState(initial = emptyList())
    ScreenColumn("My work", onBack = vm::back) {
        if (works.isEmpty()) Text("Nothing here yet. Your first page will show up here.")
        works.forEach { WorkCard(it) }
    }
}

@Composable
private fun WorkCard(work: WorkEntity) {
    val (icon, status) = when (work.syncState) {
        SyncState.SYNCED -> "✓" to "Saved online"
        SyncState.PENDING -> "⏳" to "Waiting to sync"
        SyncState.FAILED -> "⚠" to "Not synced yet. It will try again."
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(work.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(icon, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = status })
            }
            Text("${work.dateIso} · $status", style = MaterialTheme.typography.bodySmall)
            PdfRow("My page", File(work.cleanPath))
            PdfRow("My words", File(work.childTranscriptPath))
            PdfRow("For grown-ups", File(work.adultTranscriptPath))
        }
    }
}

@Composable
private fun PdfRow(label: String, file: File) {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton(label, { context.openPdf(file) }, Modifier.weight(1f))
        BigButton("Share", { context.sharePdf(file) }, Modifier.semantics { contentDescription = "Share $label" }, outlined = true)
    }
}
