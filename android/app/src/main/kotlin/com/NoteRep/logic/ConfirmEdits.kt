package com.NoteRep.logic

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.PatternSummary
import com.NoteRep.model.Token

const val LOW_CONFIDENCE = 0.6f

/** A token on the confirm screen: what the engine proposed and what the child has chosen so far. */
data class ConfirmWord(val proposed: Token, val current: Token = proposed) {
    val changed: Boolean get() = current.original != null || (current.text.isNotEmpty() && current.editTypes.isNotEmpty())
    val unsure: Boolean get() = current.accepted == null && current.confidence < LOW_CONFIDENCE

    /** Go back to what the child wrote. A word the engine added is removed (empty text). */
    fun keepOriginal(): ConfirmWord {
        val own = proposed.original
        val addedByEngine = own == null && EditType.MISSING_WORD in proposed.editTypes
        val text = if (addedByEngine) "" else own ?: proposed.text
        return copy(current = proposed.copy(text = text, original = null, editTypes = emptyList(), accepted = false))
    }

    fun restoreProposal(): ConfirmWord = copy(current = proposed.copy(accepted = true))

    /** The child picked or rewrote a different word. */
    fun choose(word: String): ConfirmWord {
        if (word == proposed.text) return restoreProposal()
        val own = proposed.original ?: proposed.text
        val changedFromOwn = word != own
        return copy(
            current = proposed.copy(
                text = word,
                original = own.takeIf { changedFromOwn },
                editTypes = if (changedFromOwn) listOf(EditType.OTHER) else emptyList(),
                confidence = 1f,
                accepted = true,
            ),
        )
    }
}

object ConfirmResult {
    /** The correction after the child said "Yes, that's it!". */
    fun finalise(correction: Correction, words: List<ConfirmWord>): Correction {
        val tokens = words.map { it.current.copy(accepted = it.current.accepted ?: true) }.filter { it.text.isNotEmpty() }
        return correction.copy(tokens = tokens, correctedText = TextJoiner.join(tokens).text)
    }

    fun summarise(correction: Correction): PatternSummary {
        val words = correction.tokens.filterNot { TextJoiner.isPunctuation(it.text) }
        return PatternSummary(
            counts = correction.tokens.flatMap { it.editTypes }.groupingBy { it }.eachCount(),
            lowConfidenceWords = words.filter { it.confidence < LOW_CONFIDENCE }.map { it.text },
            wordCount = words.size,
        )
    }

    /** A short library title made from the first few words. */
    fun title(text: String): String {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "My writing"
        return words.take(5).joinToString(" ") + if (words.size > 5) "…" else ""
    }
}
