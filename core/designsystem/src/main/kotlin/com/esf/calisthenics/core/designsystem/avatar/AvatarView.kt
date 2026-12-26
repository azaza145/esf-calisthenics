package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.BodyPart
import com.esf.calisthenics.core.domain.avatar.Joint
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.Segment
import com.esf.calisthenics.core.domain.avatar.V3
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.Top
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Palettes the avatar preferences index into. */
object AvatarPalette {
    val colors = listOf(Color(0xFFC6FF3D), Color(0xFF29B6F6), Color(0xFFFF5370), Color(0xFFFFB300), Color(0xFFB388FF), Color(0xFF26C6A6))
    val colorNames = listOf("Lime", "Sky", "Crimson", "Gold", "Violet", "Teal")
    val skins = listOf(Color(0xFFF6D3B3), Color(0xFFE0AC85), Color(0xFFC08155), Color(0xFF8D5524), Color(0xFF5A3825))
    val hairNames = listOf("Buzz", "Crew", "Long", "Bun", "Mohawk")
    private val hairColors = listOf(Color(0xFF1B1B1B), Color(0xFF4E342E), Color(0xFFB8860B), Color(0xFF8E3B2F), Color(0xFF2B2B2B))
    private fun hairColor(seed: Int) = hairColors[Math.floorMod(seed, hairColors.size)]

    /** The athlete's own hair colour, greyer with age. */
    fun hairColor(s: AvatarSpec): Color = if (!s.prefs.anime) rgb(LookEngine.hairRgb(s.look, s.shape.grey)) else lerp(hairColor(s.seed), Color(0xFFB9BCC2), s.shape.grey)

    fun rgb(c: Int) = Color(0xFF000000 or c.toLong())

    fun skin(spec: AvatarSpec) = if (!spec.prefs.anime) rgb(LookEngine.skins[spec.look.skin.coerceIn(LookEngine.skins.indices)].rgb) else skins[spec.prefs.skin.coerceIn(0, 4)]

    fun isFemale(s: AvatarSpec) = LookEngine.isFemale(s.prefs, s.seed)

    /** Clothes of the 3D body: the style's legwear colour, or the favourite colour when that would blend into the skin. */
    fun outfit3D(s: AvatarSpec): Color {
        if (!s.prefs.anime) return outfit(s).second
        val skin = skin(s)
        val c = outfit(s).second
        val d = kotlin.math.abs(c.red - skin.red) + kotlin.math.abs(c.green - skin.green) + kotlin.math.abs(c.blue - skin.blue)
        return if (d < 0.45f) accent(s) else c
    }
    fun accent(spec: AvatarSpec) = colors[spec.prefs.color.coerceIn(0, 5)]

    /** Outfit colours by style: top (null = bare), legwear, shoes. */
    fun outfit(spec: AvatarSpec): Triple<Color?, Color, Color> {
        if (!spec.prefs.anime) {
            val l = spec.look
            fun cloth(i: Int) = rgb(LookEngine.clothColors[i.coerceIn(LookEngine.clothColors.indices)])
            return Triple(if (l.top == Top.NONE) null else cloth(l.topColor), cloth(l.bottomColor), if (l.shoes) cloth(l.shoeColor) else skin(spec))
        }
        val main = accent(spec)
        return when (spec.prefs.style) {
            AvatarStyle.STREET -> Triple(main, Color(0xFF263238), Color(0xFFF5F5F5))
            AvatarStyle.GYMNAST -> Triple(main, main.darken(0.75f), Color(0xFFF5F5F5))
            AvatarStyle.WARRIOR -> Triple(null, Color(0xFF4E342E), Color(0xFF3E2723))
            AvatarStyle.NINJA -> Triple(Color(0xFF1C1C26), Color(0xFF1C1C26), Color(0xFF111118))
        }
    }

