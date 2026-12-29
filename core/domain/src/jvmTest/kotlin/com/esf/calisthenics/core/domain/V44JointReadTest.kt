package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.challenge.FlowCounter
import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.FlowSet
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.JointRead
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.PoseIndex
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.companion.KairoEyes
import com.esf.calisthenics.core.domain.companion.KairoTalk
import com.esf.calisthenics.core.domain.companion.KairoTopic
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.FlowLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.ProEntitlement
import com.esf.calisthenics.core.model.SetForm
import com.esf.calisthenics.core.model.SetJoints
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Angles, left and right, and what Kairo says about them. */
class V44JointReadTest {
    /** A squat in the room, seen by a camera [turn] degrees away from the side. [lean]: how much lower the left side goes, as a part of the body. */
    private fun squats(turn: Double, kneeAt: Double = 80.0, lean: Double = 0.0, reps: Int = 7): FlowSet {
        val c = FlowCounter(); val smooth = PoseSmoother(); val a = turn * PI / 180
        for (t in 0L..reps * 2_000L + 600 step 40) {
            val deep = (1 - cos(2 * PI * t / 2_000.0)) / 2
            val knee = (178 - (178 - kneeAt) * deep) * PI / 180
            // Shin and thigh share the bend; the trunk leans forward to stay over the feet. Lengths in metres.
            val shin = (PI - knee) * 0.4; val thigh = (PI - knee) * 0.6
            val kx = 0.42 * sin(shin); val ky = 0.42 * cos(shin)
            val hx = kx - 0.42 * sin(thigh); val hy = ky + 0.42 * cos(thigh)
            val sx = hx + 0.5 * sin(shin); val sy = hy + 0.5 * cos(shin)
            val lm = MutableList(PoseIndex.COUNT) { Landmark(0.0, 0.0, 0.0) }
            fun put(i: Int, x: Double, y: Double, side: Double, wide: Double) {
                val low = if (side < 0) lean * 1.34 * deep else 0.0
                lm[i] = Landmark(0.5 + (x * cos(a) + side * wide * sin(a)) / 2.6, 0.9 - (y - if (i in 11..24) low else 0.0) / 2.6, 0.95)
            }
            for ((k, side) in listOf(0 to -1.0, 1 to 1.0)) {
                put(PoseIndex.L_SHOULDER + k, sx, sy, side, 0.18); put(PoseIndex.L_ELBOW + k, sx + 0.25, sy, side, 0.18); put(PoseIndex.L_WRIST + k, sx + 0.5, sy, side, 0.18)
                put(PoseIndex.L_HIP + k, hx, hy, side, 0.1); put(PoseIndex.L_KNEE + k, kx, ky, side, 0.1); put(PoseIndex.L_ANKLE + k, 0.0, 0.0, side, 0.1)
            }
            put(PoseIndex.NOSE, sx + 0.1, sy + 0.25, 1.0, 0.0)
            c.feed(smooth.smooth(lm, t), t)
        }
        c.next()
        return c.sets.singleOrNull() ?: error("turn $turn knee $kneeAt: ${c.sets} ${c.seen.map { "${it.move} ${it.counted}" }}")
    }

    @Test fun `the knee is read from the side, and only from the side`() {
        for (deep in listOf(70.0, 80.0, 90.0)) {
            val j = JointRead.of(squats(0.0, deep))!!
            assertEquals(JointRead.SIDE, j.view)
            assertTrue("$deep: ${j.bent}", j.bent.size == 7 && j.bent.all { it in deep.toInt() - 4..deep.toInt() + 8 })
        }
        val j = JointRead.of(squats(15.0))!!
        // The smoothing takes a few degrees off both ends.
        assertTrue(JointRead.angles(j)!!, Regex("Knee: from about 1[78]0° to about [89]0°").matches(JointRead.angles(j)!!))
        assertNull(JointRead.place(FlowMove.SQUAT, j))
        for (turn in listOf(35.0, 50.0, 80.0)) {
            val other = JointRead.of(squats(turn))!!
            assertTrue("$turn: an angle in a slanted picture is wrong, so none is given", other.bent.isEmpty() && JointRead.angles(other) == null)
            assertEquals("To read the angle of your knee, put the phone straight from the side.", JointRead.place(FlowMove.SQUAT, other))
        }
    }

    @Test fun `left and right are compared from the front, a small difference is no difference`() {
        fun said(turn: Double, lean: Double) = squats(turn, lean = lean).let { JointRead.notes(it.move, JointRead.of(it)!!) }
        assertEquals(listOf(true to "Both shoulders moved together."), said(90.0, 0.0).map { it.good to it.text })
        assertTrue("between the two limits nothing is said", said(90.0, 0.03).isEmpty())
        val left = said(90.0, 0.08).single()
        assertFalse(left.good)
        assertTrue(left.text, left.text.startsWith("Your left shoulder went further than the other one in 7 of 7 reps."))
        assertTrue(said(90.0, -0.08).single().text.startsWith("Your right shoulder"))
        assertTrue("from the side one shoulder hides the other", said(0.0, 0.08).none { "shoulder" in it.text })
    }

