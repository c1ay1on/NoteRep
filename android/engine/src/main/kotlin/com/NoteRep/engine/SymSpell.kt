package com.NoteRep.engine

/**
 * Symmetric-delete lookup (SymSpell). Each word is indexed under the hashes of its prefix with up to two
 * letters removed; a query does the same, and matching hashes are candidate words within two edits.
 * The index is one sorted LongArray (hash in the high half, word id in the low half), so it stays small
 * on a phone. Hash collisions only add candidates, which the channel model then rejects.
 */
internal class SymSpell(private val lexicon: Lexicon) {
    private val index: LongArray

    init {
        var buffer = LongArray(1 shl 21)
        var n = 0
        for (id in 2 until lexicon.size) {
            if (lexicon.isBlocked(id)) continue
            forEachDeleteHash(lexicon.words[id], MAX_EDITS) { hash ->
                if (n == buffer.size) buffer = buffer.copyOf(n * 2)
                buffer[n++] = (hash.toLong() shl 32) or id.toLong()
            }
        }
        index = buffer.copyOf(n).also { it.sort() }
    }

    /** Word ids that may be within [maxEdits] of [query]. */
    fun lookup(query: String, maxEdits: Int, out: MutableSet<Int>) {
        forEachDeleteHash(query, maxEdits) { hash ->
            val from = hash.toLong() shl 32
            var i = index.binarySearch(from)
            if (i < 0) i = -i - 1
            while (i < index.size && (index[i] shr 32).toInt() == hash) {
                val id = index[i].toInt()
                if (kotlin.math.abs(lexicon.words[id].length - query.length) <= maxEdits) out.add(id)
                i++
            }
        }
    }

    private inline fun forEachDeleteHash(word: String, maxEdits: Int, action: (Int) -> Unit) {
        val n = minOf(word.length, PREFIX)
        // i and j are the removed positions; -1 means "remove nothing".
        for (i in -1 until n) {
            for (j in -1 until n) {
                if (j >= 0 && j <= i) continue
                if (i < 0 && j >= 0) continue
                val removed = (if (i >= 0) 1 else 0) + (if (j >= 0) 1 else 0)
                if (removed > maxEdits || removed >= n) continue
                var hash = 0
                for (k in 0 until n) {
                    if (k != i && k != j) hash = 31 * hash + word[k].code
                }
                action(hash)
            }
        }
    }

    companion object {
        private const val PREFIX = 7
        private const val MAX_EDITS = 2
    }
}
