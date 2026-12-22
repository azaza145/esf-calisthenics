package com.esf.calisthenics.core.avatar3d

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.esf.calisthenics.core.domain.avatar.Accessory
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AnimeLook
import com.esf.calisthenics.core.domain.avatar.EyeShape
import com.esf.calisthenics.core.domain.avatar.FaceMark

/**
 * Paints an anime face onto the body texture of the Quaternius base characters. The face sits in the
 * top-left of the 1024² texture (both bodies): eyes at x≈135 / 245, y≈183, mouth at y≈270. The realistic
 * features are flattened first, then the face is drawn mirror-symmetric around x = 190, with the seeded
 * one-sided details ([AnimeLook.mark]) added last.
 */
internal object AnimeFace {
    private const val CX = 190f
    private const val EYE_Y = 184f
    private const val EYE_DX = 56f

    fun paint(src: Bitmap, look: AnimeLook, skin: Int, female: Boolean): Bitmap {
        val bmp = src.copy(Bitmap.Config.ARGB_8888, true)
        val k = bmp.width / 1024f
        val c = Canvas(bmp)
        c.scale(k, k)
        flatten(c, skin)
        if (look.accessory == Accessory.HEADBAND) headband(c, look)
        // Both eyes and brows: draw the left one, then the same strokes mirrored.
        for (mirror in listOf(false, true)) {
            c.save()
            if (mirror) c.scale(-1f, 1f, CX, 0f)
            eye(c, look, female)
            brow(c, look, female)
            c.restore()
        }
        nose(c, skin)
        mouth(c, look, female)
        mark(c, look)
        // Soft anime blush on some faces.
        if (female || look.iris % 3 == 0) blush(c)
        return bmp
    }

    private fun paint(color: Int, stroke: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        if (stroke > 0f) { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    }

    /** Covers the painted realistic eyes, nose and lips with soft skin. */
    private fun flatten(c: Canvas, skin: Int) {
        val p = paint(skin).apply { maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL) }
        c.drawOval(RectF(CX - 125f, EYE_Y - 42f, CX + 125f, EYE_Y + 40f), p)
        c.drawOval(RectF(CX - 30f, 200f, CX + 30f, 250f), p)
        c.drawOval(RectF(CX - 52f, 250f, CX + 52f, 292f), p)
        c.drawOval(RectF(CX - 60f, 290f, CX + 60f, 330f), p)
    }

    private fun eye(c: Canvas, look: AnimeLook, female: Boolean) {
        val x = CX - EYE_DX
        val (w, h) = when (look.eyes) {
            EyeShape.ROUND -> 64f to 70f
            EyeShape.SHARP -> 70f to 50f
            EyeShape.CALM -> 62f to 42f
            EyeShape.FIERCE -> 68f to 46f
        }.let { (w, h) -> if (female) (w * 1.06f) to (h * 1.12f) else w to h }
        val top = EYE_Y - h * 0.55f
        val bottom = EYE_Y + h * 0.45f
        // Eye outline shape: the outer corner (towards smaller x) lifts for sharp / fierce eyes.
        val lift = when (look.eyes) { EyeShape.SHARP -> 10f; EyeShape.FIERCE -> 14f; else -> 0f }
        val shape = Path().apply {
            moveTo(x - w / 2, EYE_Y - lift)
            cubicTo(x - w / 2, top - lift * 0.5f, x + w / 2, top, x + w / 2, EYE_Y)
            cubicTo(x + w / 2, bottom, x - w / 2, bottom, x - w / 2, EYE_Y - lift)
            close()
        }
        c.drawPath(shape, paint(0xFFFDFBFF.toInt()))
        c.save()
        c.clipPath(shape)
        val iris = AnimeEngine.IRIS[look.iris].toInt()
        val r = h * 0.48f
        val ix = x + 2f
        val iy = EYE_Y + 2f
        val g = paint(iris).apply {
            shader = LinearGradient(ix, iy - r, ix, iy + r, darker(iris, 0.45f), lighter(iris, 0.25f), Shader.TileMode.CLAMP)
        }
        c.drawCircle(ix, iy, r, g)
        c.drawCircle(ix, iy, r, paint(darker(iris, 0.6f), 3f))
        c.drawCircle(ix, iy + 2f, r * 0.42f, paint(0xFF120E1C.toInt()))
        // Upper-lid shadow on the eyeball.
        c.drawRect(x - w, top - 20f, x + w, top + h * 0.18f, paint(0x33000000))
        c.restore()
        // Highlights: one big, one small (the anime "sparkle").
        c.drawCircle(ix - r * 0.35f, iy - r * 0.38f, r * 0.26f, paint(0xFFFFFFFF.toInt()))
        c.drawCircle(ix + r * 0.32f, iy + r * 0.30f, r * 0.12f, paint(0xEEFFFFFF.toInt()))
        // Lashes / lid lines.
        val lid = Path().apply {
            moveTo(x - w / 2 - 6f, EYE_Y - lift + 2f)
            cubicTo(x - w / 2, top - lift * 0.5f - 4f, x + w / 2, top - 4f, x + w / 2 + 4f, EYE_Y - 2f)
        }
        c.drawPath(lid, paint(0xFF15101C.toInt(), if (female) 9f else 7f))
        if (female) c.drawLine(x - w / 2 - 6f, EYE_Y - lift + 2f, x - w / 2 - 16f, EYE_Y - lift - 8f, paint(0xFF15101C.toInt(), 6f))
        val low = Path().apply {
            moveTo(x - w / 2 + 6f, bottom - 6f)
            quadTo(x, bottom + 4f, x + w / 2 - 4f, bottom - 8f)
        }
        c.drawPath(low, paint(0xAA3A2430.toInt(), 3f))
    }

