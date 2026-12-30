package com.NoteRep.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.NoteRep.NoteRepApp
import com.NoteRep.logic.CalibrationPlan
import com.NoteRep.logic.CalibrationStep
import com.NoteRep.logic.GlyphNormaliser
import com.NoteRep.logic.GuideLines
import com.NoteRep.model.Stroke
import kotlinx.coroutines.launch

class CalibrationViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as NoteRepApp).container

    var index by mutableStateOf<Int?>(null)
        private set
    var strokes by mutableStateOf(emptyList<Stroke>())
        private set
    private var saving = false

    val total = CalibrationPlan.steps.size
    val step: CalibrationStep? get() = index?.let { CalibrationPlan.steps.getOrNull(it) }

    fun load() {
        viewModelScope.launch {
            val saved = container.settings.current().calibrationIndex
            // Starting again after the end means going round once more.
            val next = if (saved >= total) 0 else saved
            if (next != index) {
                strokes = emptyList()
                index = next
            }
        }
    }

    fun add(stroke: Stroke) {
        strokes = strokes + stroke
    }

    fun clear() {
        strokes = emptyList()
    }

    fun save(guides: GuideLines) {
        val current = step ?: return
        val glyph = GlyphNormaliser.normalise(current.char, strokes, guides) ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                val childId = checkNotNull(container.settings.current().localChildId)
                val set = container.glyphs.load(childId)
                container.glyphs.save(CalibrationPlan.put(set, current, glyph))
                moveTo((index ?: 0) + 1)
            } finally {
                saving = false
            }
        }
    }

    fun skip() = move(1)

    fun previous() = move(-1)

    private fun move(by: Int) {
        val now = index ?: return
        if (saving) return
        viewModelScope.launch { moveTo((now + by).coerceIn(0, total)) }
    }

    private suspend fun moveTo(next: Int) {
        container.settings.update { it.copy(calibrationIndex = next) }
        strokes = emptyList()
        index = next
    }

    /** Forget all saved letters and start from the first one. */
    suspend fun startAgain() {
        val childId = container.settings.current().localChildId ?: return
        container.glyphs.clear(childId)
        moveTo(0)
    }
}
