package com.esf.calisthenics.core.designsystem

import com.esf.calisthenics.core.domain.growth.YearSeason
import kotlin.math.PI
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
import kotlin.math.tan

/** An amount of light in red, green and blue. 1 is white on the screen, more is brighter than white. */
internal class Lit(val r: Float, val g: Float, val b: Float) {
    operator fun times(k: Float) = Lit(r * k, g * k, b * k)
    operator fun times(o: Lit) = Lit(r * o.r, g * o.g, b * o.b)
    operator fun plus(o: Lit) = Lit(r + o.r, g + o.g, b + o.b)
    fun to(o: Lit, t: Float) = Lit(r + (o.r - r) * t, g + (o.g - g) * t, b + (o.b - b) * t)

    companion object {
        fun of(rgb: Int) = Lit(linear(rgb shr 16 and 255), linear(rgb shr 8 and 255), linear(rgb and 255))
        private fun linear(v: Int) = (v / 255f).pow(2.2f)
    }
}

/**
 * Paints the yard: a corner of a city park with bars, seen by someone who stands in it. Lengths are metres, x to the right,
 * y up, z away from the eye, so sizes, shadows and mist agree with each other. The seeds never change: every season shows
 * the same trees, branch by branch. Used once and thrown away.
 */
internal class YardPainter(private val w: Int, private val h: Int, private val season: YearSeason, private val minutes: Int) {
    private val red = FloatArray(w * h)
    private val green = FloatArray(w * h)
    private val blue = FloatArray(w * h)
    /** How much of the main light reaches the ground at each pixel. */
    private val open = FloatArray(w * h) { 1f }
    /** How much each pixel of a wet ground mirrors. */
    private val mirror = FloatArray(w * h)

    private val focal = min(w.toFloat(), h * 1.2f)
    private val cx = w * 0.5f
    private val hz = h * 0.6f
    /** A wide screen shows more to both sides: what frames the picture moves outwards. */
    private val wide = (w / focal).coerceIn(1f, 2f)

    private val snow = season == YearSeason.WINTER
    private val height = season.sunHeight(minutes)
    private val sunUp = height > 1.5f
    private val lampOn = 1 - step(-3f, 3f, height)
    private val wet = when (season) { YearSeason.AUTUMN -> 1f; YearSeason.SPRING -> 0.45f; else -> 0f }

    // Where the light comes from. The sun goes from left to right behind the park, nearer to the middle than in nature, so that it can be seen.
    private val az = if (height > -1.5f) (-24 + 46 * season.dayShare(minutes).coerceIn(0f, 1f)) * RAD else -9 * RAD
    private val el = if (height > -1.5f) max(height, 1f) * RAD else 40 * RAD
    private val lx = sin(az) * cos(el)
    private val ly = sin(el)
    private val lz = cos(az) * cos(el)
    private val discX = cx + focal * tan(az)
    private val discY = max(hz - focal * tan(el) / cos(az), if (height > -1.5f) -1e6f else h * 0.13f)

    private val sky: Sky = skyAt(height)
    private val lampX = 2.75f * wide
    private val lampY = 4.3f
    private val lampZ = 8.3f
    private val lamp = Lit.of(0xFFBC70) * (4.2f * lampOn)

    private class Sky(val top: Lit, val low: Lit, val sun: Lit, val air: Lit)

    fun paint(): IntArray {
        paintSky()
        paintCity()
        shadows()
        paintGround()
        paintFar()
        if (wet > 0) paintMirrored()
        paintNear()
        return finish()
    }

    // ---- Light

    private fun skyAt(e: Float): Sky {
        fun sky(top: Int, low: Int, sun: Int, k: Float, air: Int, a: Float) = Sky(Lit.of(top), Lit.of(low), Lit.of(sun) * k, Lit.of(air) * a)
        val morning = season.dayShare(minutes) < 0.5f
        val keys = listOf(
            -20f to sky(0x0B1330, 0x25304F, 0x8FA8DC, 0.16f, 0x3A4A7A, 0.55f),
            -9f to sky(0x142A60, 0x56648F, 0x8FA8DC, 0.12f, 0x4A60A0, 0.65f),
            -3f to sky(0x2C4A8C, if (morning) 0xE0A0A0 else 0xE2936E, 0xFF9A6A, 0.05f, 0x7484B8, 0.8f),
            3f to sky(0x4774B4, if (morning) 0xFFC6A6 else 0xFFBE7C, 0xFFA45C, 1.6f, 0x8C98C8, 0.85f),
            12f to sky(0x4A8ACB, if (morning) 0xFBE3CC else 0xFFDDAA, 0xFFCE92, 2.3f, 0x9CB2DA, 0.9f),
            30f to sky(0x3580CF, 0xCFE6F2, 0xFFEBCB, 2.5f, 0xA6C2E6, 0.95f),
            60f to sky(0x2A74CB, 0xBFE0F4, 0xFFF6E4, 2.6f, 0xA8C8EC, 1f),
        )
        val i = keys.indexOfLast { it.first <= e }.coerceIn(0, keys.size - 2)
        val (e0, a) = keys[i]
        val (e1, b) = keys[i + 1]
        val t = ((e - e0) / (e1 - e0)).coerceIn(0f, 1f)
        val s = Sky(a.top.to(b.top, t), a.low.to(b.low, t), a.sun.to(b.sun, t), a.air.to(b.air, t))
        // Winter has a paler sky and less light, autumn a little mist.
        val pale = when (season) { YearSeason.WINTER -> 0.4f; YearSeason.AUTUMN -> 0.15f; YearSeason.SPRING -> 0.1f; else -> 0f }
        return Sky(s.top.to(s.low.to(s.air, 0.5f), pale), s.low, s.sun * (1 - pale * 0.5f), s.air)
    }

    /** The light on something at ([x], [y], [z]) that faces ([nx], [ny], [nz]). */
    private fun light(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, sun: Float = 1f): Lit {
        val d = max(0f, nx * lx + ny * ly + nz * lz) * sun
        val a = 0.72f + 0.28f * ny
        val dx = lampX - x; val dy = lampY - y; val dz = lampZ - z
        val q = dx * dx + dy * dy + dz * dz + 0.05f
        val n = max(0.12f, (nx * dx + ny * dy + nz * dz) / sqrt(q)) * 7f / (q + 5f)
        return Lit(sky.air.r * a + sky.sun.r * d + lamp.r * n, sky.air.g * a + sky.sun.g * d + lamp.g * n, sky.air.b * a + sky.sun.b * d + lamp.b * n)
    }

    /** Mist: the further away, the more a thing has the colour of the sky behind it. */
    private fun far(c: Lit, z: Float): Lit = c.to(sky.low.to(sky.air, 0.35f), 1 - exp(-z / if (snow) 260f else 380f))

    // ---- Sky and city

