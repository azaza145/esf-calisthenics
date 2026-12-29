package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.ranks.ExerciseRank
import com.esf.calisthenics.core.domain.ranks.ExerciseRanks
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit

/** A best result. [rank]: "I" to "V" for the exercises of the level test, or null. */
data class LicenceRecord(val name: String, val best: String, val rank: String?)

/** Something that happened, with its day. */
data class LicenceEvent(val atMillis: Long, val title: String, val detail: String)

data class Licence(
    val passport: Passport,
    /** 1 to 4 bars, one for each level. */
    val bars: Int,
    /** What they do best among the ranked exercises, or null before a test. */
    val speciality: String?,
    val peakElo: Int,
    val records: List<LicenceRecord>,
    /** Matches with a judge, and how many of them were won. */
    val judged: Int,
    val won: Int,
    /** Newest first. */
    val history: List<LicenceEvent>,
) {
    /** For a screen reader. */
    val spoken: String get() = "Athlete licence of ${passport.name}. Number ${passport.number}. ${passport.tier.displayName}, ${passport.title}, Elo ${passport.elo}. ${if (passport.verified) "Verified" else "Not verified yet"}." +
        speciality?.let { " Best at $it." }.orEmpty()
    val spokenBack: String get() = "Back of the licence of ${passport.name}, with the code for a judge. " + (if (records.isEmpty()) "No records yet." else records.take(Licences.ON_CARD).joinToString { "${it.name} ${it.best}" } + ".") + " $matches."
    val matches: String get() = when (judged) { 0 -> "No judged match yet"; 1 -> "1 judged match, $won won"; else -> "$judged judged matches, $won won" }
}

/** The passport as a card to carry and show: the same number and the same truth, plus records and history. Age, height and weight are never on it. */
object Licences {
    /** Records that fit on the back of the card. */
    const val ON_CARD = 4
    private const val RECORDS = 12
    private const val HISTORY = 12

    private fun name(t: AssessmentTest) = t.title.removePrefix("Max ").replaceFirstChar { it.uppercase() }

    fun of(a: Athlete, g: GrowthState): Licence {
        val ranked = ExerciseRanks.table(a).filter { (it.best ?: 0.0) > 0 }.sortedWith(compareByDescending<ExerciseRank> { it.rank }.thenByDescending { (it.best ?: 0.0) / it.targets.last() })
        val tests = ranked.map { LicenceRecord(name(it.test), "${it.best!!.toInt()} ${it.test.unit.short}", it.roman.takeIf { _ -> it.rank > 0 }) }
        val trained = ExerciseProgress.trained(a).filter { ExerciseProgress.testFor(it.exerciseId) == null || ranked.none { r -> r.test == ExerciseProgress.testFor(it.exerciseId) } }.mapNotNull { s ->
            val x = ExerciseCatalog.find(s.exerciseId, a) ?: return@mapNotNull null
            val best = s.best?.takeIf { it > 0 } ?: return@mapNotNull null
            LicenceRecord(x.name, "$best ${if (x.unit == MeasureUnit.SECONDS) "s" else "reps"}" + s.heaviestKg?.let { ", up to ${GearFit.kg(it)}" }.orEmpty(), null)
        }
        val proved = g.matchResults.filter { it.proves }
        return Licence(
            Passports.of(a, g), a.tier.ordinal + 1, ranked.firstOrNull()?.takeIf { it.rank > 0 }?.let { "${name(it.test)}, rank ${it.roman}" }, maxOf(a.peakRating, a.rating),
            (tests + trained).take(RECORDS), proved.size, proved.count { it.rank == 1 }, history(a, g),
        )
    }

    private fun history(a: Athlete, g: GrowthState): List<LicenceEvent> = buildList {
        Passports.of(a, g).issuedAtMillis?.let { add(LicenceEvent(it, "Licence issued", "First day in ESF")) }
        a.verifiedAtMillis?.let { add(LicenceEvent(it, "Level verified", a.tier.displayName)) }
        a.unlockedSkills.forEach { u -> SkillCatalog.skills.firstOrNull { it.id == u.skillId }?.let { add(LicenceEvent(u.atMillis, it.name, "Skill mastered")) } }
        g.matchResults.filter { it.proves }.forEach { add(LicenceEvent(it.atMillis, it.match, "Rank ${it.rank} of ${it.of}, ${it.points} points, judged")) }
        a.duels.filter { it.outcome == DuelOutcome.WIN }.forEach { add(LicenceEvent(it.atMillis, "Duel won", "${it.test.title}, against ${it.rivalName}")) }
        a.workouts.minByOrNull { it.atMillis }?.let { add(LicenceEvent(it.atMillis, "First workout", it.circuitName)) }
    }.filter { it.atMillis > 0 }.sortedByDescending { it.atMillis }.take(HISTORY)
}
