package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.challenge.AntiCheat
import com.esf.calisthenics.core.domain.challenge.BeatGrade
import com.esf.calisthenics.core.domain.challenge.ChallengePictograms
import com.esf.calisthenics.core.domain.challenge.ChallengeRules
import com.esf.calisthenics.core.domain.challenge.ChallengeType
import com.esf.calisthenics.core.domain.challenge.ConservativeStart
import com.esf.calisthenics.core.domain.challenge.FormChecklist
import com.esf.calisthenics.core.domain.challenge.HoldTiltMonitor
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.MovementPattern
import com.esf.calisthenics.core.domain.challenge.OneEuroFilter
import com.esf.calisthenics.core.domain.challenge.PocketRepDetector
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.PoseHoldTimer
import com.esf.calisthenics.core.domain.challenge.PoseIndex
import com.esf.calisthenics.core.domain.challenge.PoseMath
import com.esf.calisthenics.core.domain.challenge.PoseRepCounter
import com.esf.calisthenics.core.domain.challenge.ProgressionTree
import com.esf.calisthenics.core.domain.challenge.ProximityBeatCounter
import com.esf.calisthenics.core.domain.challenge.ReviewFlag
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.challenge.Tempo
import com.esf.calisthenics.core.domain.challenge.TreeStep
import com.esf.calisthenics.core.domain.challenge.cleanTaps
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class V7ChallengeTest {

    // ---- Rules table ----

    @Test fun everyTestHasThreeRulesAChecklistAndAMode() {
        AssessmentTest.entries.forEach { t ->
            val r = ChallengeRules.forTest(t)
            assertEquals(3, r.rules.size)
            assertTrue(t.name, r.checklist.size in 2..3)
            assertTrue(t.name, r.modes.contains(SensorMode.TAP) && r.modes.contains(SensorMode.CAMERA))
            assertTrue(t.name, r.defaultMode.trusted && r.defaultMode != SensorMode.CAMERA)
            assertTrue(r.warmUpCount >= 2)
        }
    }

    @Test fun capsFollowTheSpec() {
        assertEquals(15, ChallengeRules.base(ChallengeType.DYNAMIC).cap)
        assertEquals(12, ChallengeRules.base(ChallengeType.STRICT_PULL_DIP).cap)
        assertEquals(60, ChallengeRules.base(ChallengeType.ISOMETRIC).cap)
        assertEquals(8, ChallengeRules.base(ChallengeType.UNILATERAL).cap)
        assertTrue(ChallengeRules.base(ChallengeType.UNILATERAL).perSide)
        assertEquals(SensorMode.TOUCH_TO_SCORE, ChallengeRules.forTest(AssessmentTest.PUSH_UPS).defaultMode)
        assertEquals(SensorMode.POCKET, ChallengeRules.forTest(AssessmentTest.PULL_UPS).defaultMode)
        assertEquals(SensorMode.HOLD_TILT, ChallengeRules.forTest(AssessmentTest.L_SIT).defaultMode)
        assertEquals("2-1-1", Tempo().label)
        // tree caps match the rule caps
        listOf(AssessmentTest.PUSH_UPS, AssessmentTest.PULL_UPS, AssessmentTest.DIPS, AssessmentTest.PISTOL_SQUATS, AssessmentTest.L_SIT).forEach {
            assertEquals(it.name, ChallengeRules.forTest(it).cap, ProgressionTree.forTest(it)!!.cap)
        }
    }

    @Test fun movementRulesFromNames() {
        assertEquals(ChallengeType.ISOMETRIC, ChallengeRules.forMovement("Front lever", com.esf.calisthenics.core.model.MeasureUnit.SECONDS).type)
        assertEquals(ChallengeType.STRICT_PULL_DIP, ChallengeRules.forMovement("Muscle-up", com.esf.calisthenics.core.model.MeasureUnit.REPS).type)
        assertEquals(ChallengeType.UNILATERAL, ChallengeRules.forMovement("Pistol squat", com.esf.calisthenics.core.model.MeasureUnit.REPS).type)
    }

    // ---- Branching tree ----

    @Test fun sixPatternsWithFiveToSevenLevels() {
        assertEquals(MovementPattern.entries.toSet(), ProgressionTree.trees.keys)
        ProgressionTree.trees.values.forEach { assertTrue(it.pattern.name, it.levels.size in 5..7) }
    }

    @Test fun capStepsUpAndZeroStepsDown() {
        val tree = ProgressionTree.forTest(AssessmentTest.PUSH_UPS)!!
        val run = tree.start()
        assertEquals("Push-up", run.progression.name)
        val up = run.record(15.0) as TreeStep.Next
        assertTrue(up.up)
        assertEquals("Diamond push-up", up.run.progression.name)
        val done = up.run.record(5.0) as TreeStep.Done
        assertEquals(15 + 5 * 1.6, done.equivalent, 1e-9)

        val down = tree.start().record(0.0) as TreeStep.Next
        assertFalse(down.up)
        assertEquals("Knee push-up", down.run.progression.name)
        val d2 = down.run.record(10.0) as TreeStep.Done
        assertEquals(5.5, d2.equivalent, 1e-9)
    }

    @Test fun zeroAfterSteppingUpKeepsTheCap() {
        val tree = ProgressionTree.forTest(AssessmentTest.PULL_UPS)!!
        val up = tree.start().record(12.0) as TreeStep.Next
        val done = up.run.record(0.0) as TreeStep.Done // never steps back down into a tested level
        assertEquals(12.0, done.equivalent, 1e-9)
    }

    @Test fun treeTopsReachTheAssessmentAnchors() {
        listOf(AssessmentTest.PUSH_UPS, AssessmentTest.PULL_UPS, AssessmentTest.DIPS, AssessmentTest.PISTOL_SQUATS, AssessmentTest.L_SIT).forEach { t ->
            val tree = ProgressionTree.forTest(t)!!
            val top = tree.equivalent(tree.levels.lastIndex, tree.cap.toDouble())
            assertTrue("$t top $top", top >= t.anchors.last())
        }
    }

    // ---- Form checklist ----

    @Test fun anyNoLogsAtTheLowerProgression() {
        val tree = ProgressionTree.forTest(AssessmentTest.PUSH_UPS)!!
        val run = tree.start()
        assertEquals(10.0, FormChecklist.apply(10.0, 0, run), 1e-9)
        assertEquals(5.5, FormChecklist.apply(10.0, 1, run), 1e-9) // knee push-up value
        assertEquals(14.0, FormChecklist.apply(20.0, 1, null), 1e-9)
        assertEquals(9.0, FormChecklist.apply(20.0, 2, null), 1e-9)
    }

    // ---- Touch-to-Score ----

    @Test fun beatCounterGradesAndStopsAfterTwoMisses() {
        val c = ProximityBeatCounter(Tempo(), startMs = 0)
        // bottoms due at 2000, 6000, 10000 ...
        c.feed(true, 2_100); c.feed(false, 3_000)
        c.feed(true, 6_600); c.feed(false, 7_000)
        c.feed(true, 8_000); c.feed(false, 8_500) // 2 s off the beat: miss
        assertEquals(listOf(BeatGrade.PERFECT, BeatGrade.GOOD, BeatGrade.MISS), c.events.map { it.grade })
        assertEquals(2, c.reps)
        c.feed(true, 12_000); c.feed(false, 12_500) // another miss
        assertTrue(c.stopped)
        assertEquals(null, c.feed(true, 14_000))
    }

    @Test fun beatCounterIgnoresFlicker() {
        val c = ProximityBeatCounter(Tempo(), startMs = 0)
        c.feed(true, 2_000); c.feed(false, 2_100); c.feed(true, 2_200)
        assertEquals(1, c.events.size)
    }

    // ---- Pocket mode on synthetic signals ----

    /** Phone in a pocket: gravity on y plus the second derivative of a smooth up/down displacement. */
    private fun pocket(reps: Int, amp: Double, upMs: Long, kipBoost: Double = 0.0, swayAmp: Double = 0.0): PocketRepDetector {
        val d = PocketRepDetector()
        val hz = 50
        val rest = 1000L
        val cycle = 2 * upMs + rest
        val total = 1500L + reps * cycle + 1500
        var t = 0L
        while (t <= total) {
            val tt = t - 1500
            var acc = 0.0
            if (tt >= 0 && tt < reps * cycle) {
                val local = tt % cycle
                val w = PI / (upMs / 1000.0)
                acc = when {
                    local < upMs -> amp / 2 * w * w * cos(w * local / 1000.0)
                    local < 2 * upMs -> -amp / 2 * w * w * cos(w * (local - upMs) / 1000.0)
                    else -> 0.0
                } * (1 + kipBoost)
            }
            val sway = swayAmp * sin(t / 1000.0 * 2 * PI)
            d.feed(sway, 9.81 + acc, 0.0, t)
            t += 1000L / hz
        }
        return d
    }

    @Test fun pocketCountsCleanReps() {
        val d = pocket(reps = 5, amp = 0.5, upMs = 1300)
        assertEquals(5, d.reps)
        assertTrue((d.averageSmoothness ?: 0) > 50)
    }

    @Test fun pocketRejectsKippingAndStops() {
        val d = pocket(reps = 4, amp = 0.5, upMs = 600, kipBoost = 4.0)
        assertEquals(0, d.reps)
        assertTrue(d.stopped)
    }

    @Test fun pocketRejectsSwinging() {
        val d = pocket(reps = 3, amp = 0.5, upMs = 1300, swayAmp = 6.0)
        assertTrue(d.events.any { it.fault == "Swinging" })
    }

    // ---- Hold sensor ----

    @Test fun holdClockRunsOnlyInsideTheWindow() {
        val m = HoldTiltMonitor(windowDeg = 12.0, graceMs = 1500)
        repeat(20) { m.calibrate(0.0, 9.81, 0.0) }
        m.finishCalibration()
        var t = 0L
        repeat(51) { m.feed(0.0, 9.81, 1.0, t); t += 100 } // ~6° off: inside, 5 s
        val a = Math.toRadians(30.0)
        repeat(10) { m.feed(9.81 * sin(a), 9.81 * cos(a), 0.0, t); t += 100 } // 30° off for 1 s
        assertEquals(5_000L, m.heldMs)
        assertEquals(0, m.breaks)
        repeat(20) { m.feed(9.81 * sin(a), 9.81 * cos(a), 0.0, t); t += 100 } // out > 1.5 s: break
        assertEquals(1, m.breaks)
    }

    // ---- Camera rules on synthetic landmarks ----

    private fun pose(f: (MutableList<Landmark>) -> Unit): List<Landmark> =
        MutableList(PoseIndex.COUNT) { Landmark(0.5, 0.5, 0.95) }.also(f)

    /** Side-view push-up with the given elbow bend (0 top .. 1 bottom) and hip drop. */
    private fun pushUp(bend: Double, hipDrop: Double = 0.0) = pose { l ->
        val shY = 0.55 + 0.15 * bend
        val sh = Landmark(0.3, shY); val wr = Landmark(0.3, 0.8)
        // elbow pushed back as the arm bends: straight at bend 0, ~70° at bend 1
        val el = Landmark(0.3 + 0.12 * bend, (shY + 0.8) / 2)
        // hip on the shoulder-ankle line (straight body) plus any sag
        val hip = Landmark(0.55, shY + (0.78 - shY) * (0.25 / 0.55) + hipDrop)
        val ank = Landmark(0.85, 0.78)
        listOf(PoseIndex.L_SHOULDER to sh, PoseIndex.R_SHOULDER to sh, PoseIndex.L_ELBOW to el, PoseIndex.R_ELBOW to el,
            PoseIndex.L_WRIST to wr, PoseIndex.R_WRIST to wr, PoseIndex.L_HIP to hip, PoseIndex.R_HIP to hip,
            PoseIndex.L_KNEE to Landmark((hip.x + ank.x) / 2, (hip.y + ank.y) / 2), PoseIndex.R_KNEE to Landmark((hip.x + ank.x) / 2, (hip.y + ank.y) / 2),
            PoseIndex.L_ANKLE to ank, PoseIndex.R_ANKLE to ank, PoseIndex.NOSE to Landmark(0.22, shY - 0.03)).forEach { (i, p) -> l[i] = p }
    }

    @Test fun anglesAndFraming() {
        assertEquals(90.0, PoseMath.angle(Landmark(0.0, 0.0), Landmark(0.0, 1.0), Landmark(1.0, 1.0)), 1e-6)
        assertTrue(PoseMath.framing(pushUp(0.0)).ok)
        assertFalse(PoseMath.framing(pushUp(0.0).toMutableList().also { it[PoseIndex.L_ANKLE] = Landmark(0.99, 0.8) }).ok)
        assertFalse(PoseMath.framing(null).ok)
    }

    @Test fun pushUpRepNeedsFullRangeAndStraightBody() {
        val c = PoseRepCounter(PoseExercise.PUSH_UP)
        var t = 0L
        fun go(vararg bends: Double, hip: Double = 0.0) = bends.forEach { c.feed(pushUp(it, hip), t); t += 33 }
        go(0.0, 0.3, 0.6, 1.0, 1.0, 0.6, 0.3, 0.0) // full rep
        assertEquals(1, c.reps)
        go(0.0, 0.3, 0.5, 0.3, 0.0) // half rep: no count
        assertEquals(1, c.reps)
        assertEquals("Short range: didn't reach the bottom", c.events.last().fault)
        go(0.0, 0.3, 0.6, 1.0, 0.6, 0.3, 0.0, hip = 0.12) // hips sagging
        assertEquals(1, c.reps)
        assertTrue(c.stopped)
    }

    @Test fun horizontalHoldWindow() {
        val h = PoseHoldTimer(PoseExercise.HORIZONTAL_HOLD)
        val flat = pose { l ->
            listOf(PoseIndex.L_SHOULDER to Landmark(0.3, 0.5), PoseIndex.L_HIP to Landmark(0.55, 0.5), PoseIndex.L_KNEE to Landmark(0.7, 0.5),
                PoseIndex.L_ANKLE to Landmark(0.85, 0.51)).forEach { (i, p) -> l[i] = p }
        }
        var t = 0L
        repeat(31) { h.feed(flat, t); t += 100 }
        assertEquals(3_000L, h.heldMs)
    }

    @Test fun oneEuroSmoothsJitter() {
        val f = OneEuroFilter()
        var maxDev = 0.0
        for (i in 0..100) {
            val noisy = 0.5 + if (i % 2 == 0) 0.02 else -0.02
            val out = f.filter(noisy, i * 33L)
            if (i > 10) maxDev = maxOf(maxDev, kotlin.math.abs(out - 0.5))
        }
        assertTrue("dev $maxDev", maxDev < 0.012)
    }

    // ---- Anti-cheat, taps, conservative start ----

    @Test fun spikesAndTierJumps() {
        assertTrue(AntiCheat.isSpike(16.0, 10.0))
        assertFalse(AntiCheat.isSpike(15.0, 10.0))
        assertFalse(AntiCheat.isSpike(4.0, 2.0)) // tiny numbers are progress, not cheating
        assertTrue(AntiCheat.isTierJump(Tier.BEGINNER, Tier.ADVANCED, 0L, 3_600_000L))
        assertFalse(AntiCheat.isTierJump(Tier.BEGINNER, Tier.ADVANCED, 0L, 2 * AntiCheat.DAY_MS))
        assertFalse(AntiCheat.isTierJump(Tier.BEGINNER, Tier.INTERMEDIATE, 0L, 1000L))
        assertTrue(ReviewFlag.SPIKE.blocksRanking && !ReviewFlag.FORM_NOT_CONFIRMED.blocksRanking)
    }

    @Test fun doubleTapsAreOneRep() {
        assertEquals(listOf(0L, 1000L, 2500L), cleanTaps(listOf(0, 300, 1000, 1100, 2500), 0.8))
    }

    @Test fun conservativeStartRamps() {
        assertEquals(0.80, ConservativeStart.next(0.65, 1.05, 5), 1e-9)
        assertEquals(0.72, ConservativeStart.next(0.65, 1.0, 8), 1e-9)
        assertEquals(0.65, ConservativeStart.next(0.65, 1.0, 9), 1e-9)
        assertEquals(0.65, ConservativeStart.next(0.65, 0.9, 3), 1e-9)
        assertEquals(1.0, ConservativeStart.next(0.95, 1.2, 4), 1e-9)
    }

    @Test fun demosShareLimbLayout() {
        AssessmentTest.entries.forEach { t ->
            val d = ChallengePictograms.demo(t)
            assertEquals(t.name, d.start.limbs.size, d.end.limbs.size)
            assertEquals(t.name, d.start.props.size, d.end.props.size)
            val mid = ChallengePictograms.lerp(d.start, d.end, 0.5f)
            assertEquals((d.start.head.x + d.end.head.x) / 2, mid.head.x, 1e-4f)
        }
    }
}
