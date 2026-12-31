package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the picture shows: a summit for each week, the one under way ([current], or [weeks] once the day has come) and the place of the athlete. */
data class ArcPlace(val weeks: Int, val current: Int, val along: Float)

/** The arc as a way over the mountains. The painting is worked out away from the main thread and the last one is kept. */
object ArcArt {
    private const val PIXELS = 190_000
    /** More summits than this and they would stand in each other's way: the picture then shows the ones around the athlete. */
    private const val MOST = 8

    private data class Key(val size: IntSize, val summits: Int, val light: Int)
    internal class Painting(val scene: ArcScene, val image: ImageBitmap)

    private val lock = Mutex()
    private var last: Pair<Key, Painting>? = null

    internal fun shown(p: ArcPlace): ArcPlace {
        if (p.weeks <= MOST) return p
        val first = (p.current - 2).coerceIn(0, p.weeks - MOST)
        return ArcPlace(MOST, p.current - first, ((p.along * p.weeks - first) / MOST).coerceIn(0f, 1f))
    }

    private fun paint(size: IntSize, p: ArcPlace): Painting {
        val scale = min(1f, sqrt(PIXELS.toFloat() / (size.width.toFloat() * size.height)))
        val w = max(1, (size.width * scale).toInt()); val h = max(1, (size.height * scale).toInt())
        val scene = ArcTerrain.paint(w, h, p.weeks, light(p) / 10f)
        return Painting(scene, Bitmap.createBitmap(scene.pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap())
    }

    /** The sun rises in ten steps, so that a new day doesn't always mean a new painting. */
    private fun light(p: ArcPlace) = (p.along * 10).roundToInt()

    internal suspend fun painting(size: IntSize, p: ArcPlace): Painting = lock.withLock {
        val key = Key(size, p.weeks, light(p))
        last?.takeIf { it.first == key }?.second ?: withContext(Dispatchers.Default) { paint(size, p) }.also { last = key to it }
    }

    /** The arc as a picture to share, 1080 x 1350. [lines]: under the [title], the first one large. Not for the main thread. */
    fun render(measurer: TextMeasurer, place: ArcPlace, title: String, lines: List<String>): ImageBitmap {
        val size = IntSize(1080, 1350)
        val out = ImageBitmap(size.width, size.height)
        val p = shown(place)
        val painting = paint(size, p)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(1080f, 1350f)) {
            drawArc(painting, p, p.along)
            drawRect(Brush.verticalGradient(0f to Color(0xD90A0D18), 0.17f to Color(0x8C0A0D18), 0.28f to Color.Transparent))
            drawRect(Brush.verticalGradient(0.76f to Color.Transparent, 0.90f to Color(0xCC0A0D18), 1f to Color(0xF20A0D18)))
            fun text(s: String, y: Float, px: Float, color: Color, bold: Boolean) = drawText(
                measurer.measure(s, TextStyle(color, (px).sp, if (bold) FontWeight.Black else FontWeight.Medium), overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = 960), density = Density(1f)),
                topLeft = Offset(60f, y),
            )
            text("YOUR ARC", 58f, 30f, Color(0xFFF0CC85), true)
            text(title, 100f, if (title.length > 24) 52f else 68f, Color(0xFFF8F3E8), true)
            lines.firstOrNull()?.let { text(it, 196f, 40f, Color(0xFFF8F3E8), false) }
            lines.drop(1).take(2).forEachIndexed { i, s -> text(s, 1192f + i * 50f, 34f, Color(0xFFF1ECE0), i == 0) }
            text("ESF CALISTHENICS", 1294f, 24f, Color(0xFFC9CBD6), false)
        }
        return out
    }

    internal fun DrawScope.drawArc(p: Painting, place: ArcPlace, along: Float) {
        val scene = p.scene
        val u = min(size.width, size.height * 1.05f)
        drawImage(p.image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
        fun TrailPoint.offset() = Offset(x * size.width, y * size.height)
        val here = (along.coerceIn(0f, 1f) * scene.trail.lastIndex).roundToInt()
        // The way: evenly spaced marks, golden behind the athlete, pale ahead.
        var before: Offset? = null
        scene.trail.forEachIndexed { i, t ->
            val o = t.offset()
            if (!t.seen || before?.let { (it - o).getDistance() < u * 0.017f } == true) return@forEachIndexed
            before = o
            if (i <= here) drawCircle(gold.copy(alpha = 0.28f), u * 0.0085f, o)
            drawCircle(if (i <= here) gold else Color.White.copy(alpha = 0.55f), u * if (i <= here) 0.0042f else 0.0032f, o)
        }
        for (i in 1 until place.weeks) {
            val o = scene.summit(i).offset() - Offset(0f, u * 0.012f)
            when {
                i - 1 < place.current -> { glow(o, u * 0.045f, 0.55f); drawCircle(Color(0xFFFFF1CF), u * 0.0085f, o) }
                i - 1 == place.current -> { glow(o, u * 0.13f, 0.75f); drawCircle(gold, u * 0.021f, o, style = Stroke(u * 0.0045f)); drawCircle(Color(0xFFFFF6DF), u * 0.012f, o) }
                else -> { drawCircle(Color(0x660A0D18), u * 0.0105f, o); drawCircle(Color.White.copy(alpha = 0.75f), u * 0.0085f, o, style = Stroke(u * 0.0032f)) }
            }
        }
        val top = scene.summit(place.weeks).offset()
        if (place.current >= place.weeks - 1) glow(top - Offset(0f, u * 0.05f), u * 0.17f, 0.6f)
        flag(top, u)
        val arrived = along >= 0.999f
        val at = scene.at(along).offset()
        val ahead = scene.trail[min(here + 6, scene.trail.lastIndex)].offset()
        person(if (arrived) at + Offset(-u * 0.062f, u * 0.034f) else at, u * 0.135f, if (ahead.x >= at.x) 1f else -1f, arrived)
    }

    private val gold = Color(0xFFFFD98A)

    private fun DrawScope.glow(o: Offset, r: Float, strength: Float) =
        drawCircle(Brush.radialGradient(0f to Color(0xFFFFE3A6).copy(alpha = strength), 0.3f to Color(0xFFFFC76A).copy(alpha = strength * 0.4f), 1f to Color.Transparent, center = o, radius = r), r, o)

    /** A flag in the wind that comes from the left: lit from the right, darker in its folds. */
    private fun DrawScope.flag(foot: Offset, u: Float) {
        val h = u * 0.105f
        val top = foot - Offset(0f, h)
        drawLine(Color(0xFF1B1A22), foot + Offset(0f, u * 0.01f), top, u * 0.0065f, StrokeCap.Round)
        drawLine(Color(0xFFFFE9C2), foot + Offset(u * 0.002f, 0f), top + Offset(u * 0.002f, 0f), u * 0.002f, StrokeCap.Round)
        val w = h * 0.86f; val tall = h * 0.46f
        val cloth = Path().apply {
            moveTo(top.x, top.y)
            cubicTo(top.x + w * 0.3f, top.y - tall * 0.30f, top.x + w * 0.62f, top.y + tall * 0.36f, top.x + w, top.y + tall * 0.06f)
            lineTo(top.x + w * 0.86f, top.y + tall * 0.56f)
            lineTo(top.x + w * 0.97f, top.y + tall * 1.02f)
            cubicTo(top.x + w * 0.62f, top.y + tall * 1.30f, top.x + w * 0.3f, top.y + tall * 0.72f, top.x, top.y + tall)
            close()
        }
        drawPath(cloth, Brush.horizontalGradient(0f to Color(0xFFB4402F), 0.24f to Color(0xFFE8694A), 0.52f to Color(0xFF9C3228), 0.8f to Color(0xFFFF8E5E), 1f to Color(0xFFD9583E), startX = top.x, endX = top.x + w))
    }

    /** The athlete from the side, against the light: dark, with the sun on the right edge. [way]: 1 walks right, -1 left. */
    private fun DrawScope.person(foot: Offset, h: Float, way: Float, arrived: Boolean) {
        fun at(x: Float, y: Float) = foot + Offset(x * h * way, y * h)
        val hip = at(-0.01f, -0.50f); val chest = at(0.035f, -0.79f)
        val limbs = if (arrived) listOf(
            listOf(at(-0.03f, -0.50f), at(-0.06f, -0.26f), at(-0.08f, 0f)) to 0.075f, listOf(at(0.03f, -0.50f), at(0.06f, -0.26f), at(0.08f, 0f)) to 0.075f,
            listOf(at(-0.07f, -0.79f), at(-0.17f, -0.92f), at(-0.22f, -1.10f)) to 0.050f, listOf(at(0.08f, -0.79f), at(0.18f, -0.92f), at(0.23f, -1.10f)) to 0.050f,
        ) else listOf(
            listOf(hip, at(-0.045f, -0.26f), at(-0.19f, -0.06f), at(-0.15f, -0.01f)) to 0.075f, listOf(hip, at(0.15f, -0.31f), at(0.10f, -0.04f), at(0.17f, -0.02f)) to 0.078f,
            listOf(chest, at(-0.09f, -0.66f), at(-0.06f, -0.50f)) to 0.050f, listOf(chest, at(0.09f, -0.62f), at(0.22f, -0.68f)) to 0.050f,
        )
        val head = if (arrived) at(0.005f, -0.945f) else at(0.075f, -0.935f)
        fun body(color: Color, move: Offset, grow: Float) {
            limbs.forEach { (points, wide) -> for (i in 1..points.lastIndex) drawLine(color, points[i - 1] + move, points[i] + move, h * (wide - 0.012f * (i - 1)) + grow, StrokeCap.Round) }
            // Shoulders wider than the waist.
            drawLine(color, hip + move, at(0.012f, -0.64f) + move, h * 0.115f + grow, StrokeCap.Round)
            drawLine(color, at(0.012f, -0.64f) + move, chest + move, h * (if (arrived) 0.17f else 0.145f) + grow, StrokeCap.Round)
            drawLine(color, chest + move, head + move, h * 0.055f + grow, StrokeCap.Round)
            drawOval(color, head + move - Offset(h * 0.053f + grow / 2, h * 0.066f + grow / 2), Size(h * 0.106f + grow, h * 0.132f + grow))
        }
        drawOval(Color(0x70080A12), foot - Offset(h * 0.42f, h * 0.02f), Size(h * 0.60f, h * 0.055f))
        body(Color(0x55FFDDA0), Offset.Zero, h * 0.05f)
        body(Color(0xFFFFE2AE), Offset(h * 0.016f, -h * 0.010f), 0f)
        body(Color(0xFF14131C), Offset(-h * 0.004f, h * 0.002f), 0f)
    }
}

