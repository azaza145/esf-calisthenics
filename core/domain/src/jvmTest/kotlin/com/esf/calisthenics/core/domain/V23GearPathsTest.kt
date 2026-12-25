package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.TestScore
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Skill paths and weekly specials follow the equipment and added weight, as circuits do. */
class V23GearPathsTest {
    private val sets = listOf(
        emptySet(), setOf(Equipment.BAR), setOf(Equipment.RINGS), setOf(Equipment.DIP_BARS), setOf(Equipment.POLE), setOf(Equipment.PARALLETTES),
        setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.RINGS, Equipment.WEIGHT),
    )
    private val heavy = GearProfile(setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.WEIGHT), addWeight = true, maxKg = 10.0)

    private fun athlete(gear: GearProfile?, vararg bests: Pair<String, Int>, tier: Tier = Tier.ADVANCED, body: BodyProfile? = null, pullUps: Double = 5.0) = Athlete(
        "a", "Test", tier = tier, gear = gear, body = body,
        assessment = AssessmentResult(
            listOf(AssessmentTest.PULL_UPS to pullUps, AssessmentTest.DIPS to pullUps * 1.5).map { (t, r) -> TestScore(t, r, 60.0) },
            composite = 60.0, strengthScore = 60.0, enduranceScore = 60.0, tier = tier, compositeTier = tier, weakDomains = emptyList(), domainScores = emptyMap(), initialRating = 1300, takenAtMillis = 0,
        ),
        workouts = if (bests.isEmpty()) emptyList() else listOf(WorkoutRecord(
            "w", "Any", tier, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, 0,
            items = bests.map { (id, n) -> ExerciseLog(id, id, ExerciseCatalog.find(id)!!.unit, n, n, n) },
        )),
    )
    private fun ids(a: Athlete, focus: Focus, week: Long) = FocusTraining.plan(a, focus, week * 7 * DAY_MS).workout.blocks.flatMap { b -> b.items.map { it.exercise.id } }

    @Test fun skill_workouts_only_ask_for_what_the_athlete_has_at_every_step() {
        sets.forEach { owned -> Tier.entries.forEach { t -> SkillCatalog.skills.forEach { s ->
            // One athlete at the start, then one who has just reached each step.
            val steps = SkillPaths.of(athlete(GearProfile(owned), tier = t), s.id, 0).steps
            (listOf(null) + steps).forEach { reached ->
                val a = if (reached == null) athlete(GearProfile(owned), tier = t) else athlete(GearProfile(owned), reached.exercise.id to reached.goal, tier = t)
                val fit = GearFit.of(a)
                val w = SkillPaths.of(a, s.id, 0).workout
                val moves = w.blocks.flatMap { it.items }
                val label = "$owned $t ${s.id} after ${reached?.exercise?.id}: ${moves.map { it.exercise.id }}"
                moves.forEach { assertTrue("$label ${it.exercise.id}", fit.can(ExerciseCatalog.find(it.exercise.id)!!) && it.target > 0) }
                assertEquals(label, moves.size, moves.map { it.exercise.id }.toSet().size)
                assertTrue(label, w.blocks.size == 2 && w.blocks.all { it.items.isNotEmpty() })
            }
        } } }
    }

    @Test fun every_path_whose_skill_is_possible_can_be_finished() {
        sets.forEach { owned -> SkillCatalog.skills.forEach { s ->
            val a = athlete(GearProfile(owned))
            val steps = SkillPaths.of(a, s.id, 0).steps
            if (GearFit.of(a).can(steps.last().exercise)) steps.forEach { assertTrue("$owned ${s.id} ${it.exercise.id}", GearFit.of(a).can(it.exercise)) }
            else assertEquals("$owned ${s.id}", s.target, steps.last().goal)
        } }
    }

    @Test fun a_missing_bar_is_said_and_its_strength_trained_in_another_way() {
        val none = SkillPaths.of(athlete(GearProfile()), "muscle_up", 0)
        assertEquals("pullup", none.current!!.exercise.id)
        assertEquals("table_row", none.workout.blocks[0].items.single().exercise.id)
        assertTrue(none.note!!, "Pull-up bar" in none.note!!)
        assertNull(SkillPaths.of(athlete(null), "muscle_up", 0).note)
        assertTrue("Rings or Pull-up bar" in SkillPaths.of(athlete(GearProfile()), "back_lever", 0).note!!)
    }

    @Test fun rings_move_the_pull_up_steps_on() {
        val rings = GearProfile(setOf(Equipment.RINGS))
        assertEquals("ring_pullup", SkillPaths.of(athlete(rings), "muscle_up", 0).current!!.exercise.id)
        assertEquals("chest_to_bar", SkillPaths.of(athlete(rings, "ring_pullup" to 10), "muscle_up", 0).current!!.exercise.id)
        assertEquals("what was done on a bar still counts", "chest_to_bar", SkillPaths.of(athlete(rings, "pullup" to 10), "muscle_up", 0).current!!.exercise.id)
    }

    @Test fun a_floor_skill_needs_no_bars_on_the_way() {
        val lsit = SkillPaths.of(athlete(GearProfile()), "lsit_20", 0)
        assertEquals("pushup_hold", lsit.steps.first().exercise.id)
        assertNull(lsit.note)
        assertEquals("tuck_l_sit", SkillPaths.of(athlete(GearProfile(), "pushup_hold" to 30), "lsit_20", 0).current!!.exercise.id)
    }

    @Test fun weighted_paths_respect_age_and_the_heaviest_weight() {
        val steps = arrayOf("pullup" to 10)
        fun main(a: Athlete) = SkillPaths.of(a, "weighted_pullup", 0).let { it.workout.blocks[0].items.single().exercise to it.note }
        val adult = main(athlete(heavy, *steps))
        assertEquals("weighted_pullup", adult.first.id)
        assertNull(adult.second)
        listOf(heavy, null).forEach { gear ->
            val young = main(athlete(gear, *steps, body = BodyProfile(birthYear = currentYear() - 16)))
            assertEquals(0.0, young.first.loadKg, 0.0)
            assertTrue(young.second!!, "Under 18" in young.second!!)
        }
        val capped = main(athlete(heavy, "weighted_pullup" to 5, body = BodyProfile(weightKg = 80.0)))
        assertTrue("${capped.first}", capped.first.loadKg in 2.5..10.0)
        assertNotNull(capped.second)
    }

    @Test fun support_work_adds_weight_only_for_those_who_chose_it() {
        fun support(gear: GearProfile?, pullUps: Double = 12.0) =
            SkillPaths.of(athlete(gear, pullUps = pullUps), "back_lever", 0).workout.blocks[1].items.filter { it.exercise.loadKg > 0 }.map { it.exercise.id }
        assertEquals(listOf("weighted_pullup"), support(heavy))
        assertEquals(emptyList<String>(), support(heavy.copy(addWeight = false)))
        assertEquals(emptyList<String>(), support(heavy, pullUps = 5.0))
        assertEquals(emptyList<String>(), support(null))
    }

    @Test fun weekly_specials_only_ask_for_what_the_athlete_has() {
        sets.forEach { owned -> Tier.entries.forEach { t -> (0L..3L).forEach { week -> listOf(false, true).forEach { quiet ->
            val a = athlete(GearProfile(owned), tier = t, body = BodyProfile(lowImpact = quiet))
            val full = athlete(null, tier = t, body = BodyProfile(lowImpact = quiet))
            FocusTraining.all(a, week * 7 * DAY_MS).forEach { p ->
                val label = "$owned $t week $week quiet $quiet ${p.focus}"
                val moves = p.workout.blocks.flatMap { it.items }
                moves.forEach { assertTrue("$label ${it.exercise.id}", GearFit.of(a).can(ExerciseCatalog.find(it.exercise.id)!!) && (p.focus == Focus.FREESTYLE || it.exercise.level <= t)) }
                if (p.focus != Focus.FREESTYLE) assertEquals(label, ids(full, p.focus, week).size, moves.size)
                if (p.focus == Focus.TENDONS) moves.forEach { assertEquals("$label ${it.exercise.id}", MeasureUnit.SECONDS, it.exercise.unit) }
                if (p.focus == Focus.EXPLOSIVE) assertTrue(label, moves.none { it.exercise.id == "table_row" || it.exercise.id == "wall_hspu" })
            }
        } } } }
    }

    @Test fun only_tendon_hangs_get_added_weight() {
        val weeks = (0L..3L)
        assertTrue(weeks.any { "weighted_hang" in ids(athlete(heavy, pullUps = 12.0), Focus.TENDONS, it) })
        assertTrue(weeks.none { "weighted_hang" in ids(athlete(heavy.copy(addWeight = false)), Focus.TENDONS, it) })
        assertTrue(weeks.all { w -> ids(athlete(heavy, pullUps = 12.0), Focus.EXPLOSIVE, w).none { it.startsWith("weighted") } })
    }
}
