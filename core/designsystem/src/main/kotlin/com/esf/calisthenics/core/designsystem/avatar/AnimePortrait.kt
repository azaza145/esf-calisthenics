package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.domain.avatar.Accessory
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AnimeHair
import com.esf.calisthenics.core.domain.avatar.AnimeLook
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.EyeShape
import com.esf.calisthenics.core.domain.avatar.FaceMark
import com.esf.calisthenics.core.model.Presentation
import kotlin.math.cos
import kotlin.math.sin

private val INK = Color(0xFF14101E)

/**
 * Anime bust portrait of the athlete: an original character drawn from [AnimeEngine.look]
 * (mirror-symmetric face, seeded asymmetric marks), with ki aura and speed lines from the tier.
 * Drawn in a 200 × 240 design space, scaled to the canvas.
 */
@Composable
fun AnimePortrait(
    spec: AvatarSpec,
    modifier: Modifier = Modifier,
    /** Overrides the aura colour (equipped cosmetic aura). */
    auraColor: Color? = null,
    animate: Boolean = true,
    background: Boolean = true,
) {
    val look = remember(spec) { AnimeEngine.look(spec) }
    val motion = animate && !LocalReducedMotion.current
    val t = if (motion) {
        rememberInfiniteTransition(label = "aura").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t").value
    } else 0.25f
    val desc = "${look.archetype.displayName} anime portrait"
    Canvas(modifier.semantics { contentDescription = desc }) {
        val k = minOf(size.width / 200f, size.height / 240f)
        translate((size.width - 200f * k) / 2f, (size.height - 240f * k) / 2f) {
            scale(k, pivot = Offset.Zero) { drawPortrait(spec, look, auraColor, t, background) }
        }
    }
}