    private fun paintSky() {
        // Clouds are worked out on a coarse grid: they are soft, and noise is slow.
        val gw = w / 2 + 2; val gh = (hz / 2).toInt() + 3
        val body = FloatArray(gw * gh); val lit = FloatArray(gw * gh)
        val cover = when (season) { YearSeason.SUMMER -> 0.50f; YearSeason.SPRING -> 0.50f; YearSeason.AUTUMN -> 0.45f; YearSeason.WINTER -> 0.40f }
        val flat = when (season) { YearSeason.SUMMER -> 1.3f; YearSeason.SPRING -> 1.7f; YearSeason.AUTUMN -> 3.2f; YearSeason.WINTER -> 2.4f }
        for (j in 0 until gh) for (i in 0 until gw) {
            val e = max(0f, (hz - j * 2f) / focal)
            val u = (i * 2f - cx) / focal * 1.9f / (0.75f + e * 0.35f) + 7.3f
            val v = -e * 1.9f * flat / (0.75f + e * 0.35f) + 3.1f
            val here = cloud(u, v)
            val toSun = cloud(u + ((discX - i * 2f) / focal).coerceIn(-0.6f, 0.6f) * 0.12f, v - 0.09f * flat)
            body[j * gw + i] = step(cover, cover + 0.10f, here) * step(0.02f, 0.12f, e)
            lit[j * gw + i] = (0.62f + (here - toSun) * 4.2f - (here - cover) * 0.9f).coerceIn(0f, 1f)
        }
        val white = sky.air.to(sky.sun, 0.42f).to(sky.low, 0.35f) * if (sunUp) 1.05f else 0.75f
        val grey = sky.top.to(sky.low, 0.45f).to(sky.air, 0.35f) * 0.92f
        val halo = sky.sun * if (sunUp) 0.5f else 1.3f
        for (y in 0 until min(h, hz.toInt() + 2)) {
            val e = max(0f, (hz - y) / focal)
            val base = sky.low.to(sky.top, 1 - exp(-e * 2.3f))
            for (x in 0 until w) {
                val gx = x / 2; val gy = y / 2; val fx = x % 2 * 0.5f; val fy = y % 2 * 0.5f; val k = gy * gw + gx
                fun at(a: FloatArray) = (a[k] * (1 - fx) + a[k + 1] * fx) * (1 - fy) + (a[k + gw] * (1 - fx) + a[k + gw + 1] * fx) * fy
                val d = hypot(x - discX, y - discY) / focal
                var c = base + halo * (exp(-d * 5f) * 0.55f + exp(-d * 1.8f) * 0.22f)
                if (height < -5f) {
                    val s = hash(x, y)
                    if (s > 0.9975f) c += Lit(0.75f, 0.85f, 1f) * ((s - 0.9975f) * 400 * step(-5f, -12f, height) * step(0.05f, 0.5f, e))
                }
                val r = if (sunUp) 0.032f else 0.036f
                val disc = 1 - step(r - 1.2f / focal, r + 0.6f / focal, d)
                if (disc > 0 && height < -4f) {
                    val seas = noise(x * 0.16f, y * 0.16f, 5)
                    c = c.to(Lit(0.95f, 0.93f, 0.84f) * (0.72f + 0.4f * seas), disc)
                } else if (disc > 0 && height > -1f) c = c.to(Lit(1.6f, 1.45f, 1.2f), disc)
                val m = at(body)
                if (m > 0) c = c.to(grey.to(white + halo * exp(-d * 3f) * 0.5f, at(lit)), m * if (disc > 0) 0.35f else 0.9f)
                set(y * w + x, c)
            }
        }
    }

    private fun cloud(u: Float, v: Float) =
        noise(u, v, 11) * 0.42f + noise(u * 2.1f, v * 2.1f, 12) * 0.25f + noise(u * 4.3f, v * 4.3f, 13) * 0.16f + noise(u * 8.9f, v * 8.9f, 14) * 0.10f + noise(u * 18f, v * 18f, 15) * 0.07f

    private fun paintCity() {
        val walls = intArrayOf(0xB9A28C, 0xA7756A, 0xC4B7A2, 0x8E97A3, 0xA08C74, 0xB0B4B8).map(Lit::of)
        row(430f, 46f, 128f, 20f, 42f, walls, 3)
        row(215f, 20f, 60f, 15f, 30f, walls, 21)
        row(105f, 12f, 22f, 13f, 24f, walls, 47)
    }

    private fun row(z: Float, low: Float, high: Float, thin: Float, thick: Float, walls: List<Lit>, seed: Int) {
        val m = z / focal
        var x = -cx * m - 10f
        var n = seed * 50
        while (x < cx * m + 10f) {
            val a = hash(n, 1); val b = hash(n, 2); val c = hash(n, 3)
            val wideM = thin + (thick - thin) * a
            building(x, x + wideM, low + (high - low) * b * b, z, walls[(c * walls.size).toInt().coerceAtMost(walls.size - 1)], n)
            x += wideM + if (hash(n, 4) > 0.6f) 6f * hash(n, 5) else 0.4f
            n++
        }
    }

    private fun building(x0: Float, x1: Float, top: Float, z: Float, wall: Lit, seed: Int) {
        val m = z / focal
        val left = x0 + x1 < 0
        // The side we see is the one that looks to the middle of the picture.
        val side = min(5f, (x1 - x0) * 0.25f)
        val corner = if (left) x1 - side else x0 + side
        val front = far(wall * light(x0, 5f, z, 0f, 0.25f, -0.95f), z).plus(wall * sky.sun * (0.10f * exp(-z / 380f)))
        val flank = far(wall * light(x0, 5f, z, if (left) 1f else -1f, 0.1f, 0f), z)
        val glass = far(sky.low.to(sky.top, 0.6f) * 0.42f, z)
        val roof = far(if (snow) Lit(0.85f, 0.88f, 0.95f) * light(x0, 5f, z, 0f, 1f, 0f) else wall * 0.7f * light(x0, 5f, z, 0f, 0.6f, 0f), z)
        val cw = 2.7f + hash(seed, 6); val ch = 3.1f
        val y0 = max(0, (hz - (top - EYE) / m).toInt())
        val soft = m / cw * 0.8f; val softY = m / ch * 0.8f
        for (y in y0 until min(h, hz.toInt() + 2)) {
            val yy = (hz - y - 0.5f) * m + EYE
            val fy = yy / ch - floor(yy / ch)
            val rowOf = floor(yy / ch).toInt()
            val inY = step(0.24f - softY, 0.24f + softY, fy) * (1 - step(0.8f - softY, 0.8f + softY, fy)) * if (yy > top - 1.1f || yy < 3.4f) 0f else 1f
            for (x in max(0, (cx + x0 / m).toInt()) until min(w, (cx + x1 / m).toInt())) {
                val xx = (x + 0.5f - cx) * m
                val onSide = if (left) xx > corner else xx < corner
                val at = if (onSide) (xx - corner) / cw * 1.8f else (xx - x0) / cw
                val fx = at - floor(at)
                val cell = hash(seed * 131 + floor(at).toInt(), rowOf + if (onSide) 77 else 0)
                var c = if (onSide) flank else front
                c *= 0.93f + 0.12f * hash(seed + rowOf, 9)
                val pane = inY * step(0.2f - soft, 0.2f + soft, fx) * (1 - step(0.76f - soft, 0.76f + soft, fx))
                if (pane > 0) {
                    val on = lampOn > 0 && cell < 0.42f * lampOn * if (minutes in 60..330) 0.35f else 1f
                    val g = if (on) Lit.of(if (cell < 0.12f) 0xFFE2B0 else 0xFFBE6E) * (0.6f + 1.6f * hash(seed + rowOf, floor(at).toInt() + 40)) * exp(-z / 500f) else glass * (0.7f + 0.7f * cell)
                    c = c.to(g, pane)
                }
                if (yy > top - max(0.7f, m)) c = roof
                set(y * w + x, c)
            }
        }
        // Something on the roof: a stair house or a mast.
        val rx = x0 + (x1 - x0) * (0.25f + 0.4f * hash(seed, 7))
        if (hash(seed, 8) > 0.5f) for (y in max(0, (hz - (top + 2.6f - EYE) / m).toInt()) until y0) for (x in max(0, (cx + rx / m).toInt()) until min(w, (cx + (rx + 5f) / m).toInt())) set(y * w + x, front * 0.92f)
        else for (y in max(0, (hz - (top + 7f - EYE) / m).toInt()) until y0) mix(y * w + (cx + rx / m).toInt().coerceIn(0, w - 1), front * 0.6f, 0.6f)
    }