/** [place] as a picture as large as [modifier] says. The athlete walks the last few steps once. */
@Composable
fun ArcArt(place: ArcPlace, description: String, modifier: Modifier = Modifier) {
    val p = remember(place) { ArcArt.shown(place) }
    val still = LocalReducedMotion.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    var painting by remember { mutableStateOf<ArcArt.Painting?>(null) }
    val walk = remember { Animatable(max(0f, p.along - 0.10f)) }
    LaunchedEffect(size, p) { if (size.width > 0 && size.height > 0) painting = ArcArt.painting(size, p) }
    LaunchedEffect(painting != null, p, still) {
        if (still) walk.snapTo(p.along) else if (painting != null) walk.animateTo(p.along, tween(900, easing = FastOutSlowInEasing))
    }
    Canvas(modifier.onSizeChanged { size = it }.semantics { contentDescription = description }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF17203F), Color(0xFF8C6A78), Color(0xFF2B2A3A))))
        // A painting of the arc before this one would have the summits in other places.
        painting?.takeIf { it.scene.summits == p.weeks }?.let { with(ArcArt) { clipRect { drawArc(it, p, walk.value) } } }
    }
}

/** A point of the way in the picture, both from 0 to 1. [seen]: not behind a nearer mountain. */
internal class TrailPoint(val x: Float, val y: Float, val seen: Boolean)

