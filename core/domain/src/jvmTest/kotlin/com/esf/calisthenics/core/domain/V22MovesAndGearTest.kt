package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.MoreExercises
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.SkillFamily
import com.esf.calisthenics.core.model.TestScore
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** New moves, what they need, added weight and the larger skill tree. */
class V22MovesAndGearTest {
    private fun athlete(gear: GearProfile?, pullUps: Double = 12.0, tier: Tier = Tier.ADVANCED, body: BodyProfile? = null, workouts: List<WorkoutRecord> = emptyList()) = Athlete(
        "a", "Test", tier = tier, gear = gear, body = body, workouts = workouts, startFactor = 1.0, verified = true,
        assessment = AssessmentResult(
            listOf(AssessmentTest.PULL_UPS to pullUps, AssessmentTest.DIPS to pullUps * 1.5, AssessmentTest.PISTOL_SQUATS to pullUps).map { (t, r) -> TestScore(t, r, 60.0) },
            composite = 60.0, strengthScore = 60.0, enduranceScore = 60.0, tier = tier, compositeTier = tier, weakDomains = emptyList(), domainScores = emptyMap(), initialRating = 1300, takenAtMillis = 0,
        ),
    )
    private fun items(a: Athlete, tier: Tier, mode: CircuitMode) = GenerateCircuitUseCase()(a, tier, mode).blocks.flatMap { it.items }

    @Test fun every_new_move_has_a_drawing_and_says_how_it_is_done() {
        MoreExercises.list.forEach { x ->
            assertNotNull(x.id, MoveGuides.of(x.id))
            assertTrue(x.id, x.cue.isNotBlank() && x.muscles.isNotEmpty())
        }
    }

    @Test fun parallel_bars_and_rings_are_shown_in_3d() {
        listOf("pbar_l_sit", "pbar_swing", "pbar_handstand", "support_hold", "tuck_planche", "ring_muscle_up", "ring_row", "iron_cross", "skin_the_cat", "ring_planche")
            .forEach { assertTrue(it, MoveMotion.canShow(it)) }
    }

    @Test fun without_a_choice_nothing_changes() {
        Tier.entries.forEach { t -> CircuitMode.entries.forEach { m ->
            assertEquals(CircuitGenerator.generate(t, m, null), CircuitGenerator.generate(t, m, null, gear = GearFit.of(Athlete("a", "A"))))
        } }
    }

