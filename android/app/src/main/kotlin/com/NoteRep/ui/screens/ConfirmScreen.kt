package com.NoteRep.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.NoteRep.logic.ConfirmWord
import com.NoteRep.logic.TextJoiner
import com.NoteRep.model.Stroke
import com.NoteRep.ui.AppViewModel
import com.NoteRep.ui.components.BigButton
import com.NoteRep.ui.components.InkPad
import com.NoteRep.ui.components.ScreenColumn
import com.NoteRep.ui.components.ruledPage
import com.NoteRep.ui.theme.ChangedBackground
import com.NoteRep.ui.theme.ChangedText
import com.NoteRep.ui.theme.RuleBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmScreen(vm: AppViewModel) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val spoken by vm.container.speaker.spoken.collectAsState()
    val joined = TextJoiner.join(vm.words.map { it.current })
    val speaking = spoken?.let { TextJoiner.tokenAt(joined, it.first) }

    ScreenColumn("Is this what you meant?", onBack = vm::back) {
        if (vm.smartHelpUsed) SmartHelpBadge()
        Text("Tap a word to hear it or change it.")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            vm.words.forEachIndexed { index, word ->
                WordChip(word, highlighted = index == speaking) {
                    if (word.current.text.isNotEmpty()) vm.container.speaker.say(word.current.text)
                    selected = index
                }
            }
        }
        vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        BigButton("Read it to me", { vm.container.speaker.readAlong(joined.text) }, Modifier.fillMaxWidth(), outlined = true)
        BigButton("Yes, that's it!", vm::confirm, Modifier.fillMaxWidth(), enabled = vm.busy == null)
    }

    val index = selected
    val word = index?.let { vm.words.getOrNull(it) }
    if (index != null && word != null) {
        WordDialog(vm, index, word) { selected = null }
    }
}

/** Small badge shown when online Smart help checked the words. It can only suggest; the child decides. */
@Composable
private fun SmartHelpBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFFE8F0FE),
        border = BorderStroke(1.dp, RuleBlue),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Smart help checked these words online. You still choose."
        },
    ) {
        Text(
            "✨ Smart help",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFF1F4E8C),
        )
    }
}

@Composable
private fun WordChip(word: ConfirmWord, highlighted: Boolean, onOpen: () -> Unit) {
    val pulse = if (word.unsure) {
        val transition = rememberInfiniteTransition(label = "unsure")
        val scale by transition.animateFloat(1f, 1.06f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "scale")
        scale
    } else {
        1f
    }
    val removed = word.current.text.isEmpty()
    val changed = word.changed && !removed
    val original = word.current.original
    val description = buildString {
        append(if (removed) "Removed word" else word.current.text)
        if (original != null) append(". You wrote $original")
        if (word.unsure) append(". I am not sure about this one")
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = description
            onClick("Hear or change this word") { onOpen(); true }
        },
    ) {
        Text(original ?: " ", style = MaterialTheme.typography.bodySmall, color = ChangedText)
        Surface(
            modifier = Modifier.scale(pulse).defaultMinSize(minWidth = 56.dp).heightIn(min = 56.dp).clickable(onClick = onOpen),
            shape = RoundedCornerShape(16.dp),
            color = when {
                highlighted -> Color(0xFFFFE066)
                changed -> ChangedBackground
                else -> Color.White
            },
            border = BorderStroke(if (word.unsure) 3.dp else 1.dp, if (changed) ChangedText else RuleBlue),
        ) {
            Text(
                if (removed) "…" else word.current.text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = if (changed) ChangedText else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordDialog(vm: AppViewModel, index: Int, word: ConfirmWord, onClose: () -> Unit) {
    var rewriting by remember { mutableStateOf(false) }
    var ink by remember { mutableStateOf(emptyList<Stroke>()) }
    var size by remember { mutableStateOf(300f to 160f) }
    var readings by remember { mutableStateOf(emptyList<String>()) }

    fun pick(next: ConfirmWord) {
        vm.updateWord(index, next)
        onClose()
    }

    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose, Modifier.heightIn(min = 56.dp)) { Text("Close") } },
        title = { Text(word.current.text.ifEmpty { word.proposed.text }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (rewriting) {
                    Text("Write the word on the line.")
                    InkPad(
                        strokes = ink,
                        onStroke = { ink = ink + it },
                        description = "Small writing box for one word",
                        modifier = Modifier.fillMaxWidth().height(110.dp).background(Color.White).border(2.dp, RuleBlue),
                        onSize = { w, h -> size = w to h },
                        background = { ruledPage(0f) },
                    )
                    BigButton("Rub out", { ink = emptyList() }, Modifier.fillMaxWidth(), outlined = true)
                    vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    BigButton(
                        "Read my word",
                        { vm.rewrite(index, ink, size.first, size.second) { readings = it } },
                        Modifier.fillMaxWidth(),
                        enabled = ink.isNotEmpty() && vm.busy == null,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        readings.take(4).forEach { BigButton(it, { pick(word.choose(it)) }) }
                    }
                } else {
                    BigButton("Hear it", { vm.container.speaker.say(word.current.text.ifEmpty { word.proposed.text }) }, Modifier.fillMaxWidth())
                    val choices = (listOf(word.proposed.text) + word.proposed.alternatives).distinct().filter { it != word.current.text }
                    choices.forEach { BigButton(it, { pick(word.choose(it)) }, Modifier.fillMaxWidth(), outlined = true) }
                    val original = word.proposed.original
                    if (original != null) {
                        BigButton("Keep what I wrote: $original", { pick(word.keepOriginal()) }, Modifier.fillMaxWidth(), outlined = true)
                    } else if (word.proposed.editTypes.isNotEmpty()) {
                        BigButton("Take this word out", { pick(word.keepOriginal()) }, Modifier.fillMaxWidth(), outlined = true)
                    }
                    BigButton("Write it again", { rewriting = true }, Modifier.fillMaxWidth(), outlined = true)
                }
            }
        },
    )
}
