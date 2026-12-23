package com.esf.calisthenics.hub

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.designsystem.avatar.drawPortrait
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import java.io.File

/** Shareable anime trading card (PNG) and its 9:16 story variant. Everything is drawn on the phone. */
object ShareCard {
    data class Info(val athlete: Athlete, val growth: GrowthState, val now: Long) {
        val spec = AvatarEngine.forAthlete(athlete)
        val look = AnimeEngine.look(spec)
        val challenge = Weekly.current(now)
        val myScore = growth.weekly[challenge.week] ?: 0
        val link = ChallengeLink.build(ChallengeLink.Payload(athlete.name, athlete.rating, athlete.tier, challenge.id, myScore))
        val planet = Ladder.planetScore(athlete)
        val frame = Cosmetics.byId(growth.equippedFrame)?.let { Color(it.argb.toInt()) }
        val aura = Cosmetics.byId(growth.equippedAura)?.let { Color(it.argb.toInt()) }
    }

    /** [story] = 1080 × 1920 (9:16 for Stories / Reels / TikTok), otherwise a 1080 × 1500 trading card. */
    fun render(info: Info, story: Boolean): Bitmap {
        val w = 1080f
        val h = if (story) 1920f else 1500f
        val img = androidx.compose.ui.graphics.ImageBitmap(w.toInt(), h.toInt())
        val canvas = Canvas(img)
        val tier = AvatarPalette.tierColor(info.spec.tier)
        val primary = Color(info.look.primary.toInt())
        val frame = info.frame ?: tier
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w, h)) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1440), Color(0xFF0B0A1A))), size = size)
            val top = if (story) 220f else 60f
            val cardW = 960f
            val cardH = 1380f
            val left = (w - cardW) / 2
            // Holo frame.
            drawRoundRect(Brush.linearGradient(listOf(frame, primary, Color(0xFFFF6FB5), frame), Offset(left, top), Offset(left + cardW, top + cardH)), Offset(left, top), Size(cardW, cardH), CornerRadius(48f))
            drawRoundRect(Color(0xFF100E22), Offset(left + 16, top + 16), Size(cardW - 32, cardH - 32), CornerRadius(36f))
            // Portrait window.
            val pw = cardW - 80
            val ph = 860f
            clipRect(left + 40, top + 150, left + 40 + pw, top + 150 + ph) {
                translate(left + 40, top + 150) {
                    val k = minOf(pw / 200f, ph / 240f)
                    translate((pw - 200f * k) / 2f, (ph - 240f * k) / 2f) {
                        scale(k, pivot = Offset.Zero) { drawPortrait(info.spec, info.look, info.aura, 0.25f, true) }
                    }
                }
            }
            drawRoundRect(frame, Offset(left + 40, top + 150), Size(pw, ph), CornerRadius(24f), style = Stroke(6f))
            // Stats band.
            drawRoundRect(Color(0xFF1C1838), Offset(left + 40, top + 1040), Size(pw, 280f), CornerRadius(24f))
            val n = canvas.nativeCanvas
            fun text(s: String, x: Float, y: Float, size: Float, color: Color, bold: Boolean = true, align: Paint.Align = Paint.Align.LEFT) {
                n.drawText(s, x, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color.toArgb(); textSize = size; textAlign = align
                    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
                })
            }
            text(info.athlete.name.uppercase().take(18), left + 56, top + 100, 64f, Color.White)
            text(info.look.archetype.displayName.uppercase(), left + cardW - 56, top + 92, 34f, primary, align = Paint.Align.RIGHT)
            val cols = listOf(
                "ELO" to info.athlete.rating.toString(),
                "TIER" to info.athlete.tier.displayName,
                "TITLE" to EloTitle.of(info.athlete.rating).displayName,
            )
            cols.forEachIndexed { i, (k, v) ->
                val cx = left + 40 + pw / 6 + i * pw / 3
                text(k, cx, top + 1100, 30f, Color(0xFFA9A6CC), align = Paint.Align.CENTER)
                text(v, cx, top + 1160, 50f, if (i == 0) Color(0xFFC6FF3D) else Color.White, align = Paint.Align.CENTER)
            }
            val record = info.planet?.let { "Planet score ${"%.0f".format(it)}% of world records" } ?: "Chasing world records"
            text(record, w / 2, top + 1230, 34f, Color(0xFFFFC94D), align = Paint.Align.CENTER)
            text("Weekly: ${info.challenge.title} · ${if (info.myScore > 0) "${info.myScore} ${info.challenge.unit}" else "not played yet"}", w / 2, top + 1285, 30f, Color(0xFFF4F2FF), bold = false, align = Paint.Align.CENTER)
            text(info.look.code, left + cardW - 48, top + cardH - 36, 26f, Color(0x99F4F2FF), bold = false, align = Paint.Align.RIGHT)
            text("ESF CALISTHENICS", left + 48, top + cardH - 36, 26f, Color(0xFFC6FF3D))
            if (story) {
                text("CAN YOU BEAT ME?", w / 2, 140f, 84f, Color.White, align = Paint.Align.CENTER)
                text("Tap my link · get ESF Calisthenics", w / 2, h - 120f, 40f, Color(0xFF2BE4FF), bold = false, align = Paint.Align.CENTER)
            }
        }
        return img.asAndroidBitmap()
    }

    fun save(context: Context, bmp: Bitmap, name: String): Uri {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
    }

    fun shareText(info: Info): String =
        "I'm ${info.athlete.name}, ${info.look.archetype.displayName} · Elo ${info.athlete.rating} on ESF Calisthenics. " +
            "This week: ${info.challenge.title}${if (info.myScore > 0) ", I did ${info.myScore} ${info.challenge.unit}" else ""}. " +
            "Beat me: ${info.link}"

    fun share(context: Context, uri: Uri, mime: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri("card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share your card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