    private fun joints(legs: List<Int> = emptyList(), bent: List<Int> = emptyList(), straight: List<Int> = bent.map { 172 }, joint: String = "KNEE") =
        SetJoints(JointRead.SIDE, joint, bent, straight, legs = legs)

    @Test fun `each leg of a lunge has its own depth and its own count`() {
        val legs = listOf(0, 1, 0, 1, 0, 1, 0, 1)
        val even = JointRead.notes(FlowMove.LUNGE, joints(legs, legs.map { 88 + it * 6 }))
        assertEquals(listOf("Left and right leg went about as deep."), even.map { it.text })
        val uneven = JointRead.notes(FlowMove.LUNGE, joints(legs, legs.map { if (it == 0) 110 else 88 })).single()
        assertEquals("You went less deep on the left leg: the knee bent about 20° less. Begin the next set with that leg.", uneven.text)
        assertEquals("The camera saw 6 reps on the left leg and 2 on the right. Give both the same.", JointRead.notes(FlowMove.LUNGE, joints(listOf(0, 0, 0, 0, 0, 0, 1, 1))).single().text)
        assertTrue("one leg a set is a choice", JointRead.notes(FlowMove.LUNGE, joints(List(8) { 0 })).isEmpty())
        assertTrue("one more on one side is how a set with an odd number ends", JointRead.notes(FlowMove.LUNGE, joints(listOf(0, 1, 0, 1, 0))).isEmpty())
    }

    @Test fun `only a large fault is called one`() {
        fun arms(bent: Int, straight: Int) = JointRead.notes(FlowMove.PUSH_UP, joints(bent = List(6) { bent }, straight = List(6) { straight }, joint = "ELBOW")).map { it.text }
        assertTrue("150 could be 170 in the room", arms(80, 150).isEmpty())
        assertEquals("Your arms stayed bent at the end of the reps, at about 120°. Straighten them.", arms(80, 120).single())
    }

    @Test fun `every drawn exercise of Free Flow passes without a false alarm about left and right`() {
        for (id in listOf("pushup", "air_squat", "pullup", "bar_dip", "lunge", "pistol_squat", "glute_bridge")) {
            val g = MoveGuides.of(id)!!; val c = FlowCounter(); val smooth = PoseSmoother()
            for (t in 0L..g.loopMillis * 8L step 40) c.feed(smooth.smooth(FlowReplay.landmarks(g, t)!!, t), t)
            c.next()
            val s = c.sets.maxBy { it.count }
            val j = JointRead.of(s)!!
            assertEquals(id, JointRead.SIDE, j.view)
            assertTrue("$id: ${JointRead.notes(s.move, j)}", JointRead.notes(s.move, j).all { it.good || "leg" in it.text })
        }
    }

    private val good = SetForm(List(8) { 1500 }, List(8) { 300 })

    @Test fun `Kairo says one thing after a set, and only what the plan has`() {
        val crooked = good.copy(joints = SetJoints(JointRead.FRONT, "KNEE", lean = List(8) { 60 }))
        val e = FlowEntry("SQUAT", 8, 16, crooked)
        assertTrue(KairoCoach.watched(e, 1, true)!!.contains("Your left shoulder went further"))
        assertFalse(KairoCoach.watched(e, 1, false)!!.contains("shoulder"))
        assertEquals("one correction, not two", 1, FlowForm.first(FlowMove.SQUAT, crooked.copy(halves = 3))!!.text.split("reps. ").size - 1)
        assertNull(KairoCoach.watched(FlowEntry("PLANK", 40, 40), 1, true))
        assertNull("two reps say nothing", KairoCoach.watched(FlowEntry("SQUAT", 2, 4, SetForm(listOf(1500, 1500), listOf(300, 300))), 1, true))
    }

    @Test fun `asked about form, Kairo answers from the last training the camera saw`() {
        val a = Athlete("a", "Sam Test"); val now = 400 * 86_400_000L
        fun ask(g: GrowthState) = KairoTalk.answer(KairoEyes(a, g, NextMove.analyse(a, g.focus, now), now, 10), KairoTopic.FORM).text
        val log = FlowLog(now - 86_400_000L, "PUSH_UP", 8, 16, good.copy(sag = 150, joints = SetJoints(JointRead.SIDE, "ELBOW", List(8) { 80 }, List(8) { 120 })))
        val free = ask(GrowthState(flow = listOf(log)))
        assertTrue(free, "The camera watched your push-ups yesterday. Your hips hung down." in free)
        val ultra = ask(GrowthState(flow = listOf(log), pro = ProEntitlement("x", null, source = Entitlements.INCLUDED)))
        assertTrue(ultra, "Your arms stayed bent at the end of the reps, at about 120°." in ultra)
        assertTrue("an old film says nothing about today", "Film one set" in ask(GrowthState(flow = listOf(log.copy(atMillis = now - 30 * 86_400_000L)))))
        assertTrue("nothing filmed yet", "Film one set" in ask(GrowthState()))
        assertNotNull(log.form)
    }
}
