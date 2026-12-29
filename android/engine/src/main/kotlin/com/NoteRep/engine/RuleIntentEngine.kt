package com.NoteRep.engine

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.EngineInput
import com.NoteRep.model.IntentEngine
import com.NoteRep.model.Token

/**
 * @param capitaliseFragments also capitalise the first word of text that has no . ! or ? anywhere.
 *   Off by default: a few words without punctuation are usually a phrase, not a sentence.
 */
data class EngineOptions(val capitaliseFragments: Boolean = false)

/**
 * Offline, rule-and-statistics intent engine: lattice of readings, dyslexia-weighted channel model,
 * bigram language model, Viterbi decoding.
 *
 * [infer] is CPU-bound; call it off the main thread. The data loads once per process on first use
 * (call [warmUp] early to pay that cost before the child is waiting).
 */
class RuleIntentEngine(private val options: EngineOptions = EngineOptions()) : IntentEngine {

    fun warmUp() {
        Data.missing
        Data.generator
    }

    override suspend fun infer(input: EngineInput): Correction = correct(input)

    /** Same as [infer], for callers that are not in a coroutine. */
    fun correct(input: EngineInput): Correction {
        val lattice = LatticeBuilder.build(input)
        val units = lattice.units
        val lexicon = Data.lexicon
        if (!input.language.lowercase().startsWith("en")) {
            val tokens = units.map { Token(it.text, null, emptyList(), 1f, emptyList()) }
            return Correction(lattice.originalText, tokens, Text.join(tokens), SOURCE)
        }

        val builder = EdgeBuilder(lexicon, Data.generator, lattice)
        val edges = units.indices.map(builder::edgesFrom)
        val decoder = Decoder(Data.lm, Data.missing, edges, units)
        val steps = decoder.decode()

        val sentenceLike = options.capitaliseFragments || units.any { it.text in EdgeBuilder.SENTENCE_ENDS }
        var startOfSentence = true
        val tokens = ArrayList<Token>()

        steps.forEachIndexed { index, step ->
            val edge = step.edge
            if (edge.kind == Kind.PUNCT) {
                tokens.add(Token(edge.observed, null, emptyList(), 1f, emptyList()))
                if (edge.observed in EdgeBuilder.SENTENCE_ENDS) startOfSentence = true
                return@forEachIndexed
            }
            val judgement = decoder.judge(step, nextWord(steps, index))
            val capitalise = startOfSentence && sentenceLike
            startOfSentence = false
            emit(step, judgement, capitalise, tokens)
        }
        return Correction(lattice.originalText, tokens, Text.join(tokens), SOURCE)
    }

    private fun nextWord(steps: List<Step>, index: Int): Word? {
        for (i in index + 1 until steps.size) {
            val edge = steps[i].edge
            if (edge.kind != Kind.PUNCT) return steps[i].inserted ?: edge.words.first()
            if (edge.observed in EdgeBuilder.SENTENCE_ENDS) return null
        }
        return null
    }

    private fun emit(step: Step, judgement: Decoder.Judgement, capitalise: Boolean, tokens: MutableList<Token>) {
        val lexicon = Data.lexicon
        val edge = step.edge
        val written = edge.observed.split(' ')
        var capitalNext = capitalise

        val inserted = step.inserted
        if (inserted != null && judgement.insertion >= MIN_INSERTION) {
            val text = Text.case(inserted.text, "", capitalNext)
            capitalNext = false
            tokens.add(
                Token(
                    text, "", emptyList(), minOf(judgement.insertion, MAX_INSERTION).toFloat(),
                    listOf(EditType.MISSING_WORD),
                ),
            )
        }

        // Never change words that were already fine unless the evidence is very strong.
        val changed = edge.output != edge.observed.lowercase()
        val wasFine = written.all { lexicon.isCommon(Data.generator.knownId(it.lowercase())) }
        if (changed && wasFine && judgement.confidence <= CHANGE_COMMON_WORD) {
            val confidence = (1 - judgement.confidence).coerceIn(0.5, 0.99).toFloat()
            written.forEachIndexed { k, w ->
                val alternatives = if (k == 0) {
                    (listOf(edge.output) + judgement.alternatives).filter { it != w.lowercase() && ' ' !in it }.take(3)
                } else emptyList()
                tokens.add(token(w.lowercase(), w, alternatives, confidence, emptySet(), capitalNext && k == 0))
            }
            return
        }

        var confidence = judgement.confidence
        val word = edge.words.first()
        if (!changed && word.id < 0 && word.unknownLogP < UNREADABLE) confidence = minOf(confidence, 0.4)

        edge.words.forEachIndexed { k, w ->
            val types = LinkedHashSet<EditType>()
            val source = when (edge.kind) {
                Kind.SPLIT -> if (k == 0) written[0] else ""
                Kind.JOIN -> written[0]
                else -> edge.observed
            }
            when (edge.kind) {
                Kind.SPLIT -> types.add(EditType.SPLIT_MERGED_WORDS)
                Kind.JOIN -> {
                    types.add(EditType.JOINED_SPLIT_WORD)
                    types.addAll(ChannelModel.compare(written.joinToString("").lowercase(), w.text).edits)
                }
                else -> if (changed) {
                    types.addAll(ChannelModel.compare(edge.observed.lowercase(), w.text).edits)
                    // Writing a whole word backwards is one reversal, not several letter slips.
                    if (w.text.length > 1 && w.text.reversed() == edge.observed.lowercase()) {
                        types.clear()
                        types.add(EditType.REVERSAL)
                    }
                    if (types.isEmpty()) types.add(EditType.OTHER)
                }
            }
            val built = token(w.text, source, judgement.alternatives, confidence.toFloat(), types, capitalNext && k == 0)
            // Joined and split words always report the whole of what the child wrote.
            tokens.add(if (edge.kind == Kind.SINGLE) built else built.copy(original = edge.observed))
        }
    }

    /** [written] is the child's surface for this word, or "" when it has no capital letters of its own. */
    private fun token(
        word: String,
        written: String,
        alternatives: List<String>,
        confidence: Float,
        types: Set<EditType>,
        capitalise: Boolean,
    ): Token {
        val text = Text.case(word, written, capitalise)
        val edits = LinkedHashSet(types)
        if (written.isNotEmpty() && Text.caseChanged(written, text)) edits.add(EditType.CASE_FIX)
        val unchanged = written == text
        return Token(
            text = text,
            original = if (unchanged) null else written,
            alternatives = alternatives.map { Text.case(it, written, capitalise) }.filter { it != text },
            confidence = confidence.coerceIn(0f, 1f),
            editTypes = if (unchanged) emptyList() else edits.toList(),
        )
    }

    private object Data {
        val lexicon by lazy { Lexicon.load() }
        val lm by lazy { LanguageModel.load(lexicon) }
        val generator by lazy { CandidateGenerator(lexicon) }
        val missing by lazy { MissingWords(lexicon, lm) }
    }

    private companion object {
        const val SOURCE = "rules"
        const val CHANGE_COMMON_WORD = 0.8
        const val MIN_INSERTION = 0.45
        const val MAX_INSERTION = 0.6
        const val UNREADABLE = -15.0
    }
}
