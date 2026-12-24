package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.domain.story.CaseFiles
import com.esf.calisthenics.core.domain.story.EliteProfiles
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V18OpenEditionTest {
    private val newcomer = Athlete("a", "Kai")

    @After fun close() { OpenEdition.on = false }

    @Test fun off_by_default() {
        assertFalse(OpenEdition.on)
        assertFalse(OpenEdition.canCompete(newcomer))
        assertTrue(SkillCatalog.skills.any { SkillEngine.status(it, newcomer) == SkillStatus.Hidden })
        assertFalse(EliteProfiles.of(newcomer, GrowthState(), 100).elite)
        assertEquals(0, Season.level(0))
    }

    @Test fun nothing_is_locked_for_a_newcomer() {
        OpenEdition.on = true
        SkillCatalog.skills.forEach { assertEquals(it.name, SkillStatus.Available, SkillEngine.status(it, newcomer)) }
        assertTrue(OpenEdition.canCompete(newcomer))
        assertEquals(Tier.entries.toList(), GenerateCircuitUseCase().selectableTiers(newcomer))
        assertEquals(CaseFiles.CLUES, CaseFiles.cluesFound(newcomer, GrowthState(), 1))
        assertEquals(Season.LEVELS, Season.level(0))
        EliteProfiles.of(newcomer, GrowthState(), 100).let { assertTrue(it.elite && it.inventor) }
    }

    /** Open means available, not done: a skill still has to be performed to count. */
    @Test fun a_skill_is_still_earned() {
        OpenEdition.on = true
        val skill = SkillCatalog.byId("full_planche")
        assertTrue(SkillEngine.validateClaim(skill, newcomer, skill.target - 1, "x") is SkillEngine.ClaimResult.Rejected)
        assertTrue(SkillEngine.validateClaim(skill, newcomer, skill.target, "x") is SkillEngine.ClaimResult.Success)
    }

    @Test fun the_shop_is_stocked_and_gems_come_once() {
        val g = OpenEdition.stock(GrowthState(gems = 5))
        assertTrue(g.owned.containsAll(Cosmetics.all.map { it.id }))
        assertEquals(OpenEdition.GEMS + 5, g.gems)
        assertEquals(0, OpenEdition.stock(g.copy(gems = 0)).gems)
    }
}
