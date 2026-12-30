package com.NoteRep.logic

import com.NoteRep.model.Token

data class JoinedText(val text: String, /** Character range of each token, in token order. */ val ranges: List<IntRange>)

object TextJoiner {
    private val NO_SPACE_BEFORE = setOf(".", ",", "?", "!", ";", ":", ")")
    private val NO_SPACE_AFTER = setOf("(")

    fun isPunctuation(text: String): Boolean = text.isNotEmpty() && text.none { it.isLetterOrDigit() }

    fun join(tokens: List<Token>): JoinedText {
        val out = StringBuilder()
        var glueNext = true
        val ranges = tokens.map { token ->
            if (!glueNext && token.text.isNotEmpty() && token.text !in NO_SPACE_BEFORE) out.append(' ')
            val start = out.length
            out.append(token.text)
            if (token.text.isNotEmpty()) glueNext = token.text in NO_SPACE_AFTER
            start until out.length
        }
        return JoinedText(out.toString(), ranges)
    }

    /** The token being spoken at [charIndex], if any. */
    fun tokenAt(joined: JoinedText, charIndex: Int): Int? =
        joined.ranges.indexOfFirst { charIndex in it }.takeIf { it >= 0 }

    /** Splits recognised text into words and punctuation marks. */
    fun tokenise(text: String): List<String> =
        Regex("[\\p{L}\\p{N}]+(?:['’][\\p{L}]+)*|[^\\s\\p{L}\\p{N}]").findAll(text).map { it.value }.toList()
}
