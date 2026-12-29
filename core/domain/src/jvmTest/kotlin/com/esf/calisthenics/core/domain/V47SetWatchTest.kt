package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.PoseReplay
import com.esf.calisthenics.core.domain.challenge.PoseReplayScript
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.challenge.SetWatch
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.SetForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kairo's correction after a set that the camera of a normal workout counted. */
class V47SetWatchTest {
    private fun x(id: String) = ExerciseCatalog.find(id)!!

    private fun filmed(id: String, script: PoseReplayScript): SetWatch = SetWatch.of(x(id))!!.also { w ->
        val smooth = PoseSmoother()
        generateSequence(0L) { it + PoseReplay.FRAME_MS }.map { it to PoseReplay.frame(script, it) }.takeWhile { it.second != null }.forEach { (t, lm) -> w.feed(smooth.smooth(lm!!, t), t) }
    }

    /** The body drawn for [drawn], doing [reps] reps in front of the camera of a workout that expects [id]. */
    private fun drawn(id: String, drawn: String, reps: Int): SetWatch = SetWatch.of(x(id))!!.also { w ->
        val g = MoveGuides.of(drawn)!!
        val smooth = PoseSmoother()
        generateSequence(0L) { it + 50 }.takeWhile { it <= g.loopMillis.toLong() * reps + 1500 }.forEach { t ->
            FlowReplay.landmarks(g, t.coerceAtMost(g.loopMillis.toLong() * reps))?.let { w.feed(smooth.smooth(it, t), t) }
        }
    }

    @Test fun `a clean set has nothing to correct, hanging hips do`() {
        val clean = filmed("pushup", PoseReplayScript.CLEAN).seen(5)!!
        assertEquals("PUSH_UP" to 5, clean.move to clean.count)
        assertTrue(KairoCoach.watched(listOf(clean), 1, false)!!.contains("I looked for something and found nothing"))
    }

    @Test fun `the movements of a circuit are watched, also with weight or on rings`() {
        listOf("pushup" to "pushup", "wide_pushup" to "pushup", "air_squat" to "air_squat", "pullup" to "pullup", "weighted_pullup" to "pullup", "chinup" to "pullup").forEach { (id, shape) ->
            assertNotNull(id, drawn(id, shape, 6).seen(6))
        }
        assertEquals(FlowMove.PUSH_UP, SetWatch.move(x("ring_pushup")))
        assertEquals(FlowMove.DIP, SetWatch.move(x("ring_dip")))
        assertEquals(FlowMove.PISTOL, SetWatch.move(x("weighted_pistol")))
    }

    @Test fun `it stays quiet when it can't tell`() {
        assertNull("a hold", SetWatch.of(x("plank")))
        assertNull("a move that Free Flow doesn't know", SetWatch.of(x("ab_wheel")))
        assertNull("another movement", drawn("pushup", "air_squat", 6).seen(6))
        assertNull("too few reps", drawn("pushup", "pushup", 2).seen(2))
        assertNull("it saw less than the counter", drawn("pushup", "pushup", 5).seen(12))
        assertNull(KairoCoach.watched(emptyList(), 1, true))
    }

    @Test fun `of a round, the set with a fault comes first, and is named`() {
        val even = List(6) { 300 }
        val fine = FlowEntry("SQUAT", 6, 12, SetForm(List(6) { 2000 }, even))
        val hips = FlowEntry("PUSH_UP", 6, 12, SetForm(List(6) { 2000 }, even, sag = 150))
        assertTrue(KairoCoach.watched(listOf(fine, hips), 1, false)!!.let { it.startsWith("Push-ups: ") && "hips hung down" in it })
        assertTrue(KairoCoach.watched(listOf(fine), 1, false)!!.startsWith("Clean set"))
    }
}