    fun tierColor(t: Tier) = when (t) {
        Tier.BEGINNER -> Color(0xFF8BC34A)
        Tier.INTERMEDIATE -> Color(0xFF29B6F6)
        Tier.ADVANCED -> Color(0xFFAB47BC)
        Tier.LEGEND -> Color(0xFFFFD54F)
    }
}

fun Color.darken(f: Float) = Color(red * f, green * f, blue * f, alpha)
fun Color.lighten(f: Float) = lerp(this, Color.White, f)

/** Debug builds and emulators only: athletes as plain circles. CI's software GPU can die when a screen draws them. */
object AvatarDrawing { @Volatile var plain = false }

/**
 * The athlete's character in 2.5D: the same skeleton as the 3D view, shaded with a key light from the upper left,
 * a tier-coloured rim light on the right, contact (ambient-occlusion) outlines and a soft floor shadow.
 * Used for lists and wherever 3D is off. [animate] adds idle breathing and, for Legends, the rainbow ring.
 * [like3D] is for the moment before the 3D body appears: dressed like it, and standing still, because every new picture of
 * the page takes time from the shaders the 3D body waits for.
 */
@Composable
fun AvatarView(spec: AvatarSpec, modifier: Modifier = Modifier, size: Dp = 120.dp, animate: Boolean = true, like3D: Boolean = false) {
    val motion = animate && !like3D && !LocalReducedMotion.current
    // ~12 fps is plenty for a slow breath and keeps the GPU (and battery) mostly idle.
    var tick by remember { mutableLongStateOf(0L) }
    if (motion) LaunchedEffect(Unit) { while (true) { delay(80); tick += 80 } }
    val description = remember(spec) { AvatarEngine.describe(spec) }
    Canvas(modifier.size(size).semantics { contentDescription = description }) {
        if (AvatarDrawing.plain) { drawCircle(AvatarPalette.accent(spec)); return@Canvas }
        val t = tick
        drawAvatar(spec, 0.5f + 0.5f * sin(t / 1800.0 * Math.PI).toFloat(), (t % 6000L) / 6000f * 360f, like3D)
    }
}

/** Kept for callers from v3. */
fun avatarAccent(spec: AvatarSpec): Color = AvatarPalette.accent(spec)

private val LIGHT = Offset(-0.6f, -0.8f) // toward the key light, screen space

private class Projector(val scale: Float, val cx: Float, val cy: Float, val midX: Float, val midY: Float) {
    fun p(v: V3) = Offset(cx + (v.x - midX) * scale, cy - (v.y - midY) * scale + v.z * scale * 0.18f)
}

private val SLEEVES = listOf(Top.LONG_SLEEVE, Top.HOODIE, Top.JACKET)

