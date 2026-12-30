package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.Pictogram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A year as one picture: a mountain at night with 365 lamps on the path to its summit. A lamp is lit for each day that was
 * done, and the night turns into a sunrise as they add up. The athlete's hold stands in front.
 *
 * The mountain is a real height map seen in perspective: one column of ground per column of pixels, from near to far. So
 * the lamps shine on the ground around them and hide behind it. Worked out once, away from the main thread, and kept.
 */
object YearArt {
    const val WIDTH = 540
    const val HEIGHT = 675
    const val LAMPS = 365

    private const val W = WIDTH
    private const val H = HEIGHT
    private const val HORIZON = 0.47f * H
    private const val EYE = 0.5f
    /** Slices of ground, each a little further than the one before. */
    private const val STEPS = 430
    private const val NEAR = 0.74f
    private const val FAR = 3.5f
    private val RATIO = ln(FAR / NEAR) / STEPS

    /** [lamp]: where the lamp of today is, as shares of the width and the height. */
    class Scene(val image: ImageBitmap, val lamp: Offset, val days: Int, val hold: Pictogram?)

    private val lock = Mutex()
    private var key: List<Any?>? = null
    /** The last picture, shown until the next one is ready. */
    @Volatile
    internal var kept: Scene? = null
        private set

    /** The picture after [days] done days. [today]: the last of them is today's. */
    suspend fun scene(days: Int, today: Boolean, hold: Pictogram?): Scene = lock.withLock {
        val wanted = listOf(days, today, hold)
        kept?.takeIf { key == wanted } ?: withContext(Dispatchers.Default) {
            val lamp = FloatArray(2)
            val pixels = paint(days, today, hold, lamp)
            Scene(Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888).asImageBitmap(), Offset(lamp[0], lamp[1]), days, hold)
        }.also { kept = it; key = wanted }
    }

    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun hash(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xFFFF) / 65535f
    }

    private fun noise(x: Float, y: Float): Float {
        val fx = floor(x); val fy = floor(y)
        val i = fx.toInt(); val j = fy.toInt()
        val a = x - fx; val b = y - fy
        val s = a * a * (3 - 2 * a); val t = b * b * (3 - 2 * b)
        return mix(mix(hash(i, j), hash(i + 1, j), s), mix(hash(i, j + 1), hash(i + 1, j + 1), s), t)
    }

    private fun cloud(x: Float, y: Float, times: Int): Float {
        var sum = 0f; var part = 0.5f; var k = 1f
        repeat(times) { sum += part * noise(x * k + it * 17, y * k - it * 9); part *= 0.5f; k *= 2.03f }
        return sum
    }

    /** Sharp crests, soft valleys. */
    private fun ridges(x: Float, y: Float): Float {
        var sum = 0f; var part = 0.5f; var k = 1f
        repeat(5) { val n = 1 - abs(2 * noise(x * k + it * 31, y * k + it * 13) - 1); sum += part * n * n; part *= 0.48f; k *= 2.1f }
        return sum
    }

    private const val TOP_X = 0.32f
    private const val TOP_Z = 2.7f
    private fun slope(x: Float, z: Float): Float {
        val r = hypot((x - TOP_X) * 0.85f, z - TOP_Z) / 1.9f
        return if (r >= 1) (1 - r) * 0.25f else 1.55f * (1 - r).pow(1.25f)
    }

    private class Spot(val u: Float, val z: Float)

    /** The bends of the path, then 365 places along it, closer together on the picture when they are far away. */
    private fun path(): Pair<List<Spot>, List<Spot>> {
        val n = 4000
        val fine = List(n + 1) { i ->
            val t = i / n.toFloat()
            val swing = asin(sin(2 * PI.toFloat() * (4.75f * t.pow(0.9f)) + 0.6f) * 0.97f) / (PI.toFloat() / 2) + (cloud(t * 34, 2f, 3) - 0.44f) * 0.42f
            val wide = if (t < 0.35f) mix(0.19f, 0.27f, t / 0.35f) else mix(0.27f, 0.012f, ((t - 0.35f) / 0.65f).pow(0.85f))
            Spot(mix(0.25f, TOP_X / TOP_Z, step(0f, 0.6f, t)) + swing * wide, mix(1.02f, TOP_Z - 0.03f, t))
        }
        val sy = FloatArray(n + 1) { HORIZON - (slope(fine[it].u * fine[it].z, fine[it].z) - EYE) / fine[it].z * W }
        val along = FloatArray(n + 1)
        for (i in 1..n) along[i] = along[i - 1] + hypot((fine[i].u - fine[i - 1].u) * W, sy[i] - sy[i - 1]) * fine[i].z.pow(0.8f)
        var k = 0
        return fine to List(LAMPS) { d -> while (along[k] < along[n] * d / (LAMPS - 1f) && k < n) k++; fine[k] }
    }

    /** The pixels from the top left. [lamp] gets the place of today's lamp. */
    internal fun paint(days: Int, today: Boolean, hold: Pictogram?, lamp: FloatArray = FloatArray(2)): IntArray {
        val lit = days.coerceIn(0, LAMPS)
        val year = lit / LAMPS.toFloat()
        val blue = step(0.15f, 0.65f, year)
        val dawn = step(0.45f, 1f, year)
        val moon = 1 - 0.85f * step(0.4f, 0.95f, year)
        val red = FloatArray(W * H); val green = FloatArray(W * H); val blu = FloatArray(W * H)
        val sunX = 0.13f; val sunY = mix(0.56f, 0.375f, dawn)
        val haze = floatArrayOf(
            mix(mix(0.030f, 0.115f, blue), 0.95f, dawn), mix(mix(0.050f, 0.130f, blue), 0.46f, dawn), mix(mix(0.105f, 0.240f, blue), 0.26f, dawn),
        )
        val zenith = floatArrayOf(
            mix(mix(0.005f, 0.014f, blue), 0.075f, dawn), mix(mix(0.010f, 0.032f, blue), 0.155f, dawn), mix(mix(0.030f, 0.105f, blue), 0.36f, dawn),
        )

        // The sky: haze at the horizon, a milky band and stars, the moon, clouds lit from below, three far ranges.
        for (py in 0 until (H * 0.72f).toInt()) for (px in 0 until W) {
            val u = px / W.toFloat(); val v = py / W.toFloat()
            val up = (1 - py / HORIZON).coerceIn(0f, 1f)
            val low = exp(-up * 3.4f)
            val ds = hypot(u - sunX, v - sunY * H / W)
            val near = exp(-ds * 3.1f) * dawn
            var r = mix(zenith[0], haze[0], low) * (1 - 0.45f * dawn * (1 - near)) + near * 0.85f
            var g = mix(zenith[1], haze[1], low) * (1 - 0.25f * dawn * (1 - near)) + near * 0.36f
            var b = mix(zenith[2], haze[2], low) + near * 0.03f
            val night = (1 - blue * 0.55f) * (1 - dawn)
            if (night > 0.01f) {
                val band = exp(-((u * 0.75f + v - 0.52f) / 0.13f).let { it * it }) * cloud(u * 7, v * 7, 4) * 0.075f * night
                r += band * 0.75f; g += band * 0.80f; b += band * 1.15f
                val s = hash(px * 3 + 11, py * 7 + 5)
                if (s > 0.9972f) { val k = ((s - 0.9972f) / 0.0028f).pow(5) * 1.1f * night * (0.25f + up); r += k * 0.85f; g += k * 0.92f; b += k * 1.05f }
            }
            val dm = hypot(u - 0.865f, v - 0.125f) / 0.030f
            if (dm < 12) {
                val disc = 1 - step(0.93f, 1.04f, dm)
                val face = disc * (0.20f + 0.85f * step(0.25f, 0.62f, cloud(u * 48 + 2, v * 48, 4)))
                val halo = exp(-dm * 0.62f) * 0.075f * moon
                r += face * 0.95f * moon + halo * 0.7f; g += face * 0.97f * moon + halo * 0.85f; b += face * 0.92f * moon + halo * 1.15f
            }
            val streak = step(0.47f, 0.74f, cloud(u * 2.6f + 3, v * 13, 5)) * step(0.02f, 0.35f, up) * (1 - step(0.45f, 0.95f, up))
            if (streak > 0) {
                val warm = dawn * (0.35f + 1.2f * exp(-ds * 2.2f))
                r = mix(r, haze[0] * 0.5f + warm * 0.95f, streak * 0.6f); g = mix(g, haze[1] * 0.5f + warm * 0.40f, streak * 0.6f); b = mix(b, haze[2] * 0.55f + warm * 0.20f, streak * 0.6f)
            }
            if (dawn > 0.75f) { val disc = (1 - step(0.040f, 0.043f, ds)) * step(0.75f, 0.80f, dawn); r += disc * 5f; g += disc * 3.4f; b += disc * 1.6f }
            for (k in 0..2) {
                val crest = HORIZON - (0.115f - 0.040f * k) * W * (0.25f + 1.15f * ridges(u * (2.1f + k) + 5 + k * 7, k * 3.7f + 0.5f)) + (k * 0.022f) * W
                val on = (py + 0.5f - crest).coerceIn(0f, 1f)
                if (on > 0) {
                    val far = 0.72f - 0.20f * k + 0.25f * step(crest, crest + 60, py.toFloat())
                    val glow = near * 0.55f
                    r = mix(r, haze[0] * far * 0.62f + zenith[0] * 0.4f + glow * 0.75f, on); g = mix(g, haze[1] * far * 0.66f + zenith[1] * 0.4f + glow * 0.32f, on); b = mix(b, haze[2] * far * 0.78f + zenith[2] * 0.4f + glow * 0.08f, on)
                }
            }
            val i = py * W + px
            red[i] = r; green[i] = g; blu[i] = b
        }

        // The ground. Near the path it is smooth, and the lamps that are lit warm it.
        val (fine, places) = path()
        val calm = FloatArray(W * STEPS)
        val trail = FloatArray(W * STEPS)
        val warmth = FloatArray(W * STEPS)
        fun around(s: Spot, reach: Float, put: (Int, Float) -> Unit) {
            val c = (s.u + 0.5f) * W; val k = ln(s.z / NEAR) / RATIO
            val rc = reach / s.z * W; val rk = reach / s.z / RATIO
            for (a in max(0, (c - rc).toInt())..min(W - 1, (c + rc).toInt())) for (q in max(0, (k - rk).toInt())..min(STEPS - 1, (k + rk).toInt())) {
                val d = hypot((a + 0.5f - c) / rc, (q - k) / rk)
                if (d < 1) put(a * STEPS + q, d)
            }
        }
        for (i in fine.indices step 8) {
            around(fine[i], 0.060f) { at, d -> calm[at] = max(calm[at], 1 - step(0.25f, 1f, d)) }
            around(fine[i], 0.016f) { at, d -> trail[at] = max(trail[at], 1 - step(0.5f, 1f, d)) }
        }
        for (i in 0 until lit) {
            val latest = today && i == lit - 1
            around(places[i], if (latest) 0.30f else 0.15f) { at, d -> warmth[at] += (if (latest) 1.5f else if (i == lit - 1) 0.5f else 0.17f) * (1 - d) * (1 - d) / (1 + 9 * d * d) }
        }
        val zs = FloatArray(STEPS + 1) { NEAR * exp(RATIO * it) }
        val high = FloatArray(W * STEPS)
        for (c in 0 until W) for (k in 0 until STEPS) {
            val z = zs[k]; val x = ((c + 0.5f) / W - 0.5f) * z
            val base = slope(x, z)
            val at = c * STEPS + k
            val rough = (0.17f + 0.30f * (base / 1.55f).coerceIn(0f, 1f)) * (1 - 0.93f * calm[at]) * (1 - 0.6f * step(0.25f, 0f, hypot(x - TOP_X, z - TOP_Z)))
            high[at] = base + (ridges(x * 2.3f + 4, z * 2.3f) - 0.42f) * rough + (cloud(x * 26, z * 26, 3) - 0.44f) * 0.035f * (1 - calm[at])
        }
        // Nothing nearer may stand in front of the path: all 365 lamps have to be seen.
        for (f in fine) {
            val mid = ((f.u + 0.5f) * W).toInt()
            val over = (slope(f.u * f.z, f.z) + 0.004f - EYE) / f.z - 1.5f / W
            for (c in max(0, mid - 2)..min(W - 1, mid + 2)) for (k in 0 until min(STEPS, (ln((f.z - 0.02f) / NEAR) / RATIO).toInt())) { val at = c * STEPS + k; high[at] = min(high[at], EYE + over * zs[k]) }
        }
        val depth = FloatArray(W * H) { 99f }
        val sky = FloatArray(3 * H); val bare = FloatArray(H)
        for (c in 0 until W) {
            val u = (c + 0.5f) / W - 0.5f
            var top = H.toFloat()
            for (k in 0 until STEPS - 1) {
                val at = c * STEPS + k
                val z = zs[k]; val h = high[at]
                val y = HORIZON - (h - EYE) / z * W
                if (y >= top) continue
                val side = if (c < W - 1) at + STEPS else at; val other = if (c > 0) at - STEPS else at
                val hx = (high[side] - high[other]) / (z * (if (side == at || other == at) 1f else 2f) / W)
                val hz = (high[at + 1] - h) / (zs[k + 1] - z)
                val l = 1 / sqrt(1 + hx * hx + hz * hz)
                val moonlight = max(0f, (-hx * 0.62f + 0.55f + hz * 0.56f) * l) * moon
                val sunlight = max(0f, (hx * 0.86f + 0.30f + hz * 0.36f) * l) * dawn
                val x = u * z
                val grain = cloud(x * 40, z * 40, 3)
                val snow = step(0.62f, 0.98f, h + (grain - 0.44f) * 0.55f - (1 - l) * 0.35f) * (1 - trail[at] * 0.7f)
                val stone = 0.10f + 0.15f * grain + trail[at] * 0.20f
                val ar = mix(stone, 0.78f, snow); val ag = mix(stone * 1.02f, 0.82f, snow); val ab = mix(stone * 1.12f, 0.92f, snow)
                val w = warmth[at] * (0.35f + 0.65f * l)
                // Hollows get less of the open sky than crests.
                val round = (high[max(0, c - 7) * STEPS + k] + high[min(W - 1, c + 7) * STEPS + k] + high[c * STEPS + max(0, k - 7)] + high[c * STEPS + min(STEPS - 1, k + 7)]) / 4
                val open = (0.62f + (h - round) * 26 / z).coerceIn(0.12f, 1.25f)
                val soft = (0.45f + 0.55f * l) * open
                var r = ar * (moonlight * open * 0.19f + zenith[0] * 0.75f * soft + haze[0] * 0.10f + sunlight * open * 1.5f) + (ar + 0.08f) * w * 1.9f
                var g = ag * (moonlight * open * 0.25f + zenith[1] * 0.75f * soft + haze[1] * 0.10f + sunlight * open * 0.70f) + (ag + 0.06f) * w * 1.02f
                var b = ab * (moonlight * open * 0.39f + zenith[2] * 0.75f * soft + haze[2] * 0.10f + sunlight * open * 0.36f) + (ab + 0.04f) * w * 0.34f
                val mist = (exp(-max(0f, h + 0.05f) / 0.20f) * step(0.80f, 1.5f, z) * (0.35f + 0.9f * cloud(x * 3, z * 2.4f, 4)) + 1 - exp(-(z - NEAR) * 0.13f)).coerceIn(0f, 0.92f)
                val warmSide = dawn * exp(-abs(u + 0.25f) * 4) * 0.35f
                r = mix(r, haze[0] * 0.85f + warmSide, mist); g = mix(g, haze[1] * 0.85f + warmSide * 0.42f, mist); b = mix(b, haze[2] * 0.9f, mist)
                // A slice covers part of the pixel at its top: that keeps the crests smooth.
                for (py in max(0, y.toInt())..min(H - 1, top.toInt())) {
                    val part = min(top, py + 1f) - max(y, py.toFloat())
                    if (part <= 0) continue
                    val i = py * W + c
                    if (depth[i] > 50f) { sky[3 * py] = red[i]; sky[3 * py + 1] = green[i]; sky[3 * py + 2] = blu[i]; bare[py] = 1f; red[i] = 0f; green[i] = 0f; blu[i] = 0f }
                    red[i] += r * part; green[i] += g * part; blu[i] += b * part; bare[py] -= part
                    if (part > 0.4f || depth[i] > 50f) depth[i] = z
                }
                top = y
            }
            val crest = top.toInt()
            if (crest in 0 until H && depth[crest * W + c] < 50f) { val i = crest * W + c; val left = max(0f, bare[crest]); red[i] += sky[3 * crest] * left; green[i] += sky[3 * crest + 1] * left; blu[i] += sky[3 * crest + 2] * left }
        }

        // Mist in the valley between the mountain and the rock: it sets the athlete off.
        for (py in (0.62f * H).toInt() until H) for (px in 0 until W) {
            val x = px / W.toFloat(); val y = py / H.toFloat()
            val k = step(0.66f + 0.12f * x, 0.92f + 0.05f * x, y + (cloud(x * 4, y * 9, 4) - 0.44f) * 0.16f) * 0.80f
            val i = py * W + px; val sun = dawn * exp(-x * 2.2f) * 0.25f
            red[i] = mix(red[i], haze[0] * 0.8f + 0.004f + sun, k); green[i] = mix(green[i], haze[1] * 0.85f + 0.008f + sun * 0.45f, k); blu[i] = mix(blu[i], haze[2] * 0.95f + 0.016f, k)
        }

        // The lamps: a small cold bead waits for its day, a lit one glows.
        fun glow(cx: Float, cy: Float, reach: Float, add: (Int, Float, Float) -> Unit) {
            for (y in max(0, (cy - reach).toInt())..min(H - 1, (cy + reach).toInt())) for (x in max(0, (cx - reach).toInt())..min(W - 1, (cx + reach).toInt())) add(y * W + x, x + 0.5f - cx, y + 0.5f - cy)
        }
        val now = if (today) lit - 1 else min(lit, LAMPS - 1)
        for (i in LAMPS - 1 downTo 0) {
            val s = places[i]
            val cx = (s.u + 0.5f) * W
            val cy = HORIZON - (slope(s.u * s.z, s.z) + 0.016f - EYE) / s.z * W
            if (i == now) { lamp[0] = cx / W; lamp[1] = cy / H }
            if (cx < 0 || cx >= W || cy < 0 || cy >= H || depth[cy.toInt() * W + cx.toInt()] < s.z - 0.06f) continue
            val size = 1.9f / s.z
            if (i >= lit) glow(cx, cy, 3f) { at, x, y ->
                val k = exp(-(x * x + y * y) / (size * size * 0.30f)) * (if (i == now) 0.75f else 0.13f + 0.12f * dawn)
                red[at] += k * (if (i == now) 1f else 0.62f); green[at] += k * 0.72f; blu[at] += k * (if (i == now) 0.45f else 1f)
            } else {
                val latest = today && i == now
                glow(cx, cy, if (latest) 60f else 9 * size + 2) { at, x, y ->
                    val d2 = (x * x + y * y) / (size * size)
                    var k = exp(-d2 / 0.34f) * 3.4f + 0.045f / (1 + d2 * 0.9f) * step(80f, 20f, d2)
                    if (latest) {
                        val d = sqrt(x * x + y * y)
                        k = exp(-d2 / 1.8f) * 7 + exp(-d / 9f) * 0.75f + exp(-abs(x) / 15f - abs(y) / 0.8f) * 0.8f + exp(-abs(y) / 15f - abs(x) / 0.8f) * 0.8f
                        k *= step(60f, 25f, d)
                    }
                    red[at] += k; green[at] += k * 0.60f; blu[at] += k * 0.24f
                }
            }
        }

        foreground(red, green, blu, hold, haze, moon, dawn, year)

        val out = IntArray(W * H)
        for (py in 0 until H) for (px in 0 until W) {
            val i = py * W + px
            val dx = px / W.toFloat() - 0.5f; val dy = py / H.toFloat() - 0.5f
            val edge = (1 - 0.55f * (dx * dx + dy * dy)) * 1.45f
            val grain = (hash(px + 91, py + 17) - 0.5f) * 3.2f
            fun tone(x: Float) = ((1 - exp(-x * edge)).pow(1 / 2.2f) * 255 + grain + 0.5f).toInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (tone(red[i]) shl 16) or (tone(green[i]) shl 8) or tone(blu[i])
        }
        return out
    }

    private const val GROUND = 0.905f * H
    private const val SCALE = 2.9f

    /** The rock the athlete is on and the athlete, dark against the valley, with light along the edges that face it. */
    private fun foreground(red: FloatArray, green: FloatArray, blu: FloatArray, hold: Pictogram?, haze: FloatArray, moon: Float, dawn: Float, year: Float) {
        // Warm light from the lamps on the right, cold light from the moon, the sun from behind on the left.
        val lamps = 0.10f + 0.75f * sqrt(year)
        fun edge(px: Int) = GROUND + 3 - 5 * cloud(px * 0.02f, 3f, 4) + step(0.50f, 1.0f, px / W.toFloat()) * 30
        for (px in 0 until W) {
            val rim = edge(px)
            for (py in max(0, rim.toInt() - 1) until H) {
                val on = (py + 1 - rim).coerceIn(0f, 1f)
                if (on <= 0) continue
                val deep = (py - rim) / (H - rim)
                val n = cloud(px * 0.016f / (0.35f + deep), 16 / (0.35f + deep), 5)
                val m = cloud((px + 2) * 0.016f / (0.35f + deep), 16 / (0.35f + deep), 5)
                val face = (n - m) * 16
                val line = exp(-(py - rim) / 1.6f)
                val warm = lamps * (0.10f + 0.9f * px / W) * max(0f, 0.35f - face) * 0.16f + line * lamps * 0.22f * (px / W.toFloat())
                val cold = moon * (max(0f, 0.3f + face) * 0.030f + line * 0.07f)
                val sun = dawn * (max(0f, 0.35f + face) * 0.22f + line * 0.9f) * (1.15f - px / W.toFloat())
                val body = (0.15f + n) * 0.020f
                val i = py * W + px
                val dim = 1 - 0.55f * deep
                red[i] = mix(red[i], (body * (0.4f + haze[0]) + warm + cold * 0.6f + sun) * dim, on)
                green[i] = mix(green[i], (body * (0.4f + haze[1]) + warm * 0.55f + cold * 0.8f + sun * 0.5f) * dim, on)
                blu[i] = mix(blu[i], (body * (0.5f + haze[2]) + warm * 0.2f + cold * 1.25f + sun * 0.24f) * dim, on)
            }
        }
        if (hold == null) return
        val hangs = hold.limbs[3].b.y < hold.limbs[1].a.y && hold.props.any { min(it.a.y, it.b.y) in 0f..45f && abs(it.a.y - it.b.y) < 1 }
        val raised = hold.props.any { min(it.a.y, it.b.y) > 75 && abs(it.a.x - it.b.x) in 1f..40f }
        val bones = body(hold)
        val floorY = bones.maxOf { max(it.a.y + it.wa / 2, it.b.y + it.wb / 2) }.let { if (hangs) max(92f, it + 6) else if (raised) it + 4 else it }
        val ox = 0.285f * W - 50 * SCALE
        val oy = GROUND - floorY * SCALE
        val gear = gear(hold, floorY)
        // A soft dark place on the rock under the athlete.
        for (py in (GROUND - 2).toInt() until H) for (px in 0 until W * 6 / 10) {
            val x = (px - ox) / SCALE
            val over = bones.minOf { b -> max(0f, max(min(b.a.x, b.b.x) - x, x - max(b.a.x, b.b.x))) + (floorY - max(b.a.y, b.b.y)) * 0.5f }
            val k = 1 - 0.65f * exp(-over / 5f) * exp(-(py - GROUND).coerceAtLeast(0f) / 9f)
            val i = py * W + px; red[i] *= k; green[i] *= k; blu[i] *= k
        }
        val from = IntSize(max(0, (ox - 30).toInt()), 0)
        for (py in max(0, (oy - 40).toInt())..min(H - 1, (GROUND + 8).toInt())) for (px in from.width until min(W, (ox + 112 * SCALE).toInt())) {
            val x = (px + 0.5f - ox) / SCALE; val y = (py + 0.5f - oy) / SCALE
            val i = py * W + px
            fun paint(d: Float, nx: Float, ny: Float, skin: Float) {
                val on = (0.5f - d * SCALE).coerceIn(0f, 1f)
                if (on <= 0) return
                val q = min(1f, hypot(nx, ny))
                val turned = sqrt(1 - q * q)
                val out = q.pow(7)
                val warm = lamps * (max(0f, nx * 0.88f + ny * 0.10f) * out * 1.3f + max(0f, nx * 0.6f + turned * 0.2f) * 0.008f)
                val cold = moon * (max(0f, nx * 0.35f - ny * 0.93f) * (out * 0.75f + 0.008f))
                val sun = dawn * (max(0f, -nx * 0.85f - ny * 0.45f) * (out * 3.4f + 0.012f))
                val base = 0.0012f + 0.0022f * turned * skin
                red[i] = mix(red[i], base * (0.6f + haze[0] * 1.6f) + warm + cold * 0.55f + sun, on)
                green[i] = mix(green[i], base * (0.6f + haze[1] * 1.6f) + warm * 0.55f + cold * 0.78f + sun * 0.52f, on)
                blu[i] = mix(blu[i], base * (0.8f + haze[2] * 1.6f) + warm * 0.22f + cold * 1.2f + sun * 0.24f, on)
            }
            for (g in gear) { val (d, nx, ny) = near(g, x, y); if (d < 1 && (g.wa < 7 || y > g.a.y + 3)) paint(d, nx, ny, 0.3f) }
            // The parts of the body melt into each other: every one pulls at the surface, the nearest most.
            var sum = 0f; var pull = 0f; var nx = 0f; var ny = 0f; var closest = 99f
            for (b in bones) {
                val (d, ax, ay) = near(b, x, y)
                closest = min(closest, d)
                sum += exp(-d / 0.4f)
                val w = exp(-d / 1.3f); pull += w; nx += ax * w; ny += ay * w
            }
            if (closest < 4) paint(-0.4f * ln(sum) + 0.2f, nx / pull, ny / pull, 1f)
        }
    }

    /** Signed distance to a limb and which way its skin faces there, longer near the edge. */
    private fun near(b: PictoLimb, x: Float, y: Float): Triple<Float, Float, Float> {
        val dx = b.b.x - b.a.x; val dy = b.b.y - b.a.y
        val l = dx * dx + dy * dy
        val t = if (l < 0.0001f) 0f else (((x - b.a.x) * dx + (y - b.a.y) * dy) / l).coerceIn(0f, 1f)
        val r = mix(b.wa, b.wb, t) / 2
        val ex = x - b.a.x - dx * t; val ey = y - b.a.y - dy * t
        return Triple(hypot(ex, ey) - r, ex / r, ey / r)
    }

    private fun part(ax: Float, ay: Float, bx: Float, by: Float, wa: Float, wb: Float) = PictoLimb(PictoPoint(ax, ay), PictoPoint(bx, by), wa, wb)

    /** The drawing of the hold with a chest, muscles, hands and feet, so that it reads as a person. */
    private fun body(p: Pictogram): List<PictoLimb> = buildList {
        val neck = p.limbs[0]; val trunk = p.limbs[1]
        val s = trunk.a; val hip = trunk.b
        fun on(t: Float) = PictoPoint(mix(s.x, hip.x, t), mix(s.y, hip.y, t))
        add(PictoLimb(neck.a, neck.b, 6f, 5.4f))
        add(PictoLimb(on(0.02f), on(0.36f), 11.5f, 13.4f))
        add(PictoLimb(on(0.36f), on(0.78f), 13.4f, 9.2f))
        add(PictoLimb(on(0.78f), on(1.02f), 9.2f, 11f))
        val hx = p.head.x - s.x; val hy = p.head.y - s.y; val hl = hypot(hx, hy).coerceAtLeast(0.1f)
        add(part(p.head.x - hx / hl * 2.2f, p.head.y - hy / hl * 2.2f, p.head.x + hx / hl * 1.2f, p.head.y + hy / hl * 1.2f, 7.6f, 9.8f))
        for (b in p.limbs.drop(2)) {
            val dx = b.b.x - b.a.x; val dy = b.b.y - b.a.y; val l = hypot(dx, dy).coerceAtLeast(0.1f)
            fun at(t: Float) = PictoPoint(b.a.x + dx * t, b.a.y + dy * t)
            when (b.wa) {
                9f -> { add(PictoLimb(b.a, at(0.35f), 7.6f, 7.4f)); add(PictoLimb(at(0.35f), b.b, 7.4f, 5.0f)) }
                7f -> {
                    add(PictoLimb(b.a, at(0.3f), 5.0f, 5.6f)); add(PictoLimb(at(0.3f), at(0.95f), 5.6f, 3.2f))
                    add(PictoLimb(at(0.98f), PictoPoint(b.b.x + dx / l * 0.8f, b.b.y + dy / l * 0.8f), 4f, 3.8f))
                }
                12.5f -> { add(PictoLimb(b.a, at(0.35f), 11.4f, 10.6f)); add(PictoLimb(at(0.35f), b.b, 10.6f, 6.6f)) }
                8.6f -> {
                    add(PictoLimb(b.a, at(0.3f), 6.6f, 7.4f)); add(PictoLimb(at(0.3f), b.b, 7.4f, 3.7f))
                    // Flat on the ground when the shin stands up, toes down in a plank, pointed in the air.
                    if (b.b.y > 84 && dy / l > 0.8f && p.limbs[3].b.y < b.b.y - 8 && p.limbs[3].b.y > s.y) add(part(b.b.x - 1, b.b.y + 0.8f, b.b.x + 6.5f, b.b.y + 1.6f, 4f, 2.6f))
                    else if (b.b.y > 84 && dy / l < 0.5f && dy > 0) add(part(b.b.x, b.b.y, b.b.x + 0.8f, b.b.y + 3.2f, 3.9f, 2.6f))
                    else add(part(b.b.x, b.b.y, b.b.x + dx / l * 6, b.b.y + dy / l * 6, 3.7f, 2.2f))
                }
                else -> add(b)
            }
        }
    }

    /** What the hold needs. The rock is the floor; a bar gets posts, a wall gets some thickness. */
    private fun gear(p: Pictogram, floorY: Float): List<PictoLimb> = buildList {
        val middle = p.limbs[1].let { (it.a.x + it.b.x) / 2 }
        for (g in p.props) {
            val wide = abs(g.a.x - g.b.x); val tall = abs(g.a.y - g.b.y)
            val high = min(g.a.y, g.b.y)
            when {
                wide > 60 && high > 85 -> Unit
                tall > 60 -> { val away = if (g.a.x > middle) 1 else -1; add(part(g.a.x + away * 3.4f, high, g.b.x + away * 3.4f, floorY + 5, 8f, 8.6f)) }
                high < 50 -> {
                    if (wide < 1) add(part(g.a.x, g.a.y, g.a.x, floorY + 3, 2.6f, 3.2f)) else listOf(g.a, g.b).forEach { add(part(it.x, it.y, it.x, floorY + 3, 2.4f, 2.8f)) }
                    add(PictoLimb(g.a, g.b, min(g.width, 4.4f), min(g.width, 4.4f)))
                }
                else -> { add(PictoLimb(g.a, g.b, g.width, g.width)); if (wide > 4 && high < 88) listOf(g.a, g.b).forEach { add(part(it.x, it.y, it.x, floorY, 2f, 2.4f)) } }
            }
        }
    }
}

/** [YearArt] on a page. A lamp lit just now ([fresh]) sends one ring of light over the mountain. */
@Composable
fun YearPicture(days: Int, today: Boolean, hold: Pictogram?, description: String, modifier: Modifier = Modifier, fresh: Boolean = false) {
    val scene by produceState(YearArt.kept?.takeIf { it.hold == hold }, days, today, hold) { value = YearArt.scene(days, today, hold) }
    val still = LocalReducedMotion.current
    val ring = remember { Animatable(1f) }
    LaunchedEffect(scene, fresh) { if (fresh && !still && scene?.days == days) { ring.snapTo(0f); ring.animateTo(1f, tween(1400)) } }
    Canvas(modifier.semantics { contentDescription = description }) {
        val s = scene ?: return@Canvas drawRect(Color(0xFF0B1020))
        drawImage(s.image, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
        val t = ring.value
        if (t < 1) drawCircle(Color(0xFFFFC77A).copy(alpha = 0.55f * (1 - t)), size.width * 0.45f * t, Offset(s.lamp.x * size.width, s.lamp.y * size.height), style = Stroke(size.width * 0.012f * (1 - t) + 1))
    }
}
