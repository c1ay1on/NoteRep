package com.NoteRep.engine

import java.io.DataInputStream

internal fun resource(name: String) =
    requireNotNull(Lexicon::class.java.getResourceAsStream("/noterep/$name")) { "missing resource $name" }

/** The words the engine treats as real, with their frequencies. Ids 0 and 1 are sentence start and end. */
internal class Lexicon private constructor(
    val words: Array<String>,
    private val zipf: FloatArray,
    private val flags: Array<String>,
    /** Very common child spellings, observed to intended. */
    val misspellings: Map<String, String>,
) {
    private val ids = HashMap<String, Int>(words.size * 2).also { map ->
        words.forEachIndexed { i, w -> map[w] = i }
    }
    val size get() = words.size

    fun id(word: String): Int = ids[word] ?: -1
    fun contains(word: String) = id(word) >= 0

    /** log10 occurrences per billion words. 0 for unknown words. */
    fun zipf(id: Int): Float = if (id < 0) 0f else zipf[id]

    fun isProperOnly(id: Int) = id >= 0 && 'P' in flags[id]
    fun isBlocked(id: Int) = id >= 0 && 'B' in flags[id]

    /** A "common correct word": one the engine needs strong evidence to change. */
    fun isCommon(id: Int): Boolean = id >= 0 &&
        ('K' in flags[id] || zipf[id] >= 4.0f || ('S' in flags[id] && zipf[id] >= 3.5f))

    /** Natural log unigram probability, boosted for children's vocabulary. */
    fun logUnigram(id: Int): Double {
        val boost = when {
            'K' in flags[id] -> 0.3
            'S' in flags[id] -> 0.1
            else -> 0.0
        }
        return (zipf[id] + boost - 9.0) * LN10
    }

    companion object {
        const val START = 0
        const val END = 1
        private const val LN10 = 2.302585092994046

        fun load(): Lexicon {
            val words = ArrayList<String>(61_000)
            val zipf = ArrayList<Float>(61_000)
            val flags = ArrayList<String>(61_000)
            resource("words.tsv").bufferedReader().forEachLine { line ->
                val a = line.indexOf('\t')
                val b = line.indexOf('\t', a + 1)
                words.add(line.substring(0, a))
                zipf.add(line.substring(a + 1, b).toInt() / 100f)
                flags.add(line.substring(b + 1))
            }
            val misspellings = HashMap<String, String>()
            resource("misspellings.tsv").bufferedReader().forEachLine { line ->
                if (line.isNotBlank() && !line.startsWith("#")) {
                    val (observed, intended) = line.split('\t')
                    misspellings[observed] = intended
                }
            }
            return Lexicon(words.toTypedArray(), zipf.toFloatArray(), flags.toTypedArray(), misspellings)
        }
    }
}

/** Trigram and bigram counts with absolute discounting, backing off to the lexicon's unigram frequencies. */
internal class LanguageModel private constructor(
    private val lexicon: Lexicon,
    private val rows: Array<Row?>,
    private val triples: Map<Long, Row>,
) {
    private class Row(val next: IntArray, val counts: IntArray, val total: Int, val backoff: Double)

    fun count(prev: Int, next: Int): Int = if (prev < 0 || next < 0) 0 else countIn(rows[prev], next)

    private fun countIn(row: Row?, next: Int): Int {
        if (row == null) return 0
        val i = row.next.binarySearch(next)
        return if (i < 0) 0 else row.counts[i]
    }

    /** ln P(next | prev2, prev). Falls back to the bigram when the two-word context is rare. */
    fun logP(prev2: Int, prev: Int, next: Int): Double {
        val bigram = logP(prev, next)
        if (prev2 < 0 || prev < 0) return bigram
        val row = triples[key(prev2, prev)] ?: return bigram
        if (row.total < MIN_CONTEXT) return bigram
        val seen = kotlin.math.max(countIn(row, next) - DISCOUNT, 0.0) / row.total
        val p = kotlin.math.exp(bigram)
        return kotlin.math.ln(TRIGRAM_WEIGHT * (seen + row.backoff * p) + (1 - TRIGRAM_WEIGHT) * p)
    }

    /** ln P(next | prev). [next] must be a known word id; an unknown [prev] (-1) gives the unigram. */
    fun logP(prev: Int, next: Int): Double {
        val unigram = if (next == Lexicon.END) END_UNIGRAM else kotlin.math.exp(lexicon.logUnigram(next))
        val row = if (prev < 0) null else rows[prev]
        if (row == null) return kotlin.math.ln(unigram)
        val seen = kotlin.math.max(count(prev, next) - DISCOUNT, 0.0) / row.total
        // Never trust the small corpus completely: keep a share of the modern unigram frequency.
        val p = TRUST * (seen + row.backoff * unigram) + (1 - TRUST) * unigram
        return kotlin.math.ln(p)
    }

    companion object {
        private const val DISCOUNT = 0.75
        private const val TRUST = 0.8
        private const val END_UNIGRAM = 0.05
        private const val MAGIC = 0x4E524247
        private const val TRIGRAM_MAGIC = 0x4E525447
        private const val TRIGRAM_WEIGHT = 0.5
        private const val MIN_CONTEXT = 4

        private fun key(prev2: Int, prev: Int) = (prev2.toLong() shl 32) or prev.toLong()

        private fun readRow(input: DataInputStream): Row {
            val total = input.readInt()
            val n = input.readInt()
            val next = IntArray(n)
            val counts = IntArray(n)
            var kept = 0.0
            for (i in 0 until n) {
                next[i] = input.readInt()
                counts[i] = input.readUnsignedShort()
                kept += counts[i] - DISCOUNT
            }
            return Row(next, counts, total, ((total - kept) / total).coerceIn(0.01, 1.0))
        }

        fun load(lexicon: Lexicon): LanguageModel {
            val rows = arrayOfNulls<Row>(lexicon.size)
            DataInputStream(resource("bigrams.bin").buffered()).use { input ->
                require(input.readInt() == MAGIC) { "bigrams.bin is not a bigram file" }
                repeat(input.readInt()) {
                    val prev = input.readInt()
                    rows[prev] = readRow(input)
                }
            }
            val triples = HashMap<Long, Row>(1 shl 17)
            DataInputStream(resource("trigrams.bin").buffered()).use { input ->
                require(input.readInt() == TRIGRAM_MAGIC) { "trigrams.bin is not a trigram file" }
                repeat(input.readInt()) {
                    val prev2 = input.readInt()
                    val prev = input.readInt()
                    triples[key(prev2, prev)] = readRow(input)
                }
            }
            return LanguageModel(lexicon, rows, triples)
        }
    }
}