/** The painted mountains, and where the way runs over them: [STEPS] points from one summit to the next. */
internal class ArcScene(val width: Int, val height: Int, val pixels: IntArray, val trail: List<TrailPoint>, val summits: Int) {
    fun at(along: Float): TrailPoint = trail[(along.coerceIn(0f, 1f) * trail.lastIndex + 0.5f).toInt()]
    fun summit(i: Int): TrailPoint = trail[i * STEPS]

    companion object { const val STEPS = 24 }
}

/**
 * A chain of mountains worked out as a landscape with real depth: heights on a grid that spreads out from the eye, light and
 * shadow from one low sun, haze that grows with the distance, clouds in the valleys. Each summit is one week and stands further
 * and higher than the one before. The sun rises as the arc goes on ([dawn] 0 to 1). No picture file, worked out once.
 */
internal object ArcTerrain {
    private const val DEPTHS = 520
    private const val NEAR = 0.40f
    private const val FAR = 3.1f

    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun hash(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
    }

    private fun noise(x: Float, y: Float): Float {
        val fx = floor(x); val fy = floor(y)
        val ix = fx.toInt(); val iy = fy.toInt()
        val u = (x - fx).let { it * it * (3 - 2 * it) }; val v = (y - fy).let { it * it * (3 - 2 * it) }
        return mix(mix(hash(ix, iy), hash(ix + 1, iy), u), mix(hash(ix, iy + 1), hash(ix + 1, iy + 1), u), v)
    }

