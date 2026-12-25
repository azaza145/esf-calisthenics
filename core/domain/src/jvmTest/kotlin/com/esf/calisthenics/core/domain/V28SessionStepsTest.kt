package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.training.SessionStep
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.SessionRun
import com.esf.calisthenics.core.model.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A workout done only with the one button of the lock screen, the widget or the pill. */
class V28SessionStepsTest {
    private val circuits = Tier.entries.flatMap { t -> CircuitMode.entries.map { m -> GenerateCircuitUseCase()(Athlete(id = "a", name = "Kai"), t, m) } }
    private fun begin(c: Circuit) = SessionRun(startedAt = 1_000, draft = c.blocks[0].items.map { it.target })

    @Test
    fun `the button alone brings every workout to its end`() {
        circuits.forEach { c ->
            var run = begin(c)
            var now = 1_000L
            var steps = 0
            while (run.endedAt == null) {
                val line = SessionSteps.line(c, run)
                val step = assertNotNull(line.step, "${c.name}: no way on")
                assertTrue(line.button.isNotBlank() && line.progress in 0f..1f)
                val before = SessionSteps.stamp(run)
                run = SessionSteps.take(step, c, run, now)
                assertNotEquals(before, SessionSteps.stamp(run).takeIf { run.endedAt == null }, "${c.name}: $step changed nothing")
                now += 40_000
                assertTrue(++steps < 500, "${c.name} never ends")
            }
            c.blocks.forEachIndexed { b, block -> if (block.format != BlockFormat.AMRAP) assertEquals(block.rounds, run.roundsLogged(b), "${c.name}, ${block.name}") }
            assertNull(SessionSteps.line(c, run).step)
        }
    }

    @Test
    fun `a rest that is over never logs a round by itself`() {
        val c = circuits.first { it.blocks[0].restSeconds > 0 && it.blocks[0].format != BlockFormat.EMOM && it.blocks[0].format != BlockFormat.AMRAP && it.blocks[0].rounds > 1 }
        var run = SessionSteps.take(SessionStep.START_BLOCK, c, begin(c), 2_000)
        run = SessionSteps.take(SessionStep.ROUND_DONE, c, run, 3_000)
        val line = SessionSteps.line(c, run)
        assertEquals(SessionStep.END_REST, line.step)
        assertEquals(3_000 + c.blocks[0].restSeconds * 1000L, line.restUntil)
        val later = SessionSteps.take(SessionStep.END_REST, c, run, 900_000)
        assertEquals(1, later.roundsLogged(0))
        assertNull(later.restUntil)
    }

    @Test
    fun `an AMRAP stops at twelve minutes, also from the lock screen`() {
        val c = circuits.first { it.blocks.any { b -> b.format == BlockFormat.AMRAP } }
        val b = c.blocks.indexOfFirst { it.format == BlockFormat.AMRAP }
        val run = begin(c).copy(block = b, draft = c.blocks[b].items.map { it.target }, blockStartedAt = mapOf(b to 5_000L))
        val end = SessionSteps.take(SessionStep.ROUND_DONE, c, run, 5_000 + 13 * 60_000L)
        assertEquals(5_000 + 12 * 60_000L, end.blockEndedAt[b])
        assertEquals(0, end.roundsLogged(b))
    }

    @Test
    fun `four training days fill the athlete`() {
        fun week(n: Int) = List(7) { it < n }
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 1f, 1f, 1f), (0..7).map { TrainingWeek.fullness(week(it)) })
        assertEquals("Train once more and your athlete is full.", TrainingWeek.fullnessWords(week(3)))
        assertEquals("2 more training days and your athlete is full.", TrainingWeek.fullnessWords(week(2)))
        assertEquals(TrainingWeek.fullnessWords(week(4)), TrainingWeek.fullnessWords(week(7)))
    }
}