/** [tint]: how much of the anime colour goes into the hair. 0 keeps the athlete's own hair colour, as a realistic athlete always does. */
fun DrawScope.drawPortrait(spec: AvatarSpec, look: AnimeLook, auraColor: Color?, t: Float, background: Boolean, tint: Float = if (spec.prefs.anime) 0.45f else 0f) {
    val skin = AvatarPalette.skin(spec)
    val primary = Color(look.primary.toInt())
    val secondary = Color(look.secondary.toInt())
    val aura = auraColor ?: AvatarPalette.tierColor(spec.tier)
    val hair = lerp(AvatarPalette.hairColor(spec), primary, tint).let { if (it.luminanceApprox() < 0.06f) it.lighten(0.12f) else it }
    val fem = spec.prefs.presentation == Presentation.FEM
    val p = 1f / 1f // design units

    if (background) {
        drawRect(Brush.verticalGradient(listOf(lerp(secondary, Color(0xFF0B0A1A), 0.55f), Color(0xFF0B0A1A))), size = Size(200f, 240f))
    }
    // Speed lines (Advanced / Legend, verified).
    if (look.speedLines) {
        val c = Offset(100f, 105f)
        for (i in 0 until 36) {
            val a = (i * 10f + t * 40f) * (Math.PI / 180f).toFloat()
            val r0 = 92f + (i * 37 % 11)
            drawLine(aura.copy(alpha = 0.18f + 0.12f * ((i * 7) % 3)), c + Offset(cos(a) * r0, sin(a) * r0), c + Offset(cos(a) * 220f, sin(a) * 220f), strokeWidth = 1.2f + (i % 3))
        }
    }
    // Ki aura: soft glow + flame tongues around the silhouette.
    if (look.aura > 0 || auraColor != null) {
        val strength = (if (look.aura == 0) 1 else look.aura) / 3f
        drawCircle(Brush.radialGradient(listOf(aura.copy(alpha = 0.55f * strength), Color.Transparent), Offset(100f, 120f), 120f), 120f, Offset(100f, 120f))
        val flames = Path()
        for (i in 0..18) {
            val x = 20f + i * 9f
            val h = 40f + 30f * sin(i * 1.7f + t * 6.283f) + 25f * strength + (if (i in 6..12) 40f else 0f)
            val base = 240f
            flames.moveTo(x - 7f, base)
            flames.quadraticTo(x - 6f, base - h * 0.6f, x + 3f * sin(t * 6.283f + i), base - h - 60f)
            flames.quadraticTo(x + 6f, base - h * 0.6f, x + 7f, base)
        }
        drawPath(flames, aura.copy(alpha = 0.35f * strength))
    }

    // Back hair (behind the head and shoulders).
    if (look.hair == AnimeHair.FLOWING || fem) {
        val back = Path().apply {
            moveTo(52f, 80f); cubicTo(40f, 140f, 44f, 190f, 58f, 210f); lineTo(142f, 210f); cubicTo(156f, 190f, 160f, 140f, 148f, 80f); close()
        }
        drawPath(back, hair.darken(0.7f)); drawPath(back, INK, style = ink(2.2f))
    }
    // Shoulders and outfit.
    val body = Path().apply {
        moveTo(14f, 240f); cubicTo(18f, 205f, 40f, 188f, 78f, 180f); lineTo(122f, 180f); cubicTo(160f, 188f, 182f, 205f, 186f, 240f); close()
    }
    drawPath(body, secondary.takeIf { it.luminanceApprox() > 0.05f } ?: secondary.lighten(0.15f))
    // Collar / gi edges in the archetype colour.
    val collar = Path().apply { moveTo(78f, 180f); lineTo(100f, 222f); lineTo(122f, 180f); lineTo(112f, 180f); lineTo(100f, 204f); lineTo(88f, 180f); close() }
    drawPath(collar, primary)
    drawPath(body, INK, style = ink(2.4f))
    if (look.accessory == Accessory.SCARF) {
        val scarf = Path().apply { moveTo(70f, 170f); cubicTo(90f, 186f, 110f, 186f, 130f, 170f); lineTo(134f, 186f); cubicTo(112f, 200f, 88f, 200f, 66f, 186f); close(); moveTo(120f, 184f); lineTo(150f, 236f); lineTo(134f, 238f); lineTo(112f, 190f); close() }
        drawPath(scarf, primary); drawPath(scarf, INK, style = ink(2f))
    }
    // Neck with cel shadow.
    drawRect(skin, Offset(87f, 130f), Size(26f, 54f))
    drawRect(skin.darken(0.78f), Offset(87f, 140f), Size(26f, 14f))
    drawLine(INK, Offset(87f, 132f), Offset(87f, 182f), 2f); drawLine(INK, Offset(113f, 132f), Offset(113f, 182f), 2f)

    // Ears.
    for (s in listOf(-1f, 1f)) {
        val ear = Path().apply { moveTo(100f + s * 37f, 100f); cubicTo(100f + s * 50f, 94f, 100f + s * 50f, 120f, 100f + s * 37f, 124f); close() }
        drawPath(ear, skin); drawPath(ear, INK, style = ink(2f))
    }
    // Face: soft jaw (rounder for feminine), pointed anime chin.
    val chinY = if (fem) 146f else 150f
    val face = Path().apply {
        moveTo(62f, 84f)
        cubicTo(62f, 44f, 138f, 44f, 138f, 84f)
        cubicTo(138f, if (fem) 116f else 112f, 120f, chinY - 12f, 100f, chinY)
        cubicTo(80f, chinY - 12f, 62f, if (fem) 116f else 112f, 62f, 84f)
        close()
    }
    drawPath(face, skin)
    // Cel shadow on the side away from the light + under the hair.
    clipPath(face) {
        drawPath(Path().apply { moveTo(124f, 60f); cubicTo(146f, 100f, 128f, 140f, 100f, 156f); lineTo(140f, 156f); lineTo(140f, 60f); close() }, skin.darken(0.86f))
        drawRect(skin.darken(0.8f), Offset(55f, 70f), Size(90f, 12f))
    }
    drawPath(face, INK, style = ink(2.4f))

    // Eyes + brows: drawn once, mirrored for symmetry.
    for (s in listOf(-1f, 1f)) eye(look, s, fem)
    // Nose and mouth.
    drawLine(skin.darken(0.62f), Offset(101f, 121f), Offset(104f, 127f), 2f, StrokeCap.Round)
    mouth(look, fem)
    if (fem || look.iris % 3 == 0) for (s in listOf(-1f, 1f)) {
        drawCircle(Brush.radialGradient(listOf(Color(0x66FF6F8F), Color.Transparent), Offset(100f + s * 25f, 124f), 10f), 10f, Offset(100f + s * 25f, 124f))
    }
    mark(look, primary, secondary)

    // Front hair.
    frontHair(look, hair)
    if (look.accessory == Accessory.HEADBAND) {
        val band = Path().apply { moveTo(60f, 76f); cubicTo(80f, 66f, 120f, 66f, 140f, 76f); lineTo(141f, 86f); cubicTo(120f, 76f, 80f, 76f, 59f, 86f); close() }
        drawPath(band, primary); drawPath(band, INK, style = ink(2f))
        drawRoundRect(Color(0xFFB8C4D6), Offset(88f, 70f), Size(24f, 12f), androidx.compose.ui.geometry.CornerRadius(2f))
        drawRoundRect(INK, Offset(88f, 70f), Size(24f, 12f), androidx.compose.ui.geometry.CornerRadius(2f), style = ink(1.4f))
        // Our own "E" mark.
        val e = INK.copy(alpha = 0.8f)
        drawLine(e, Offset(96f, 73f), Offset(96f, 79f), 1.4f); drawLine(e, Offset(96f, 73f), Offset(104f, 73f), 1.4f)
        drawLine(e, Offset(96f, 76f), Offset(102f, 76f), 1.4f); drawLine(e, Offset(96f, 79f), Offset(104f, 79f), 1.4f)
        // Tails flying to one side.
        val tails = Path().apply { moveTo(140f, 80f); cubicTo(160f, 84f, 170f, 96f, 182f, 92f); lineTo(178f, 100f); cubicTo(166f, 104f, 156f, 94f, 140f, 86f); close() }
        drawPath(tails, primary); drawPath(tails, INK, style = ink(1.6f))
    }
    if (look.accessory == Accessory.WRAPS || look.accessory == Accessory.GLOVES) {
        // Fists raised at the bottom corners: the fighter's pose.
        for (s in listOf(-1f, 1f)) {
            val cx = 100f + s * 70f
            drawRoundRect(if (look.accessory == Accessory.GLOVES) primary else Color(0xFFF2E3CF), Offset(cx - 16f, 200f), Size(32f, 30f), androidx.compose.ui.geometry.CornerRadius(9f))
            drawRoundRect(INK, Offset(cx - 16f, 200f), Size(32f, 30f), androidx.compose.ui.geometry.CornerRadius(9f), style = ink(2f))
            for (j in 1..3) drawLine(INK.copy(alpha = 0.5f), Offset(cx - 16f + j * 8f, 202f), Offset(cx - 16f + j * 8f, 212f), 1.2f)
        }
    }
    // Rim light on the lit edge (tier colour).
    drawPath(face, aura.copy(alpha = 0.55f), style = Stroke(1.2f))
}

