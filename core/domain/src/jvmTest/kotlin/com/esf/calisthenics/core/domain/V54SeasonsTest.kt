package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.YearSeason
import com.esf.calisthenics.core.domain.growth.Seasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V54SeasonsTest {
    @Test fun theNorthAndTheSouthAreHalfAYearApart() {
        val north = (1..12).map { Seasons.of(it, "Africa/Casablanca") }
        assertEquals(listOf(YearSeason.WINTER, YearSeason.WINTER, YearSeason.SPRING), north.take(3))
        assertEquals(YearSeason.WINTER, north[11])
        assertEquals(3, north.count { it == YearSeason.AUTUMN })
        for (zone in listOf("Australia/Sydney", "America/Argentina/Cordoba", "Africa/Johannesburg", "Pacific/Auckland"))
            for (m in 1..12) assertEquals("$zone $m", north[(m + 5) % 12], Seasons.of(m, zone))
    }

    @Test fun anUnknownZoneIsNorthernAndTheTropicsStayGreen() {
        assertEquals(YearSeason.SUMMER, Seasons.of(7, "GMT"))
        assertEquals(YearSeason.SUMMER, Seasons.of(7, ""))
        for (m in 1..12) assertEquals(YearSeason.SUMMER, Seasons.of(m, "Asia/Singapore"))
        assertEquals(YearSeason.SUMMER, Seasons.of(7, "Australia/Darwin"))
    }

    @Test fun theSunRisesClimbsAndSets() {
        for (s in YearSeason.entries) {
            assertEquals(0f, s.sunHeight(s.sunrise), 0.1f)
            assertEquals(0f, s.sunHeight(s.sunset), 0.1f)
            assertEquals(s.noonHeight, s.sunHeight((s.sunrise + s.sunset) / 2), 0.2f)
            assertTrue(s.sunHeight(0) < -18 && s.sunHeight(24 * 60 - 1) < -18)
            // No jumps, also around midnight.
            for (m in 0 until 24 * 60) assertEquals("$s $m", s.sunHeight(m), s.sunHeight((m + 1) % (24 * 60)), 0.5f)
        }
        assertTrue(YearSeason.SUMMER.noonHeight > YearSeason.WINTER.noonHeight)
    }
}
