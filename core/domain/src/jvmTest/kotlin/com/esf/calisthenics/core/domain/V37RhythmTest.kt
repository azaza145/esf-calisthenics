package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.challenge.BeatGrade
import com.esf.calisthenics.core.domain.challenge.CountTrust
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.PocketCounter
import com.esf.calisthenics.core.domain.challenge.PocketCue
import com.esf.calisthenics.core.domain.challenge.PocketMove
import com.esf.calisthenics.core.domain.challenge.PocketPhase
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.PoseReplay
import com.esf.calisthenics.core.domain.challenge.PoseReplayScript
import com.esf.calisthenics.core.domain.challenge.PoseRhythmCounter
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.challenge.RepEvent
import com.esf.calisthenics.core.domain.challenge.RhythmCounter
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.SetPace
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.training.EnergyUsed
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Exercise
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Counting by rhythm, over the whole library: the body of the app does each movement with a phone on its thigh or in front of the camera.
 * That finds what can't work. That it works on people was checked on recordings that are not in this repository: docs/POCKET_COUNTING.md.
 */
class V37RhythmTest {
    private val poser = V37RhythmTest::class.java.getResourceAsStream("/skeletons/real_male.txt")!!.bufferedReader().readText().trim().lines().map { it.split("|") }.let { lines ->
        fun matrix(l: List<String>) = l[2].split(",").map { it.toFloat() }.toFloatArray()
        val joints = lines.drop(1)
        HumanPoser(joints.map { it[0] }, joints.map { it[1].toInt() }.toIntArray(), joints.map(::matrix), matrix(lines[0]))
    }

    /** The way of a phone in a front pocket through one loop of the 3D movement: where the thigh is and how it is turned, 100 times a second. */
    private class Way(m: MoveMotion, p: HumanPoser, leg: String) {
        val n = m.loopMillis / 10
        val pos = Array(n) { DoubleArray(3) }
        val rot = Array(n) { DoubleArray(9) }

        init {
            val thigh = p.indexOf("thigh_$leg")
            val calf = p.indexOf("calf_$leg")
            for (i in 0 until n) {
                val f = m.at(i * 10)
                val a = Mat4.translation(f.world[thigh]) + f.offset
                val b = Mat4.translation(f.world[calf]) + f.offset
                val w = f.world[thigh]
                val from = listOf(a.x + m.travelled(i * 10), a.y, a.z)
                val to = listOf(b.x + m.travelled(i * 10), b.y, b.z)
                for (k in 0..2) {
                    pos[i][k] = (from[k] + (to[k] - from[k]) * 0.35f).toDouble()
                    val s = sqrt((0..2).sumOf { (w[k * 4 + it] * w[k * 4 + it]).toDouble() })
                    for (r in 0..2) rot[i][k * 3 + r] = w[k * 4 + r] / s
                }
            }
        }
    }

    /** What the phone feels: the time to pocket it, [loops] loops at the pace of a person who tires, then rest. It lies in the pocket at any angle. */
    private fun feel(w: Way, loops: Int, seed: Int, pace: Double): List<Pair<Long, DoubleArray>> {
        val rnd = Random(seed)
        fun any(a: Double, b: Double) = a + (b - a) * rnd.nextDouble()
        val at = mutableListOf<Double>()
        val shake = mutableListOf<Double>()
        repeat(680) { at += 0.0; shake += if (it < 500) 8.0 else 1.0 }
        repeat(loops) { k ->
            val length = (w.n * pace * any(0.85, 1.2) * (1 + 0.35 * k * k / (loops * loops))).toInt()
            for (i in 0 until length) { at += k + i.toDouble() / length; shake += 1.0 }
            repeat(any(0.0, 50.0).toInt()) { at += k + 1.0; shake += 1.0 }
        }
        repeat(1200) { at += loops.toDouble(); shake += 1.0 }
        fun place(u: Double, k: Int): Double {
            val x = (u - floor(u)) * w.n
            val i = x.toInt().coerceAtMost(w.n - 1)
            return w.pos[i][k] * (1 - x + i) + w.pos[(i + 1) % w.n][k] * (x - i)
        }
        // Flesh and cloth: 90 ms, twice.
        fun soft(x: DoubleArray): DoubleArray {
            val sum = DoubleArray(x.size + 1)
            for (i in x.indices) sum[i + 1] = sum[i] + x[i]
            return DoubleArray(x.size) { val a = max(0, it - 4); val b = min(x.size, it + 5); (sum[b] - sum[a]) / (b - a) }
        }
        val pos = (0..2).map { k -> soft(soft(DoubleArray(at.size) { place(at[it], k) })) }
        val lies = turned(rnd)
        val off = DoubleArray(3) { any(-0.15, 0.15) }
        val noise = DoubleArray(3)
        return at.indices.step(2).map { i ->
            val acc = DoubleArray(3) { k -> if (i in 1 until at.size - 1) ((pos[k][i + 1] - 2 * pos[k][i] + pos[k][i - 1]) * 10_000).coerceIn(-25.0, 25.0) else 0.0 }
            acc[1] += 9.81
            val r = w.rot[((at[i] - floor(at[i])) * w.n).toInt().coerceAtMost(w.n - 1)]
            val v = DoubleArray(3) { k -> (0..2).sumOf { r[k * 3 + it] * acc[it] } }
            for (k in 0..2) { noise[k] = 0.7 * noise[k] + 0.7 * any(-0.3, 0.3) * shake[i]; v[k] += off[k] + noise[k] }
            i * 10L to DoubleArray(3) { k -> (0..2).sumOf { lies[k * 3 + it] * v[it] } }
        }
    }

