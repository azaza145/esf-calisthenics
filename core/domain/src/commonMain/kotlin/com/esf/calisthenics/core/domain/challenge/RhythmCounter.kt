package com.esf.calisthenics.core.domain.challenge

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * What a set felt like as a whole. [cycles]: how often the same movement came back. [periodMs]: the usual time of one.
 * [likeness]: how much one is like the next, 0 to 1. [size]: how much moved, in m/s² for the pocket and in body lengths for the camera. [peaksMs]: when each one was.
 */
class Rhythm(val cycles: Int, val periodMs: Long, val likeness: Double, val size: Double, val peaksMs: List<Long>)

/**
 * Counts a movement that a phone in the pocket feels too weakly to judge rep by rep: in a push-up the hips turn by 10 to 20 degrees only.
 * What gives it away is that it comes back. So the whole recording is looked at, not the last second: which time between two
 * reps explains it best, in which direction the phone moves, and how many times it does so without a hole.
 *
 * The count is only sure when the set is over. Every threshold here was set on recordings of real people (docs/POCKET_COUNTING.md).
 *
 * [stepMs]: the time between two rows. A camera gives fewer pictures than a sensor readings, and a body moves too slowly to need more.
 */
class RhythmCounter(private val stepMs: Long = 20) {
    /** One row every [stepMs]: for the pocket x, y, z and the size of the acceleration, for the camera where every joint is. */
    private val rows = ArrayList<FloatArray>()
    private var startedAt = 0L
    private var last: FloatArray? = null
    private var lastAt = 0L

    /** One reading of the accelerometer, in m/s², at [t] ms. */
    fun feed(x: Double, y: Double, z: Double, t: Long) = feed(floatArrayOf(x.toFloat(), y.toFloat(), z.toFloat(), sqrt(x * x + y * y + z * z).toFloat()), t)

    /** One reading, always with the same number of values. Phones give 50 to 200 a second and cameras 10 to 30, never quite evenly. */
    fun feed(now: FloatArray, t: Long) {
        val before = last
        if (before == null) { startedAt = t; rows += now } else {
            if (t <= lastAt) return
            while (rows.size < MOST_ROWS) {
                val at = startedAt + rows.size * stepMs
                if (at > t) break
                val k = ((at - lastAt).toFloat() / (t - lastAt)).coerceIn(0f, 1f)
                rows += FloatArray(now.size) { before[it] + (now[it] - before[it]) * k }
            }
        }
        last = now; lastAt = t
    }

    private fun steps(ms: Int) = (ms / stepMs).toInt()

    /** The set so far, or null when nothing in it comes back. */
    fun read(): Rhythm? = reading()()

    /** The same for a long set, to be worked out on another thread while the readings go on. */
    fun reading(): () -> Rhythm? {
        val now = rows.toTypedArray()
        return { solve(now) }
    }

    private fun solve(rows: Array<FloatArray>): Rhythm? {
        val n = rows.size
        val wide = rows.firstOrNull()?.size ?: return null
        val window = min(steps(WINDOW_MS), n / 2)
        val stride = steps(STRIDE_MS)
        val shortest = (SHORTEST_MS / stepMs).toInt()
        val longest = min((LONGEST_MS / stepMs).toInt() - 1, n - window - stride - 1)
        if (longest <= shortest + 2) return null

        // Without gravity and slow drifts, and with every knock cut down to twice the usual size.
        val soft = mean(rows, steps(SOFT_MS))
        val slow = mean(soft, steps(DRIFT_MS))
        for (i in 0 until n) for (c in 0 until wide) soft[i][c] -= slow[i][c]
        val sizes = FloatArray(n) { i -> length(soft[i]) }
        val most = 2 * sizes.sortedArray()[n / 2] + 1e-6f
        for (i in 0 until n) if (sizes[i] > most) { val k = most / sizes[i]; for (c in 0 until wide) soft[i][c] *= k }

        // How like itself the movement is, one lag later, in every stretch of the recording.
        val power = DoubleArray(n + 1)
        for (i in 0 until n) power[i + 1] = power[i] + dot(soft[i], soft[i])
        val curves = Array(longest - shortest + 1) { k ->
            val lag = shortest + k
            val both = DoubleArray(n - lag + 1)
            for (i in 0 until n - lag) both[i + 1] = both[i] + dot(soft[i], soft[i + lag])
            DoubleArray(max(0, (n - window - lag + stride - 1) / stride)) { w ->
                val s = w * stride
                (both[s + window] - both[s]) / (0.5 * (power[s + window] - power[s] + power[s + window + lag] - power[s + lag]) + 1e-9)
            }
        }
        val whole = DoubleArray(curves.size) { k -> curves[k].takeIf { it.isNotEmpty() }?.let { upperQuarter(it) } ?: -1.0 }
        val tops = (1 until whole.size - 1).filter { whole[it] > 0 && whole[it] >= whole[it - 1] && whole[it] >= whole[it + 1] }
        val best = tops.maxOfOrNull { whole[it] } ?: return null
        // Two reps are as like the next two as one is like the next: the shortest of the good answers is one rep.
        val chosen = tops.first { whole[it] >= FIRST * best }
        val period = shortest + chosen

        // Where in the recording that rhythm holds.
        val curve = curves[chosen]
        val good = curve.indices.filter { curve[it] > max(LEAST_LIKENESS, 0.6 * curve.max()) }
        if (good.isEmpty()) return null
        val from = good.first() * stride
        val to = min(n, good.last() * stride + window + period)

        // Along the direction the phone moves in most, each cycle has one top and one bottom.
        val way = direction(soft, from, to)
        val line = Array(n) { i -> floatArrayOf((0 until wide).fold(0f) { s, c -> s + soft[i][c] * way[c] }) }
        val wave = mean(mean(line, period / 5), period / 5)
        val height = FloatArray(to - from) { abs(wave[from + it][0]) }.sortedArray()[((to - from - 1) * 0.8).toInt()]
        val up = chain(FloatArray(n) { wave[it][0] }, period, CUT * height, from, to)
        val low = chain(FloatArray(n) { -wave[it][0] }, period, CUT * height, from, to)
        val peaks = alike(soft, if (up.size <= low.size) up else low, period)
        if (peaks.isEmpty()) return null
        return Rhythm(peaks.size, period * stepMs, best, height.toDouble(), peaks.map { startedAt + it * stepMs })
    }

