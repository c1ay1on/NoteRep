package com.NoteRep.pdf

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.NoteRep.layout.PathOp
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/** Lexend, loaded from the library's Java resources so no Android Context is needed. */
internal object Fonts {
    val regular: Typeface by lazy { load("Lexend-Regular.ttf") }
    val semiBold: Typeface by lazy { load("Lexend-SemiBold.ttf") }

    private fun load(name: String): Typeface {
        val stream = Fonts::class.java.getResourceAsStream("/com/NoteRep/pdf/fonts/$name")
            ?: error("Bundled font $name is missing")
        // java.io.tmpdir is the app's cache directory on Android.
        val file = File.createTempFile("noterep-font", ".ttf")
        try {
            stream.use { input -> file.outputStream().use { input.copyTo(it) } }
            return Typeface.createFromFile(file)
        } finally {
            file.delete()
        }
    }
}

private fun textPaint(style: TextStyle) =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = if (style.bold) Fonts.semiBold else Fonts.regular
        textSize = style.size
        color = style.colour
        letterSpacing = style.letterSpacing
    }

internal object AndroidTextMeasurer : TextMeasurer {
    override fun width(text: String, style: TextStyle): Float = textPaint(style).measureText(text)
}

internal object AndroidPdfWriter {
    /** Writes the pages as a PDF. The caller owns [out] and closes it. */
    fun write(pages: List<Page>, out: OutputStream) {
        val document = PdfDocument()
        try {
            pages.forEachIndexed { i, page ->
                val info = PdfDocument.PageInfo.Builder(page.width.roundToInt(), page.height.roundToInt(), i + 1).create()
                val target = document.startPage(info)
                draw(target.canvas, page)
                document.finishPage(target)
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    private fun draw(canvas: Canvas, page: Page) {
        canvas.drawColor(page.background)
        for (op in page.ops) {
            when (op) {
                is Draw.Line -> {
                    val paint = strokePaint(op.colour, op.width)
                    paint.strokeCap = Paint.Cap.BUTT
                    if (op.dashed) paint.pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
                    // drawPath, not drawLine: path effects are reliable on paths.
                    val path = Path()
                    path.moveTo(op.x1, op.y1)
                    path.lineTo(op.x2, op.y2)
                    canvas.drawPath(path, paint)
                }
                is Draw.Ink -> drawInk(canvas, op)
                is Draw.Text -> canvas.drawText(op.text, op.x, op.baseline, textPaint(op.style))
            }
        }
    }

    private fun strokePaint(colour: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = colour
    }

    private fun drawInk(canvas: Canvas, ink: Draw.Ink) {
        val only = ink.ops.singleOrNull()
        if (only is PathOp.MoveTo) {
            // A single point has no length to stroke, so draw the dot itself.
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.colour }
            canvas.drawCircle(only.x, only.y, ink.width / 2, fill)
            return
        }
        val path = Path()
        for (op in ink.ops) {
            when (op) {
                is PathOp.MoveTo -> path.moveTo(op.x, op.y)
                is PathOp.LineTo -> path.lineTo(op.x, op.y)
                is PathOp.QuadTo -> path.quadTo(op.cx, op.cy, op.x, op.y)
            }
        }
        canvas.drawPath(path, strokePaint(ink.colour, ink.width))
    }
}
