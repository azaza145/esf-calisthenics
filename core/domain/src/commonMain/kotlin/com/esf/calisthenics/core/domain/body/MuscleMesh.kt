package com.esf.calisthenics.core.domain.body

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The 3D body of the muscle atlas, as tools/anatomy/pack.py writes it. Metres, y up, the front looks toward +z and the
 * person's left side is +x. The points stay packed in [bytes]: the graphics chip reads them from there as they are.
 */
class MuscleMesh private constructor(
    val bytes: ByteArray,
    val parts: List<Part>,
    /** Where the points and the triangles begin in [bytes]. */
    val pointsAt: Int, val trianglesAt: Int,
    val low: FloatArray, val size: Float,
) {
    /** One muscle, both sides of the body together. [id] starts with ~ for what is no muscle: tendons, bones, eyes. */
    class Part(val id: String, /** 1 lies on top, 3 is deepest, 0 always shows. */ val layer: Int, val index: Int, val firstPoint: Int, val points: Int, val firstTriangle: Int, val triangles: Int, /** The side it is seen best from. */ val yaw: Float, val pitch: Float) {
        val muscle: Boolean get() = id[0] != '~'
    }

    private val byId = parts.associateBy { it.id }
    fun part(id: String): Part? = byId[id]

    val points: Int get() = (trianglesAt - pointsAt) / STRIDE
    val triangles: Int get() = (bytes.size - trianglesAt) / 6

    private fun u16(at: Int): Int = (bytes[at].toInt() and 255) or ((bytes[at + 1].toInt() and 255) shl 8)

    /** Coordinate [axis] of point [i] of a part. */
    private fun at(p: Part, i: Int, axis: Int): Float = low[axis] + u16(pointsAt + (p.firstPoint + i) * STRIDE + axis * 2) / 65535f * size

    /** The box around each part: low x, y, z, high x, y, z. */
    private val boxes: List<FloatArray> = parts.map { p ->
        val b = floatArrayOf(9f, 9f, 9f, -9f, -9f, -9f)
        for (i in 0 until p.points) for (a in 0..2) { val v = at(p, i, a); b[a] = min(b[a], v); b[a + 3] = max(b[a + 3], v) }
        b
    }

    /** Where to look from to see one muscle well. */
    class Frame(val center: FloatArray, val radius: Float, val yaw: Float, val pitch: Float)

    /**
     * A muscle in the middle of the body is shown whole. Of one that lies apart on each side, the person's right one is
     * shown. The best side to see it from was worked out beforehand (tools/anatomy/pack.py).
     */
    fun frame(id: String): Frame? {
        val p = byId[id] ?: return null
        val apart = (0 until p.points).none { abs(at(p, it, 0)) < 0.012f }
        val lo = floatArrayOf(9f, 9f, 9f); val hi = floatArrayOf(-9f, -9f, -9f)
        for (i in 0 until p.points) {
            if (apart && at(p, i, 0) > 0) continue
            for (a in 0..2) { val v = at(p, i, a); lo[a] = min(lo[a], v); hi[a] = max(hi[a], v) }
        }
        return Frame(
            FloatArray(3) { (lo[it] + hi[it]) / 2 },
            sqrt((0..2).sumOf { ((hi[it] - lo[it]) / 2).toDouble().let { d -> d * d } }).toFloat(),
            p.yaw, p.pitch,
        )
    }

    /** The part under a ray, among [shown]. */
    fun hit(from: FloatArray, dir: FloatArray, shown: (Part) -> Boolean): Part? {
        var best = Float.MAX_VALUE
        var found: Part? = null
        val a = FloatArray(3); val b = FloatArray(3); val c = FloatArray(3)
        for (p in parts) {
            if (!shown(p) || !crosses(boxes[p.index], from, dir)) continue
            for (t in 0 until p.triangles) {
                val i = trianglesAt + (p.firstTriangle + t) * 6
                for (k in 0..2) { a[k] = at(p, u16(i), k); b[k] = at(p, u16(i + 2), k); c[k] = at(p, u16(i + 4), k) }
                val d = distance(from, dir, a, b, c)
                if (d < best) { best = d; found = p }
            }
        }
        return found
    }

    private fun crosses(box: FloatArray, from: FloatArray, dir: FloatArray): Boolean {
        var near = 0f; var far = Float.MAX_VALUE
        for (k in 0..2) {
            if (abs(dir[k]) < 1e-7f) { if (from[k] < box[k] || from[k] > box[k + 3]) return false else continue }
            val x = (box[k] - from[k]) / dir[k]; val y = (box[k + 3] - from[k]) / dir[k]
            near = max(near, min(x, y)); far = min(far, max(x, y))
        }
        return near <= far
    }

    /** Möller and Trumbore: how far along the ray it meets the triangle. */
    private fun distance(o: FloatArray, d: FloatArray, a: FloatArray, b: FloatArray, c: FloatArray): Float {
        val e1x = b[0] - a[0]; val e1y = b[1] - a[1]; val e1z = b[2] - a[2]
        val e2x = c[0] - a[0]; val e2y = c[1] - a[1]; val e2z = c[2] - a[2]
        val px = d[1] * e2z - d[2] * e2y; val py = d[2] * e2x - d[0] * e2z; val pz = d[0] * e2y - d[1] * e2x
        val det = e1x * px + e1y * py + e1z * pz
        if (abs(det) < 1e-12f) return Float.MAX_VALUE
        val tx = o[0] - a[0]; val ty = o[1] - a[1]; val tz = o[2] - a[2]
        val u = (tx * px + ty * py + tz * pz) / det
        if (u < 0 || u > 1) return Float.MAX_VALUE
        val qx = ty * e1z - tz * e1y; val qy = tz * e1x - tx * e1z; val qz = tx * e1y - ty * e1x
        val v = (d[0] * qx + d[1] * qy + d[2] * qz) / det
        if (v < 0 || u + v > 1) return Float.MAX_VALUE
        val t = (e2x * qx + e2y * qy + e2z * qz) / det
        return if (t > 0) t else Float.MAX_VALUE
    }

    companion object {
        /** Bytes of one point: x, y, z (16 bit), light, tendon, normal x, y, z, part, across and along the fibres (16 bit). */
        const val STRIDE = 16
        const val VERSION = 1

        fun read(bytes: ByteArray): MuscleMesh {
            var o = 0
            fun u8() = bytes[o++].toInt() and 255
            fun u16() = u8() or (u8() shl 8)
            fun u32() = u16() or (u16() shl 16)
            fun f32() = Float.fromBits(u32())
            require(bytes.size > 24 && bytes.decodeToString(0, 4) == "ESFM") { "Not a muscle file" }
            o = 4
            require(u16() == VERSION) { "Another version of the muscle file" }
            val count = u16()
            val low = floatArrayOf(f32(), f32(), f32())
            val size = f32()
            var points = 0; var triangles = 0
            val parts = List(count) { i ->
                val l = u8()
                val id = bytes.decodeToString(o, o + l); o += l
                val layer = u8(); val p = u32(); val t = u32()
                Part(id, layer, i, points, p, triangles, t, f32(), f32()).also { points += p; triangles += t }
            }
            require(bytes.size == o + points * STRIDE + triangles * 6) { "The muscle file is cut" }
            return MuscleMesh(bytes, parts, o, o + points * STRIDE, low, size)
        }
    }
}

