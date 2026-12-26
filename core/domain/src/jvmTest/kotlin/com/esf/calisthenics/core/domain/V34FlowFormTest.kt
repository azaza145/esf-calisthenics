package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.FlowCounter
import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.FlowSet
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.SetForm
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The form of each rep and the history of Free Flow. */
class V34FlowFormTest {
    private val day = 86_400_000L

    private fun form(depth: List<Int>, ms: List<Int> = depth.map { 1500 }, halves: Int = 0, sag: Int? = null) = SetForm(ms, depth, halves, sag)
    private fun notes(f: SetForm, m: FlowMove = FlowMove.PUSH_UP) = FlowForm.notes(m, f).map { it.text }
    private fun draft(at: Long, vararg sets: Pair<FlowMove, Int>) = FlowDraft(at - 60_000, at, sets.map { (m, n) -> FlowEntry(m.name, n, 20, form(List(n) { 300 })) })

    @Test fun `every counted rep of the camera is measured`() {
        val c = FlowCounter(); val smooth = PoseSmoother()
        var t = 0L
        while (true) { c.feed(smooth.smooth(FlowReplay.frame(t) ?: break, t), t); t += 50 }
        c.next()
        assertEquals(listOf(5, 6, 4), c.sets.map { it.count })
        c.sets.forEach { s ->
            val f = FlowWorkout.entry(s).form
            assertNotNull("${s.move}", f)
            assertEquals("${s.move}: one measure for each rep", s.count, f!!.depth.size)
            assertEquals(s.count, f.ms.size)
            assertTrue("${s.move}: depth ${f.depth}", f.depth.all { it in 100..900 })
            assertTrue("${s.move}: the same drawn rep again and again ${f.depth}", FlowForm.shortReps(f).isEmpty())
            assertTrue("${s.move}: ${f.ms}", FlowForm.pace(f)!! in 0.5..6.0)
        }
        assertNotNull("push-ups have a line from the shoulders to the feet", FlowWorkout.entry(c.sets[0]).form!!.sag)
        assertNull("squats don't", FlowWorkout.entry(c.sets[1]).form!!.sag)
    }

    @Test fun `a hold has no reps to measure`() {
        assertNull(FlowForm.of(FlowSet(FlowMove.PLANK, 40, 0, 40_000)))
    }

    @Test fun `reps that get shorter are said once, with how much`() {
        assertEquals(listOf("Every rep went as far as the others."), notes(form(List(8) { 300 + it % 3 * 5 })))
        val fading = notes(form(listOf(300, 300, 300, 295, 280, 260, 230, 210, 190)))
        assertEquals(1, fading.size)
        assertTrue(fading[0], fading[0].startsWith("The last reps were 30% shorter than the first ones."))
        assertEquals(listOf("Rep 4 was shorter than the others."), notes(form(listOf(300, 300, 300, 150, 300, 300, 300, 300, 300))))
        assertEquals(listOf("2 reps were shorter than the others: 3, 5."), notes(form(listOf(300, 300, 150, 300, 150, 300, 300, 300, 300))))
        assertTrue("three reps say nothing", notes(form(listOf(300, 200, 100))).isEmpty())
    }

    @Test fun `slowing down is a hard set, not a mistake, and the pause before the first rep is left out`() {
        val hard = FlowForm.notes(FlowMove.SQUAT, form(List(9) { 300 }, ms = listOf(4000, 1000, 1000, 1000, 1000, 1100, 1300, 1500, 1700)))
        assertTrue(hard.all { it.good })
        assertEquals("You slowed down by 60% at the end: this set was hard for you.", hard.last().text)
        assertEquals(1, notes(form(List(9) { 300 }, ms = listOf(4000) + List(8) { 1000 })).size)
        assertEquals(1.0, FlowForm.pace(form(List(9) { 300 }, ms = listOf(4000) + List(8) { 1000 }))!!, 0.001)
    }

    @Test fun `half reps and hips`() {
        assertEquals(listOf("2 half reps were not counted."), notes(form(List(8) { 300 }, halves = 2)))
        assertTrue(notes(form(List(8) { 300 }, sag = 130)).single().startsWith("Your hips hung down."))
        assertTrue(notes(form(List(8) { 300 }, sag = -130)).single().startsWith("Your hips were too high."))
        assertEquals("a small bend is normal", listOf("Every rep went as far as the others."), notes(form(List(8) { 300 }, sag = 60)))
        assertEquals("a name put right: squats have no such line", listOf("Every rep went as far as the others."), notes(form(List(8) { 300 }, sag = 130), FlowMove.SQUAT))
    }

    @Test fun `the history keeps each training once, movement by movement`() {
        var g = FlowHistory.add(GrowthState(), draft(10 * day, FlowMove.PUSH_UP to 10, FlowMove.SQUAT to 20, FlowMove.PUSH_UP to 8))
        val again = FlowHistory.add(g, draft(10 * day, FlowMove.PUSH_UP to 10))
        assertEquals("saved twice is one training", g, again)
        g = FlowHistory.add(g, draft(12 * day, FlowMove.PULL_UP to 5, FlowMove.PUSH_UP to 12, FlowMove.PUSH_UP to 0))
        assertEquals(listOf(FlowMove.PULL_UP, FlowMove.PUSH_UP, FlowMove.SQUAT), FlowHistory.moves(g))
        val days = FlowHistory.days(g, FlowMove.PUSH_UP)
        assertEquals(listOf(10, 12), days.map { it.best })
        assertEquals(listOf(18, 12), days.map { it.total })
        assertEquals("in the order they were done", listOf(10, 8), days[0].sets.map { it.count })
        assertEquals(30 to 0, FlowHistory.months(g, FlowMove.PUSH_UP, 13 * day))
        assertEquals(12 to 18, FlowHistory.months(g, FlowMove.PUSH_UP, 41 * day))
    }

    @Test fun `the history stays small`() {
        var g = GrowthState()
        for (i in 1..200) g = FlowHistory.add(g, draft(i * day, FlowMove.PUSH_UP to 10, FlowMove.SQUAT to 10, FlowMove.PULL_UP to 5, FlowMove.DIP to 5))
        assertEquals(FlowHistory.MAX, g.flow.size)
        assertEquals("the newest training is there", 200 * day, g.flow.first().atMillis)
        assertEquals("only the newest sets keep every rep", FlowHistory.MAX_FORMS, g.flow.count { it.form != null })
        val size = Json.encodeToString(GrowthState.serializer(), g).length
        assertTrue("$size characters", size < 80_000)
    }

    @Test fun `a file from before the history is still read`() {
        val g = Json.decodeFromString(GrowthState.serializer(), """{"gems":12}""")
        assertTrue(g.flow.isEmpty())
        assertFalse(FlowEntry("PUSH_UP", 5, 9).form != null)
    }
}
