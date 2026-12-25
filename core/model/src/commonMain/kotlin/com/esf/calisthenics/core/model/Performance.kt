package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What was done for one exercise in one workout: the raw material for exercise progression. */
@Serializable
data class ExerciseLog(
    val exerciseId: String,
    val name: String,
    val unit: MeasureUnit,
    /** Prescribed total across all rounds. */
    val target: Int,
    /** Actually done across all rounds. */
    val total: Int,
    /** Best single round (most reps or longest hold in one go). */
    val bestRound: Int,
    /** Added weight in kilos, 0 for bodyweight. */
    val loadKg: Double = 0.0,
)

enum class PerformanceSource(val displayName: String) {
    VERIFICATION("Verification"),
    EVENT("Battle event"),
    DUEL("Duel"),
    WORKOUT("Workout"),
    SKILL("Skill attempt"),
    RECORD_ATTEMPT("Record attempt"),
}

/**
 * One performance on one world-record metric ([recordId], see WorldRecords) or skill ([skillId]).
 * [selfReported]: typed in rather than measured by the app's counter/stopwatch.
 */
@Serializable
data class PerformanceEntry(
    val recordId: String? = null,
    val skillId: String? = null,
    val value: Double,
    val elapsedSeconds: Int? = null,
    val atMillis: Long,
    val source: PerformanceSource,
    val selfReported: Boolean = false,
)

enum class AvatarStyle(val displayName: String) { STREET("Street"), GYMNAST("Gymnast"), WARRIOR("Warrior"), NINJA("Ninja") }

enum class TrainingGoal(val displayName: String, val mode: CircuitMode) {
    STRENGTH("Strength", CircuitMode.STRENGTH),
    ENDURANCE("Endurance", CircuitMode.ENDURANCE),
    SKILLS("Skills", CircuitMode.STRENGTH),
    HYBRID("Hybrid", CircuitMode.HYBRID),
}

enum class Presentation(val displayName: String) { MASC("Masc"), FEM("Fem"), NEUTRAL("Neutral") }

/** The athlete's own choices for their character. Body, aura, crowns, emblems and pose come from training. */
@Serializable
data class AvatarPrefs(
    val style: AvatarStyle = AvatarStyle.STREET,
    val goal: TrainingGoal = TrainingGoal.HYBRID,
    /** Index into the 6 favourite-colour swatches. */
    val color: Int = 0,
    /** Index into the 5 skin tones. */
    val skin: Int = 0,
    /** Index into the 5 hair styles. */
    val hair: Int = 0,
    val presentation: Presentation = Presentation.NEUTRAL,
    /** Anime archetype; null = follow the style (Street → Street Brawler, …). */
    val archetype: Archetype? = null,
    /** Anime cel-shaded look (default) or the realistic 3D body. */
    val anime: Boolean = true,
    /** Face, hair and clothes of the realistic athlete; null = worked out from the athlete's id. */
    val look: AthleteLook? = null,
)

/** Original anime archetypes (our own characters, not based on any existing series). */
enum class Archetype(val displayName: String, val tagline: String) {
    STREET_BRAWLER("Street Brawler", "Raw power from the park bars"),
    SKY_GYMNAST("Sky Gymnast", "Lines, levers and perfect control"),
    SHADOW_NINJA("Shadow Ninja", "Silent, fast, impossible holds"),
    IRON_MONK("Iron Monk", "Discipline forged in stillness"),
    STORM_RUNNER("Storm Runner", "Endless engine, lightning tempo"),
    ;

    companion object {
        fun from(style: AvatarStyle, goal: TrainingGoal): Archetype = when {
            goal == TrainingGoal.ENDURANCE -> STORM_RUNNER
            style == AvatarStyle.GYMNAST -> SKY_GYMNAST
            style == AvatarStyle.NINJA -> SHADOW_NINJA
            style == AvatarStyle.WARRIOR -> IRON_MONK
            else -> STREET_BRAWLER
        }
    }
}
