package com.NoteRep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.NoteRep.net.RemoteWork
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.Screen
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.ScreenColumn
import com.NoteRep.ui.openPdf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

private const val OFFLINE = "I couldn't reach NoteRep online. Check your internet and try again."

@Composable
fun ParentJoinScreen(vm: AppViewModel) {
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ScreenColumn("For parents", onBack = vm::back) {
        Text("Enter the family code. You can find it in Settings on your child's phone.")
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.trim().take(20) },
            label = { Text("Family code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        BigButton(
            if (busy) "Joining…" else "Join",
            {
                busy = true
                error = null
                scope.launch {
                    try {
                        vm.container.backend.joinParent(code)
                        vm.resetTo(Screen.ParentList)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = "That didn't work. Check the code and your internet."
                    } finally {
                        busy = false
                    }
                }
            },
            Modifier.fillMaxWidth(),
            enabled = code.isNotEmpty() && !busy,
        )
    }
}

/** Read-only list of the child's works. */
@Composable
fun ParentListScreen(vm: AppViewModel, childName: String) {
    var works by remember { mutableStateOf<List<RemoteWork>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(attempt) {
        error = null
        try {
            works = vm.container.backend.parentWorks()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = OFFLINE
        }
    }

    fun open(id: String, kind: String) {
        scope.launch {
            error = null
            try {
                val target = File(context.cacheDir, "downloads/${id.filter { it.isLetterOrDigit() || it == '-' }}_$kind.pdf")
                context.openPdf(vm.container.backend.downloadPdf(id, kind, target))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = OFFLINE
            }
        }
    }

    ScreenColumn("$childName's work") {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val list = works
        when {
            list == null && error == null -> CircularProgressIndicator()
            list != null && list.isEmpty() -> Text("No work has been shared yet.")
        }
        list?.forEach { work ->
            val id = work.key ?: return@forEach
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(work.title ?: "Writing", style = MaterialTheme.typography.titleMedium)
                    Text((work.dateIso ?: work.createdAt).orEmpty())
                    BigButton("Clean page", { open(id, "clean") }, Modifier.fillMaxWidth())
                    BigButton("Transcript", { open(id, "transcript_adult") }, Modifier.fillMaxWidth(), outlined = true)
                }
            }
        }
        BigButton("Refresh", { attempt++ }, Modifier.fillMaxWidth(), outlined = true)
        BigButton("Settings", { vm.go(Screen.Settings) }, Modifier.fillMaxWidth(), outlined = true)
    }
}
