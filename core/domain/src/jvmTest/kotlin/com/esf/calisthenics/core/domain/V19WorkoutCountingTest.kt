package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.CountOutlook
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.MeasureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V19WorkoutCountingTest {
    private fun plan(id: String) = WorkoutCounting.plan(ExerciseCatalog.find(id)!!)

    @Test fun `every exercise can be counted live`() {
        ExerciseCatalog.builtIn.forEach { x ->
            val p = WorkoutCounting.plan(x)
            assertTrue(x.id, SensorMode.TAP in p.modes)
            assertEquals(x.id, SensorMode.CAMERA in p.modes, p.pose != null)
            // A clock for holds, a counter for reps.
            if (x.unit == MeasureUnit.SECONDS) assertTrue(x.id, p.modes.none { it == SensorMode.POCKET || it == SensorMode.TOUCH_TO_SCORE })
            else assertFalse(x.id, SensorMode.HOLD_TILT in p.modes)
        }
    }

    @Test fun `every exercise named in the tables exists`() {
        val measured = ExerciseCatalog.builtIn.filter { WorkoutCounting.plan(it).modes.size > 1 }.map { it.id }
        listOf("pushup", "incline_pushup", "bar_dip", "bench_dip", "pullup", "band_pullup", "pistol_squat", "plank", "l_sit", "hollow_hold", "full_planche", "step_up")
            .forEach { assertTrue(it, it in measured) }
        assertEquals(PoseExercise.PULL_UP, plan("chinup").pose)
        assertEquals(PoseExercise.PLANK, plan("plank").pose)
    }

    @Test fun `modes that would miscount are not offered`() {
        assertEquals("a count that can be one off comes after the taps", listOf(SensorMode.TAP, SensorMode.CAMERA), plan("burpee").modes)
        assertEquals(listOf(SensorMode.TAP), plan("calf_raise").modes)
        assertEquals("no face over the phone", listOf(SensorMode.POCKET, SensorMode.CAMERA, SensorMode.TAP), plan("air_squat").modes)
        assertFalse("the phone would fly out of the pocket", SensorMode.POCKET in plan("swing_360").modes)
        assertEquals(listOf(SensorMode.TAP), plan("bear_crawl").modes)
    }

    @Test fun `one leg at a time counts both legs, taking turns counts once`() {
        assertTrue(plan("pistol_squat").perSide)
        assertTrue(plan("bulgarian_split_squat").perSide)
        assertFalse(plan("lunge").perSide)
        assertFalse(plan("pullup").perSide)
        assertNotNull(plan("pistol_squat").rule.targetPoint)
    }

    @Test fun `added weight and other bars are counted like the same movement without`() {
        mapOf(
            "weighted_pullup" to "pullup", "weighted_chinup" to "chinup", "weighted_dip" to "bar_dip", "weighted_ring_dip" to "ring_dip", "weighted_pushup" to "pushup",
            "weighted_pistol" to "pistol_squat", "weighted_split_squat" to "bulgarian_split_squat", "weighted_plank" to "plank", "pbar_l_sit" to "l_sit", "ring_l_sit" to "l_sit",
            "ring_planche" to "full_planche",
        ).forEach { (more, same) ->
            assertEquals(more, plan(same).modes, plan(more).modes)
            assertEquals(more, plan(same).pose, plan(more).pose)
            assertEquals(more, plan(same).perSide, plan(more).perSide)
        }
        assertEquals("plates hide the shoulders", listOf(SensorMode.POCKET, SensorMode.TAP), plan("barbell_squat").modes)
    }

    @Test fun `opens with the mode used last when it fits`() {
        assertEquals(SensorMode.CAMERA, WorkoutCounting.startMode(plan("pullup"), SensorMode.CAMERA, cameraReady = true))
        assertEquals(SensorMode.POCKET, WorkoutCounting.startMode(plan("pullup"), SensorMode.CAMERA, cameraReady = false))
        assertEquals(SensorMode.TAP, WorkoutCounting.startMode(plan("calf_raise"), SensorMode.CAMERA, cameraReady = true))
        assertEquals(SensorMode.TOUCH_TO_SCORE, WorkoutCounting.startMode(plan("pushup"), null, cameraReady = true))
    }

    @Test fun `one choice counts the whole workout`() {
        val all = listOf("pullup", "pushup", "calf_raise", "plank").map { ExerciseCatalog.find(it)!! }
        fun modes(by: CountBy, camera: Boolean = true) = all.map { WorkoutCounting.modeFor(it, by, camera) }
        assertEquals(listOf(SensorMode.CAMERA, SensorMode.CAMERA, SensorMode.TAP, SensorMode.CAMERA), modes(CountBy.CAMERA))
        assertEquals("no camera on this phone", modes(CountBy.AUTO), modes(CountBy.CAMERA, camera = false))
        assertEquals(listOf(SensorMode.POCKET, SensorMode.POCKET, SensorMode.TAP, SensorMode.HOLD_TILT), modes(CountBy.POCKET))
        assertEquals(List(4) { SensorMode.TAP }, modes(CountBy.TAP))
        assertEquals(List(4) { null }, modes(CountBy.HAND))
        assertEquals(CountOutlook(3, 4, listOf(SensorMode.TAP)), WorkoutCounting.outlook(all + all, CountBy.CAMERA, true))
        assertEquals(CountOutlook(4, 4, emptyList()), WorkoutCounting.outlook(all, CountBy.AUTO, true))
    }

    @Test fun `a saved choice is read back, an old workout stays counted by hand`() {
        CountBy.entries.forEach { assertEquals(it, CountBy.of(it.name)) }
        assertEquals(CountBy.HAND, CountBy.of(null as String?))
        assertEquals(CountBy.CAMERA, CountBy.of(SensorMode.CAMERA))
    }
}
