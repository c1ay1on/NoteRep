package com.NoteRep.engine

import com.NoteRep.model.EditType

/** A word the child might have meant, with the channel cost of having written the observed form instead. */
/**
 * [penalty] is the extra cost of saying a correctly spelt word was a mistake. [mirrorOnly] marks a pure
 * mirror-letter swap, which becomes more believable when the child reversed letters elsewhere.
 */
internal data class Candidate(
    val word: String,
    val id: Int,
    val cost: Double,
    val penalty: Double = 0.0,
    val mirrorOnly: Boolean = false,
) {
    fun total(reversalSeen: Boolean) = cost + if (reversalSeen && mirrorOnly) penalty * 0.25 else penalty
}

internal class CandidateGenerator(private val lexicon: Lexicon) {
    private val symSpell = SymSpell(lexicon)

    /** Words grouped by how they sound, most frequent first (ids are already in frequency order). */
    private val bySound = HashMap<String, MutableList<Int>>(40_000)
    private val sounds = arrayOfNulls<DoubleMetaphone.Keys>(lexicon.size)

    init {
        for (id in 2 until lexicon.size) {
            val keys = DoubleMetaphone.encode(lexicon.words[id])
            sounds[id] = keys
            if (lexicon.isBlocked(id) || lexicon.zipf(id) < 2.8f) continue
            for (key in setOf(keys.primary, keys.alternate)) {
                if (key.isNotEmpty()) bySound.getOrPut(key) { ArrayList(4) }.add(id)
            }
        }
    }

    /**
     * Candidates for one lower-case observed string. The first entry is always the string itself
     * (id -1 if it is not a known word); its cost is zero because nothing was mistaken.
     */
    fun candidates(observed: String, capitalised: Boolean): List<Candidate> {
        val ownId = knownId(observed)
        val identity = Candidate(observed, ownId, 0.0)
        if (observed.length > 24 || observed.all { it.isDigit() }) return listOf(identity)

        val pool = HashSet<Int>(256)
        val edits = if (observed.length <= 3) 1 else 2
        symSpell.lookup(observed, edits, pool)
        // The index matches on hashed prefixes, so drop the far-off hits before the costlier weighted comparison.
        pool.removeAll { !withinDistance(observed, lexicon.words[it], 2) }
        val keys = DoubleMetaphone.encode(observed)
        for (key in setOf(keys.primary, keys.alternate)) {
            bySound[key]?.let { pool.addAll(if (it.size > 60) it.subList(0, 60) else it) }
        }
        val mirrored = mirrorVariants(observed)
        mirrored.forEach { lexicon.id(it).takeIf { id -> id >= 0 }?.let(pool::add) }
        val backwards = observed.reversed()
        val backwardsId = if (observed.length >= 2 && backwards != observed) lexicon.id(backwards) else -1
        if (backwardsId >= 0) pool.add(backwardsId)
        val usual = lexicon.misspellings[observed]?.let(lexicon::id) ?: -1
        if (usual >= 0) pool.add(usual)

        // A real word is only swapped for a few specific confusions, and pays extra for it.
        val isRealWord = ownId >= 0
        val realWordPenalty =
            if (isRealWord) (0.8 * (lexicon.zipf(ownId) - 2.0)).coerceIn(0.5, 3.5) else 0.0
        val restrict = isRealWord && lexicon.zipf(ownId) >= 3.2f
        val maxCost = when {
            observed.length <= 2 -> 3.0
            observed.length == 3 -> 4.5
            observed.length == 4 -> 6.0
            else -> 7.5
        }

        val out = ArrayList<Candidate>(32)
        for (id in pool) {
            val word = lexicon.words[id]
            if (id == ownId || lexicon.isBlocked(id)) continue
            val result = ChannelModel.compare(observed, word)
            var cost = result.cost
            if ((result.usedSound || result.usedSpelling) && keys.matches(sounds[id]!!)) {
                cost *= if (result.usedSpelling) 0.65 else 0.85
            }
            if (id == usual) cost = minOf(cost, 0.8)
            val wholeReversal = id == backwardsId
            if (wholeReversal) cost = minOf(cost, WHOLE_REVERSAL)
            if (cost > maxCost) continue
            val onlyReversal = result.edits == setOf(EditType.REVERSAL) && word in mirrored
            if (restrict) {
                val silentE = word == observed + "e"
                if (!(onlyReversal || wholeReversal || silentE || id == usual)) continue
            }
            // Do not turn a child's slip into somebody's name.
            if (lexicon.isProperOnly(id) && !capitalised) cost += 2.0
            // Real word to real word: being the commoner word is not by itself evidence of a mistake.
            var penalty = if (wholeReversal) realWordPenalty * WHOLE_REVERSAL_PENALTY else realWordPenalty
            if (isRealWord && !wholeReversal) {
                penalty += 0.3 * maxOf(0.0, lexicon.logUnigram(id) - lexicon.logUnigram(ownId))
            }
            out.add(Candidate(word, id, cost, penalty, onlyReversal && isRealWord))
        }
        out.sortBy { it.total(false) - lexicon.logUnigram(it.id) }
        val kept = if (out.size > MAX_CANDIDATES) out.subList(0, MAX_CANDIDATES) else out
        return listOf(identity) + kept
    }

    /** Plain Damerau (optimal string alignment) distance of at most [max], stopping early. */
    private fun withinDistance(a: String, b: String, max: Int): Boolean {
        if (kotlin.math.abs(a.length - b.length) > max) return false
        var before = IntArray(b.length + 1)
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            var best = i
            for (j in 1..b.length) {
                var d = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                d = minOf(d, previous[j] + 1, current[j - 1] + 1)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d = minOf(d, before[j - 2] + 1)
                current[j] = d
                best = minOf(best, d)
            }
            if (best > max) return false
            val spare = before
            before = previous
            previous = current
            current = spare
        }
        return previous[b.length] <= max
    }

    /** The id of a word as written, treating "Sam's" as known when "Sam" is. */
    fun knownId(word: String): Int {
        val id = lexicon.id(word)
        if (id >= 0) return id
        if (word.endsWith("'s")) return lexicon.id(word.dropLast(2))
        return -1
    }

    /** All ways of flipping one or more mirror letters (b/d, p/q, ...), capped to keep it cheap. */
    private fun mirrorVariants(word: String): Set<String> {
        var variants = listOf(word)
        var flipped = 0
        for (i in word.indices) {
            val flips = MIRRORS[word[i]] ?: continue
            variants = variants + variants.flatMap { v -> flips.map { v.substring(0, i) + it + v.substring(i + 1) } }
            if (++flipped == 4 || variants.size > 64) break
        }
        return variants.toHashSet().apply { remove(word) }
    }

    private companion object {
        const val MAX_CANDIDATES = 24
        const val WHOLE_REVERSAL = 2.0
        /** Share of the real-word penalty that applies to writing a whole word backwards. */
        const val WHOLE_REVERSAL_PENALTY = 0.4
        val MIRRORS = mapOf(
            'b' to "dp", 'd' to "bp", 'p' to "qbd", 'q' to "p", 'm' to "w",
            'w' to "m", 'n' to "u", 'u' to "n", 's' to "z", 'z' to "s",
        )
    }
}
