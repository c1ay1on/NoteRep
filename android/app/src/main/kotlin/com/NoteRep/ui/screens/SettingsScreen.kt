package com.NoteRep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.NoteRep.data.Settings
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.CalibrationViewModel
import com.NoteRep.ui.Screen
import com.NoteRep.ui.components.ErrorNote
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.ScreenColumn
import kotlinx.coroutines.launch

private const val PRIVACY = "Your writing and your letters are stored on this phone. When you are online, finished " +
    "pages are sent to NoteRep so your parents and teacher can see them. If Smart help is on, the words " +
    "NoteRep read are also sent to be checked. Google's ML Kit downloads its reading model once and reads " +
    "your handwriting on the phone. NoteRep does not diagnose anything: it only notes what it observes."

@Composable
fun SettingsScreen(vm: AppViewModel, settings: Settings, calibration: CalibrationViewModel = viewModel()) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmRedo by rememberSaveable { mutableStateOf(false) }
    var showLicence by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun update(change: (Settings) -> Settings) {
        scope.launch { vm.container.settings.update(change) }
    }

    ScreenColumn("Settings", onBack = vm::back) {
        if (settings.localChildId != null) {
            settings.familyCode?.let { Text("Family code for parents: $it", style = MaterialTheme.typography.titleMedium) }
            BigButton("Teach my letters again", { confirmRedo = true }, Modifier.fillMaxWidth(), outlined = true)
        }
        Toggle("Read aloud to me", settings.readAloud) { on -> update { it.copy(readAloud = on) } }
        Toggle("Smart help (online)", settings.smartHelp) { on -> update { it.copy(smartHelp = on) } }
        Text("Privacy", style = MaterialTheme.typography.titleLarge)
        Text(PRIVACY)
        TextButton({ showLicence = true }, Modifier.heightIn(min = 56.dp)) { Text("Font licence (Lexend)") }
        vm.message?.let { ErrorNote(it) }
        BigButton("Delete all my data", { confirmDelete = true }, Modifier.fillMaxWidth(), outlined = true)
    }

    if (confirmRedo) {
        Confirm("Start your letters again?", "Your saved letters will be replaced.", "Start again", { confirmRedo = false }) {
            scope.launch {
                calibration.startAgain()
                vm.go(Screen.Calibration)
            }
        }
    }
    if (confirmDelete) {
        Confirm(
            "Delete all your data?",
            "Your letters, writing and pages on this phone will be gone. Pages you shared online are removed too, if you're online.",
            "Delete",
            { confirmDelete = false },
            vm::deleteEverything,
        )
    }
    if (showLicence) {
        val text = remember { context.assets.open("licenses/Lexend-OFL.txt").bufferedReader().use { it.readText() } }
        AlertDialog(
            onDismissRequest = { showLicence = false },
            confirmButton = { TextButton({ showLicence = false }) { Text("Close") } },
            title = { Text("Lexend font licence") },
            text = { androidx.compose.foundation.lazy.LazyColumn { item { Text(text, style = MaterialTheme.typography.bodySmall) } } },
        )
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun Confirm(title: String, body: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton({ onClose(); onConfirm() }, Modifier.heightIn(min = 56.dp)) { Text(action) }
        },
        dismissButton = { TextButton(onClose, Modifier.heightIn(min = 56.dp)) { Text("Not now") } },
    )
}
