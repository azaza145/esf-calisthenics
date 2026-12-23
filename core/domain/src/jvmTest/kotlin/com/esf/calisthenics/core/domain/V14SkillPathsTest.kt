package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V14SkillPathsTest {
    private fun log(vararg bests: Pair<String, Int>, name: String = "Any", day: Long = 1) = WorkoutRecord(
        "w", name, Tier.INTERMEDIATE, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, day * DAY_MS,
        items = bests.map { (id, n) -> ExerciseLog(id, id, MeasureUnit.REPS, n, n, n) },
    )

    private fun athlete(vararg w: WorkoutRecord, tier: Tier = Tier.INTERMEDIATE) = Athlete("a", "Test", tier = tier, workouts = w.toList())

    @Test fun every_skill_has_a_path_with_a_playable_workout_for_every_tier() {
        SkillCatalog.skills.forEach { s ->
            Tier.entries.forEach { t ->
                val p = SkillPaths.of(athlete(tier = t), s.id, 0)
                assertTrue(s.id, p.steps.size >= 3)
                assertTrue(s.id, p.workout.custom)
                assertTrue("${s.id} ${p.workout.estimatedMinutes}", p.workout.estimatedMinutes in 15..45)
                assertEquals(s.id, p.steps.first().exercise.id, p.workout.blocks[0].items.single().exercise.id)
                assertTrue(s.id, p.workout.blocks.flatMap { it.items }.all { it.target > 0 })
            }
        }
    }

    @Test fun the_last_step_is_the_skill_at_its_own_requirement() {
        SkillCatalog.skills.forEach { s ->
            val last = SkillPaths.of(athlete(), s.id, 0).steps.last()
            assertEquals(s.id, s.target, last.goal)
            assertEquals(s.id, s.unit, last.exercise.unit)
        }
    }

    @Test fun reaching_a_goal_moves_the_workout_to_the_next_step() {
        val before = SkillPaths.of(athlete(log("pullup" to 8)), "muscle_up", 0)
        assertEquals("pullup", before.current!!.exercise.id)
        assertEquals(6, before.workout.blocks[0].items.single().target) // 70% of 8
        val after = SkillPaths.of(athlete(log("pullup" to 10)), "muscle_up", 0)
        assertEquals("chest_to_bar", after.current!!.exercise.id)
    }

    @Test fun a_later_goal_proves_the_easier_steps() {
        val p = SkillPaths.of(athlete(log("explosive_pullup" to 5)), "muscle_up", 0)
        assertEquals("bar_muscle_up", p.current!!.exercise.id)
        assertTrue(p.steps.dropLast(1).all { it.done })
    }

    @Test fun an_unlocked_skill_counts_on_other_paths() {
        val a = athlete().copy(unlockedSkills = listOf(SkillUnlock("wall_handstand", 60, null, 0)))
        assertEquals("handstand", SkillPaths.of(a, "freestanding_handstand", 0).current!!.exercise.id)
        assertNull(SkillPaths.of(a, "wall_handstand", 0).current)
    }

    @Test fun a_path_trained_today_asks_for_rest_until_tomorrow() {
        val a = athlete(log("pullup" to 6, name = SkillPaths.name("muscle_up"), day = 3))
        assertTrue(SkillPaths.of(a, "muscle_up", 3 * DAY_MS + 5).trainedToday)
        assertFalse(SkillPaths.of(a, "muscle_up", 4 * DAY_MS).trainedToday)
        assertFalse(SkillPaths.of(a, "pistol", 3 * DAY_MS + 5).trainedToday)
    }

    @Test fun a_muscle_up_is_judged_on_top_of_the_bar() {
        val rule = com.esf.calisthenics.core.domain.challenge.ChallengeRules.forMovement("Muscle-up", MeasureUnit.REPS)
        assertTrue(rule.rules.none { "Chin" in it.second })
    }
}