    @Test fun workouts_only_ask_for_what_the_athlete_has() {
        val sets = listOf(emptySet(), setOf(Equipment.BAR), setOf(Equipment.RINGS), setOf(Equipment.DIP_BARS), setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.RINGS))
        sets.forEach { owned ->
            val a = athlete(GearProfile(owned))
            val fit = GearFit.of(a)
            Tier.entries.forEach { t -> CircuitMode.entries.forEach { m ->
                val c = GenerateCircuitUseCase()(a, t, m)
                c.blocks.forEach { b ->
                    b.items.forEach { assertTrue("$owned $t $m ${it.exercise.id}", fit.can(ExerciseCatalog.find(it.exercise.id)!!)) }
                    assertEquals("$owned $t $m twice the same", b.items.size, b.items.map { it.exercise.id }.toSet().size)
                }
            } }
        }
    }

    @Test fun an_easier_replacement_is_a_weaker_opponent() {
        val none = GenerateCircuitUseCase()(athlete(GearProfile(emptySet())), Tier.ADVANCED, CircuitMode.STRENGTH)
        val all = GenerateCircuitUseCase()(athlete(null), Tier.ADVANCED, CircuitMode.STRENGTH)
        assertEquals(all.rating - CircuitGenerator.EASIER_GEAR_RATING, none.rating)
    }

    private val heavy = GearProfile(setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.WEIGHT), addWeight = true, maxKg = 10.0)

    @Test fun weight_is_added_only_for_those_strong_enough_who_want_it() {
        fun weighted(a: Athlete) = items(a, a.tier, CircuitMode.STRENGTH).filter { it.exercise.loadKg > 0 }.map { it.exercise.id }
        assertEquals(setOf("weighted_pullup", "weighted_dip", "weighted_pistol"), weighted(athlete(heavy)).toSet())
        assertEquals(emptyList<String>(), weighted(athlete(heavy.copy(addWeight = false))))
        assertFalse("weighted_pullup" in weighted(athlete(heavy, pullUps = 8.0)))
        assertEquals("under 18", emptyList<String>(), weighted(athlete(heavy, body = BodyProfile(birthYear = currentYear() - 16))))
        assertTrue(items(athlete(heavy), Tier.ADVANCED, CircuitMode.ENDURANCE).none { it.exercise.loadKg > 0 })
    }

    @Test fun the_weight_follows_the_last_session() {
        fun after(kg: Double, total: Int) = athlete(heavy, workouts = listOf(WorkoutRecord(
            "w", "c", Tier.ADVANCED, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, 0,
            items = listOf(ExerciseLog("weighted_pullup", "Weighted pull-up", MeasureUnit.REPS, 20, total, 5, kg)),
        )))
        assertEquals(2.5, GearFit.nextLoad(athlete(heavy), "weighted_pullup"), 0.0)
        assertEquals(5.0, GearFit.nextLoad(athlete(heavy, pullUps = 16.0), "weighted_pullup"), 0.0)
        assertEquals(7.5, GearFit.nextLoad(after(5.0, 20), "weighted_pullup"), 0.0)
        assertEquals(5.0, GearFit.nextLoad(after(5.0, 15), "weighted_pullup"), 0.0)
        assertEquals(2.5, GearFit.nextLoad(after(5.0, 8), "weighted_pullup"), 0.0)
        assertEquals("never above what they own", 10.0, GearFit.nextLoad(after(10.0, 20), "weighted_pullup"), 0.0)
        assertEquals("Weighted pull-up +7.5 kg", items(after(5.0, 20), Tier.ADVANCED, CircuitMode.STRENGTH).first { it.exercise.id == "weighted_pullup" }.exercise.name)
    }

    @Test fun the_skill_tree_keeps_its_first_skills_and_grows() {
        val first = listOf("crow", "wall_handstand", "lsit_20", "pistol", "muscle_up", "freestanding_handstand", "human_flag", "back_lever", "front_lever", "straddle_planche", "one_arm_pullup", "full_planche", "maltese")
        assertEquals(first, SkillCatalog.skills.take(13).map { it.id })
        assertEquals(SkillCatalog.skills.size, SkillCatalog.skills.map { it.id }.toSet().size)
        SkillFamily.entries.forEach { f -> assertTrue(f.name, SkillCatalog.skills.count { it.family == f } >= 4) }
        // Every condition can be met: it names a real skill that isn't rarer.
        SkillCatalog.skills.forEach { s -> s.prerequisites.map(SkillCatalog::byId).forEach { assertTrue(s.id, it.rarity <= s.rarity && it.minTier <= s.minTier) } }
        assertTrue(SkillCatalog.skills.none { it.rarity == Rarity.ELITE && it.minTier < Tier.ADVANCED })
    }

    @Test fun a_weighted_skill_counts_only_with_its_weight() {
        fun with(kg: Double) = athlete(null, body = BodyProfile(weightKg = 80.0), workouts = listOf(WorkoutRecord(
            "w", "c", Tier.ADVANCED, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, 0,
            items = listOf(ExerciseLog("weighted_pullup", "x", MeasureUnit.REPS, 5, 5, 5, kg)),
        )))
        val light = SkillPaths.of(with(5.0), "weighted_pullup", 0)
        assertEquals("Weighted pull-up +20 kg", light.steps.last().exercise.name)
        assertFalse(light.steps.last().done)
        assertTrue(SkillPaths.of(with(20.0), "weighted_pullup", 0).steps.last().done)
    }
}
