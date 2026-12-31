package com.NoteRep.engine

import com.NoteRep.model.EditType

/**
 * How likely a dyslexic child is to write [observed] when they mean [intended]: a weighted Damerau edit
 * distance with multi-letter sound spellings. Cost is in natural-log units; lower means more likely.
 * The operations on the cheapest path are what the engine reports as the edit types.
 */
internal object ChannelModel {
    /** [usedSpelling]: a sound spelling rule applied. [usedSound]: only letters that can sound alike. */
    data class Result(val cost: Double, val edits: Set<EditType>, val usedSound: Boolean, val usedSpelling: Boolean)

    private const val VOWELS = "aeiou"

    /** Letters that are mirror images or rotations of each other, with the cost of confusing them. */
    private val REVERSALS: Map<String, Double> = buildMap {
        fun pair(x: Char, y: Char, cost: Double) {
            put("$x$y", cost)
            put("$y$x", cost)
        }
        pair('b', 'd', 1.4)
        pair('p', 'q', 1.2)
        pair('d', 'p', 2.2)
        pair('b', 'p', 1.4)
        pair('m', 'w', 2.2)
        pair('n', 'u', 2.2)
        pair('s', 'z', 1.6)
    }

    /** Sound-alike letters and recogniser look-alikes: cheaper than a random slip, but not reversals. */
    private val NEAR: Map<String, Double> = buildMap {
        fun pair(x: Char, y: Char, cost: Double) {
            put("$x$y", cost)
            put("$y$x", cost)
        }
        pair('c', 'k', 1.8)
        pair('c', 's', 2.0)
        pair('g', 'j', 2.0)
        pair('k', 'q', 2.0)
        pair('f', 'v', 2.6)
        pair('t', 'd', 3.2)
        pair('i', 'y', 1.8)
        pair('0', 'o', 0.8)
        pair('1', 'l', 0.8)
        pair('1', 'i', 0.8)
        pair('5', 's', 0.8)
        pair('3', 'e', 0.8)
        pair('6', 'b', 1.0)
        pair('9', 'g', 1.0)
        pair('9', 'q', 1.0)
        pair('2', 'z', 1.0)
    }

    private class Rule(val observed: String, val intended: String, val cost: Double)

    /** "child wrote" to "meant". */
    private val RULES: List<Rule> = """
        f ph 0.9; ph f 1.6; k ck 0.8; ck c 1.0; k c 1.0; c k 1.3; c ck 1.2; ck k 1.0; k ch 1.6
        shun tion 1.0; shon tion 1.0; shen tion 1.4; sh ti 2.2
        uf ough 1.4; uff ough 1.2; off ough 1.6; of ough 2.0; oph ough 1.6; ow ough 2.0; o ough 2.2
        uf augh 1.6; arf augh 1.8; aff augh 1.6
        ee ea 1.0; ea ee 1.0; ee ie 1.2; ie ee 1.6; ee y 1.3; y ee 2.0; e ea 1.4; ea e 1.6; e ee 1.4
        e ie 1.3; ei ie 0.8; ie ei 0.8; ey ay 1.4
        ai ay 1.0; ay ai 1.0; a ai 1.8; e ai 1.7; a ay 1.8; e ay 2.2; ai a 1.8; ay a 1.8
        oa o 1.6; o oa 1.6; o ow 1.6; ow ou 1.2; ou ow 1.2; oy oi 1.0; oi oy 1.0; aw or 1.6; or aw 1.6
        oo u 1.2; u oo 1.2; oo ew 1.4; ew oo 1.4; u ew 1.6; u ou 1.6; oo ou 1.4
        ud ould 0.9; ood ould 1.1
        er ur 0.9; ur er 0.9; ir er 0.9; er ir 0.9; ur ir 0.9; ir ur 0.9; er or 1.5; or er 1.7; ar er 1.7
        er ear 1.5; ur or 1.5
        ar a 1.6; a ar 1.6
        f th 1.8; v th 2.0; d th 2.4; n kn 1.2; r wr 1.2; w wh 0.9; m mb 1.2; n gn 1.4
        j g 1.3; j dge 1.4; g dge 1.6; g j 1.7; s c 1.2; c s 1.6; z s 1.1; s z 1.6
        kw qu 1.2; cw qu 1.4; ks x 1.2; cks x 1.2
        igh ie 2.0; i igh 1.6; y igh 1.8; ie igh 1.5; ite ight 1.0
        o au 1.4; os aus 1.6; u o 1.9; o a 2.3; a o 2.5; a u 2.5; u a 2.5
        le al 1.6; al le 1.6; el le 1.0; le el 1.2; il le 1.6
        ing in 1.4; in ing 1.2
    """.split(';', '\n').mapNotNull { entry ->
        val parts = entry.trim().split(' ')
        if (parts.size == 3) Rule(parts[0], parts[1], parts[2].toDouble()) else null
    }

    private val RULES_BY_END: Map<Char, List<Rule>> = RULES.groupBy { it.intended.last() }

    /** Short vowels children most often swap. */
    private val CLOSE_VOWELS = setOf("ae", "ea", "ei", "ie", "ou", "uo", "au", "ua")

    private fun substitution(o: Char, w: Char): Double =
        REVERSALS["$o$w"] ?: NEAR["$o$w"]
            ?: if (o in VOWELS && w in VOWELS) (if ("$o$w" in CLOSE_VOWELS) 2.5 else 3.2) else 5.5

