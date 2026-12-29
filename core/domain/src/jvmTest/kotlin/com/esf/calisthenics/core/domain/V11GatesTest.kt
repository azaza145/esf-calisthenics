package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.story.Boss
import com.esf.calisthenics.core.domain.story.BossRecord
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.story.PersonalCase
import com.esf.calisthenics.core.domain.story.PersonalCases
import com.esf.calisthenics.core.domain.story.ShadowGrade
import com.esf.calisthenics.core.domain.story.ShadowSquad
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V11GatesTest {
    private val athlete = Athlete(
        "a", "Test", tier = Tier.INTERMEDIATE, verified = true, startFactor = 1.0,
        assessment = AssessmentEngine.evaluate(AssessmentTest.entries.associateWith { it.anchors[2] }, 0),
    )

    @Test fun every_gate_has_two_stages_and_a_one_move_boss_and_fits_the_time_limit() {
        Tier.entries.forEach { t ->
            (0L until 8L).forEach { week ->
                val c = Gates.gate(athlete, t, week).circuit
                assertEquals(3, c.blocks.size)
                assertTrue(c.blocks.all { it.items.isNotEmpty() })
                assertEquals(1, c.blocks.last().items.size)
                assertEquals(Gates.BOSS_ROUNDS, c.blocks.last().rounds)
                assertTrue(c.custom)
                assertTrue("${c.estimatedMinutes} min", SessionScoring.estimatedSeconds(c) < Gates.TIME_LIMIT_SECONDS)
            }
        }
        assertEquals(4, (0L until 4L).map { Gates.gate(athlete, Tier.BEGINNER, it).boss }.toSet().size)
    }

    private suspend fun play(c: Circuit, factor: Int, seconds: Int): Pair<Athlete, Boolean?> {
        val repo = object : AthleteRepository {
            override val athlete = MutableStateFlow<Athlete?>(this@V11GatesTest.athlete)
            override suspend fun current() = athlete.value
            override suspend fun save(athlete: Athlete) { this.athlete.value = athlete }
        }
        val blocks = c.blocks.mapIndexed { b, x ->
            val t = x.items.map { it.target * x.rounds }
            BlockResult(b, t, t.map { it * factor / 100 }, SessionScoring.estimatedSeconds(x), x.items.map { it.target })
        }
        val out = CompleteWorkoutUseCase(repo) { 10 * DAY_MS }(c, blocks, seconds)
        return repo.current()!! to out.gateCleared
    }

    @Test fun gate_needs_every_target_inside_the_limit_and_pays_gems_once_without_elo() = runTest {
        val gate = Gates.gate(athlete, Tier.INTERMEDIATE, 3)
        val (won, cleared) = play(gate.circuit, 100, 24 * 60)
        assertEquals(true, cleared)
        assertEquals(athlete.rating, won.rating)
        assertTrue(won.totalXp > 0)
        val paid = Gates.claim(won, GrowthState(), gate.id)
        assertEquals(Gates.gems(Tier.INTERMEDIATE), paid.gems)
        assertEquals(paid, Gates.claim(won, paid, gate.id))

        assertEquals(false, play(gate.circuit, 100, 31 * 60).second)
        assertEquals(false, play(gate.circuit, 90, 24 * 60).second)
        val rushed = play(gate.circuit, 100, 5 * 60)
        assertEquals(false, rushed.second)
        assertFalse(Gates.canClaim(rushed.first, GrowthState(), gate.id))
    }

    @Test fun normal_workouts_are_not_gates() = runTest {
        val c = com.esf.calisthenics.core.domain.training.CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.STRENGTH, null)
        val (a, cleared) = play(c, 100, 40 * 60)
        assertNull(cleared)
        assertNull(a.workouts.single().gateId)
    }

    @Test fun extra_reps_on_one_move_cannot_hide_a_missed_one() {
        val w = session(0, 10).copy(gateId = "gate-1-BEGINNER", elapsedSeconds = 1200)
        assertTrue(Gates.cleared(w))
        val uneven = w.copy(completion = 1.1, items = listOf(w.items[0].copy(total = 60), w.items[0].copy(total = 29)))
        assertFalse(Gates.cleared(uneven))
    }

    @Test fun each_opponent_keeps_its_own_record_and_the_one_of_this_week_comes_first() {
        fun won(week: Long, tier: Tier, seconds: Int, id: String) = session(0, 10, id = id).copy(gateId = Gates.id(week, tier), elapsedSeconds = seconds)
        val a = athlete.copy(workouts = listOf(
            won(4, Tier.BEGINNER, 1100, "a"), won(8, Tier.INTERMEDIATE, 1300, "b"), won(6, Tier.BEGINNER, 900, "c"),
            won(4, Tier.LEGEND, 800, "late").copy(elapsedSeconds = 31 * 60), won(4, Tier.LEGEND, 800, "cheat").copy(suspicious = true),
        ))
        val r = Gates.records(a, 9)
        assertEquals(listOf(0, 1, 2, 3), r.map { it.weeksAway })
        assertEquals(Gates.gate(a, Tier.BEGINNER, 9).boss, r.first().boss.title)
        assertEquals(Boss.entries.toSet(), r.map { it.boss }.toSet())
        assertEquals(BossRecord(Gates.boss(4L), 2, "C", 1100, 3), r.last())
        assertEquals(1, r.single { it.boss == Gates.boss(6L) }.wins)
        assertEquals(BossRecord(Gates.boss(9L), 0, null, null, 0), r.first())
    }

    @Test fun the_opponent_is_read_from_the_id_of_a_gate() {
        Tier.entries.forEach { t -> (0L until 5L).forEach { assertEquals(Gates.boss(it), Gates.boss(Gates.id(it, t))) } }
        listOf("strength-1", "gate-", "gate-x-BEGINNER", "gate-7").forEach { assertNull(it, Gates.boss(it)) }
    }

    // --- squad and own case -------------------------------------------------------------------

    private fun session(day: Int, best: Int, target: Int = 30, total: Int = target, id: String = "pushup", suspicious: Boolean = false) = WorkoutRecord(
        "w$day$id", "c", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 10, 1000, 1000, (100L + day) * DAY_MS, suspicious = suspicious,
        items = listOf(ExerciseLog(id, id, MeasureUnit.REPS, target, total, best)),
    )

    private fun log(vararg w: WorkoutRecord) = athlete.copy(workouts = w.sortedByDescending { it.atMillis })

    @Test fun beaten_past_selves_join_and_get_promoted() {
        val a = log(session(0, 10), session(3, 12), session(6, 11), session(9, 14), session(12, 40, suspicious = true), session(1, 5, id = "air_squat"))
        val s = ShadowSquad.of(a).single()
        assertEquals(12, s.beaten)
        assertEquals(14, s.best)
        assertEquals(2, s.wins)
        assertEquals(ShadowGrade.SOLDIER, s.grade)
        assertEquals(listOf(5), ShadowSquad.waiting(a).map { it.best })
        assertTrue(ShadowSquad.of(athlete).isEmpty())
    }

    private fun case(vararg w: WorkoutRecord) = PersonalCases.investigate(log(*w)) as PersonalCase.Open
    private fun guilty(c: PersonalCase.Open) = c.leads.filter { it.guilty }.map { it.name }

    @Test fun no_case_without_enough_sessions_or_while_improving() {
        assertEquals(PersonalCase.NeedsMoreData(4), PersonalCases.investigate(athlete))
        assertEquals(PersonalCase.NeedsMoreData(2), PersonalCases.investigate(log(session(0, 10), session(3, 10))))
        assertEquals(PersonalCase.AllClear(1), PersonalCases.investigate(log(session(0, 10), session(3, 11), session(6, 12), session(9, 13))))
    }

    @Test fun each_cause_is_found_from_its_own_pattern() {
        assertEquals(listOf("The same routine"), guilty(case(session(0, 10), session(3, 10), session(6, 10), session(9, 10))))
        assertEquals(listOf("Too little rest"), guilty(case(session(0, 10), session(1, 10), session(2, 9), session(3, 9))))
        assertEquals(listOf("Long breaks"), guilty(case(session(0, 10), session(9, 10), session(18, 10), session(28, 10))))
        assertEquals(listOf("Targets too hard"), guilty(case(session(0, 10, total = 20), session(3, 9, total = 19), session(6, 9, total = 21), session(9, 10, total = 20))))
    }

    @Test fun other_moves_of_the_same_family_count_as_missing_rest() {
        val pushEveryDay = arrayOf(session(0, 10), session(3, 10), session(6, 10), session(9, 10)) +
            listOf(1, 2, 4, 5, 7, 8).map { session(it, 8, id = "bench_dip") }.mapIndexed { i, w -> w.copy(items = w.items.map { it.copy(bestRound = 8 + i) }) }
        assertEquals(listOf("Too little rest"), guilty(case(*pushEveryDay)))
    }

    @Test fun an_unexplained_plateau_is_said_to_be_unexplained() {
        val c = case(session(0, 10, 30), session(3, 10, 36), session(6, 10, 30), session(9, 10, 40))
        assertNull(c.what)
        assertTrue(guilty(c).isEmpty())
        assertEquals(3, c.stuckSessions)
    }
}
