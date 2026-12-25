package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.LevelRoad
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.EliteProfiles
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V17ProfileAndLevelsTest {
    private val today = 1000L
    private val moves = ExerciseCatalog.builtIn.take(10).map { it.id }

    private fun workout(daysAgo: Int, ids: List<String>) = WorkoutRecord(
        "w$daysAgo", "Any", Tier.ADVANCED, CircuitMode.STRENGTH, 1.0, 1, 1000, 1000, (today - daysAgo) * DAY_MS,
        items = ids.map { ExerciseLog(it, it, MeasureUnit.REPS, 60, 60, 60) },
    )

    private val steady = (0..27).filter { it % 7 < 3 }
    private val star = Athlete("a", "Test", tier = Tier.ADVANCED, verified = true, workouts = steady.map { workout(it, moves) })
    private fun elite(a: Athlete) = EliteProfiles.of(a, GrowthState(), today).elite

    @Test fun elite_needs_every_condition() {
        assertTrue(elite(star))
        assertFalse(elite(star.copy(verified = false)))
        assertFalse(elite(star.copy(tier = Tier.INTERMEDIATE)))
        assertFalse(elite(star.copy(reviewFlags = listOf("PULL_UPS:X"))))
        assertFalse(elite(star.copy(workouts = steady.map { workout(it, moves.take(5)) })))
        assertFalse(EliteProfiles.of(star, GrowthState(), today + 60).elite) // stopped training
    }

    @Test fun an_inventor_names_describes_and_trains_the_movement() {
        val own = Exercise("mine", "Moon walk dip", Domain.PUSH, MeasureUnit.REPS, "Dip while walking your hands along the bar", custom = true)
        fun inventor(x: Exercise, days: List<Int>) = EliteProfiles.of(Athlete("a", "T", customExercises = listOf(x), workouts = days.map { workout(it, listOf("mine")) }), GrowthState(), today).inventor
        assertTrue(inventor(own, listOf(1, 3, 5)))
        assertFalse(inventor(own, listOf(1, 3)))
        assertFalse(inventor(own, listOf(1, 1, 1)))
        assertFalse(inventor(own.copy(name = "Pull up"), listOf(1, 3, 5)))
        assertFalse(inventor(own.copy(cue = ""), listOf(1, 3, 5)))
    }

    private fun atLevel(l: Int) = Athlete("a", "Test", tier = Tier.INTERMEDIATE, verified = true, totalXp = XpEngine.totalXpForLevel(l))

    @Test fun higher_stages_ask_more_and_give_more() {
        val s = LevelRoad.stages
        s.zipWithNext().forEach { (a, b) ->
            assertTrue(b.questLoadPercent > a.questLoadPercent && b.questGems > a.questGems && b.discountPercent > a.discountPercent && b.freeTests >= a.freeTests)
        }
        assertEquals("Newcomer", LevelRoad.stage(atLevel(4)).name)
        assertEquals("Regular", LevelRoad.stage(atLevel(5)).name)
        assertEquals("Titan", LevelRoad.stage(atLevel(90)).name)
        val normalDay = (0L..6L).first { DailyQuest.kind(star, GrowthState(), it).title == "Daily quest" }
        fun squats(l: Int) = DailyQuest.targets(atLevel(l), GrowthState(), normalDay).getValue("SQUATS")
        assertEquals(45, squats(1))
        assertTrue(squats(30) > squats(1))
    }

    @Test fun level_rewards_are_paid_once() {
        val a = atLevel(10)
        val g = LevelRoad.claimAll(a, GrowthState())
        assertEquals(9, LevelRoad.rewards.count { LevelRoad.claimed(g, it) })
        assertTrue("frame_ember" in g.owned)
        assertEquals(2, g.streakFreezes)
        assertEquals(g, LevelRoad.claimAll(a, g))
        assertEquals(listOf(11), LevelRoad.ready(atLevel(11), g).map { it.level })
        LevelRoad.rewards.mapNotNull { r -> r.cosmetic?.let { it to r.level } }.forEach { (id, l) -> assertEquals(l, Cosmetics.byId(id)!!.level) }
    }

    @Test fun level_items_are_never_sold_and_discounts_apply() {
        assertNull(Cosmetics.buy(GrowthState(gems = 99_999), Cosmetics.byId("aura_blood")!!, true, 30))
        val aura = Cosmetics.byId("aura_sakura")!!
        assertEquals(270, Cosmetics.price(aura, 10))
        assertEquals(0, Cosmetics.buy(GrowthState(gems = 270), aura, false, 10)!!.gems)
        assertEquals(2, Entitlements.verifiesLeft(GrowthState(), 0, LevelRoad.stage(10).freeTests))
    }
}
