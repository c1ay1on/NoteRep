package com.NoteRep.recognition

import com.NoteRep.logic.LineGrouper
import com.NoteRep.logic.PadMetrics
import com.NoteRep.logic.TextJoiner
import com.NoteRep.logic.WordSplitter
import com.NoteRep.model.InkPoint
import com.NoteRep.model.RecognizedLine
import com.NoteRep.model.RecognizedWord
import com.NoteRep.model.Stroke

/** Turns the strokes of a whole page into RecognizedLines. */
class PageRecognizer(private val recognizer: HandwritingRecognizer) {
    suspend fun recognize(strokes: List<Stroke>, pageWidth: Float): List<RecognizedLine> {
        recognizer.prepare()
        var previous = ""
        return LineGrouper.group(strokes).map { line ->
            val top = line.lineIndex * PadMetrics.PITCH
            fun local(indices: List<Int>) = indices.map { i ->
                Stroke(strokes[i].points.map { InkPoint(it.x, it.y - top, it.t) })
            }

            val preContext = previous.takeLast(PRE_CONTEXT_CHARS)
            val candidates = recognizer.recognize(local(line.strokeIndices), preContext, pageWidth, PadMetrics.PITCH)
            val groups = WordSplitter.split(strokes, line.strokeIndices)
            val best = candidates.firstOrNull().orEmpty()
            val split = best.split(' ').filter { it.isNotEmpty() }

            // Use the line reading when its words match the gaps; otherwise read each group on its own.
            var soFar = preContext
            val texts = if (split.size == groups.size) split else groups.map { group ->
                val text = recognizer.recognize(local(group.strokeIndices), soFar.takeLast(PRE_CONTEXT_CHARS), pageWidth, PadMetrics.PITCH)
                    .firstOrNull().orEmpty()
                soFar = "$soFar$text "
                text
            }
            val words = groups.mapIndexed { i, g -> RecognizedWord(texts[i], g.strokeIndices, g.box, line.lineIndex) }
            previous = "$best "
            RecognizedLine(line.lineIndex, candidates, words)
        }
    }

    /** Reads a single rewritten word from the mini pad. */
    suspend fun recognizeWord(strokes: List<Stroke>, preContext: String, width: Float, height: Float): List<String> {
        recognizer.prepare()
        return recognizer.recognize(strokes, preContext.takeLast(PRE_CONTEXT_CHARS), width, height)
            .filter { TextJoiner.tokenise(it).isNotEmpty() }
    }

    private companion object {
        const val PRE_CONTEXT_CHARS = 20
    }
}