    // ---- Ground

    /** Where the ground point ([x], [z]) is on the screen. */
    private fun sx(x: Float, z: Float) = cx + x * focal / z
    private fun sy(y: Float, z: Float) = hz + (EYE - y) * focal / z

    /** Metres to the edge of the rubber floor, below 0 on it. */
    private fun edge(x: Float, z: Float): Float {
        val a = 3.1f + 0.9f * (wide - 1) * 2
        val qx = abs(x - 0.95f) - a; val qz = abs(z - 5.2f) - 4.2f
        val floor = hypot(max(qx, 0f), max(qz, 0f)) + min(max(qx, qz), 0f) - 1.3f
        // The old tree keeps a round bed of earth.
        return max(floor, 1.15f - hypot(x - TREE_X * wide, z - TREE_Z))
    }

    /** Snow that people have walked off, under the bars. */
    private fun trodden(x: Float, z: Float): Float {
        val a = step(1.25f, 0.4f, abs(z - 7.3f) + 0.5f * abs(noise(x * 1.3f, z * 1.3f, 31) - 0.5f)) * step(2.9f, 2.0f, abs(x - 0.7f))
        val b = step(0.95f, 0.35f, abs(z - 4.6f)) * step(1.6f, 0.9f, abs(x - 1.1f))
        val way = step(0.7f, 0.2f, abs(x + 0.6f - 0.12f * z + 0.5f * noise(z * 0.6f, 1f, 32) + 0.7f * (noise(x * 2.3f, z * 2.3f, 33) - 0.5f)))
        return max(max(a, b), way * 0.75f)
    }

    private fun paintGround() {
        val grass = Lit.of(when (season) { YearSeason.SPRING -> 0x86AE4E; YearSeason.SUMMER -> 0x6B9440; YearSeason.AUTUMN -> 0x8F8B48; else -> 0x7C8060 })
        val rubber = Lit.of(0x68757D); val kerb = Lit.of(0xBDB8AC); val path = Lit.of(0xC9B89A); val white = Lit(0.60f, 0.635f, 0.70f)
        for (y in max(0, hz.toInt()) until h) {
            val z = EYE * focal / max(0.6f, y + 0.5f - hz)
            val px = z / focal // metres that one pixel covers from left to right
            val pz = z * z / (EYE * focal)
            for (x in 0 until w) {
                val i = y * w + x
                val gx = (x + 0.5f - cx) * px
                val d = edge(gx, z)
                val big = noise(gx * 0.7f, z * 0.7f, 21); val mid = noise(gx * 3.1f, z * 3.1f, 22)
                val fine = (hash(x, y + 9000) - 0.5f) * 1f
                var c: Lit
                val onRubber = 1 - step(-pz * 0.5f - 0.01f, pz * 0.5f + 0.01f, d + 0.1f)
                val lawn = grass * (0.62f + 0.5f * big + 0.35f * mid + 0.25f * fine)
                val onPath = step(0.9f + pz * 0.3f, 0.9f - pz * 0.3f, abs(z - 14.4f - 0.02f * gx * gx * 0.4f))
                c = lawn.to(path * (0.9f + 0.15f * fine), onPath)
                var glossy = 0f
                if (d < 0.15f) {
                    c = c.to(kerb * (0.85f + 0.2f * mid), 1 - step(0f, pz * 0.6f + 0.02f, d))
                    // Rubber grains, some light and some rust, and the joints of the tiles.
                    val grain = (noise(gx * 130, z * 130, 24) - 0.5f) * step(0.02f, 0.005f, px)
                    val seams = max(1 - step(0f, 0.012f + px, near(gx, 1f)), 1 - step(0f, 0.012f + pz, near(z, 1f))) * 0.22f * exp(-z * 0.12f)
                    var floor = rubber * ((0.8f + 0.25f * big + 0.16f * mid + 0.75f * grain + 0.16f * fine) * (1 - seams))
                    // An old painted ring to train in.
                    val ring = abs(hypot(gx + 0.15f, z - 4.3f) - 1.55f)
                    floor = floor.to(kerb, (1 - step(0.035f, 0.045f + px + pz * 0.4f, ring)) * (0.25f + 0.55f * mid))
                    glossy = onRubber
                    c = c.to(floor, onRubber)
                }
                var snowy = 0f
                if (snow) {
                    snowy = 1 - trodden(gx, z) * onRubber * (0.55f + 0.5f * mid)
                    snowy = max(snowy.coerceIn(0f, 1f), 1 - onRubber)
                    c = c.to(white * (0.86f + 0.1f * big + 0.06f * mid + 0.04f * fine), step(0.25f, 0.75f, snowy))
                }
                val puddle = if (wet > 0) step(0.60f, 0.66f, noise(gx * 0.62f + 4, z * 0.8f, 25) + 0.10f * mid) * onRubber * step(0.3f, 0.7f, wet) else 0f
                c *= 1 - glossy * wet * (0.35f + 0.25f * puddle)
                val slope = (noise(gx * 1.7f, z * 1.7f, 27) - 0.5f) * if (snow) 0.5f else 0.12f
                c *= groundLight(i, gx, z, slope)
                if (wet > 0 && glossy > 0 || snow && snowy < 0.5f) {
                    // What stands behind is mirrored about the horizon. A rough floor stretches it downwards.
                    val rough = (mid - 0.5f) * (6f * (1 - puddle)) + sin(z * 40 + gx * 6) * puddle * 0.5f
                    val my = (2 * hz - y + rough * 2).toInt().coerceIn(0, min(h - 1, hz.toInt()))
                    val s = my * w + (x + rough).toInt().coerceIn(0, w - 1)
                    val graze = 1 - EYE / hypot(z, EYE)
                    val f = ((0.10f + 0.75f * graze * graze * graze) * (0.45f + 0.55f * puddle) + 0.22f * puddle).coerceIn(0f, 0.85f) * if (snow) 0.4f else wet * glossy
                    c = c.to(Lit(red[s], green[s], blue[s]), f)
                    mirror[i] = max(f, puddle * 0.6f)
                }
                set(i, far(c, min(z, 45f)))
            }
        }
        val rnd = Rnd(77)
        // Blades of grass, each with the light of the ground it stands on.
        repeat(if (snow) w * 2 else w * 11) {
            val y = hz + (h - hz) * (0.02f + 0.98f * rnd.next().pow(1.3f)); val x = rnd.next() * w
            val z = EYE * focal / (y - hz); val gx = (x - cx) * z / focal
            if (edge(gx, z) < 0.03f || abs(z - 14.4f) < 1.1f) return@repeat
            val i = min(h - 1, y.toInt()) * w + x.toInt().coerceAtMost(w - 1)
            val tall = (0.05f + 0.11f * rnd.next()) * focal / z
            if (tall < 0.8f) return@repeat
            val k = if (snow) 0.45f else 0.6f + 0.95f * rnd.next()
            val lean = (rnd.next() - 0.5f) * tall * 0.7f
            val tip = Lit(red[i], green[i], blue[i]) * k
            stroke(x, y, max(0.45f, 0.006f * focal / z), x + lean, y - tall, 0.3f) { p, _, u, a -> mix(p, tip * (0.75f + 0.4f * u), a * 0.8f) }
        }
        litter(rnd)
    }

