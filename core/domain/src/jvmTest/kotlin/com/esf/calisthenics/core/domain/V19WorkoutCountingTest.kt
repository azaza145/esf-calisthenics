package com.esf.calisthenics.core.domain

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
        assertEquals(listOf(SensorMode.TAP), plan("burpee").modes)
        assertEquals("no face over the phone", listOf(SensorMode.POCKET, SensorMode.CAMERA, SensorMode.TAP), plan("air_squat").modes)
        assertEquals("swinging is what it is", listOf(SensorMode.TAP), plan("swing_360").modes)
        assertEquals(listOf(SensorMode.TAP), plan("bear_crawl").modes)
    }

    @Test fun `one leg at a time counts both legs, taking turns counts once`() {
        assertTrue(plan("pistol_squat").perSide)
        assertTrue(plan("bulgarian_split_squat").perSide)
        assertFalse(plan("lunge").perSide)
        assertFalse(plan("pullup").perSide)
        assertNotNull(plan("pistol_squat").rule.targetPoint)
    }

    @Test fun `opens with the mode used last when it fits`() {
        assertEquals(SensorMode.CAMERA, WorkoutCounting.startMode(plan("pullup"), SensorMode.CAMERA, cameraReady = true))
        assertEquals(SensorMode.POCKET, WorkoutCounting.startMode(plan("pullup"), SensorMode.CAMERA, cameraReady = false))
        assertEquals(SensorMode.TAP, WorkoutCounting.startMode(plan("burpee"), SensorMode.CAMERA, cameraReady = true))
        assertEquals(SensorMode.TOUCH_TO_SCORE, WorkoutCounting.startMode(plan("pushup"), null, cameraReady = true))
    }
}
