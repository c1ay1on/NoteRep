package com.NoteRep.layout

import com.NoteRep.model.Glyph
import com.NoteRep.model.GlyphSet
import com.NoteRep.model.InkPoint
import com.NoteRep.model.Stroke
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** A fake child's handwriting: wobbly, slanted letters that do not always touch the line. */
object FakeGlyphs {
    const val CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,!?'\"-:"

    fun set(seed: Long = 7, chars: String = CHARS, variants: Int = 3): GlyphSet {
        val random = Random(seed)
        return GlyphSet("fake-child", chars.associateWith { c -> List(variants) { glyph(c, random) } })
    }

    private fun glyph(c: Char, random: Random): Glyph {
        val base = BuiltInAlphabet.glyph(c)!!
        val slant = random.nextFloat() * 0.16f - 0.04f
        val widen = 0.9f + random.nextFloat() * 0.3f
        val phase = random.nextFloat() * 6f
        // Simulates an uncorrected capture: the whole letter floats or sinks a little.
        val float = if (c.isDigit() || (c.isLetter() && c !in "gjpqyJQfz")) random.nextFloat() * 0.3f - 0.15f else 0f

        val strokes = base.strokes.map { stroke ->
            val dense = mutableListOf(stroke.points.first())
            for (i in 1 until stroke.points.size) {
                val a = stroke.points[i - 1]
                val b = stroke.points[i]
                val n = ceil(hypot(b.x - a.x, b.y - a.y) / 0.1f).toInt().coerceAtLeast(1)
                for (s in 1..n) dense += InkPoint(a.x + (b.x - a.x) * s / n, a.y + (b.y - a.y) * s / n, 0)
            }
            Stroke(
                dense.map {
                    InkPoint(
                        it.x * widen - it.y * slant + 0.035f * sin(it.y * 5f + phase),
                        it.y + 0.025f * sin(it.x * 7f + phase) + float,
                        0,
                    )
                },
            )
        }
        val minX = strokes.minOf { s -> s.points.minOf { it.x } }
        val maxX = strokes.maxOf { s -> s.points.maxOf { it.x } }
        val shifted = strokes.map { s -> Stroke(s.points.map { InkPoint(it.x - minX, it.y, 0) }) }
        return Glyph(c, shifted, maxX - minX)
    }
}
