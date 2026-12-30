package com.NoteRep

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.Screen
import com.NoteRep.ui.screens.CalibrationScreen
import com.NoteRep.ui.screens.ConfirmScreen
import com.NoteRep.ui.screens.HomeScreen
import com.NoteRep.ui.screens.LibraryScreen
import com.NoteRep.ui.screens.PadScreen
import com.NoteRep.ui.screens.ParentJoinScreen
import com.NoteRep.ui.screens.ParentListScreen
import com.NoteRep.ui.screens.ProfileScreen
import com.NoteRep.ui.screens.ResultScreen
import com.NoteRep.ui.screens.SettingsScreen
import com.NoteRep.ui.screens.WelcomeScreen
import com.NoteRep.ui.theme.NoteRepTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NoteRepTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App(viewModel)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as NoteRepApp).container.speaker.stop()
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val settings by vm.settings.collectAsState()
    val current = settings ?: return
    BackHandler(enabled = vm.canGoBack) { vm.back() }

    when (vm.screen) {
        Screen.Welcome -> WelcomeScreen(vm)
        Screen.Profile -> ProfileScreen(vm)
        Screen.Home -> HomeScreen(vm, current.childName)
        Screen.Calibration -> CalibrationScreen(vm, current.readAloud)
        Screen.Pad -> PadScreen(vm)
        Screen.Confirm -> ConfirmScreen(vm)
        Screen.Result -> ResultScreen(vm)
        Screen.Library -> LibraryScreen(vm)
        Screen.ParentJoin -> ParentJoinScreen(vm)
        Screen.ParentList -> ParentListScreen(vm, current.parentChildName ?: "Your child")
        Screen.Settings -> SettingsScreen(vm, current)
        null -> Unit
    }

    vm.busy?.let { label ->
        // Sits on top and swallows touches while work is running. Back still cancels.
        Surface(onClick = {}, modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)) {
            Box(contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator()
                    Text(label, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