private fun ink(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.eye(look: AnimeLook, s: Float, fem: Boolean) {
    val cx = 100f + s * 19f
    val cy = 108f
    val (w, h) = when (look.eyes) {
        EyeShape.ROUND -> 20f to 20f
        EyeShape.SHARP -> 22f to 14f
        EyeShape.CALM -> 19f to 12f
        EyeShape.FIERCE -> 21f to 13f
    }.let { (w, h) -> if (fem) (w * 1.06f) to (h * 1.2f) else w to h }
    val lift = when (look.eyes) { EyeShape.SHARP -> 3f; EyeShape.FIERCE -> 4.5f; else -> 0f }
    val outer = cx + s * w / 2
    val inner = cx - s * w / 2
    val shape = Path().apply {
        moveTo(inner, cy)
        cubicTo(inner, cy - h * 0.7f, outer, cy - h * 0.7f - lift, outer, cy - lift)
        cubicTo(outer, cy + h * 0.55f, inner, cy + h * 0.55f, inner, cy)
        close()
    }
    drawPath(shape, Color(0xFFFDFBFF))
    val iris = Color(AnimeEngine.IRIS[look.iris].toInt())
    val r = h * 0.62f
    clipPath(shape) {
        drawCircle(Brush.verticalGradient(listOf(iris.darken(0.45f), iris, iris.lighten(0.35f)), cy - r, cy + r), r, Offset(cx, cy + 1f))
        drawCircle(INK, r * 0.45f, Offset(cx, cy + 1.5f))
        drawRect(Color(0x33000000), Offset(cx - w, cy - h), Size(w * 2, h * 0.45f))
    }
    drawCircle(Color.White, r * 0.3f, Offset(cx - r * 0.35f, cy - r * 0.35f))
    drawCircle(Color.White.copy(alpha = 0.9f), r * 0.14f, Offset(cx + r * 0.35f, cy + r * 0.35f))
    // Upper lid (thick ink), small outer lash, faint lower lid.
    val lid = Path().apply { moveTo(inner - s * 1f, cy + 0.5f); cubicTo(inner, cy - h * 0.78f, outer, cy - h * 0.78f - lift, outer + s * 2f, cy - lift + 1f) }
    drawPath(lid, INK, style = ink(if (fem) 3.2f else 2.6f))
    if (fem || look.eyes == EyeShape.FIERCE) drawLine(INK, Offset(outer + s * 2f, cy - lift + 1f), Offset(outer + s * 6f, cy - lift - 3f), 2f, StrokeCap.Round)
    drawPath(Path().apply { moveTo(inner + s * 2f, cy + h * 0.42f); quadraticTo(cx, cy + h * 0.6f, outer - s * 1f, cy + h * 0.3f - lift * 0.5f) }, Color(0x993A2430), style = ink(1.1f))
    // Brow: determined brows dip toward the nose.
    val by = cy - h * 0.7f - 9f
    val tilt = look.browAngle * 5f
    drawPath(Path().apply { moveTo(outer + s * 2f, by + 1f); quadraticTo(cx, by - 4f, inner - s * 1f, by + tilt) }, INK, style = ink(if (fem) 2f else 3.4f))
}

private fun DrawScope.mouth(look: AnimeLook, fem: Boolean) {
    val y = 136f
    val ink = Color(0xFF5A1E2A)
    when (look.eyes) {
        EyeShape.FIERCE -> {
            val grin = Path().apply { moveTo(90f, y - 2f); quadraticTo(100f, y + 7f, 110f, y - 2f); close() }
            drawPath(grin, Color.White); drawPath(grin, ink, style = ink(1.6f))
        }
        EyeShape.CALM -> drawLine(ink, Offset(95f, y), Offset(105f, y), 1.6f, StrokeCap.Round)
        else -> drawPath(Path().apply { moveTo(93f, y - 1f); quadraticTo(100f, y + 4f, 107f, y - 1f) }, ink, style = ink(if (fem) 2f else 1.6f))
    }
}

private fun DrawScope.mark(look: AnimeLook, primary: Color, secondary: Color) {
    val s = if (look.markLeft) 1f else -1f // the athlete's left is the viewer's right
    val x = 100f + s * 19f
    when (look.mark) {
        FaceMark.NONE -> Unit
        FaceMark.SCAR -> {
            drawLine(Color(0xFFE7A0A0), Offset(x - 2f, 90f), Offset(x + 4f, 126f), 3f, StrokeCap.Round)
            for (f in listOf(0.3f, 0.6f)) {
                val yy = 90f + 36f * f
                drawLine(Color(0x99A05050), Offset(x - 4f + 6f * f, yy), Offset(x + 4f + 6f * f, yy - 1f), 1f)
            }
        }
        FaceMark.CHEEK_STRIPES -> for (side in listOf(-1f, 1f)) {
            val cx = 100f + side * 22f
            drawPath(Path().apply { moveTo(cx - side * 7f, 121f); lineTo(cx + side * 8f, 118f); lineTo(cx + side * 6f, 122f); lineTo(cx - side * 7f, 124f); close() }, primary)
        }
        FaceMark.BEAUTY_MARK -> drawCircle(Color(0xFF2A1A20), 1.4f, Offset(x + s * 8f, 120f))
        FaceMark.BANDAGE -> {
            val c = Offset(x + s * 4f, 124f)
            drawRoundRect(Color(0xFFF2E3CF), c - Offset(8f, 3f), Size(16f, 6f), androidx.compose.ui.geometry.CornerRadius(2f))
            drawRoundRect(INK, c - Offset(8f, 3f), Size(16f, 6f), androidx.compose.ui.geometry.CornerRadius(2f), style = ink(1f))
        }
        FaceMark.STAR_TATTOO -> {
            val st = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) 4.5f else 1.9f
                val a = (-90f + i * 36f) * (Math.PI / 180f).toFloat()
                val px = x + s * 11f + cos(a) * r; val py = 120f + sin(a) * r
                if (i == 0) st.moveTo(px, py) else st.lineTo(px, py)
            }
            st.close()
            drawPath(st, if (secondary.luminanceApprox() > 0.8f) primary else secondary.lighten(0.2f))
        }
    }
}