private fun DrawScope.drawAvatar(s: AvatarSpec, breath: Float, spin: Float, like3D: Boolean) {
    val c = Offset(size.width / 2, size.height / 2)
    val r = size.minDimension / 2
    val rnd = Random(s.seed)
    val aura = if (s.verified) AvatarPalette.tierColor(s.tier) else Color(0xFF6B6B7B)

    // --- backdrop: aura glow, ring (rainbow for Legends) and the athlete's own sparkle pattern ---
    drawCircle(Brush.radialGradient(listOf(aura.copy(alpha = 0.50f), Color(0xFF0B0B12).copy(alpha = 0.0f)), c, r), r, c)
    if (s.tier == Tier.LEGEND) {
        rotate(spin, c) {
            drawCircle(
                Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red), c),
                r - r * 0.04f, c, style = Stroke(r * 0.05f),
            )
        }
    } else {
        drawCircle(aura.copy(alpha = 0.75f), r - r * 0.03f, c, style = Stroke(r * 0.025f))
    }
    repeat(3) {
        val a = rnd.nextFloat() * 6.28f
        val rr = r * (0.74f + rnd.nextFloat() * 0.16f)
        star(c + Offset(cos(a) * rr, sin(a) * rr), r * (0.02f + 0.02f * breath), aura.copy(alpha = 0.9f))
    }

    // --- fit the skeleton inside the circle ---
    val k = AvatarRig.skeleton(s)
    val (lo, hi) = AvatarRig.bounds(k)
    val w = hi.x - lo.x
    val h = hi.y - lo.y
    // A taller athlete fills more of the circle.
    val scale = (r * 1.45f) / maxOf(w, h * 1.0f) * s.shape.height.coerceIn(0.85f, 1.1f)
    val pr = Projector(scale, c.x, c.y + r * 0.02f, (lo.x + hi.x) / 2, (lo.y + hi.y) / 2)
    fun p(v: V3) = pr.p(v)

    val skin = AvatarPalette.skin(s)
    val outfit = AvatarPalette.outfit(s)
    val accent = AvatarPalette.accent(s)
    val shoes = outfit.third
    // The 3D body wears shorts, and a top of the same colour on the female one (see HumanAthlete).
    val real = !s.prefs.anime
    // The clothes of the realistic athlete are the same in 2D and 3D; the styles below belong to the anime one.
    val plain = like3D || real
    val legs = if (like3D) AvatarPalette.outfit3D(s) else outfit.second
    val top = if (!like3D || real) outfit.first else if (AvatarPalette.isFemale(s)) legs else null

    // floor contact shadow
    val floorY = p(V3(0f, 0f)).y
    val lowX = k.joints.values.filter { it.y < 0.25f }.map { p(it).x }
    if (lowX.isNotEmpty() && floorY < size.height) {
        val mid = (lowX.min() + lowX.max()) / 2
        val half = ((lowX.max() - lowX.min()) / 2 + r * 0.14f)
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), Offset(mid, floorY), half),
            Offset(mid - half, floorY - half * 0.22f), Size(half * 2, half * 0.44f),
        )
    }
    // props: bar / pole / floor line, metal shaded
    k.props.forEach { pp ->
        val a = p(pp.a); val b = p(pp.b)
        shadedCapsule(a, b, pp.radius * scale * 2, Color(0xFFB0BEC5), Color.Transparent)
    }

    val segments = AvatarRig.segments(s, k)
    val torso = AvatarRig.torso(s, k)
    val torsoZ = torso.chestCenter.z
    fun colorFor(seg: Segment): Color = when (seg.part) {
        BodyPart.UPPER_ARM -> if (if (real) s.look.top in SLEEVES || s.look.top == Top.TEE else !like3D && s.prefs.style == AvatarStyle.NINJA) top ?: skin else skin
        BodyPart.FOREARM -> if (real && s.look.top in SLEEVES) top ?: skin else skin
        BodyPart.HAND, BodyPart.NECK, BodyPart.HEAD -> skin
        BodyPart.THIGH -> legs
        BodyPart.SHIN -> if (real) (if (s.look.bottom.long) legs else skin) else if (like3D || s.prefs.style == AvatarStyle.GYMNAST || s.prefs.style == AvatarStyle.STREET) skin else legs
        else -> skin
    }
    // back limbs (further from camera than the torso) first
    val (back, front) = segments.filter { it.part != BodyPart.NECK }.partition { (it.a.z + it.b.z) / 2 < torsoZ - 0.01f }
    val rim = aura
    fun drawSeg(seg: Segment) = shadedCapsule(
        p(seg.a), p(seg.b), (seg.ra + seg.rb) * scale, colorFor(seg), rim,
        widthB = seg.rb * 2 * scale,
    )
    back.sortedBy { (it.a.z + it.b.z) / 2 }.forEach(::drawSeg)

    // torso: abdomen then chest, as shaded ellipsoids along the spine
    val spineAngle = Math.toDegrees(atan2(-(torso.up.y).toDouble(), torso.up.x.toDouble())).toFloat() + 90f
    val chestCol = top ?: skin
    val breathe = 1f + 0.03f * breath
    shadedEllipsoid(p(torso.absCenter), torso.absHalf.x * scale, torso.absHalf.y * scale, spineAngle, if (top == null) skin else chestCol, rim)
    shadedEllipsoid(p(torso.chestCenter), torso.chestHalf.x * scale * breathe, torso.chestHalf.y * scale, spineAngle, chestCol, rim)
    // shorts / belt line over the pelvis
    shadedEllipsoid(p(k[Joint.PELVIS]), AvatarRig.hipHalf(s) * 1.25f * scale, 0.09f * scale, spineAngle, legs, rim)
    if (top == null && s.visibleAbs >= 0.35f && AvatarRig.upright(s.pose)) drawAbs(p(torso.absCenter), torso.absHalf.x * scale, spineAngle, skin, s.visibleAbs)
    // details by style
    if (!plain) when (s.prefs.style) {
        AvatarStyle.WARRIOR -> drawLine(accent, p(k[Joint.SH_L]), p(k[Joint.PELVIS].lerp(k[Joint.HIP_R], 0.8f)), 0.035f * scale, StrokeCap.Round)
        AvatarStyle.NINJA -> drawLine(accent, p(k[Joint.HIP_L].lerp(k[Joint.PELVIS], 0.1f)), p(k[Joint.HIP_R].lerp(k[Joint.PELVIS], 0.1f)), 0.03f * scale, StrokeCap.Round)
        AvatarStyle.GYMNAST -> drawCircle(Color.White.copy(alpha = 0.85f), 0.02f * scale, p(k[Joint.NECK].lerp(k[Joint.PELVIS], 0.28f)))
        AvatarStyle.STREET -> drawLine(Color.White.copy(alpha = 0.7f), p(k[Joint.NECK].lerp(k[Joint.PELVIS], 0.15f)), p(k[Joint.NECK].lerp(k[Joint.PELVIS], 0.5f)), 0.01f * scale)
    }
    repeat(s.medals.coerceAtMost(3)) { i -> medal(p(k[Joint.NECK].lerp(k[Joint.PELVIS], 0.3f)) + Offset((i - 1) * 0.06f * scale, 0f), 0.028f * scale, Color(0xFFCFD8DC)) }
    s.emblems.take(5).forEachIndexed { i, _ -> star(p(k[Joint.PELVIS].lerp(k[Joint.NECK], 0.12f)) + Offset((-2 + i) * 0.045f * scale, 0f), 0.022f * scale, Color(0xFFFFD54F)) }

    // neck, head, hair, face
    segments.firstOrNull { it.part == BodyPart.NECK }?.let(::drawSeg)
    front.sortedBy { (it.a.z + it.b.z) / 2 }.forEach(::drawSeg)
    // hands and shoes
    listOf(Joint.HA_L, Joint.HA_R).forEach { shadedBall(p(k[it]), 0.045f * s.arms * scale, skin, rim) }
    listOf(Joint.FT_L, Joint.FT_R).forEach { shadedBall(p(k[it]), 0.06f * scale, shoes, rim, squash = 0.7f) }
    val head = p(k[Joint.HEAD])
    val hr = AvatarRig.HEAD_RADIUS * scale
    val inverted = k[Joint.HEAD].y < k[Joint.NECK].y
    shadedBall(head, hr, skin, rim)
    hair(if (s.prefs.anime) s.prefs.hair else LookEngine.simpleHair(s.look.hair), head, hr, AvatarPalette.hairColor(s), inverted)
    val up = if (inverted) -1f else 1f
    if (!plain && s.prefs.style == AvatarStyle.NINJA) {
        drawRect(Color(0xFF1C1C26), Offset(head.x - hr, head.y - hr * 0.45f * up - hr * 0.22f), Size(2 * hr, hr * 0.44f))
    }
    listOf(-1f, 1f).forEach { side ->
        val e = head + Offset(side * hr * 0.36f, -hr * 0.08f * up)
        drawCircle(Color.White, hr * 0.15f, e)
        drawCircle(Color(0xFF2B1D14), hr * 0.08f, e + Offset(0f, hr * 0.02f))
    }
    if (!real && s.prefs.style == AvatarStyle.WARRIOR) {
        drawLine(accent, head + Offset(-hr, -hr * 0.45f * up), head + Offset(hr, -hr * 0.45f * up), hr * 0.22f)
    }
    // champion crowns, always upright, above the highest point
    val n = s.crowns.coerceAtMost(3)
    val crownY = minOf(head.y - hr * 1.15f, c.y - r * 0.62f).coerceAtLeast(r * 0.16f)
    repeat(n) { i -> crown(Offset(head.x + (i - (n - 1) / 2f) * hr * 1.4f, if (inverted) crownY else head.y - hr * 1.05f), hr * 0.7f) }
}

