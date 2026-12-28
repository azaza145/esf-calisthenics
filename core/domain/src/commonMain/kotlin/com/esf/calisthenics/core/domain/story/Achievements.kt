package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.MeasureUnit

/** One thing the athlete did that is worth showing. [number] is what the card shows largest. */
data class Achievement(
    val id: String,
    val kind: Kind,
    val title: String,
    val number: String,
    val detail: String,
    /** Null when the day wasn't kept. */
    val atMillis: Long?,
    /** How it was counted, in words anyone can judge for themselves. */
    val proof: String,
    val skillId: String? = null,
) {
    enum class Kind(val label: String) { SKILL("Skill unlocked"), RECORD("Personal best"), LEVEL("Level verified"), STREAK("Training streak"), TRAININGS("Milestone") }
}

/** What can be shared, one card for each. Only what is in the athlete's own history: no badge exists for its own sake. */
object Achievements {
    private const val STREAK_FROM = 3
    private val TRAININGS = listOf(1, 10, 25, 50, 100, 200, 300, 500, 750, 1000, 1500, 2000, 3000, 5000)

    fun of(a: Athlete): List<Achievement> {
        val skills = a.unlockedSkills.mapNotNull { u ->
            val s = SkillCatalog.skills.firstOrNull { it.id == u.skillId } ?: return@mapNotNull null
            Achievement("skill_${s.id}", Achievement.Kind.SKILL, s.name, amount(u.value, s.unit), "${s.rarity.displayName} skill", u.atMillis, if (u.proofNote != null) "With a video on the athlete's phone" else "Logged by the athlete", s.id)
        }
        val records = Ladder.personalBests(a).mapNotNull { (id, best) ->
            val r = WorldRecords.find(id) ?: return@mapNotNull null
            val share = Ladder.percent(best.value, r.value)
            val of = if (share >= 1) "${share.toInt()}% of the world record" else "On the way to the world record"
            Achievement("record_$id", Achievement.Kind.RECORD, r.title, amount(best.value.toInt(), r.unit), of, best.atMillis, if (best.selfReported) "Logged by the athlete" else "Done live in the app")
        }
        val rest = buildList {
            if (a.verified) add(Achievement("level_${a.tier.name}", Achievement.Kind.LEVEL, a.tier.displayName, "Elo ${a.rating}", EloTitle.of(a.rating).displayName, a.verifiedAtMillis, "Checked in a live circuit"))
            if (a.streakDays >= STREAK_FROM) add(Achievement("streak", Achievement.Kind.STREAK, "Training streak", "${a.streakDays} days", "Rest days included", null, "Logged in the app"))
            val done = a.workouts.filter { !it.suspicious }.sortedBy { it.atMillis }
            TRAININGS.lastOrNull { it <= done.size }?.let { n ->
                add(Achievement("trainings_$n", Achievement.Kind.TRAININGS, if (n == 1) "First workout" else "$n workouts", if (n == 1) "1" else "$n", if (n == 1) "Everybody starts here" else "Finished in the app", done[n - 1].atMillis, "Logged in the app"))
            }
        }
        return (skills + records + rest).sortedByDescending { it.atMillis ?: Long.MAX_VALUE }
    }

    private fun amount(n: Int, unit: MeasureUnit) = when (unit) {
        MeasureUnit.SECONDS -> if (n >= 120) "${n / 60} min ${n % 60} s".removeSuffix(" 0 s") else "$n s"
        else -> if (n == 1) "1 rep" else "$n reps"
    }
}
