package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.InsideBody
import com.esf.calisthenics.core.domain.body.InsideDepth
import com.esf.calisthenics.core.domain.body.InsideStage
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.Pause
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V52InsideBodyTest {
    private val day = 86_400_000L
    private val now = 20_000L * day + day / 2

    private fun log(id: String, best: Int) = ExerciseCatalog.find(id)!!.let { ExerciseLog(id, it.name, it.unit, best * 3, best * 3, best) }
    private fun workout(daysAgo: Int, mode: CircuitMode = CircuitMode.STRENGTH, vararg logs: ExerciseLog, suspicious: Boolean = false) =
        WorkoutRecord("w$daysAgo", "Test", Tier.BEGINNER, mode, 1.0, 50, 1000, 1000, now - daysAgo * day, items = logs.toList(), suspicious = suspicious)
    private fun athlete(w: List<WorkoutRecord>, pauses: List<Pause> = emptyList()) = Athlete("a", "Test", workouts = w, pauses = pauses)
    /** Two days in each of the last [weeks] weeks. */
    private fun weeks(weeks: Int, mode: CircuitMode = CircuitMode.STRENGTH, vararg logs: ExerciseLog) =
        (0 until weeks).flatMap { listOf(workout(it * 7 + 1, mode, *logs), workout(it * 7 + 4, mode, *logs)) }
    private fun of(a: Athlete) = InsideBody.of(a, now).associateBy { it.depth }

    @Test fun withoutWorkoutsNothingIsClaimed() {
        for (l in InsideBody.of(athlete(emptyList()), now)) {
            assertEquals(InsideStage.START, l.stage)
            assertEquals(0, l.of)
            assertTrue(l.yours, l.yours.startsWith("Your own weeks will be counted"))
        }
    }

    @Test fun everyDepthIsDeeperThanTheOneBefore() {
        assertEquals(listOf("1 mm", "0.3 mm", "0.08 mm", "0.04 mm", "0.002 mm"), InsideDepth.entries.map { it.size })
        InsideDepth.entries.zipWithNext { a, b -> assertTrue(a.micrometres > b.micrometres) }
        for (d in InsideDepth.entries) {
            assertTrue(d.name, d.from < d.to && d.well > d.from && d.well <= d.weeks)
            assertTrue(d.headline, d.headline.split(' ').size in 2..5)
            for (t in listOf(d.story, d.helps, d.studied)) assertTrue(t, "—" !in t)
        }
    }

    @Test fun theKindOfWorkDecidesTheDepth() {
        val hard = of(athlete(weeks(10, CircuitMode.STRENGTH, log("pullup", 5))))
        assertEquals(InsideStage.WELL, hard.getValue(InsideDepth.NERVE).stage)
        assertEquals("Well trained for 10 weeks", hard.getValue(InsideDepth.NERVE).title)
        assertEquals(InsideStage.UNDER_WAY, hard.getValue(InsideDepth.TENDON).stage)
        assertEquals(InsideStage.UNDER_WAY, hard.getValue(InsideDepth.FIBRES).stage)
        assertEquals(0, hard.getValue(InsideDepth.HEART).trained)
        assertEquals("No week with 2 days of conditioning yet. The first one starts the count.", hard.getValue(InsideDepth.HEART).yours)

        val long = of(athlete(weeks(10, CircuitMode.ENDURANCE, log("jumping_jack", 30))))
        assertEquals(InsideStage.WELL, long.getValue(InsideDepth.POWER).stage)
        assertEquals(0, long.getValue(InsideDepth.FIBRES).trained)
        assertEquals("the heart takes months", InsideStage.START, long.getValue(InsideDepth.HEART).stage)
        assertEquals(10, long.getValue(InsideDepth.HEART).trained)
    }

    @Test fun holdsReachTheTendonAndStretchesReachNothing() {
        assertEquals(9, of(athlete(weeks(9, CircuitMode.STRENGTH, log("support_hold", 20)))).getValue(InsideDepth.TENDON).trained)
        assertEquals(0, of(athlete(weeks(9, CircuitMode.STRENGTH, log("plank", 60)))).getValue(InsideDepth.TENDON).trained)
        assertTrue(InsideBody.of(athlete(weeks(9, CircuitMode.STRENGTH, log("forward_fold", 40))), now).all { it.trained == 0 })
    }

    @Test fun aWeekNeedsTwoDaysAndTheSentenceCountsThem() {
        // Two workouts on one day are one day.
        val oneDay = listOf(workout(1), workout(1), workout(9), workout(11), workout(80))
        val l = of(athlete(oneDay)).getValue(InsideDepth.FIBRES)
        assertEquals(1 to 12, l.trained to l.of)
        assertEquals("1 of the last 12 weeks had 2 days or more of strength work.", l.yours)
        assertEquals("only the last 26 weeks", 26, of(athlete(listOf(workout(700)))).getValue(InsideDepth.FIBRES).of)
        assertEquals(0, of(athlete(listOf(workout(1, suspicious = true), workout(2, suspicious = true)))).getValue(InsideDepth.FIBRES).of)
    }

    @Test fun aPauseIsNotAMissedWeek() {
        val w = weeks(8).filter { (now - it.atMillis) / day !in 7..27 }
        val today = now / day
        assertEquals(5 to 8, of(athlete(w)).getValue(InsideDepth.FIBRES).let { it.trained to it.of })
        assertEquals(5 to 5, of(athlete(w, listOf(Pause(PauseReason.ILLNESS, today - 27, today - 6)))).getValue(InsideDepth.FIBRES).let { it.trained to it.of })
    }
}
