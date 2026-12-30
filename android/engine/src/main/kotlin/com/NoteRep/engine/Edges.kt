package com.NoteRep.engine

/** A word in the lattice. [id] is -1 for an unknown word, which is then scored with [unknownLogP]. */
internal class Word(val text: String, val id: Int, val unknownLogP: Double = -20.0)

internal enum class Kind { PUNCT, SINGLE, JOIN, SPLIT }

/**
 * One way of reading the units [start, end): the [words] the child meant, the channel [cost] of getting
 * from those words to what was recognised, and [observed], what we take the child to have written.
 */
internal class Edge(
    val start: Int,
    val end: Int,
    val words: List<Word>,
    val cost: Double,
    val observed: String,
    val kind: Kind,
) {
    val output: String = words.joinToString(" ") { it.text }
}

/** Builds every edge of the lattice from the recogniser's readings. */
internal class EdgeBuilder(
    private val lexicon: Lexicon,
    private val generator: CandidateGenerator,
    private val lattice: Lattice,
    private val cache: HashMap<String, List<Candidate>> = HashMap(),
    /** True on the second pass, once the child has clearly mirrored a letter somewhere in this text. */
    private val reversalSeen: Boolean = false,
) {
    private val units = lattice.units
    private val letterHeight: Float? = units.mapNotNull { u -> u.box?.let { it.bottom - it.top } }
        .sorted().let { if (it.isEmpty()) null else it[it.size / 2] }

    private fun candidates(word: String, capitalised: Boolean) =
        cache.getOrPut("$capitalised $word") { generator.candidates(word, capitalised) }

    fun sentenceStart(i: Int): Boolean = i == 0 || units[i - 1].text in SENTENCE_ENDS

    private fun wordFor(c: Candidate, i: Int): Word = if (c.id >= 0) Word(c.word, c.id) else unknown(c.word, i)

    private fun unknown(text: String, i: Int): Word {
        val capital = units[i].text.first().isUpperCase()
        val logP = when {
            text.all { it.isDigit() } -> NAME_LOG_P
            capital && !sentenceStart(i) -> NAME_LOG_P
            capital -> FIRST_WORD_NAME_LOG_P // could be a name, could just be the first word
            else -> -19.0 - 0.3 * text.length
        }
        return Word(text, -1, logP)
    }

    private fun known(text: String): Word = Word(text, generator.knownId(text))

    fun edgesFrom(i: Int): List<Edge> {
        val unit = units[i]
        if (!unit.isWord) {
            val edges = mutableListOf(Edge(i, i + 1, emptyList(), 0.0, unit.text, Kind.PUNCT))
            return edges
        }
        val best = HashMap<String, Edge>()
        fun offer(edge: Edge) {
            val key = "${edge.end} ${edge.output}"
            val old = best[key]
            if (old == null || edge.cost < old.cost) best[key] = edge
        }
        singles(i, ::offer)
        splits(i, ::offer)
        joins(i, ::offer)
        return best.values.toList()
    }

    private fun singles(i: Int, offer: (Edge) -> Unit) {
        val primary = units[i].text
        val capitalised = primary.first().isUpperCase()
        val readings = listOf(Reading(listOf(primary), 0)) + lattice.readings[i to i + 1].orEmpty()
        for (reading in readings) {
            if (reading.words.size != 1) continue
            val surface = reading.words[0]
            val lower = surface.lowercase()
            val rankCost = RANK_COST * reading.rank
            val slip = reading.rank > 0 && ChannelModel.looksLikeRecogniserSlip(primary, surface)
            for (c in candidates(lower, capitalised)) {
                // An unreadable lower-ranked guess is no help to anyone.
                if (reading.rank > 0 && c.id < 0) continue
                // A capitalised word we don't know is probably a name: only a very likely slip replaces it.
                if (capitalised && generator.knownId(primary.lowercase()) < 0 && c.id >= 0 &&
                    reading.rank == 0 && CHANNEL_WEIGHT * c.total(reversalSeen) > NAME_MAX_COST
                ) continue
                // If a lower candidate simply read it better, the child did not make that mistake.
                val observed = if (c.word == lower && slip) surface else primary
                offer(Edge(i, i + 1, listOf(wordFor(c, i)), CHANNEL_WEIGHT * c.total(reversalSeen) + rankCost, observed, Kind.SINGLE))
            }
        }
    }

    private fun splits(i: Int, offer: (Edge) -> Unit) {
        val primary = units[i].text
        for (reading in lattice.readings[i to i + 1].orEmpty()) {
            if (reading.words.size < 2) continue
            val words = reading.words.map { known(it.lowercase()) }
            if (words.any { it.id < 0 }) continue
            offer(Edge(i, i + 1, words, SPLIT_COST * (words.size - 1) + RANK_COST * reading.rank, primary, Kind.SPLIT))
        }
        val lower = primary.lowercase()
        lexicon.misspellings[lower]?.takeIf { ' ' in it }?.let { phrase ->
            offer(Edge(i, i + 1, phrase.split(' ').map(::known), 0.8, primary, Kind.SPLIT))
        }
        val id = generator.knownId(lower)
        if (lower.length < 2 || lower.length > 24 || (id >= 0 && lexicon.zipf(id) >= 3.0f)) return

        fun part(s: String): Pair<Word, Double>? {
            lexicon.misspellings[s]?.let { fixed -> lexicon.id(fixed).takeIf { it >= 0 }?.let { return Word(fixed, it) to 1.0 } }
            val w = lexicon.id(s)
            if (w < 0 || lexicon.isBlocked(w)) return null
            val ok = when (s.length) {
                1 -> true // the lexicon only holds "a" and "i"
                2 -> lexicon.zipf(w) >= 4.5f
                else -> lexicon.zipf(w) >= 3.3f
            }
            return if (ok) Word(s, w) to 0.0 else null
        }

        fun emit(parts: List<Pair<Word, Double>>) {
            val cost = SPLIT_COST * (parts.size - 1) + parts.sumOf { it.second }
            offer(Edge(i, i + 1, parts.map { it.first }, cost, primary, Kind.SPLIT))
        }
        for (a in 1 until lower.length) {
            val first = part(lower.substring(0, a)) ?: continue
            part(lower.substring(a))?.let { emit(listOf(first, it)) }
            for (b in a + 1 until lower.length) {
                val second = part(lower.substring(a, b)) ?: continue
                part(lower.substring(b))?.let { emit(listOf(first, second, it)) }
            }
        }
    }

    /** Two or three pieces that are really one word, on one line or across a line break. */
    private fun joins(i: Int, offer: (Edge) -> Unit) {
        val parts = mutableListOf(i)
        var j = i + 1
        var hyphen = false
        while (j < units.size && parts.size < 3) {
            val u = units[j]
            // A hyphen at the end of a line ("tor-" / "nado") does not stop a join.
            if (u.text == "-" && !hyphen && units[j - 1].line == u.line &&
                j + 1 < units.size && units[j + 1].line != u.line && units[j + 1].isWord
            ) {
                hyphen = true
                j++
                continue
            }
            if (!u.isWord) break
            parts.add(j)
            join(i, j + 1, parts.toList(), offer)
            j++
        }
    }

    private fun join(start: Int, end: Int, parts: List<Int>, offer: (Edge) -> Unit) {
        val texts = parts.map { units[it].text }
        val observed = texts.joinToString(" ")
        val lower = texts.map { it.lowercase() }
        val allCommon = lower.all { lexicon.isCommon(generator.knownId(it)) }
        val allKnown = lower.all { generator.knownId(it) >= 0 }
        if (parts.size == 3 && allKnown) return

        var cost = 0.0
        for (k in 0 until parts.size - 1) cost += boundaryCost(units[parts[k]], units[parts[k + 1]])
        if (allCommon) cost += 3.0
        // A very frequent word ("is", "to") is unlikely to be a stray piece of a longer one.
        val frequentParts = lower.count { lexicon.zipf(lexicon.id(it)) >= 5.5f }

        // The joined spelling, plus versions using another reading of one piece.
        val spellings = LinkedHashMap<String, Int>()
        spellings[lower.joinToString("")] = 0
        parts.forEachIndexed { k, unit ->
            lattice.readings[unit to unit + 1].orEmpty().filter { it.words.size == 1 }.forEach { r ->
                val variant = lower.toMutableList().also { it[k] = r.words[0].lowercase() }.joinToString("")
                spellings.getOrPut(variant) { r.rank }
            }
        }
        lattice.readings[start to end].orEmpty().filter { it.words.size == 1 }.forEach { r ->
            spellings.getOrPut(r.words[0].lowercase()) { r.rank }
        }

        for ((spelling, rank) in spellings) {
            val id = lexicon.id(spelling)
            val matches: List<Candidate> = if (id >= 0) {
                if (lexicon.isBlocked(id) || lexicon.zipf(id) < 2.8f) emptyList()
                else listOf(Candidate(spelling, id, 0.0))
            } else if (allKnown) {
                emptyList() // two real words only join into an exact dictionary word
            } else {
                candidates(spelling, false).filter { it.id >= 0 && it.total(false) <= 3.0 }.take(4)
            }
            for (c in matches) {
                // A join that also needs letters fixed is much less likely than an exact one.
                val inexact = if (c.cost > 0) 1.5 + frequentParts else 0.0
                offer(Edge(start, end, listOf(Word(c.word, c.id)), cost + CHANNEL_WEIGHT * c.cost + inexact + RANK_COST * rank, observed, Kind.JOIN))
            }
        }
    }

    /** How unlikely it is that the child put a break inside a word here, using the gap between word boxes. */
    private fun boundaryCost(left: Piece, right: Piece): Double {
        if (left.line != right.line) return 0.8
        var cost = 2.5
        val a = left.box
        val b = right.box
        val height = letterHeight
        if (a != null && b != null && height != null && height > 0) {
            val gap = (b.left - a.right) / height
            if (gap < 0.3f) cost -= 1.2 else if (gap > 1.0f) cost += 1.5
        }
        return cost
    }

    companion object {
        val SENTENCE_ENDS = setOf(".", "!", "?")
        private const val RANK_COST = 0.45
        private const val SPLIT_COST = 1.5
        private const val CHANNEL_WEIGHT = 1.2
        private const val NAME_LOG_P = -12.0
        private const val NAME_MAX_COST = 4.0
        private const val FIRST_WORD_NAME_LOG_P = -12.5
    }
}
