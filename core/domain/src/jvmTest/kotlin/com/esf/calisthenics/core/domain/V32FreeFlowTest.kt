package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.FlowCounter
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.PoseIndex
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Free Flow: the drawn figures of the exercises stand in for athletes, with the shaking of a real pose model. */
class V32FreeFlowTest {
    private class Camera(val counter: FlowCounter = FlowCounter()) {
        private val smoother = PoseSmoother()
        private val random = Random(1)
        var now = 0L

        fun see(body: List<Landmark>) {
            now += 66
            val shaky = body.map { it.copy(x = it.x + random.nextGaussian() * 0.004, y = it.y + random.nextGaussian() * 0.004) }
            counter.feed(smoother.smooth(shaky, now), now)
        }

        /** Stands still in the first position, then does [reps], or holds for 10 s. */
        fun watch(id: String, reps: Int = 8) {
            val g = MoveGuides.of(id)!!
            repeat(15) { see(FlowReplay.landmarks(g, 0)!!) }
            val length = if (g.frames.size == 1) 10_000L else g.loopMillis.toLong() * reps + 500
            var t = 0L
            while (t < length) { see(FlowReplay.landmarks(g, t)!!); t += 66 }
        }
    }

    private fun seen(id: String): Map<FlowMove, Int> {
        val c = Camera()
        c.watch(id)
        c.counter.next()
        return c.counter.sets.groupBy { it.move }.mapValues { (_, s) -> s.sumOf { it.count } }
    }

    @Test fun namesAndCountsWhatItSees() {
        val want = mapOf(
            "pushup" to FlowMove.PUSH_UP, "wide_pushup" to FlowMove.PUSH_UP, "diamond_pushup" to FlowMove.PUSH_UP, "decline_pushup" to FlowMove.PUSH_UP, "knee_pushup" to FlowMove.PUSH_UP,
            "elevated_pike_pushup" to FlowMove.PIKE_PUSH_UP, "wall_hspu" to FlowMove.HANDSTAND_PUSH_UP, "freestanding_hspu" to FlowMove.HANDSTAND_PUSH_UP,
            "bar_dip" to FlowMove.DIP, "ring_dip" to FlowMove.DIP, "bench_dip" to FlowMove.BENCH_DIP,
            "pullup" to FlowMove.PULL_UP, "chinup" to FlowMove.PULL_UP, "chest_to_bar" to FlowMove.PULL_UP, "bar_muscle_up" to FlowMove.MUSCLE_UP, "ring_muscle_up" to FlowMove.MUSCLE_UP,
            "australian_row" to FlowMove.ROW, "hanging_leg_raise" to FlowMove.LEG_RAISE, "hanging_knee_raise" to FlowMove.KNEE_RAISE,
            "air_squat" to FlowMove.SQUAT, "pistol_squat" to FlowMove.PISTOL, "lunge" to FlowMove.LUNGE,
            "jumping_jack" to FlowMove.JUMPING_JACK, "burpee" to FlowMove.BURPEE, "crunch" to FlowMove.CRUNCH, "glute_bridge" to FlowMove.GLUTE_BRIDGE,
        )
        want.forEach { (id, move) ->
            val got = seen(id)
            assertEquals("$id: $got", setOf(move), got.keys)
            assertTrue("$id: $got", got.getValue(move) in 7..8)
        }
    }

    @Test fun timesTheHolds() {
        mapOf(
            "plank" to FlowMove.PLANK, "handstand" to FlowMove.HANDSTAND, "full_planche" to FlowMove.PLANCHE, "elbow_lever" to FlowMove.ELBOW_LEVER,
            "dead_hang" to FlowMove.HANG, "front_lever" to FlowMove.LEVER, "l_sit" to FlowMove.L_SIT,
        ).forEach { (id, move) ->
            val got = seen(id)
            assertEquals("$id: $got", setOf(move), got.keys)
            assertTrue("$id: $got", got.getValue(move) in 9..12)
        }
    }

    /** A movement it doesn't know gives nothing rather than a wrong name. */
    @Test fun unknownMovementsStaySilent() {
        listOf("calf_raise", "russian_twist", "shadow_boxing", "jump_rope", "bear_crawl", "wall_sit", "march_in_place").forEach { assertEquals(it, emptyMap<FlowMove, Int>(), seen(it)) }
    }

    @Test fun anotherMovementStartsANewSet() {
        val c = Camera()
        c.watch("pushup", 6); c.watch("air_squat", 7); c.watch("pullup", 3)
        c.counter.next()
        assertEquals(listOf(FlowMove.PUSH_UP to 6, FlowMove.SQUAT to 7, FlowMove.PULL_UP to 3), c.counter.sets.map { it.move to it.count })
    }

