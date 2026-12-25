package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.StreakGuard
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.Personalities
import com.esf.calisthenics.core.domain.story.QuestKind
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase.Companion.nextStreak
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V26PauseTest {
    private val day = 20_000L

    private fun workout(d: Long) = WorkoutRecord("w$d", "c", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 100, 1000, 1000, d * DAY_MS + 1)

    /** Trained and cleared the quest up to and including [last], [n] days in a row. */
    private fun athlete(last: Long, n: Int = 6) =
        Athlete("a", "Test", streakDays = n, lastWorkoutEpochDay = last, workouts = (0 until n).map { workout(last - it) })

    private fun growth(last: Long, n: Int = 6, freezes: Int = 1) =
        GrowthState(streakFreezes = freezes, story = StoryState(questStreak = n, clearedDays = (n - 1 downTo 0).map { last - it }))

    private fun paused(a: Athlete, g: GrowthState, daysAgo: Int = 0, today: Long = day) = Pauses.start(a, g, PauseReason.INJURY, daysAgo, today)

    @Test fun both_streaks_go_on_after_a_long_pause_and_no_freeze_is_used() {
        val s = paused(athlete(day - 1), growth(day - 1))
        val back = day + 45
        assertEquals(0, StreakGuard.protect(s.athlete, s.growth, day + 20).savedDays)
        assertEquals(6, DailyQuest.liveStreak(s.athlete, s.growth, day + 20))
        val a = Pauses.end(s.athlete, back)
        assertEquals(0, StreakGuard.protect(a, s.growth, back).savedDays)
        assertEquals(7, nextStreak(a, back))
        assertEquals(6, DailyQuest.liveStreak(a, s.growth, back))
    }

    @Test fun a_day_missed_after_the_pause_is_a_missed_day() {
        val s = paused(athlete(day - 1), growth(day - 1))
        val a = Pauses.end(s.athlete, day + 10)
        assertEquals(1, nextStreak(a, day + 11))
        val r = StreakGuard.protect(a, s.growth, day + 11)
        assertEquals(1, r.savedDays)
        assertEquals(listOf(day + 10), r.growth.frozenDays)
        assertEquals(0, DailyQuest.liveStreak(a, s.growth, day + 12))
    }

    @Test fun without_a_pause_nothing_changes() {
        assertEquals(7, nextStreak(athlete(day - 1), day))
        assertEquals(6, nextStreak(athlete(day), day))
        assertEquals(1, nextStreak(athlete(day - 2), day))
        assertEquals(1, nextStreak(Athlete("a", "Test"), day))
    }

    @Test fun someone_ill_for_days_can_say_so_afterwards() {
        val s = paused(athlete(day - 5), growth(day - 5), daysAgo = 4)
        assertEquals(7, nextStreak(Pauses.end(s.athlete, day + 1), day + 1))
        assertEquals(6, DailyQuest.liveStreak(s.athlete, s.growth, day))
        // Starting it only today does not repair the days before.
        assertEquals(1, nextStreak(Pauses.end(paused(athlete(day - 5), growth(day - 5)).athlete, day + 1), day + 1))
        // At most a week back.
        assertEquals(day - Pauses.MAX_BACK, paused(athlete(day - 30), growth(day - 30), daysAgo = 25).athlete.pauses.single().fromDay)
    }

    @Test fun a_freeze_spent_on_an_ill_day_comes_back() {
        val g = growth(day - 2)
        val opened = StreakGuard.protect(athlete(day - 2), g, day)
        assertEquals(0, opened.growth.streakFreezes)
        val s = paused(opened.athlete, opened.growth, daysAgo = 1)
        assertEquals(1, s.growth.streakFreezes)
        assertTrue(s.growth.frozenDays.isEmpty())
        assertEquals(7, nextStreak(Pauses.end(s.athlete, day + 3), day + 3))
    }

    @Test fun a_pause_never_covers_days_with_training() {
        assertEquals(day - 1, paused(athlete(day - 1), GrowthState(), daysAgo = 7).athlete.pauses.single().fromDay)
        assertEquals(day - 2, paused(Athlete("a", "Test"), growth(day - 2), daysAgo = 7).athlete.pauses.single().fromDay)
    }

    @Test fun starting_twice_or_ending_the_same_day_is_harmless() {
        val s = paused(athlete(day), growth(day))
        assertEquals(s.athlete, paused(s.athlete, s.growth, daysAgo = 3).athlete)
        assertTrue(Pauses.end(s.athlete, day).pauses.isEmpty())
        val a = Pauses.end(s.athlete, day + 2)
        assertEquals(a, Pauses.end(a, day + 9))
        assertNull(Pauses.current(a))
    }

    @Test fun the_first_quest_after_a_pause_is_easy_and_keeps_the_streak() {
        val s = paused(athlete(day - 1), growth(day - 1))
        assertEquals(QuestKind.EASY, DailyQuest.kind(s.athlete, s.growth, day + 3))
        val a = Pauses.end(s.athlete, day + 9)
        assertEquals(QuestKind.EASY, DailyQuest.kind(a, s.growth, day + 9))
        val done = QuestMove.entries.fold(s.growth) { g, m -> DailyQuest.log(a, g, m, 1000, day + 9) }
        assertEquals(7, done.story.questStreak)
        assertTrue(DailyQuest.kind(a, done, day + 10) != QuestKind.EASY)
        assertTrue(DailyQuest.kind(a, s.growth, day + 9 + Pauses.EASY_DAYS) != QuestKind.EASY)
    }

    @Test fun a_workout_ends_the_pause() = runTest {
        val athletes = FakeAthletes()
        athletes.save(paused(athlete(day - 1), growth(day - 1)).athlete)
        assertNotNull(Pauses.current(athletes.current()!!))
        val circuit = GenerateCircuitUseCase()(athletes.current()!!, Tier.BEGINNER, CircuitMode.STRENGTH)
        val blocks = circuit.blocks.mapIndexed { i, b ->
            val t = b.items.map { it.target * b.rounds }
            BlockResult(i, t, t, SessionScoring.estimatedSeconds(b))
        }
        val o = CompleteWorkoutUseCase(athletes, Clock { (day + 12) * DAY_MS })(circuit, blocks, SessionScoring.estimatedSeconds(circuit))
        assertEquals(7, o.streakDays)
        assertNull(Pauses.current(athletes.current()!!))
        assertEquals(day + 12, athletes.current()!!.pauses.single().untilDay)
    }

    @Test fun the_training_personality_does_not_drop() {
        val a = Athlete("a", "Test", workouts = (1L..28L).filter { it % 7 < 3 }.map { workout(day - it) })
        val before = Personalities.of(a, GrowthState(), day - 1).drive
        val later = day + 40
        assertTrue(Personalities.of(a, GrowthState(), later).drive != before)
        assertEquals(before, Personalities.of(paused(a, GrowthState()).athlete, GrowthState(), later).drive)
    }

    @Test fun profiles_saved_before_pauses_still_open() {
        assertTrue(Json.decodeFromString<Athlete>("""{"id":"a","name":"Test"}""").pauses.isEmpty())
        val a = paused(athlete(day), growth(day)).athlete
        assertEquals(a, Json.decodeFromString<Athlete>(Json.encodeToString(a)))
    }
}
