package com.NoteRep.fake

import com.NoteRep.logic.TextJoiner
import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import com.NoteRep.model.IntentEngine
import com.NoteRep.model.Token

/** Stand-in for :engine. Returns the recognised text unchanged as tokens. */
class FakeIntentEngine : IntentEngine {
    override suspend fun infer(input: EngineInput): Correction {
        val perLine = input.lines.map { it.candidates.firstOrNull().orEmpty() }
        val tokens = input.lines.flatMap { line ->
            val best = TextJoiner.tokenise(line.candidates.firstOrNull().orEmpty())
            // Offer other ML Kit readings as alternatives where they line up word for word.
            val others = line.candidates.drop(1).map(TextJoiner::tokenise).filter { it.size == best.size }
            best.mapIndexed { i, word ->
                Token(
                    text = word,
                    original = null,
                    alternatives = others.map { it[i] }.distinct().filter { it != word }.take(3),
                    confidence = 1f,
                    editTypes = emptyList(),
                )
            }
        }
        return Correction(
            originalText = perLine.joinToString("\n"),
            tokens = tokens,
            correctedText = TextJoiner.join(tokens).text,
            source = "rules",
        )
    }
}
