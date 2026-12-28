package com.esf.calisthenics.core.domain.companion

import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.body.MuscleWork
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.Bottom
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.EyeColor
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.KairoState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Mood
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.Top
import kotlin.math.roundToInt

/**
 * Kairo, the companion who lives in the app: a coach with his own place, his own day and his own story.
 *
 * He is a character, and the app says so. His words are written here and filled with the athlete's own log, on the phone:
 * no server and no language model. What a study of such coaches found shapes how he behaves (docs/KAIRO.md):
 *  - he asks before he advises, and every plan he makes can be turned down;
 *  - he works at the athlete's level, needs time for his reps and gets slower at the end;
 *  - he never scolds, never comments on a body, and doesn't say the same thing twice in a row.
 */
object Kairo {
    const val NAME = "Kairo"
    const val TITLE = "Doc Kairo"
    const val PLACE = "The Loft"
    /** Always one tap away from his answers. */
    const val NOTE = "Kairo is a character of this app. What he says comes from written rules and your own training log, and none of it leaves your phone. Friends call him Doc because he reads training logs. He is not a doctor, and he can be wrong."

    /** Silver hair, a white jacket and black joggers with lime: nobody the app makes by itself looks like him. */
    val look = AthleteLook(
        face = 2024, skin = 4, eyes = EyeColor.HAZEL, brows = 9, hair = HairCut.TEXTURED, hairColor = 6, beard = Beard.SHORT,
        top = Top.JACKET, topColor = 6, bottom = Bottom.JOGGERS, bottomColor = 7, accent = 0, shoeColor = 6, keepsColor = true,
    )

    val spec = AvatarSpec(
        seed = 2024, prefs = AvatarPrefs(presentation = Presentation.MASC, skin = 2, anime = false, look = look),
        shoulders = 1.05f, vTaper = 0.7f, arms = 1.0f, legs = 1.0f, abs = 0.9f, lean = 0.6f,
        tier = Tier.ADVANCED, verified = true, crowns = 0, medals = 0, emblems = emptyList(), pose = AvatarPose.STANDING, streakFlame = false,
    )

    /** He never does more than this in one go, or the athlete would only be watching. */
    private const val MOST_REPS = 15
    private const val MOST_SECONDS = 30

    /** How much of [x] he does: as much as the athlete's best, or a good try for the level when it is new to them. */
    fun amount(a: Athlete, x: Exercise): Int {
        val n = SkillPaths.best(a, x.id) ?: (MovementMastery.goal(x) * 0.6).roundToInt()
        return if (x.unit == MeasureUnit.SECONDS) n.coerceIn(5, MOST_SECONDS) else n.coerceIn(1, MOST_REPS)
    }

    /** What the athlete may do and he can show: their equipment, their joints and their level. */
    fun fits(a: Athlete, x: Exercise): Boolean =
        x.level <= a.tier && GearFit.of(a).can(x) && JointCare.of(a).easy(x) && !(BodyFit.lowImpact(a) && BodyFit.jumps(x.id)) && canShow(x)

    fun canShow(x: Exercise): Boolean = MoveGuides.of(x.id) != null

    /** A move like [x] for the same muscles, one step easier (or harder), that the athlete can do with what they have. */
    fun neighbour(a: Athlete, x: Exercise, harder: Boolean): Exercise? {
        val load = MuscleWork.of(x)
        val gear = GearFit.of(a); val care = JointCare.of(a); val quiet = BodyFit.lowImpact(a)
        return ExerciseCatalog.builtIn.filter { o ->
            o.id != x.id && o.domain == x.domain && o.unit == x.unit && (if (harder) o.level.ordinal == x.level.ordinal + 1 else o.level < x.level) &&
                !o.weighted && gear.can(o) && care.easy(o) && !(quiet && BodyFit.jumps(o.id)) && canShow(o)
        }.map { it to MuscleWork.alike(load, MuscleWork.of(it)) }.filter { it.second >= 0.35 }
            .maxWithOrNull(compareBy({ it.second }, { if (harder) -it.first.level.ordinal else it.first.level.ordinal }))?.first
    }

    fun mood(k: KairoState, today: Long): Mood? = k.mood?.takeIf { k.moodDay == today }

    /** [id] was said: the next lines leave it out. */
    fun said(k: KairoState, id: String): KairoState = if (k.said.firstOrNull() == id) k else k.copy(said = (listOf(id) + (k.said - id)).take(SAID))

    fun meet(k: KairoState, today: Long): KairoState = if (k.metDay > 0) k else k.copy(metDay = today)

    /** He made this workout himself, so he does it too. */
    fun planned(c: Circuit): Boolean = c.id.startsWith("kairo")

    private const val SAID = 24

    /** Honest workouts since they met. */
    fun together(a: Athlete, k: KairoState): Int = if (k.metDay == 0L) 0 else a.workouts.count { !it.suspicious && it.atMillis / DAY_MS >= k.metDay }
}

/** How well they know each other. It grows with workouts only: it can't be bought and never goes down. */
enum class Bond(val title: String, val from: Int, val detail: String) {
    NEW("New faces", 0, "You have just met."),
    PARTNERS("Training partners", 3, "He knows how you train."),
    FRIENDS("Old friends", 10, "He saves you a place at the bar."),
    CREW("Same crew", 25, "He tells the hard stories too."),
    FAMILY("Family", 60, "The Loft is yours as well."),
    ;

    val next: Bond? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun of(workouts: Int): Bond = entries.last { workouts >= it.from }
        /** From this level to the next, 0..1. */
        fun progress(workouts: Int): Float = of(workouts).let { b -> b.next?.let { (workouts - b.from).toFloat() / (it.from - b.from) } ?: 1f }
    }
}
