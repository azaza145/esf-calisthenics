package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V15FocusTest {
    private fun log(vararg bests: Pair<String, Int>, name: String = "Any", day: Long = 1) = WorkoutRecord(
        "w", name, Tier.INTERMEDIATE, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, day * DAY_MS,
        items = bests.map { (id, n) -> ExerciseLog(id, id, ExerciseCatalog.find(id)!!.unit, n, n, n) },
    )

    private fun athlete(vararg w: WorkoutRecord, tier: Tier = Tier.INTERMEDIATE) = Athlete("a", "Test", tier = tier, workouts = w.toList())

    @Test fun every_focus_is_playable_unrated_and_fits_every_tier() {
        Tier.entries.forEach { t ->
            (0L..3L).flatMap { week -> FocusTraining.all(athlete(tier = t), week * 7 * DAY_MS).map { week to it } }.forEach { (week, p) ->
                val label = "${p.focus} $t week $week"
                assertTrue(label, p.workout.custom)
                assertTrue("$label ${p.workout.estimatedMinutes}", p.workout.estimatedMinutes in 8..45)
                val moves = p.workout.blocks.flatMap { it.items }
                if (p.focus != Focus.FREESTYLE) moves.forEach { assertTrue("$label ${it.exercise.id}", it.exercise.level <= t) }
                if (p.focus == Focus.TENDONS) moves.forEach { assertEquals(it.exercise.id, MeasureUnit.SECONDS, it.exercise.unit) }
            }
        }
    }

    @Test fun the_exercises_change_every_monday_and_come_back_after_four_weeks() {
        fun ids(focus: Focus, tier: Tier, day: Long) = FocusTraining.plan(athlete(tier = tier), focus, day * DAY_MS).workout.blocks.flatMap { b -> b.items.map { it.exercise.id } }
        val monday = 20_444L // 22 December 2025
        Focus.entries.filter { it != Focus.FREESTYLE }.forEach { f ->
            Tier.entries.forEach { t ->
                val weeks = (0L..3L).map { ids(f, t, monday + it * 7).toSet() }
                assertEquals("$f $t", 4, weeks.distinct().size)
                assertEquals("$f $t stays the same until Sunday", ids(f, t, monday), ids(f, t, monday + 6))
                assertEquals("$f $t", ids(f, t, monday), ids(f, t, monday + 28))
            }
        }
    }

    @Test fun nobody_starts_turning_on_the_bar_without_strength_and_a_clean_swing() {
        fun step(vararg b: Pair<String, Int>) = FocusTraining.plan(athlete(log(*b), tier = Tier.LEGEND), Focus.FREESTYLE, 0).path!!.current?.exercise?.id
        assertEquals("pullup", step("pullup" to 5))
        assertEquals("bar_swing", step("pullup" to 6))
        assertEquals("swing_180", step("pullup" to 6, "swing_90" to 5))
        assertEquals("pullup_360", step("swing_360" to 3))
        assertEquals(null, step("pullup_360" to 1))
    }

    @Test fun rest_days_count_down() {
        val a = athlete(log("dead_hang" to 20, name = Focus.TENDONS.title, day = 10))
        fun left(day: Long) = FocusTraining.plan(a, Focus.TENDONS, day * DAY_MS).restDaysLeft
        assertEquals(listOf(3, 2, 1, 0, 0), listOf(10L, 11L, 12L, 13L, 40L).map(::left))
        val c = athlete(log("dead_bug" to 5, name = Focus.COORDINATION.title, day = 10))
        assertEquals(0, FocusTraining.plan(c, Focus.COORDINATION, 11 * DAY_MS).restDaysLeft)
    }

    @Test fun targets_follow_the_best_round_within_limits() {
        assertEquals(20, FocusTraining.target(20, null, MeasureUnit.SECONDS))
        assertEquals(24, FocusTraining.target(20, 30, MeasureUnit.SECONDS))
        assertEquals(30, FocusTraining.target(20, 90, MeasureUnit.SECONDS))
        assertEquals(10, FocusTraining.target(20, 6, MeasureUnit.SECONDS))
        assertEquals(1, FocusTraining.target(1, 1, MeasureUnit.REPS))
    }

    @Test fun mastered_needs_the_goal_and_totals_add_up() {
        val none = MovementMastery.of(athlete())
        assertEquals(0, none.mastered)
        assertEquals("stretches are no skill to master", ExerciseCatalog.builtIn.size - Mobility.ids.size, none.total)
        val m = MovementMastery.of(athlete(log("pushup" to 20, "pullup" to 5, "plank" to 40), log("pushup" to 10)))
        assertEquals(1, m.mastered)
        assertEquals(3, m.tried)
        assertEquals(35, m.totalReps)
        assertEquals(40, m.totalHoldSeconds)
        assertEquals("plank", m.next().first().exercise.id)
        assertEquals(m.total, m.byDomain.values.sumOf { it.second })
    }

    @Test fun an_unlocked_skill_counts_as_its_movement() {
        val a = athlete().copy(unlockedSkills = listOf(SkillUnlock("full_planche", 5, null, 0)))
        assertEquals(listOf("full_planche"), MovementMastery.of(a).movements.filter { it.mastered }.map { it.exercise.id })
    }

    @Test fun freestyle_and_focus_moves_are_shown_while_training_except_four() {
        SkillPaths.freestyleMoves.keys.forEach { assertNotNull(it, MoveGuides.of(it)) }
        val missing = Tier.entries.flatMap { t -> FocusTraining.all(athlete(tier = t), 0) }.flatMap { it.workout.blocks }.flatMap { it.items }
            .map { it.exercise.id }.distinct().filter { MoveGuides.of(it) == null }
        assertEquals(listOf("clap_pullup", "sit_through", "skater_jump", "superman_pushup"), missing.sorted())
    }
}
