package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.story.WelcomeLines
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V24PassportTest {
    private val kai = Athlete("athlete-1", "Kai")

    @Test fun `the number is for life and hard to mix up`() {
        val n = Passports.number(kai.id)
        assertTrue(n, n.matches(Regex("ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}")))
        assertEquals(n, Passports.of(kai.copy(name = "Kai the second", rating = 2300, tier = Tier.LEGEND), GrowthState()).number)
        assertEquals(5_000, (1..5_000).map { Passports.number("athlete-$it") }.toSet().size)
        assertNotEquals(n, Passports.number("athlete-2"))
    }

    @Test fun `the code lines always have the same length, whatever the name`() {
        for (name in listOf("Kai", "", "أنور", "Jean-Éric  de la Très Longue Montagne Noire", "007")) {
            val code = Passports.of(kai.copy(name = name), GrowthState()).code
            code.forEach { assertTrue("$name: $it", it.length == Passports.CODE_LENGTH && it.matches(Regex("[A-Z0-9<]+"))) }
        }
        assertTrue(Passports.of(kai, GrowthState()).code[0].startsWith("A<ESFKAI<"))
    }

    @Test fun `stamps are only for what was done`() {
        assertTrue(Passports.stamps(kai, GrowthState()).isEmpty())
        val busy = kai.copy(verified = true, tier = Tier.ADVANCED, verifiedAtMillis = 5, streakDays = 12, unlockedSkills = listOf(SkillUnlock("muscle_up", 1, atMillis = 9)))
        val stamps = Passports.stamps(busy, GrowthState(story = StoryState(gatesClaimed = listOf("g1", "g2"))))
        assertEquals(listOf("Skill mastered", "Level verified", "2 gates", "Training streak"), stamps.map { it.detail })
    }

    @Test fun `age, height and weight are never on it`() {
        val body = BodyProfile(birthYear = 1989, heightCm = 183, weightKg = 91.0)
        assertEquals(Passports.of(kai, GrowthState()), Passports.of(kai.copy(body = body), GrowthState()))
        assertFalse(Passports.of(kai.copy(body = body), GrowthState()).spoken.contains("183"))
    }

    @Test fun `every level has its own words with the passport`() {
        assertEquals(8, Tier.entries.flatMap { WelcomeLines.forLevel(it) }.toSet().size)
        Tier.entries.forEach { t -> WelcomeLines.forLevel(t).forEach { assertTrue(it.id.startsWith(t.name.lowercase()) && "passport" in it.text) } }
    }
}
