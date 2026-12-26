package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.PocketCounter
import com.esf.calisthenics.core.domain.challenge.PocketCue
import com.esf.calisthenics.core.domain.challenge.PocketMove
import com.esf.calisthenics.core.domain.challenge.PocketPhase
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.AssessmentTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pocket counting from the tap on Start to the end of the set, with the signal a phone really gives: it lies askew in the pocket,
 * shakes, its sensor is a little off, and before the set it is still in the hand.
 */
class V31PocketCounterTest {

    /** A body drawn over time: height of the hips in metres and angle of the thigh in degrees (0 upright, 90 level). */
    private class Body(seed: Int, private val hz: Int = 50) {
        private val rnd = Random(seed)
        private val height = mutableListOf<Double>()
        private val thigh = mutableListOf<Double>()
        private val shake = mutableListOf<Double>()
        private val t get() = height.size * 1000L / hz
        /** Where the body hangs. */
        var floor = 0.0
        fun between(a: Double, b: Double) = a + (b - a) * rnd.nextDouble()
        /** Goes to [h] and [deg] in [s] seconds, from rest to rest. */
        fun go(s: Double, h: Double = height.lastOrNull() ?: 0.0, deg: Double = thigh.lastOrNull() ?: 0.0, shaking: Double = 1.0) = apply {
            val h0 = height.lastOrNull() ?: 0.0; val d0 = thigh.lastOrNull() ?: 0.0
            val n = (s * hz).toInt().coerceAtLeast(1)
            for (i in 1..n) { val u = i.toDouble() / n; val k = u * u * u * (10 - 15 * u + 6 * u * u); height += h0 + (h - h0) * k; thigh += d0 + (deg - d0) * k; shake += shaking }
        }
        /** Pockets the phone: it turns over in the hand and is pushed in. */
        fun pocketing() = apply { go(1.0, shaking = 4.0); go(1.0, deg = 110.0, shaking = 12.0); go(1.5, deg = 0.0, shaking = 12.0); go(1.6, shaking = 3.0) }
        fun walk(steps: Int) = apply { val h = height.last(); repeat(steps) { go(0.25, h + 0.04, if (it % 2 == 0) 22.0 else -12.0, 3.0); go(0.25, h, if (it % 2 == 0) -12.0 else 22.0, 3.0) }; go(0.3, h, 0.0) }
        fun still(s: Double) = go(s)
        /** What the accelerometer reads, one line per reading: time and three axes. */
        fun signal(): List<Pair<Long, DoubleArray>> {
            // How the phone lies in the pocket: any way at all.
            val a = between(0.0, 2 * PI); val b = between(0.0, 2 * PI); val scale = between(0.98, 1.02); val off = List(3) { between(-0.15, 0.15) }
            val n = DoubleArray(3)
            return height.indices.map { i ->
                val up = if (i in 1 until height.lastIndex) (height[i + 1] - 2 * height[i] + height[i - 1]) * hz * hz else 0.0
                val g = (9.81 + up).coerceAtLeast(0.3); val r = thigh[i] * PI / 180
                val v = doubleArrayOf(g * sin(r), g * cos(r), 0.0)
                for (k in 0..2) { n[k] = 0.7 * n[k] + 0.7 * between(-0.25, 0.25) * shake[i]; v[k] = v[k] * scale + off[k] + n[k] }
                val x = v[0] * cos(a) - v[1] * sin(a); val y = v[0] * sin(a) + v[1] * cos(a); val z = v[2]
                i * 1000L / hz to doubleArrayOf(x, y * cos(b) - z * sin(b), y * sin(b) + z * cos(b))
            }
        }
    }

    private class Heard(val counter: PocketCounter, val cues: List<Pair<Long, PocketCue>>)

    private fun listen(body: Body, move: PocketMove, cap: Int? = null, idle: Long? = 10_000, clock: Long? = null, minRep: Long = 1000, nearAt: Long? = null): Heard {
        val c = PocketCounter(move, minRep, cap, idle, clock)
        val cues = mutableListOf<Pair<Long, PocketCue>>()
        body.signal().forEach { (t, a) -> if (nearAt != null && t == nearAt) c.pocketed(); c.feed(a[0], a[1], a[2], t)?.let { cues += t to it } }
        return Heard(c, cues)
    }

    private fun Body.pullUps(n: Int, speed: Double = 1.0, travel: Double = between(0.4, 0.6)) = apply {
        repeat(n) { k ->
            val tired = 1 + 0.5 * k * k / (n * n)
            go(between(0.8, 1.2) * speed * tired, floor + travel * between(0.92, 1.02), between(0.0, 15.0)); still(between(0.0, 0.4))
            go(between(0.8, 1.6) * speed, floor, 0.0); still(between(0.0, 1.0))
        }
    }