    /** Leaves, petals: what lies on the ground, thicker under the trees. */
    private fun litter(rnd: Rnd) {
        val colours = when (season) { YearSeason.AUTUMN -> LEAVES.getValue(season)[0] + LEAVES.getValue(season)[1]; YearSeason.SPRING -> LEAVES.getValue(season)[0]; else -> return }.map(Lit::of)
        repeat(if (season == YearSeason.AUTUMN) (w * 6.5f).toInt() else w * 6) {
            val y = hz + (h - hz) * (0.03f + 0.97f * rnd.next().pow(1.25f)); val x = rnd.next() * w
            val z = EYE * focal / (y - hz); val gx = (x - cx) * z / focal
            val under = exp(-(hypot(gx - TREE_X * wide, z - TREE_Z) / 3.4f).pow(2)) + 0.75f * exp(-(hypot(gx - 3.2f * wide, z - 4.4f) / 2.6f).pow(2)) + 0.10f + 0.2f * step(0.5f, 0.7f, noise(gx * 0.8f, z * 0.8f, 41))
            if (rnd.next() > under) return@repeat
            val i = min(h - 1, y.toInt()) * w + x.toInt().coerceAtMost(w - 1)
            val size = (if (season == YearSeason.AUTUMN) 0.034f else 0.018f) * focal / z * (0.6f + 0.6f * rnd.next())
            val c = colours[(rnd.next() * colours.size).toInt()] * groundLight(i, gx, z, (rnd.next() - 0.4f) * 0.7f)
            if (size > 1.2f) dab(x + size * 0.25f, y + size * 0.35f, size, size * 0.4f, 0f, Lit(0f, 0f, 0f), 0.35f)
            dab(x, y, max(0.65f, size), max(0.45f, size * (0.3f + 0.3f * rnd.next())), rnd.next() * 3f, c, 0.95f)
        }
    }

    private fun groundLight(i: Int, x: Float, z: Float, slope: Float): Lit {
        // Between the leaves the sun makes small round spots.
        val soft = open[i]
        val o = if (sunUp && soft < 0.97f) (soft + (noise(x * 5.5f, z * 5.5f, 91) - 0.5f) * 3.4f * soft * (1 - soft) + (noise(x * 13f, z * 13f, 92) - 0.5f) * 1.6f * soft * (1 - soft)).coerceIn(0f, 1f) else soft
        val sun = if (sunUp) o * (max(0.14f, ly).pow(0.75f) + slope * 0.6f).coerceAtLeast(0f) else ly * 0.8f
        val dx = lampX - x; val dz = lampZ - z
        val q = dx * dx + dz * dz + lampY * lampY
        val n = lampY / sqrt(q) * 14f / (q + 2.5f) * if (sunUp) 1f else o
        val a = 0.5f + 0.5f * o
        return Lit(sky.air.r * a + sky.sun.r * sun + lamp.r * n, sky.air.g * a + sky.sun.g * sun + lamp.g * n, sky.air.b * a + sky.sun.b * sun + lamp.b * n)
    }

    // ---- Shadows, cast on the ground by the sun, or by the street lamp once it is on

    private fun shadowX(x: Float, y: Float) = if (sunUp) x - y * lx / max(ly, 0.2f) else x + (x - lampX) * y / max(0.4f, lampY - y)
    private fun shadowZ(y: Float, z: Float) = if (sunUp) z - y * lz / max(ly, 0.2f) else z + (z - lampZ) * y / max(0.4f, lampY - y)

    private fun shadowOf(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r: Float, k: Float = 0.8f) {
        var ax = shadowX(x0, y0); var az = shadowZ(y0, z0); var bx = shadowX(x1, y1); var bz = shadowZ(y1, z1)
        var ya = y0; var yb = y1
        if (az < bz) { ax = bx.also { bx = ax }; az = bz.also { bz = az }; ya = yb.also { yb = ya } }
        if (az < 1f) return
        if (bz < 1f) { val t = (az - 1f) / (az - bz); bx = ax + (bx - ax) * t; yb = ya + (yb - ya) * t; bz = 1f }
        // The higher the thing, the softer the edge.
        val ra = (r + 0.012f * ya) * focal / az; val rb = (r + 0.012f * yb) * focal / bz
        stroke(sx(ax, az), sy(0f, az), max(0.5f, ra), sx(bx, bz), sy(0f, bz), max(0.5f, rb)) { p, t, u, a ->
            val strength = k * (1 - 0.45f * min(1f, (ya + (yb - ya) * u) / 3f)) * (1 - 0.5f * abs(t))
            open[p] = min(open[p], 1 - a * strength)
        }
    }

    private fun shade(x: Float, z: Float, r: Float, k: Float) {
        if (z < 1.1f) return
        val rx = r * focal / z; val ry = max(0.6f, r * EYE * focal / (z * z))
        val px = sx(x, z); val py = sy(0f, z)
        for (y in max(0, (py - ry).toInt())..min(h - 1, (py + ry).toInt())) for (q in max(0, (px - rx).toInt())..min(w - 1, (px + rx).toInt())) {
            val d = ((q - px) / rx).let { it * it } + ((y - py) / ry).let { it * it }
            if (d < 1) open[y * w + q] *= 1 - k * (1 - d)
        }
    }

    private lateinit var main: Tree
    private lateinit var beside: Tree

    private fun shadows() {
        main = Tree(21, TREE_X * wide, TREE_Z, 7.6f, 7)
        beside = Tree(63, (3.4f + 0.7f * wide * wide), 5.0f, 8.6f, 7)
        for (t in listOf(main, beside)) {
            shade(t.x, t.z, 0.7f, 0.5f)
            if (LEAVES.getValue(season).isNotEmpty()) for (c in t.tips) shade(shadowX(c.x, c.y), shadowZ(c.y, c.z), 0.36f, 0.34f)
            for (b in t.wood) if (b.depth < if (snow) 6 else 3) shadowOf(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.r0, 0.7f)
        }
        for (b in bars()) {
            shadowOf(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.r)
            if (min(b.y0, b.y1) < 0.05f) shade(b.x0, b.z0, 0.22f, 0.45f)
        }
        shade(BENCH_X * wide + 0.8f, BENCH_Z, 0.95f, 0.5f)
        if (sunUp) shadowOf(lampX, 0f, lampZ, lampX, lampY, lampZ, 0.05f)
    }

    // ---- Things

    private class Bar(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float, val r: Float, val post: Boolean = false)

    /** The pull-up station with its ladder, and the parallel bars. */
    private fun bars(): List<Bar> = buildList {
        val z = 7.3f; val back = 9.7f
        fun post(x: Float, z: Float, y: Float) = add(Bar(x, 0f, z, x, y, z, 0.052f, true))
        post(-1.0f, back, 2.62f); post(0.75f, back, 2.62f)
        for (x in listOf(-1.0f, 0.75f)) add(Bar(x, 2.5f, back, x, 2.5f, z, 0.026f))
        for (k in 0..6) add(Bar(-1.0f, 2.5f, back - k * 0.4f, 0.75f, 2.5f, back - k * 0.4f, if (k == 6) 0.02f else 0.017f))
        post(-1.0f, z, 2.62f); post(0.75f, z, 2.62f); post(2.35f, z, 2.32f)
        add(Bar(0.75f, 2.2f, z, 2.35f, 2.2f, z, 0.02f))
        add(Bar(0.75f, 1.15f, z, 2.35f, 1.15f, z, 0.018f))
        for (d in listOf(5.05f, 4.5f)) {
            for (x in listOf(0.35f, 1.85f)) add(Bar(x, 0f, d, x, 1.22f, d, 0.034f, true))
            add(Bar(0.1f, 1.22f, d, 2.1f, 1.22f, d, 0.023f))
        }
    }

    private fun paintFar() {
        val rnd = Rnd(9)
        hedge(30f, 3.6f, 1, rnd)
        val span = 14f * wide
        for ((k, x) in listOf(-0.78f, 0.93f, -0.2f, 0.42f).withIndex()) Tree(30 + k, x * span, 24f - k * 1.2f, 7.5f + 2.5f * hash(k, 60), 5).let { t ->
            shadeGround(t); draw(t, if (k % 2 == 0) 1 else 2, 12)
        }
        hedge(18.5f, 1.15f, 2, rnd)
    }

