package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.Skill
import com.esf.calisthenics.core.model.SkillFamily
import com.esf.calisthenics.core.model.Tier

/**
 * Skill tree. Foundation skills open the iconic ones; the iconic ones gate the Rare (Full Planche),
 * and the Rare gates the Ultra Rare (Maltese), which is hidden until Legend and needs video proof.
 */
object SkillCatalog {
    val skills: List<Skill> = listOf(
        // Foundation
        Skill("crow", "Crow pose", Rarity.FOUNDATION, "First balance on the hands.",
            "Hold 15 s", MeasureUnit.SECONDS, 15,
            progressions = listOf("Frog stand on toes", "Crow 5 s", "Crow 15 s")),
        Skill("wall_handstand", "Wall handstand", Rarity.FOUNDATION, "Chest-to-wall, straight line.",
            "Hold 60 s", MeasureUnit.SECONDS, 60,
            progressions = listOf("Pike hold on box", "Wall walk", "Chest-to-wall 30 s", "Chest-to-wall 60 s")),
        Skill("lsit_20", "L-sit", Rarity.FOUNDATION, "Compression and straight-arm strength.",
            "Hold 20 s", MeasureUnit.SECONDS, 20,
            progressions = listOf("Tuck sit", "One-leg L-sit", "L-sit 10 s", "L-sit 20 s")),
        Skill("pistol", "Pistol squat", Rarity.FOUNDATION, "Single-leg strength and mobility.",
            "5 reps each leg", MeasureUnit.REPS, 5,
            progressions = listOf("Box pistol", "Assisted pistol", "Negative pistol", "Full pistol"), family = SkillFamily.DYNAMIC),

        // Iconic
        Skill("muscle_up", "Muscle-up", Rarity.ICONIC, "The signature move of street workout.",
            "1 clean bar muscle-up, no kip", MeasureUnit.REPS, 1,
            prerequisites = listOf(), minTier = Tier.INTERMEDIATE,
            progressions = listOf("10 chest-to-bar pull-ups", "Explosive pull-ups", "Straight-bar dips", "Negative muscle-up", "Kipping muscle-up", "Strict muscle-up"), family = SkillFamily.DYNAMIC),
        Skill("freestanding_handstand", "Freestanding handstand", Rarity.ICONIC, "Balance with nothing but the floor.",
            "Hold 30 s", MeasureUnit.SECONDS, 30, prerequisites = listOf("wall_handstand"),
            progressions = listOf("Wall toe-taps", "Kick-up 5 s", "Freestanding 15 s", "Freestanding 30 s")),
        Skill("human_flag", "Human flag", Rarity.ICONIC, "Sideways on a pole. Pure lat and oblique power.",
            "Hold 5 s", MeasureUnit.SECONDS, 5, minTier = Tier.INTERMEDIATE,
            progressions = listOf("Vertical flag", "Tuck flag", "Straddle flag", "Full flag")),
        Skill("back_lever", "Back lever", Rarity.ICONIC, "Horizontal facing down, arms behind.",
            "Hold 5 s", MeasureUnit.SECONDS, 5, minTier = Tier.INTERMEDIATE,
            progressions = listOf("Skin the cat", "Tuck back lever", "Straddle back lever", "Full back lever")),
        Skill("front_lever", "Front lever", Rarity.ICONIC, "Horizontal facing up, straight arms.",
            "Hold 5 s", MeasureUnit.SECONDS, 5, prerequisites = listOf("lsit_20"), minTier = Tier.ADVANCED,
            progressions = listOf("Tuck FL 15 s", "Advanced tuck 10 s", "One-leg FL", "Straddle FL", "Full front lever")),
        Skill("straddle_planche", "Straddle planche", Rarity.ICONIC, "Body floats over the hands, legs apart.",
            "Hold 5 s", MeasureUnit.SECONDS, 5, prerequisites = listOf("crow"), minTier = Tier.ADVANCED,
            progressions = listOf("Planche lean", "Tuck planche", "Advanced tuck", "Straddle planche")),
        Skill("one_arm_pullup", "One-arm pull-up", Rarity.ICONIC, "One hand, full range, no momentum.",
            "1 rep each arm", MeasureUnit.REPS, 1, prerequisites = listOf("muscle_up"), minTier = Tier.ADVANCED,
            progressions = listOf("Archer pull-ups", "Assisted OAP", "OAP negatives", "One-arm pull-up"), family = SkillFamily.DYNAMIC),

        // Rare
        Skill("full_planche", "Full planche", Rarity.RARE,
            "Legs together, body parallel to the floor, only the hands touch. Fewer than 1 in 100 athletes ever hold it.",
            "Hold 5 s", MeasureUnit.SECONDS, 5,
            prerequisites = listOf("straddle_planche", "freestanding_handstand"),
            minTier = Tier.ADVANCED, minRating = 1700,
            progressions = listOf("Straddle 10 s", "Half-lay", "Full planche 2 s", "Full planche 5 s")),

        // Ultra rare
        Skill("maltese", "Maltese", Rarity.ULTRA_RARE,
            "A planche with the hands far beside the hips, chest a few centimetres off the floor. A handful of humans on Earth can do it.",
            "Hold 3 s, on video", MeasureUnit.SECONDS, 3,
            prerequisites = listOf("full_planche", "front_lever"),
            minTier = Tier.LEGEND, minRating = 2000, requiresVideoProof = true, hiddenUntilEligible = true,
            progressions = listOf("Wide full planche", "Maltese lean", "Band-assisted Maltese", "Maltese 1 s", "Maltese 3 s")),
    ) + MoreSkills.list

    fun byId(id: String): Skill = skills.first { it.id == id }
    fun find(id: String): Skill? = skills.firstOrNull { it.id == id }
}
