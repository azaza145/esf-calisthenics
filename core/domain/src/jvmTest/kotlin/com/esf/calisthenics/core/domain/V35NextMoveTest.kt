package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.Mark
import com.esf.calisthenics.core.domain.body.MuscleSecrets
import com.esf.calisthenics.core.domain.body.MuscleWork
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.body.Ready
import com.esf.calisthenics.core.domain.body.Team
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyGoal
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MuscleFocus
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V35NextMoveTest {
    private val hour = 3_600_000L
    private val now = 20_000L * 24 * hour + 12 * hour

    private fun log(id: String, best: Int, rounds: Int = 4, target: Int = best * rounds, total: Int = best * rounds, kg: Double = 0.0) =
        ExerciseCatalog.find(id)!!.let { ExerciseLog(id, it.name, it.unit, target, total, best, kg) }

    private fun workout(hoursAgo: Int, vararg logs: ExerciseLog, custom: Boolean = false) = WorkoutRecord(
        "w$hoursAgo", "Test", Tier.INTERMEDIATE, CircuitMode.STRENGTH, 1.0, 50, 1200, 1210, now - hoursAgo * hour, items = logs.toList(), custom = custom,
    )

    private fun athlete(vararg w: WorkoutRecord, tier: Tier = Tier.INTERMEDIATE) = Athlete("a", "Test", tier = tier, workouts = w.toList().sortedByDescending { it.atMillis })

    @Test fun everyMuscleIsExplainedInAFewWords() {
        assertEquals(102, Anatomy.all.size)
        assertEquals("ids are unique", 102, Anatomy.all.map { it.id }.toSet().size)
        for (m in Anatomy.all) for (t in listOf(m.name, m.latin, m.job, m.strong, m.weak, m.feel, m.stretch, m.fact, m.limit)) {
            assertTrue("${m.id}: \"$t\"", t.isNotBlank() && t.length <= 170 && !t.contains("—"))
        }
        assertEquals("lats", Anatomy.search("latissimus").first().id)
        assertEquals(setOf("calf_inner", "calf_outer", "soleus"), Anatomy.search("calf").map { it.id }.toSet().filter { it.startsWith("calf") || it == "soleus" }.toSet())
        assertEquals(102, Anatomy.search(" ").size)
    }

    @Test fun everyExerciseOfTheLibraryHasItsMuscles() {
        val missing = ExerciseCatalog.builtIn.filter { MuscleWork.of(it.id).isEmpty() }.map { it.id }
        assertTrue("without muscles: $missing", missing.isEmpty())
        val unknown = MuscleWork.listed.filter { it != "flow_sit_up" && ExerciseCatalog.find(it) == null }
        assertTrue("not in the library: $unknown", unknown.isEmpty())
        assertEquals("listed twice", MuscleWork.listed.size, MuscleWork.listed.toSet().size)
        for (x in ExerciseCatalog.builtIn) for (id in MuscleWork.of(x).keys) assertNotNull("${x.id}: $id", Anatomy.find(id))
        for (m in FlowMove.entries) assertTrue(m.name, MuscleWork.of(FlowWorkout.exercise(m)).isNotEmpty())
        for (s in SkillCatalog.skills) assertNotNull(s.id, SkillPaths.goalMove(s.id))
    }

    /** The parts of the body named in the library must do real work in the muscle map too. */
    @Test fun theMusclesAgreeWithTheLibrary() {
        val part = mapOf(
            "CHEST" to setOf("pec_middle", "pec_lower", "pec_upper"), "BICEPS" to setOf("biceps_long", "biceps_short", "brachialis"),
            "TRICEPS" to setOf("triceps_long", "triceps_lateral", "triceps_medial"), "QUADS" to setOf("vastus_lateralis", "rectus_femoris"),
            "GLUTES" to setOf("glute_max", "glute_med"), "HAMSTRINGS" to setOf("semitendinosus", "biceps_femoris_long"), "CALVES" to setOf("calf_inner", "soleus", "tibialis_anterior"),
            "ABS" to setOf("abs", "psoas"), "OBLIQUES" to setOf("external_oblique"), "FOREARMS" to setOf("finger_flexors"), "LOWER_BACK" to setOf("longissimus"),
            "SHOULDERS" to setOf("delt_front", "delt_side", "delt_rear", "biceps_long"), "BACK" to setOf("lats", "trap_middle", "trap_lower", "rhomboids"),
        )
        // Named there for the stretch or the balance they ask for, not for the work.
        val other = setOf("inverted_hang: SHOULDERS", "ring_rollout: SHOULDERS", "inverted_cross: BACK", "scapula_pushup: SHOULDERS")
        // A stretch is filed under what it opens.
        val wrong = ExerciseCatalog.builtIn.filterNot { Mobility.has(it.id) }.flatMap { x ->
            x.muscles.filter { it.name in part && part.getValue(it.name).none { m -> (MuscleWork.of(x)[m] ?: 0.0) >= MuscleWork.HELPER } }.map { "${x.id}: $it" }
        } - other
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun everyMuscleToTrainHasAMoveAndTheTeamsExist() {
        for (t in Team.entries) for (m in t.muscles) assertNotNull(m, Anatomy.find(m))
        for (m in Team.entries.flatMap { it.muscles.toList() }) assertTrue(m, MuscleWork.movesFor(m).any { it.second >= MuscleWork.HELPER })
        val beginner = athlete(tier = Tier.BEGINNER).copy(gear = GearProfile())
        for (m in Anatomy.all) assertTrue(m.id, MuscleSecrets.wake(m.id, beginner).size >= 3)
        for (g in BodyGoal.entries) assertTrue(g.name, (0L..40L).map { MuscleSecrets.ofDay(g, it).title }.toSet().size >= 5)
    }

    @Test fun musclesTireAndComeBack() {
        val a = athlete(workout(2, log("pullup", 8, rounds = 5)))
        val fresh = NextMove.muscles(a, now).getValue("lats")
        assertEquals(5.0, fresh.week, 0.01)
        assertEquals(Ready.TIRED, fresh.state)
        assertEquals("half as much for a helper", 2.5, NextMove.muscles(a, now).getValue("biceps_long").week, 0.01)
        assertEquals(Ready.RECOVERING, NextMove.muscles(a, now + 24 * hour).getValue("lats").state)
        assertEquals(Ready.FRESH, NextMove.muscles(a, now + 60 * hour).getValue("lats").state)
        assertEquals(100, NextMove.muscles(a, now).getValue("vastus_lateralis").ready)
        assertEquals(null, NextMove.muscles(a, now).getValue("vastus_lateralis").idleDays)
        assertEquals("a week later it no longer counts", 0.0, NextMove.muscles(a, now + 8 * 24 * hour).getValue("lats").week, 0.0)
    }

    @Test fun marksLikeAChessPlayer() {
        val old = workout(200, log("pullup", 8), log("pushup", 20), log("bar_dip", 10), log("plank", 60))
        val a = athlete(old, workout(3, log("pullup", 9), log("pushup", 20, rounds = 5), log("bar_dip", 10, target = 40, total = 36), log("plank", 30, target = 240, total = 90), log("air_squat", 20)))
        val r = NextMove.review(a, a.workouts.first())
        assertEquals(listOf(Mark.BRILLIANT, Mark.GREAT, Mark.INACCURACY, Mark.MISTAKE, Mark.BOOK), r.moves.map { it.mark })
        assertEquals("(100 + 100 + 90 + 37.5 + 100) / 5", 86, r.accuracy)
        // The same muscles again, hours later.
        val tired = athlete(workout(20, log("pullup", 8, rounds = 6), log("chest_to_bar", 5, rounds = 4)), workout(300, log("pullup", 8, rounds = 8)), workout(5, log("pullup", 6)))
        val again = NextMove.review(tired, tired.workouts.first()).moves.single()
        assertEquals(Mark.INACCURACY, again.mark)
        assertTrue(again.why, "lats" in again.why || "under the biceps" in again.why)
        assertEquals("Free Flow asks for nothing", null, NextMove.review(a, workout(1, log("pushup", 10), custom = true)).accuracy)
    }

    @Test fun theBestMovesAreForWhatIsMissing() {
        val pusher = athlete(*(0..5).map { workout(30 + 48 * it, log("pushup", 20), log("bar_dip", 10), log("pike_pushup", 10)) }.toTypedArray())
        val an = NextMove.analyse(pusher, MuscleFocus(), now)
        val push = an.duels.first()
        assertTrue("push is ahead", push.lead > 5 && !push.even)
        assertEquals(3, an.moves.size)
        assertTrue(an.moves.joinToString { it.exercise.id }, an.moves.none { it.exercise.domain == Domain.PUSH })
        assertTrue(an.moves.all { it.gain > 0 && it.amount > 0 })
        assertTrue(an.position in 5..60)
        val line = NextMove.line(an.moves)
        assertEquals(3, line.blocks.size)
        assertTrue("never a rated game", line.custom)
    }

    @Test fun theBestMovesFitTheAthlete() {
        for (tier in Tier.entries) for (goal in BodyGoal.entries) {
            val bare = athlete(tier = tier).copy(gear = GearProfile(owned = emptySet()), sore = mapOf(SoreArea.WRIST to 1L))
            val moves = NextMove.analyse(bare, MuscleFocus(goal), now).moves
            assertEquals("$tier $goal", 3, moves.size)
            for (m in moves) {
                assertTrue(m.exercise.id, m.exercise.level <= tier)
                assertFalse(m.exercise.id, m.exercise.uses(Equipment.BAR) || m.exercise.uses(Equipment.RINGS))
            }
        }
        val chosen = NextMove.analyse(athlete(), MuscleFocus(muscles = listOf("calf_inner")), now).moves.first()
        assertTrue(chosen.exercise.id, "calf_inner" in chosen.main)
        assertTrue(chosen.why, "inner calf" in chosen.why)
        val lever = NextMove.analyse(athlete(), MuscleFocus(skill = "front_lever"), now)
        assertNotNull(lever.path)
        assertTrue(lever.moves.any { "lats" in it.main || "abs" in it.main })
    }

    @Test fun aChosenMuscleGetsItsOwnWorkout() {
        for (id in Team.entries.flatMap { it.muscles.toList() }) {
            val moves = NextMove.forMuscle(athlete(), id, MuscleFocus(BodyGoal.BIGGER), now)
            assertTrue(id, moves.isNotEmpty() && moves.map { it.exercise.id }.toSet().size == moves.size)
            for (m in moves) assertTrue("$id: ${m.exercise.id}", (MuscleWork.of(m.exercise)[id] ?: 0.0) >= MuscleWork.HELPER && m.main.first() == id)
        }
        val lats = NextMove.forMuscle(athlete(), "lats", MuscleFocus(), now)
        assertEquals(3, lats.size)
        assertEquals("Lats", NextMove.line(lats).blocks.first().name)
        assertTrue("nothing works the scalp", NextMove.forMuscle(athlete(), "scalp", MuscleFocus(), now).isEmpty())
    }

    /** Also for a muscle that only ever helps, and never while it is tired. */
    @Test fun aChosenMuscleComesFirstOrSaysWhenItIsBack() {
        for (id in Team.entries.flatMap { it.muscles.toList() } + listOf("serratus", "tibialis_anterior", "adductor_magnus")) {
            val first = NextMove.analyse(athlete(), MuscleFocus(muscles = listOf(id)), now).moves.first()
            assertTrue("$id: ${first.exercise.id}", (MuscleWork.of(first.exercise)[id] ?: 0.0) >= MuscleWork.HELPER && id in first.main)
            assertTrue(first.why, first.why.startsWith("You chose your"))
        }
        val tired = athlete(workout(3, log("pullup", 8, rounds = 6)))
        val an = NextMove.analyse(tired, MuscleFocus(muscles = listOf("lats", "soleus")), now)
        assertEquals(listOf("lats"), an.waiting.map { it.id })
        val hours = an.waiting.single().wait
        assertTrue(NextMove.muscles(tired, now + (hours - 1) * hour).getValue("lats").ready < NextMove.WORKS_FROM)
        assertTrue(NextMove.muscles(tired, now + hours * hour).getValue("lats").ready >= NextMove.WORKS_FROM)
        assertTrue(an.moves.none { "lats" in it.main })
    }

    @Test fun anExerciseThatStopsMovingIsNoticed() {
        val a = athlete(*(0..5).map { workout(24 + 72 * it, log("pullup", 8)) }.toTypedArray())
        val stuck = NextMove.analyse(a, MuscleFocus(), now).stuck.single()
        assertEquals("pullup", stuck.exercise.id)
        assertEquals(5, stuck.sessions)
        val growing = athlete(*(0..5).map { workout(24 + 72 * it, log("pullup", 12 - it)) }.toTypedArray())
        assertTrue(NextMove.analyse(growing, MuscleFocus(), now).stuck.isEmpty())
    }

    @Test fun nothingToReadIsSaidPlainly() {
        val an = NextMove.analyse(athlete(), MuscleFocus(), now)
        assertEquals(0, an.games)
        assertEquals(0, an.position)
        assertTrue(an.reviews.isEmpty() && an.duels.all { it.even })
        assertTrue(an.headline, "one workout" in an.headline)
    }
}