    @Test fun nextStartsANewSetOfTheSameMovement() {
        val c = Camera()
        c.watch("pushup", 5); c.counter.next(); assertNull(c.counter.set)
        c.watch("pushup", 4); c.counter.next()
        assertEquals(listOf(5, 4), c.counter.sets.map { it.count })
        c.counter.next()
        assertEquals("Next with nothing counted adds nothing", 2, c.counter.sets.size)
    }

    @Test fun oneSquatIsOnlyAGuess() {
        val c = Camera()
        c.watch("air_squat", 1)
        assertNull(c.counter.set)
        assertEquals(FlowMove.SQUAT, c.counter.maybe)
    }

    @Test fun onePullUpCounts() {
        val c = Camera()
        c.watch("pullup", 1)
        assertEquals(FlowMove.PULL_UP to 1, c.counter.set?.let { it.move to it.count })
    }

    /** At the phone to tap it, only half the body is in the picture. */
    @Test fun nothingIsCountedWithoutTheFeet() {
        val g = MoveGuides.of("air_squat")!!
        val c = Camera()
        repeat(400) { i ->
            val body = FlowReplay.landmarks(g, i * 66L)!!.toMutableList()
            listOf(PoseIndex.L_ANKLE, PoseIndex.R_ANKLE).forEach { body[it] = body[it].copy(visibility = 0.1) }
            c.see(body)
        }
        assertNull(c.counter.set); assertNull(c.counter.maybe)
    }

    @Test fun theDebugTrainingPlaysToTheEnd() {
        val c = Camera()
        var t = 0L
        while (true) { c.see(FlowReplay.frame(t) ?: break); t += 66 }
        c.counter.next()
        assertEquals(listOf(FlowMove.PUSH_UP to 5, FlowMove.SQUAT to 6, FlowMove.PULL_UP to 4), c.counter.sets.map { it.move to it.count })
    }

    // --- saved as a workout ---------------------------------------------------------------------

    @Test fun everyNameHasAnExercise() = FlowMove.entries.forEach { m ->
        val x = FlowWorkout.exercise(m)
        assertEquals(m.name, m.hold, x.unit == com.esf.calisthenics.core.model.MeasureUnit.SECONDS)
        if (m.exercise != null) assertEquals(m.exercise, x.id)
    }

    @Test fun setsOfOneMovementBecomeOneExercise() {
        val d = FlowDraft(0, 600_000, listOf(FlowEntry("PUSH_UP", 12, 25), FlowEntry("PULL_UP", 6, 20), FlowEntry("PUSH_UP", 10, 22), FlowEntry("PLANK", 40, 40), FlowEntry("SQUAT", 0, 5)))
        val f = FlowWorkout.finish(d)!!
        assertEquals(listOf("pushup", "pullup", "plank"), f.circuit.blocks.map { it.items.single().exercise.id })
        assertEquals(listOf(2, 1, 1), f.circuit.blocks.map { it.rounds })
        assertEquals(listOf(22, 6, 40), f.results.map { it.actualTotals.single() })
        assertEquals(listOf(12, 6, 40), f.results.map { it.bestRounds!!.single() })
        assertTrue("never Elo", f.circuit.custom)
        val score = com.esf.calisthenics.core.domain.training.SessionScoring.score(f.circuit, f.results, f.elapsedSeconds)
        assertEquals(1.0, score.effectiveCompletion, 1e-9)
        assertTrue(!score.suspicious)
    }

    /** The app left open for hours, or a few reps only, pay no more than what was done. */
    @Test fun xpFollowsTheWork() {
        fun xp(minutes: Int, vararg sets: FlowEntry) = FlowWorkout.finish(FlowDraft(0, minutes * 60_000L, sets.toList()))!!.circuit.baseXp
        val one = FlowEntry("PUSH_UP", 10, 20)
        assertTrue(xp(1, one) <= 10)
        assertEquals(xp(4, one), xp(300, one))
        assertTrue(xp(30, *Array(10) { one }) > xp(10, *Array(3) { one }))
        assertTrue(xp(600, *Array(200) { one }) <= 120)
    }

    @Test fun nothingCountedIsNoWorkout() {
        assertNull(FlowWorkout.finish(FlowDraft(0, 1000)))
        assertNull(FlowWorkout.finish(FlowDraft(0, 1000, listOf(FlowEntry("PUSH_UP", 0, 3), FlowEntry("GONE", 5, 3)))))
    }

    @Test fun setsNotSavedComeBackForSixHours() {
        val d = FlowDraft(0, 1_000, listOf(FlowEntry("PUSH_UP", 5, 9)))
        assertNotNull(FlowWorkout.resumable(d, 1_000 + FlowWorkout.KEEP_MS))
        assertNull(FlowWorkout.resumable(d, 1_001 + FlowWorkout.KEEP_MS))
        assertNull(FlowWorkout.resumable(d.copy(sets = emptyList()), 2_000))
        assertNull("already saved", FlowWorkout.resumable(d, 2_000, lastWorkout = 1_500))
        assertNotNull(FlowWorkout.resumable(d, 2_000, lastWorkout = 900))
    }
}