    private fun shadeGround(t: Tree) = dab(sx(t.x, t.z), sy(0f, t.z), 2.2f * focal / t.z, 0.5f * focal / t.z, 0f, Lit(0f, 0f, 0f), 0.25f)

    /** Bushes in a row, [tall] metres. In winter the front one is evergreen with snow on it. */
    private fun hedge(z: Float, tall: Float, seed: Int, rnd: Rnd) {
        val m = focal / z
        val set = if (snow) intArrayOf(0x4A5A44, 0x5C6650, 0x6E6A5C) else LEAVES.getValue(season).getOrElse(2) { LEAVES.getValue(season)[0] }
        val colours = set.map(Lit::of)
        val count = (w * tall * m / 5.5f).toInt()
        repeat(count) { k ->
            val u = k / count.toFloat()
            val x = (rnd.next() * w - cx) / m
            val top = tall * (0.55f + 0.75f * noise(x * 0.42f, seed * 7f, 51)) * (0.75f + 0.25f * noise(x * 2f, 3f, 52))
            // From the ground up, so that the lit tops come last.
            val y = top * (u * 0.9f + 0.1f * rnd.next())
            val side = (noise(x * 1.6f, y * 1.6f, 53) - 0.5f) * 1.6f
            val rel = y / top
            var c = colours[(rnd.next() * colours.size).toInt()] * (0.35f + 0.75f * rel)
            if (snow && rel > 0.72f && rnd.next() > 0.25f) c = Lit(0.8f, 0.85f, 0.93f)
            c *= light(x, y, z, side, 0.75f * rel, -0.5f + 0.5f * rel)
            dab(sx(x, z), sy(y, z), max(0.9f, 0.13f * m), max(0.7f, 0.09f * m), rnd.next() * 3f, far(c, z * 1.6f), 0.9f)
        }
    }

    /** What stands on a wet ground is seen in it a second time, upside down. */
    private fun paintMirrored() {
        val cover = FloatArray(w * h)
        fun pour(c: Lit) { for (i in cover.indices) if (cover[i] > 0) { mix(i, c, cover[i] * min(0.85f, mirror[i] * 1.35f)); cover[i] = 0f } }
        fun mirrored(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r: Float) =
            stroke(sx(x0, z0), sy(-y0, z0), max(0.6f, r * focal / z0), sx(x1, z1), sy(-y1, z1), max(0.6f, r * focal / z1)) { p, _, _, a -> cover[p] = max(cover[p], a) }
        LEAVES.getValue(season).firstOrNull()?.let { set ->
            for ((n, k) in listOf(0.45f, 0.62f, 0.55f).withIndex()) {
                for (t in main.tips) for (m in 0..1) {
                    val x = sx(t.x, t.z) + (hash(n + m * 20, (t.y * 900).toInt()) - 0.5f) * 30; val y = sy(-t.y, t.z) + (hash(n + 9 + m * 20, (t.x * 900).toInt()) - 0.5f) * 26; val long = 1 + 6 * hash(n + m, (t.z * 900).toInt())
                    stroke(x - long, y, 1.3f, x + long, y, 0.7f) { p, _, _, a -> cover[p] = max(cover[p], a * 0.55f) }
                }
                pour(Lit.of(set[n]) * (sky.air + sky.sun * 0.4f + lamp * 0.06f) * k)
            }
        }
        for (b in main.wood) if (b.depth < 5) mirrored(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.r0)
        pour(sky.air * 0.08f)
        for (b in bars()) mirrored(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.r)
        mirrored(lampX, 0f, lampZ, lampX, lampY, lampZ, 0.05f)
        pour(sky.air * 0.07f)
        // The lit lamp draws a long streak on the wet floor.
        if (lampOn > 0) {
            val x = sx(lampX - 0.55f, lampZ); val y = sy(-lampY, lampZ); val glow = lamp * 0.35f
            for (py in hz.toInt() + 2 until h) for (px in max(0, (x - 40).toInt())..min(w - 1, (x + 40).toInt())) {
                val d = (px - x + 7 * (noise(py * 0.35f, 1f, 95) - 0.5f)) / (6f + 5 * noise(py * 0.6f, 2f, 96)); val e = (py - y) / (h * 0.16f)
                val k = exp(-d * d) * exp(-e * e) * mirror[py * w + px] * 1.1f
                if (k > 0.003f) { val i = py * w + px; red[i] += glow.r * k; green[i] += glow.g * k; blue[i] += glow.b * k }
            }
        }
    }

    private fun paintNear() {
        val steel = Lit.of(0x9AA3AA); val coat = Lit.of(0x2E3A44)
        draw(main, 0, 34)
        bench()
        for (b in bars()) tube(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, b.r, if (b.post) coat else steel, if (b.post) 0.35f else 1f, b.post && b.y1 > 2f)
        lampPost()
        draw(beside, 1, 64)
        inTheAir()
    }

    /** A round bar of metal: light on the side of the sun, the sky along its edges. */
    private fun tube(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, r: Float, colour: Lit, shine: Float, band: Boolean = false) {
        val ax = sx(x0, z0); val ay = sy(y0, z0); val bx = sx(x1, z1); val by = sy(y1, z1)
        val length = hypot(bx - ax, by - ay).coerceAtLeast(0.01f)
        val nx = -(by - ay) / length; val ny = -(bx - ax) / length // to the side of the bar, y up
        val mx = (x0 + x1) / 2; val my = (y0 + y1) / 2; val mz = (z0 + z1) / 2
        val one = colour * light(mx, my, mz, nx, ny, 0f); val other = colour * light(mx, my, mz, -nx, -ny, 0f); val face = colour * light(mx, my, mz, 0f, 0.1f, -1f)
        val glint = sky.sun * (0.55f * shine) + sky.low * (0.35f * shine)
        val up = if (nx * lx + ny * ly > 0) 1f else -1f
        val wetSnow = snow && abs(ny) > 0.8f
        stroke(ax, ay, max(0.62f, r * focal / z0), bx, by, max(0.62f, r * focal / z1)) { p, t, u, a ->
            val k = abs(t)
            var c = face.to(if (t > 0) one else other, k * k)
            val hot = max(0f, 1 - abs(t * up - 0.55f) * 3.2f)
            c += glint * (hot * hot)
            if (band && abs(u - 0.93f) < 0.035f) c = Lit.of(0xE8A93A) * light(mx, 2f, mz, nx * t, 0.2f, -1f)
            c *= 0.9f + 0.2f * hash(p, 3)
            mix(p, c, a)
        }
        if (wetSnow) stroke(ax, ay - r * focal / z0 * 1.3f, max(0.5f, r * 0.8f * focal / z0), bx, by - r * focal / z1 * 1.3f, max(0.5f, r * 0.8f * focal / z1)) { p, _, u, a ->
            mix(p, Lit(0.9f, 0.93f, 1f) * light(mx, my, mz, 0f, 1f, 0f), a * step(0.3f, 0.5f, noise(u * 9, mx + mz, 61)))
        }
        // The foot of a post: a plate, and the dark line where it meets the ground.
        if (y0 == 0f) dab(ax, ay, r * 2.1f * focal / z0, max(0.8f, r * 0.75f * focal / z0), 0f, colour * light(x0, 0f, z0, 0f, 1f, 0f) * 0.75f, 0.9f)
    }

