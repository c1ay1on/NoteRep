package com.NoteRep.engine

/**
 * Double Metaphone (Lawrence Philips, 2000): a primary and an alternate "how it sounds" key.
 * Keys are kept up to six characters, longer than the classic four, to separate longer words.
 */
internal object DoubleMetaphone {
    data class Keys(val primary: String, val alternate: String) {
        fun matches(other: Keys) = primary.isNotEmpty() &&
            (primary == other.primary || primary == other.alternate ||
                alternate == other.primary || alternate == other.alternate)
    }

    private const val MAX = 6
    private const val VOWELS = "AEIOUY"

    fun encode(word: String): Keys = Encoder(word.uppercase().filter { it in 'A'..'Z' }).run()

    private class Encoder(private val s: String) {
        private val p = StringBuilder()
        private val a = StringBuilder()
        private var pos = 0
        private val last = s.length - 1
        private val slavoGermanic = 'W' in s || 'K' in s || "CZ" in s || "WITZ" in s
        private val germanic = s.startsWith("SCH")

        private fun at(i: Int): Char = if (i in s.indices) s[i] else ' '
        private fun vowel(i: Int) = i in s.indices && s[i] in VOWELS
        private fun has(start: Int, vararg options: String): Boolean =
            start >= 0 && options.any { s.startsWith(it, start) }

        private fun add(primary: String, alternate: String = primary) {
            p.append(primary)
            a.append(alternate)
        }

        /** Adds one code and skips a doubled letter. */
        private fun simple(code: String, vararg doubles: Char) {
            add(code)
            pos += if (at(pos + 1) in doubles) 2 else 1
        }

        fun run(): Keys {
            if (has(0, "GN", "KN", "PN", "WR", "PS")) pos = 1
            if (at(0) == 'X') {
                add("S")
                pos = 1
            }
            while (pos < s.length && (p.length < MAX || a.length < MAX)) {
                when (s[pos]) {
                    'A', 'E', 'I', 'O', 'U', 'Y' -> {
                        if (pos == 0) add("A")
                        pos++
                    }
                    'B' -> simple("P", 'B')
                    'C' -> c()
                    'D' -> d()
                    'F' -> simple("F", 'F')
                    'G' -> g()
                    'H' -> if ((pos == 0 || vowel(pos - 1)) && vowel(pos + 1)) {
                        add("H")
                        pos += 2
                    } else pos++
                    'J' -> j()
                    'K' -> simple("K", 'K')
                    'L' -> l()
                    'M' -> {
                        add("M")
                        val silentB = has(pos - 1, "UMB") && (pos + 1 == last || has(pos + 2, "ER"))
                        pos += if (at(pos + 1) == 'M' || silentB) 2 else 1
                    }
                    'N' -> simple("N", 'N')
                    'P' -> if (at(pos + 1) == 'H') {
                        add("F")
                        pos += 2
                    } else simple("P", 'P', 'B')
                    'Q' -> simple("K", 'Q')
                    'R' -> {
                        val french = pos == last && !slavoGermanic && has(pos - 2, "IE") && !has(pos - 4, "ME", "MA")
                        if (french) add("", "R") else add("R")
                        pos += if (at(pos + 1) == 'R') 2 else 1
                    }
                    'S' -> sLetter()
                    'T' -> t()
                    'V' -> simple("F", 'V')
                    'W' -> w()
                    'X' -> {
                        if (!(pos == last && (has(pos - 3, "IAU", "EAU") || has(pos - 2, "AU", "OU")))) add("KS")
                        pos += if (at(pos + 1) == 'C' || at(pos + 1) == 'X') 2 else 1
                    }
                    'Z' -> z()
                    else -> pos++
                }
            }
            return Keys(p.toString().take(MAX), a.toString().take(MAX))
        }

