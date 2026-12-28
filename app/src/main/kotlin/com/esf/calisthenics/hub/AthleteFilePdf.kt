package com.esf.calisthenics.hub

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.esf.calisthenics.core.domain.growth.AthleteProjects
import java.io.File

/** The athlete's file on A4 pages, dark text on white so that it prints well. */
object AthleteFilePdf {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 54f
    private const val BRASS = 0xFF8A6420.toInt()

    fun save(context: Context, name: String, parts: List<AthleteProjects.Part>, note: String): Uri {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "esf_athlete_file.pdf")
        val pdf = PdfDocument()
        try {
            var number = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
            var y = MARGIN
            /** One paragraph. It goes to the next page whole when it doesn't fit. */
            fun write(text: String, size: Float, color: Int = 0xFF1B1B1F.toInt(), bold: Boolean = false, after: Float = 4f) {
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL) }
                val block = StaticLayout.Builder.obtain(text, 0, text.length, paint, (WIDTH - 2 * MARGIN).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
                if (y + block.height > HEIGHT - MARGIN && y > MARGIN) {
                    pdf.finishPage(page)
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++number).create())
                    y = MARGIN
                }
                page.canvas.save()
                page.canvas.translate(MARGIN, y)
                block.draw(page.canvas)
                page.canvas.restore()
                y += block.height + after
            }
            write("ATHLETE FILE", 10f, BRASS, bold = true)
            write(name, 26f, bold = true)
            write("Calisthenics", 12f, 0xFF55555E.toInt(), after = 10f)
            page.canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, Paint().apply { color = BRASS; strokeWidth = 1.5f })
            y += 14f
            parts.forEach { part ->
                write(part.title, 14f, BRASS, bold = true)
                part.lines.forEach { write(it, 11f) }
                y += 10f
            }
            write(note, 8.5f, 0xFF55555E.toInt())
            pdf.finishPage(page)
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    }
}
