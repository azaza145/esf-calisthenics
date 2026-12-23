package com.esf.calisthenics.core.domain.rivals

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Rival
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Offline stand-in for an online player pool. Rivals have ratings; when you duel one,
 * their result on the test is derived from their rating (inverse of the starting-rating formula)
 * with ±15% day-to-day noise. Swap this for a backend to get real athletes.
 */
object RivalSimulator {
    private val firstNames = listOf(
        "Yassine", "Lena", "Mateo", "Aiko", "Omar", "Sofia", "Kwame", "Ines", "Diego", "Mila",
        "Rayan", "Hana", "Jonas", "Amara", "Luca", "Nadia", "Theo", "Zara", "Ilyas", "Freya",
        "Kenji", "Salma", "Victor", "Leila", "Andrei", "Maya", "Hamza", "Elif", "Bruno", "Noor",
    )
    private val countries = listOf("MA", "FR", "ES", "JP", "EG", "IT", "GH", "DZ", "BR", "DE", "TN", "US", "PL", "TR", "NG")

    fun tierForRating(rating: Int): Tier = when {
        rating >= 1620 -> Tier.LEGEND
        rating >= 1320 -> Tier.ADVANCED
        rating >= 1020 -> Tier.INTERMEDIATE
        else -> Tier.BEGINNER
    }

    fun seed(count: Int = 40, random: Random = Random(57)): List<Rival> = List(count) { i ->
        // Sum of uniforms ≈ bell curve centred on 1200, with a long tail of a few 2000+ athletes.
        val base = 1200 + ((random.nextDouble() + random.nextDouble() + random.nextDouble() - 1.5) * 520).roundToInt()
        val rating = if (i < 3) 1950 + random.nextInt(250) else base.coerceIn(650, 1900)
        Rival(
            id = "rival_$i",
            name = "${firstNames[i % firstNames.size]} ${('A' + random.nextInt(26))}.",
            country = countries[random.nextInt(countries.size)],
            rating = rating,
            ratedGames = 30 + random.nextInt(300),
            tier = tierForRating(rating),
        )
    }

    /** Rating band a simulated rival of [tier] is drawn from (the inverse of [tierForRating]). */
    fun ratingBand(tier: Tier): IntRange = when (tier) {
        Tier.BEGINNER -> 760..1019
        Tier.INTERMEDIATE -> 1020..1319
        Tier.ADVANCED -> 1320..1619
        Tier.LEGEND -> 1620..2150
    }

    /** [count] rivals of one tier for an event division, reproducible from [random]'s seed. */
    fun eventRivals(tier: Tier, count: Int, random: Random): List<Rival> {
        val band = ratingBand(tier)
        val names = firstNames.shuffled(random).take(count)
        return names.mapIndexed { i, first ->
            val rating = band.first + random.nextInt(band.last - band.first + 1)
            Rival(
                id = "event_rival_$i",
                name = "$first ${('A' + random.nextInt(26))}.",
                country = countries[random.nextInt(countries.size)],
                rating = rating,
                ratedGames = 30 + random.nextInt(300),
                tier = tier,
            )
        }
    }

    /** Composite a rival of this rating "is", from rating = 600 + 12 × composite. */
    fun compositeFor(rating: Int): Double = ((rating - 600) / 12.0).coerceIn(0.0, 110.0)

    fun simulateResult(rival: Rival, test: AssessmentTest, random: Random = Random.Default): Double {
        val score = compositeFor(rival.rating).coerceAtMost(100.0)
        val expected = AssessmentEngine.rawForScore(test, score)
        val noise = 1.0 + (random.nextDouble() - 0.5) * 0.3
        return (expected * noise).roundToInt().coerceAtLeast(0).toDouble()
    }
}