    /** The child left out [w]`[j]`. */
    private fun omission(w: String, j: Int): Double {
        val c = w[j]
        val prev = w.getOrElse(j - 1) { ' ' }
        val next = w.getOrElse(j + 1) { ' ' }
        return when {
            c == '\'' -> 0.6
            c == prev || c == next -> 1.2
            c == 'e' && j == w.lastIndex -> 1.4
            (c == 'h' && (prev == 'w' || prev == 'g')) || (c == 'k' && j == 0 && next == 'n') ||
                (c == 'w' && j == 0 && next == 'r') || (c == 'b' && prev == 'm') ||
                (c == 'g' && next == 'n') -> 1.6
            c in VOWELS -> 2.4
            else -> 3.0
        }
    }

    /** The child added [o]`[i]`. */
    private fun addition(o: String, i: Int): Double {
        val c = o[i]
        val prev = o.getOrElse(i - 1) { ' ' }
        val next = o.getOrElse(i + 1) { ' ' }
        return when {
            c == '\'' -> 0.8
            c == prev || c == next -> 1.3
            c == 'e' && i == o.lastIndex -> 1.6
            c in VOWELS -> 2.8
            else -> 3.5
        }
    }

    private const val TRANSPOSE = 2.0

    /** Rule spellings that are a normal way to write the same first sound. */
    private val SAME_START = setOf("f", "k", "c", "j", "g", "s", "n", "r", "w", "kw", "cw")

    /** Children usually start a word correctly, so changing the first letter costs more. */
    private const val FIRST_LETTER = 1.0

    private const val SUB = 1
    private const val ADD = 2
    private const val OMIT = 3
    private const val SWAP = 4
    private const val RULE = 5
    private const val MATCH = 0

    fun compare(observed: String, intended: String): Result {
        val o = observed
        val w = intended
        val m = o.length
        val n = w.length
        val cost = Array(m + 1) { DoubleArray(n + 1) { Double.MAX_VALUE } }
        val op = Array(m + 1) { IntArray(n + 1) }
        val rule = Array(m + 1) { arrayOfNulls<Rule>(n + 1) }
        cost[0][0] = 0.0

        for (i in 0..m) for (j in 0..n) {
            fun offer(fromI: Int, fromJ: Int, step: Double, kind: Int, used: Rule? = null) {
                val first = if (kind != MATCH && kind != SWAP && fromI == 0 && fromJ == 0) {
                    val reversal = kind == SUB && "${o[0]}${w[0]}" in REVERSALS
                    if (reversal || used?.observed in SAME_START) 0.0 else FIRST_LETTER
                } else 0.0
                val total = cost[fromI][fromJ] + step + first
                if (total < cost[i][j]) {
                    cost[i][j] = total
                    op[i][j] = kind
                    rule[i][j] = used
                }
            }
            if (i > 0 && j > 0) {
                if (o[i - 1] == w[j - 1]) offer(i - 1, j - 1, 0.0, MATCH)
                else offer(i - 1, j - 1, substitution(o[i - 1], w[j - 1]), SUB)
            }
            if (i > 0) offer(i - 1, j, addition(o, i - 1), ADD)
            if (j > 0) offer(i, j - 1, omission(w, j - 1), OMIT)
            if (i > 1 && j > 1 && o[i - 1] == w[j - 2] && o[i - 2] == w[j - 1] && o[i - 1] != o[i - 2]) {
                offer(i - 2, j - 2, TRANSPOSE, SWAP)
            }
            if (i > 0 && j > 0) {
                RULES_BY_END[w[j - 1]]?.forEach { r ->
                    val a = i - r.observed.length
                    val b = j - r.intended.length
                    if (a >= 0 && b >= 0 && o.startsWith(r.observed, a) && w.startsWith(r.intended, b)) {
                        offer(a, b, r.cost, RULE, r)
                    }
                }
            }
        }

        val edits = LinkedHashSet<EditType>()
        var usedSound = false
        var usedSpelling = false
        var i = m
        var j = n
        while (i > 0 || j > 0) {
            when (op[i][j]) {
                MATCH -> { i--; j-- }
                SUB -> {
                    val pair = "${o[i - 1]}${w[j - 1]}"
                    when {
                        pair in REVERSALS -> edits.add(EditType.REVERSAL)
                        o[i - 1] in VOWELS && w[j - 1] in VOWELS -> { edits.add(EditType.PHONETIC); usedSound = true }
                        pair in NEAR -> { edits.add(EditType.OTHER); usedSound = true }
                        else -> edits.add(EditType.OTHER)
                    }
                    i--; j--
                }
                ADD -> { edits.add(if (o[i - 1] == '\'') EditType.OTHER else EditType.EXTRA_LETTER); i-- }
                OMIT -> { edits.add(if (w[j - 1] == '\'') EditType.OTHER else EditType.MISSING_LETTER); j-- }
                SWAP -> { edits.add(EditType.LETTER_ORDER); i -= 2; j -= 2 }
                else -> {
                    val r = rule[i][j]!!
                    edits.add(EditType.PHONETIC)
                    usedSpelling = true
                    i -= r.observed.length
                    j -= r.intended.length
                }
            }
        }
        return Result(cost[m][n], edits, usedSound, usedSpelling)
    }

    /** True if the two readings differ only by shapes a handwriting recogniser tends to confuse. */
    fun looksLikeRecogniserSlip(top: String, other: String): Boolean {
        fun shape(s: String) = s.lowercase()
            .replace("rn", "m").replace("cl", "d").replace("vv", "w")
            .map {
                when (it) {
                    'o', '0', 'a' -> 'o'
                    'i', 'l', '1' -> 'l'
                    'u', 'v' -> 'v'
                    'c', 'e' -> 'c'
                    'h', 'n' -> 'n'
                    '5' -> 's'
                    '9' -> 'g'
                    else -> it
                }
            }.joinToString("")
        return shape(top) == shape(other)
    }
}
