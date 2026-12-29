package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.MuscleActions
import com.esf.calisthenics.core.domain.body.MuscleWork
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MuscleFocus
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V42MobilityTest {
    private val day = 86_400_000L
    private fun athlete(tier: Tier = Tier.INTERMEDIATE, vararg w: WorkoutRecord) = Athlete("a", "Test", tier = tier, workouts = w.toList())
    private fun did(id: String, n: Int) = WorkoutRecord("w", "Any", Tier.INTERMEDIATE, CircuitMode.STRENGTH, 1.0, 1, 1200, 1200, 20_000 * day, items = listOf(ExerciseLog(id, id, ExerciseCatalog.find(id)!!.unit, n, n, n)))

    @Test fun every_stretch_is_real_drawn_and_opens_real_muscles() {
        assertEquals(18, Mobility.ids.size)
        for (id in Mobility.ids) {
            assertNotNull(id, ExerciseCatalog.find(id)); assertNotNull(id, MoveGuides.of(id))
            assertTrue(id, Mobility.muscles(id).isNotEmpty())
            Mobility.muscles(id).forEach { assertNotNull("$id: $it", Anatomy.find(it)) }
        }
        assertEquals("couch_stretch", Mobility.stretchFor("rectus_femoris")?.id)
        assertEquals("calf_stretch", Mobility.stretchFor("calf_inner")?.id)
        assertNull(Mobility.stretchFor("eye_ring"))
    }

    @Test fun a_stretch_is_no_strength_work_no_skill_and_no_machine_judges_it() {
        for (id in Mobility.ids) {
            assertTrue(id, MuscleWork.of(id).values.all { it == MuscleWork.STEADY })
            assertEquals(id, listOf(SensorMode.TAP), WorkoutCounting.plan(ExerciseCatalog.find(id)!!).rule.modes)
        }
        assertTrue(MovementMastery.of(athlete()).movements.none { Mobility.has(it.exercise.id) })
        val now = 20_001 * day
        assertTrue(NextMove.analyse(athlete(), MuscleFocus(), now).moves.none { Mobility.has(it.exercise.id) })
    }

    @Test fun sessions_keep_their_time_and_a_sore_joint_gets_another_stretch() {
        val a = athlete(Tier.INTERMEDIATE, did("forward_fold", 300))
        fun moves(x: Athlete, f: Focus, week: Long) = FocusTraining.plan(x, f, (20_000 + week * 7) * day).workout.blocks.flatMap { it.items }
        for (w in 0L..3L) {
            assertTrue(moves(a, Focus.FLEXIBILITY, w).all { it.target == 40 })
            for (s in SoreArea.entries) for (f in listOf(Focus.FLEXIBILITY, Focus.MOBILITY)) {
                val m = moves(a.copy(sore = mapOf(s to 1L)), f, w)
                assertTrue("$s $f: ${m.map { it.exercise.id }}", m.size >= 3 && m.count { Mobility.has(it.exercise.id) } >= m.size - 2)
            }
        }
    }

    @Test fun helpers_and_opponents_are_never_the_same_and_no_trained_muscle_is_left_out() {
        for (x in MuscleActions.all) {
            (x.with + x.against).forEach { assertNotNull(it, Anatomy.find(it)) }
            assertTrue(x.forth, (x.with intersect x.against.toSet()).isEmpty())
        }
        assertEquals(emptyList<String>(), Anatomy.all.filter { it.trains && MuscleActions.of(it.id).isEmpty() }.map { it.id })
        val b = MuscleActions.of("brachialis").single()
        assertEquals("Bends the elbow", b.action); assertTrue("triceps_long" in b.against && "biceps_long" in b.helpers && "brachialis" !in b.helpers)
        assertEquals("Straightens the elbow", MuscleActions.of("anconeus").single().action)
    }

    @Test fun every_best_move_says_what_follows() {
        val push = ExerciseCatalog.find("pushup")!!
        val f = NextMove.follow(athlete(), push)
        assertEquals("archer_pushup", f.next?.id); assertFalse(f.ready)
        assertEquals("Then: ${f.goal} reps in one round opens Archer push-up.", f.words)
        assertTrue(NextMove.follow(athlete(Tier.INTERMEDIATE, did("pushup", 60)), push).ready)
        for (t in Tier.entries) for (x in ExerciseCatalog.builtIn) NextMove.follow(athlete(t), x).let { n ->
            assertTrue(x.id, n.words.isNotBlank() && n.next?.id != x.id && (n.next == null || n.next!!.level >= x.level))
        }
    }
}
