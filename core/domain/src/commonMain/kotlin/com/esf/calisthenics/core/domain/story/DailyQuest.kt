package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.challenge.ConservativeStart
import com.esf.calisthenics.core.domain.growth.LevelRoad
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.QuestDay
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/** The four Daily Quest moves. None needs equipment, so the quest can be done anywhere. */
enum class QuestMove(val displayName: String, val unit: String, val step: Int, val min: Int, val max: Int, val domain: Domain) {
    PUSH_UPS("Push-ups", "reps", 5, 10, 100, Domain.PUSH),
    SQUATS("Squats", "reps", 5, 15, 100, Domain.LEGS),
    PLANK("Plank", "s", 10, 30, 180, Domain.CORE),
    BURPEES("Burpees", "reps", 5, 5, 30, Domain.ENDURANCE),
}

enum class QuestKind(val title: String) {
    NORMAL("Daily quest"),
    /** Every Sunday, or on the rest days the athlete chose: half the volume, so the quest never asks for seven hard days in a row. */
    RECOVERY("Recovery quest"),
    /** Exactly one day was missed: a half-size quest that saves the quest streak. */
    COMEBACK("Comeback quest"),
    /** During a pause for an injury or an illness, and once after it: half size. */
    EASY("Easy quest"),
}

/**
 * A short quest that is the same four moves every day, sized from the athlete's own tests.
 *
 *  - Target = a share of the tested maximum, meant to be split into sets across the day, plus 2% per
 *    streak day (max +20%) and 5% per level stage (see LevelRoad). Unverified athletes start lower (ConservativeStart).
 *  - Missing a day is never punished with extra exercise: one missed day gives a half-size Comeback quest
 *    that keeps the streak, a longer break restarts it at zero. Days paused for an injury or an
 *    illness (see Pauses) and the rest days the athlete chose (see TrainingDays) are not missed.
 *  - Sets are self-reported, so a clear gives a small fixed XP and gem reward once a day and never Elo.
 */
object DailyQuest {
    const val XP = 50
    fun gems(a: Athlete): Int = LevelRoad.stage(a).questGems
    const val MAX_STREAK_BONUS_DAYS = 10
    private const val HISTORY = 60

    /** Streak that still counts today: 0 once two or more days in a row were missed. */
    fun liveStreak(a: Athlete, g: GrowthState, today: Long): Int {
        val last = g.story.clearedDays.lastOrNull() ?: return 0
        return if (TrainingDays.missedDays(a, last, today).size <= 1) g.story.questStreak else 0
    }

    fun kind(a: Athlete, g: GrowthState, today: Long): QuestKind {
        val last = g.story.clearedDays.lastOrNull { it < today }
        return when {
            Pauses.easyReturn(a, last, today) -> QuestKind.EASY
            last != null && TrainingDays.missedDays(a, last, today).size == 1 -> QuestKind.COMEBACK
            TrainingDays.lightDay(a, today) -> QuestKind.RECOVERY
            else -> QuestKind.NORMAL
        }
    }

    fun targets(a: Athlete, g: GrowthState, today: Long): Map<String, Int> {
        val streak = liveStreak(a, g, today).coerceAtMost(MAX_STREAK_BONUS_DAYS)
        val size = if (kind(a, g, today) == QuestKind.NORMAL) (1.0 + 0.02 * streak) * (1.0 + LevelRoad.stage(a).questLoadPercent / 100.0) else 0.5
        val fit = BodyFit.of(a)
        return QuestMove.entries.associate { m ->
            val raw = base(a, m) * fit.load(m.domain) * ConservativeStart.factor(a) * size
            m.name to ((raw / m.step).roundToInt() * m.step).coerceIn(m.min, m.max)
        }
    }

    /** What the athlete sees: a move that would load a sore joint becomes another one, and burpees lose their jump for those who train without impact. */
    fun title(a: Athlete, m: QuestMove): String {
        val sore = a.sore.keys
        return when {
            m == QuestMove.PUSH_UPS && sore.isNotEmpty() ->
                (if (sore == setOf(SoreArea.WRIST)) "Push-ups" else "Incline push-ups") + if (SoreArea.WRIST in sore) ", straight wrists" else ""
            m == QuestMove.PLANK && SoreArea.ELBOW in sore -> "Wall sit"
            m == QuestMove.BURPEES && sore.isNotEmpty() -> "Reverse lunges"
            m == QuestMove.BURPEES && BodyFit.lowImpact(a) -> "Step-back burpees"
            else -> m.displayName
        }
    }

    private fun base(a: Athlete, m: QuestMove): Double {
        fun tested(t: AssessmentTest): Double =
            (a.verification ?: a.assessment)?.scores?.firstOrNull { it.test == t }?.raw ?: 0.0
        return when (m) {
            QuestMove.PUSH_UPS -> tested(AssessmentTest.PUSH_UPS) * 1.5
            // Nobody is tested on plain squats, so the tier decides.
            QuestMove.SQUATS -> when (a.tier) { Tier.BEGINNER -> 25.0; Tier.INTERMEDIATE -> 45.0; Tier.ADVANCED -> 70.0; Tier.LEGEND -> 90.0 }
            QuestMove.PLANK -> tested(AssessmentTest.HOLLOW_HOLD) * 2.0
            QuestMove.BURPEES -> tested(AssessmentTest.BURPEES_3MIN) * 0.3
        }
    }

    /** Today's quest: the saved one, or a fresh one that is not stored until the first set is logged. */
    fun today(a: Athlete, g: GrowthState, today: Long): QuestDay =
        g.story.quest?.takeIf { it.day == today } ?: QuestDay(today, targets(a, g, today))

    fun fraction(q: QuestDay): Float =
        q.targets.map { (k, t) -> (q.done[k] ?: 0).toFloat() / t }.average().toFloat()

    /** Adds one set (negative to correct a mistake). The set that completes everything clears the quest and pays the gems. */
    fun log(a: Athlete, g: GrowthState, move: QuestMove, amount: Int, today: Long): GrowthState {
        val q = today(a, g, today)
        val last = g.story.clearedDays.lastOrNull()
        // A phone clock moved backwards must not reopen a day that was already paid.
        if (q.cleared || (last != null && today <= last)) return g
        val target = q.targets.getValue(move.name)
        val done = q.done + (move.name to ((q.done[move.name] ?: 0) + amount).coerceIn(0, target))
        val cleared = q.targets.all { (k, t) -> (done[k] ?: 0) >= t }
        val next = q.copy(done = done, cleared = cleared)
        if (!cleared) return g.copy(story = g.story.copy(quest = next))
        return g.copy(
            gems = g.gems + gems(a),
            story = g.story.copy(
                quest = next,
                questStreak = liveStreak(a, g, today) + 1,
                questsCleared = g.story.questsCleared + 1,
                clearedDays = (g.story.clearedDays + today).takeLast(HISTORY),
            ),
        )
    }

    fun clearedThisWeek(g: GrowthState, week: Long): Set<Long> =
        g.story.clearedDays.filter { Weekly.weekIndex(it) == week }.toSet()
}
