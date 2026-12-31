package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An open notebook on a dark bench in the last sun of the day, with pencil marks in groups of five.
 *
 * The bench, the paper and the pencil are painted pixel by pixel once, away from the main thread. The marks are drawn on top,
 * so they stay sharp. Every mark is a little different, and the same mark always looks the same. Lengths are in widths of the picture.
 */
object NotebookArt {
    /** Marks on the two open pages. */
    const val PER_SPREAD = 150
    /** Height of the picture on a page of the app. */
    const val HEIGHT = 0.82f
    private const val COLUMNS = 3
    private const val ROWS = 5
    private const val PER_PAGE = PER_SPREAD / 2
    private const val MIDDLE = 0.388f
    private const val PAGE_W = 0.435f
    private const val PAGE_H = 0.61f
    private const val RULE = 0.025f
    private const val HEAD = 0.082f
    private const val TILT = -0.045f
    private const val LIFT = 0.55f
    private const val PIXELS = 390_000f

    private val COS = cos(TILT)
    private val SIN = sin(TILT)
    private val graphite = Color(0xFF35343B)
    private val goldInk = Color(0xFF9C6200)

    private data class Key(val w: Int, val h: Int, val middle: Float)
    @Volatile private var kept: Pair<Key, ImageBitmap>? = null

    fun spreads(marks: Int): Int = max(1, (marks + PER_SPREAD - 1) / PER_SPREAD)