    private fun turned(r: Random): DoubleArray {
        var a: List<Double>
        do { a = List(4) { r.nextDouble() * 2 - 1 } } while (a.sumOf { it * it } !in 0.01..1.0)
        val s = sqrt(a.sumOf { it * it })
        val (w, x, y, z) = a.map { it / s }
        return doubleArrayOf(
            1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w), 2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
            2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y),
        )
    }

    private fun library(mode: (Exercise) -> Boolean) = ExerciseCatalog.builtIn.filter(mode)

    @Test fun `in the pocket, every exercise that is offered is counted right within one`() {
        val offered = library { WorkoutCounting.plan(it).rule.pocket == PocketMove.RHYTHM && SensorMode.POCKET in WorkoutCounting.plan(it).modes }
        assertTrue("${offered.size}", offered.size >= 40)
        val wrong = offered.filter { it.id != "jumping_jack" }.parallelStream().map { x ->
            val motion = MoveMotion.of(x.id, poser) ?: return@map "${x.id}: no movement"
            val per = WorkoutCounting.plan(x).perCycle
            val perLoop = motion.loopMillis / MoveGuides.of(x.id)!!.loopMillis * per
            val ways = listOf("r", "l").map { Way(motion, poser, it) }
            val counts = (0 until 16).map { s ->
                val c = PocketCounter(PocketMove.RHYTHM, 600, idleEndMs = 10_000, perCycle = per)
                feel(ways[s % 2], max(1, 8 / perLoop), s, listOf(0.7, 0.85, 1.0, 1.3)[s / 2 % 4]).forEach { (t, a) -> c.feed(a[0], a[1], a[2], t) }
                c.stop()
                c.reps
            }
            val reps = max(1, 8 / perLoop) * perLoop
            if (counts.count { abs(it - reps) <= per } >= 15) "" else "${x.id}: $counts for $reps"
        }.toList().filter { it.isNotEmpty() }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun `the camera counts any movement it is offered for`() {
        val offered = library { WorkoutCounting.plan(it).pose == PoseExercise.ANY }
        assertTrue("${offered.size}", offered.size >= 130)
        val wrong = offered.filter { it.id != "jumping_jack" }.parallelStream().map { x ->
            val g = MoveGuides.of(x.id) ?: return@map ""
            if (FlowReplay.landmarks(g, 0) == null) return@map "${x.id}: no body"
            val per = WorkoutCounting.plan(x).perCycle
            val counts = (0 until 12).map { s ->
                val rnd = Random(s)
                val c = PoseRhythmCounter(per)
                val smoother = PoseSmoother()
                var t = 0L
                fun show(ms: Long) {
                    val seen = FlowReplay.landmarks(g, ms)!!.map { if (it.visibility == 0.0) it else Landmark(it.x + rnd.nextDouble(-0.006, 0.006), it.y + rnd.nextDouble(-0.006, 0.006), it.visibility) }
                    c.feed(smoother.smooth(seen, t), t); t += 40
                }
                repeat(75) { show(0) }
                repeat(8 / per) {
                    val pace = listOf(0.8, 1.0, 1.3)[s % 3] * rnd.nextDouble(0.85, 1.2)
                    for (i in 0 until (g.loopMillis * pace / 40).toInt()) show((i * 40 / pace).toLong())
                    repeat(rnd.nextInt(8)) { show(0) }
                }
                repeat(75) { show(0) }
                c.take(c.whole()())
                c.reps
            }
            if (counts.count { abs(it - 8) <= per } >= 11) "" else "${x.id}: $counts"
        }.toList().filter { it.isNotEmpty() }
        assertEquals("", wrong.joinToString("\n"))
    }

    /** A wave with a phone that lies at an angle, every rep a little different. */
    private fun wave(reps: Int, period: Double = 2.0, size: Double = 2.0, seed: Int = 1): List<Pair<Long, DoubleArray>> {
        val rnd = Random(seed)
        val at = mutableListOf<Double>()
        repeat(350) { at += 0.0 }
        repeat(reps) { val n = (50 * period * rnd.nextDouble(0.9, 1.1)).toInt(); for (i in 0 until n) at += size * (1 - kotlin.math.cos(2 * PI * i / n)) / 2 }
        repeat(700) { at += 0.0 }
        return at.mapIndexed { i, v -> i * 20L to DoubleArray(3) { k -> listOf(6.0, 7.0, 3.0)[k] + v * listOf(0.8, -0.5, 0.2)[k] + rnd.nextDouble(-0.1, 0.1) } }
    }

    private fun set(signal: List<Pair<Long, DoubleArray>>, cap: Int? = null): Pair<PocketCounter, List<PocketCue>> {
        val c = PocketCounter(PocketMove.RHYTHM, 600, cap = cap, idleEndMs = 10_000)
        return c to signal.mapNotNull { (t, a) -> c.feed(a[0], a[1], a[2], t) }
    }

    @Test fun `the set starts with a buzz, beeps as it counts and ends by itself`() {
        val (c, cues) = set(wave(10))
        assertEquals(10, c.reps)
        assertEquals(PocketPhase.DONE, c.phase)
        assertEquals(CountTrust.CLOSE, c.trust)
        assertEquals(PocketCue.READY, cues.first())
        assertEquals(PocketCue.DONE, cues.last())
        assertTrue("$cues", PocketCue.REP in cues)
        val (short, end) = set(wave(20), cap = 8)
        assertTrue(short.capReached)
        assertEquals(PocketCue.DONE, end.last())
        assertTrue("${short.reps}", short.reps in 8..9)
    }

    @Test fun `the replayed athlete is counted while the set goes on, like a real one`() {
        val c = PoseRhythmCounter()
        val smoother = PoseSmoother()
        var t = 0L
        var seenEarly = 0
        while (true) {
            c.feed(smoother.smooth(PoseReplay.frame(PoseReplayScript.CLEAN, t) ?: break, t), t)
            c.work(t)?.let { c.take(it()) }
            if (t < 9_000) seenEarly = c.reps
            t += PoseReplay.FRAME_MS
        }
        assertTrue("$seenEarly", seenEarly in 2..4)
        c.take(c.whole()())
        assertEquals(5, c.reps)
        assertEquals(CountTrust.CLOSE, c.trust)
    }

    @Test fun `a phone at rest counts nothing and says that it is not sure`() {
        val (c, _) = set(wave(0) + wave(0).map { (t, a) -> t + 21_000 to a })
        assertEquals(0, c.reps)
        assertEquals("no signal is not a result", PocketPhase.COUNTING, c.phase)
        assertEquals(CountTrust.CHECK, c.trust)
        assertNull(RhythmCounter().read())
    }

    @Test fun `movements that never come back the same are no reps`() {
        val rnd = Random(3)
        val c = RhythmCounter()
        var v = 0.0
        for (i in 0 until 1500) { v = 0.95 * v + rnd.nextDouble(-0.5, 0.5); c.feed(v, 9.8 + v / 2, rnd.nextDouble(-0.3, 0.3), i * 20L) }
        assertTrue((c.read()?.likeness ?: 0.0) < 0.5)
    }

    @Test fun `another number of readings a second gives the same count`() {
        listOf(5L, 20L, 33L, 60L).forEach { step ->
            val c = RhythmCounter()
            var t = 0L
            while (t < 30_000) { val s = if (t in 4_000..24_000) sin(2 * PI * t / 2000.0) else 0.0; c.feed(2 * s, 9.8 - s, s / 2, t); t += step }
            assertEquals("every $step ms", 10, c.read()!!.cycles)
        }
    }

    @Test fun `the energy of a workout is a range, and needs a weight`() {
        assertEquals(EnergyUsed(130, 210), EnergyUsed.of(70.0, 1800, 6))
        assertEquals(EnergyUsed(130, 260), EnergyUsed.of(70.0, 1800, null))
        assertNull(EnergyUsed.of(null, 1800, 6))
        assertNull(EnergyUsed.of(70.0, 120, 6))
        assertEquals("left open over night", EnergyUsed.of(70.0, 7200, 9), EnergyUsed.of(70.0, 40_000, 9))
    }

    @Test fun `the pace of a set, and how much it slowed`() {
        fun reps(gaps: List<Long>) = gaps.runningFold(1_000L) { a, b -> a + b }.map { RepEvent(it, BeatGrade.GOOD, true) }
        assertEquals("2.0 s a rep, steady", SetPace.of(reps(List(9) { 2_000L }))!!.text)
        assertEquals("2.2 s a rep, 50% slower at the end", SetPace.of(reps(listOf(2_000, 2_000, 2_000, 2_200, 2_200, 2_200, 3_000, 3_000, 3_000)))!!.text)
        assertNull("three reps have no pace", SetPace.of(reps(listOf(2_000, 2_000))))
    }
}
