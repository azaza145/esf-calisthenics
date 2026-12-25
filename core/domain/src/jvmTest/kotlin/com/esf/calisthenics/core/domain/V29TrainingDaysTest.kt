package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.StreakGuard
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.QuestKind
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase.Companion.nextStreak
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Training days chosen by the athlete: rest days are no misses, and a missed day can be done later. */
class V29TrainingDaysTest {
    /** A Monday. */
    private val mon = 20_600L.let { it - TrainingWeek.dayOfWeek(it) }
    private val tue = mon + 1
    private val wed = mon + 2
    private val thu = mon + 3
    private val fri = mon + 4
    private val sat = mon + 5
    private val sun = mon + 6
    private val monWedFri = setOf(0, 2, 4)

    private fun workout(day: Long) = WorkoutRecord("w$day", "C", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 100, 1000, 1010, day * DAY_MS)

    /** Trained on [last] with a streak of 5, after choosing Monday, Wednesday and Friday two weeks ago. */
    private fun athlete(last: Long, days: Set<Int> = monWedFri, since: Long = mon - 14) =
        TrainingDays.choose(Athlete("a", "Test", streakDays = 5, lastWorkoutEpochDay = last, workouts = listOf(workout(last))), days, since)

    @Test fun rest_days_do_not_break_the_streak_and_use_no_freeze() {
        val a = athlete(fri)
        val back = mon + 7
        assertEquals(6, nextStreak(a, back))
        val r = StreakGuard.protect(a, GrowthState(streakFreezes = 2), back)
        assertEquals(0, r.savedDays)
        assertEquals(2, r.growth.streakFreezes)
    }

    @Test fun a_missed_training_day_still_counts_as_missed() {
        val a = athlete(mon)
        assertEquals(1, nextStreak(a, fri)) // Wednesday was missed
        val r = StreakGuard.protect(a, GrowthState(streakFreezes = 1), thu)
        assertEquals(1, r.savedDays)
        assertEquals(listOf(wed), r.growth.frozenDays)
    }

    @Test fun without_a_choice_nothing_changes() {
        val a = Athlete("a", "Test", streakDays = 5, lastWorkoutEpochDay = mon, workouts = listOf(workout(mon)))
        assertEquals(6, nextStreak(a, tue))
        assertEquals(1, nextStreak(a, wed))
        assertNull(TrainingDays.missed(a, thu))
        assertNull(TrainingDays.next(a, thu))
        assertEquals(TrainingWeek.FULL_DAYS, TrainingDays.perWeek(a))
        assertEquals(a, TrainingDays.settle(a, thu))
        assertTrue(TrainingDays.lightDay(a, sun))
        assertFalse(TrainingDays.lightDay(a, sat))
    }

    @Test fun a_choice_does_not_repair_a_streak_that_is_already_lost() {
        val a = TrainingDays.choose(Athlete("a", "Test", streakDays = 5, lastWorkoutEpochDay = mon, workouts = listOf(workout(mon))), setOf(0, 4), fri)
        assertEquals(listOf(tue, wed, thu), TrainingDays.missedDays(a, mon, fri))
        assertEquals(1, nextStreak(a, fri))
        assertNull("nothing was missed since they chose", TrainingDays.missed(a, fri))
    }

    @Test fun a_missed_day_moves_to_today_and_gives_the_freeze_back() {
        val opened = StreakGuard.protect(athlete(mon), GrowthState(streakFreezes = 1), thu)
        assertEquals(0, opened.growth.streakFreezes)
        assertEquals(wed, TrainingDays.missed(opened.athlete, thu))
        val m = TrainingDays.move(opened.athlete, opened.growth, wed, thu)
        assertTrue(TrainingDays.planned(m.athlete, thu))
        assertFalse(TrainingDays.planned(m.athlete, wed))
        assertEquals(1, m.growth.streakFreezes)
        assertEquals(emptyList<Long>(), m.growth.frozenDays)
        assertNull(TrainingDays.missed(m.athlete, thu))
        assertEquals(6, nextStreak(m.athlete, thu))
    }

    @Test fun a_day_can_be_put_off_but_not_for_ever() {
        var a = athlete(fri - 7)
        assertEquals(tue, TrainingDays.freeDay(a, mon, mon))
        a = TrainingDays.move(a, GrowthState(), mon, mon).athlete
        assertEquals(tue, TrainingDays.next(a, mon))
        // Put off again and again: Thursday, Saturday, Sunday, and that is as late as it gets.
        listOf(tue to thu, thu to sat, sat to sun).forEach { (from, to) ->
            a = TrainingDays.move(a, GrowthState(), from, from).athlete
            assertTrue(TrainingDays.planned(a, to))
            assertFalse(TrainingDays.planned(a, from))
        }
        assertNull(TrainingDays.freeDay(a, sun, sun))
        assertEquals("one session, moved, not four", 1, a.movedDays.size)
        assertEquals(sun, TrainingDays.missed(a.copy(workouts = listOf(workout(sat))), mon + 7))
        assertEquals(5, (mon..sun).count { TrainingDays.planned(a, it) } + 2)
    }

    @Test fun training_on_a_rest_day_makes_up_for_the_missed_one() {
        val a = TrainingDays.settle(athlete(mon), thu)
        assertEquals(6, nextStreak(a, thu))
        // Two missed days are more than one workout can make up for.
        val late = athlete(mon, days = setOf(0, 1, 2))
        assertEquals(1, nextStreak(TrainingDays.settle(late, thu), thu))
    }