    private fun bench() {
        val x = BENCH_X * wide; val z = BENCH_Z; val long = 1.75f
        val wood = Lit.of(0xA8713F); val iron = Lit.of(0x2B2E33)
        for (e in listOf(0.2f, long - 0.2f)) {
            tube(x + e, 0f, z + 0.35f, x + e, 0.44f, z + 0.35f, 0.022f, iron, 0.3f)
            tube(x + e, 0f, z, x + e, 0.44f, z, 0.022f, iron, 0.3f)
            tube(x + e, 0.44f, z + 0.38f, x + e, 0.9f, z + 0.48f, 0.022f, iron, 0.3f)
        }
        fun slat(y: Float, d: Float, r: Float, ny: Float) {
            val c = wood * light(x + 0.8f, y, z, 0f, ny, ny - 1f) * 1.05f
            stroke(sx(x, d), sy(y, d), r * focal / d, sx(x + long, d), sy(y, d), r * focal / d) { p, t, u, a -> mix(p, c * ((0.8f + 0.3f * noise(u * 26, t * 1.5f + y * 40, 71)) * (1.08f - 0.25f * t)), a) }
            if (snow && ny > 0.4f) stroke(sx(x, d), sy(y + 0.04f, d), 0.03f * focal / d, sx(x + long, d), sy(y + 0.04f, d), 0.03f * focal / d) { p, _, _, a -> mix(p, Lit(0.88f, 0.92f, 1f) * light(x, y, z, 0f, 1f, 0f), a) }
        }
        slat(0.86f, z + 0.47f, 0.042f, 0.45f); slat(0.72f, z + 0.44f, 0.042f, 0.3f)
        slat(0.46f, z + 0.36f, 0.028f, 1f); slat(0.455f, z + 0.18f, 0.03f, 1f); slat(0.45f, z, 0.034f, 0.8f)
        if (!snow) {
            // Somebody is training here: a bag and a bottle.
            val bag = Lit.of(0xB8452F)
            for (k in 0..5) stroke(sx(x + 0.35f, z), sy(0.62f - k * 0.02f, z), (0.13f - k * 0.012f) * focal / z, sx(x + 0.72f, z), sy(0.62f - k * 0.02f, z), (0.13f - k * 0.012f) * focal / z) { p, t, _, a ->
                mix(p, bag * light(x, 0.6f, z, 0f, -t, -0.6f) * (0.55f + 0.08f * k), a)
            }
            stroke(sx(x + 0.42f, z), sy(0.72f, z), 0.7f, sx(x + 0.62f, z), sy(0.78f, z), 0.7f) { p, _, _, a -> mix(p, iron, a) }
            tube(x + 1.2f, 0.47f, z, x + 1.2f, 0.68f, z, 0.035f, Lit.of(0x4F9FB8), 0.6f)
        }
    }

    private fun lampPost() {
        val iron = Lit.of(0x30363B)
        tube(lampX, 0f, lampZ, lampX, 1.0f, lampZ, 0.075f, iron, 0.3f)
        tube(lampX, 0.9f, lampZ, lampX, lampY + 0.1f, lampZ, 0.045f, iron, 0.3f)
        tube(lampX, lampY + 0.1f, lampZ, lampX - 0.55f, lampY + 0.22f, lampZ, 0.03f, iron, 0.3f)
        val x = sx(lampX - 0.55f, lampZ); val y = sy(lampY + 0.16f, lampZ); val m = focal / lampZ
        dab(x, y, 0.3f * m, 0.085f * m, -0.08f, iron * light(lampX, lampY, lampZ, 0f, 1f, -0.3f) + sky.low * 0.05f, 1f)
        if (lampOn > 0) dab(x, y + 0.06f * m, 0.24f * m, 0.05f * m, -0.08f, Lit(3.2f, 2.5f, 1.6f), lampOn)
    }

    /** Snow, petals or leaves on their way down. They stand still, like in a photo. */
    private fun inTheAir() {
        val rnd = Rnd(88)
        val colours = LEAVES.getValue(season).firstOrNull()?.map(Lit::of) ?: listOf(Lit(0.95f, 0.97f, 1f))
        repeat(when (season) { YearSeason.WINTER -> 190; YearSeason.SPRING -> 60; YearSeason.AUTUMN -> 34; else -> 0 }) {
            val z = 2.4f + 8f * rnd.next(); val x = rnd.next() * w; val y = rnd.next() * h * 0.92f
            val size = (if (snow) 0.011f else if (season == YearSeason.AUTUMN) 0.036f else 0.017f) * focal / z
            val c = colours[(rnd.next() * colours.size).toInt()] * (light((x - cx) * z / focal, 2f, z, 0f, 0.6f, -0.3f) + sky.low * if (snow) 0.7f else 0f)
            dab(x, y, max(0.6f, size), max(0.5f, size * if (snow) 1f else 0.5f), rnd.next() * 3f, c, if (snow) 0.75f else 0.9f)
        }
    }

    // ---- Trees

    private class Wood(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float, val r0: Float, val r1: Float, val depth: Int)
    private class Tip(val x: Float, val y: Float, val z: Float)

    /** Grows from its seed: each branch bends a little, looks for the light and divides. */
    private class Tree(seed: Int, val x: Float, val z: Float, val tall: Float, private val levels: Int) {
        val wood = ArrayList<Wood>()
        val tips = ArrayList<Tip>()
        private val rnd = Rnd(seed)

        init {
            val r = tall * 0.026f
            // Roots, before the trunk that covers their upper ends.
            for (k in 0..6) { val a = k * 0.9f + rnd.next() * 0.5f; wood += Wood(x + cos(a) * r * 2.6f, 0.0001f, z - abs(sin(a)) * r * 1.6f, x + cos(a) * r * 0.5f, r * 3.2f, z - 0.02f, r * 0.22f, r * 0.6f, 0) }
            grow(x, 0f, z, 0.04f * (rnd.next() - 0.5f), 1f, 0f, tall * 0.25f, r, 0)
        }

        private fun grow(x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, length: Float, r: Float, depth: Int) {
            var px = x; var py = y; var pz = z; var vx = dx; var vy = dy; var vz = dz
            val parts = if (depth < 3) 4 else 2
            for (k in 0 until parts) {
                val bend = if (depth == 0) 0.10f else 0.22f
                vx += (rnd.next() - 0.5f) * bend; vz += (rnd.next() - 0.5f) * bend; vy += (rnd.next() - 0.42f) * bend
                val n = length / parts / sqrt(vx * vx + vy * vy + vz * vz)
                val nx = px + vx * n; val ny = py + vy * n; val nz = pz + vz * n
                val flare = if (depth == 0 && k == 0) 1.35f else 1f
                wood += Wood(px, py, pz, nx, ny, nz, r * (1 - 0.28f * k / parts) * flare, r * (1 - 0.28f * (k + 1) / parts), depth)
                px = nx; py = ny; pz = nz
            }
            if (depth >= levels - 2) tips += Tip(px, py, pz)
            if (depth == levels) return
            val n = if (depth == 0) 4 else if (rnd.next() > 0.55f) 3 else 2
            val turn = rnd.next() * 6.283f
            for (k in 0 until n) {
                val a = turn + k * 6.283f / n + (rnd.next() - 0.5f) * 0.9f
                val out = if (depth == 0) 0.75f + 0.25f * rnd.next() else 0.45f + 0.4f * rnd.next()
                val s = 1 / sqrt(vx * vx + vy * vy + vz * vz)
                // Sideways from the branch, with a pull upwards that is weaker for the outer twigs.
                val ex = vx * s + cos(a) * out; val ez = vz * s + sin(a) * out; val ey = vy * s * 0.8f + 0.16f + (rnd.next() - 0.5f) * 0.35f
                val e = 1 / sqrt(ex * ex + ey * ey + ez * ez)
                grow(px, py, pz, ex * e, ey * e, ez * e, length * (if (depth == 0) 0.72f else 0.7f + 0.16f * rnd.next()), r * if (n == 2) 0.66f else 0.58f, depth + 1)
            }
        }
    }

