package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.GrowthRepository
import com.esf.calisthenics.core.domain.story.CaseFiles
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.PowerStats
import com.esf.calisthenics.core.domain.story.QuestKind
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.domain.usecase.StoryUseCases
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class V10StoryTest {
    /** Monday 2026-12-21. */
    private val monday = Season.epochDay(2026, 12, 21)
    private val week = Weekly.weekIndex(monday)
    private val athlete = Athlete("a", "Test")

    private fun clear(g: GrowthState, day: Long, a: Athlete = athlete): GrowthState =
        QuestMove.entries.fold(g) { s, m -> DailyQuest.log(a, s, m, 1000, day) }

    private fun workout(day: Long, suspicious: Boolean = false) = WorkoutRecord(
        "w$day", "c", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 100, 1000, 1000, day * DAY_MS + 1, suspicious = suspicious,
    )

    @Test fun clearing_pays_once_and_never_past_the_target() {
        val once = clear(GrowthState(), monday)
        assertTrue(once.story.quest!!.cleared)
        assertEquals(once.story.quest!!.targets, once.story.quest!!.done)
        assertEquals(DailyQuest.gems(athlete), once.gems)
        assertEquals(once, clear(once, monday))
        // Phone clock moved back a day: nothing to earn again.
        assertEquals(once, clear(once, monday - 1))
    }

    @Test fun targets_stay_fixed_after_the_first_set_and_mistakes_can_be_corrected() {
        val g = DailyQuest.log(athlete, GrowthState(), QuestMove.PUSH_UPS, 5, monday)
        val stronger = athlete.copy(tier = Tier.LEGEND)
        assertEquals(g.story.quest!!.targets, DailyQuest.today(stronger, g, monday).targets)
        val undone = DailyQuest.log(athlete, g, QuestMove.PUSH_UPS, -10, monday)
        assertEquals(0, undone.story.quest!!.done[QuestMove.PUSH_UPS.name])
    }

    @Test fun one_missed_day_gives_a_smaller_quest_that_saves_the_streak() {
        val two = clear(clear(GrowthState(), monday), monday + 1)
        assertEquals(2, two.story.questStreak)
        assertEquals(QuestKind.COMEBACK, DailyQuest.kind(athlete, two, monday + 3))
        val legend = athlete.copy(tier = Tier.LEGEND, verified = true)
        val small = DailyQuest.targets(legend, two, monday + 3).getValue(QuestMove.SQUATS.name)
        assertTrue(small < DailyQuest.targets(legend, two, monday + 2).getValue(QuestMove.SQUATS.name))
        assertEquals(3, clear(two, monday + 3).story.questStreak)
        // Two missed days: a fresh start, with a normal quest.
        assertEquals(QuestKind.NORMAL, DailyQuest.kind(athlete, two, monday + 4))
        assertEquals(1, clear(two, monday + 4).story.questStreak)
    }

    @Test fun sunday_is_a_recovery_day() {
        assertEquals(QuestKind.RECOVERY, DailyQuest.kind(athlete, GrowthState(), monday + 6))
        assertEquals(QuestKind.NORMAL, DailyQuest.kind(athlete, GrowthState(), monday + 5))
    }

    @Test fun every_target_is_positive_and_inside_its_limits() {
        Tier.entries.forEach { t ->
            val targets = DailyQuest.targets(athlete.copy(tier = t), GrowthState(), monday)
            QuestMove.entries.forEach { assertTrue(targets.getValue(it.name) in it.min..it.max) }
        }
    }

    @Test fun every_case_is_complete_and_fair() {
        assertEquals(CaseFiles.all.size, CaseFiles.all.map { it.id }.toSet().size)
        CaseFiles.all.forEach { c ->
            assertEquals(c.id, CaseFiles.CLUES, c.clues.size)
            assertEquals(c.id, 3, c.suspects.map { it.id }.toSet().size)
            assertTrue(c.id, c.suspects.any { it.id == c.culprit })
            c.suspects.filter { it.id != c.culprit }.forEach { assertTrue("${c.id}/${it.id}", it.alibi.isNotBlank()) }
        }
        assertEquals(CaseFiles.all.size, (0L until 6L).map { CaseFiles.forWeek(week + it).id }.toSet().size)
    }

    @Test fun one_clue_per_training_day() {
        val g = clear(GrowthState(), monday)
        // Same day as the quest, a flagged session, and last week's session: none of them adds a clue.
        val a = athlete.copy(workouts = listOf(workout(monday), workout(monday + 2, suspicious = true), workout(monday - 1)))
        assertEquals(1, CaseFiles.cluesFound(a, g, week))
        assertEquals(2, CaseFiles.cluesFound(a.copy(workouts = a.workouts + workout(monday + 1)), g, week))
    }

    @Test fun accusing_needs_two_clues_and_wrong_guesses_cost_xp() {
        val case = CaseFiles.forWeek(week)
        val wrong = case.suspects.first { it.id != case.culprit }.id
        val one = clear(GrowthState(), monday)
        assertSame(one, CaseFiles.accuse(athlete, one, week, case.culprit))
        val two = clear(one, monday + 1)
        val missed = CaseFiles.accuse(athlete, two, week, wrong)
        assertFalse(CaseFiles.progress(missed, week).solved)
        assertSame(missed, CaseFiles.accuse(athlete, missed, week, wrong))
        val solved = CaseFiles.accuse(athlete, missed, week, case.culprit)
        assertEquals(CaseFiles.xpFor(2, 1), CaseFiles.progress(solved, week).xp)
        assertTrue(CaseFiles.xpFor(2, 0) > CaseFiles.xpFor(4, 0))
        assertEquals(two.gems + CaseFiles.GEMS, solved.gems)
        assertSame(solved, CaseFiles.accuse(athlete, solved, week, case.culprit))
    }

    @Test fun use_case_pays_xp_once_and_leaves_elo_alone() = runTest {
        val athletes = object : AthleteRepository {
            override val athlete = MutableStateFlow<Athlete?>(this@V10StoryTest.athlete)
            override suspend fun current() = athlete.value
            override suspend fun save(athlete: Athlete) { this.athlete.value = athlete }
        }
        val growth = object : GrowthRepository {
            override val growth = MutableStateFlow(GrowthState())
            override suspend fun current() = growth.value
            override suspend fun update(transform: (GrowthState) -> GrowthState) = transform(growth.value).also { growth.value = it }
            override suspend fun clear() { growth.value = GrowthState() }
        }
        var day = monday
        val story = StoryUseCases(athletes, growth) { day * DAY_MS }
        repeat(2) { QuestMove.entries.forEach { story.logQuest(it, 1000) } }
        assertEquals(DailyQuest.XP.toLong(), athletes.current()!!.totalXp)
        day++
        QuestMove.entries.forEach { story.logQuest(it, 1000) }
        repeat(2) { story.accuse(CaseFiles.forWeek(week).culprit) }
        assertEquals(2L * DailyQuest.XP + CaseFiles.xpFor(2, 0), athletes.current()!!.totalXp)
        assertEquals(1000, athletes.current()!!.rating)
    }

    @Test fun old_saves_load_and_new_ones_round_trip() {
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(StoryState(), json.decodeFromString(GrowthState.serializer(), """{"gems":7}""").story)
        val g = clear(GrowthState(), monday).let { it.copy(story = it.story.copy(cases = mapOf(week to com.esf.calisthenics.core.model.CaseProgress(listOf("x"), true, 60)))) }
        assertEquals(g, json.decodeFromString(GrowthState.serializer(), json.encodeToString(GrowthState.serializer(), g)))
    }

    @Test fun status_window_only_moves_with_real_work() {
        val raws = com.esf.calisthenics.core.model.AssessmentTest.entries.associateWith { it.anchors[2] }
        val a = athlete.copy(assessment = AssessmentEngine.evaluate(raws, 0))
        val before = PowerStats.of(a, GrowthState(), monday).associate { it.name to it.value }
        assertEquals(50, before["Strength"])
        assertEquals(0, before["Will"])
        val after = PowerStats.of(a, clear(GrowthState(), monday), monday).associate { it.name to it.value }
        assertEquals(5, after["Will"])
        assertEquals(before - "Will", after - "Will")
    }
}