    /** The empty notebook, [height] widths high, its middle at [middle]. Slow: not on the main thread. */
    fun scene(height: Float = HEIGHT, middle: Float = MIDDLE): ImageBitmap {
        val w = sqrt(PIXELS / height).toInt()
        val key = Key(w, (w * height).toInt(), middle)
        kept?.let { (k, image) -> if (k == key) return image }
        val image = Bitmap.createBitmap(paint(key.w, key.h, middle), key.w, key.h, Bitmap.Config.ARGB_8888).asImageBitmap()
        // Only the picture of the app page is worth keeping: a card is made once.
        if (middle == MIDDLE) kept = key to image
        return image
    }

    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun hash(x: Int, y: Int): Float { var n = x * 374761393 + y * 668265263; n = (n xor (n ushr 13)) * 1274126177; return ((n xor (n ushr 16)) and 0xFFFF) / 65535f }
    private fun noise(x: Float, y: Float): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        val fx = x - ix; val fy = y - iy
        val u = fx * fx * (3 - 2 * fx); val v = fy * fy * (3 - 2 * fy)
        return mix(mix(hash(ix, iy), hash(ix + 1, iy), u), mix(hash(ix, iy + 1), hash(ix + 1, iy + 1), u), v)
    }

    /** How high the paper stands over the bench, [s] from the fold (0) to the edge (1). */
    private fun rise(s: Float) = 0.034f * (1 - exp(-s * 7f)) * (1 - 0.62f * s.pow(1.6f))

    /** Distance to a box with round corners; under 0 inside. */
    private fun box(x: Float, y: Float, hw: Float, hh: Float, r: Float): Float {
        val qx = abs(x) - hw + r; val qy = abs(y) - hh + r
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }

    internal fun paint(w: Int, h: Int, middle: Float): IntArray {
        val out = IntArray(w * h)
        val px = 1f / w
        // The pencil: from the eraser to the point, on the bench under the notebook.
        val ex = 0.27f; val ey = middle + 0.372f
        val tx = 0.80f; val ty = middle + 0.352f
        val length = hypot(tx - ex, ty - ey)
        val dx = (tx - ex) / length; val dy = (ty - ey) / length
        val bottom = h * px
        val c = FloatArray(3)
        for (j in 0 until h) for (i in 0 until w) {
            val x = (i + 0.5f) * px; val y = (j + 0.5f) * px
            // The light of a low sun through a window at the top left: two panes with soft edges.
            val across = x * 0.55f + (y - middle) * 0.84f
            val pane = step(-0.40f, -0.24f, across) * (1 - step(0.44f, 0.66f, across)) * (1 - 0.50f * exp(-((across - 0.335f) / 0.020f).pow(2)))
            var sun = 0.16f + 0.92f * pane
            var ambient = 0.36f

            // The bench: boards with long grain, dark gaps and worn varnish.
            val board = y / 0.262f + 0.36f
            val n = floor(board).toInt()
            val f = board - n
            val warp = noise(x * 2.2f + n * 7.3f, y * 7f)
            val rings = 0.5f + 0.5f * sin((y * 95f + warp * 13f + n * 2.1f + noise(x * 1.1f, y * 24f) * 4f))
            val fibre = noise(x * 16f + n * 31f, y * 330f)
            val wood = 0.62f + 0.24f * rings + 0.34f * (fibre - 0.5f) + 0.20f * (warp - 0.5f) + 0.12f * (hash(n, 5) - 0.5f)
            val gap = exp(-(min(f, 1 - f) / 0.012f).pow(2))
            c[0] = 0.345f * wood; c[1] = 0.196f * wood; c[2] = 0.115f * wood
            var shine = 0.085f * pane * (0.55f + 0.45f * fibre) + 0.06f * exp(-((f - 0.03f) / 0.012f).pow(2)) * pane
            for (k in 0..2) c[k] *= 1 - 0.85f * gap
            shine *= 1 - gap

            // Notebook coordinates: turned a little, 0 at the fold.
            val rx = x - 0.5f; val ry = y - middle
            val u = rx * COS + ry * SIN; val v = -rx * SIN + ry * COS
            val s = abs(u) / PAGE_W
            val side = if (u < 0) -1f else 1f
            val z = rise(min(s, 1f))
            val vy = v + z * LIFT
            val cover = box(u, v - 0.004f, PAGE_W + 0.021f, PAGE_H / 2 + 0.018f, 0.014f)
            if (cover > -0.002f) {
                // Its shadow, away from the sun: hard where it touches, soft further out.
                val far = box(u - 0.022f, v - 0.030f, PAGE_W + 0.01f, PAGE_H / 2 + 0.008f, 0.03f)
                sun *= 1 - 0.88f * (1 - step(-0.022f, 0.030f, far))
                ambient *= 1 - 0.62f * (1 - step(-0.002f, 0.030f, cover))
            }
            val onBook = 1 - step(-px * 0.7f, px * 0.7f, cover)
            if (onBook > 0f) {
                shine *= 1 - onBook
                // Cloth cover.
                val weave = 0.82f + 0.18f * sin(u * 1500f) * sin(v * 1500f) + 0.2f * (noise(u * 60f, v * 60f) - 0.5f)
                val edge = 1 + 0.9f * exp(-((cover + 0.0035f) / 0.0022f).pow(2)) * (if (u + v < 0) 1f else 0.15f)
                val cloth = floatArrayOf(0.085f, 0.105f, 0.135f)
                for (k in 0..2) c[k] = mix(c[k], cloth[k] * weave * edge, onBook)

                // The pages under the open one, seen as thin edges.
                val stack = box(u, v + z * LIFT * 0.6f - 0.0035f, PAGE_W + 0.0105f, PAGE_H / 2 + 0.0085f, 0.008f)
                val page = max(abs(vy) - PAGE_H / 2, abs(u) - PAGE_W + 0.0016f * noise(v * 22f, side))
                val onStack = 1 - step(-px * 0.7f, px * 0.7f, stack)
                if (onStack > 0f) {
                    val out2 = max(page, 0f)
                    val leaf = 0.60f + 0.28f * sin(out2 * 2300f + noise(u * 9f, v * 9f) * 2f) - 9f * out2
                    c[0] = mix(c[0], 0.86f * leaf, onStack); c[1] = mix(c[1], 0.79f * leaf, onStack); c[2] = mix(c[2], 0.66f * leaf, onStack)
                    sun *= 1 - onStack * 0.75f * exp(-out2 / 0.0035f) * step(-px, px, page)
                }
                val onPage = 1 - step(-px * 0.7f, px * 0.7f, page)
                if (onPage > 0f) {
                    val fibres = 0.6f * noise(u * 260f, v * 190f) + 0.4f * noise(u * 95f + 40f, v * 130f)
                    val cloud = noise(u * 7f + 3f, v * 7f)
                    val speck = if (hash(i, j + 77) > 0.9985f) 0.86f else 1f
                    val paper = (0.945f + 0.055f * fibres + 0.035f * (cloud - 0.5f)) * speck * (1 - 0.05f * step(0.82f, 1f, s))
                    var r = 0.955f * paper; var g = 0.915f * paper; var b = 0.835f * paper
                    val top = vy + PAGE_H / 2
                    // Printed lines, a bit uneven like cheap paper.
                    val lines = (top - HEAD) / RULE
                    if (lines > -0.5f && top < PAGE_H - 0.018f) {
                        val ink = exp(-(abs(lines - floor(lines + 0.5f)) * RULE / 0.0011f).pow(2)) * (0.32f + 0.16f * noise(u * 120f, v * 120f))
                        r *= 1 - ink * 0.62f; g *= 1 - ink * 0.42f; b *= 1 - ink * 0.20f
                    }
                    val margin = exp(-((abs(u) - PAGE_W + 0.032f) / 0.0011f).pow(2)) * 0.42f
                    g *= 1 - margin * 0.45f; b *= 1 - margin * 0.40f
                    c[0] = mix(c[0], r, onPage); c[1] = mix(c[1], g, onPage); c[2] = mix(c[2], b, onPage)
                    // The curve of the paper turns it to the sun or away from it.
                    val slope = (rise(min(s + 0.01f, 1f)) - rise(max(s - 0.01f, 0f))) / (0.02f * PAGE_W) * side
                    val wave = (noise(u * 5f + 9f, v * 3.2f) - 0.5f) * 0.10f
                    val turned = ((0.80f - 0.95f * (slope * -1f) * 0.55f + wave) / 0.80f).coerceIn(0.25f, 1.16f)
                    val fold = 1 - 0.80f * exp(-abs(u) / 0.011f) - 0.16f * exp(-abs(u) / 0.05f)
                    // One corner that has been turned many times.
                    val corner = hypot(max(0f, PAGE_W - u), max(0f, PAGE_H / 2 - vy))
                    val curl = if (u > 0) 0.10f * exp(-(corner / 0.05f).pow(2)) - 0.16f * exp(-((corner - 0.075f) / 0.022f).pow(2)) else 0f
                    sun *= mix(1f, turned * (fold + curl), onPage)
                    ambient = mix(ambient, 0.46f * fold, onPage)
                }
            }

            // The pencil and its shadow.
            val a = (x - ex) * dx + (y - ey) * dy
            val p = -(x - ex) * dy + (y - ey) * dx
            val thick = 0.0112f
            val shadow = hypot(max(0f, max(-a, a - length + 0.012f)), max(0f, abs(p - 0.0125f) - 0.004f))
            if (cover > 0f) { sun *= 1 - 0.85f * exp(-(shadow / 0.0085f).pow(2)); ambient *= 1 - 0.5f * exp(-(shadow / 0.007f).pow(2)) }
            val cone = 0.052f
            val half = if (a > length - cone) thick * (length - a) / cone else thick
            val body = max(abs(p) - max(half, 0.0006f), max(-a, a - length))
            val onPencil = 1 - step(-px * 0.95f, px * 0.95f, body)
            if (onPencil > 0f) {
                val q = p / thick
                val round = sqrt(max(0f, 1 - (p / max(half, 0.0008f)).pow(2)))
                var lit: Float; val col: FloatArray
                val scallop = length - cone - 0.004f * abs(sin(q * 4.7f))
                when {
                    a < 0.026f -> { col = floatArrayOf(0.72f, 0.40f, 0.36f); lit = 0.35f + 0.75f * round * (1 - 0.35f * q) }
                    a < 0.056f -> { col = floatArrayOf(0.80f, 0.62f, 0.32f); lit = (0.25f + 0.9f * round.pow(1.6f) * (1 - 0.4f * q)) * (0.86f + 0.14f * sin(a * 1900f)) }
                    a < scallop -> {
                        // Three of its six sides are seen.
                        val facet = 0.96f - 0.22f * step(-0.50f, -0.34f, q) - 0.38f * step(0.34f, 0.50f, q)
                        col = floatArrayOf(0.50f, 0.115f, 0.075f)
                        lit = facet + 0.55f * exp(-((q + 0.42f) / 0.10f).pow(2)) + 0.06f * noise(a * 90f, q * 3f)
                        if (a > scallop - 0.0022f) lit *= 1.35f
                    }
                    a < length - 0.0135f -> { col = floatArrayOf(0.86f, 0.64f, 0.40f); lit = (0.45f + 0.65f * round * (1 - 0.4f * q)) * (0.90f + 0.16f * noise(a * 60f, q * 9f)) }
                    else -> { col = floatArrayOf(0.13f, 0.13f, 0.14f); lit = 0.5f + 1.1f * round * (1 - 0.6f * q) }
                }
                for (k in 0..2) c[k] = mix(c[k], col[k] * lit, onPencil)
                sun = mix(sun, 0.22f + 0.95f * pane, onPencil); ambient = mix(ambient, 0.30f, onPencil)
                shine = mix(shine, 0f, onPencil)
            }

            // Darker to the corners, so the eye stays on the paper.
            val vx = (x - 0.46f) / 0.80f; val wy = (y - middle) / max(0.62f, bottom * 0.62f)
            val dim = 1 - 0.52f * step(0.45f, 1.25f, hypot(vx, wy))
            val grain = (hash(i * 3 + 1, j * 7 + 2) - 0.5f) * 0.016f
            val red = (c[0] * (sun * 1.00f + ambient * 0.46f) + shine * 1.00f) * dim
            val green = (c[1] * (sun * 0.775f + ambient * 0.455f) + shine * 0.70f) * dim
            val blue = (c[2] * (sun * 0.55f + ambient * 0.56f) + shine * 0.42f) * dim
            out[j * w + i] = (0xFF shl 24) or (tone(red + grain) shl 16) or (tone(green + grain) shl 8) or tone(blue + grain)
        }
        return out
    }

    /** Bright parts bend softly instead of burning out. */
    private fun tone(x: Float): Int {
        val v = max(0f, x)
        return ((if (v < 0.60f) v else 0.60f + 0.40f * (1 - exp(-(v - 0.60f) / 0.40f))) * 255 + 0.5f).toInt().coerceIn(0, 255)
    }

    /** A point of the page [side] (0 left, 1 right), from its top left corner, in the picture. */
    private fun at(side: Int, x: Float, y: Float, middle: Float): Offset {
        val u = if (side == 0) x - PAGE_W else x
        val v = y - PAGE_H / 2 - rise((abs(u) / PAGE_W).coerceAtMost(1f)) * LIFT
        return Offset(0.5f + u * COS - v * SIN, middle + u * SIN + v * COS)
    }

    private fun corner(slot: Int): Triple<Int, Float, Float> {
        val group = slot % PER_PAGE / 5
        val side = slot / PER_PAGE
        val left = if (side == 0) 0.056f else 0.046f
        return Triple(side, left + group % COLUMNS * 0.116f, HEAD + RULE * (3 + 4 * (group / COLUMNS)))
    }

    /**
     * Mark number [n], counted from 0 over the whole notebook. [drawn]: how much of the stroke is there, 0 to 1.
     * Small grains of graphite instead of a line, denser in the middle of the stroke, as a pencil does on rough paper.
     */
    private fun DrawScope.mark(n: Int, middle: Float, drawn: Float = 1f) {
        val (side, gx, base) = corner(n % PER_SPREAD)
        fun r(k: Int) = hash(n * 31 + k, n + k * 17) - 0.5f
        val k = n % 5
        val from: Offset; val to: Offset
        if (k < 4) {
            val x = gx + 0.004f + k * 0.0185f + r(1) * 0.0055f
            from = Offset(x + 0.003f + r(2) * 0.006f, base - 0.057f + r(3) * 0.010f)
            to = Offset(x - 0.001f + r(4) * 0.005f, base - 0.002f + r(5) * 0.008f)
        } else {
            from = Offset(gx - 0.010f + r(1) * 0.007f, base - 0.011f + r(2) * 0.010f)
            to = Offset(gx + 0.074f + r(3) * 0.008f, base - 0.046f + r(4) * 0.012f)
        }
        val bow = r(6) * 0.007f
        val w = size.width
        val grains = 170
        val press = 0.92f + r(7) * 0.3f
        for (g in 0 until (grains * drawn).toInt()) {
            val t = g / (grains - 1f)
            val swell = 0.55f + 0.45f * sin((t * 0.86f + 0.10f) * 3.1416f)
            repeat(4) { l ->
                val spread = (hash(g * 7 + l, n * 13 + 3) - 0.5f) * 0.0040f * swell
                val along = (to.x - from.x); val down = (to.y - from.y)
                val len = hypot(along, down)
                val bend = bow * sin(t * 3.1416f)
                val p = at(side, from.x + along * t - down / len * (spread + bend), from.y + down * t + along / len * (spread + bend), middle)
                val tooth = hash(g * 3 + l * 5, n * 7 + l)
                if (tooth > 0.24f) drawCircle(graphite, w * (0.0006f + 0.0007f * swell * tooth), Offset(p.x * w, p.y * w), alpha = (0.20f + 0.40f * tooth) * swell.pow(0.5f) * press.coerceAtMost(1f))
            }
        }
    }

    /**
     * What is written on the open pages: the heading, the first [marks] marks of the notebook that belong to [spread], and
     * [newest], the day of the last one, next to it. [text]: measured for a picture [Size.width] pixels wide.
     */
    fun DrawScope.writing(marks: Int, spread: Int, newest: String?, text: TextMeasurer, middle: Float = MIDDLE) {
        for (n in spread * PER_SPREAD until min(marks, (spread + 1) * PER_SPREAD)) mark(n, middle)
        hand("The times I got back up", 0, 0.056f, HEAD - 0.047f, 0.029f, graphite.copy(alpha = 0.80f), text, middle)
        if (spreads(marks) > 1) hand("${spread * 2 + 1}", 0, 0.040f, PAGE_H - 0.042f, 0.021f, graphite.copy(alpha = 0.6f), text, middle)
        if (newest != null && marks > 0 && spread == (marks - 1) / PER_SPREAD) {
            val (side, x, base) = corner((marks - 1) % PER_SPREAD)
            hand(newest, side, x - 0.004f, base + 0.0015f, 0.0235f, goldInk, text, middle)
        }
    }

    private fun DrawScope.hand(s: String, side: Int, x: Float, y: Float, size: Float, color: Color, text: TextMeasurer, middle: Float) {
        val w = this.size.width
        val line = text.measure(s, TextStyle(color = color, fontSize = (size * w).sp, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold), density = Density(1f), softWrap = false, maxLines = 1)
        val p = at(side, x, y, middle) * w
        rotate(TILT * 57.2958f - 0.6f, p) { drawText(line, topLeft = p) }
    }

    /** The marks from [from] on, [drawn] of them so far (2.5: two and a half). */
    internal fun DrawScope.newMarks(from: Int, drawn: Float) {
        for (n in from until from + kotlin.math.ceil(drawn).toInt()) mark(n, MIDDLE, (drawn - (n - from)).coerceIn(0f, 1f))
    }

    internal fun page(width: Int, height: Int, scene: ImageBitmap, marks: Int, spread: Int, newest: String?, text: TextMeasurer): ImageBitmap {
        val img = ImageBitmap(width, height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(width.toFloat(), height.toFloat())) {
            drawImage(scene, dstSize = IntSize(width, height), filterQuality = FilterQuality.High)
            writing(marks, spread, newest, text)
        }
        return img
    }
}

