package com.esf.calisthenics.core.domain.assessment

import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.QuickAnswers
import com.esf.calisthenics.core.model.QuickAnswers.Plank
import com.esf.calisthenics.core.model.QuickAnswers.PushUps
import com.esf.calisthenics.core.model.Tier

/**
 * The short way in: three questions and a two-minute workout, with the seven tests left for later.
 *
 *  - The answers give a careful guess of the seven results: always the low end of the answer, and nothing for what was
 *    not asked. The guess is marked ([AssessmentResult.estimated]), never counts as a tested result, and never gives
 *    more than Intermediate.
 *  - Workouts then start at 65% of it, as for every athlete who is not verified (see ConservativeStart).
 *  - The first workout needs no equipment, has no jumps, and gives XP but no Elo, like a circuit of one's own.
 */
object QuickStart {
    const val MINUTES = 2
    const val ID = "first-workout"

    /** What was not answered counts as nothing. */
    fun results(a: QuickAnswers): Map<AssessmentTest, Double> {
        val push = a.pushUps?.low ?: 0
        val pull = a.pullUps?.low ?: 0
        return AssessmentTest.entries.associateWith { t ->
            when (t) {
                AssessmentTest.PULL_UPS -> pull
                AssessmentTest.PUSH_UPS -> push
                AssessmentTest.DIPS -> minOf(push / 4, pull * 2)
                AssessmentTest.HOLLOW_HOLD -> (a.plank?.low ?: 0) / 3
                AssessmentTest.BURPEES_3MIN -> push / 2
                AssessmentTest.PISTOL_SQUATS, AssessmentTest.L_SIT -> 0
            }.toDouble()
        }
    }

    /** No weak points in a guess: they would only be the tests that were not asked about. */
    fun estimate(a: QuickAnswers, nowMillis: Long): AssessmentResult {
        val r = AssessmentEngine.evaluate(results(a), nowMillis)
        return r.copy(tier = minOf(r.tier, Tier.INTERMEDIATE), compositeTier = minOf(r.compositeTier, Tier.INTERMEDIATE), weakDomains = emptyList(), estimated = true)
    }

    fun firstWorkout(a: QuickAnswers): Circuit {
        fun item(id: String, target: Int) = CircuitItem(requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }, target)
        val push = when (a.pushUps) {
            PushUps.NONE, null -> item("knee_pushup", 3)
            PushUps.FEW -> item("knee_pushup", 5)
            PushUps.SOME -> item("pushup", 5)
            PushUps.MANY -> item("pushup", 8)
            PushUps.LOTS -> item("pushup", 10)
        }
        val plank = when (a.plank) { Plank.SHORT, null -> 10; Plank.MEDIUM -> 15; Plank.LONG -> 20 }
        return Circuit(
            id = ID, name = "Your first workout", tier = Tier.BEGINNER, mode = CircuitMode.HYBRID,
            blocks = listOf(
                CircuitBlock(
                    "First workout", BlockFormat.CIRCUIT, rounds = 2, restSeconds = 10,
                    items = listOf(push, item("air_squat", 8), item("plank", plank)), plannedSeconds = MINUTES * 60,
                ),
            ),
            baseXp = 50, rating = Tier.BEGINNER.circuitRating, estimatedMinutes = MINUTES, custom = true,
        )
    }
}