/**
 * A capsule lit from the upper left: a soft dark contact outline (ambient occlusion), a gradient across the limb
 * from highlight to core shadow, and a thin rim light on the shadow side.
 */
private fun DrawScope.shadedCapsule(a: Offset, b: Offset, width: Float, base: Color, rim: Color, widthB: Float = width) {
    val d = b - a
    val len = sqrt(d.x * d.x + d.y * d.y).coerceAtLeast(0.001f)
    var n = Offset(-d.y / len, d.x / len)
    if (n.x * LIGHT.x + n.y * LIGHT.y < 0) n = -n
    val wAvg = (width + widthB) / 2
    val mid = (a + b) / 2f
    drawLine(Color.Black.copy(alpha = 0.35f), a, b, wAvg * 1.16f, StrokeCap.Round)
    val brush = Brush.linearGradient(
        0f to base.lighten(0.28f), 0.35f to base, 0.8f to base.darken(0.62f), 1f to base.darken(0.45f),
        start = mid + n * (wAvg / 2), end = mid - n * (wAvg / 2),
    )
    drawLine(brush, a, b, wAvg, StrokeCap.Round)
    if (rim.alpha > 0f) drawLine(rim.copy(alpha = 0.55f), a - n * (wAvg * 0.40f), b - n * (wAvg * 0.40f), wAvg * 0.12f, StrokeCap.Round)
}

