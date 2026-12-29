package com.esf.calisthenics.hub

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.esf.calisthenics.core.domain.growth.AthleteReport
import java.io.File

/** A4 pages, black on white, with the text broken into lines and a section title never alone at the foot of a page. */
internal object ReportPdf {
    private const val W = 595
    private const val H = 842
    private const val EDGE = 44f

    fun write(context: Context, title: String, date: String, sections: List<AthleteReport.Section>): Uri {
        val pdf = PdfDocument()
        fun ink(size: Float, bold: Boolean = false, tone: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = tone; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        val head = ink(13f, bold = true); val body = ink(10.5f); val small = ink(8.5f, tone = Color.DKGRAY)
        val bar = Paint().apply { color = 0xFFE07B1F.toInt() }; val rail = Paint().apply { color = 0xFFE6E6E6.toInt() }
        val wide = (W - 2 * EDGE).toInt()
        fun block(text: String, ink: TextPaint) = StaticLayout.Builder.obtain(text, 0, text.length, ink, wide).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build()
        var number = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun turn() {
            page?.let { pdf.finishPage(it) }
            number++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(W, H, number).create()).also { it.canvas.drawText("$title · $date · page $number", EDGE, H - 24f, small) }
            y = EDGE
        }
        fun room(h: Float) { if (y + h > H - 46f) turn() }
        fun put(l: StaticLayout, after: Float) { room(l.height.toFloat()); page!!.canvas.run { save(); translate(EDGE, y); l.draw(this); restore() }; y += l.height + after }
        turn()
        put(block(title, ink(19f, bold = true)), 2f); put(block(date, small), 8f)
        sections.forEach { s ->
            val h = block(s.title, head)
            room(h.height + 60f)
            y += 8f; put(h, 3f)
            s.lines.forEach { line ->
                put(block(line.text, body), 2f)
                line.share?.let { x -> room(8f); page!!.canvas.drawRect(EDGE, y, EDGE + wide, y + 3f, rail); page!!.canvas.drawRect(EDGE, y, EDGE + wide * x, y + 3f, bar); y += 8f }
            }
            put(block(s.source, small), 6f)
        }
        put(block(AthleteReport.FOOTER, small), 0f)
        pdf.finishPage(page)
        val file = File(File(context.cacheDir, "share").apply { mkdirs() }, "esf_athlete_report.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    }
}
