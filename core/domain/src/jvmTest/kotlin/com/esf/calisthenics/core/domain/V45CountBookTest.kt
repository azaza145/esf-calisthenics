package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.challenge.CountBook
import com.esf.calisthenics.core.domain.challenge.CountProof
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.companion.KairoEyes
import com.esf.calisthenics.core.domain.companion.KairoTalk
import com.esf.calisthenics.core.domain.companion.KairoTopic
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.RealRest
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.CountCheck
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.PhoneCount
import com.esf.calisthenics.core.model.SessionRun
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The real rest between sets, and what the phone learns about its own counting. */
class V45CountBookTest {
    private fun circuit(format: BlockFormat = BlockFormat.SETS, vararg ids: String = arrayOf("pushup")) = Circuit(
        id = "t", name = "Test", tier = Tier.BEGINNER, mode = CircuitMode.STRENGTH, baseXp = 10, rating = 900, estimatedMinutes = 10,
        blocks = listOf(CircuitBlock("Block", format, 4, 90, ids.map { CircuitItem(ExerciseCatalog.find(it)!!, 10) }, plannedSeconds = 600)),
    )
    /** Four rounds. [rests]: seconds from the last rep to the next first one. Null: that round was not counted by the phone. */
    private fun train(c: Circuit, rests: List<Int>, silent: Set<Int> = emptySet(), kept: Int = 10): SessionRun {
        var r = SessionRun(1_000, blockStartedAt = mapOf(0 to 1_000L), draft = c.blocks[0].items.map { it.target })
        var t = 10_000L
        for (n in 0..3) {
            val counted = c.blocks[0].items.indices.associateWith { PhoneCount("POCKET", 10, t + it * 30_000L, t + it * 30_000L + 20_000L, 2_000) }
            t = counted.values.maxOf { it.to }
            r = r.copy(draft = r.draft.map { kept }, counted = if (n in silent) emptyMap() else counted)
            // The number is looked at and saved 8 seconds later: that is rest too.
            r = SessionSteps.logRound(c, r, t + 8_000)
            if (n < 3) t += rests[n] * 1000L
        }
        return r
    }

    @Test fun `rest goes from the last rep to the next first one`() {
        val c = circuit()
        assertEquals(RealRest(100, 90, 3), RealRest.of(c, train(c, listOf(80, 100, 120))))
        assertEquals("Real rest between sets: 1:40, measured 3 times. The plan was 1:30.", RealRest(100, 90, 3).text)
        val two = circuit(BlockFormat.SETS, "pushup", "air_squat")
        assertEquals("the change of exercise inside a round is no rest", RealRest(100, 90, 3), RealRest.of(two, train(two, listOf(80, 100, 120))))
    }

    @Test fun `only what was measured is said`() {
        val c = circuit()
        assertEquals("one gap next to a silent round is left", RealRest(80, 90, 1), RealRest.of(c, train(c, listOf(80, 100, 120), silent = setOf(2))))
        assertNull(RealRest.of(c, train(c, listOf(80, 100, 120), silent = setOf(1, 3))))
        assertEquals("a phone call is no rest", RealRest(80, 90, 1), RealRest.of(c, train(c, listOf(80, 3000, 2))))
        val emom = circuit(BlockFormat.EMOM)
        assertNull(RealRest.of(emom, train(emom, listOf(30, 30, 30))))
    }

    @Test fun `a workout closed by the phone keeps its counts`() {
        val c = circuit()
        val json = Json { encodeDefaults = true }
        val back = json.decodeFromString(OpenSession.serializer(), json.encodeToString(OpenSession.serializer(), OpenSession(c, train(c, listOf(80, 100, 120)))))
        assertEquals(3, RealRest.of(c, back.run)!!.times)
        // Written before this version.
        assertTrue(Json { ignoreUnknownKeys = true }.decodeFromString(SessionRun.serializer(), """{"startedAt":5}""").countedLogs.isEmpty())
    }

    @Test fun `the book holds what was counted and what was saved`() {
        val c = circuit()
        val book = CountBook.checks(c, train(c, listOf(80, 80, 80), kept = 11), 5_000)
        assertEquals(List(4) { CountCheck("pushup", "POCKET", 10, 11, 5_000, 2_000) }, book)
        assertEquals(CountBook.Own("pushup", SensorMode.POCKET, 4, 0, 4), CountBook.own(book).single())
        val taps = train(c, listOf(80, 80, 80)).let { r -> r.copy(countedLogs = r.countedLogs.mapValues { (_, l) -> l.mapValues { (_, i) -> i.mapValues { it.value.copy(mode = "TAP") } } }) }
        assertTrue("taps are the athlete's own count", CountBook.checks(c, taps, 0).isEmpty())
        assertEquals(CountBook.MAX, CountBook.add(List(500) { book[0] }, book).size)
    }

    private fun check(counted: Int = 10, kept: Int = 10, rep: Long? = 2_000, id: String = "pushup") = CountCheck(id, "POCKET", counted, kept, 0, rep)
    private fun doubt(book: List<CountCheck>, rep: Long?) = CountBook.doubt(book, "pushup", SensorMode.POCKET, rep)

    @Test fun `a count at half or double the athlete's own pace is doubted`() {
        val book = List(3) { check() }
        assertEquals("your reps usually take 2.0 s and these took 1.0 s, so please check the number", doubt(book, 1_000))
        assertTrue(doubt(book, 4_000)!!.contains("took 4.0 s"))
        for (rep in listOf(1_300L, 2_000L, 3_300L)) assertNull("a faster or a slower day: $rep", doubt(book, rep))
        assertNull("two sets are not a habit", doubt(book.take(2), 1_000))
        assertNull("another exercise has its own pace", doubt(List(3) { check(id = "air_squat") }, 1_000))
        assertNull("wrong counts teach no pace", CountBook.usualRep(List(5) { check(kept = 5, rep = 1_000) }, "pushup", SensorMode.POCKET))
    }

    @Test fun `the same correction three times in a row is remembered, and never made by itself`() {
        assertEquals("you changed the last 3 counts by −1, so please check the number", doubt(List(3) { check(kept = 9) }, 2_000))
        assertNull(doubt(listOf(check(kept = 9), check(), check(kept = 9)), 2_000))
        assertNull(doubt(listOf(check()) + List(5) { check(kept = 9) }, 2_000))
    }

    @Test fun `Kairo knows the real rest`() {
        val now = 400 * 86_400_000L
        fun ask(rest: Int?) = Athlete("a", "Sam Test", workouts = listOf(WorkoutRecord("w", "Test", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 50, 900, 900, now - 86_400_000L, restSeconds = rest, restPlanned = rest?.let { 90 })))
            .let { a -> KairoTalk.answer(KairoEyes(a, GrowthState(), NextMove.analyse(a, GrowthState().focus, now), now, 10), KairoTopic.REST).text }
        assertTrue(ask(45), "Between your sets it was 0:45, and the plan said 1:30. Take all of it." in ask(45))
        assertTrue("Just right." in ask(95))
        assertTrue("Between your sets" !in ask(null))
    }

    @Test fun `the proof is a number of sets out of all sets`() {
        CountProof.rows.forEach { r -> listOfNotNull(r.pocket, r.camera).forEach { (ok, all) -> assertTrue(r.what, ok in 1..all) } }
    }
}
