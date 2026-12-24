package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.domain.currentYear
import com.esf.calisthenics.core.domain.skills.MasteryGrade
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.Rival
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingGoal
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AvatarPose { STANDING, MUSCLE_UP, HANDSTAND, HUMAN_FLAG, FRONT_LEVER, PLANCHE }

/**
 * Everything the renderer needs, as plain numbers. Body proportions come from the athlete's real scores,
 * so the character changes shape as they train.
 */
data class AvatarSpec(
    val seed: Int,
    val prefs: AvatarPrefs,
    /** 0.8 (narrow) .. 1.3 (broad): push score. */
    val shoulders: Float,
    /** 0 .. 1: lat V-taper from the pull score. */
    val vTaper: Float,
    /** 0.8 .. 1.3: arm thickness from push + pull. */
    val arms: Float,
    /** 0.8 .. 1.3: leg thickness from the legs score. */
    val legs: Float,
    /** 0 .. 1: visible abs from the core score (shown from 0.4). */
    val abs: Float,
    /** 0 .. 1: leaner silhouette with endurance. */
    val lean: Float,
    val tier: Tier,
    val verified: Boolean,
    val crowns: Int,
    val medals: Int,
    /** Unlocked iconic / rare / ultra-rare skills, shown as emblems on the outfit. */
    val emblems: List<String>,
    val pose: AvatarPose,
    val streakFlame: Boolean,
    /** Age, height and weight, when known. Not part of [signature]: it is typed in, not trained for. */
    val shape: BodyShape = BodyShape.NEUTRAL,
) {
    /** Face, hair and clothes of the realistic body. */
    val look: com.esf.calisthenics.core.model.AthleteLook by lazy { LookEngine.of(prefs, seed) }

    /** Abs that can be seen on this build. */
    val visibleAbs: Float get() = abs * (1f - shape.heavy) * (1f - 0.6f * shape.soft)

    /** Quantised look: when this changes, the athlete gets a "Level up your look" toast. */
    val signature: String
        get() = listOf(
            (shoulders * 10).roundToInt(), (vTaper * 10).roundToInt(), (arms * 10).roundToInt(), (legs * 10).roundToInt(),
            (abs * 10).roundToInt(), (lean * 10).roundToInt(), tier.ordinal, crowns, medals, emblems.size, pose.ordinal,
        ).joinToString("-")
}

object AvatarEngine {
    private val poseSkills = listOf(
        "full_planche" to AvatarPose.PLANCHE, "maltese" to AvatarPose.PLANCHE, "straddle_planche" to AvatarPose.PLANCHE,
        "front_lever" to AvatarPose.FRONT_LEVER, "human_flag" to AvatarPose.HUMAN_FLAG,
        "freestanding_handstand" to AvatarPose.HANDSTAND, "muscle_up" to AvatarPose.MUSCLE_UP,
    )

    fun seedOf(id: String): Int = id.hashCode()

    /** Preferences for someone who has not designed their character yet: deterministic from the id. */
    fun defaultPrefs(seed: Int): AvatarPrefs {
        val r = Random(seed)
        return AvatarPrefs(
            style = AvatarStyle.entries[r.nextInt(AvatarStyle.entries.size)],
            goal = TrainingGoal.entries[r.nextInt(TrainingGoal.entries.size)],
            color = r.nextInt(6), skin = r.nextInt(5), hair = r.nextInt(5),
            presentation = Presentation.entries[r.nextInt(Presentation.entries.size)],
            anime = false,
        )
    }