    @Test fun training_after_all_takes_the_putting_off_back() {
        val put = TrainingDays.move(athlete(fri - 7), GrowthState(), mon, mon).athlete
        val a = TrainingDays.settle(put, mon)
        assertEquals(emptyList<Any>(), a.movedDays)
        assertTrue(TrainingDays.planned(a, mon))
        assertFalse(TrainingDays.planned(a, tue))
    }

    @Test fun every_day_chosen_leaves_nowhere_to_move() {
        val a = athlete(mon, days = (0..6).toSet())
        assertNull(TrainingDays.freeDay(a, wed, wed))
        assertEquals(a, TrainingDays.move(a, GrowthState(), wed, wed).athlete)
        assertTrue("Sunday stays the light day", TrainingDays.lightDay(a, sun))
    }

    @Test fun choosing_twice_on_a_day_keeps_only_the_last_choice() {
        var a = athlete(mon)
        a = TrainingDays.choose(a, setOf(1), thu)
        a = TrainingDays.choose(a, setOf(1, 3), thu)
        assertEquals(2, a.plans.size)
        assertEquals(setOf(1, 3), TrainingDays.days(a))
        assertTrue("Wednesday was still a training day", TrainingDays.planned(a, wed))
        assertEquals(1, TrainingDays.choose(a, monWedFri, thu).plans.size)
        val any = TrainingDays.choose(a, emptySet(), thu)
        assertTrue((thu..thu + 6).all { TrainingDays.planned(any, it) })
        assertTrue("never chosen, nothing to keep", TrainingDays.choose(Athlete("b", "B"), emptySet(), thu).plans.isEmpty())
    }

    @Test fun nothing_is_missed_during_a_pause() {
        val a = athlete(mon)
        val s = Pauses.start(a, GrowthState(), PauseReason.ILLNESS, 0, tue)
        assertNull(TrainingDays.missed(s.athlete, fri))
        assertNull("the paused Wednesday is not missed", TrainingDays.missed(Pauses.end(s.athlete, thu), thu))
    }

    @Test fun the_daily_quest_is_light_on_rest_days_and_they_do_not_break_it() {
        val a = athlete(mon)
        val g = GrowthState(story = StoryState(questStreak = 4, clearedDays = listOf(mon)))
        assertEquals(QuestKind.RECOVERY, DailyQuest.kind(a, g, tue))
        assertEquals(QuestKind.NORMAL, DailyQuest.kind(a, g, wed))
        assertEquals(4, DailyQuest.liveStreak(a, g, fri)) // only Wednesday was missed
        assertEquals(QuestKind.COMEBACK, DailyQuest.kind(a, g, fri))
        assertEquals("Sunday is a training day like another when they chose it", QuestKind.NORMAL,
            DailyQuest.kind(athlete(mon, days = setOf(0, 6)), GrowthState(story = StoryState(questStreak = 1, clearedDays = listOf(mon))), sun))
    }

    @Test fun a_workout_on_a_rest_day_goes_through_the_whole_app() = runBlocking {
        val repo = FakeAthletes()
        repo.save(athlete(mon))
        val c = GenerateCircuitUseCase()(repo.athlete.value!!, Tier.BEGINNER, CircuitMode.STRENGTH)
        val done = c.blocks.mapIndexed { i, b -> val t = b.items.map { it.target * b.rounds }; BlockResult(i, t, t, null) }
        val o = CompleteWorkoutUseCase(repo, Clock { thu * DAY_MS + 5 })(c, done, c.estimatedMinutes * 60)
        assertEquals(6, o.streakDays)
        assertEquals(wed, repo.athlete.value!!.movedDays.single().from)
        assertEquals(1, nextStreak(repo.athlete.value!!, mon + 7)) // Friday was missed after it
        assertEquals(7, nextStreak(repo.athlete.value!!, fri))
    }

    @Test fun a_day_covered_by_a_freeze_is_not_shown_as_trained() {
        val r = StreakGuard.protect(athlete(mon), GrowthState(streakFreezes = 1), thu) // Wednesday was missed
        assertEquals(1, r.savedDays)
        assertEquals(listOf(true, false, false, false, false, false, false), TrainingWeek.trained(r.athlete, thu))
        assertEquals(wed, TrainingDays.missed(r.athlete, thu))
    }

    @Test fun the_week_is_full_after_the_chosen_number_of_days() {
        fun week(n: Int) = List(7) { it < n }
        assertEquals(1f, TrainingWeek.fullness(week(2), 2))
        assertEquals("Train once more and your athlete is full.", TrainingWeek.fullnessWords(week(1), 2))
        assertEquals("One training day fills your athlete.", TrainingWeek.fullnessWords(week(0), 1))
        assertEquals("6 more training days and your athlete is full.", TrainingWeek.fullnessWords(week(1), 7))
        assertEquals(3, TrainingDays.perWeek(athlete(mon)))
    }

    @Test fun an_older_profile_still_opens() {
        val old = Json.decodeFromString<Athlete>("""{"id":"a","name":"Old"}""")
        assertTrue(old.plans.isEmpty() && old.movedDays.isEmpty())
        val a = TrainingDays.move(athlete(mon), GrowthState(), wed, thu).athlete
        assertEquals(a, Json.decodeFromString<Athlete>(Json.encodeToString(Athlete.serializer(), a)))
    }
}
