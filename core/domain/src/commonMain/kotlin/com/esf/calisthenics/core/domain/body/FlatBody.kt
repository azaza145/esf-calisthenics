package com.esf.calisthenics.core.domain.body

/**
 * The body from the front or the back as a flat picture that knows its muscles (tools/anatomy/flat.py). For cards, and for
 * phones that can't draw the 3D body. Each point of [points] is red: how light, green: number of the muscle in [names],
 * blue: how much of the body is in the point.
 */
class FlatBody(val width: Int, val height: Int, private val points: IntArray, private val names: List<String>) {
    init { require(points.size == width * height) }

    private fun name(p: Int): String? = names.getOrNull((p shr 8) and 255)?.takeIf { it[0] != '~' }

    /** The picture with a colour laid over each muscle: red, green, blue and how much of it, 0..1. Alpha, red, green, blue per point. */
    fun paint(tint: (String) -> FloatArray?): IntArray {
        val colours = Array(names.size) { i ->
            val t = names[i].takeIf { it[0] != '~' }?.let(tint)
            FloatArray(3) { c -> if (t == null) FLESH[c] else FLESH[c] + (t[c] * 1.12f - FLESH[c]) * t[3] }
        }
        return IntArray(points.size) { i ->
            val p = points[i]
            val cover = p and 255
            if (cover == 0) 0
            else {
                val light = ((p shr 16) and 255) / 255f
                val c = colours.getOrNull((p shr 8) and 255) ?: BONE
                // Dark places keep a little of their colour.
                var out = cover shl 24
                for (k in 0..2) out = out or ((255 * c[k] * (0.12f + 1.02f * light)).toInt().coerceIn(0, 255) shl (16 - 8 * k))
                out
            }
        }
    }

    /** The muscle at [x], [y] (0..1), or the closest one within the width of a fingertip. */
    fun at(x: Float, y: Float): String? {
        val cx = (x * width).toInt(); val cy = (y * height).toInt()
        for (r in 0..width / 24) for (dy in -r..r) for (dx in -r..r) {
            if (maxOf(dx, -dx, dy, -dy) != r) continue
            val px = cx + dx; val py = cy + dy
            if (px !in 0 until width || py !in 0 until height) continue
            val p = points[py * width + px]
            if (p and 255 > 0) name(p)?.let { return it }
        }
        return null
    }

    private companion object {
        val FLESH = floatArrayOf(0.86f, 0.34f, 0.29f)
        val BONE = floatArrayOf(0.95f, 0.90f, 0.82f)
    }
}