private fun DrawScope.frontHair(look: AnimeLook, hair: Color) {
    val dark = hair.darken(0.72f)
    val light = hair.lighten(0.28f)
    fun fill(path: Path) { drawPath(path, hair); drawPath(path, INK, style = ink(2.2f)) }
    // Cap over the skull: a dome that follows the head, sideburns that hug the face edge and soft rounded
    // fringe locks. Only the dome gets the heavy ink line; the fringe edge uses a thin darker hair tone,
    // otherwise the zigzag reads as a dark outline drawn across the forehead.
    fun Path.fringe() {
        lineTo(140f, 98f)
        quadraticTo(137f, 86f, 130f, 82f); quadraticTo(128f, 90f, 122f, 96f)
        quadraticTo(118f, 84f, 112f, 80f); quadraticTo(108f, 88f, 100f, 94f)
        quadraticTo(92f, 88f, 88f, 80f); quadraticTo(82f, 84f, 78f, 96f)
        quadraticTo(72f, 90f, 70f, 82f); quadraticTo(63f, 86f, 60f, 98f)
    }
    val dome = Path().apply { moveTo(60f, 98f); cubicTo(54f, 40f, 146f, 40f, 140f, 98f) }
    val cap = Path().apply { moveTo(60f, 98f); cubicTo(54f, 40f, 146f, 40f, 140f, 98f); fringe(); close() }
    val fringeEdge = Path().apply { moveTo(140f, 98f); fringe() }
    fun capFill() {
        drawPath(cap, hair)
        drawPath(dome, INK, style = ink(2.2f))
        drawPath(fringeEdge, dark, style = ink(1.4f))
    }
    when (look.hair) {
        AnimeHair.SPIKY -> {
            val c = Offset(100f, 74f)
            val spikes = Path()
            val n = look.spikes
            for (i in 0 until n) {
                val a0 = (-170f + 160f * i / (n - 1)) * (Math.PI / 180f).toFloat()
                val len = 58f + (i * 13 % 7) * 3f + (if (i == n / 2) 10f else 0f)
                val tip = c + Offset(cos(a0) * len, sin(a0) * len)
                val l = c + Offset(cos(a0 - 0.28f) * 34f, sin(a0 - 0.28f) * 34f)
                val r = c + Offset(cos(a0 + 0.28f) * 34f, sin(a0 + 0.28f) * 34f)
                spikes.moveTo(l.x, l.y); spikes.lineTo(tip.x, tip.y); spikes.lineTo(r.x, r.y); spikes.close()
            }
            fill(spikes); capFill()
        }
        AnimeHair.MOHAWK -> {
            val ridge = Path()
            for (i in 0 until 5) {
                val x = 86f + i * 7f
                ridge.moveTo(x - 6f, 62f); ridge.lineTo(x + 2f, 14f + (i % 2) * 8f); ridge.lineTo(x + 8f, 62f); ridge.close()
            }
            // Shaved sides: a faint shadow on the skull.
            drawPath(Path().apply { moveTo(60f, 88f); cubicTo(56f, 52f, 144f, 52f, 140f, 88f); close() }, dark.copy(alpha = 0.35f))
            fill(ridge)
            fill(Path().apply { moveTo(82f, 66f); cubicTo(84f, 50f, 116f, 50f, 118f, 66f); lineTo(110f, 82f); lineTo(100f, 74f); lineTo(90f, 82f); close() })
        }
        AnimeHair.TOPKNOT -> {
            drawCircle(hair, 14f, Offset(100f, 30f)); drawCircle(INK, 14f, Offset(100f, 30f), style = ink(2.2f))
            drawRect(look.primary.let { Color(it.toInt()) }, Offset(93f, 40f), Size(14f, 5f))
            capFill()
        }
        AnimeHair.SWEPT -> {
            capFill()
            val bang = Path().apply { moveTo(64f, 72f); cubicTo(90f, 56f, 130f, 60f, 146f, 96f); cubicTo(126f, 80f, 104f, 78f, 84f, 100f); cubicTo(80f, 90f, 72f, 84f, 64f, 72f); close() }
            fill(bang)
        }
        AnimeHair.FLOWING -> {
            capFill()
            for (s in listOf(-1f, 1f)) {
                val lock = Path().apply { moveTo(100f + s * 40f, 70f); cubicTo(100f + s * 52f, 120f, 100f + s * 48f, 160f, 100f + s * 54f, 190f); lineTo(100f + s * 38f, 170f); cubicTo(100f + s * 40f, 140f, 100f + s * 36f, 110f, 100f + s * 32f, 86f); close() }
                fill(lock)
            }
        }
        AnimeHair.SHORT -> capFill()
    }
    // Shine band: the anime "halo" highlight.
    drawPath(Path().apply { moveTo(74f, 58f); cubicTo(88f, 48f, 112f, 48f, 126f, 58f); cubicTo(112f, 54f, 88f, 54f, 74f, 62f); close() }, light.copy(alpha = 0.8f))
}

private fun Color.luminanceApprox() = 0.2126f * red + 0.7152f * green + 0.0722f * blue
