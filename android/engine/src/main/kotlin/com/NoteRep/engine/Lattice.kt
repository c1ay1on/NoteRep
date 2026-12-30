package com.NoteRep.engine

import com.NoteRep.model.Box
import com.NoteRep.model.EngineInput

/** One word or punctuation mark of the recogniser's best reading. */
internal class Piece(val text: String, val isWord: Boolean, val line: Int, var box: Box? = null)

/** Another way the recogniser read one unit, or several units, with the rank of the candidate it came from. */
internal class Reading(val words: List<String>, val rank: Int)

internal class Lattice(
    val units: List<Piece>,
    /** Other readings of unit i, keyed by the units [i, end) they cover. */
    val readings: Map<Pair<Int, Int>, List<Reading>>,
    val originalText: String,
)

internal object LatticeBuilder {
    private val TOKEN = Regex("""[\p{L}\p{N}]+(?:['’][\p{L}]+)*|[^\s\p{L}\p{N}]""")

    private fun tokenise(text: String, line: Int): List<Piece> =
        TOKEN.findAll(text).map { Piece(it.value.replace('’', '\''), it.value.first().isLetterOrDigit(), line) }.toList()

    fun build(input: EngineInput): Lattice {
        val units = ArrayList<Piece>()
        val readings = HashMap<Pair<Int, Int>, MutableList<Reading>>()
        val original = ArrayList<String>()

        for (line in input.lines.sortedBy { it.lineIndex }) {
            val best = line.candidates.firstOrNull { it.isNotBlank() }
                ?: line.words.joinToString(" ") { it.text }
            if (best.isBlank()) continue
            original.add(best)
            val primary = tokenise(best, line.lineIndex)
            val start = units.size
            units.addAll(primary)

            val words = primary.filter { it.isWord }
            if (line.words.size == words.size) words.zip(line.words).forEach { (u, w) -> u.box = w.box }

            line.candidates.filter { it.isNotBlank() }.take(10).forEachIndexed { rank, candidate ->
                if (rank == 0 || candidate == best) return@forEachIndexed
                align(primary, tokenise(candidate, line.lineIndex), rank, start, readings)
            }
        }
        return Lattice(units, readings, original.joinToString("\n"))
    }

    /**
     * Lines up an alternative candidate with the best one letter by letter, then groups the tokens that
     * share letters. A group is one-to-one (another spelling), many-to-one (the alternative joined words)
     * or one-to-many (the alternative split a word).
     */
    private fun align(
        primary: List<Piece>,
        other: List<Piece>,
        rank: Int,
        offset: Int,
        readings: MutableMap<Pair<Int, Int>, MutableList<Reading>>,
    ) {
        fun flatten(units: List<Piece>): Pair<String, IntArray> {
            val text = units.joinToString(" ") { it.text.lowercase() }
            val owner = IntArray(text.length) { -1 }
            var at = 0
            units.forEachIndexed { i, u ->
                for (k in u.text.indices) owner[at + k] = i
                at += u.text.length + 1
            }
            return text to owner
        }
        val (a, ownerA) = flatten(primary)
        val (b, ownerB) = flatten(other)
        if (a.length > MAX_LINE || b.length > MAX_LINE) return

        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val sub = d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(sub, d[i - 1][j] + 1, d[i][j - 1] + 1)
        }

        // Union-find over primary tokens (0 until p) and other tokens (p until p + q).
        val p = primary.size
        val parent = IntArray(p + other.size) { it }
        fun find(x: Int): Int = if (parent[x] == x) x else find(parent[x]).also { parent[x] = it }
        var i = a.length
        var j = b.length
        while (i > 0 && j > 0) {
            val same = a[i - 1] == b[j - 1]
            if (d[i][j] == d[i - 1][j - 1] + if (same) 0 else 1) {
                val x = ownerA[i - 1]
                val y = ownerB[j - 1]
                if (x >= 0 && y >= 0) parent[find(x)] = find(p + y)
                i--; j--
            } else if (d[i][j] == d[i - 1][j] + 1) i-- else j--
        }

        val groups = LinkedHashMap<Int, Pair<MutableList<Int>, MutableList<Int>>>()
        for (x in 0 until p + other.size) {
            val group = groups.getOrPut(find(x)) { ArrayList<Int>() to ArrayList() }
            if (x < p) group.first.add(x) else group.second.add(x - p)
        }
        for ((mine, theirs) in groups.values) {
            if (mine.isEmpty() || theirs.isEmpty() || (mine.size > 1 && theirs.size > 1)) continue
            if (mine.last() - mine.first() != mine.size - 1) continue
            if (mine.any { !primary[it].isWord } || theirs.any { !other[it].isWord }) continue
            val mineText = mine.joinToString("") { primary[it].text.lowercase() }
            val theirWords = theirs.map { other[it].text }
            if (mineText == theirWords.joinToString("").lowercase() && mine.size == theirs.size) continue
            readings.getOrPut(offset + mine.first() to offset + mine.last() + 1) { ArrayList() }
                .add(Reading(theirWords, rank))
        }
    }

    private const val MAX_LINE = 400
}
