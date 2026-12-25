package com.esf.calisthenics.hub

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.designsystem.avatar.drawPortrait
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.story.Passport
import com.esf.calisthenics.core.domain.story.PassportStamp
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** The athlete's passport page, drawn as one picture: the same on the screen and when it is shared. */
object PassportCard {
    const val WIDTH = 1080
    const val HEIGHT = 1500

    private val paper = Color(0xFFF3EFE2)
    private val ink = Color(0xFF1D2433)
    private val faded = Color(0xFF6A7080)

    fun render(athlete: Athlete, growth: GrowthState, passport: Passport, photo: Bitmap? = null): Bitmap {
        val img = ImageBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(img)
        val spec = AvatarEngine.forAthlete(athlete)
        val aura = Cosmetics.byId(growth.equippedAura)?.let { Color(it.argb.toInt()) }
        val tier = AvatarPalette.tierColor(passport.tier)
        val dark = Color(tier.red * 0.35f, tier.green * 0.35f, tier.blue * 0.35f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            drawRoundRect(paper, size = size, cornerRadius = CornerRadius(56f))
            waves(tier.copy(alpha = 0.20f))
            // Cover band.
            clipRect(0f, 0f, size.width, 170f) { drawRoundRect(Brush.horizontalGradient(0f to dark, 0.6f to dark, 1f to tier), size = Size(size.width, 260f), cornerRadius = CornerRadius(56f)) }
            text(canvas, "ESF CALISTHENICS", 56f, 72f, 34f, Color.White.copy(alpha = 0.9f), wide = true)
            text(canvas, "ATHLETE PASSPORT", 56f, 134f, 56f, Color.White, wide = true)
            // Picture.
            val left = 56f
            val top = 220f
            val w = 380f
            val h = 470f
            val own = athlete.photo
            if (photo != null && own != null) drawPhoto(photo, own, PhotoFrame.PASSPORT, Offset(left, top), Size(w, h))
            else clipRect(left, top, left + w, top + h) {
                val k = maxOf(w / 200f, h / 240f)
                translate(left + (w - 200f * k) / 2, top + (h - 240f * k) / 2) { scale(k, pivot = Offset.Zero) { drawPortrait(spec, AnimeEngine.look(spec), aura, 0.25f, true, tint = 0f) } }
            }
            drawRect(dark, Offset(left, top), Size(w, h), style = Stroke(6f))
            // What it says.
            val x = 480f
            val room = WIDTH - x - 56f
            fun field(label: String, value: String, y: Float, big: Float = 44f, color: Color = ink) {
                text(canvas, label, x, y, 24f, faded, wide = true)
                text(canvas, value, x, y + big + 6f, big, color, room = room)
            }
            field("NAME", passport.name.ifBlank { "Athlete" }, 244f, 58f)
            field("PASSPORT NUMBER", passport.number, 352f)
            field("LEVEL", passport.tier.displayName, 442f, color = dark)
            field("TITLE AND ELO", "${passport.title} · ${passport.elo}", 532f)
            field("SINCE", passport.issuedAtMillis?.let { day(it) } ?: "Today", 622f)
            if (passport.verified) stamp(canvas, "VERIFIED", "", Offset(left + w / 2, top + h - 24f), Color(0xFFB3261E), 310f, 88f, -8f)
            // Stamps.
            text(canvas, "STAMPS", left, 790f, 28f, faded, wide = true)
            drawLine(faded.copy(alpha = 0.5f), Offset(left, 806f), Offset(WIDTH - left, 806f), 2f)
            val colors = listOf(Color(0xFF1F4E9E), Color(0xFFB3261E), Color(0xFF1C6B45), Color(0xFF6A2C91), Color(0xFF8A4B08), Color(0xFF0B6470))
            for (i in 0 until Passports.PAGE) {
                val at = Offset(56f + 161f + (i % 3) * 323f, 905f + (i / 3) * 186f)
                val s = passport.stamps.getOrNull(i)
                if (s != null) stamp(canvas, s.title.uppercase(), detail(s), at, colors[i], 296f, 140f, TILT[i])
                else {
                    drawRoundRect(faded.copy(alpha = 0.18f), at - Offset(140f, 65f), Size(280f, 130f), CornerRadius(18f), style = Stroke(3f))
                    if (passport.stamps.size == i) text(canvas, "Your next stamp", at.x, at.y + 9f, 26f, faded.copy(alpha = 0.8f), align = Paint.Align.CENTER)
                }
            }
            // The lines a machine would read.
            clipRect(0f, 1240f, size.width, size.height) { drawRoundRect(Color(0xFFE4DECB), Offset(0f, 1100f), Size(size.width, 400f), CornerRadius(56f)) }
            passport.code.forEachIndexed { i, line -> text(canvas, line, WIDTH / 2f, 1320f + i * 66f, 50f, ink, align = Paint.Align.CENTER, mono = true, room = WIDTH - 112f) }
            text(canvas, "Made in the ESF app. Not an official identity document.", WIDTH / 2f, 1456f, 26f, faded, align = Paint.Align.CENTER, bold = false)
        }
        return img.asAndroidBitmap()
    }

    fun day(millis: Long): String = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(millis))

    private val TILT = floatArrayOf(-6f, 4f, -3f, 5f, -4f, 7f)

    private fun detail(s: PassportStamp) = s.detail + (s.atMillis?.takeIf { it > 0 }?.let { " · ${day(it)}" } ?: "")

    /** The fine wavy lines of a passport page. */
    private fun DrawScope.waves(color: Color) {
        for (k in 0 until 34) {
            val y0 = 150f + k * 40f
            val path = Path()
            for (i in 0..60) {
                val x = size.width * i / 60
                val y = y0 + 26f * sin(i / 60f * 4 * PI.toFloat() + k * 0.35f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2f))
        }
    }

    private fun DrawScope.stamp(canvas: Canvas, title: String, detail: String, at: Offset, color: Color, w: Float, h: Float, tilt: Float) {
        val n = canvas.nativeCanvas
        n.save()
        n.rotate(tilt, at.x, at.y)
        val faint = color.copy(alpha = 0.85f)
        val corner = at - Offset(w / 2, h / 2)
        drawRoundRect(paper.copy(alpha = 0.75f), corner, Size(w, h), CornerRadius(20f))
        drawRoundRect(faint, corner, Size(w, h), CornerRadius(20f), style = Stroke(6f))
        drawRoundRect(faint, corner + Offset(10f, 10f), Size(w - 20f, h - 20f), CornerRadius(12f), style = Stroke(2f))
        text(canvas, title, at.x, if (detail.isEmpty()) at.y + 17f else at.y + 4f, if (detail.isEmpty()) 48f else 38f, faint, align = Paint.Align.CENTER, room = w - 44f)
        if (detail.isNotEmpty()) text(canvas, detail, at.x, at.y + 42f, 24f, faint, align = Paint.Align.CENTER, room = w - 40f)
        n.restore()
    }

    /** [room] makes a long text smaller until it fits. */
    private fun text(
        canvas: Canvas, s: String, x: Float, y: Float, size: Float, color: Color, align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = true, mono: Boolean = false, wide: Boolean = false, room: Float = Float.MAX_VALUE,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb(); textSize = size; textAlign = align
            typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (wide) letterSpacing = 0.08f
        }
        val width = paint.measureText(s)
        if (width > room) paint.textSize = size * room / width
        canvas.nativeCanvas.drawText(s, x, y, paint)
    }
}
