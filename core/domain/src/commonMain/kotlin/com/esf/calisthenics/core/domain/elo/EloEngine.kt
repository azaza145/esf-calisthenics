package com.esf.calisthenics.core.domain.elo

import kotlin.math.pow
import kotlin.math.roundToInt

/** Chess-style titles shown next to the rating. */
enum class EloTitle(val displayName: String, val minRating: Int) {
    ROOKIE("Rookie", 0),
    CONTENDER("Contender", 1000),
    EXPERT("Expert", 1400),
    MASTER("Master", 1800),
    GRANDMASTER("Grandmaster", 2200);

    companion object {
        fun of(rating: Int): EloTitle = entries.last { rating >= it.minRating }
    }
}

/**
 * Classic Elo, the same maths FIDE uses for chess.
 *
 *   Expected score  E = 1 / (1 + 10^((Ropp − R) / 400))
 *   New rating      R' = R + K × (S − E)
 *
 * K is 40 for the first 30 rated games (provisional), 20 after, and 10 at 2400+.
 * Two kinds of "games" exist:
 *  - Workouts: the athlete plays the circuit, which has its own rating. Completing exactly the target is a draw,
 *    and a workout done in full never lowers the rating.
 *  - Duels: head to head against another athlete on an assessment test. Win 1, draw 0.5, loss 0.
 */
object EloEngine {
    const val PROVISIONAL_GAMES = 30
    const val FLOOR = 100

    fun expectedScore(rating: Int, opponent: Int): Double =
        1.0 / (1.0 + 10.0.pow((opponent - rating) / 400.0))

    fun kFactor(rating: Int, ratedGames: Int): Int = when {
        ratedGames < PROVISIONAL_GAMES -> 40
        rating >= 2400 -> 10
        else -> 20
    }

    fun newRating(rating: Int, opponent: Int, score: Double, k: Int): Int =
        (rating + k * (score - expectedScore(rating, opponent))).roundToInt().coerceAtLeast(FLOOR)

    fun newRating(rating: Int, ratedGames: Int, opponent: Int, score: Double): Int =
        newRating(rating, opponent, score, kFactor(rating, ratedGames))

    /**
     * Workout score from completion ratio (actual / target volume).
     * 50% done = loss (0), 100% = draw (0.5), 150% or more = win (1).
     */
    fun workoutScore(completion: Double): Double = (completion - 0.5).coerceIn(0.0, 1.0)

    /**
     * Rating after a workout. [effective] is the completion after the time factor and decides how much is won or lost.
     * A workout done in full ([completion] of 100% or more) never lowers the rating, however strong the athlete is
     * for that circuit: chess maths alone would punish an easy day done exactly as planned.
     */
    fun workoutRating(rating: Int, ratedGames: Int, circuitRating: Int, completion: Double, effective: Double): Int {
        val new = newRating(rating, ratedGames, circuitRating, workoutScore(effective))
        return if (completion >= 1.0) new.coerceAtLeast(rating) else new
    }
}
