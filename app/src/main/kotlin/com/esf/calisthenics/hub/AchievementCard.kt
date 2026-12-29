package com.esf.calisthenics.hub

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.esf.calisthenics.core.designsystem.Hall
import com.esf.calisthenics.core.designsystem.avatar.drawPortrait
import com.esf.calisthenics.core.designsystem.challenge.drawSilhouette
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.story.Achievement
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete

/** One achievement as a picture for a feed (4:5): the hall at night, the move or the athlete in the light of the window. */
object AchievementCard {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    private val ivory = Color(0xFFF1ECE0)
    private val brass = Color(0xFFE2B66B)
    private val muted = Color(0xFFAEB2C2)
    private val night = Color(0xFF0C0E14)

    fun render(a: Athlete, x: Achievement): Bitmap {
        val img = ImageBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(img)
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()
        // The clock in the window shows when it was done.
        val minutes = x.atMillis?.let { java.util.Calendar.getInstance().run { timeInMillis = it; get(java.util.Calendar.HOUR_OF_DAY) * 60 + get(java.util.Calendar.MINUTE) } } ?: (23 * 60 + 50)
        val hall = Hall.picture(WIDTH, HEIGHT, minutes).asImageBitmap()
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w, h)) {
            drawImage(hall, dstSize = IntSize(WIDTH, HEIGHT), filterQuality = FilterQuality.High)
            val pic = x.skillId?.let { SkillPictograms.forSkill(it) }
            if (pic != null) inset(230f, 190f, 230f, h - 190f - 620f) {
                drawRect(Brush.radialGradient(listOf(brass.copy(alpha = 0.34f), Color.Transparent), center, size.minDimension * 0.62f), topLeft = Offset(-230f, -190f), size = Size(w, h))
                // A brass edge on the side of the light, then the dark body.
                translate(-5f, -5f) { drawSilhouette(pic, brass, brass.copy(alpha = 0.8f)) }
                drawSilhouette(pic, night, Color(0xFF39414F), Color(0xFF1A202C))
            } else portrait(a)
            // The words stand on a floor that fades to night.
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.35f to night.copy(alpha = 0.86f), 1f to night, startY = 720f, endY = h), Offset(0f, 720f), Size(w, h - 720f))
            frame()

            text(canvas, "ESF CALISTHENICS", 84f, 128f, 30f, brass, wide = true)
            text(canvas, x.kind.label.uppercase(), w - 84f, 128f, 30f, muted, Paint.Align.RIGHT, wide = true)
            text(canvas, x.number, w / 2, 945f, 132f, brass, Paint.Align.CENTER, room = w - 200f)
            text(canvas, x.title, w / 2, 1035f, 66f, ivory, Paint.Align.CENTER, room = w - 200f)
            text(canvas, x.detail, w / 2, 1092f, 36f, muted, Paint.Align.CENTER, bold = false, room = w - 200f)
            drawLine(brass.copy(alpha = 0.6f), Offset(w / 2 - 90f, 1130f), Offset(w / 2 + 90f, 1130f), 3f)
            text(canvas, "${a.name.ifBlank { "Athlete" }} · ${a.tier.displayName}", w / 2, 1188f, 42f, ivory, Paint.Align.CENTER, room = w - 200f)
            val day = x.atMillis?.takeIf { it > 0 }?.let { PassportCard.day(it) + " · " }.orEmpty()
            text(canvas, "$day${x.proof} · ${Passports.number(a.id)}", w / 2, 1238f, 27f, muted, Paint.Align.CENTER, bold = false, room = w - 200f)
        }
        return img.asAndroidBitmap()
    }

    /** What goes with the picture. */
    fun words(x: Achievement): String = when (x.kind) {
        Achievement.Kind.SKILL -> "I unlocked ${x.title}: ${x.number}."
        Achievement.Kind.RECORD -> "My best: ${x.number}, ${x.title}."
        Achievement.Kind.LEVEL -> "My level is verified: ${x.title}, ${x.number}."
        Achievement.Kind.STREAK -> "My training streak: ${x.number}."
        Achievement.Kind.TRAININGS -> if (x.number == "1") "I finished my first workout." else "I finished ${x.number} workouts."
    } + " With ESF Calisthenics."

    /** The athlete in a pointed window, for what has no move of its own. */
    private fun DrawScope.portrait(a: Athlete) {
        val spec = AvatarEngine.forAthlete(a)
        val box = Rect(320f, 200f, 760f, 800f)
        val window = arch(box)
        clipPath(window) {
            val k = maxOf(box.width / 200f, box.height / 240f)
            translate(box.left + (box.width - 200f * k) / 2, box.top + (box.height - 240f * k) / 2) { scale(k, pivot = Offset.Zero) { drawPortrait(spec, AnimeEngine.look(spec), null, 0.25f, true, tint = 0f) } }
        }
        drawPath(window, brass, style = Stroke(7f))
    }

    /** Two arcs that meet in a point, on two straight sides. */
    private fun arch(r: Rect) = Path().apply {
        val spring = r.top + r.width * 0.72f
        moveTo(r.left, r.bottom)
        lineTo(r.left, spring)
        quadraticTo(r.left + r.width * 0.06f, r.top + r.width * 0.22f, r.center.x, r.top)
        quadraticTo(r.right - r.width * 0.06f, r.top + r.width * 0.22f, r.right, spring)
        lineTo(r.right, r.bottom)
        close()
    }

    /** A double line with cut corners, the same on every side. */
    private fun DrawScope.frame() {
        fun cut(m: Float, c: Float) = Path().apply {
            moveTo(m + c, m); lineTo(size.width - m - c, m); lineTo(size.width - m, m + c); lineTo(size.width - m, size.height - m - c)
            lineTo(size.width - m - c, size.height - m); lineTo(m + c, size.height - m); lineTo(m, size.height - m - c); lineTo(m, m + c); close()
        }
        drawPath(cut(36f, 46f), brass.copy(alpha = 0.9f), style = Stroke(4f))
        drawPath(cut(50f, 46f), brass.copy(alpha = 0.35f), style = Stroke(2f))
    }

    /** [room]: a long text gets smaller until it fits. */
    private fun text(canvas: Canvas, s: String, x: Float, y: Float, size: Float, color: Color, align: Paint.Align = Paint.Align.LEFT, bold: Boolean = true, wide: Boolean = false, room: Float = Float.MAX_VALUE) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb(); textSize = size; textAlign = align
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (wide) letterSpacing = 0.12f
        }
        val width = paint.measureText(s)
        if (width > room) paint.textSize = size * room / width
        canvas.nativeCanvas.drawText(s, x, y, paint)
    }
}