private fun DrawScope.shadedEllipsoid(center: Offset, rx: Float, ry: Float, angle: Float, base: Color, rim: Color) {
    rotate(angle, center) {
        drawOval(Color.Black.copy(alpha = 0.35f), center - Offset(rx * 1.06f, ry * 1.06f), Size(rx * 2.12f, ry * 2.12f))
        drawOval(
            Brush.radialGradient(
                0f to base.lighten(0.25f), 0.45f to base, 1f to base.darken(0.5f),
                center = center + Offset(-rx * 0.35f, -ry * 0.35f), radius = maxOf(rx, ry) * 1.25f,
            ),
            center - Offset(rx, ry), Size(rx * 2, ry * 2),
        )
        drawArc(rim.copy(alpha = 0.5f), -60f, 120f, false, center - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(rx * 0.07f))
    }
}

private fun DrawScope.shadedBall(center: Offset, r: Float, base: Color, rim: Color, squash: Float = 1f) {
    val sz = Size(r * 2, r * 2 * squash)
    val tl = center - Offset(r, r * squash)
    drawOval(Color.Black.copy(alpha = 0.3f), tl - Offset(r * 0.06f, r * 0.06f), Size(sz.width * 1.06f, sz.height * 1.06f))
    drawOval(
        Brush.radialGradient(
            0f to base.lighten(0.35f), 0.4f to base, 1f to base.darken(0.5f),
            center = center + Offset(-r * 0.35f, -r * 0.4f), radius = r * 1.3f,
        ),
        tl, sz,
    )
    drawArc(rim.copy(alpha = 0.5f), -70f, 110f, false, tl, sz, style = Stroke(r * 0.12f))
}

