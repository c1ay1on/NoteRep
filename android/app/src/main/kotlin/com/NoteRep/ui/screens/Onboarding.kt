package com.NoteRep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.NoteRep.BuildConfig
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.Screen
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.ErrorNote
import com.NoteRep.ui.components.OfflineBanner
import com.NoteRep.ui.components.Mascot
import com.NoteRep.ui.components.ScreenColumn
import com.NoteRep.ui.openLink

@Composable
fun WelcomeScreen(vm: AppViewModel) {
    val context = LocalContext.current
    ScreenColumn("Welcome to NoteRep") {
        Mascot()
        vm.message?.let { ErrorNote(it) }
        Text("Who is here today?", style = MaterialTheme.typography.titleLarge)
        BigButton("I'm a child", { vm.go(Screen.Profile) }, Modifier.fillMaxWidth())
        BigButton("I'm a parent", { vm.go(Screen.ParentJoin) }, Modifier.fillMaxWidth(), outlined = true)
        TextButton({ context.openLink(BuildConfig.BACKEND_URL + "teacher") }, Modifier.heightIn(min = 56.dp)) {
            Text("I'm a teacher: open the web dashboard")
        }
        TextButton({ vm.go(Screen.Settings) }, Modifier.heightIn(min = 56.dp)) { Text("Settings and privacy") }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableIntStateOf(8) }
    var classCode by rememberSaveable { mutableStateOf("") }

    ScreenColumn("Tell me about you", onBack = vm::back) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(30) },
            label = { Text("Your first name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("How old are you?", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            BigButton("−", { age = (age - 1).coerceAtLeast(5) }, Modifier.semantics { contentDescription = "Younger" }, outlined = true)
            Text("$age", style = MaterialTheme.typography.headlineLarge)
            BigButton("+", { age = (age + 1).coerceAtMost(14) }, Modifier.semantics { contentDescription = "Older" }, outlined = true)
        }
        OutlinedTextField(
            value = classCode,
            onValueChange = { classCode = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
            label = { Text("Class code (if you have one)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        BigButton("Let's go!", { vm.createProfile(name, age, classCode) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
    }
}

@Composable
fun HomeScreen(vm: AppViewModel, childName: String) {
    val online by vm.online.collectAsState()
    ScreenColumn("Hello, $childName!") {
        if (!online) OfflineBanner()
        Mascot()
        BigButton("Write something", { vm.go(Screen.Pad) }, Modifier.fillMaxWidth())
        BigButton("My work", { vm.go(Screen.Library) }, Modifier.fillMaxWidth(), outlined = true)
        BigButton("Teach NoteRep your letters", { vm.go(Screen.Calibration) }, Modifier.fillMaxWidth(), outlined = true)
        BigButton("Settings", { vm.go(Screen.Settings) }, Modifier.fillMaxWidth(), outlined = true)
    }
}