    /** Sharp crests and round gullies, 0 to 1. */
    private fun rock(x: Float, y: Float, octaves: Int): Float {
        var sum = 0f; var amp = 0.5f; var px = x; var py = y; var last = 1f
        repeat(octaves) {
            val r = 1 - abs(2 * noise(px, py) - 1)
            sum += r * r * amp * last
            last = (r * 1.4f).coerceAtMost(1f)
            val t = px * 1.62f - py * 1.18f; py = px * 1.18f + py * 1.62f; px = t
            amp *= 0.5f
        }
        return sum
    }

    private fun soft(x: Float, y: Float): Float = noise(x, y) * 0.55f + noise(x * 2.1f + 7, y * 2.1f) * 0.3f + noise(x * 4.3f, y * 4.3f + 3) * 0.15f

    fun paint(w: Int, h: Int, summits: Int, dawn: Float): ArcScene {
        val aspect = w.toFloat() / h
        val wide = aspect > 1.15f
        val horizon = if (wide) 0.60f else 0.56f
        // The way in the picture, then put back into the landscape. One node in front of the first, so that the ridge comes from the viewer.
        val nodes = summits + 2
        val nx = FloatArray(nodes); val nz = FloatArray(nodes); val nh = FloatArray(nodes)
        for (i in 0 until nodes) {
            val k = i - 1
            val u = k.toFloat() / summits
            // The last week's summit stands on the left, clear of the day itself.
            val side = if ((summits - 1 - k) % 2 == 0) -1f else 1f
            val sx: Float; val sy: Float
            if (wide) {
                sx = if (k < 0) -0.10f else mix(0.09f, 0.74f, u) + side * 0.012f
                sy = if (k < 0) 1.10f else mix(0.80f, 0.30f, u.pow(0.9f))
            } else {
                sx = if (k < 0) 0.5f - side * 0.36f else if (k == summits) 0.60f else 0.5f + side * mix(0.24f, 0.10f, u)
                sy = if (k < 0) 1.12f else if (k == summits) 0.27f else mix(0.88f, 0.36f, (u * summits / (summits - 1f)).pow(0.92f))
            }
            nz[i] = if (k < 0) 0.62f else mix(1f, 2.6f, u)
            nx[i] = (sx - 0.5f) * aspect * nz[i]
            nh[i] = (horizon - sy) * nz[i]
        }
        val rise = (nh[nodes - 1] - nh[1]) / summits
        fun crest(i: Int, u: Float) = mix(nh[i], nh[i + 1], u) - 4 * u * (1 - u) * (rise * 0.50f + 0.022f)
        fun base(z: Float): Float = mix(nh[1], nh[nodes - 1], ((z - 1f) / 1.6f).coerceIn(-0.25f, 1.15f))

        val depth = FloatArray(DEPTHS) { NEAR * (FAR / NEAR).pow(it / (DEPTHS - 1f)) }
        val height = FloatArray(w * DEPTHS)
        for (j in 0 until DEPTHS) {
            val z = depth[j]
            for (c in 0 until w) {
                val x = ((c + 0.5f) / w - 0.5f) * aspect * z
                val bend = (soft(x * 3.1f + 11, z * 3.1f) - 0.5f) * 0.10f
                var best = -9f
                for (i in 0 until nodes - 1) {
                    val dx = nx[i + 1] - nx[i]; val dz = nz[i + 1] - nz[i]
                    val u = (((x - nx[i]) * dx + (z - nz[i]) * dz) / (dx * dx + dz * dz)).coerceIn(0f, 1f)
                    val ex = x - nx[i] - dx * u; val ez = z - nz[i] - dz * u
                    val d = sqrt(ex * ex + ez * ez)
                    // The bend grows with the distance, so that the way itself stays on the crest.
                    val far = max(0f, d + bend * min(1f, d * 5))
                    best = max(best, crest(i, u) - far * 0.98f - 0.10f * (1 - exp(-far * 9)))
                }
                val away = max(0f, base(z) - best)
                val rough = min(1f, 0.05f + away * 3.4f)
                height[j * w + c] = max(best, base(z) - 0.95f) + (rock(x * 4.6f + 3, z * 4.6f + 8, 5) - 0.42f) * 0.20f * rough + (noise(x * 40, z * 40) - 0.5f) * 0.0015f
            }
        }

        // To the sun: low, from the right, a little behind the mountains, so that the edges light up.
        val lx = 0.86f; val ly = mix(0.30f, 0.46f, dawn); val lz = 0.02f
        val ll = 1 / sqrt(lx * lx + ly * ly + lz * lz)
        val logRange = 1f / kotlin.math.ln(FAR / NEAR) * (DEPTHS - 1)
        fun ground(x: Float, z: Float): Float {
            val c = ((x / (aspect * z) + 0.5f) * w).toInt()
            if (c < 0 || c >= w || z <= NEAR || z >= FAR) return -9f
            return height[(kotlin.math.ln(z / NEAR) * logRange).toInt().coerceIn(0, DEPTHS - 1) * w + c]
        }

        val sunX = 0.86f; val sunY = mix(0.40f, 0.27f, dawn)
        val sunR = mix(0.75f, 1.25f, dawn); val sunG = mix(0.42f, 0.92f, dawn); val sunB = mix(0.32f, 0.58f, dawn)
        val sky = FloatArray(3)
        /** The sky and the far ranges at one point, in linear light. */
        fun skyAt(px: Float, py: Float) {
            val up = ((horizon - py) / horizon).coerceIn(-0.2f, 1f)
            val t = max(0f, up).pow(0.62f)
            sky[0] = mix(mix(0.27f, 0.78f, dawn), mix(0.008f, 0.030f, dawn), t)
            sky[1] = mix(mix(0.115f, 0.40f, dawn), mix(0.017f, 0.105f, dawn), t)
            sky[2] = mix(mix(0.15f, 0.22f, dawn), mix(0.062f, 0.29f, dawn), t)
            val dx = (px - sunX) * aspect; val dy = py - sunY
            val r = sqrt(dx * dx + dy * dy)
            val glow = exp(-r * 4.2f) * 0.75f + exp(-r * 16f) * 0.9f * dawn
            // Thin clouds, brighter towards the sun.
            val c = step(0.48f, 0.80f, soft(px * aspect * 2.4f + py * 2, py * 13f)) * step(0.0f, 0.25f, up) * 0.45f
            val lit = 0.25f + 1.5f * exp(-r * 2.6f)
            sky[0] += glow * sunR + c * lit * sunR * 0.42f
            sky[1] += glow * sunG * 0.8f + c * lit * sunG * 0.36f
            sky[2] += glow * sunB * 0.6f + c * lit * sunB * 0.40f
            for (k in 0..2) {
                val line = horizon - 0.115f + k * 0.045f - (rock(px * aspect * (2.2f + k) + k * 9.7f, k * 3.3f, 5) - 0.4f) * (0.16f - k * 0.03f)
                val a = step(-0.002f, 0.002f, py - line)
                if (a > 0f) {
                    val haze = 0.60f - k * 0.13f + 0.5f * step(0f, 0.10f, py - line)
                    sky[0] = mix(sky[0], mix(0.035f, mix(0.26f, 0.72f, dawn), haze), a * 0.9f)
                    sky[1] = mix(sky[1], mix(0.050f, mix(0.18f, 0.48f, dawn), haze), a * 0.9f)
                    sky[2] = mix(sky[2], mix(0.105f, mix(0.29f, 0.42f, dawn), haze), a * 0.9f)
                }
            }
        }

        val pixels = IntArray(w * h)
        val seenAt = FloatArray(w * h) { 99f }
        fun put(px: Int, py: Int, r: Float, g: Float, b: Float) {
            val fx = (px + 0.5f) / w - 0.5f; val fy = (py + 0.5f) / h - 0.5f
            val edge = 1 - 0.55f * (fx * fx + fy * fy)
            val grain = (hash(px + 77, py + 991) - 0.5f) * 0.020f
            fun tone(v: Float) = (((1 - exp(-max(0f, v) * 1.5f)).pow(1 / 2.2f).let { mix(it, it * it * (3 - 2 * it), 0.45f) } * edge + grain).coerceIn(0f, 1f) * 255 + 0.5f).toInt()
            pixels[py * w + px] = (0xFF shl 24) or (tone(r) shl 16) or (tone(g) shl 8) or tone(b)
        }
        val now = FloatArray(3); val before = FloatArray(3)
        for (c in 0 until w) {
            var last = h
            var lastY = h.toFloat()
            var any = false
            // How much of the topmost pixel the rock covers: the rest shows what stands behind it.
            var covered = 0f; var er = 0f; var eg = 0f; var eb = 0f
            fun blend(py: Int, r: Float, g: Float, b: Float) {
                if (py == last - 1 && covered > 0f) put(c, py, mix(r, er, covered), mix(g, eg, covered), mix(b, eb, covered)) else put(c, py, r, g, b)
            }
            for (j in 1 until DEPTHS - 1) {
                val z = depth[j]
                val y = height[j * w + c]
                val sy = (horizon - y / z) * h
                if (sy >= last - covered) { lastY = sy; continue }
                val x = ((c + 0.5f) / w - 0.5f) * aspect * z
                val cl = max(0, c - 1); val cr = min(w - 1, c + 1)
                val gx = (height[j * w + cr] - height[j * w + cl]) / ((cr - cl) * aspect * z / w)
                val gz = (height[(j + 1) * w + c] - height[(j - 1) * w + c]) / (depth[j + 1] - depth[j - 1])
                val nl = 1 / sqrt(gx * gx + gz * gz + 1)
                val facing = max(0f, (-gx * lx + ly - gz * lz) * nl * ll)
                var light = 1f
                if (facing > 0f) for (s in 1..18) {
                    val d = 0.012f * s * (1 + s * 0.16f)
                    val over = ground(x + lx * ll * d, z + lz * ll * d) - (y + ly * ll * d)
                    if (over > 0) light = min(light, 1 - over / (0.012f + d * 0.14f))
                    if (light <= 0f) { light = 0f; break }
                }
                val grit = noise(x * 34, z * 34 + y * 30)
                val altitude = step(-0.35f, 0.10f, y - base(z) + 0.05f)
                val snow = step(0.44f, 0.60f, nl + (grit - 0.5f) * 0.22f + altitude * 0.16f - 0.04f) * step(0.05f, 0.55f, altitude)
                val rr = mix(0.105f + grit * 0.05f, 0.82f, snow); val rg = mix(0.103f + grit * 0.05f, 0.85f, snow); val rb = mix(0.125f + grit * 0.05f, 0.92f, snow)
                val sun = facing * light * mix(1.7f, 2.5f, dawn)
                val open = (0.45f + 0.55f * nl) * mix(0.34f, 0.44f, dawn)
                now[0] = rr * (sun * sunR + open * mix(0.17f, 0.34f, dawn))
                now[1] = rg * (sun * sunG + open * mix(0.23f, 0.43f, dawn))
                now[2] = rb * (sun * sunB + open * mix(0.45f, 0.66f, dawn))
                // Air between us and the rock, and the clouds that lie in the valleys.
                val air = 1 - exp(-max(0f, z - 1.0f) * 0.27f)
                val drop = base(z) - y
                val cloud = step(0.30f, 0.62f, drop + (soft(x * 3.4f + 5, z * 4.6f) - 0.5f) * 0.34f) * 0.94f
                val warm = exp(-abs((c + 0.5f) / w - sunX) * 2.2f)
                val puff = 0.62f + 0.55f * soft(x * 6.5f + 1, z * 9f)
                val ar = mix(mix(0.10f, 0.32f, dawn), mix(0.40f, 0.80f, dawn), warm); val ag = mix(mix(0.12f, 0.36f, dawn), mix(0.23f, 0.50f, dawn), warm); val ab = mix(mix(0.24f, 0.50f, dawn), mix(0.28f, 0.35f, dawn), warm)
                for (k in 0..2) {
                    val a = if (k == 0) ar else if (k == 1) ag else ab
                    now[k] = mix(mix(now[k], a, air), a * puff * 1.05f, cloud)
                }
                if (!any) { before[0] = now[0]; before[1] = now[1]; before[2] = now[2]; any = true }
                val first = max(0, floor(sy).toInt())
                for (py in first until last) {
                    val t = if (lastY - sy < 0.01f) 1f else ((lastY - py) / (lastY - sy)).coerceIn(0f, 1f)
                    blend(py, mix(before[0], now[0], t), mix(before[1], now[1], t), mix(before[2], now[2], t))
                    seenAt[py * w + c] = z
                }
                if (first < last) {
                    val part = (first + 1 - sy).coerceIn(0f, 1f)
                    val old = if (first == last - 1) covered else 0f
                    er = mix(now[0], er, old); eg = mix(now[1], eg, old); eb = mix(now[2], eb, old)
                    covered = max(old, part)
                    last = first + 1
                }
                lastY = sy
                before[0] = now[0]; before[1] = now[1]; before[2] = now[2]
            }
            for (py in 0 until last) { skyAt((c + 0.5f) / w, (py + 0.5f) / h); blend(py, sky[0], sky[1], sky[2]) }
        }

        val trail = (0..summits * ArcScene.STEPS).map { s ->
            val i = min(s / ArcScene.STEPS, summits - 1)
            val u = (s - i * ArcScene.STEPS).toFloat() / ArcScene.STEPS
            val x = mix(nx[i + 1], nx[i + 2], u); val z = mix(nz[i + 1], nz[i + 2], u)
            val sx = x / (aspect * z) + 0.5f; val sy = horizon - ground(x, z) / z
            val px = (sx * w).toInt().coerceIn(0, w - 1); val py = (sy * h).toInt().coerceIn(0, h - 1)
            TrailPoint(sx, sy, seenAt[min(h - 1, py + 1) * w + px] > z - 0.06f)
        }
        return ArcScene(w, h, pixels, trail, summits)
    }
}
