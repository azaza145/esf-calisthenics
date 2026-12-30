package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The scene behind the pages: a great hall, pointed arches one behind the other, and a round window that is a clock.
 * Its hands show the real time and its light follows the colours of the hour.
 *
 * Every pixel is a formula of ours, there is no picture file. It is worked out once, away from the main thread, and kept:
 * nothing moves behind the text or beside a 3D athlete that is loading. Text stays readable on every part of it (HallTest).
 */
object Hall {
    /** Wide enough for thin lines; a phone draws it larger. */
    private const val WIDTH = 360
    private const val WINDOW = 0.30f
    private const val WINDOW_Y = 0.52f
    private const val HORIZON = 1.32f
    private val ARCHES = listOf(0.47f to 0.02f, 0.405f to 0.10f, 0.35f to 0.17f)

    private data class Key(val size: IntSize, val tones: Tones, val dark: Boolean, val fiveMinutes: Int)

    private val lock = Mutex()
    private var key: Key? = null
    internal var image by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Draws the hall for a page of [page] pixels, unless it is already there. */
    internal suspend fun prepare(page: IntSize, tones: Tones, dark: Boolean, minutes: Int) {
        if (page.width <= 0 || page.height <= 0) return
        val scale = min(1f, WIDTH.toFloat() / min(page.width, page.height))
        val size = IntSize(max(1, (page.width * scale).toInt()), max(1, (page.height * scale).toInt()))
        val wanted = Key(size, tones, dark, minutes / 5)
        lock.withLock {
            if (key == wanted) return
            image = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(paint(size.width, size.height, tones, dark, minutes), size.width, size.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
            key = wanted
        }
    }

    /** The hall as a picture of its own, for cards: midnight blue and brass, with the clock at [minutes]. */
    fun picture(width: Int, height: Int, minutes: Int): Bitmap {
        val scale = min(1f, WIDTH * 1.5f / min(width, height))
        val w = max(1, (width * scale).toInt())
        val h = max(1, (height * scale).toInt())
        return Bitmap.createBitmap(paint(w, h, Palette.of(ColorSet.MYSTERY, true), true, minutes), w, h, Bitmap.Config.ARGB_8888)
    }

    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun line(d: Float, w: Float) = 1 - step(w * 0.5f, w * 0.5f + 0.004f, abs(d))
    private fun wrap(x: Float, m: Float) = x - m * floor(x / m)
    private fun frac(x: Float) = x - floor(x)

    /** The pixels, from the top left. [minutes] since midnight. */
    internal fun paint(w: Int, h: Int, t: Tones, dark: Boolean, minutes: Int): IntArray {
        val out = IntArray(w * h)
        // Lengths are in hall widths. On a wide screen the hall keeps its height and stands in the middle.
        val unit = min(w.toFloat(), h / 1.5f)
        val bottom = h / unit
        val sector = (PI / 6).toFloat()
        val hour = (minutes / 60 % 12 + minutes % 60 / 60f) * sector
        val minute = minutes % 60 * (PI / 30).toFloat()
        val hx = sin(hour); val hy = -cos(hour); val mx = sin(minute); val my = -cos(minute)
        val bg = floatArrayOf(t.background.red, t.background.green, t.background.blue)
        val light = floatArrayOf(t.light.red, t.light.green, t.light.blue)
        val lamp = floatArrayOf(t.accent.red, t.accent.green, t.accent.blue)
        val c = FloatArray(3)
        for (py in 0 until h) for (px in 0 until w) {
            val u = (px + 0.5f - w / 2f) / unit
            val a = abs(u)
            val v = (py + 0.5f) / unit
            val dy = v - WINDOW_Y
            val r = hypot(u, dy)

            // The window: rings, twelve panes, a rose, and the hands of the clock.
            val inside = 1 - step(WINDOW - 0.004f, WINDOW, r)
            var iron = 0f
            val rings = line(r - WINDOW, 0.012f) + line(r - WINDOW * 0.82f, 0.003f) + line(r - 0.10f, 0.005f)
            if (r < WINDOW + 0.02f) {
                val angle = atan2(u, -dy)
                val bars = line(abs(wrap(angle + sector / 2, sector) - sector / 2) * r, 0.004f) * step(0.10f, 0.105f, r) * inside
                val leaf = wrap(angle, 2 * sector) - sector
                val petals = line(hypot(r * cos(leaf) - WINDOW * 0.67f, r * sin(leaf)) - 0.042f, 0.003f) * inside
                iron = max(max(bars, rings), max(petals, max(hand(u, dy, hx, hy, 0.15f, 0.0055f), hand(u, dy, mx, my, 0.23f, 0.0035f)))).coerceIn(0f, 1f)
            }

            // Its light: the glass, the halo, two rays that reach for the floor.
            val glow = exp(-(r / 0.42f) * (r / 0.42f)) * 0.55f + inside * (0.42f - 0.5f * r)
            val ray = (1 - abs(a / max(dy + 0.55f, 0.05f) - 0.16f) / 0.13f).coerceIn(0f, 1f) * step(WINDOW_Y, WINDOW_Y + 0.3f, v) * exp(-dy * 1.1f)

            // The walls: two circles that meet in a point, three times, each one further away.
            var wall = 0f
            var shade = 0f
            ARCHES.forEachIndexed { i, (half, top) ->
                val radius = half * 1.55f
                val spring = top + sqrt(radius * radius - (radius - half) * (radius - half))
                val d = if (v < spring) hypot(a + radius - half, v - spring) - radius else a - half
                wall = max(wall, line(d, 0.006f) * (0.9f - 0.22f * i))
                shade = max(shade, step(0f, 0.03f, d) * (0.75f - 0.2f * i))
            }

            // The floor: tiles that run away to the middle, with the light of the window on them.
            val floor = step(HORIZON - 0.02f, HORIZON + 0.22f, v)
            var tile = 0f
            var pool = 0f
            if (floor > 0f) {
                val f = ((v - HORIZON) / (bottom - HORIZON)).coerceIn(0f, 1f)
                tile = (line(frac(u / (f + 0.22f) * 5) - 0.5f, 0.03f) + line(frac(1.6f / (f + 0.12f)) - 0.5f, 0.05f)).coerceAtMost(1f) * (1 - shade)
                val wide = u / (0.16f + 0.3f * f)
                pool = exp(-wide * wide) * floor * 0.35f
            }
            val fog = step(HORIZON - 0.5f, HORIZON + 0.1f, v) * (0.5f + 0.5f * sin(u * 9 + sin(v * 7) * 1.3f)) * 0.10f

            // A lamp on each side.
            val dl = hypot(a - 0.435f, v - 0.98f)
            val lamps = exp(-(dl / 0.17f) * (dl / 0.17f)) * 0.5f + exp(-(dl / 0.02f) * (dl / 0.02f)) * 0.9f

            val lit = (glow + ray * 0.35f + pool + fog) * (1 - shade)
            // A grain smaller than one step of colour, so that dark areas have no bands.
            val grain = ((px * 73856093 xor py * 19349663).let { (it xor (it ushr 13)) * 1274126177 } ushr 24) / 255f - 0.5f
            for (k in 0..2) {
                var x = bg[k]
                if (dark) {
                    x *= 1 - 0.45f * shade
                    x += (light[k] - x) * (lit * 0.30f).coerceIn(0f, 1f)
                    x *= 1 - 0.62f * iron * inside
                    x += (light[k] - x) * (wall * 0.12f + rings * 0.13f + tile * floor * 0.05f).coerceIn(0f, 1f)
                    x += (lamp[k] - x) * lamps * 0.13f
                    if (x > bg[k]) x = bg[k] + (x - bg[k]) * t.glow
                } else {
                    x += (1 - x) * (lit * 0.8f).coerceIn(0f, 1f)
                    x += (light[k] - x) * (shade * 0.12f + wall * 0.15f + iron * 0.22f + tile * floor * 0.06f).coerceIn(0f, 1f)
                    x += (lamp[k] - x) * lamps * 0.05f
                    if (x < bg[k]) x = bg[k] + (x - bg[k]) * t.glow
                }
                c[k] = (x + grain * 1.6f / 255f).coerceIn(0f, 1f)
            }
            out[py * w + px] = (0xFF shl 24) or ((c[0] * 255 + 0.5f).toInt() shl 16) or ((c[1] * 255 + 0.5f).toInt() shl 8) or (c[2] * 255 + 0.5f).toInt()
        }
        return out
    }

    /** One hand of the clock, from a little behind the middle to [length], pointing to ([dx], [dy]). */
    private fun hand(u: Float, v: Float, dx: Float, dy: Float, length: Float, w: Float): Float {
        val along = u * dx + v * dy
        return if (along > -0.03f && along < length) 1 - step(w, w + 0.004f, abs(u * dy - v * dx)) else 0f
    }
}

/** A page with the hall or the [Yard] behind it, or the plain background when the athlete chose that. */
@Composable
fun HallPage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var size by androidx.compose.runtime.remember { mutableStateOf(IntSize.Zero) }
    val shown = EsfThemeState.backdrop
    val tones = EsfThemeState.tones
    val dark = EsfThemeState.dark
    val minutes = EsfThemeState.minutes / 5 * 5
    when (shown) {
        Backdrop.HALL -> LaunchedEffect(size, tones, dark, minutes) { Hall.prepare(size, tones, dark, minutes) }
        Backdrop.YARD -> LaunchedEffect(size, tones, dark, minutes) { Yard.prepare(size, tones, dark, Yard.season(), minutes) }
        Backdrop.PLAIN -> Unit
    }
    Box(
        modifier.fillMaxSize().onSizeChanged { size = it }.drawBehind {
            drawRect(EsfColors.Background)
            val image = when (shown) { Backdrop.HALL -> Hall.image; Backdrop.YARD -> Yard.image; Backdrop.PLAIN -> null }
            if (image != null) drawImage(image, dstSize = IntSize(this.size.width.toInt() + 1, this.size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
        },
        contentAlignment = Alignment.TopCenter,
        content = content,
    )
}
