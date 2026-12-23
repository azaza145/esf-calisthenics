package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitAndSkillTest {
    @Test fun `each tier uses its own progression`() {
        val b = CircuitGenerator.generate(Tier.BEGINNER, CircuitMode.STRENGTH, null)
        val l = CircuitGenerator.generate(Tier.LEGEND, CircuitMode.STRENGTH, null)
        assertNotEquals(b.blocks[0].items.map { it.exercise.id }, l.blocks[0].items.map { it.exercise.id })
        assertTrue(l.rating > b.rating)
    }

    @Test fun `hybrid has a strength block and a conditioning block`() {
        val h = CircuitGenerator.generate(Tier.ADVANCED, CircuitMode.HYBRID, null)
        assertEquals(2, h.blocks.size)
        assertEquals(1550, h.rating)
    }

    @Test fun `overload grows targets`() {
        val first = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.ENDURANCE, null, sessionsCompleted = 0)
        val later = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.ENDURANCE, null, sessionsCompleted = 6)
        assertTrue(later.blocks[0].items.sumOf { it.target } > first.blocks[0].items.sumOf { it.target })
    }

    @Test fun `catalog has exactly one rare and one ultra rare`() {
        assertEquals(1, SkillCatalog.skills.count { it.rarity == Rarity.RARE })
        assertEquals(1, SkillCatalog.skills.count { it.rarity == Rarity.ULTRA_RARE })
    }

    @Test fun `ultra rare is hidden until legend and needs proof`() {
        val maltese = SkillCatalog.byId("maltese")
        val advanced = Athlete("a", "A", tier = Tier.ADVANCED, rating = 2100)
        assertEquals(SkillStatus.Hidden, SkillEngine.status(maltese, advanced))

        val legend = Athlete(
            "a", "A", tier = Tier.LEGEND, rating = 2100,
            unlockedSkills = listOf("full_planche", "front_lever").map { SkillUnlock(it, 5, null, 0) },
        )
        assertEquals(SkillStatus.Available, SkillEngine.status(maltese, legend))
        assertTrue(SkillEngine.validateClaim(maltese, legend, 3, null) is SkillEngine.ClaimResult.Rejected)
        assertEquals(SkillEngine.ClaimResult.Success(10_000), SkillEngine.validateClaim(maltese, legend, 3, "https://video"))
    }

    @Test fun `rare needs prerequisites`() {
        val planche = SkillCatalog.byId("full_planche")
        val s = SkillEngine.status(planche, Athlete("a", "A", tier = Tier.ADVANCED, rating = 1800))
        assertTrue(s is SkillStatus.Locked && s.reasons.size == 2)
    }
}
