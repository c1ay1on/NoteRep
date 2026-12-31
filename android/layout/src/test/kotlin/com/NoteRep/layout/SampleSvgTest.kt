package com.NoteRep.layout

import com.NoteRep.model.PageSpec
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Writes SVG snapshots to build/samples/ so the result can be checked by eye. */
class SampleSvgTest {
    private val samples = mapOf(
        "sentences" to "I would ask my Dad to get a pen and make a card. " +
            "When I was playing on my birthday it was not big enough!",
        "story" to "A tornado struck. My big brother started to panic. The dog ran to the park. " +
            "I saw a pig. \"Quick!\" said Dad. We don\u2019t like storms, do we?",
        "stress" to "Supercalifragilisticexpialidocious_and_pneumonoultramicroscopicsilicovolcanoconiosis " +
            "is long. Zebras jump quickly: 0123456789. " + "The lazy dog sleeps all day. ".repeat(14),
    )

    @Test fun writeSamples() {
        val dir = File("build/samples").apply { mkdirs() }
        val spec = PageSpec()
        // Q and Z are left out of the fake child's set to show the fallbacks.
        val child = FakeGlyphs.set(chars = FakeGlyphs.CHARS.filterNot { it in "QZ" })
        for ((name, text) in samples) {
            val svg = toSvg(HandwritingLayouter().layout(text, child, spec, 2026), spec)
            File(dir, "$name.svg").writeText(svg)
            assertTrue(svg.startsWith("<svg") && svg.contains("<path"))
        }
    }
}