    /** [kind] chooses the colours, [each] is the number of leaves on one twig. */
    private fun draw(t: Tree, kind: Int, each: Int) {
        val sets = LEAVES.getValue(season)
        val behind = t.tips.filter { it.z > t.z + 0.25f }.sortedByDescending { it.z }
        val before = t.tips.filter { it.z <= t.z + 0.25f }.sortedByDescending { it.z }
        val rnd = Rnd(t.wood.size)
        if (sets.isNotEmpty()) leaves(t, behind, sets[kind].map(Lit::of), each, rnd, 0.72f)
        val bark = Lit.of(if (kind == 0) 0x6E5A4C else 0x75695A)
        for (b in t.wood) if (sets.isEmpty() || b.depth < 7) branch(t, b, bark)
        if (sets.isNotEmpty()) leaves(t, before, sets[kind].map(Lit::of), each, rnd, 1f)
    }

    private fun branch(t: Tree, b: Wood, bark: Lit) {
        if (min(b.z0, b.z1) < CLOSE) return
        val ax = sx(b.x0, b.z0); val ay = sy(b.y0, b.z0); val bx = sx(b.x1, b.z1); val by = sy(b.y1, b.z1)
        val length = hypot(bx - ax, by - ay).coerceAtLeast(0.01f)
        val nx = -(by - ay) / length; val ny = -(bx - ax) / length
        val covered = if (snow) 1f else (1 - b.y0 / t.tall * 0.8f).coerceIn(0.25f, 0.8f)
        val one = bark * light(b.x0, b.y0, b.z0, nx, ny, 0.2f, covered); val other = bark * light(b.x0, b.y0, b.z0, -nx, -ny, 0.2f, covered); val face = bark * light(b.x0, b.y0, b.z0, 0f, 0f, -1f)
        val r0 = b.r0 * focal / b.z0; val r1 = b.r1 * focal / b.z1
        // Thinner than a pixel: still drawn, only fainter.
        val thin = min(1f, r0 / 0.55f).coerceAtLeast(0.22f)
        val ground = if (b.y0 == 0f) (ay + r0 * 0.18f).toInt() else h
        stroke(ax, ay, max(0.5f, r0), bx, by, max(0.5f, r1)) { p, k, u, a ->
            if (p / w > ground) return@stroke
            var c = face.to(if (k > 0) one else other, abs(k))
            if (r0 > 2f) c *= 0.6f + 0.8f * noise(k * r0 * 0.75f + b.x0 * 9, (b.y0 + (b.y1 - b.y0) * u) * 5.5f, 81) * (0.8f + 0.4f * hash(p, 8))
            mix(p, far(c, b.z0), a * thin)
        }
        if (snow) {
            val lying = 1 - abs(b.y1 - b.y0) / sqrt((b.x1 - b.x0).let { it * it } + (b.y1 - b.y0).let { it * it } + (b.z1 - b.z0).let { it * it })
            if (lying > 0.12f + 0.3f * min(1f, r0 / 4)) {
                val c = far(Lit(0.88f, 0.92f, 1f) * light(b.x0, b.y0, b.z0, 0f, 1f, 0f), b.z0)
                val k = min(1f, lying * 1.9f) * thin.coerceAtLeast(0.4f)
                stroke(ax, ay - max(0.5f, r0 * 0.75f), max(0.45f, r0 * 0.55f), bx, by - max(0.5f, r1 * 0.75f), max(0.45f, r1 * 0.55f)) { p, _, _, a -> mix(p, c, a * k) }
            }
        }
    }

    private fun leaves(t: Tree, tips: List<Tip>, colours: List<Lit>, each: Int, rnd: Rnd, bright: Float) {
        val near = t.z < 6f
        val my = t.tall * 0.66f; val spread = t.tall * 0.36f
        val bunch = t.tall * 0.062f
        val count = if (season == YearSeason.AUTUMN) (each * 0.72f).toInt() else each
        val size = (if (season == YearSeason.SPRING) 0.036f else 0.045f) * if (near) 0.62f else 1f
        for (tip in tips) {
            if (tip.z < CLOSE) continue
            // Which way this part of the crown looks, and how deep inside it is.
            val ox = (tip.x - t.x) / spread; val oy = (tip.y - my) / spread; val oz = (tip.z - t.z) / spread
            val out = sqrt(ox * ox + oy * oy + oz * oz)
            val inside = (0.14f + 0.86f * step(0.35f, 1.1f, out + 0.35f * oy)) * bright * (0.5f + 1.0f * noise(tip.x * 1.3f, tip.y * 1.3f, 83))
            val tint = rnd.next()
            for (k in 0 until count) {
                val q = k / count.toFloat()
                val ax = (rnd.next() + rnd.next() - 1); val ay = (q * 1.5f - 0.75f + (rnd.next() - 0.5f) * 0.7f); val az = rnd.next() - 0.5f
                val x = tip.x + ax * bunch * 1.35f; val y = tip.y + ay * bunch; val z = tip.z + az * bunch
                var nx = ox * 0.6f + ax * 0.7f; var ny = oy * 0.6f + ay * 0.9f; var nz = oz * 0.5f + az * 0.6f
                val l = 1 / sqrt(nx * nx + ny * ny + nz * nz + 0.05f); nx *= l; ny *= l; nz *= l
                val c = colours[((tint * 0.5f + rnd.next() * 0.5f) * colours.size).toInt()]
                // Light also comes through a leaf from behind, warmer and a little greener.
                val through = 0.30f * max(0f, lz) * inside * (0.35f + 0.65f * q)
                var v = c * light(x, y, z, nx, ny, nz, inside) * (0.62f + 0.38f * inside) + Lit(c.r * 1.15f, c.g * 1.1f, c.b * 0.5f) * sky.sun * through
                v *= 0.72f + 0.5f * rnd.next()
                val m = focal / z
                val s = max(0.85f, size * m * (0.75f + 0.5f * rnd.next()))
                dab(sx(x, z), sy(y, z), s * 1.15f, s * 0.72f, rnd.next() * 3.14f, far(v, z), 0.93f)
            }
        }
    }

    // ---- The last touch: glow, tone, grain

