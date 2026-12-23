package com.esf.calisthenics.core.domain.assessment

import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Quality
import com.esf.calisthenics.core.model.TestScore
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/**
 * Turns raw test results into a tier.
 *
 * 1. Each test is scored 0..100 by linear interpolation between its five anchors.
 * 2. Composite = weighted mean of the test scores (pull-ups weigh most, hollow hold least).
 * 3. The composite picks the highest tier whose threshold it reaches (35 / 60 / 85).
 * 4. Balance floor: Advanced needs every test ≥ 25, Legend every test ≥ 50. If not, step down.
 * 5. Starting Elo = 600 + 12 × composite (0 → 600, 50 → 1200, 100 → 1800).
 */
object AssessmentEngine {

    fun scoreTest(test: AssessmentTest, raw: Double): Double {
        val a = test.anchors
        if (raw <= a.first()) return 0.0
        if (raw >= a.last()) return 100.0
        val step = 100.0 / (a.size - 1)
        for (i in 0 until a.lastIndex) {
            if (raw <= a[i + 1]) {
                val t = (raw - a[i]) / (a[i + 1] - a[i])
                return (i + t) * step
            }
        }
        return 100.0
    }

    /** Inverse of [scoreTest]: the raw result that would earn [score]. Used to simulate rivals. */
    fun rawForScore(test: AssessmentTest, score: Double): Double {
        val a = test.anchors
        val s = score.coerceIn(0.0, 100.0)
        val step = 100.0 / (a.size - 1)
        val i = (s / step).toInt().coerceAtMost(a.lastIndex - 1)
        val t = (s - i * step) / step
        return a[i] + t * (a[i + 1] - a[i])
    }

    fun tierFor(composite: Double, lowestScore: Double): Tier {
        var tier = Tier.entries.last { composite >= it.minComposite }
        while (lowestScore < tier.floor) tier = tier.previous() ?: break
        return tier
    }

    fun initialRating(composite: Double): Int = (600 + 12 * composite).roundToInt()

    fun evaluate(results: Map<AssessmentTest, Double>, nowMillis: Long): AssessmentResult {
        require(results.keys.containsAll(AssessmentTest.entries)) { "Every assessment test needs a result" }
        val scores = AssessmentTest.entries.map { TestScore(it, results.getValue(it), scoreTest(it, results.getValue(it))) }

        fun weighted(list: List<TestScore>): Double =
            list.sumOf { it.score * it.test.weight } / list.sumOf { it.test.weight }

        val composite = weighted(scores)
        val strength = weighted(scores.filter { it.test.quality == Quality.STRENGTH })
        val endurance = weighted(scores.filter { it.test.quality == Quality.ENDURANCE })
        val domainScores = Domain.entries.associateWith { d -> weighted(scores.filter { it.test.domain == d }) }
        val weak = domainScores.entries.sortedBy { it.value }.take(2).map { it.key }
        val compositeTier = Tier.entries.last { composite >= it.minComposite }

        return AssessmentResult(
            scores = scores,
            composite = composite,
            strengthScore = strength,
            enduranceScore = endurance,
            tier = tierFor(composite, scores.minOf { it.score }),
            compositeTier = compositeTier,
            weakDomains = weak,
            domainScores = domainScores,
            initialRating = initialRating(composite),
            takenAtMillis = nowMillis,
        )
    }
}