/** Where the eye is: on a ball around [center]. Angles in radians. [pitch] is above 0 when looking down from above. */
data class Orbit(val yaw: Float = 0f, val pitch: Float = 0.06f, val distance: Float = HOME_DISTANCE, val center: FloatArray = HOME) {
    private val cy get() = cos(yaw); private val sy get() = sin(yaw); private val cp get() = cos(pitch); private val sp get() = sin(pitch)
    private val right get() = floatArrayOf(cy, 0f, -sy)
    private val up get() = floatArrayOf(-sy * sp, cp, -cy * sp)
    private val back get() = floatArrayOf(sy * cp, sp, cy * cp)

    val eye: FloatArray get() = back.let { b -> FloatArray(3) { center[it] + b[it] * distance } }

    /** World to eye directions, column by column. */
    fun turn(): FloatArray { val r = right; val u = up; val b = back; return FloatArray(9) { val c = it / 3; when (it % 3) { 0 -> r[c]; 1 -> u[c]; else -> b[c] } } }

    /** World to screen, column by column, for a picture [aspect] times as wide as high. */
    fun clip(aspect: Float): FloatArray {
        val r = right; val u = up; val b = back; val e = eye
        fun dot(v: FloatArray) = v[0] * e[0] + v[1] * e[1] + v[2] * e[2]
        val f = 1 / tan(FOV / 2); val fx = f / aspect
        val k = -(FAR + NEAR) / (FAR - NEAR); val m = -2 * FAR * NEAR / (FAR - NEAR)
        val out = FloatArray(16)
        for (c in 0..3) {
            val x = if (c < 3) r[c] else -dot(r); val y = if (c < 3) u[c] else -dot(u); val z = if (c < 3) b[c] else -dot(b)
            out[c * 4] = fx * x; out[c * 4 + 1] = f * y; out[c * 4 + 2] = k * z + (if (c == 3) m else 0f); out[c * 4 + 3] = -z
        }
        return out
    }

