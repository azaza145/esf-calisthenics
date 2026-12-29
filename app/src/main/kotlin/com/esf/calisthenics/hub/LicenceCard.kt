package com.esf.calisthenics.hub

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.designsystem.avatar.drawPortrait
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.domain.story.Licence
import com.esf.calisthenics.core.domain.story.Licences
import com.esf.calisthenics.core.model.Athlete
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.floor

/** The athlete's licence: a dark metal card with their level's colour, drawn as one picture for the screen and for sharing. */
class LicenceCard(private val words: TextMeasurer) {
    private val ink = Color(0xFF11131C)
    private val pale = Color(0xFFF2EFE6)
    private val quiet = Color(0xFFA9AEBF)

    private fun paint(draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(WIDTH, HEIGHT).also {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(WIDTH.toFloat(), HEIGHT.toFloat()), draw)
    }

    fun front(l: Licence, a: Athlete, photo: Bitmap?): ImageBitmap = paint {
        val metal = AvatarPalette.tierColor(l.passport.tier)
        val bright = lerp(metal, Color.White, 0.28f)  // purple and blue are too dark for small letters
        plate(metal)
        // The sign of ESF: a bar, two rings and the way up between them.
        sign(Offset(1210f, 520f), 1f, metal.copy(alpha = 0.11f))
        word("ESF", 70f, 56f, 84f, bright, FontWeight.Black)
        word("ATHLETE LICENCE", 262f, 80f, 50f, pale, FontWeight.Bold, spread = 0.16f)
        bars(l.bars, metal)

        val at = Offset(70f, 200f)
        val frame = Size(520f, 520f / PhotoFrame.PASSPORT.aspect)
        val own = a.photo
        if (photo != null && own != null) drawPhoto(photo, own, PhotoFrame.PASSPORT, at, frame)
        else clipRect(at.x, at.y, at.x + frame.width, at.y + frame.height) {
            val spec = AvatarEngine.forAthlete(a)
            val k = maxOf(frame.width / 200f, frame.height / 240f)
            translate(at.x + (frame.width - 200f * k) / 2, at.y + (frame.height - 240f * k) / 2) { scale(k, pivot = Offset.Zero) { drawPortrait(spec, AnimeEngine.look(spec), null, 0.25f, true, tint = 0f) } }
        }
        drawRect(metal, at, frame, style = Stroke(8f))

        val x = 650f
        val room = WIDTH - x - 80f
        word(l.passport.name.ifBlank { "Athlete" }, x, 186f, 100f, pale, FontWeight.Black, room)
        word(l.passport.number, x, 316f, 62f, bright, FontWeight.Bold, room, mono = true)
        fun field(label: String, value: String, x: Float, y: Float, room: Float) {
            word(label, x, y, 32f, quiet, FontWeight.Medium, room, spread = 0.08f)
            word(value, x, y + 38f, 52f, pale, FontWeight.Bold, room)
        }
        field("LEVEL", l.passport.tier.displayName, x, 430f, 370f)
        field("ELO", "${l.passport.elo} · ${l.passport.title}", x + 400f, 430f, room - 400f)
        field("BEST AT", l.speciality ?: "Not tested yet", x, 562f, room)
        field("SINCE", l.passport.issuedAtMillis?.let(::day) ?: "Today", x, 694f, 450f)
        if (l.passport.verified) seal(Offset(1330f, 772f), metal)
        word("Made in the ESF app. Not an official identity document.", 70f, 912f, 32f, quiet, FontWeight.Normal, 1000f)
    }

