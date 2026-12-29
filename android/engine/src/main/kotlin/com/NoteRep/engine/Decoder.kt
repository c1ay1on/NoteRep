package com.NoteRep.engine

import kotlin.math.exp

/** One chosen edge of the best path, possibly with an inserted small word before it. */
internal class Step(val edge: Edge, val inserted: Word?, val prevId: Int)

/** Viterbi search for the cheapest path through the lattice, and local re-scoring for confidences. */
internal class Decoder(
    private val lm: LanguageModel,
    private val missing: MissingWords,
    private val edges: List<List<Edge>>,
    private val units: List<Piece>,
) {
    private class Hyp(val cost: Double, val last: Int, val from: Hyp?, val edge: Edge?, val inserted: Word?)

    private fun logP(prev: Int, word: Word) = if (word.id < 0) word.unknownLogP else lm.logP(prev, word.id)

    /** -ln probability of [words] after [prev], including the step into whatever follows. */
    private fun lmCost(prev: Int, words: List<Word>, next: Word?): Double {
        var cost = 0.0
        var last = prev
        for (w in words) {
            cost -= logP(last, w)
            last = w.id
        }
        cost -= if (next != null) logP(last, next) else END_WEIGHT * lm.logP(last, Lexicon.END)
        return cost
    }

    fun decode(): List<Step> {
        val n = units.size
        val beams = List(n + 1) { HashMap<Int, Hyp>() }
        beams[0][Lexicon.START] = Hyp(0.0, Lexicon.START, null, null, null)

        fun relax(at: Int, hyp: Hyp) {
            val old = beams[at][hyp.last]
            if (old == null || hyp.cost < old.cost) beams[at][hyp.last] = hyp
        }

        for (pos in 0 until n) {
            val live = beams[pos].values.sortedBy { it.cost }.take(BEAM)
            for (hyp in live) {
                for (edge in edges[pos]) {
                    if (edge.kind == Kind.PUNCT) {
                        val ends = edge.observed in EdgeBuilder.SENTENCE_ENDS
                        val close = if (ends && hyp.last != Lexicon.START) -lm.logP(hyp.last, Lexicon.END) else 0.0
                        relax(edge.end, Hyp(hyp.cost + close, if (ends) Lexicon.START else hyp.last, hyp, edge, null))
                        continue
                    }
                    var cost = hyp.cost + edge.cost
                    var last = hyp.last
                    for (w in edge.words) {
                        cost -= logP(last, w)
                        last = w.id
                    }
                    relax(edge.end, Hyp(cost, last, hyp, edge, null))
                    for (ins in missing.before(hyp.last, edge.words.first())) {
                        var withWord = hyp.cost + edge.cost + ins.cost
                        var prev = hyp.last
                        for (w in listOf(ins.word) + edge.words) {
                            withWord -= logP(prev, w)
                            prev = w.id
                        }
                        relax(edge.end, Hyp(withWord, prev, hyp, edge, ins.word))
                    }
                }
            }
        }

        var best: Hyp? = beams[n].values.minByOrNull {
            it.cost - if (it.last == Lexicon.START) 0.0 else END_WEIGHT * lm.logP(it.last, Lexicon.END)
        }
        val steps = ArrayList<Step>()
        while (best?.edge != null) {
            steps.add(Step(best.edge!!, best.inserted, best.from!!.last))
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
    fun judge(step: Step, next: Word?): Judgement {
        class Option(val output: String, val inserted: Boolean, val score: Double)

        val edge = step.edge
        val options = ArrayList<Option>()
        fun add(output: String, words: List<Word>, cost: Double) {
            options.add(Option(output, false, cost + lmCost(step.prevId, words, next)))
            for (ins in missing.before(step.prevId, words.first())) {
                options.add(Option(output, true, cost + ins.cost + lmCost(step.prevId, listOf(ins.word) + words, next)))
            }
        }
        edges[edge.start].filter { it.end == edge.end }.forEach { add(it.output, it.words, it.cost) }

        if (edge.end - edge.start > 1) {
            // The alternative to joining is reading each piece on its own.
            val pieces = (edge.start until edge.end).map { i ->
                edges[i].filter { it.end == i + 1 && it.words.isNotEmpty() }
            }.filter { it.isNotEmpty() }
            val asWritten = pieces.map { list ->
                list.firstOrNull { it.cost == 0.0 && it.output == it.observed.lowercase() } ?: list.first()
            }
            val bestEach = pieces.map { list ->
                list.minByOrNull { e -> e.cost - e.words.sumOf { logP(-1, it) } }!!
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
        byKey.forEach { (key, p) -> byOutput.merge(key.first, p / total, Double::plus) }
        val inserted = byKey.filterKeys { it.second && it.first == edge.output }.values.sum() / total
        val alternatives = byOutput.entries.filter { it.key != edge.output && ' ' !in it.key && it.value > 0.002 }
            .sortedByDescending { it.value }.take(3).map { it.key }
        return Judgement(byOutput[edge.output] ?: 0.0, inserted, alternatives)
    }

    private companion object {
        const val BEAM = 16
        const val END_WEIGHT = 0.5
        const val TEMPERATURE = 1.3
    }
}