private fun DrawScope.drawAbs(center: Offset, halfW: Float, angle: Float, skin: Color, abs: Float) {
    val rows = if (abs >= 0.7f) 3 else 2
    rotate(angle, center) {
        for (row in 0 until rows) for (side in listOf(-1f, 1f)) {
            val tl = center + Offset(side * halfW * 0.28f - halfW * 0.22f, -halfW * 0.55f + row * halfW * 0.42f)
            drawRoundRect(skin.darken(0.78f), tl, Size(halfW * 0.44f, halfW * 0.34f), androidx.compose.ui.geometry.CornerRadius(halfW * 0.12f))
            drawRoundRect(skin.lighten(0.15f), tl, Size(halfW * 0.44f, halfW * 0.12f), androidx.compose.ui.geometry.CornerRadius(halfW * 0.06f))
        }
    }
}

private fun DrawScope.hair(style: Int, head: Offset, r: Float, color: Color, inverted: Boolean) {
    val shade = Brush.verticalGradient(listOf(color.lighten(0.25f), color, color.darken(0.6f)), head.y - r * 1.4f, head.y + r)
    withTransform({ if (inverted) scale(1f, -1f, head) }) {
        when (style.coerceIn(0, 4)) {
            0 -> drawArc(shade, 190f, 160f, false, head - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(r * 0.22f))
            1 -> drawArc(shade, 175f, 190f, true, head - Offset(r * 1.04f, r * 1.12f), Size(2.08f * r, 1.5f * r))
            2 -> {
                drawArc(shade, 170f, 200f, true, head - Offset(r * 1.08f, r * 1.15f), Size(2.16f * r, 1.7f * r))
                drawRoundRect(shade, head + Offset(-r * 1.12f, -r * 0.2f), Size(r * 0.45f, r * 1.7f), androidx.compose.ui.geometry.CornerRadius(r * 0.22f))
                drawRoundRect(shade, head + Offset(r * 0.67f, -r * 0.2f), Size(r * 0.45f, r * 1.7f), androidx.compose.ui.geometry.CornerRadius(r * 0.22f))
            }
            3 -> {
                drawArc(shade, 175f, 190f, true, head - Offset(r * 1.04f, r * 1.12f), Size(2.08f * r, 1.5f * r))
                drawCircle(shade, r * 0.42f, head + Offset(0f, -r * 1.18f))
            }
            else -> {
                drawArc(color.darken(0.8f), 190f, 160f, false, head - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(r * 0.08f))
                drawRoundRect(shade, head + Offset(-r * 0.2f, -r * 1.5f), Size(r * 0.4f, r * 1.0f), androidx.compose.ui.geometry.CornerRadius(r * 0.18f))
            }
        }
    }
}

private fun DrawScope.crown(base: Offset, w: Float) {
    val path = Path().apply {
        moveTo(base.x - w, base.y); lineTo(base.x - w, base.y - w * 0.9f); lineTo(base.x - w * 0.5f, base.y - w * 0.4f)
        lineTo(base.x, base.y - w * 1.2f); lineTo(base.x + w * 0.5f, base.y - w * 0.4f); lineTo(base.x + w, base.y - w * 0.9f)
        lineTo(base.x + w, base.y); close()
    }
    drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFB300), Color(0xFF8D6E00)), base - Offset(w, w), base + Offset(w, 0f)))
    drawPath(path, Color(0xFF5D4600), style = Stroke(w * 0.1f))
    drawCircle(Color(0xFFE53935), w * 0.14f, base - Offset(0f, w * 0.35f))
}

private fun DrawScope.medal(center: Offset, r: Float, color: Color) {
    drawCircle(Brush.radialGradient(listOf(color.lighten(0.5f), color, color.darken(0.5f)), center - Offset(r * 0.3f, r * 0.3f), r * 1.3f), r, center)
}

private fun DrawScope.star(center: Offset, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val a = Math.toRadians((i * 36 - 90).toDouble())
        val rr = if (i % 2 == 0) r else r * 0.45f
        val pt = Offset(center.x + (cos(a) * rr).toFloat(), center.y + (sin(a) * rr).toFloat())
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    drawPath(path, color)
}