    /** [code]: what a judge scans, or null while it is made or when this phone can't. */
    fun back(l: Licence, code: String?): ImageBitmap = paint {
        val metal = AvatarPalette.tierColor(l.passport.tier)
        val bright = lerp(metal, Color.White, 0.28f)  // purple and blue are too dark for small letters
        plate(metal)
        sign(Offset(1210f, 520f), 1f, metal.copy(alpha = 0.08f))
        val side = 780f
        drawRoundRect(Color.White, Offset(70f, 70f), Size(side, side), CornerRadius(28f))
        if (code != null) {
            val squares = Encoder.encode(code, ErrorCorrectionLevel.L).matrix
            val px = floor(side / (squares.width + 8))
            val from = 70f + (side - px * squares.width) / 2
            for (y in 0 until squares.width) for (x in 0 until squares.width) if (squares.get(x, y).toInt() == 1) drawRect(Color.Black, Offset(floor(from) + x * px, floor(from) + y * px), Size(px, px))
        } else word("No code yet", 300f, 430f, 60f, ink, FontWeight.Bold)
        word("Signed by this phone. Scan: Hub, Matches.", 70f, 886f, 36f, quiet, FontWeight.Medium, side)

        val x = 920f
        val room = WIDTH - x - 70f
        word("RECORDS", x, 76f, 40f, bright, FontWeight.Bold, spread = 0.16f)
        if (l.records.isEmpty()) word("Your first test fills this side.", x, 150f, 44f, pale, FontWeight.Medium, room)
        l.records.take(Licences.ON_CARD).forEachIndexed { i, r ->
            val y = 146f + i * 142f
            word(r.name, x, y, 40f, quiet, FontWeight.Medium, room)
            word(r.best, x, y + 44f, 60f, pale, FontWeight.Black, room - 150f)
            r.rank?.let { rank ->
                drawRoundRect(metal, Offset(x + room - 118f, y + 34f), Size(118f, 74f), CornerRadius(16f))
                word(rank, x + room - 118f + (118f - width(rank, 50f)) / 2, y + 41f, 50f, ink, FontWeight.Black)
            }
        }
        drawLine(metal.copy(alpha = 0.6f), Offset(x, 726f), Offset(x + room, 726f), 3f)
        word("JUDGED MATCHES", x, 748f, 34f, bright, FontWeight.Bold, spread = 0.1f)
        word(if (l.judged == 0) "None yet" else "${l.judged} · ${l.won} won", x, 792f, 56f, pale, FontWeight.Black, room)
        word(l.passport.number, x, 886f, 38f, quiet, FontWeight.Bold, room, mono = true)
    }

