package com.NoteRep.engine

/**
 * Where a small word (a, an, the, to, is) may have been left out. A word is only offered when the
 * grammar slot fits these lists AND the bigram counts from the story corpus back it up.
 */
internal class MissingWords(private val lexicon: Lexicon, private val lm: LanguageModel) {
    class Insertion(val word: Word, val cost: Double)

    /** [after] is the recognised text following [next], if any. */
    fun before(prev: Int, next: Word, after: String?): List<Insertion> {
        if (prev < 2 || next.id < 0) return emptyList()
        val p = lexicon.words[prev]
        val w = next.text
        val out = ArrayList<Insertion>(2)

        fun offer(word: String, cost: Double) {
            val id = lexicon.id(word)
            if (lm.count(prev, id) >= 5 && lm.count(id, next.id) >= 1 && lm.count(prev, next.id) <= 1) {
                out.add(Insertion(Word(word, id), cost))
            }
        }
        // "to park my bike": a determiner after the word means it is being used as a verb, or already has one.
        if (w in NOUNS && p in BEFORE_ARTICLE && after?.lowercase() !in DETERMINERS) {
            offer(if (w.first() in "aeiou") "an" else "a", -0.3)
            offer("the", 0.8)
        }
        if (w in VERBS && p in BEFORE_TO) offer("to", 0.3)
        if (w in ADJECTIVES && p in BEFORE_IS) offer("is", 0.8)
        return out
    }

    private companion object {
        fun words(s: String) = s.trim().split(Regex("\\s+")).toHashSet()

        val NOUNS = words(
            """pen pencil card dog cat ball book bike kite car bird boat box toy doll frog rabbit horse cow pig duck
            hen egg apple banana biscuit cookie sandwich bag bus train plane house tree flower garden park zoo shop
            beach pool picture letter present gift balloon candle puppy kitten monkey lion tiger elephant snake
            turtle dragon robot king queen castle tornado storm river lake jungle farm playground library market
            girl boy man woman teacher doctor chair table door window hat coat shoe sock ruler rubber eraser crayon
            drawing painting""",
        )
        val BEFORE_ARTICLE = words(
            """get got have has had make made see saw want wanted need needed find found take took buy bought eat ate
            draw drew give gave ride rode read hold keep bring brought in on at with for to is was""",
        )
        val VERBS = words(
            """go play see eat get make be have read swim run ride draw buy sleep help watch sing dance visit find
            take give write look come""",
        )
        val BEFORE_TO = words("want wants wanted going like liked likes love loves need needs have has had got try tried")
        val ADJECTIVES = words("big small little happy sad nice good funny red blue green pretty kind tall short old new hot cold")
        val BEFORE_IS = words("he she it this that")
        val DETERMINERS = words("a an the my his her your our their its this that these those some")
    }
}
