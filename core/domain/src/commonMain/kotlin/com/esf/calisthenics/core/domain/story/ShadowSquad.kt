package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.MeasureUnit

enum class ShadowGrade(val displayName: String, val wins: Int) {
    RECRUIT("Recruit", 1), SOLDIER("Soldier", 2), ELITE("Elite", 4), COMMANDER("Commander", 7);

    companion object { fun of(wins: Int): ShadowGrade = entries.last { wins >= it.wins } }
}

/** A past self that was beaten on one exercise. */
data class Shadow(
    val exerciseId: String,
    val name: String,
    val unit: MeasureUnit,
    /** The old best that was beaten last. */
    val beaten: Int,
    /** The best today: the next shadow to beat. */
    val best: Int,
    /** How many times the best was raised. */
    val wins: Int,
    val lastWinMillis: Long,
) {
    val grade: ShadowGrade get() = ShadowGrade.of(wins)
}

/**
 * Every time a workout beats the athlete's old best round on an exercise, that past self joins the squad;
 * beating it again promotes it. Read straight from the workout log, so nothing can be bought or handed out.
 */
object ShadowSquad {
    fun of(a: Athlete): List<Shadow> = history(a).mapNotNull { (_, h) -> h.shadow }
        .sortedWith(compareByDescending<Shadow> { it.wins }.thenByDescending { it.lastWinMillis })

    data class Rival(val name: String, val unit: MeasureUnit, val best: Int)

    /** Exercises trained but never improved yet: the first shadows to win. */
    fun waiting(a: Athlete): List<Rival> = history(a).values.filter { it.shadow == null }.map { Rival(it.name, it.unit, it.best) }

    private class History(var name: String, val unit: MeasureUnit, var best: Int) { var shadow: Shadow? = null }

    private fun history(a: Athlete): Map<String, History> {
        val out = LinkedHashMap<String, History>()
        a.workouts.filterNot { it.suspicious }.sortedBy { it.atMillis }.forEach { w ->
            w.items.filter { it.bestRound > 0 }.forEach { x ->
                val h = out[x.exerciseId]
                if (h == null) out[x.exerciseId] = History(x.name, x.unit, x.bestRound)
                else if (x.bestRound > h.best) {
                    h.shadow = Shadow(x.exerciseId, x.name, x.unit, h.best, x.bestRound, (h.shadow?.wins ?: 0) + 1, w.atMillis)
                    h.best = x.bestRound
                    h.name = x.name
                }
            }
        }
        return out
    }
}
