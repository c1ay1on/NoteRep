package com.NoteRep.pdf

import com.NoteRep.layout.PathOp

// Pages are composed as plain drawing commands with no Android types, so wrapping and
// pagination can be tested on the JVM. AndroidPdfWriter replays them onto PdfDocument.

internal object Colours {
    const val CREAM = 0xFFFFF9EC.toInt()
    const val GRAPHITE = 0xFF2B2B2B.toInt()
    const val MUTED = 0xFF5F6368.toInt()
    const val HEADING = 0xFF1F4E8C.toInt()
    const val BASELINE = 0xFF4A78C2.toInt()
    const val MIDLINE = 0xFF9DBBE3.toInt()
    const val TOPLINE = 0xFFCFE0F5.toInt()
    const val DIVIDER = 0xFFD9D2C0.toInt()
}

internal data class TextStyle(
    val size: Float,
    val bold: Boolean = false,
    val colour: Int = Colours.GRAPHITE,
    val letterSpacing: Float = 0f, // in ems
)

internal sealed class Draw {
    data class Line(
        val x1: Float, val y1: Float, val x2: Float, val y2: Float,
        val colour: Int, val width: Float, val dashed: Boolean = false,
    ) : Draw()

    data class Ink(val ops: List<PathOp>, val colour: Int, val width: Float) : Draw()

    data class Text(val text: String, val x: Float, val baseline: Float, val style: TextStyle) : Draw()
}

internal class Page(val width: Float, val height: Float, val background: Int = Colours.CREAM) {
    val ops = mutableListOf<Draw>()
}

internal fun interface TextMeasurer {
    fun width(text: String, style: TextStyle): Float
}

/** The same style, made smaller if needed so that [text] fits in [maxWidth]. */
internal fun TextMeasurer.fit(text: String, style: TextStyle, maxWidth: Float): TextStyle {
    var fitted = style
    var width = width(text, fitted)
    while (width > maxWidth && fitted.size > 0.5f) {
        fitted = fitted.copy(size = fitted.size * minOf(0.97f, maxWidth / width))
        width = width(text, fitted)
    }
    return fitted
}

/** Whole-word wrapping. Newlines are kept; a word wider than the line gets a line to itself. */
internal fun TextMeasurer.wrap(text: String, style: TextStyle, maxWidth: Float, maxChars: Int = Int.MAX_VALUE): List<String> =
    text.replace("\r\n", "\n").trim().split('\n').flatMap { paragraph ->
        val lines = mutableListOf<String>()
        var line = ""
        for (word in paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && (candidate.length > maxChars || width(candidate, style) > maxWidth)) {
                lines += line
                line = word
            } else {
                line = candidate
            }
        }
        lines += line
        lines
    }
