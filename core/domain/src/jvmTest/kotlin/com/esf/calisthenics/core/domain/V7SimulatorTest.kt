package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.BeatGrade
import com.esf.calisthenics.core.domain.challenge.HoldTiltMonitor
import com.esf.calisthenics.core.domain.challenge.PocketCounter
import com.esf.calisthenics.core.domain.challenge.PocketMove
import com.esf.calisthenics.core.domain.challenge.PocketPhase
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.PoseHoldTimer
import com.esf.calisthenics.core.domain.challenge.PoseMath
import com.esf.calisthenics.core.domain.challenge.PoseRepCounter
import com.esf.calisthenics.core.domain.challenge.PoseReplay
import com.esf.calisthenics.core.domain.challenge.PoseReplayScript
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.challenge.ProximityBeatCounter
import com.esf.calisthenics.core.domain.challenge.SimScript
import com.esf.calisthenics.core.domain.challenge.SimulatedSignals
import com.esf.calisthenics.core.domain.challenge.Tempo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The debug simulator scripts, run through the same detectors the app uses. */
class V7SimulatorTest {

    private fun pocket(s: SimScript, move: PocketMove): PocketCounter {
        val c = PocketCounter(move, minRepMs = 800, idleEndMs = 10_000)
        for (t in 0L until 45_000L step SimulatedSignals.STEP_MS) {
            val a = SimulatedSignals.accel(s, t, move)
            c.feed(a[0].toDouble(), a[1].toDouble(), a[2].toDouble(), t)
        }
        return c
    }

    @Test fun pocketScripts() = PocketMove.entries.forEach { move ->
        val clean = pocket(SimScript.POCKET_CLEAN, move)
        assertEquals("$move ${clean.events}", 6, clean.reps)
        assertEquals("$move ends after the pause", PocketPhase.DONE, clean.phase)
        assertFalse(clean.formStopped)
        // On the floor or not: there is no half burpee to feel. And a rhythm is counted, not judged.
        if (move == PocketMove.BURPEE || move == PocketMove.RHYTHM) return@forEach

        val half = pocket(SimScript.POCKET_HALF, move)
        assertEquals("$move ${half.events}", 3, half.reps)
        assertTrue("$move ${half.events}", half.events.filter { !it.counted }.all { it.fault!!.startsWith("Short range") })

        listOf(SimScript.POCKET_KIP, SimScript.POCKET_SWING).forEach { s ->
            val bad = pocket(s, move)
            assertEquals("$move $s ${bad.events}", 0, bad.reps)
            assertTrue("$move $s: felt, and said so", bad.events.size >= 5)
            assertEquals("$move $s: nothing counted is not a result", PocketPhase.COUNTING, bad.phase)
        }
        if (move != PocketMove.LEG) {
            assertTrue(pocket(SimScript.POCKET_KIP, move).events.all { it.fault == "Kip or jump: too explosive" })
            assertTrue(pocket(SimScript.POCKET_SWING, move).events.all { it.fault == "Swinging or kicking the legs" })
        }
    }

    private fun beats(s: SimScript): ProximityBeatCounter {
        val tempo = Tempo()
        val c = ProximityBeatCounter(tempo, 0, minRepMs = 800)
        var t = 0L
        while (t < 40_000) { c.feed(SimulatedSignals.near(s, tempo, t), t); t += SimulatedSignals.STEP_MS }
        return c
    }

    @Test fun beatScripts() {
        val perfect = beats(SimScript.BEAT_PERFECT)
        assertEquals(8, perfect.reps)
        assertTrue(perfect.events.all { it.grade == BeatGrade.PERFECT })
        assertEquals(8, perfect.bestCombo)

        val mixed = beats(SimScript.BEAT_MIXED)
        assertEquals(listOf(BeatGrade.PERFECT, BeatGrade.GOOD, BeatGrade.MISS), mixed.events.take(3).map { it.grade })
        assertFalse(mixed.stopped)

        val off = beats(SimScript.BEAT_OFF)
        assertEquals(0, off.reps)
        assertTrue(off.stopped)
    }

    private fun hold(s: SimScript): HoldTiltMonitor {
        val m = HoldTiltMonitor()
        var t = 0L
        while (t < 2000) { val g = SimulatedSignals.gravity(s, t); m.calibrate(g[0].toDouble(), g[1].toDouble(), g[2].toDouble()); t += 20 }
        m.finishCalibration()
        while (t < 40_000) { val g = SimulatedSignals.gravity(s, t); m.feed(g[0].toDouble(), g[1].toDouble(), g[2].toDouble(), t); t += 20 }
        return m
    }

    @Test fun holdScripts() {
        val steady = hold(SimScript.HOLD_STEADY)
        assertTrue(steady.stopped)
        assertEquals(20.0, steady.heldMs / 1000.0, 2.5)

        val drift = hold(SimScript.HOLD_DRIFT)
        assertTrue(drift.stopped)
        assertEquals(7.0, drift.heldMs / 1000.0, 2.5)
    }

    private fun replay(s: PoseReplayScript, e: PoseExercise): Pair<PoseRepCounter, PoseHoldTimer> {
        val c = PoseRepCounter(e); val h = PoseHoldTimer(e); val sm = PoseSmoother()
        var t = 0L
        while (true) {
            val raw = PoseReplay.frame(s, t) ?: break
            val lm = sm.smooth(raw, t)
            assertTrue("framing at $t", PoseMath.framing(lm).ok)
            c.feed(lm, t); h.feed(lm, t)
            t += PoseReplay.FRAME_MS
        }
        return c to h
    }

    @Test fun poseReplays() {
        assertEquals(5, replay(PoseReplayScript.CLEAN, PoseExercise.PUSH_UP).first.reps)
        val half = replay(PoseReplayScript.HALF, PoseExercise.PUSH_UP).first
        assertEquals(3, half.reps)
        assertTrue(half.events.any { it.fault == "Short range: didn't reach the bottom" })
        val sag = replay(PoseReplayScript.SAG, PoseExercise.PUSH_UP).first
        assertEquals(1, sag.reps)
        assertTrue(sag.stopped)
        val lsit = replay(PoseReplayScript.HOLD, PoseExercise.L_SIT).second
        assertEquals(9.5, lsit.heldMs / 1000.0, 1.0)
    }
}