/** The notebook with [marks] marks, open at [spread]. Marks after the first [seen] are drawn in once with a pencil stroke. */
@Composable
fun Notebook(marks: Int, seen: Int, spread: Int, newest: String?, description: String, modifier: Modifier = Modifier) {
    val still = LocalReducedMotion.current
    val text = rememberTextMeasurer(0)
    var width by remember { mutableStateOf(0) }
    // Once drawn in, a mark stays: not again after turning the pages or the phone.
    var inked by rememberSaveable { mutableStateOf(seen) }
    val end = min(marks, (spread + 1) * NotebookArt.PER_SPREAD)
    // More than a few strokes would be a wait, not a pleasure.
    val from = if (still) end else max(max(inked, spread * NotebookArt.PER_SPREAD), end - 5).coerceAtMost(end)
    val pen = remember(from, end) { Animatable(0f) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    var whole by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(width, marks, spread, newest, from) {
        if (width == 0) return@LaunchedEffect
        // Another page stays in sight until the new one is ready.
        val height = (width * NotebookArt.HEIGHT).toInt()
        val scene = withContext(Dispatchers.Default) { NotebookArt.scene() }
        val done = withContext(Dispatchers.Default) { NotebookArt.page(width, height, scene, end, spread, newest, text) }
        if (from < end && pen.value < end - from) {
            before = withContext(Dispatchers.Default) { NotebookArt.page(width, height, scene, from, spread, null, text) }
            whole = null
            pen.animateTo((end - from).toFloat(), tween(180 + 330 * (end - from), delayMillis = 350, easing = LinearEasing))
        }
        whole = done
        if (from < end) inked = end
    }
    Canvas(
        modifier.aspectRatio(1 / NotebookArt.HEIGHT).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B110B))
            .onSizeChanged { width = min(it.width, 1400) }.semantics { contentDescription = description },
    ) {
        val image = whole ?: before ?: return@Canvas
        drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
        if (whole == null) with(NotebookArt) { newMarks(from, pen.value) }
    }
}
