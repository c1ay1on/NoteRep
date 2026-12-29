package com.NoteRep.pdf

import com.NoteRep.layout.PathOp
import java.io.File
import java.util.Base64

/** Draws composed pages side by side as SVG (build/preview/) to check them without a device. */
internal fun writePreview(name: String, pages: List<Page>) {
    fun colour(c: Int) = String.format("#%06X", c and 0xFFFFFF)
    fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun font(file: String) = Base64.getEncoder().encodeToString(
        TtfMeasurer::class.java.getResourceAsStream("/com/NoteRep/pdf/fonts/$file")!!.use { it.readBytes() },
    )

    val width = pages.sumOf { it.width.toDouble() + 12 }
    val out = StringBuilder()
    out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$width\" height=\"${pages[0].height}\">")
    out.append("<style>@font-face{font-family:Lexend;src:url(data:font/ttf;base64,${font("Lexend-Regular.ttf")})}</style>")
    pages.forEachIndexed { i, page ->
        out.append("<g transform=\"translate(${i * (page.width + 12)} 0)\">")
        out.append("<rect width=\"${page.width}\" height=\"${page.height}\" fill=\"${colour(page.background)}\"/>")
        for (op in page.ops) {
            when (op) {
                is Draw.Line -> out.append(
                    "<line x1=\"${op.x1}\" y1=\"${op.y1}\" x2=\"${op.x2}\" y2=\"${op.y2}\" stroke=\"${colour(op.colour)}\" " +
                        "stroke-width=\"${op.width}\"${if (op.dashed) " stroke-dasharray=\"4 3\"" else ""}/>",
                )
                is Draw.Ink -> {
                    val only = op.ops.singleOrNull()
                    if (only is PathOp.MoveTo) {
                        out.append("<circle cx=\"${only.x}\" cy=\"${only.y}\" r=\"${op.width / 2}\" fill=\"${colour(op.colour)}\"/>")
                    } else {
                        val d = op.ops.joinToString("") {
                            when (it) {
                                is PathOp.MoveTo -> "M${it.x} ${it.y}"
                                is PathOp.LineTo -> "L${it.x} ${it.y}"
                                is PathOp.QuadTo -> "Q${it.cx} ${it.cy} ${it.x} ${it.y}"
                            }
                        }
                        out.append(
                            "<path d=\"$d\" fill=\"none\" stroke=\"${colour(op.colour)}\" stroke-width=\"${op.width}\" " +
                                "stroke-linecap=\"round\" stroke-linejoin=\"round\"/>",
                        )
                    }
                }
                is Draw.Text -> out.append(
                    "<text x=\"${op.x}\" y=\"${op.baseline}\" font-family=\"Lexend\" font-size=\"${op.style.size}\" " +
                        "font-weight=\"${if (op.style.bold) 600 else 400}\" fill=\"${colour(op.style.colour)}\" " +
                        "letter-spacing=\"${op.style.letterSpacing * op.style.size}\">${escape(op.text)}</text>",
                )
            }
        }
        out.append("</g>")
    }
    File("build/preview").apply { mkdirs() }.resolve("$name.svg").writeText(out.append("</svg>").toString())
}
