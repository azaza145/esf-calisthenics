package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingGoal
import com.esf.calisthenics.core.model.WorkoutRecord
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the first screen shows: the days of the week and the skill to go on with. */
class V27NavigationTest {
    private val day = LocalDate.of(2026, 12, 25).toEpochDay() // a Friday
    private val now = day * DAY_MS + 1

    private fun workout(d: Long, name: String = "c") = WorkoutRecord("w$d$name", name, Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 100, 1000, 1000, d * DAY_MS + 1)

    @Test
    fun `the week starts on Monday`() {
        for (d in day - 10..day + 10) assertEquals(LocalDate.ofEpochDay(d).dayOfWeek.value - 1, TrainingWeek.dayOfWeek(d))
    }

    @Test
    fun `only the workouts of this week are shown`() {
        val a = Athlete("a", "Test", workouts = listOf(workout(day), workout(day - 4), workout(day - 5)))
        assertEquals(listOf(true, false, false, false, true, false, false), TrainingWeek.trained(a, day))
        assertEquals(List(7) { false }, TrainingWeek.trained(Athlete("a", "Test"), day))
    }

    @Test
    fun `today's workout follows the goal`() {
        assertEquals(CircuitMode.STRENGTH, Athlete("a", "Test").recommendedMode())
        TrainingGoal.entries.forEach { g ->
            assertEquals(g.mode, Athlete("a", "Test", prefs = AvatarPrefs(goal = g)).recommendedMode())
        }
    }

    @Test
    fun `the skill trained last comes first`() {
        val a = Athlete("a", "Test", workouts = listOf(
            workout(day - 3, SkillPaths.name("pistol")), workout(day - 1, SkillPaths.name("muscle_up")), workout(day),
        ))
        assertEquals("muscle_up", SkillPaths.next(a, now)?.skillId)
    }

    @Test
    fun `an unlocked skill gives its place to another one`() {
        val a = Athlete("a", "Test", workouts = listOf(workout(day - 1, SkillPaths.name("muscle_up"))), unlockedSkills = listOf(SkillUnlock("muscle_up", 1, atMillis = now)))
        val next = SkillPaths.next(a, now)
        assertNotNull(next)
        assertNotEquals("muscle_up", next!!.skillId)
    }

    @Test
    fun `without a path yet it is the closest skill the athlete may see`() {
        val a = Athlete("a", "Test")
        val next = SkillPaths.next(a, now)!!
        assertNotEquals(SkillStatus.Hidden, SkillEngine.status(SkillCatalog.byId(next.skillId), a))
        val visible = SkillCatalog.skills.filter { SkillEngine.status(it, a) != SkillStatus.Hidden }
        assertTrue(visible.all { SkillPaths.of(a, it.id, now)!!.progress <= next.progress })
    }

    @Test
    fun `nothing is left when every skill is unlocked`() {
        assertNull(SkillPaths.next(Athlete("a", "Test", unlockedSkills = SkillCatalog.skills.map { SkillUnlock(it.id, 1, atMillis = now) }), now))
    }

    @Test
    fun `the equipment fits in a few words`() {
        fun words(vararg e: Equipment) = GearFit.summary(GearProfile(owned = e.toSet()))
        assertEquals("full park", GearFit.summary(null))
        assertEquals("no equipment", words())
        assertEquals("pull-up bar", words(Equipment.BAR))
        assertEquals("your 3 kinds of equipment", words(Equipment.BAR, Equipment.RINGS, Equipment.ROPE))
    }
}
