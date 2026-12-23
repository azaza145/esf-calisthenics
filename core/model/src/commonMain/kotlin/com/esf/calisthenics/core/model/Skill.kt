package com.esf.calisthenics.core.model

enum class Rarity(val displayName: String, val xpReward: Int, val estimatedUnlockPercent: Double) {
    FOUNDATION("Foundation", 200, 40.0),
    ICONIC("Iconic", 600, 8.0),
    RARE("Rare", 2_000, 0.8),
    ULTRA_RARE("Ultra Rare", 10_000, 0.02),
}

data class Skill(
    val id: String,
    val name: String,
    val rarity: Rarity,
    val description: String,
    val requirement: String,
    val unit: MeasureUnit,
    val target: Int,
    val prerequisites: List<String> = emptyList(),
    val minTier: Tier = Tier.BEGINNER,
    val minRating: Int = 0,
    val requiresVideoProof: Boolean = false,
    /** Hidden (shown as "???") until the athlete reaches [minTier]. */
    val hiddenUntilEligible: Boolean = false,
    val progressions: List<String> = emptyList(),
)