    /** The direction from the eye through a point of the picture: [x] and [y] from 0 to 1, from the top left. */
    fun ray(x: Float, y: Float, aspect: Float): FloatArray {
        val h = tan(FOV / 2)
        val sx = (2 * x - 1) * h * aspect; val sy = (1 - 2 * y) * h
        val r = right; val u = up; val b = back
        return FloatArray(3) { r[it] * sx + u[it] * sy - b[it] }
    }

    fun turned(dx: Float, dy: Float) = copy(yaw = yaw + dx, pitch = (pitch + dy).coerceIn(-1.35f, 1.35f))

    fun zoomed(by: Float) = copy(distance = (distance / by).coerceIn(0.28f, 4.6f))

    /** Moves the picture under the finger. [dx] and [dy] are shares of its height. */
    fun moved(dx: Float, dy: Float): Orbit {
        val s = 2 * tan(FOV / 2) * distance; val r = right; val u = up
        return copy(center = FloatArray(3) { (center[it] - r[it] * dx * s + u[it] * dy * s).coerceIn(LIMIT[it], LIMIT[it + 3]) })
    }

    /** On the way to [to], the short way around. */
    fun toward(to: Orbit, t: Float): Orbit {
        val turn = (to.yaw - yaw).let { it - 2 * PI.toFloat() * floorHalf(it / (2 * PI.toFloat())) }
        return Orbit(yaw + turn * t, pitch + (to.pitch - pitch) * t, distance + (to.distance - distance) * t, FloatArray(3) { center[it] + (to.center[it] - center[it]) * t })
    }

    override fun equals(other: Any?) = other is Orbit && yaw == other.yaw && pitch == other.pitch && distance == other.distance && center.contentEquals(other.center)
    override fun hashCode() = yaw.hashCode() * 31 + distance.hashCode()

    companion object {
        const val FOV = 0.5f
        private const val NEAR = 0.05f
        private const val FAR = 8f
        const val HOME_DISTANCE = 3.65f
        val HOME = floatArrayOf(0f, 0.83f, 0f)
        private val LIMIT = floatArrayOf(-0.35f, 0f, -0.2f, 0.35f, 1.65f, 0.2f)
        private fun floorHalf(x: Float) = kotlin.math.floor(x + 0.5f)

        /** The whole body in a picture [aspect] times as wide as high. */
        fun whole(aspect: Float, yaw: Float = 0f) = Orbit(yaw = yaw, distance = max(HOME_DISTANCE, 0.72f / (2 * tan(FOV / 2)) / aspect.coerceAtLeast(0.2f) * 1.1f))

        /** Close to one muscle, with some of its neighbours around it. */
        fun on(f: MuscleMesh.Frame, aspect: Float): Orbit =
            Orbit(f.yaw, f.pitch, (f.radius * 1.25f / tan(FOV / 2) / min(1f, aspect)).coerceIn(0.42f, HOME_DISTANCE), f.center)
    }
}
