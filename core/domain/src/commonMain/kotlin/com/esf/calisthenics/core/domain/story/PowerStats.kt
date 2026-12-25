package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.GrowthState
import kotlin.math.roundToInt

/** One line of the status window: 0..100, with the reason for the number. */
data class PowerStat(val name: String, val value: Int, val why: String)

/**
 * The athlete's status window. There are no points to hand out: every number is measured from tests or
 * habits, so the only way to raise one is to train it.
 */
object PowerStats {
    fun of(a: Athlete, g: GrowthState, today: Long): List<PowerStat> {
        val r = a.verification ?: a.assessment
        val from = if (r?.estimated == true) "A guess from three answers, until your" else "Your"
        fun score(v: Double?) = (v ?: 0.0).roundToInt().coerceIn(0, 100)
        val streak = DailyQuest.liveStreak(a, g, today)
        val solved = g.story.casesSolved
        return listOf(
            PowerStat("Strength", score(r?.strengthScore), "$from strength tests: pull-ups, dips, pistol squats, L-sit"),
            PowerStat("Stamina", score(r?.enduranceScore), "$from endurance tests: push-ups, hollow hold, burpees"),
            PowerStat("Control", score(r?.domainScores?.get(Domain.CORE)), "$from core tests: L-sit and hollow hold"),
            PowerStat("Will", (streak * 5).coerceAtMost(100), "$streak-day quest streak, 5 points a day"),
            PowerStat("Insight", (solved * 10).coerceAtMost(100), "$solved case${if (solved == 1) "" else "s"} solved, 10 points each"),
        )
    }
}
