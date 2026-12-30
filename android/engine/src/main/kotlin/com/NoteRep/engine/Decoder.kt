package com.NoteRep.engine

import kotlin.math.exp

/** One chosen edge of the best path, possibly with an inserted small word before it. */
/** [prev2] and [prev] are the ids of the two words before this step. */
internal class Step(val edge: Edge, val inserted: Word?, val prev2: Int, val prev: Int)

/** Viterbi search for the cheapest path through the lattice, and local re-scoring for confidences. */
internal class Decoder(
    private val lm: LanguageModel,
    private val missing: MissingWords,
    private val edges: List<List<Edge>>,
    private val units: List<Piece>,
) {
    /** The two most recent word ids. */
    private data class History(val prev2: Int, val prev: Int) {
        fun then(word: Word) = History(prev, word.id)
    }

    private class Hyp(val cost: Double, val history: History, val from: Hyp?, val edge: Edge?, val inserted: Word?)

    private val start = History(-1, Lexicon.START)

    /** Small words that may be missing before [edge]; never stacked on top of a corrected word. */
    private fun insertions(prev: Int, edge: Edge): List<MissingWords.Insertion> {
        if (edge.kind != Kind.SINGLE || edge.output != edge.observed.lowercase()) return emptyList()
        return missing.before(prev, edge.words.first(), units.getOrNull(edge.end)?.text)
    }

    private fun logP(h: History, word: Word) =
        if (word.id < 0) word.unknownLogP else lm.logP(h.prev2, h.prev, word.id)

    private fun endCost(h: History) = if (h.prev == Lexicon.START) 0.0 else -lm.logP(h.prev2, h.prev, Lexicon.END)

    /** -ln probability of [words] after [history], including the words that follow them. */
    private fun lmCost(history: History, words: List<Word>, following: List<Word>): Double {
        var cost = 0.0
        var h = history
        for (w in words + following) {
            cost -= logP(h, w)
            h = h.then(w)
        }
        if (following.isEmpty()) cost += END_WEIGHT * endCost(h)
        return cost
    }

    fun decode(): List<Step> {
        val n = units.size
        val beams = List(n + 1) { HashMap<History, Hyp>() }
        beams[0][start] = Hyp(0.0, start, null, null, null)

        fun relax(at: Int, hyp: Hyp) {
            val old = beams[at][hyp.history]
            if (old == null || hyp.cost < old.cost) beams[at][hyp.history] = hyp
        }

        fun extend(hyp: Hyp, edge: Edge, inserted: Word?, extra: Double) {
            var cost = hyp.cost + edge.cost + extra
            var h = hyp.history
            for (w in listOfNotNull(inserted) + edge.words) {
                cost -= logP(h, w)
                h = h.then(w)
            }
            relax(edge.end, Hyp(cost, h, hyp, edge, inserted))
        }

        for (pos in 0 until n) {
            val live = beams[pos].values.sortedBy { it.cost }.take(BEAM)
            for (hyp in live) {
                for (edge in edges[pos]) {
                    if (edge.kind == Kind.PUNCT) {
                        val ends = edge.observed in EdgeBuilder.SENTENCE_ENDS
                        val close = if (ends) endCost(hyp.history) else 0.0
                        relax(edge.end, Hyp(hyp.cost + close, if (ends) start else hyp.history, hyp, edge, null))
                        continue
                    }
                    extend(hyp, edge, null, 0.0)
                    for (ins in insertions(hyp.history.prev, edge)) extend(hyp, edge, ins.word, ins.cost)
                }
            }
        }

        var best: Hyp? = beams[n].values.minByOrNull { it.cost + END_WEIGHT * endCost(it.history) }
        val steps = ArrayList<Step>()
        while (best?.edge != null) {
            val before = best.from!!.history
            steps.add(Step(best.edge!!, best.inserted, before.prev2, before.prev))
            best = best.from
        }
        return steps.asReversed()
    }

    class Judgement(
        /** Probability of the chosen words among the competing readings of the same place. */
        val confidence: Double,
        /** Probability that the inserted small word belongs there. */
        val insertion: Double,
        /** Other single words that could go here, best first. */
        val alternatives: List<String>,
    )

    /** Re-scores every competing reading of a chosen step with its neighbours held fixed (a softmax). */
    fun judge(step: Step, following: List<Word>): Judgement {
        class Option(val output: String, val inserted: Boolean, val score: Double)

        val edge = step.edge
        val history = History(step.prev2, step.prev)
        val options = ArrayList<Option>()
        fun add(output: String, words: List<Word>, cost: Double) {
            options.add(Option(output, false, cost + lmCost(history, words, following)))
        }
        edges[edge.start].filter { it.end == edge.end }.forEach { other ->
            add(other.output, other.words, other.cost)
            for (ins in insertions(step.prev, other)) {
                val score = other.cost + ins.cost + lmCost(history, listOf(ins.word) + other.words, following)
                options.add(Option(other.output, true, score))
            }
        }

        if (edge.end - edge.start > 1) {
            // The alternative to joining is reading each piece on its own.
            val pieces = (edge.start until edge.end).map { i ->
                edges[i].filter { it.end == i + 1 && it.words.isNotEmpty() }
            }.filter { it.isNotEmpty() }
            val asWritten = pieces.map { list ->
                list.firstOrNull { it.cost == 0.0 && it.output == it.observed.lowercase() } ?: list.first()
            }
            val bestEach = pieces.map { list ->
                list.minByOrNull { e -> e.cost - e.words.sumOf { logP(History(-1, -1), it) } }!!
            }
            for (choice in listOf(asWritten, bestEach)) {
                add(choice.joinToString(" ") { it.output }, choice.flatMap { it.words }, choice.sumOf { it.cost })
            }
        }

        val min = options.minOf { it.score }
        val byKey = options.groupBy { it.output to it.inserted }
            .mapValues { (_, list) -> exp(-(list.minOf { it.score } - min) / TEMPERATURE) }
        val total = byKey.values.sum()
        val byOutput = HashMap<String, Double>()
        byKey.forEach { (key, p) -> byOutput[key.first] = (byOutput[key.first] ?: 0.0) + p / total }
        val inserted = byKey.filterKeys { it.second && it.first == edge.output }.values.sum() / total
        val alternatives = byOutput.entries.filter { it.key != edge.output && ' ' !in it.key && it.value > 0.002 }
            .sortedByDescending { it.value }.take(3).map { it.key }
        return Judgement(byOutput[edge.output] ?: 0.0, inserted, alternatives)
    }

    private companion object {
        const val BEAM = 16
        const val END_WEIGHT = 0.5
        const val TEMPERATURE = 1.0
    }
}
