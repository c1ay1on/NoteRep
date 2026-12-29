package com.NoteRep.engine

import com.NoteRep.model.Token

/** Capital letters and spacing. */
internal object Text {
    private val ACRONYMS = setOf("TV", "OK", "UK", "USA", "PE", "DVD")

    /** Applies the child's capitals to [word]: a first capital is kept, stray capitals are dropped. */
    fun case(word: String, written: String, capitalise: Boolean): String {
        if (written in ACRONYMS && written.lowercase() == word) return written
        if (word == "i" || word.startsWith("i'")) return word.replaceFirstChar { it.uppercase() }
        val allCapitals = written.length > 1 && written.all { !it.isLetter() || it.isUpperCase() }
        val keepFirst = !allCapitals && written.firstOrNull()?.isUpperCase() == true
        return if (capitalise || keepFirst) word.replaceFirstChar { it.uppercase() } else word
    }

    fun caseChanged(written: String, text: String): Boolean =
        written.first().isUpperCase() != text.first().isUpperCase() ||
            (written.drop(1).any { it.isUpperCase() } && text.drop(1).none { it.isUpperCase() })

    private val CLOSING = setOf(".", ",", "!", "?", ";", ":", ")", "]", "}", "%", "”", "’")
    private val OPENING = setOf("(", "[", "{", "“", "‘")

    fun join(tokens: List<Token>): String {
        val out = StringBuilder()
        var quoteOpen = false
        var glue = true
        for (token in tokens) {
            val t = token.text
            var space = !glue && t !in CLOSING
            glue = t in OPENING
            if (t == "\"") {
                if (quoteOpen) space = false else glue = true
                quoteOpen = !quoteOpen
            }
            if (space) out.append(' ')
            out.append(t)
        }
        return out.toString()
    }
}