    /** Maps 0..100 domain scores to body parameters. */
    fun body(domain: Map<Domain, Double>): Body {
        fun s(d: Domain) = ((domain[d] ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
        val push = s(Domain.PUSH); val pull = s(Domain.PULL)
        return Body(
            shoulders = 0.8f + 0.5f * push,
            vTaper = pull,
            arms = 0.8f + 0.5f * (push + pull) / 2f,
            legs = 0.8f + 0.5f * s(Domain.LEGS),
            abs = s(Domain.CORE),
            lean = s(Domain.ENDURANCE),
        )
    }

    data class Body(val shoulders: Float, val vTaper: Float, val arms: Float, val legs: Float, val abs: Float, val lean: Float)

    /** Pose = the hardest pose skill at its best grade (grade first, then rarity order of the list). */
    fun pose(athlete: Athlete): AvatarPose {
        val graded = poseSkills.mapNotNull { (id, pose) ->
            val g = SkillMastery.state(SkillCatalog.byId(id), athlete).grade
            if (g >= MasteryGrade.UNLOCKED) Triple(g, poseSkills.indexOfFirst { it.first == id }, pose) else null
        }
        return graded.sortedWith(compareByDescending<Triple<MasteryGrade, Int, AvatarPose>> { it.first }.thenBy { it.second })
            .firstOrNull()?.third ?: AvatarPose.STANDING
    }

    fun forAthlete(a: Athlete, year: Int = currentYear()): AvatarSpec {
        val seed = seedOf(a.id)
        val scores = (a.verification ?: a.assessment)?.domainScores.orEmpty()
        val b = body(scores)
        val emblems = a.unlockedSkills.map { it.skillId }
            .filter { id -> SkillCatalog.skills.firstOrNull { it.id == id }?.rarity?.let { it >= Rarity.ICONIC } == true }
        return AvatarSpec(
            seed = seed,
            prefs = a.prefs ?: defaultPrefs(seed),
            shoulders = b.shoulders, vTaper = b.vTaper, arms = b.arms, legs = b.legs, abs = b.abs, lean = b.lean,
            tier = a.tier,
            verified = a.verified,
            crowns = a.badges.count { it.startsWith("Champion") },
            medals = a.events.count { it.status == com.esf.calisthenics.core.model.EventStatus.RUNNER_UP },
            emblems = emblems,
            pose = pose(a),
            streakFlame = a.streakDays >= 3,
            shape = shape(a, a.body, year),
        )
    }

    /** The build this athlete would have with [body]: the strength tests decide how much of the weight is muscle. */
    fun shape(a: Athlete, body: BodyProfile?, year: Int = currentYear()): BodyShape =
        BodyShape.of(body, BodyShape.muscle((a.verification ?: a.assessment)?.domainScores.orEmpty()), year)

    /** Rivals get their own character, seeded by id, built from their rating. */
    fun forRival(r: Rival): AvatarSpec {
        val seed = seedOf(r.id)
        val rnd = Random(seed)
        val level = ((r.rating - 600) / 12.0).coerceIn(0.0, 100.0)
        val scores = Domain.entries.associateWith { (level + rnd.nextDouble(-15.0, 15.0)).coerceIn(0.0, 100.0) }
        val b = body(scores)
        return AvatarSpec(
            seed = seed, prefs = defaultPrefs(seed),
            shoulders = b.shoulders, vTaper = b.vTaper, arms = b.arms, legs = b.legs, abs = b.abs, lean = b.lean,
            tier = r.tier, verified = true, crowns = if (r.rating >= 1950) 1 else 0, medals = 0,
            emblems = emptyList(), pose = if (r.rating >= 1800) AvatarPose.PLANCHE else AvatarPose.STANDING, streakFlame = false,
        )
    }

    /** Screen-reader description of the character. */
    fun describe(s: AvatarSpec): String = buildString {
        append(s.prefs.style.name.lowercase().replaceFirstChar(Char::uppercase)).append(" athlete, ")
        append(
            when (s.pose) {
                AvatarPose.STANDING -> "standing"
                AvatarPose.MUSCLE_UP -> "at the top of a muscle-up"
                AvatarPose.HANDSTAND -> "in a handstand"
                AvatarPose.HUMAN_FLAG -> "holding a human flag"
                AvatarPose.FRONT_LEVER -> "holding a front lever"
                AvatarPose.PLANCHE -> "holding a planche"
            },
        )
        append(", ").append(s.tier.displayName).append(" aura")
        if (s.shoulders >= 1.15f) append(", broad shoulders")
        if (s.vTaper >= 0.6f) append(", strong V-taper")
        if (s.visibleAbs >= 0.6f) append(", visible abs")
        if (s.crowns > 0) append(", ${s.crowns} champion crown" + if (s.crowns > 1) "s" else "")
    }

    /** A rival seen only by name and rating (event brackets). */
    fun forParticipant(id: String, rating: Int, tier: Tier): AvatarSpec = forRival(Rival(id, id, "", rating, 0, tier))
}