    private fun DrawScope.plate(metal: Color) {
        val edge = CornerRadius(72f)
        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, edge)) }
        clipPath(shape) {
            drawRect(Brush.linearGradient(0f to ink, 0.55f to lerp(ink, metal, 0.14f), 1f to lerp(ink, metal, 0.42f), start = Offset.Zero, end = Offset(size.width, size.height)))
            // Fine engraved lines, and two bands of light across the metal.
            for (k in 0..70) drawLine(metal.copy(alpha = 0.055f), Offset(k * 46f - 1000f, size.height), Offset(k * 46f, 0f), 2f)
            rotate(24f) { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent), 1040f, 1240f), Offset(1040f, -600f), Size(200f, 2400f)) }
            rotate(24f) { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Transparent), 1270f, 1330f), Offset(1270f, -600f), Size(60f, 2400f)) }
        }
        drawRoundRect(Brush.linearGradient(listOf(metal, lerp(metal, Color.White, 0.6f), lerp(metal, ink, 0.4f), metal)), Offset(9f, 9f), Size(size.width - 18f, size.height - 18f), CornerRadius(64f), style = Stroke(12f))
    }

    private fun DrawScope.sign(at: Offset, k: Float, color: Color) {
        val thick = 26f * k
        drawLine(color, at + Offset(-330f, -300f) * k, at + Offset(330f, -300f) * k, thick, StrokeCap.Round)
        for (s in listOf(-1f, 1f)) {
            drawLine(color, at + Offset(200f * s, -300f) * k, at + Offset(200f * s, -20f) * k, thick / 2)
            drawCircle(color, 110f * k, at + Offset(200f * s, 90f) * k, style = Stroke(thick))
        }
        val up = Path().apply {
            moveTo(at.x - 90f * k, at.y + 330f * k); lineTo(at.x, at.y + 210f * k); lineTo(at.x + 90f * k, at.y + 330f * k)
        }
        drawPath(up, color, style = Stroke(thick, cap = StrokeCap.Round))
    }

    /** One bar for each level, the ones to come are only outlined. */
    private fun DrawScope.bars(n: Int, metal: Color) {
        for (i in 0 until 4) {
            val p = Path().apply {
                val x = 1290f + i * 58f
                moveTo(x + 22f, 74f); lineTo(x + 58f, 74f); lineTo(x + 36f, 142f); lineTo(x, 142f); close()
            }
            if (i < n) drawPath(p, metal) else drawPath(p, metal.copy(alpha = 0.5f), style = Stroke(4f))
        }
    }

    private fun DrawScope.seal(at: Offset, metal: Color) = rotate(-10f, at) {
        val w = 370f
        drawRoundRect(ink.copy(alpha = 0.55f), at - Offset(w / 2, 58f), Size(w, 116f), CornerRadius(22f))
        drawRoundRect(metal, at - Offset(w / 2, 58f), Size(w, 116f), CornerRadius(22f), style = Stroke(7f))
        word("VERIFIED", at.x - width("VERIFIED", 58f, 0.06f) / 2, at.y - 36f, 58f, metal, FontWeight.Black, spread = 0.06f)
    }

    private fun style(size: Float, color: Color, weight: FontWeight, spread: Float, mono: Boolean) =
        TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = weight, letterSpacing = spread.em, fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif)

    private fun measure(s: String, style: TextStyle, room: Float = Float.MAX_VALUE) =
        words.measure(s, style, TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = if (room == Float.MAX_VALUE) Constraints() else Constraints(maxWidth = room.toInt()), density = Density(1f), layoutDirection = LayoutDirection.Ltr)

    private fun width(s: String, size: Float, spread: Float = 0f) = measure(s, style(size, ink, FontWeight.Black, spread, false)).size.width.toFloat()

    /** [room] makes a long text smaller, down to half, and then cuts it. */
    private fun DrawScope.word(s: String, x: Float, y: Float, size: Float, color: Color, weight: FontWeight, room: Float = Float.MAX_VALUE, spread: Float = 0f, mono: Boolean = false) {
        val wide = measure(s, style(size, color, weight, spread, mono)).size.width
        val fit = if (wide <= room) size else maxOf(size * 0.5f, size * room / wide * 0.98f)
        drawText(measure(s, style(fit, color, weight, spread, mono), room), topLeft = Offset(x, y + (size - fit) * 0.6f))
    }

    companion object {
        /** The shape of a bank card. */
        const val WIDTH = 1586
        const val HEIGHT = 1000
        fun day(millis: Long): String = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(millis))
    }
}

@Composable
internal fun rememberLicenceCard(): LicenceCard {
    // Only used for these pictures, away from the thread that draws. No cache, because one is not made for several threads.
    val words = rememberTextMeasurer(0)
    return remember(words) { LicenceCard(words) }
}

/** The card on the page. A tap turns it over. */
@Composable
internal fun LicencePicture(l: Licence, a: Athlete, turned: Boolean, onTurn: () -> Unit, modifier: Modifier = Modifier, photo: suspend () -> Bitmap?, code: () -> String?) {
    val card = rememberLicenceCard()
    val front by produceState<ImageBitmap?>(null, l, a) { value = withContext(Dispatchers.Default) { card.front(l, a, photo()) } }
    val back by produceState<ImageBitmap?>(null, l) { value = withContext(Dispatchers.Default) { card.back(l, runCatching(code).getOrNull()) } }
    val angle by animateFloatAsState(if (turned) 180f else 0f, if (LocalReducedMotion.current) snap() else tween(520), label = "licence")
    val behind = angle > 90f
    Box(
        modifier.aspectRatio(LicenceCard.WIDTH.toFloat() / LicenceCard.HEIGHT)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Turn the card over", onClick = onTurn)
            .semantics { contentDescription = if (turned) l.spokenBack else l.spoken }
            .graphicsLayer { rotationY = if (behind) angle - 180f else angle; cameraDistance = 16 * density },
    ) { (if (behind) back else front)?.let { Image(it, null, Modifier.fillMaxSize()) } }
}
