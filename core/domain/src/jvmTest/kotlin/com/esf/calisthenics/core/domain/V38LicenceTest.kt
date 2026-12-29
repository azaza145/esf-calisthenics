package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.story.Licences
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V38LicenceTest {
    private val none = GrowthState()
    private val kai = Json { ignoreUnknownKeys = true }.decodeFromString(Athlete.serializer(), File("../../.github/fixtures/athlete.json").readText())

    @Test fun `a new athlete has an empty licence and nothing invented`() {
        val l = Licences.of(Athlete("a", "Kai"), none)
        assertEquals(1, l.bars)
        assertNull(l.speciality)
        assertTrue(l.records.isEmpty() && l.history.isEmpty())
        assertEquals("No judged match yet", l.matches)
    }

    @Test fun `it has the number of the passport and the best results first`() {
        val l = Licences.of(kai, none)
        assertEquals(Passports.number(kai.id), l.passport.number)
        val order = listOf("V", "IV", "III", "II", "I", null)
        assertEquals(l.records.map { order.indexOf(it.rank) }.sorted(), l.records.map { order.indexOf(it.rank) })
        assertTrue(l.speciality!!.startsWith(l.records.first().name))
        assertEquals(l.records.size, l.records.map { it.name }.distinct().size)
    }

    @Test fun `history is newest first and only what has a day`() {
        val l = Licences.of(kai.copy(unlockedSkills = listOf(SkillUnlock("muscle_up", 1, atMillis = Long.MAX_VALUE / 2))), none)
        assertEquals("Skill mastered", l.history.first().detail)
        assertEquals(l.history.sortedByDescending { it.atMillis }, l.history)
    }

    @Test fun `estimated results are no records and the body is never on it`() {
        val guessed = kai.copy(assessment = kai.assessment!!.copy(estimated = true), verification = null, verifications = emptyList(), workouts = emptyList())
        assertTrue(Licences.of(guessed, none).records.isEmpty())
        assertEquals(Licences.of(kai, none), Licences.of(kai.copy(body = BodyProfile(birthYear = 1989, heightCm = 183, weightKg = 91.0)), none))
        assertEquals(4, Licences.of(kai.copy(tier = Tier.LEGEND), none).bars)
    }
}
