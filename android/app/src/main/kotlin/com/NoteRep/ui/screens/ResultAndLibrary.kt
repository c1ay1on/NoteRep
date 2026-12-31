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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.NoteRep.data.SyncState
import com.NoteRep.data.WorkEntity
import com.NoteRep.net.RemoteComment
import com.NoteRep.ui.components.FriendlyLoading
import com.NoteRep.ui.components.EmptyState
import com.NoteRep.ui.components.OfflineBanner
import com.NoteRep.ui.components.TeacherNote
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
        BigButton("Write some more", vm::back, Modifier.fillMaxWidth(), outlined = true)
        BigButton("My work", { vm.replace(Screen.Library) }, Modifier.fillMaxWidth(), outlined = true)
    }
}

@Composable
fun LibraryScreen(vm: AppViewModel) {
    val works by vm.container.works.works.collectAsState(initial = null)
    val online by vm.online.collectAsState()
    // Fetch teacher comments when the screen opens and whenever the phone comes back online.
    LaunchedEffect(online) { if (online) vm.refreshLibrary() }
    ScreenColumn("My work", onBack = vm::back) {
        if (!online) {
            OfflineBanner("You're offline. Your pages are safe on this phone. Teacher notes show up when you're online.")
        } else if (vm.libraryOffline && works.orEmpty().any { it.syncState == SyncState.SYNCED }) {
            OfflineBanner("I couldn't fetch your teacher's notes just now. I'll try again next time.")
        }
        val list = works
        when {
            list == null -> FriendlyLoading("Finding your pages…")
            list.isEmpty() -> EmptyState("Nothing here yet", "Write your first page and it will live here.")
            else -> list.forEach { work -> WorkCard(work, work.remoteId?.let { vm.comments[it] }.orEmpty()) }
        }
    }
}

@Composable
private fun WorkCard(work: WorkEntity, comments: List<RemoteComment>) {
    val (icon, status) = when (work.syncState) {
        SyncState.SYNCED -> "✓" to "Shared with your grown-ups"
        SyncState.PENDING -> "⏳" to "Waiting to send"
        SyncState.FAILED -> "☁" to "Not sent yet. I'll try again."
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(work.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(icon, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics { }) // the status line below already says it
            }
            Text("${work.dateIso} · $status", style = MaterialTheme.typography.bodySmall)
            PdfRow("My page", File(work.cleanPath))
            PdfRow("My words", File(work.childTranscriptPath))
            PdfRow("For grown-ups", File(work.adultTranscriptPath))
            comments.filter { it.text.isNotBlank() }.forEach { TeacherNote(it.teacherName, it.text) }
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