    private fun finish(): IntArray {
        // Bright places spill into what is around them. Worked out six times smaller.
        val d = 6; val gw = w / d + 2; val gh = h / d + 2
        val glow = Array(3) { FloatArray(gw * gh) }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x; val g = y / d * gw + x / d
            val k = max(0f, max(red[i], max(green[i], blue[i])) - 0.82f).coerceAtMost(1.6f) / (d * d)
            if (k > 0) { glow[0][g] += red[i] * k; glow[1][g] += green[i] * k; glow[2][g] += blue[i] * k }
        }
        for (a in glow) repeat(3) { blur(a, gw, gh) }
        val lx0 = sx(lampX - 0.55f, lampZ); val ly0 = sy(lampY, lampZ)
        val out = IntArray(w * h)
        val sunHere = if (height > -1f) 1f else 0f
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val fx = max(0f, (x + 0.5f) / d - 0.5f); val fy = max(0f, (y + 0.5f) / d - 0.5f)
            val g = fy.toInt() * gw + fx.toInt(); val u = fx - fx.toInt(); val v = fy - fy.toInt()
            fun spill(a: FloatArray) = (a[g] * (1 - u) + a[g + 1] * u) * (1 - v) + (a[g + gw] * (1 - u) + a[g + gw + 1] * u) * v
            var r = red[i] + spill(glow[0]) * 0.8f; var gr = green[i] + spill(glow[1]) * 0.8f; var b = blue[i] + spill(glow[2]) * 0.8f
            val ds = hypot(x - discX, y - discY) / focal
            val veil = exp(-ds * 4.2f) * 0.20f * sunHere
            r += sky.sun.r * veil; gr += sky.sun.g * veil; b += sky.sun.b * veil
            if (lampOn > 0) { val q = hypot(x - lx0, y - ly0) / focal; val k = lampOn * (exp(-q * 16) * 0.35f + exp(-q * 4.5f) * 0.09f); r += k; gr += k * 0.7f; b += k * 0.36f }
            val ex = (x - cx) / w; val ey = (y - h * 0.52f) / h
            val dim = 1 - 0.55f * (ex * ex + ey * ey)
            val grain = (hash(x + 311, y + 97) - 0.5f) * 5.5f
            out[i] = (0xFF shl 24) or (tone(r * dim, grain) shl 16) or (tone(gr * dim, grain) shl 8) or tone(b * dim, grain)
        }
        return out
    }

    private fun tone(v: Float, grain: Float): Int {
        // Straight up to 0.6, then a soft shoulder, so that white is never a hole.
        val s = if (v < 0.6f) v else 0.6f + 0.4f * (1 - exp(-(v - 0.6f) / 0.55f))
        return (CURVE[(s.coerceIn(0f, 1f) * 4095).toInt()] + grain).toInt().coerceIn(0, 255)
    }

    private fun blur(a: FloatArray, gw: Int, gh: Int) {
        val t = FloatArray(a.size)
        for (y in 0 until gh) for (x in 0 until gw) t[y * gw + x] = (a[y * gw + max(0, x - 1)] + 2 * a[y * gw + x] + a[y * gw + min(gw - 1, x + 1)]) / 4
        for (y in 0 until gh) for (x in 0 until gw) a[y * gw + x] = (t[max(0, y - 1) * gw + x] + 2 * t[y * gw + x] + t[min(gh - 1, y + 1) * gw + x]) / 4
    }

    // ---- Brushes

    private fun set(i: Int, c: Lit) { red[i] = c.r; green[i] = c.g; blue[i] = c.b }
    private fun mix(i: Int, c: Lit, a: Float) { red[i] += (c.r - red[i]) * a; green[i] += (c.g - green[i]) * a; blue[i] += (c.b - blue[i]) * a }

    /** A line that can get thinner. Gives for each pixel: place across it (-1 to 1), along it (0 to 1), and how much of it is covered. */
    private inline fun stroke(x0: Float, y0: Float, r0: Float, x1: Float, y1: Float, r1: Float, put: (Int, Float, Float, Float) -> Unit) {
        val dx = x1 - x0; val dy = y1 - y0
        val q = max(1e-4f, dx * dx + dy * dy); val length = sqrt(q)
        val most = max(r0, r1) + 1
        val steep = abs(dy) >= abs(dx)
        val span = most * length / max(abs(dx), abs(dy)).coerceAtLeast(1e-3f)
        val from = if (steep) min(y0, y1) else min(x0, x1); val until = if (steep) max(y0, y1) else max(x0, x1)
        for (m in max(0, (from - most).toInt())..min(if (steep) h - 1 else w - 1, (until + most).toInt())) {
            val at = m + 0.5f
            val mid = if (steep) x0 + dx * ((at - y0) / dy.nonZero()).coerceIn(0f, 1f) else y0 + dy * ((at - x0) / dx.nonZero()).coerceIn(0f, 1f)
            for (n in max(0, (mid - span).toInt())..min(if (steep) w - 1 else h - 1, (mid + span).toInt())) {
                val x = if (steep) n + 0.5f else at; val y = if (steep) at else n + 0.5f
                val u = (((x - x0) * dx + (y - y0) * dy) / q).coerceIn(0f, 1f)
                val r = r0 + (r1 - r0) * u
                val d = hypot(x - x0 - dx * u, y - y0 - dy * u)
                val a = (r + 0.5f - d).coerceIn(0f, 1f)
                if (a > 0) put(if (steep) m * w + n else n * w + m, (((x - x0) * -dy + (y - y0) * dx) / length / r).coerceIn(-1f, 1f), u, a)
            }
        }
    }

    private fun Float.nonZero() = if (abs(this) < 1e-3f) 1e-3f else this

    /** One touch of a brush: an oval, turned by [angle]. */
    private fun dab(x: Float, y: Float, rx: Float, ry: Float, angle: Float, c: Lit, alpha: Float) {
        val most = max(rx, ry) + 0.7f
        if (x + most < 0 || y + most < 0 || x - most > w || y - most > h) return
        val co = cos(angle); val si = sin(angle); val soft = min(rx, ry)
        for (py in max(0, (y - most).toInt())..min(h - 1, (y + most).toInt())) for (px in max(0, (x - most).toInt())..min(w - 1, (x + most).toInt())) {
            val ax = px + 0.5f - x; val ay = py + 0.5f - y
            val u = (ax * co + ay * si) / rx; val v = (ay * co - ax * si) / ry
            val a = ((1 - sqrt(u * u + v * v)) * soft + 0.5f).coerceIn(0f, 1f)
            if (a > 0) mix(py * w + px, c, a * alpha)
        }
    }

    private class Rnd(seed: Int) {
        private var s = seed * -1640531527 xor 0x5bd1e995
        fun next(): Float { s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5); return (s ushr 8) / 16777216f }
    }

    private companion object {
        const val RAD = (PI / 180).toFloat()
        const val EYE = 1.55f
        /** Nothing nearer to the eye than this is drawn. */
        const val CLOSE = 1.6f
        const val TREE_X = -2.75f
        const val TREE_Z = 8.8f
        const val BENCH_X = -3.0f
        const val BENCH_Z = 6.7f
        val CURVE = FloatArray(4096) { val v = (it / 4095f).pow(1 / 2.2f); 255 * (v + 0.32f * (step(0f, 1f, v) - v)) }

        /** The tree by the bench, the other trees, the bushes. */
        val LEAVES = mapOf(
            YearSeason.SPRING to listOf(intArrayOf(0xF6CBD9, 0xFCE6EC, 0xEFA9C2, 0xF9D8E2), intArrayOf(0xA8C95A, 0xBFD86E, 0x86B048), intArrayOf(0x7FA650, 0x98BC5C, 0x6A9148)),
            YearSeason.SUMMER to listOf(intArrayOf(0x6A9A3A, 0x86B24A, 0x4F7F34, 0x7AA640), intArrayOf(0x5F8E3C, 0x78A548, 0x477534), intArrayOf(0x527F38, 0x6A9644, 0x42702F)),
            YearSeason.AUTUMN to listOf(intArrayOf(0xE8892A, 0xF2AE3A, 0xD0561F, 0xE06F24), intArrayOf(0xF0BE40, 0xE6A132, 0xD9CC55), intArrayOf(0xB8702E, 0x9C8A3E, 0xC98F38)),
            YearSeason.WINTER to emptyList(),
        )

        fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        fun near(x: Float, m: Float) = abs(x / m - floor(x / m + 0.5f)) * m
        fun hash(x: Int, y: Int): Float {
            var n = x * 374761393 + y * 668265263
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xFFFFFF) / 16777216f
        }
        fun noise(x: Float, y: Float, seed: Int): Float {
            val fx = floor(x); val fy = floor(y); val ix = fx.toInt() + seed * 1013; val iy = fy.toInt()
            var u = x - fx; var v = y - fy
            u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v)
            val a = hash(ix, iy); val b = hash(ix + 1, iy); val c = hash(ix, iy + 1); val d = hash(ix + 1, iy + 1)
            return a + (b - a) * u + (c - a + (a - b - c + d) * u) * v
        }
    }
}
