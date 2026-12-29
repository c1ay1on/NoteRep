package com.NoteRep.pdf

import java.nio.ByteBuffer

/** Real Lexend advance widths, read from the bundled TTFs, so JVM wrapping tests are realistic. */
internal class TtfMeasurer : TextMeasurer {
    private class Font(name: String) {
        private val data = ByteBuffer.wrap(
            TtfMeasurer::class.java.getResourceAsStream("/com/NoteRep/pdf/fonts/$name")!!.use { it.readBytes() },
        )
        private val tables = (0 until u16(4)).associate { i ->
            val entry = 12 + 16 * i
            String(ByteArray(4) { data.get(entry + it) }) to data.getInt(entry + 8)
        }
        private val unitsPerEm = u16(tables.getValue("head") + 18)
        private val metrics = u16(tables.getValue("hhea") + 34)

        private fun u16(at: Int) = data.getShort(at).toInt() and 0xFFFF

        private fun glyphIndex(code: Int): Int {
            val cmap = tables.getValue("cmap")
            val sub = (0 until u16(cmap + 2))
                .map { cmap + data.getInt(cmap + 8 + 8 * it) }
                .first { u16(it) == 4 }
            val segments = u16(sub + 6) / 2
            for (i in 0 until segments) {
                if (code > u16(sub + 14 + 2 * i)) continue
                val start = u16(sub + 16 + 2 * segments + 2 * i)
                if (code < start) return 0
                val delta = u16(sub + 16 + 4 * segments + 2 * i)
                val rangeAt = sub + 16 + 6 * segments + 2 * i
                val range = u16(rangeAt)
                if (range == 0) return (code + delta) and 0xFFFF
                val glyph = u16(rangeAt + range + 2 * (code - start))
                return if (glyph == 0) 0 else (glyph + delta) and 0xFFFF
            }
            return 0
        }

        fun advance(c: Char) = u16(tables.getValue("hmtx") + 4 * minOf(glyphIndex(c.code), metrics - 1)).toFloat() / unitsPerEm
    }

    private val regular = Font("Lexend-Regular.ttf")
    private val semiBold = Font("Lexend-SemiBold.ttf")

    override fun width(text: String, style: TextStyle): Float {
        val font = if (style.bold) semiBold else regular
        return text.fold(0f) { sum, c -> sum + (font.advance(c) + style.letterSpacing) * style.size }
    }
}
