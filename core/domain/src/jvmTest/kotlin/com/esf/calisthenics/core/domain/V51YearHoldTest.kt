package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.YearHolds
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.HoldDay
import com.esf.calisthenics.core.model.HoldRun
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.YearHold
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V51YearHoldTest {
    private fun YearHold.hold(day: Long, tenths: Int) = YearHolds.save(YearHolds.stop(YearHolds.begin(this, day), tenths))
    private val start = YearHolds.choose(null, "plank")

    @Test fun everyHoldExistsIsTimedAndHasADrawing() {
        YearHolds.choices.forEach {
            assertEquals(it.id, MeasureUnit.SECONDS, it.exercise.unit)
            assertEquals(it.id, 1, MoveGuides.of(it.id)!!.frames.size)
        }
        assertEquals(YearHolds.choices.size, YearHolds.choices.map { it.id }.toSet().size)
    }

    @Test fun triesAddUpToADayAndPayOnce() {
        val a = start.hold(100, 30)
        val b = a.state.hold(100, 40)
        assertFalse(b.finished)
        assertEquals(1, YearHolds.number(YearHolds.run(b.state), 100))
        val c = b.state.hold(100, 30)
        assertTrue(c.finished)
        assertEquals(YearHolds.XP, c.xp)
        assertEquals(1, c.mark!!.day)
        assertEquals("The first light is on. 10 seconds held, 4 s of them in one go.", c.mark!!.line)
        val d = c.state.hold(100, 200)
        assertEquals(0, d.xp)
        assertNull(d.mark)
        assertEquals(1, YearHolds.done(YearHolds.run(d.state)))
        assertEquals(200, YearHolds.best(YearHolds.run(d.state)))
    }

    @Test fun almostTenIsNotTen() = assertFalse(start.hold(1, 99).finished)

    @Test fun aLongBreakTakesNothingAway() {
        val a = start.hold(100, 100).state.hold(101, 100).state
        assertEquals(2, YearHolds.number(YearHolds.run(a), 101))
        assertEquals(3, YearHolds.number(YearHolds.run(a), 900))
        assertEquals(3, YearHolds.done(YearHolds.run(a.hold(900, 100).state)))
    }

    @Test fun anotherHoldKeepsTheOldDaysAndNeverPaysTwice() {
        val a = start.hold(100, 100).state
        val b = YearHolds.choose(a, "l_sit").hold(100, 100)
        assertTrue(b.finished)
        assertEquals(0, b.xp)
        assertEquals(1, YearHolds.done(YearHolds.run(b.state, "plank")))
        val back = YearHolds.choose(b.state, "plank").hold(101, 100)
        assertEquals(2, YearHolds.done(YearHolds.run(back.state)))
        assertEquals(YearHolds.XP, back.xp)
        assertEquals(2, back.state.runs.size)
    }

    @Test fun aTryCutOffIsKeptUntilItIsSettled() {
        val cut = YearHolds.seen(YearHolds.begin(start, 100), 50)
        val json = Json { ignoreUnknownKeys = true }
        val read = json.decodeFromString(GrowthState.serializer(), json.encodeToString(GrowthState.serializer(), GrowthState(yearHold = cut))).yearHold!!
        assertEquals(cut, read)
        assertFalse(read.waiting!!.stopped)
        assertEquals("a waiting try blocks another hold", read, YearHolds.choose(read, "l_sit"))
        assertEquals("and another clock", read, YearHolds.begin(read, 102))
        // Settled the next day, it still belongs to the day it was done.
        val s = YearHolds.save(YearHolds.correct(read, 60))
        assertEquals(110, YearHolds.held(YearHolds.run(s.state), 100))
        assertEquals(0, YearHolds.correct(read, -90).waiting!!.tenths)
        assertTrue(YearHolds.run(YearHolds.save(YearHolds.correct(read, -90)).state).days.isEmpty())
        assertEquals(start, YearHolds.drop(read))
        assertNull(json.decodeFromString(GrowthState.serializer(), "{}").yearHold)
    }

    @Test fun soreJointsHideTheHoldsThatLoadThem() {
        assertEquals(YearHolds.choices.size, YearHolds.offered(emptySet()).size)
        val wrist = YearHolds.offered(setOf(SoreArea.WRIST)).map { it.id }
        assertTrue("planche_lean" !in wrist && "wall_handstand" !in wrist && "plank" in wrist)
        val all = YearHolds.offered(SoreArea.entries.toSet())
        assertEquals(listOf("hollow_hold", "wall_sit"), all.map { it.id })
        assertEquals("Arms beside your body, lower back down", YearHolds.cue(YearHolds.choice("hollow_hold")!!, setOf(SoreArea.SHOULDER)))
    }

    @Test fun theYearInTheirOwnNumbers() {
        val r = HoldRun("full_planche", List(365) { HoldDay(100L + 2 * it, if (it < 200) listOf(40, 30, 30) else listOf(100)) })
        assertEquals("3,650", YearHolds.whole(YearHolds.allTenths(r)))
        val marks = YearHolds.marks(r)
        assertEquals(YearHolds.MARKS, marks.map { it.day })
        assertEquals("3,650 seconds, one day at a time. Your longest try went from 4 s on your first day to 10 s.", marks.last().line)
        assertEquals("Seven days done. Your longest try is 4 s.", marks[1].line)
        assertNull(YearHolds.next(r))
        assertEquals(YearHolds.bests(r), YearHolds.bests(r).sorted())
    }
}
