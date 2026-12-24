package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier

/** One thing the elite profile asks for. */
data class EliteCondition(val label: String, val now: String, val done: Boolean)

/** A movement the athlete created. It earns the Inventor title once [proven]. */
data class Invention(val exercise: Exercise, val daysTrained: Int, val named: Boolean, val described: Boolean) {
    val proven: Boolean get() = named && described && daysTrained >= EliteProfiles.INVENTION_DAYS
}

data class ProfileReading(val personality: Personality, val conditions: List<EliteCondition>, val inventions: List<Invention>) {
    val elite: Boolean get() = OpenEdition.on || conditions.all { it.done }
    val inventor: Boolean get() = OpenEdition.on || inventions.any { it.proven }
}

/**
 * Who gets the special profile. Nothing here can be bought: elite needs a level proven by a live test, steady
 * training and mastered movements, and it goes away when the training stops. Inventor needs a movement of the athlete's
 * own that they really train. The app can't know if nobody did it before, so the screen says so.
 */
object EliteProfiles {
    const val MASTERED = 10
    const val INVENTION_DAYS = 3
    private const val MIN_CUE = 10

    fun of(a: Athlete, g: GrowthState, today: Long): ProfileReading {
        val p = Personalities.of(a, g, today)
        val mastered = MovementMastery.of(a).mastered
        return ProfileReading(
            p,
            listOf(
                EliteCondition("Advanced or Legend, proven in a live test", a.tier.displayName + if (a.verified) ", proven" else ", not proven yet", a.verified && a.tier >= Tier.ADVANCED),
                EliteCondition("Consistency or Obsession", p.drive.title, p.drive >= TrainingDrive.CONSISTENCY),
                EliteCondition("$MASTERED movements mastered", "$mastered of $MASTERED", mastered >= MASTERED),
                EliteCondition("No result under review", if (a.underReview) "Under review" else "All clear", !a.underReview),
            ),
            a.customExercises.map { invention(a, it) },
        )
    }

    private fun plain(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    private val known = ExerciseCatalog.builtIn.map { plain(it.name) }.toSet()

    private fun invention(a: Athlete, x: Exercise) = Invention(
        x,
        a.workouts.filter { w -> !w.suspicious && w.items.any { it.exerciseId == x.id && it.total > 0 } }.map { it.atMillis / DAY_MS }.distinct().size,
        named = plain(x.name).let { it.length >= 3 && it !in known },
        described = x.cue.trim().length >= MIN_CUE,
    )
}
