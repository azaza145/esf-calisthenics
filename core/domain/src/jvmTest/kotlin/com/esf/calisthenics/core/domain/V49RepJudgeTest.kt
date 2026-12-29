package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.Fault
import com.esf.calisthenics.core.domain.challenge.FlowCounter
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowRep
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.FlowSet
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.LiveTrace
import com.esf.calisthenics.core.domain.challenge.MovementPrint
import com.esf.calisthenics.core.domain.challenge.PoseReplay
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.challenge.RepTempo
import com.esf.calisthenics.core.domain.challenge.RepWhy
import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.SetForm
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** The mark of each rep, its reasons, and the print a set leaves. */
class V49RepJudgeTest {
    private fun rep(depth: Double = 0.3, sag: Double? = 0.0, down: Double = 1000.0, swing: Double? = null, kick: Double? = null, move: FlowMove = FlowMove.PUSH_UP) =
        FlowRep(move, 0, 1500, true, depth, sag, null, RepTempo(down, 700.0), swing, kick)
    private fun last(vararg r: FlowRep) = RepJudge.mark(r[0].move, r.toList(), r.lastIndex)!!

    private fun training(): List<FlowSet> {
        val c = FlowCounter(); val smooth = PoseSmoother(); var t = 0L
        while (true) { c.feed(smooth.smooth(FlowReplay.frame(t) ?: break, t), t); t += 50 }
        c.next()
        return c.sets
    }
    /** Push-ups seen from the side: how deep each one goes, how much the hips hang, and how long the way down takes. */
    private fun pushUps(bends: List<Double>, sag: List<Double> = bends.map { 0.0 }, downMs: Int = 1000): FlowSet {
        val c = FlowCounter(); val smooth = PoseSmoother(); var t = 0L
        fun show(lm: List<Landmark>) { c.feed(smooth.smooth(lm, t), t); t += 33 }
        repeat(30) { show(PoseReplay.pushUp(0.0)) }
        bends.forEachIndexed { i, b ->
            val n = downMs / 33
            for (k in 0 until n) { val w = (1 - cos(PI * k / n)) / 2; show(PoseReplay.pushUp(b * w, sag[i] * w)) }
            for (k in 0 until 30) { val w = (1 + cos(PI * k / 30)) / 2; show(PoseReplay.pushUp(b * w, sag[i] * w)) }
            repeat(6) { show(PoseReplay.pushUp(0.0)) }
        }
        repeat(45) { show(PoseReplay.pushUp(0.0)) }
        c.next()
        return c.sets.single()
    }

    @Test fun `a clean rep has ten, and every point lost has a reason`() {
        assertEquals(100, last(rep()).note)
        assertEquals("the same way as before", 100, last(rep(), rep()).note)
        val normal = last(rep(0.30), rep(0.28))
        assertTrue("reps of people are never the same: ${normal.note}", normal.note in 96..99 && normal.faults.isEmpty())
        val short = last(rep(0.30), rep(0.20))
        assertEquals(listOf(Fault.SHORT), short.faults)
        assertTrue("${short.note}", short.note in 65..85)
        assertEquals(listOf(Fault.HIPS_LOW), last(rep(sag = 0.14)).faults)
        assertEquals(listOf(Fault.HIPS_HIGH), last(rep(sag = -0.14)).faults)
        assertEquals(listOf(Fault.DROP), last(rep(down = 300.0)).faults)
        assertEquals(listOf(Fault.SWING, Fault.KICK), last(rep(swing = 0.45, kick = 70.0, sag = null, move = FlowMove.PULL_UP)).faults)
        listOf(rep(), rep(0.2), rep(sag = 0.3, down = 100.0)).let { all -> all.indices.forEach { i -> RepJudge.mark(FlowMove.PUSH_UP, all, i)!!.let { assertEquals(100, it.note + it.lost.values.sum()) } } }
        assertTrue("never under 1", last(rep(1.0), rep(0.1, sag = 0.5, down = 100.0, swing = 1.0, kick = 180.0)).note >= 10)
    }

    @Test fun `holds and burpees get no mark`() {
        assertNull(RepJudge.mark(FlowMove.BURPEE, listOf(FlowRep(FlowMove.BURPEE, 0, 3000)), 0))
        assertTrue(RepJudge.marks(FlowSet(FlowMove.PLANK, 40, 0, 40_000)).isEmpty())
    }

    @Test fun `the drawn athlete does every rep the same and well`() {
        training().forEach { s ->
            val f = FlowWorkout.entry(s).form!!
            println("${s.move}: ${f.notes} lost ${f.lost} unseen ${f.unseen} lift ${f.lift} print ${Json.encodeToString(f.print).length} letters, spread ${MovementPrint.spread(f.print!!)}")
            assertEquals(s.count, f.notes.size)
            assertTrue("${s.move} ${f.notes} ${f.lost}", f.notes.all { it >= 85 })
            assertEquals(s.count, f.lift.size)
            assertTrue(f.print!!.reps.size == s.count)
        }
    }

