package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.story.ChapterPanel.Kind
import com.esf.calisthenics.core.domain.story.WeekChapter
import com.esf.calisthenics.core.domain.story.WeekChapters
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.DuelRecord
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class V53WeekChapterTest {
    private val monday = LocalDate.of(2026, 9, 14).toEpochDay()
    private val later = monday + 100
    private val none = GrowthState()
    private fun at(day: Long, hour: Int) = day * 86_400_000L + hour * 3_600_000L
    private fun log(id: String, best: Int, name: String = id, load: Double = 0.0) = ExerciseLog(id, name, MeasureUnit.REPS, best * 3, best * 3, best, load)
    private fun workout(day: Long, hour: Int = 18, vararg items: ExerciseLog = arrayOf(log("pullup", 8, "Pull-up")), quick: Boolean = false) =
        WorkoutRecord("w$day-$hour", "Strength", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 80, 1000, 1000, at(day, hour), 1800, items = items.toList(), suspicious = quick)
    private fun athlete(vararg w: WorkoutRecord) = Athlete("me", "Anna", workouts = w.sortedByDescending { it.atMillis })
    private fun chapter(a: Athlete, start: Long = monday, today: Long = later, g: GrowthState = none) = WeekChapters.of(a, g, start, today)

    @Test fun nothingToTellWithoutTraining() {
        assertNull(chapter(Athlete("me", "Anna")))
        assertTrue(WeekChapters.weeks(Athlete("me", "Anna"), none, later).isEmpty())
        assertNull(chapter(athlete(workout(monday, quick = true))))
    }

    @Test fun theFirstWeek() {
        val c = chapter(athlete(workout(monday + 1, 7)))!!
        assertEquals(1 to "Day one", c.number to c.title)
        assertEquals("Tuesday, 7 am. The first page.", c.panels.first().line)
        assertEquals(listOf(Kind.OPENING, Kind.EFFORT, Kind.CLOSING), c.panels.map { it.kind })
        assertEquals("Pull-up. 8 reps, one go.", c.panels[1].line)
        assertEquals("14 to 20 Sep 2026", c.dates)
    }

    @Test fun aBestIsTheKeyMomentAndNeedsAnOlderResult() {
        val a = athlete(workout(monday - 7), workout(monday, 7, log("pushup", 20, "Push-up"), log("pullup", 8, "Pull-up")), workout(monday + 2, 19, log("pullup", 10, "Pull-up")))
        val c = chapter(a)!!
        val key = c.panels.single { it.importance == 3 }
        assertEquals("Pull-up: from 8 to 10 reps.", key.line)
        assertEquals("pullup" to "10 reps", key.moveId to key.big)
        assertEquals(19, key.hour)
        assertEquals("Past the old mark", c.title)
        // Told in the order it happened, with the day of rest in between.
        assertEquals(listOf(Kind.OPENING, Kind.EFFORT, Kind.REST, Kind.TURN, Kind.CLOSING), c.panels.map { it.kind })
        assertEquals("Tuesday. Rest is part of it.", c.panels[2].line)
        // Another weight is another exercise.
        assertTrue(chapter(athlete(workout(monday - 7), workout(monday, 7, log("pullup", 10, load = 5.0))))!!.panels.none { it.kind == Kind.TURN })
    }

    @Test fun aTestResultCountsAsTheOldMark() {
        val a = athlete(workout(monday, 7, log("pullup", 10))).copy(performances = listOf(PerformanceEntry("pullups_consecutive", value = 12.0, atMillis = at(monday - 3, 9), source = PerformanceSource.VERIFICATION)))
        assertTrue(chapter(a)!!.panels.none { it.kind == Kind.TURN })
    }

    @Test fun aSkillLeadsAndGivesItsName() {
        val a = athlete(workout(monday - 7), workout(monday, 7, log("pullup", 12, "Pull-up"))).copy(unlockedSkills = listOf(SkillUnlock("front_lever", 5, atMillis = at(monday, 8))))
        val c = chapter(a)!!
        assertEquals("Front lever", c.title.lowercase().replaceFirstChar { it.uppercase() })
        assertEquals("front_lever", c.panels.single { it.importance == 3 }.moveId)
        // No day of rest between trainings: the best of the week is told too.
        assertEquals(2, c.panels.count { it.kind == Kind.TURN })
    }

    @Test fun theReturnIsWarmAndTheWeeksAreCounted() {
        val a = athlete(workout(monday - 35), workout(monday - 33), workout(monday, 6))
        val c = chapter(a)!!
        assertEquals(2 to "The return", c.number to c.title)
        assertEquals("Monday, 6 am. Back after 33 days.", c.panels.first().line)
        assertEquals(listOf(monday, monday - 35), WeekChapters.weeks(a, none, later))
    }

    @Test fun fullAndQuietWeeks() {
        fun week(start: Long, n: Int) = Array(n) { workout(start + it * 2L) }
        assertEquals("The fullest week yet", chapter(athlete(*week(monday - 7, 2), *week(monday, 3)))!!.title)
        assertEquals("A full week", chapter(athlete(*week(monday - 7, 4), *week(monday, 4)))!!.title)
        assertEquals("One quiet day", chapter(athlete(*week(monday - 7, 2), *week(monday, 1)))!!.title)
    }

    @Test fun duelsQuestsAndTheRunningWeek() {
        val duel = DuelRecord("r", "Rico", AssessmentTest.PULL_UPS, 14.0, 12.0, DuelOutcome.WIN, 1000, 1010, at(monday, 20))
        assertEquals("Duel won, 14 to 12.", chapter(athlete(workout(monday)).copy(duels = listOf(duel)))!!.panels.single { it.importance == 3 }.line)
        val quests = none.copy(story = StoryState(clearedDays = listOf(monday, monday + 1, monday + 9)))
        assertEquals("Daily quest cleared 2 times.", chapter(athlete(workout(monday)), g = quests)!!.panels.single { it.importance == 3 }.line)
        val c = chapter(athlete(workout(monday)), today = monday + 6)!!
        assertTrue(c.running)
        assertEquals("To be continued.", c.panels.last().line)
        assertFalse(chapter(athlete(workout(monday)), today = monday + 7)!!.running)
    }

    @Test fun theHourAndTheDayAreLocal() {
        val a = athlete(workout(monday - 1, 23))
        val c = WeekChapters.of(a, none, monday, later) { 2 * 3_600_000 }!!
        assertEquals("Monday, 1 am. The first page.", c.panels.first().line)
        assertEquals(1, c.panels.first().hour)
    }

    @Test fun aLaterWeekNeverRewritesAnOldPage() {
        val old = athlete(workout(monday - 7), workout(monday, 7, log("pullup", 10, "Pull-up")))
        val new = old.copy(workouts = listOf(workout(monday + 7, 7, log("pullup", 30, "Pull-up"))) + old.workouts)
        assertEquals(chapter(old), chapter(new))
    }

    @Test fun everyPageIsShortAndHasOneKeyMoment() {
        val names = listOf("Pull-up", "My very own exercise with a name that goes on and on and on", "A".repeat(70))
        val ids = listOf("pullup", "pushup", "own", "pistol_squat", "l_sit")
        val pages = mutableListOf<WeekChapter>()
        for (seed in 0 until 300) {
            val r = java.util.Random(seed.toLong())
            val w = Array(1 + r.nextInt(12)) { workout(monday - r.nextInt(40), r.nextInt(24), *Array(r.nextInt(4)) { log(ids[r.nextInt(5)], 1 + r.nextInt(30), names[r.nextInt(3)], r.nextInt(2) * 5.0) }) }
            val a = athlete(*w.distinctBy { it.id }.toTypedArray()).copy(
                unlockedSkills = if (r.nextInt(4) == 0) listOf(SkillUnlock("muscle_up", 1, atMillis = at(monday - r.nextInt(30), 9))) else emptyList(),
                performances = if (r.nextInt(3) == 0) listOf(PerformanceEntry("pullups_1min", value = 20.0, atMillis = at(monday - r.nextInt(30), 9), source = PerformanceSource.RECORD_ATTEMPT)) else emptyList(),
            )
            pages += WeekChapters.weeks(a, none, later).map { WeekChapters.of(a, none, it, later)!! }.also { l -> assertEquals((l.size downTo 1).toList(), l.map { it.number }) }
        }
        assertTrue(pages.size > 300)
        pages.forEach { c ->
            assertTrue("$c", c.panels.size in 3..5)
            assertEquals("$c", 1, c.panels.count { it.importance == 3 })
            assertEquals(Kind.OPENING to Kind.CLOSING, c.panels.first().kind to c.panels.last().kind)
            assertTrue(c.title.length <= 40)
            c.panels.forEach { p ->
                assertTrue(p.line, p.line.split(' ').size <= WeekChapters.MAX_WORDS && p.line.length <= 46)
                assertTrue(p.moveId == null || SkillPictograms.forSkill(p.moveId!!) != null)
                assertTrue(p.day in c.weekStartDay..c.weekStartDay + 6)
            }
        }
    }
}