    /** Up in the air, then the arms catch the weight. */
    private fun Body.jumpToTheBar() = apply { go(0.2, -0.15); go(0.4, 0.3, 10.0, 6.0); go(0.3, 0.2, 0.0, 6.0); go(0.5, 0.2); still(2.0); floor = 0.2 }
    private fun Body.letGo() = apply { go(0.35, floor - 0.35, shaking = 4.0); go(0.2, floor - 0.25, 25.0, 12.0); go(0.4, floor - 0.2, 0.0) }

    private fun Body.dips(n: Int) = apply { val d = between(0.3, 0.4); repeat(n) { go(between(0.9, 1.5), -d, 12.0); still(between(0.0, 0.3)); go(between(0.8, 1.2), 0.0, 0.0); still(between(0.1, 0.8)) } }
    private fun Body.squats(n: Int, deep: Double = between(80.0, 100.0), drop: Double = 0.45) = apply { repeat(n) { go(between(0.8, 1.4), -drop, deep); still(between(0.0, 1.0)); go(between(0.7, 1.2), 0.0, 0.0); still(between(0.0, 0.6)) } }
    private fun Body.burpees(n: Int) = apply {
        repeat(n) {
            go(0.5, -0.5, 95.0, 2.0); go(0.3, -0.65, -85.0, 4.0); go(0.4, -0.8, -88.0, 3.0); go(0.4, -0.65, -85.0, 3.0); go(0.3, -0.5, 95.0, 4.0)
            go(0.4, 0.0, 0.0, 2.0); go(0.2, 0.2, 0.0, 2.0); go(0.2, 0.0, 0.0, 6.0); still(between(0.2, 0.6))
        }
    }

    /** Runs the same set with 40 different people: at least [exact] right, none off by more than one. */
    private fun people(exact: Int, expected: Int, run: (Int) -> Heard) {
        val got = (1..40).map { run(it).counter.reps }
        assertTrue("$got", got.all { abs(it - expected) <= 1 })
        assertTrue("$got", got.count { it == expected } >= exact)
    }

    @Test fun `pull-ups are counted from the tap on Start to the drop from the bar`() = people(36, 8) {
        listen(Body(it).pocketing().walk(4).still(1.5).jumpToTheBar().pullUps(8).letGo().walk(6).still(12.0), PocketMove.PULL)
    }
    @Test fun `slow and fast pull-ups count the same`() = people(34, 8) { listen(Body(it).pocketing().still(2.5).pullUps(8, speed = if (it % 2 == 0) 1.6 else 0.8).still(11.0), PocketMove.PULL) }
    @Test fun `dips`() = people(36, 8) { listen(Body(it).pocketing().still(2.5).dips(8).still(11.0), PocketMove.DIP) }
    @Test fun `squats, with a pause at the bottom or without`() = people(38, 10) { listen(Body(it).pocketing().still(2.0).squats(10).still(11.0), PocketMove.LEG, minRep = 800) }
    @Test fun `someone who starts at once loses no rep`() = people(36, 10) { listen(Body(it).pocketing().walk(3).squats(10).still(11.0), PocketMove.LEG, minRep = 800) }
    @Test fun `a phone held in the hand feels squats too`() = people(34, 10) { listen(Body(it).still(7.0).squats(10, deep = 8.0).still(11.0), PocketMove.LEG, minRep = 800) }
    @Test fun `burpees against the clock`() = people(38, 12) { listen(Body(it).pocketing().still(2.0).burpees(12).still(60.0), PocketMove.BURPEE, clock = 60_000, minRep = 1500) }

    // --- what must not be counted

    @Test fun `putting the phone away and walking is not a set`() = (1..40).forEach { seed ->
        listOf(PocketMove.LEG to 0, PocketMove.DIP to 3).forEach { (move, most) ->
            val c = listen(Body(seed).pocketing().walk(20), move).counter
            assertTrue("$move $seed ${c.events}", c.reps <= most)
            assertTrue("$move $seed: the set goes on", c.phase != PocketPhase.DONE)
        }
    }

    @Test fun `hanging and swinging on the bar is no pull-up`() {
        val reps = (1..40).map { listen(Body(it).pocketing().still(2.0).apply { repeat(10) { go(0.6, 0.05, 20.0); go(0.6, 0.0, -20.0) } }, PocketMove.PULL).counter.reps }
        assertTrue("$reps", reps.sum() <= 6 && reps.max() <= 1)
    }