    @Test fun `real faults on the picture cost points, and only in their rep`() {
        val f = FlowWorkout.entry(pushUps(listOf(1.0, 1.0, 1.0, 0.7, 1.0, 1.0), listOf(0.0, 0.0, 0.0, 0.0, 0.14, 0.0))).form!!
        println("push-ups: ${f.notes} ${f.lost} sag ${f.sag}")
        assertEquals("the short one", 3, f.notes.indices.minBy { f.notes[it] })
        assertTrue(f.notes[4] < f.notes[5] - 4)
        assertTrue(f.lost.keys.containsAll(listOf("SHORT", "HIPS_LOW")))
        assertEquals(4, f.print!!.weakRep)
        val dropped = pushUps(List(4) { 1.0 }, downMs = 240)
        assertTrue("${dropped.reps.map { it.tempo?.downMs }}", RepJudge.marks(dropped).drop(1).all { Fault.DROP in it.faults })
    }

    @Test fun `a mark does not change afterwards`() {
        val s = pushUps(listOf(0.8, 1.0, 0.75, 1.0, 0.9))
        val all = RepJudge.marks(s).map { it.note }
        for (n in 1..s.reps.size) assertEquals(all.take(n), RepJudge.marks(s.copy(reps = s.reps.take(n))).map { it.note })
    }

    @Test fun `what the camera could not see is said and costs nothing`() {
        val s = FlowSet(FlowMove.PULL_UP, 3, 0, 9000, List(3) { rep(move = FlowMove.PULL_UP, sag = null) })
        assertEquals(listOf(Fault.BENT_ARMS, Fault.UNEVEN), RepJudge.unseen(s))
        assertTrue(RepJudge.marks(s).all { it.note == 100 })
    }

    @Test fun `the print keeps the angles, the way and the body`() {
        val s = pushUps(List(5) { 1.0 })
        val p = FlowWorkout.entry(s).form!!.print!!
        assertEquals(p, Json.decodeFromString<com.esf.calisthenics.core.model.SetPrint>(Json.encodeToString(p)))
        val rings = MovementPrint.rings(p)!!
        assertEquals(5, rings.size)
        val elbow = rings[2][3]
        assertTrue("the arms bend in the middle of the rep and are straight at both ends: $elbow", elbow.first() > 150 && elbow.last() > 145 && elbow.min() < 110)
        val body = MovementPrint.body(p.best)!!
        s.reps[p.bestRep - 1].trace!!.poses.forEachIndexed { i, pose ->
            assertEquals("the same shape, only moved", pose[5].first - pose[7].first, body[i][5].first - body[i][7].first, 0.005)
        }
        assertTrue(MovementPrint.trail(p)!!.all { way -> way.maxOf { it.second } - way.minOf { it.second } > 0.1 })
        assertTrue("one and the same rep again and again", MovementPrint.spread(p)!! <= 2)
        val other = FlowWorkout.entry(pushUps(listOf(1.0, 0.9, 1.0, 0.8, 1.0))).form!!.print!!
        assertNotEquals(MovementPrint.code(p), MovementPrint.code(other))
        assertTrue(MovementPrint.spread(other)!! >= MovementPrint.spread(p)!!)
        assertNull("not a print", MovementPrint.rings(p.copy(rings = "x!")))
        assertNull(MovementPrint.body("AAAA"))
    }

    @Test fun `a long set keeps its first and its last rep and stays small`() {
        val p = FlowWorkout.entry(pushUps(List(40) { 1.0 }, downMs = 700)).form!!.print!!
        assertEquals(MovementPrint.MAX_REPS, p.reps.size)
        assertEquals(1, p.reps.first()); assertEquals(40, p.reps.last())
        assertTrue("${Json.encodeToString(p).length}", Json.encodeToString(p).length < 6_000)
    }

    @Test fun `the history keeps the newest prints and the best one of each movement`() {
        val form = FlowWorkout.entry(pushUps(List(4) { 1.0 })).form!!
        var g = GrowthState()
        fun save(i: Int, note: Int) { g = FlowHistory.add(g, FlowDraft(i * 1000L, i * 1000L + 500, listOf(FlowEntry("PUSH_UP", 4, 8, form.copy(notes = List(4) { note }))))) }
        save(1, 99)
        for (i in 2..60) save(i, 80)
        val kept = FlowHistory.prints(g, FlowMove.PUSH_UP)
        assertEquals(FlowHistory.MAX_PRINTS + 1, kept.size)
        assertEquals("the best one is the oldest", 99, kept.last().form!!.notes[0])
        assertTrue("the marks stay", g.flow.all { it.form!!.notes.size == 4 })
    }

    @Test fun `a corrected name takes the marks with it only when the camera sees the same`() {
        val e = FlowWorkout.entry(training()[2])
        assertEquals(e.form, FlowWorkout.rename(e, FlowMove.CHIN_UP).form)
        val row = FlowWorkout.rename(e, FlowMove.ROW).form!!
        assertTrue(row.notes.isEmpty() && row.print == null && row.depth == e.form!!.depth)
    }