    private fun brow(c: Canvas, look: AnimeLook, female: Boolean) {
        val x = CX - EYE_DX
        val y = EYE_Y - 58f
        val inner = x + 34f
        val outer = x - 38f
        // Determined brows: the inner end dips; soft brows: the inner end rises.
        val tilt = look.browAngle * 14f
        val p = Path().apply {
            moveTo(outer, y + 6f)
            quadTo(x, y - 8f, inner, y + tilt)
        }
        c.drawPath(p, paint(0xFF1E1520.toInt(), if (female) 6f else 10f))
    }

    private fun nose(c: Canvas, skin: Int) {
        c.drawLine(CX + 2f, 226f, CX + 8f, 240f, paint(darker(skin, 0.28f), 4f))
    }

    private fun mouth(c: Canvas, look: AnimeLook, female: Boolean) {
        val y = 272f
        val ink = 0xFF5A1E2A.toInt()
        when (look.eyes) {
            EyeShape.FIERCE -> {
                // Confident grin with a hint of teeth.
                val grin = Path().apply { moveTo(CX - 26f, y - 4f); quadTo(CX, y + 16f, CX + 26f, y - 4f); close() }
                c.drawPath(grin, paint(0xFFFFFFFF.toInt()))
                c.drawPath(grin, paint(ink, 4f))
            }
            EyeShape.CALM -> c.drawLine(CX - 14f, y, CX + 14f, y, paint(ink, 4f))
            else -> {
                val smile = Path().apply { moveTo(CX - 18f, y - 2f); quadTo(CX, y + 9f, CX + 18f, y - 2f) }
                c.drawPath(smile, paint(ink, if (female) 5f else 4f))
            }
        }
        if (female) c.drawOval(RectF(CX - 10f, y + 4f, CX + 10f, y + 10f), paint(0x55D9536F))
    }

    private fun blush(c: Canvas) {
        for (dx in listOf(-1f, 1f)) {
            val x = CX + dx * 78f
            val p = paint(0x66FF6F8F).apply { shader = RadialGradient(x, 228f, 26f, 0x66FF6F8F, 0x00FF6F8F, Shader.TileMode.CLAMP) }
            c.drawCircle(x, 228f, 26f, p)
        }
    }