        private fun c() {
            val germanAch = pos > 1 && !vowel(pos - 2) && has(pos - 1, "ACH") && at(pos + 2) != 'I' &&
                (at(pos + 2) != 'E' || has(pos - 2, "BACHER", "MACHER"))
            when {
                germanAch -> { add("K"); pos += 2 }
                pos == 0 && has(pos, "CAESAR") -> { add("S"); pos += 2 }
                has(pos, "CHIA") -> { add("K"); pos += 2 }
                has(pos, "CH") -> ch()
                has(pos, "CZ") && !has(pos - 2, "WICZ") -> { add("S", "X"); pos += 2 }
                has(pos + 1, "CIA") -> { add("X"); pos += 3 }
                has(pos, "CC") && !(pos == 1 && at(0) == 'M') -> cc()
                has(pos, "CK", "CG", "CQ") -> { add("K"); pos += 2 }
                has(pos, "CI", "CE", "CY") -> {
                    if (has(pos, "CIO", "CIE", "CIA")) add("S", "X") else add("S")
                    pos += 2
                }
                else -> {
                    add("K")
                    pos += when {
                        has(pos + 1, " C", " Q", " G") -> 3
                        at(pos + 1) in "CKQ" && !has(pos + 1, "CE", "CI") -> 2
                        else -> 1
                    }
                }
            }
        }

        private fun ch() {
            val greekStart = pos == 0 &&
                (has(pos + 1, "HARAC", "HARIS", "HOR", "HYM", "HIA", "HEM")) && !has(0, "CHORE")
            val hard = germanic || has(pos - 2, "ORCHES", "ARCHIT", "ORCHID") || at(pos + 2) in "TS" ||
                ((pos == 0 || at(pos - 1) in "AOUE") && (at(pos + 2) in "LRNMBHFVW " || pos + 1 == last))
            when {
                pos > 0 && has(pos, "CHAE") -> add("K", "X")
                greekStart -> add("K")
                hard -> add("K")
                pos > 0 -> if (has(0, "MC")) add("K") else add("X", "K")
                else -> add("X")
            }
            pos += 2
        }

        private fun cc() {
            if (at(pos + 2) in "IEH" && !has(pos + 2, "HU")) {
                if ((pos == 1 && at(pos - 1) == 'A') || has(pos - 1, "UCCEE", "UCCES")) add("KS") else add("X")
                pos += 3
            } else {
                add("K")
                pos += 2
            }
        }

        private fun d() {
            when {
                has(pos, "DG") -> if (at(pos + 2) in "IEY") {
                    add("J")
                    pos += 3
                } else {
                    add("TK")
                    pos += 2
                }
                has(pos, "DT", "DD") -> { add("T"); pos += 2 }
                else -> { add("T"); pos++ }
            }
        }

        private fun g() {
            val next = at(pos + 1)
            when {
                next == 'H' -> gh()
                next == 'N' -> {
                    if (pos == 1 && vowel(0) && !slavoGermanic) add("KN", "N")
                    else if (!has(pos + 2, "EY") && next != 'Y' && !slavoGermanic) add("N", "KN")
                    else add("KN")
                    pos += 2
                }
                has(pos + 1, "LI") && !slavoGermanic -> { add("KL", "L"); pos += 2 }
                pos == 0 && (next == 'Y' ||
                    has(pos + 1, "ES", "EP", "EB", "EL", "EY", "IB", "IL", "IN", "IE", "EI", "ER")) -> {
                    add("K", "J")
                    pos += 2
                }
                (has(pos + 1, "ER") || next == 'Y') && !has(0, "DANGER", "RANGER", "MANGER") &&
                    at(pos - 1) !in "EI" && !has(pos - 1, "RGY", "OGY") -> {
                    add("K", "J")
                    pos += 2
                }
                next in "EIY" || has(pos - 1, "AGGI", "OGGI") -> {
                    if (germanic || has(pos + 1, "ET")) add("K")
                    else if (has(pos + 1, "IER")) add("J")
                    else add("J", "K")
                    pos += 2
                }
                else -> simple("K", 'G')
            }
        }

