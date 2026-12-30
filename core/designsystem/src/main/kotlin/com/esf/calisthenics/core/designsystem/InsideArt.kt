package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.esf.calisthenics.core.domain.body.InsideDepth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a microscope would show inside a body, tinted. There is no picture file: every scene is a solid shape written as a
 * distance, and a ray per pixel finds it, with its light, shadows and depth of field. Drawings, not photos of the athlete.
 * It takes a moment, so it is worked out away from the main thread and kept.
 */
object InsideArt {
    const val SIZE = 440
    /** A first look, there at once, while the sharp one is worked out. */
    const val QUICK = 110
    private val lock = Mutex()
    @Volatile private var kept = emptyMap<Triple<InsideDepth, Int, Int>, ImageBitmap>()
    private fun key(depth: InsideDepth, richness: Float, size: Int) = Triple(depth, (richness * 20).toInt(), size)

    /** The sharp picture if it is already there, or the first look, or nothing yet. */
    fun ready(depth: InsideDepth, richness: Float): ImageBitmap? = kept[key(depth, richness, SIZE)] ?: kept[key(depth, richness, QUICK)]

    /** The picture of [depth]. [richness] 0 to 1: how far training usually has changed what is seen. */
    suspend fun picture(depth: InsideDepth, richness: Float, size: Int = SIZE): ImageBitmap {
        val key = key(depth, richness, size)
        return lock.withLock {
            kept[key] ?: withContext(Dispatchers.Default) {
                val scene = sceneOf(depth, key.second / 20f)
                val light = FloatArray(size * size * 4)
                coroutineScope {
                    // Every fourth row each: the hard parts of a picture are shared.
                    (0 until 4).map { k -> async { for (y in k until size step 4) { ensureActive(); row(scene, size, y, light) } } }.awaitAll()
                }
                Bitmap.createBitmap(develop(scene, size, light), size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
            }.also { made -> kept = (if (kept.size >= InsideDepth.entries.size * 2) kept - kept.keys.first() else kept) + (key to made) }
        }
    }

    private fun sceneOf(d: InsideDepth, r: Float): Scene = when (d) {
        InsideDepth.TENDON -> Tendon(r)
        InsideDepth.FIBRES -> Fibres(r)
        InsideDepth.HEART -> Heart(r)
        InsideDepth.NERVE -> Nerve(r)
        InsideDepth.POWER -> Power(r)
    }

    private const val EYE = -4f
    private const val ZOOM = 0.3125f
    private const val FAR = 8.5f

    // The lamp stands up on the left, in front; a weaker one shines from behind on the right.
    private const val LX = -0.52f
    private const val LY = 0.66f
    private const val LZ = -0.543f
    private const val BX = 0.62f
    private const val BY = 0.34f
    private const val BZ = 0.707f

    /** One row of light, red green blue and depth for each pixel. */
    private fun row(s: Scene, size: Int, py: Int, out: FloatArray) {
        val c = FloatArray(5)
        for (px in 0 until size) {
            val u = ((px + 0.5f) / size * 2 - 1) * ZOOM
            val v = (1 - (py + 0.5f) / size * 2) * ZOOM
            val l = 1 / sqrt(u * u + v * v + 1)
            val dx = u * l; val dy = v * l
            var t = 2.1f
            // A ray that runs out of steps was gliding along an edge: that counts as touching it.
            var hit = true
            for (i in 0 until 90) {
                val d = s.solid(dx * t, dy * t, EYE + l * t)
                if (d < 0.0012f * t) break
                t += d * 0.82f
                if (t > FAR) { hit = false; break }
            }
            val o = (py * size + px) * 4
            // Behind everything: the dark of the microscope with a soft glow.
            val haze = 0.35f + 0.65f * exp(-((u + 0.09f) * (u + 0.09f) + (v - 0.1f) * (v - 0.1f)) * 12)
            if (!hit) {
                for (k in 0..2) out[o + k] = s.fog[k] * haze
                out[o + 3] = FAR
                continue
            }
            val x = dx * t; val y = dy * t; val z = EYE + l * t
            // The way the surface looks, with its fine relief.
            val e = 0.0045f
            val a1 = s.skin(x + e, y - e, z - e); val a2 = s.skin(x - e, y - e, z + e)
            val a3 = s.skin(x - e, y + e, z - e); val a4 = s.skin(x + e, y + e, z + e)
            var nx = a1 - a2 - a3 + a4; var ny = -a1 - a2 + a3 + a4; var nz = -a1 + a2 - a3 + a4
            val n = 1 / sqrt(nx * nx + ny * ny + nz * nz + 1e-12f)
            nx *= n; ny *= n; nz *= n
            // Corners are darker: how much room there is above the surface.
            var room = 0f; var w = 1f; var most = 0f
            for (i in 1..4) { val h = 0.055f * i * i * 0.7f; room += min(h, max(0f, s.solid(x + nx * h, y + ny * h, z + nz * h))) / h * w; most += w; w *= 0.8f }
            val ao = room / most
            var sun = 1f; var q = 0.03f
            for (i in 0 until 14) {
                val d = s.solid(x + nx * 0.012f + LX * q, y + ny * 0.012f + LY * q, z + nz * 0.012f + LZ * q)
                sun = min(sun, 7f * d / q)
                if (sun < 0.01f) break
                q += d.coerceIn(0.03f, 0.22f)
                if (q > 1.8f) break
            }
            sun = sun.coerceIn(0f, 1f)
            // Thin parts let the light of the back lamp through.
            val thin = (s.solid(x + BX * 0.16f, y + BY * 0.16f, z + BZ * 0.16f) / 0.16f + 0.55f).coerceIn(0f, 1f)
            val nl = nx * LX + ny * LY + nz * LZ
            val front = max(0f, (nl + 0.22f) / 1.22f) * (0.12f + 0.88f * sun)
            val back = max(0f, nx * BX + ny * BY + nz * BZ)
            val facing = -(nx * dx + ny * dy + nz * l)
            val edge = (1 - facing.coerceIn(0f, 1f)).let { it * it * it }
            val hx = LX - dx; val hy = LY - dy; val hz = LZ - l
            val shine = max(0f, (nx * hx + ny * hy + nz * hz) / sqrt(hx * hx + hy * hy + hz * hz)).let { it * it }.let { it * it }.let { it * it }.let { it * it }.let { it * it }
            c[3] = 0f; c[4] = 0.25f
            s.tint(x, y, z, c)
            for (k in 0..2) c[k] *= c[k]
            val fog = 1 - exp(-max(0f, z - s.clear) * s.thick)
            for (k in 0..2) {
                val warm = WARM[k]; val cold = COLD[k]
                var i = c[k] * (front * 1.75f * warm + ao * (0.20f + 0.14f * ny) * cold + back * ao * 0.45f * cold)
                i += c[k] * thin * 0.38f * warm * (0.35f + 0.65f * ao)
                i += edge * ao * (0.16f + 0.84f * c[k]) * 0.7f * (0.6f + 0.4f * ny) * cold
                i += shine * c[4] * sun * warm * 0.8f + c[k] * c[3]
                out[o + k] = i + (s.fog[k] * haze - i) * fog
            }
            out[o + 3] = t
        }
    }

    private val WARM = floatArrayOf(1.06f, 0.99f, 0.88f)
    private val COLD = floatArrayOf(0.80f, 0.95f, 1.22f)
    private val SPREAD = FloatArray(32) { i -> val r = sqrt((i / 2 + 0.6f) / 16f); val a = i / 2 * 2.39996f; if (i % 2 == 0) r * cos(a) else r * sin(a) }

    /** The lens: what is nearer or further than the subject is soft. Then the tones, a darker edge and a fine grain. */
    private fun develop(s: Scene, size: Int, light: FloatArray): IntArray {
        val out = IntArray(size * size)
        val soft = FloatArray(size * size) { (abs(light[it * 4 + 3] + EYE - s.focus) - s.sharp).coerceAtLeast(0f).let { d -> min(d * s.blur, 7f) } * size / 480f + 0.75f }
        val rgb = FloatArray(3)
        for (py in 0 until size) for (px in 0 until size) {
            val i = py * size + px
            val r = soft[i]
            var sum = 1f
            for (k in 0..2) rgb[k] = light[i * 4 + k]
            for (j in 0 until 16) {
                val x = (px + SPREAD[j * 2] * r * 1.5f + 0.5f).toInt().coerceIn(0, size - 1)
                val y = (py + SPREAD[j * 2 + 1] * r * 1.5f + 0.5f).toInt().coerceIn(0, size - 1)
                val p = y * size + x
                // A sharp thing in front must not smear over the soft one behind it.
                val w = if (light[p * 4 + 3] < light[i * 4 + 3] - 0.12f) (soft[p] / r).coerceIn(0f, 1f) else 1f
                for (k in 0..2) rgb[k] += light[p * 4 + k] * w
                sum += w
            }
            val u = px * 2f / size - 1; val v = py * 2f / size - 1
            val vignette = 1 - 0.30f * smooth(0.55f, 1.9f, u * u + v * v)
            val grain = (hash(px, py, 7) - 0.5f) * 0.030f
            var argb = 0xFF
            for (k in 0..2) {
                val x = rgb[k] / sum * vignette * 0.80f
                val film = x * (2.51f * x + 0.03f) / (x * (2.43f * x + 0.59f) + 0.14f)
                argb = (argb shl 8) or ((film.coerceIn(0f, 1f).pow(0.4545f) + grain) * 255 + 0.5f).toInt().coerceIn(0, 255)
            }
            out[i] = argb
        }
        return out
    }
}

private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun len(x: Float, y: Float) = sqrt(x * x + y * y)
private fun len(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
/** The smaller of two distances, with a soft joint of width [k]. */
private fun join(a: Float, b: Float, k: Float): Float { val h = max(k - abs(a - b), 0f) / k; return min(a, b) - h * h * k * 0.25f }
private fun hash(x: Int, y: Int, z: Int): Float {
    var h = x * 73856093 xor y * 19349663 xor z * 83492791
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
}
/** Soft bumps from 0 to 1. */
private fun noise(x: Float, y: Float, z: Float): Float {
    val fx = floor(x); val fy = floor(y); val fz = floor(z)
    val i = fx.toInt(); val j = fy.toInt(); val k = fz.toInt()
    var u = x - fx; var v = y - fy; var w = z - fz
    u *= u * (3 - 2 * u); v *= v * (3 - 2 * v); w *= w * (3 - 2 * w)
    fun face(k: Int) = mix(mix(hash(i, j, k), hash(i + 1, j, k), u), mix(hash(i, j + 1, k), hash(i + 1, j + 1, k), u), v)
    return mix(face(k), face(k + 1), w)
}

/** One thing to look at. The picture shows about 2.5 units; x to the right, y up, z away from the eye. */
private abstract class Scene(fogR: Float, fogG: Float, fogB: Float) {
    val fog = floatArrayOf(fogR, fogG, fogB)
    /** Where the lens is sharp, how deep, and how fast the rest gets soft. */
    open val focus = 0f
    open val sharp = 0.35f
    open val blur = 4f
    /** Fog begins here. */
    open val clear = 0f
    open val thick = 0.8f

    /** The distance to the nearest surface, or a little less. */
    abstract fun solid(x: Float, y: Float, z: Float): Float
    /** The same with relief too fine to search for. */
    open fun skin(x: Float, y: Float, z: Float): Float = solid(x, y, z)
    /** Red, green, blue, own light and shine. */
    abstract fun tint(x: Float, y: Float, z: Float, c: FloatArray)
    protected fun FloatArray.set(r: Float, g: Float, b: Float, k: Float = 1f) { this[0] = r * k; this[1] = g * k; this[2] = b * k }
    protected fun FloatArray.toward(r: Float, g: Float, b: Float, t: Float) { this[0] = mix(this[0], r, t); this[1] = mix(this[1], g, t); this[2] = mix(this[2], b, t) }
}

/** Collagen bundles wound like rope. Training: thicker, closer, more of them. */
private class Tendon(val r: Float) : Scene(0.030f, 0.022f, 0.030f) {
    // Height, depth, radius, start of the twist.
    private val ropes = listOf(
        floatArrayOf(0.02f, -0.12f, mix(0.29f, 0.45f, r), 0.4f), floatArrayOf(0.86f, 0.22f, mix(0.25f, 0.43f, r), 1.7f), floatArrayOf(-0.86f, 0.12f, mix(0.26f, 0.44f, r), 2.9f),
        floatArrayOf(0.46f, 0.95f, mix(0.22f, 0.44f, r), 0.9f), floatArrayOf(-0.44f, 0.90f, mix(0.22f, 0.44f, r), 2.2f), floatArrayOf(1.60f, 0.6f, mix(0.24f, 0.42f, r), 0.1f), floatArrayOf(-1.62f, 0.6f, mix(0.24f, 0.42f, r), 0.1f),
    )
    private val ring = FloatArray(12) { val a = it / 2 * 1.0472f; if (it % 2 == 0) cos(a) else sin(a) }
    private val twist = mix(1.5f, 2.1f, r)
    override val focus = -0.4f
    override val clear = 0.1f
    override val thick = 0.95f

    private inline fun <T> along(x: Float, y: Float, f: (Float, Float) -> T) = f(x * 0.921f + y * 0.389f, -x * 0.389f + y * 0.921f)
    private fun rope(p: FloatArray, u: Float, v: Float, z: Float, fine: Boolean): Float {
        val y = v - p[0] - 0.05f * sin(u * 1.1f + p[3] * 3); val w = z - p[1]; val big = p[2]
        val far = len(y, w) - big
        if (far > 0.16f) return far - 0.02f
        val a = u * twist + p[3]
        val ca = cos(a); val sa = sin(a)
        val yy = y * ca + w * sa; val ww = -y * sa + w * ca
        var best = 9f; var by = 0f; var bw = 0f
        for (i in 0 until 6) {
            val dy = yy - ring[i * 2] * big * 0.60f; val dw = ww - ring[i * 2 + 1] * big * 0.60f
            val d = dy * dy + dw * dw
            if (d < best) { best = d; by = dy; bw = dw }
        }
        var d = sqrt(best) - big * 0.385f
        if (fine) {
            // Every strand is wound from thinner threads, the other way round.
            val t = atan2(bw, by)
            d -= 0.010f * abs(sin(t * 4.5f - u * 5f)) + 0.022f * noise(t * 5 - u * 5.5f, u * 1.4f, p[3] * 9) + 0.0075f * sin(u * 34 + 3 * noise(u * 2, by * 9, bw * 9))
        }
        return d * 0.86f
    }
    /** Single threads that cross the gaps. */
    private fun threads(u: Float, v: Float, z: Float): Float {
        var d = 9f
        for (i in 0 until 4) {
            val y = v - (-0.62f + i * 0.46f) - 0.17f * sin(u * (1.5f + i * 0.37f) + i * 2.1f)
            val w = z - (0.10f + 0.16f * sin(u * 1.9f + i * 1.3f))
            d = min(d, len(y, w) - 0.013f - 0.006f * r)
        }
        return d * 0.8f
    }
    private fun all(x: Float, y: Float, z: Float, fine: Boolean) = along(x, y) { u, v ->
        var d = threads(u, v, z)
        for (p in ropes) d = min(d, rope(p, u, v, z, fine))
        d
    }
    override fun solid(x: Float, y: Float, z: Float) = all(x, y, z, false)
    override fun skin(x: Float, y: Float, z: Float) = all(x, y, z, true)
    override fun tint(x: Float, y: Float, z: Float, c: FloatArray) = along(x, y) { u, v ->
        val streak = noise(u * 1.2f, v * 26, z * 26)
        val wave = 0.5f + 0.5f * sin(u * 34 + 3 * noise(u * 2, v * 9, z * 9))
        c.set(0.95f, 0.78f, 0.69f, 0.68f + 0.30f * streak + 0.16f * wave)
        c.toward(0.72f, 0.38f, 0.44f, 0.75f * (1 - streak) * (1 - 0.45f * r))
        c.toward(1f, 0.80f, 0.60f, 0.35f * r)
        if (threads(u, v, z) < 0.006f) c.set(0.95f, 0.86f, 0.74f)
        c[4] = 0.55f + 0.35f * r
    }
}

/** Striped muscle cells side by side, one cut across, with fine blood vessels on them. Training: thicker, more vessels, more of them at work. */
private class Fibres(val r: Float) : Scene(0.030f, 0.014f, 0.040f) {
    private val wide = mix(0.27f, 0.405f, r)
    // Height, depth, radius, 1 when it lights up.
    private val cells = listOf(
        floatArrayOf(-0.02f, -0.15f, wide * 1.02f, 1f), floatArrayOf(0.80f, 0.05f, wide * 0.98f, if (r > 0.3f) 1f else 0f), floatArrayOf(-0.82f, 0.02f, wide, if (r > 0.8f) 1f else 0f),
        floatArrayOf(0.40f, 0.62f, wide * 1.04f, if (r > 0.8f) 1f else 0f), floatArrayOf(-0.42f, 0.66f, wide * 0.96f, if (r > 0.3f) 1f else 0f), floatArrayOf(1.22f, 0.66f, wide, 0f), floatArrayOf(-1.24f, 0.62f, wide, 0f),
        floatArrayOf(1.62f, 0.05f, wide, 0f), floatArrayOf(-1.64f, 0.05f, wide, 0f), floatArrayOf(0f, 1.3f, 0.42f, 0f), floatArrayOf(0.82f, 1.3f, 0.42f, 0f), floatArrayOf(-0.82f, 1.3f, 0.42f, 0f),
    )
    private val vessels = (2 + r * 4.4f).toInt()
    private val thin = mix(0.026f, 0.036f, r)
    override val focus = -0.45f
    override val sharp = 0.28f
    override val clear = 0.0f
    override val thick = 1.0f

    private inline fun <T> along(x: Float, y: Float, f: (Float, Float) -> T) = f(x * 0.940f - y * 0.342f, x * 0.342f + y * 0.940f)
    private fun bend(u: Float) = 0.045f * sin(u * 1.3f + 0.6f)
    /** The one in the middle is cut across, so its inside can be seen. */
    private fun edge(u: Float, z: Float) = u * 0.60f - z * 0.80f - 0.30f
    private fun one(i: Int, u: Float, y: Float, z: Float): Float {
        val p = cells[i]
        val d = len(y - p[0], z - p[1]) - p[2]
        return if (i == 0) max(d, edge(u, z)) else d
    }
    private fun cell(u: Float, v: Float, z: Float): Float {
        var best = 9f
        val y = v - bend(u)
        for (i in cells.indices) best = min(best, one(i, u, y, z))
        return best
    }
    /** As if nothing was cut: the vessels go on over the gap. */
    private fun whole(u: Float, v: Float, z: Float): Float {
        var best = 9f
        val y = v - bend(u)
        for (p in cells) best = min(best, len(y - p[0], z - p[1]) - p[2])
        return best
    }
    private fun path(i: Int, u: Float) = when (i) {
        0 -> 0.44f + 0.16f * sin(u * 2.1f + 0.4f)
        1 -> -0.42f + 0.20f * sin(u * 1.6f + 2.2f)
        2 -> 0.80f + 0.18f * sin(u * 2.6f + 4f)
        3 -> -0.86f + 0.17f * sin(u * 2.3f + 1f)
        4 -> 0.04f + 0.42f * sin(u * 1.25f + 3.6f)
        else -> -1.25f + 0.2f * sin(u * 2f)
    }
    /** They lie on the cells: [on] is the distance to the nearest one. */
    private fun vessel(u: Float, v: Float, on: Float): Float {
        var d = 9f
        for (i in 0 until vessels) d = min(d, len(on - thin * 0.7f, (v - path(i, u)) * 0.86f) - thin * (1 + 0.12f * sin(u * 9 + i)))
        return d
    }
    override fun solid(x: Float, y: Float, z: Float) = along(x, y) { u, v ->
        val on = cell(u, v, z)
        val near = whole(u, v, z)
        if (near > 0.3f) near - 0.1f else join(on, vessel(u, v, near), 0.02f) * 0.8f
    }
    private fun cut(u: Float, z: Float) = edge(u, z) > -0.012f
    override fun skin(x: Float, y: Float, z: Float) = along(x, y) { u, v ->
        val on = cell(u, v, z)
        val tube = vessel(u, v, whole(u, v, z))
        if (tube < on) return@along tube
        val p = cells[0]
        val yy = v - bend(u)
        if (cut(u, z) && len(yy - p[0], z - p[1]) < p[2] - 0.004f) on - 0.016f * rods(yy, z)
        else on - 0.0050f * sin(u * 72 + 1.6f * noise(u * 2, v * 5, z * 5)) - 0.012f * noise(u * 1.4f, v * 17, z * 17)
    }
    /** The cut end: hundreds of round rods packed together, 1 in the middle of one. */
    private fun rods(y: Float, z: Float): Float {
        val a = y * 17; val b = z * 19.6f
        val row = floor(b)
        val s = a + 0.5f * (row.toInt() and 1)
        val dx = s - floor(s) - 0.5f; val dy = b - row - 0.5f
        val h = hash(floor(s).toInt(), row.toInt(), 3)
        return (1 - (dx * dx + dy * dy) * (4.2f + 1.5f * h)).coerceIn(0f, 1f)
    }
    override fun tint(x: Float, y: Float, z: Float, c: FloatArray) = along(x, y) { u, v ->
        val on = cell(u, v, z)
        val yy = v - bend(u)
        val at = cells.indices.minByOrNull { one(it, u, yy, z) } ?: 0
        val p = cells[at]
        if (vessel(u, v, whole(u, v, z)) < on) { c.set(0.80f, 0.24f, 0.27f, 0.85f + 0.3f * noise(u * 13, v * 13, 2f)); c[4] = 0.55f; return@along }
        val band = 0.5f + 0.5f * sin(u * 72 + 1.6f * noise(u * 2, v * 5, z * 5))
        val streak = noise(u * 1.4f, v * 24, z * 24)
        val lit = p[3] * (0.35f + 0.65f * r)
        if (at == 0 && cut(u, z) && len(yy - p[0], z - p[1]) < p[2] - 0.004f) {
            val rod = rods(yy, z)
            c.set(0.34f, 0.10f, 0.20f); c.toward(1.0f, 0.62f, 0.44f, rod * 0.95f)
            c[3] = 0.10f + 0.25f * r * rod
        } else {
            c.set(0.60f, 0.24f, 0.34f, 0.62f + 0.42f * band + 0.25f * (streak - 0.5f))
            c.toward(0.98f, 0.50f, 0.36f, lit * (0.40f + 0.35f * band))
            c[3] = lit * 0.10f * band
        }
        c[4] = 0.28f
    }
}

/** Heart muscle, whose cells join and part again, and a small vessel lying open with red cells in it. Training: wider, more cells. */
private class Heart(val r: Float) : Scene(0.035f, 0.012f, 0.026f) {
    private val wide = mix(0.36f, 0.56f, r)
    private val count = (9 + 15 * r).toInt()
    // Place and turn of every red cell: along the vessel, across, depth, then its axis.
    private val cells = Array(count) { i ->
        fun h(k: Int) = hash(i * 7 + 3, k, 5) * 2 - 1
        val u = -1.45f + 2.9f * (i + 0.5f) / count + 0.05f * h(1)
        val a = i * 2.4f
        val far = wide * 0.62f * (0.35f + 0.65f * abs(h(2)))
        val nx = h(4) * 0.8f; val ny = h(5) * 0.8f; val nz = -0.45f - 0.55f * abs(h(6))
        val n = len(nx, ny, nz)
        floatArrayOf(u, far * cos(a), far * sin(a) * 0.9f - 0.08f, nx / n, ny / n, nz / n)
    }
    override val focus = -0.15f
    override val sharp = 0.35f
    override val clear = 0.35f
    override val thick = 0.7f

    private inline fun <T> along(x: Float, y: Float, f: (Float, Float) -> T) = f(x * 0.866f + y * 0.5f, -x * 0.5f + y * 0.866f)
    private fun red(u: Float, v: Float, z: Float): Float {
        var best = 99f; var b = cells[0]
        for (p in cells) { val d = (u - p[0]) * (u - p[0]) + (v - p[1]) * (v - p[1]) + (z - p[2]) * (z - p[2]); if (d < best) { best = d; b = p } }
        val far = sqrt(best) - RED * 1.08f
        if (far > 0.06f) return far
        // A round cushion, thinner in the middle on both sides.
        val h = (u - b[0]) * b[3] + (v - b[1]) * b[4] + (z - b[2]) * b[5]
        val q = sqrt(max(0f, best - h * h)) / RED
        val rim = len(q * RED - RED * 0.66f, h) - RED * 0.33f
        val dish = abs(h) - RED * (0.11f + 0.20f * q * q)
        return join(rim, max(dish, (q - 0.7f) * RED), 0.03f) * 0.8f
    }
    private fun wall(u: Float, v: Float, z: Float): Float {
        val w = wide * (1 + 0.05f * sin(u * 2.3f + 1))
        val rr = len(v, z)
        val shell = abs(rr - w - 0.035f) - 0.035f
        // Open towards the eye, with an uneven edge.
        val open = -(z + w * (0.20f + 0.10f * sin(u * 3.1f) + 0.04f * sin(u * 11)))
        return if (open > -0.03f) len(max(shell, 0f), max(open + 0.03f, 0f)) + min(max(shell, open), 0f) * 0.9f else shell
    }
    private fun flesh(x: Float, y: Float, z: Float): Float {
        var d = 9f
        val row = floor(y / 0.44f + 0.5f).toInt()
        for (i in row - 1..row + 1) {
            val at = i * 0.44f + 0.12f * sin(x * 2.1f + i * 3.14159f + 0.4f)
            val w = 0.215f + 0.03f * sin(x * 2.7f + i * 1.9f) + 0.02f * r
            d = join(d, len(y - at, z - 0.98f - 0.10f * sin(i * 2.4f)) - w, 0.12f)
        }
        return min(d, 1.12f - z).let { if (it == 1.12f - z) max(it, 0.004f) else it } * 0.85f
    }
    override fun solid(x: Float, y: Float, z: Float) = along(x, y) { u, v -> min(flesh(x, y, z), min(wall(u, v, z), red(u, v, z))) }
    override fun skin(x: Float, y: Float, z: Float) = along(x, y) { u, v ->
        val a = flesh(x, y, z); val b = wall(u, v, z); val c = red(u, v, z)
        when {
            c < a && c < b -> c - 0.002f * noise(u * 30, v * 30, z * 30)
            b < a -> b - 0.020f * noise(u * 2.2f, atan2(v, z) * 6f, 1f) - 0.004f * noise(u * 24, v * 24, z * 24)
            else -> a - 0.0065f * sin(x * 58 + 2 * noise(x * 2, y * 4, 0f)) - 0.016f * noise(x * 1.6f, y * 15, z * 15)
        }
    }
    override fun tint(x: Float, y: Float, z: Float, c: FloatArray) = along(x, y) { u, v ->
        val a = flesh(x, y, z); val b = wall(u, v, z); val d = red(u, v, z)
        if (d < a && d < b) { c.set(0.92f, 0.13f, 0.12f, 0.86f + 0.2f * noise(u * 8, v * 8, z * 8)); c[4] = 0.45f; c[3] = 0.05f }
        else if (b < a) {
            val inside = len(v, z) < wide + 0.035f
            if (inside) c.set(0.92f, 0.56f, 0.46f, 0.7f + 0.35f * noise(u * 2.2f, atan2(v, z) * 6f, 1f)) else c.set(0.70f, 0.42f, 0.50f, 0.85f)
            c[4] = 0.35f
        } else {
            val band = 0.5f + 0.5f * sin(x * 58 + 2 * noise(x * 2, y * 4, 0f))
            // Where two cells meet end to end, a brighter step.
            val s = x * 0.9f + 0.5f * floor(y / 0.44f + 0.5f) * 1.37f
            val disc = (s - floor(s)).let { smooth(0.86f, 0.93f, it) * smooth(1f, 0.95f, it) }
            c.set(0.60f, 0.24f, 0.36f, 0.60f + 0.45f * band)
            c.toward(0.92f, 0.44f, 0.36f, 0.30f + 0.35f * r)
            c.toward(1f, 0.80f, 0.66f, disc * 0.5f)
            c[3] = 0.05f * r
        }
    }
    private companion object { const val RED = 0.15f }
}

/** A nerve that comes down on a muscle fibre and ends in small buttons. Training: more branches, and they shine. */
private class Nerve(val r: Float) : Scene(0.014f, 0.024f, 0.050f) {
    private val limbs = ArrayList<FloatArray>()
    private val buttons = ArrayList<FloatArray>()

    init {
        fun limb(a: FloatArray, b: FloatArray, ra: Float, rb: Float) { limbs += floatArrayOf(a[0], a[1], a[2], b[0], b[1], b[2], ra, rb) }
        val top = floatArrayOf(1.05f, 1.75f, 0.30f); val mid = floatArrayOf(0.60f, 1.10f, -0.12f); val fork = floatArrayOf(0.20f, 0.66f, -0.34f)
        limb(top, mid, 0.125f, 0.115f); limb(mid, fork, 0.115f, 0.060f)
        val ends = (5 + 2.5f * r).toInt()
        for (i in 0 until ends) {
            fun h(k: Int) = hash(i * 5 + 2, k, 11) * 2 - 1
            // Fanned out over the front of the fibre, long ones and short ones in turn. They leave the trunk one after the other.
            val side = (i + 0.5f) / ends * 2 - 1
            val reach = if (i % 2 == 0) 1.32f else 0.98f
            var from = FloatArray(3) { mix(fork[it], mid[it], 0.5f * (i % 3) / 2f) }
            var thick = mix(0.043f, 0.058f, r)
            for (k in 1..4) {
                val t = k / 4f
                val x = 0.12f + side * 1.05f * t.pow(0.8f) + 0.19f * h(k)
                val to = on(x, mix(0.34f, reach, t) + 0.05f * h(k + 9), 0.17f * (1 - t) * (1 - t) + 0.022f)
                limb(from, to, thick, thick * 0.82f)
                thick *= 0.82f; from = to
                if (k >= 2) buttons += floatArrayOf(to[0], to[1], to[2], mix(0.046f, 0.066f, (h(k + 20) + 1) / 2) * mix(0.9f, 1.1f, r))
                if (k >= 2 && (r > 0.3f || k > 2)) {
                    val turn = if ((i + k) % 2 == 0) 1f else -1f
                    val twig = on(x + turn * (0.15f + 0.05f * h(k + 30)), mix(0.34f, reach, t) + 0.11f + 0.05f * h(k + 40), 0.022f)
                    limb(to, twig, 0.028f, 0.020f)
                    buttons += floatArrayOf(twig[0], twig[1], twig[2], mix(0.048f, 0.070f, (h(k + 50) + 1) / 2) * mix(0.9f, 1.15f, r))
                }
            }
        }
    }
    /** A point [up] above the fibre, [turn] around it from the top towards the eye. */
    private fun on(x: Float, turn: Float, up: Float) = floatArrayOf(x, CY + (BIG + up) * cos(turn), CZ - (BIG + up) * sin(turn))
    override val focus = -0.45f
    override val sharp = 0.38f
    override val clear = 0.3f
    override val thick = 0.8f

    /** A box around the whole nerve: far from it, one distance is enough. */
    private val low = FloatArray(3) { k -> limbs.minOf { min(it[k], it[k + 3]) } - 0.2f }
    private val high = FloatArray(3) { k -> limbs.maxOf { max(it[k], it[k + 3]) } + 0.2f }
    private val short = FloatArray(limbs.size) { val s = limbs[it]; 1 / ((s[3] - s[0]).pow(2) + (s[4] - s[1]).pow(2) + (s[5] - s[2]).pow(2)) }

    private fun limbsAt(x: Float, y: Float, z: Float): Float {
        val far = len(x - x.coerceIn(low[0], high[0]), y - y.coerceIn(low[1], high[1]), z - z.coerceIn(low[2], high[2]))
        if (far > 0.05f) return far + 0.05f
        var d = 9f
        for (i in limbs.indices) {
            val s = limbs[i]
            val bx = s[3] - s[0]; val by = s[4] - s[1]; val bz = s[5] - s[2]
            val h = (((x - s[0]) * bx + (y - s[1]) * by + (z - s[2]) * bz) * short[i]).coerceIn(0f, 1f)
            // The trunk has sleeves with a waist between them.
            val sleeve = if (i < 2) 0.022f * (1 - (abs(h - 0.5f) * 2).let { it * it * it * it }) else 0f
            d = join(d, len(x - s[0] - bx * h, y - s[1] - by * h, z - s[2] - bz * h) - mix(s[6], s[7], h) - sleeve, 0.055f)
        }
        return d
    }
    private fun buttonsAt(x: Float, y: Float, z: Float): Float {
        var best = 9f
        for (b in buttons) {
            val dx = x - b[0]; val dy = y - b[1]; val dz = z - b[2]
            // The nearest by its own size, with one root at the end.
            best = min(best, (dx * dx + dy * dy + dz * dz) / (b[3] * 2) - b[3] * 0.5f)
            if (best < 0.10f) best = min(best, sqrt(dx * dx + dy * dy + dz * dz) - b[3])
        }
        return best
    }
    private fun fibre(x: Float, y: Float, z: Float): Float {
        val near = len(y - CY - 0.02f * sin(x * 2), z - CZ) - BIG
        val behind = len(y - 1.25f - 0.12f * x, z - 2.3f) - 0.85f
        return min(near, behind)
    }
    private fun dent(b: Float) = if (b < 0.2f) 0.026f * smooth(0.2f, 0f, b) else 0f
    override fun solid(x: Float, y: Float, z: Float) = solidAt(x * COS + y * SIN, y * COS - x * SIN, z)
    private fun solidAt(x: Float, y: Float, z: Float): Float {
        val f = fibre(x, y, z)
        val l = limbsAt(x, y, z)
        if (l > 0.35f) return min(f, l - 0.1f) * 0.95f
        val b = buttonsAt(x, y, z)
        // The fibre sinks a little under every button.
        return min(f + dent(b), join(l, b, 0.04f)) * 0.9f
    }
    private fun ripple(x: Float, y: Float, z: Float) = 0.5f + 0.5f * sin(x * 52 + 2.4f * noise(x * 2, y * 4, z * 4))
    override fun skin(x: Float, y: Float, z: Float) = skinAt(x * COS + y * SIN, y * COS - x * SIN, z)
    private fun skinAt(x: Float, y: Float, z: Float): Float {
        val l = limbsAt(x, y, z); val b = buttonsAt(x, y, z)
        val f = fibre(x, y, z) + dent(b); val nerve = join(l, b, 0.04f)
        return if (f < nerve) f - 0.010f * ripple(x, y, z) - 0.030f * noise(x * 1.8f, y * 13, z * 13) - 0.010f * noise(x * 14, y * 14, z * 14)
        else nerve - 0.012f * noise(x * 14, y * 14, z * 14) - 0.005f * noise(x * 42, y * 42, z * 42)
    }
    override fun tint(x: Float, y: Float, z: Float, c: FloatArray) = tintAt(x * COS + y * SIN, y * COS - x * SIN, z, c)
    private fun tintAt(x: Float, y: Float, z: Float, c: FloatArray) {
        val l = limbsAt(x, y, z); val b = buttonsAt(x, y, z)
        if (fibre(x, y, z) + dent(b) < min(l, b)) {
            c.set(0.26f, 0.36f, 0.74f, 0.55f + 0.45f * ripple(x, y, z))
            c.toward(0.56f, 0.32f, 0.72f, noise(x * 1.5f, y * 7, z * 7) * 0.8f)
            // The light of the buttons falls on the fibre around them.
            val near = exp(-max(0f, b) * 13)
            c.toward(1f, 0.62f, 0.36f, near * (0.15f + 0.45f * r)); c[3] = near * (0.05f + 0.80f * r)
            c[4] = 0.35f
        } else {
            val end = smooth(0.05f, -0.01f, b)
            c.set(0.70f, 0.74f, 0.84f, 0.80f + 0.3f * noise(x * 9, y * 9, z * 9))
            c.toward(1f, 0.76f, 0.46f, end); c[3] = end * (0.03f + 0.72f * r)
            c[4] = 0.4f
        }
    }
    private companion object { const val BIG = 1.25f; const val CY = -1.02f; const val CZ = 0.62f
        /** The whole scene leans a little. */
        const val COS = 0.966f; const val SIN = 0.259f }
}

/** Mitochondria, some cut open: a double skin and the folds where energy is made. Training: more of them, more folds. */
private class Power(val r: Float) : Scene(0.010f, 0.030f, 0.038f) {
    /** Middle, half length, radius, direction, folds per unit; [open] shows the inside. */
    private class One(val x: Float, val y: Float, val z: Float, val half: Float, val wide: Float, turn: Float, val open: Boolean) { val c = cos(turn); val s = sin(turn) }
    private val all = buildList {
        add(One(-0.08f, -0.06f, -0.05f, 0.62f, mix(0.37f, 0.45f, r), 0.42f, true))
        add(One(0.62f, -0.86f, 0.42f, 0.50f, 0.32f, 0.10f, false))
        if (r > 0.3f) { add(One(-0.72f, 0.92f, 0.50f, 0.52f, 0.34f, 0.62f, true)); add(One(0.98f, 0.72f, 0.85f, 0.45f, 0.33f, 1.1f, false)) }
        if (r > 0.8f) { add(One(-1.05f, -0.80f, 0.55f, 0.42f, 0.33f, -0.35f, true)); add(One(0.36f, 1.12f, 1.10f, 0.5f, 0.32f, 0.2f, false)); add(One(1.22f, -0.12f, 0.75f, 0.32f, 0.29f, 1.35f, false)) }
        else if (r < 0.3f) add(One(-0.78f, 1.02f, 0.95f, 0.36f, 0.26f, 0.7f, false))
    }
    private val folds = mix(4.6f, 7.6f, r)
    override val focus = -0.12f
    override val sharp = 0.30f
    override val clear = 0.25f
    override val thick = 0.95f

    private fun hull(m: One, u: Float, v: Float, w: Float) = len(u - u.coerceIn(-m.half, m.half), v, w) - m.wide * (1 + 0.05f * sin(u * 5 + m.x * 9))
    /** The curtains inside, hanging from one side and then from the other. */
    private fun fold(m: One, u: Float, v: Float, w: Float): Float {
        val p = u * folds + 0.42f * sin(v * 7 + u * 2) + 0.25f * sin(w * 9 + u * 5)
        val i = floor(p)
        val side = if ((i.toInt() and 1) == 0) 1f else -1f
        val sheet = (abs(p - i - 0.5f) - 0.17f) / folds
        return max(sheet, side * v - m.wide * (0.42f + 0.22f * hash(i.toInt(), 5, 1)))
    }
    /** 0 the outer skin, 1 the folds, 2 what is between them. */
    private fun part(m: One, x: Float, y: Float, z: Float, kind: IntArray?): Float {
        val dx = x - m.x; val dy = y - m.y
        val u = dx * m.c + dy * m.s; val v = -dx * m.s + dy * m.c; val w = z - m.z
        val h = hull(m, u, v, w)
        if (!m.open || h > 0.12f) { kind?.set(0, 0); return h }
        val cut = -(w + m.wide * 0.18f + 0.03f * sin(u * 4 + 1))
        val skin = max(max(h, -(h + 0.045f)), cut)
        val inner = h + 0.075f
        val sheet = max(max(fold(m, u, v, w), inner), cut + 0.012f)
        val bed = max(inner, -(w - m.wide * 0.34f))
        val wall = max(max(inner, -(inner + 0.028f)), cut + 0.006f)
        val best = min(min(skin, sheet), min(bed, wall))
        kind?.set(0, if (best == skin) 0 else if (best == bed) 2 else 1)
        return best * 0.72f
    }
    /** Behind them: the rods that do the pulling. */
    private fun rods(x: Float, y: Float, z: Float): Float {
        val v = -x * 0.30f + y * 0.954f
        val s = v / 0.62f + 0.5f
        return len((s - floor(s) - 0.5f) * 0.62f, z - 1.85f) - 0.285f
    }
    override fun solid(x: Float, y: Float, z: Float): Float {
        var d = rods(x, y, z)
        for (m in all) d = min(d, part(m, x, y, z, null))
        return d
    }
    override fun skin(x: Float, y: Float, z: Float) = solid(x, y, z) - 0.010f * noise(x * 15, y * 15, z * 15) - 0.004f * noise(x * 42, y * 42, z * 42)
    override fun tint(x: Float, y: Float, z: Float, c: FloatArray) {
        val kind = IntArray(1); val k = IntArray(1)
        var d = 9f; var one: One? = null
        for (m in all) { val e = part(m, x, y, z, k); if (e < d) { d = e; one = m; kind[0] = k[0] } }
        val n = noise(x * 9, y * 9, z * 9)
        if (rods(x, y, z) < d || one == null) { val b = 0.5f + 0.5f * sin((x * 0.954f + y * 0.30f) * 13); c.set(0.16f, 0.36f, 0.46f, 0.5f + 0.6f * b); return }
        when (kind[0]) {
            0 -> { c.set(0.10f, 0.56f, 0.56f, 0.75f + 0.4f * n); c[4] = 0.45f }
            1 -> { c.set(1.0f, 0.60f, 0.22f, 0.80f + 0.3f * n); c[3] = 0.06f + 0.24f * r; c[4] = 0.35f }
            else -> { c.set(0.66f, 0.20f, 0.22f, 0.6f + 0.5f * noise(x * 26, y * 26, z * 26)); c[3] = 0.10f * r }
        }
    }
}
