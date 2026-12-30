package com.NoteRep.engine

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.Token

/**
 * Combines the on-device rule result with the server's LLM result.
 *
 * The LLM may add or change suggestions, but it can never erase what the child wrote: every changed
 * word keeps the child's original and the edit types, and LLM confidence is capped at 0.9. A word the
 * child wrote cannot be deleted, and an offensive word the child did not write is never accepted.
 */
object EngineMerge {
    private const val LLM_CAP = 0.9f
    private const val SOURCE = "rules+llm"

    private val blocked: Set<String> by lazy {
        resource("offensive_en.txt").bufferedReader().readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
    }

    fun mergeLlm(rule: Correction, llm: Correction): Correction {
        val tokens = ArrayList<Token>()
        val a = rule.tokens
        val b = llm.tokens
        var i = 0
        var j = 0
        for ((ruleAt, llmAt) in anchors(a, b) + (a.size to b.size)) {
            mergeGap(a.subList(i, ruleAt), b.subList(j, llmAt), tokens)
            if (ruleAt < a.size) tokens.add(agree(a[ruleAt], b[llmAt]))
            i = ruleAt + 1
            j = llmAt + 1
        }
        // The text is rebuilt from the tokens: the LLM's own strings are not trusted.
        return Correction(rule.originalText, tokens, Text.join(tokens), SOURCE)
    }

    /** Positions where both results have the same word, ignoring capitals (longest common subsequence). */
    private fun anchors(a: List<Token>, b: List<Token>): List<Pair<Int, Int>> {
        val length = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            length[i][j] = if (a[i].text.equals(b[j].text, ignoreCase = true)) length[i + 1][j + 1] + 1
            else maxOf(length[i + 1][j], length[i][j + 1])
        }
        val out = ArrayList<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) {
            when {
                a[i].text.equals(b[j].text, ignoreCase = true) -> { out.add(i to j); i++; j++ }
                length[i + 1][j] >= length[i][j + 1] -> i++
                else -> j++
            }
        }
        return out
    }

    private fun agree(rule: Token, llm: Token): Token {
        val alternatives = (rule.alternatives + llm.alternatives)
            .filter { it != rule.text && allowed(it) }.distinct().take(3)
        val confidence = maxOf(rule.confidence, capped(llm))
        if (rule.text == llm.text) return rule.copy(alternatives = alternatives, confidence = confidence)
        // Same word, different capitals: take the LLM's, and record it against what the child wrote.
        val written = rule.original ?: rule.text
        return change(llm.text, written, rule.editTypes + EditType.CASE_FIX, alternatives, capped(llm))
    }

    /** The stretch between two agreed words, where the results differ. */
    private fun mergeGap(rule: List<Token>, llm: List<Token>, out: MutableList<Token>) {
        if (rule.isEmpty() && llm.isEmpty()) return
        val written = rule.mapNotNull { written(it).ifEmpty { null } }.distinct().joinToString(" ")
        val punctuationOnly = (rule + llm).all { t -> t.text.none { it.isLetterOrDigit() } }

        if (punctuationOnly || llm.any { !allowed(it.text) && !written.contains(it.text, ignoreCase = true) }) {
            out.addAll(rule)
            return
        }
        if (llm.isEmpty()) {
            // The LLM may withdraw an inserted word, but not delete something the child wrote.
            out.addAll(rule.filter { it.original != "" })
            return
        }

        val types = LinkedHashSet(rule.flatMap { it.editTypes })
        val joined = rule.size > llm.size && written.contains(' ')
        val split = llm.size > rule.size && rule.isNotEmpty()
        llm.forEachIndexed { k, token ->
            if (token.text.none { it.isLetterOrDigit() }) {
                out.add(Token(token.text, null, emptyList(), capped(token), emptyList()))
                return@forEachIndexed
            }
            // One-for-one replacements keep their own original; otherwise every part keeps the whole.
            val pair = if (rule.size == llm.size) rule[k] else null
            val source = if (pair != null) written(pair) else written
            val own = LinkedHashSet(pair?.editTypes ?: types)
            own.addAll(token.editTypes)
            if (rule.isEmpty()) own.add(EditType.MISSING_WORD)
            if (joined) own.add(EditType.JOINED_SPLIT_WORD)
            if (split) own.add(EditType.SPLIT_MERGED_WORDS)
            val alternatives = (listOfNotNull(pair?.text) + token.alternatives + pair?.alternatives.orEmpty())
                .filter { it != token.text && allowed(it) }.distinct().take(3)
            out.add(change(token.text, source, own.toList(), alternatives, capped(token)))
        }
    }

    /** What the child wrote for a token; "" for a word the engine inserted. */
    private fun written(token: Token): String = token.original ?: token.text

    private fun change(
        text: String,
        written: String,
        types: List<EditType>,
        alternatives: List<String>,
        confidence: Float,
    ): Token =
        if (text == written) Token(text, null, alternatives, confidence, emptyList())
        else Token(text, written, alternatives, confidence, types.distinct().ifEmpty { listOf(EditType.OTHER) })

    private fun capped(token: Token): Float =
        if (token.confidence.isNaN()) 0f else token.confidence.coerceIn(0f, LLM_CAP)

    private fun allowed(word: String) = word.lowercase() !in blocked
}