    @Test fun `sets saved before the marks can still be read`() {
        val f = Json.decodeFromString<SetForm>("""{"ms":[1,2],"depth":[300,300]}""")
        assertTrue(f.notes.isEmpty()); assertNull(f.print); assertNull(RepJudge.average(f)); assertNull(RepJudge.worst(f)); assertNull(RepJudge.slower(f))
    }

    @Test fun `numbers in words`() {
        assertEquals("10", RepJudge.words(100)); assertEquals("8.6", RepJudge.words(86)); assertEquals("7.0", RepJudge.words(70))
        val f = SetForm(List(6) { 1500 }, listOf(300, 300, 240, 300, 298, 300), lift = listOf(400, 380, 350, 300, 220, 200))
        assertEquals(48, RepJudge.slower(f))
    }

    @Test fun `the live view follows the shoulders and knows up from down`() {
        val live = LiveTrace(RepJudge.metres(180)); var t = 0L
        var down: LiveTrace.View? = null; var up: LiveTrace.View? = null
        for (k in 0..90) {
            val bend = (1 - cos(2 * PI * k / 60)) / 2
            val v = live.feed(PoseReplay.pushUp(if (k <= 60) bend else 0.0), t, 1.0)
            if (k == 17) down = v
            if (k == 47) up = v
            t += 33
        }
        assertEquals(LiveTrace.Phase.DOWN, down!!.phase); assertEquals(LiveTrace.Phase.UP, up!!.phase)
        assertTrue("${up.speed}", up.speed!! in 0.1..1.5)
        assertEquals(8, up.angles.size)
        assertTrue(up.angles.all { it.degrees % 5 == 0 })
        val end = live.feed(PoseReplay.pushUp(0.0), t, 1.0)
        assertEquals(LiveTrace.Phase.STILL, end.phase)
        assertTrue(end.trail.size > 60 && end.trail.maxOf { it.second } - end.trail.minOf { it.second } > 0.1)
        assertNull(LiveTrace().feed(PoseReplay.pushUp(0.0), 0, 1.0).speed)
        assertTrue(live.feed(null, t + 60_000, 1.0).let { it.trail.isEmpty() && it.angles.isEmpty() })
        assertTrue(abs(1.0 - RepJudge.metres(128)) < 0.01)
        assertNotNull(end)
    }

    @Test fun `every point is explained with what was measured`() {
        val reps = listOf(rep(0.30), rep(0.24, sag = 0.14, down = 300.0))
        val m = RepJudge.mark(FlowMove.PUSH_UP, reps, 1)!!
        assertEquals(100, m.note + m.checks.sumOf { it.cost })
        assertEquals("all that is looked for in a push-up, seen or not", setOf(Fault.SHORT, Fault.BENT_ARMS, Fault.HIPS_LOW, Fault.DROP), m.checks.map { it.fault }.toSet())
        fun of(f: Fault) = m.checks.single { it.fault == f }
        assertEquals("20% shorter than your longest rep before it, about 8 cm.", RepWhy.measured(of(Fault.SHORT), RepJudge.longest(reps.map { it.depth }, 178)[1]))
        assertEquals("20% shorter than your longest rep before it.", RepWhy.measured(of(Fault.SHORT)))
        assertEquals("Your hips were 14% of your body length under the line from shoulders to feet.", RepWhy.measured(of(Fault.HIPS_LOW)))
        assertEquals("You took 0.30 s to come down.", RepWhy.measured(of(Fault.DROP)))
        assertTrue(RepWhy.measured(of(Fault.BENT_ARMS)).startsWith("Not seen"))
        assertEquals(m.checks, RepWhy.read(RepWhy.write(m.checks)))
        assertEquals(0, RepWhy.read("Z4:1 rubbish S:x").size)
        val sum = RepWhy.sum(m.note, m.checks)
        assertTrue(sum, sum.startsWith("10 − ") && sum.endsWith(" = ${RepJudge.words(m.note)}"))
        assertEquals("Nothing was taken off: 10 out of 10.", last(rep()).let { RepWhy.sum(it.note, it.checks) })
        assertTrue(RepWhy.brief(m)!!.startsWith("−"))
        assertNull(RepWhy.brief(last(rep())))
    }

    @Test fun `the reasons are kept with the set`() {
        training().forEach { s ->
            val f = FlowWorkout.entry(s).form!!
            println("${s.move}: ${f.why.last()}")
            assertEquals(f.notes, f.why.map { w -> 100 - RepWhy.read(w).sumOf { it.cost } })
        }
        val f = FlowWorkout.entry(pushUps(listOf(1.0, 1.0, 0.7))).form!!
        println(f.why)
        assertEquals("", FlowWorkout.rename(FlowEntry("PUSH_UP", 3, 9, f), FlowMove.SQUAT).form!!.why.joinToString(""))
        assertTrue("small enough to keep: ${f.why}", f.why.all { it.length < 60 })
    }
}
