package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.story.WelcomeLine
import com.esf.calisthenics.core.domain.story.WelcomeLines
import com.esf.calisthenics.core.model.Athlete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V22WelcomeTest {
    private val new = Athlete("1", "Kai")
    private fun trained(ago: Long, streak: Int = 1) = new.copy(lastWorkoutEpochDay = 100 - ago, streakDays = streak)
    private fun group(a: Athlete, hour: Int, day: Long = 100) = WelcomeLines.pick(a, day, hour).id.substringBefore('_')

    @Test fun `the welcome fits the moment`() {
        assertEquals("first", group(new, 9))
        assertEquals("done", group(trained(0), 20))
        assertEquals("back", group(trained(9), 9))
        assertEquals("morning", group(trained(1), 8))
        assertEquals("day", group(trained(1), 14))
        assertEquals("evening", group(trained(1), 19))
        assertEquals("night", group(trained(1, streak = 9), 23))
        assertEquals("streak", group(trained(1, streak = 5), 14))
    }

    @Test fun `the name follows the greeting`() {
        assertEquals("Good morning, Kai. Go.", WelcomeLine("x", "Good morning. Go.").to(" Kai "))
        assertEquals("Good morning. Go.", WelcomeLine("x", "Good morning. Go.").to(""))
    }

    @Test fun `every line has its own file name and is short enough to listen to`() {
        assertEquals(WelcomeLines.all.size, WelcomeLines.all.map { it.id }.toSet().size)
        WelcomeLines.all.forEach { assertTrue(it.text, it.text.length in 20..110 && it.id.matches(Regex("[a-z]+_[0-9]"))) }
    }
}