        private fun gh() {
            when {
                pos > 0 && !vowel(pos - 1) -> add("K")
                pos == 0 -> if (at(pos + 2) == 'I') add("J") else add("K")
                (pos > 1 && at(pos - 2) in "BHD") || (pos > 2 && at(pos - 3) in "BHD") ||
                    (pos > 3 && at(pos - 4) in "BH") -> {} // silent, as in "bough"
                pos > 2 && at(pos - 1) == 'U' && at(pos - 3) in "CGLRT" -> add("F") // "laugh", "cough"
                pos > 0 && at(pos - 1) != 'I' -> add("K")
            }
            pos += 2
        }

        private fun j() {
            if (has(pos, "JOSE")) {
                if (s.length == 4) add("H") else add("J", "H")
                pos++
                return
            }
            when {
                pos == 0 -> add("J", "A")
                vowel(pos - 1) && !slavoGermanic && at(pos + 1) in "AO" -> add("J", "H")
                pos == last -> add("J", "")
                at(pos + 1) !in "LTKSNMBZ" && at(pos - 1) !in "SKL" -> add("J")
            }
            pos += if (at(pos + 1) == 'J') 2 else 1
        }

        private fun l() {
            if (at(pos + 1) != 'L') {
                add("L")
                pos++
                return
            }
            val spanish = (pos == s.length - 3 && has(pos - 1, "ILLO", "ILLA", "ALLE")) ||
                ((has(s.length - 2, "AS", "OS") || at(last) in "AO") && has(pos - 1, "ALLE"))
            if (spanish) add("L", "") else add("L")
            pos += 2
        }

        private fun sLetter() {
            when {
                has(pos - 1, "ISL", "YSL") -> pos++
                pos == 0 && has(pos, "SUGAR") -> { add("X", "S"); pos++ }
                has(pos, "SH") -> {
                    if (has(pos + 1, "HEIM", "HOEK", "HOLM", "HOLZ")) add("S") else add("X")
                    pos += 2
                }
                has(pos, "SIO", "SIA") -> {
                    if (slavoGermanic) add("S") else add("S", "X")
                    pos += 3
                }
                (pos == 0 && at(pos + 1) in "MNLW") || at(pos + 1) == 'Z' -> {
                    add("S", "X")
                    pos += if (at(pos + 1) == 'Z') 2 else 1
                }
                has(pos, "SC") -> sc()
                else -> {
                    if (pos == last && has(pos - 2, "AI", "OI")) add("", "S") else add("S")
                    pos += if (at(pos + 1) in "SZ") 2 else 1
                }
            }
        }

        private fun sc() {
            when {
                at(pos + 2) == 'H' -> if (has(pos + 3, "OO", "ER", "EN", "UY", "ED", "EM")) {
                    if (has(pos + 3, "ER", "EN")) add("X", "SK") else add("SK")
                } else if (pos == 0 && !vowel(3) && at(3) != 'W') add("X", "S") else add("X")
                at(pos + 2) in "IEY" -> add("S")
                else -> add("SK")
            }
            pos += 3
        }

        private fun t() {
            when {
                has(pos, "TION", "TIA", "TCH") -> { add("X"); pos += 3 }
                has(pos, "TH", "TTH") -> {
                    if (has(pos + 2, "OM", "AM") || germanic) add("T") else add("0", "T")
                    pos += 2
                }
                else -> simple("T", 'T', 'D')
            }
        }

        private fun w() {
            when {
                has(pos, "WR") -> { add("R"); pos += 2 }
                pos == 0 && (vowel(pos + 1) || has(pos, "WH")) -> {
                    if (vowel(pos + 1)) add("A", "F") else add("A")
                    pos++
                }
                (pos == last && vowel(pos - 1)) ||
                    has(pos - 1, "EWSKI", "EWSKY", "OWSKI", "OWSKY") || germanic -> {
                    add("", "F")
                    pos++
                }
                has(pos, "WICZ", "WITZ") -> { add("TS", "FX"); pos += 4 }
                else -> pos++
            }
        }

        private fun z() {
            if (at(pos + 1) == 'H') {
                add("J")
                pos += 2
                return
            }
            if (has(pos + 1, "ZO", "ZI", "ZA") || (slavoGermanic && pos > 0 && at(pos - 1) != 'T')) add("S", "TS")
            else add("S")
            pos += if (at(pos + 1) == 'Z') 2 else 1
        }
    }
}
