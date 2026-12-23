package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.BeatGrade
import com.esf.calisthenics.core.domain.challenge.HoldTiltMonitor
import com.esf.calisthenics.core.domain.challenge.PocketRepDetector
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

    private fun pocket(s: SimScript): PocketRepDetector {
        val d = PocketRepDetector()
        var t = 0L
        while (t < 30_000) {
            val a = SimulatedSignals.accel(s, t)
            d.feed(a[0].toDouble(), a[1].toDouble(), a[2].toDouble(), t)
            t += SimulatedSignals.STEP_MS
        }
        return d
    }

    @Test fun pocketScripts() {
        val clean = pocket(SimScript.POCKET_CLEAN)
        assertEquals(clean.events.toString(), 6, clean.reps)
        assertFalse(clean.stopped)

        val half = pocket(SimScript.POCKET_HALF)
        assertEquals(half.events.toString(), 3, half.reps)
        assertTrue(half.events.toString(), half.events.any { it.fault == "Short range: half rep" })

        val kip = pocket(SimScript.POCKET_KIP)
        assertEquals(0, kip.reps)
        assertTrue(kip.stopped)
        assertTrue(kip.events.all { it.fault == "Kip or jump: too explosive" })

        val swing = pocket(SimScript.POCKET_SWING)
        assertEquals(0, swing.reps)
        assertTrue(swing.stopped)
        assertTrue(swing.events.first().fault == "Swinging")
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
