package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Tier
import kotlin.math.floor

/** Why a result needs a second look. Stored on the athlete as the enum name. */
enum class ReviewFlag(val message: String, val blocksRanking: Boolean = false) {
    SPIKE("More than 150% of your recent best: redo it in a sensor or camera mode to count it.", true),
    TIER_JUMP("More than one tier up in a day: redo the circuit in a sensor or camera mode to count it.", true),
    REST_SKIPPED("Rest skipped before this test: it doesn't count for verification.", true),
    FORM_NOT_CONFIRMED("Form checklist answered \"No\": logged at the easier progression."),
    STOPPED_PAIN("Stopped for pain: logged as done so far. Test the easier variation next time."),
    SIMULATED("Debug simulator input, not a real set: never counts as verified.", true),
}

/**
 * Local anti-cheat. Nothing here accuses anyone: flagged results are kept, but stay off the
 * leaderboard and events until they are redone in a phone-measured mode (sensor or camera).
 */
object AntiCheat {
    const val SPIKE_RATIO = 1.5
    /** Below this, a jump (e.g. 2 → 4 reps) is normal progress, not a spike. */
    const val SPIKE_MIN_BEST = 3.0
    const val DAY_MS = 86_400_000L

    fun isSpike(value: Double, recentBest: Double?): Boolean =
        recentBest != null && recentBest >= SPIKE_MIN_BEST && value > recentBest * SPIKE_RATIO

    fun isTierJump(previous: Tier, next: Tier, previousAtMillis: Long?, nowMillis: Long): Boolean =
        previousAtMillis != null && nowMillis - previousAtMillis < DAY_MS && next.ordinal - previous.ordinal > 1

    /** Recent best for a test: the best live verification result, else the self-report. */
    fun recentBest(athlete: Athlete, test: AssessmentTest): Double? =
        athlete.verifications.flatMap { r -> r.scores.filter { it.test == test } }.maxOfOrNull { it.raw }
            ?: athlete.assessment?.scores?.firstOrNull { it.test == test }?.raw?.takeIf { athlete.verified }

    /**
     * Flags for one test result. A spike measured by the phone itself ([mode].trusted) is believed:
     * that is exactly how a flag is cleared.
     */
    fun flagsFor(athlete: Athlete, test: AssessmentTest, value: Double, mode: SensorMode): List<ReviewFlag> =
        if (!mode.trusted && isSpike(value, recentBest(athlete, test))) listOf(ReviewFlag.SPIKE) else emptyList()
}

/** The post-set form checklist. */
object FormChecklist {
    /**
     * Any "No" logs the attempt at the lower progression: through the tree when the test has one,
     * otherwise each "No" keeps 70% of the result (rounded down).
     */
    fun apply(raw: Double, noAnswers: Int, run: TreeRun?): Double = when {
        noAnswers <= 0 -> raw
        run != null -> run.downgraded(raw)
        else -> floor(raw * kotlin.math.exp(kotlin.math.ln(0.7) * noAnswers.coerceAtMost(2)))
    }
}

/**
 * Conservative start: an unverified athlete's first workouts use 65% of what their self-report implies,
 * then ramp up quickly when the sessions feel easy.
 *
 * After each session, from its effective completion and the athlete's RPE (1–10):
 *  - completed (≥ 100%) and RPE ≤ 6 → +15 points;
 *  - completed and RPE 7–8 → +7;
 *  - RPE ≥ 9 or not completed → unchanged.
 * Capped at 100%. Verified athletes always train at 100% (their numbers were measured).
 */
object ConservativeStart {
    const val START = 0.65
    const val EASY_STEP = 0.15
    const val OK_STEP = 0.07

    fun next(current: Double, effectiveCompletion: Double, rpe: Int?): Double {
        if (current >= 1.0) return 1.0
        val step = when {
            effectiveCompletion < 1.0 || rpe == null -> 0.0
            rpe <= 6 -> EASY_STEP
            rpe <= 8 -> OK_STEP
            else -> 0.0
        }
        return (current + step).coerceAtMost(1.0)
    }

    fun factor(athlete: Athlete): Double = if (athlete.verified) 1.0 else athlete.startFactor.coerceIn(START, 1.0)
}