    @Test fun `kicking the legs up and shallow squats are no reps`() = (1..40).forEach { seed ->
        val kick = listen(Body(seed).pocketing().still(2.0).apply { repeat(6) { go(0.8, 0.5, 60.0); go(0.9, 0.0, 0.0) } }, PocketMove.PULL).counter
        assertEquals("$seed", List(6) { "Swinging or kicking the legs" }, kick.events.map { it.fault })
        val shallow = listen(Body(seed).pocketing().still(2.0).squats(3).squats(3, deep = 40.0, drop = 0.2).still(3.0), PocketMove.LEG, minRep = 800).counter
        assertEquals("$seed", 3, shallow.reps)
        assertTrue("two bad reps in a row end a set that has begun", shallow.formStopped)
        assertEquals("the bad ones at the end are left out", 3, shallow.setEvents.size)
    }

    // --- no signal is not a result

    @Test fun `without a rep the set never ends by itself`() {
        val c = listen(Body(1).pocketing().still(60.0), PocketMove.PULL)
        assertEquals(listOf(PocketCue.READY), c.cues.map { it.second })
        assertEquals(PocketPhase.COUNTING, c.counter.phase)
        c.counter.stop()
        assertEquals(PocketPhase.DONE, c.counter.phase)
        assertEquals(0, c.counter.reps)
    }

    @Test fun `there is time to put the phone away, less when the pocket is felt`() {
        fun readyAt(near: Long?) = listen(Body(1).still(12.0), PocketMove.LEG, nearAt = near).cues.first { it.second == PocketCue.READY }.first
        assertTrue("${readyAt(null)}", readyAt(null) in 5_000L..6_500L)
        assertTrue("${readyAt(2_000)}", readyAt(2_000) in 2_000L..3_500L)
        val c = PocketCounter(PocketMove.LEG, 800)
        assertEquals(5, c.pocketSecondsLeft(0))
        c.feed(0.0, 9.81, 0.0, 1_000); c.feed(0.0, 9.81, 0.0, 3_500)
        assertEquals(3, c.pocketSecondsLeft(3_500))
    }

    // --- the end of the set

    @Test fun `every rep is heard, and the target ends the set`() {
        val h = listen(Body(5).pocketing().still(2.0).squats(8), PocketMove.LEG, cap = 5, minRep = 800)
        assertEquals(listOf(PocketCue.READY) + List(4) { PocketCue.REP } + PocketCue.DONE, h.cues.map { it.second })
        assertEquals(5, h.counter.reps)
        assertTrue(h.counter.capReached)
        assertNotNull(h.counter.averageSmoothness)
        // Nothing is felt any more once it is over.
        assertEquals(null, h.counter.feed(0.0, 30.0, 0.0, 999_999))
    }

    @Test fun `a pause ends the set, also when the sensor is silent`() {
        val c = listen(Body(5).pocketing().still(2.0).squats(5), PocketMove.LEG, minRep = 800).counter
        val last = c.events.last().atMs
        assertEquals(null, c.tick(last + 9_000))
        assertEquals(PocketCue.DONE, c.tick(last + 10_000))
        assertFalse(c.formStopped)
    }

    @Test fun `phones with a fast sensor count the same`() = people(38, 10) {
        listen(Body(it, hz = 200).pocketing().still(2.0).squats(10).still(11.0), PocketMove.LEG, minRep = 800)
    }

    // --- the right way to feel each movement

    @Test fun `each movement is felt in its own way`() {
        fun move(id: String) = WorkoutCounting.plan(ExerciseCatalog.find(id)!!).rule.pocket
        listOf("pullup", "chinup", "chest_to_bar", "weighted_pullup").forEach { assertEquals(it, PocketMove.PULL, move(it)) }
        listOf("bar_dip", "ring_dip", "weighted_dip").forEach { assertEquals(it, PocketMove.DIP, move(it)) }
        listOf("air_squat", "pistol_squat", "bulgarian_split_squat", "step_up", "barbell_squat").forEach { assertEquals(it, PocketMove.LEG, move(it)) }
        assertEquals(PocketMove.PULL, ChallengeRules.forTest(AssessmentTest.PULL_UPS).pocket)
        assertEquals(PocketMove.DIP, ChallengeRules.forTest(AssessmentTest.DIPS).pocket)
        assertEquals(PocketMove.LEG, ChallengeRules.forTest(AssessmentTest.PISTOL_SQUATS).pocket)
        assertEquals(PocketMove.BURPEE, ChallengeRules.forTest(AssessmentTest.BURPEES_3MIN).pocket)
        assertFalse(SensorMode.POCKET in ChallengeRules.forTest(AssessmentTest.PUSH_UPS).modes)
    }

    @Test fun `the page names the right pocket`() {
        fun place(id: String) = WorkoutCounting.plan(ExerciseCatalog.find(id)!!).rule.pocketPlace
        listOf("pistol_squat", "bulgarian_split_squat").forEach { assertTrue(it, "leg that works" in place(it)) }
        listOf("air_squat", "pullup", "bar_dip").forEach { assertFalse(it, "leg that works" in place(it)) }
    }
}