    /** The longest row of tops, at most [HOLE] cycles apart, that touches the stretch where the rhythm holds. */
    private fun chain(y: FloatArray, period: Int, least: Float, from: Int, to: Int): List<Int> {
        val n = y.size
        val tops = (0 until n).filter { y[it] >= least && (it == 0 || y[it] >= y[it - 1]) && (it == n - 1 || y[it] >= y[it + 1]) }
        val kept = mutableListOf<Int>()
        for (i in tops.sortedByDescending { y[it] }) if (kept.all { abs(it - i) >= 0.6 * period }) kept += i
        val rows = mutableListOf<MutableList<Int>>()
        for (i in kept.sorted()) {
            val row = rows.lastOrNull()
            if (row != null && i - row.last() <= HOLE * period) row += i else rows += mutableListOf(i)
        }
        return rows.filter { it.first() < to && it.last() > from }.maxByOrNull { it.size }.orEmpty()
    }

    /** Getting into place and getting up again also move the phone. They don't look like the reps between them, so they are taken off both ends. */
    private fun alike(x: Array<FloatArray>, peaks: List<Int>, period: Int): List<Int> {
        if (peaks.size < 4) return peaks
        val half = period / 2
        val wide = x[0].size
        val none = FloatArray(wide)
        fun row(i: Int) = x.getOrNull(i) ?: none
        val inner = peaks.subList(1, peaks.size - 1)
        val usual = Array(2 * half + 1) { k -> FloatArray(wide) { c -> inner.fold(0f) { s, p -> s + row(p + k - half)[c] } / inner.size } }
        val weight = sqrt(usual.sumOf { dot(it, it) })
        val same = peaks.map { p ->
            var both = 0.0; var own = 0.0
            for (k in usual.indices) { val r = row(p + k - half); both += dot(r, usual[k]); own += dot(r, r) }
            both / (sqrt(own) * weight + 1e-9)
        }
        val least = SAME * same.sorted()[same.size / 2]
        val first = same.indexOfFirst { it >= least }; val last = same.indexOfLast { it >= least }
        return peaks.subList(first, last + 1)
    }

    private fun direction(x: Array<FloatArray>, from: Int, to: Int): FloatArray {
        val wide = x[0].size
        val m = Array(wide) { a -> DoubleArray(wide) { b -> (from until to).sumOf { (x[it][a] * x[it][b]).toDouble() } } }
        var v = m.maxByOrNull { row -> row.sumOf { it * it } }!!.copyOf()
        repeat(60) {
            val w = DoubleArray(wide) { a -> (0 until wide).sumOf { m[a][it] * v[it] } }
            val s = sqrt(w.sumOf { it * it }) + 1e-12
            v = DoubleArray(wide) { w[it] / s }
        }
        return FloatArray(wide) { v[it].toFloat() }
    }

    private fun dot(a: FloatArray, b: FloatArray): Double { var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s.toDouble() }
    private fun length(a: FloatArray) = sqrt(dot(a, a)).toFloat()

    private fun upperQuarter(x: DoubleArray): Double {
        val s = x.sortedArray(); val at = 0.75 * (s.size - 1); val i = at.toInt()
        return s[i] + (at - i) * (s[min(i + 1, s.size - 1)] - s[i])
    }

    /** Each row becomes the mean of the [width] rows around it. */
    private fun mean(x: Array<FloatArray>, width: Int): Array<FloatArray> {
        val n = x.size; val c = x[0].size; val half = max(1, width) / 2
        val sum = Array(c) { k -> DoubleArray(n + 1).also { s -> for (i in 0 until n) s[i + 1] = s[i] + x[i][k] } }
        return Array(n) { i ->
            val a = max(0, i - half); val b = min(n, i + half + 1)
            FloatArray(c) { k -> ((sum[k][b] - sum[k][a]) / (b - a)).toFloat() }
        }
    }

    private companion object {
        const val SHORTEST_MS = 600L
        /** Legs that take turns make one cycle out of two reps, so this is long for one. */
        const val LONGEST_MS = 8_000L
        /** Eight seconds: two reps or more. */
        const val WINDOW_MS = 8_000
        const val STRIDE_MS = 500
        const val DRIFT_MS = 3_000
        const val SOFT_MS = 100
        const val FIRST = 0.85
        const val LEAST_LIKENESS = 0.2
        const val CUT = 0.4f
        const val HOLE = 1.9
        const val SAME = 0.55
        /** Ten minutes at 50 a second. A longer set keeps what it had. */
        const val MOST_ROWS = 30_000
    }
}
