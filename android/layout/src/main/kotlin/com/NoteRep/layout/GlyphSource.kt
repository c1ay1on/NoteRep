package com.NoteRep.layout

import com.NoteRep.model.Glyph
import com.NoteRep.model.GlyphSet
import java.text.Normalizer
import kotlin.math.min
import kotlin.random.Random

internal class Pt(val x: Float, val y: Float)

/** A glyph's strokes in glyph units, with its centreline bounds. */
internal class Shape(val strokes: List<List<Pt>>) {
    val minX = strokes.minOf { s -> s.minOf { it.x } }
    val maxX = strokes.maxOf { s -> s.maxOf { it.x } }
    val minY = strokes.minOf { s -> s.minOf { it.y } }
    val maxY = strokes.maxOf { s -> s.maxOf { it.y } }

    fun map(f: (Pt) -> Pt) = Shape(strokes.map { s -> s.map(f) })
}

internal class Resolved(val shape: Shape, val synthetic: Boolean)

/** Picks a shape for each character: the child's own, then a case fallback, then built-in. */
internal class GlyphSource(private val set: GlyphSet, private val random: Random) {
    private val lastVariant = HashMap<Char, Int>()

    fun resolve(char: Char): Resolved {
        own(char)?.let { return Resolved(it, false) }
        otherCase(char)?.let { return Resolved(it, true) }
        BuiltInAlphabet.glyph(char)?.let { return Resolved(shapeOf(it)!!, true) }
        // Accented letters: draw the plain letter, preferably the child's own.
        val base = Normalizer.normalize(char.toString(), Normalizer.Form.NFD).first()
        if (base != char) return Resolved(resolve(base).shape, true)
        return Resolved(shapeOf(BuiltInAlphabet.unknown)!!, true)
    }

    /** One of the child's variants, never the same one twice in a row for a character. */
    private fun own(char: Char): Shape? {
        val variants = set.glyphs[char]?.mapNotNull { shapeOf(it) }.orEmpty()
        if (variants.isEmpty()) return null
        if (variants.size == 1) return variants[0]
        val last = lastVariant[char]
        val choices = variants.indices.filter { it != last }
        val pick = choices[random.nextInt(choices.size)]
        lastVariant[char] = pick
        return variants[pick]
    }

    /** 'a' scaled up for a missing 'A', or 'A' scaled down for a missing 'a'. */
    private fun otherCase(char: Char): Shape? {
        if (!char.isLetter()) return null
        val other = if (char.isUpperCase()) char.lowercaseChar() else char.uppercaseChar()
        if (other == char) return null
        val source = own(other) ?: return null

        val top = if (char.isUpperCase() || char in ASCENDERS) CAP_TOP else X_TOP
        val bottom = if (char in DESCENDERS) DESCENDER else 0f
        val height = source.maxY - source.minY
        if (height < 0.01f) return source
        val k = (bottom - top) / height
        return source.map { Pt((it.x - source.minX) * k, bottom + (it.y - source.maxY) * k) }
    }

    private fun shapeOf(glyph: Glyph): Shape? {
        val strokes = glyph.strokes
            .map { s -> s.points.filter { it.x.isFinite() && it.y.isFinite() }.map { Pt(it.x, it.y) } }
            .filter { it.isNotEmpty() }
        if (strokes.isEmpty()) return null
        val shape = Shape(strokes)
        // Guard against a badly captured glyph running over neighbouring lines.
        var k = 1f
        if (shape.minY < HIGHEST) k = min(k, HIGHEST / shape.minY)
        if (shape.maxY > LOWEST) k = min(k, LOWEST / shape.maxY)
        return if (k == 1f) shape else shape.map { Pt(it.x * k, it.y * k) }
    }

    companion object {
        const val X_TOP = -1.0f
        const val CAP_TOP = -1.6f
        const val DESCENDER = 0.6f
        const val HIGHEST = -2.2f
        const val LOWEST = 1.0f
        const val ASCENDERS = "bdfhklt"
        const val DESCENDERS = "gjpqy"
    }
}