    private fun headband(c: Canvas, look: AnimeLook) {
        val col = look.primary.toInt()
        c.drawRect(0f, 92f, 380f, 118f, paint(col))
        c.drawRect(0f, 92f, 380f, 96f, paint(lighter(col, 0.35f)))
        c.drawRect(0f, 114f, 380f, 118f, paint(darker(col, 0.35f)))
        // Small plate in the middle with an "E" mark (our own brand, not any series' symbol).
        c.drawRoundRect(RectF(CX - 22f, 94f, CX + 22f, 116f), 4f, 4f, paint(0xFFB8C4D6.toInt()))
        c.drawRoundRect(RectF(CX - 22f, 94f, CX + 22f, 116f), 4f, 4f, paint(0xFF5E6B80.toInt(), 2f))
        val e = paint(0xFF2A3140.toInt(), 3f)
        c.drawLine(CX - 7f, 99f, CX - 7f, 111f, e); c.drawLine(CX - 7f, 99f, CX + 8f, 99f, e)
        c.drawLine(CX - 7f, 105f, CX + 5f, 105f, e); c.drawLine(CX - 7f, 111f, CX + 8f, 111f, e)
    }

    private fun mark(c: Canvas, look: AnimeLook) {
        // Texture "left" (small x) is the athlete's right; flip for marks on their left.
        val side = if (look.markLeft) 1f else -1f
        val x = CX + side * EYE_DX
        when (look.mark) {
            FaceMark.NONE -> Unit
            FaceMark.SCAR -> {
                c.drawLine(x - 6f, EYE_Y - 52f, x + 10f, EYE_Y + 40f, paint(0xFFE7A0A0.toInt(), 7f))
                c.drawLine(x - 6f, EYE_Y - 52f, x + 10f, EYE_Y + 40f, paint(0x66702020, 2f))
                for (t in listOf(0.25f, 0.5f, 0.75f)) {
                    val sx = x - 6f + 16f * t; val sy = EYE_Y - 52f + 92f * t
                    c.drawLine(sx - 8f, sy, sx + 8f, sy - 2f, paint(0x99B86A6A.toInt(), 2.5f))
                }
            }
            FaceMark.CHEEK_STRIPES -> for (s in listOf(-1f, 1f)) {
                // One angular war-paint stripe under each eye.
                val cx = CX + s * EYE_DX
                val p = Path().apply { moveTo(cx - 18f * s, 222f); lineTo(cx + 22f * s, 214f); lineTo(cx + 16f * s, 226f); lineTo(cx - 18f * s, 230f); close() }
                c.drawPath(p, paint(look.primary.toInt()))
            }
            FaceMark.BEAUTY_MARK -> c.drawCircle(x + side * 22f, EYE_Y + 34f, 4f, paint(0xFF2A1A20.toInt()))
            FaceMark.BANDAGE -> {
                c.save(); c.rotate(-18f * side, x, 232f)
                c.drawRoundRect(RectF(x - 22f, 224f, x + 22f, 240f), 5f, 5f, paint(0xFFF2E3CF.toInt()))
                c.drawRoundRect(RectF(x - 22f, 224f, x + 22f, 240f), 5f, 5f, paint(0x55705030, 2f))
                c.drawLine(x - 6f, 226f, x + 6f, 238f, paint(0x88A08060.toInt(), 2f)); c.drawLine(x + 6f, 226f, x - 6f, 238f, paint(0x88A08060.toInt(), 2f))
                c.restore()
            }
            FaceMark.STAR_TATTOO -> {
                val p = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 11f else 4.5f
                    val a = Math.toRadians(-90.0 + i * 36.0)
                    val px = x + side * 34f + (r * Math.cos(a)).toFloat(); val py = EYE_Y + 30f + (r * Math.sin(a)).toFloat()
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close(); c.drawPath(p, paint(look.secondary.toInt().let { if (lum(it) > 0.8f) look.primary.toInt() else it }))
            }
        }
    }

    private fun lum(c: Int) = (0.2126f * ((c shr 16) and 0xff) + 0.7152f * ((c shr 8) and 0xff) + 0.0722f * (c and 0xff)) / 255f
    private fun mix(c: Int, t: Int, f: Float): Int {
        fun ch(s: Int) = ((((c shr s) and 0xff) * (1 - f) + ((t shr s) and 0xff) * f).toInt().coerceIn(0, 255)) shl s
        return (0xff shl 24) or ch(16) or ch(8) or ch(0)
    }
    fun darker(c: Int, f: Float) = mix(c, 0xFF000000.toInt(), f)
    fun lighter(c: Int, f: Float) = mix(c, 0xFFFFFFFF.toInt(), f)
}
