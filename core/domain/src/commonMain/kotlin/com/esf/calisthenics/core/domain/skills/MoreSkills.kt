package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.Skill
import com.esf.calisthenics.core.model.SkillFamily
import com.esf.calisthenics.core.model.Tier

/**
 * Skills on the floor, bars, parallel bars and rings, and with added weight. Every id is the id of the exercise itself,
 * so that its drawing and its progress are shared. Sources: docs/MOVES_RESEARCH.md.
 */
internal object MoreSkills {
    private fun hold(id: String, name: String, r: Rarity, seconds: Int, text: String, tier: Tier = Tier.BEGINNER, vararg needs: String) =
        Skill(id, name, r, text, "Hold $seconds s", MeasureUnit.SECONDS, seconds, needs.toList(), tier)

    private fun move(id: String, name: String, r: Rarity, reps: Int, text: String, tier: Tier = Tier.BEGINNER, vararg needs: String, ask: String = "$reps clean rep" + if (reps == 1) "" else "s") =
        Skill(id, name, r, text, ask, MeasureUnit.REPS, reps, needs.toList(), tier, family = SkillFamily.DYNAMIC)

    private fun weighted(id: String, name: String, r: Rarity, reps: Int, share: Double, text: String, tier: Tier, vararg needs: String): Skill {
        val load = if (share >= 1.0) "your own weight on the bar" else "${(share * 100).toInt()}% of your body weight added"
        return Skill(id, name, r, text, "$reps rep${if (reps == 1) "" else "s"} with $load", MeasureUnit.REPS, reps, needs.toList(), tier, family = SkillFamily.WEIGHTED, loadShare = share)
    }

    val list: List<Skill> = listOf(
        // Foundation
        hold("elbow_lever", "Elbow lever", Rarity.FOUNDATION, 10, "Body level, resting on your elbows."),
        hold("ring_support_hold", "Ring support", Rarity.FOUNDATION, 20, "Straight arms on rings that want to move. Everything on rings starts here."),
        hold("forearm_stand", "Forearm stand", Rarity.FOUNDATION, 20, "Upside down on your forearms."),
        move("skin_the_cat", "Skin the cat", Rarity.FOUNDATION, 5, "All the way through under the rings and back."),
        move("pull_over", "Pull-over", Rarity.FOUNDATION, 3, "From a hang to on top of the bar, hips first."),

        // Iconic
        hold("v_sit", "V-sit", Rarity.ICONIC, 5, "An L-sit with the legs up high.", Tier.INTERMEDIATE, "lsit_20"),
        hold("pbar_handstand", "Parallel-bar handstand", Rarity.ICONIC, 10, "A handstand above two bars.", Tier.INTERMEDIATE, "freestanding_handstand"),
        move("dragon_flag", "Dragon flag", Rarity.ICONIC, 5, "The whole body lowered like a plank from the shoulders.", Tier.INTERMEDIATE),
        move("one_arm_pushup", "One-arm push-up", Rarity.ICONIC, 3, "Hips square, one hand on the floor.", Tier.INTERMEDIATE, ask = "3 reps each arm"),
        move("press_handstand", "Press to handstand", Rarity.ICONIC, 1, "Into a handstand without a kick.", Tier.INTERMEDIATE, "freestanding_handstand"),
        move("freestanding_hspu", "Handstand push-up", Rarity.ICONIC, 1, "Down and up in a free handstand.", Tier.ADVANCED, "freestanding_handstand"),
        move("ring_muscle_up", "Ring muscle-up", Rarity.ICONIC, 1, "False grip, deep transition, turned-out finish.", Tier.INTERMEDIATE, "ring_support_hold"),
        move("swing_360", "360 on the bar", Rarity.ICONIC, 1, "Let go, turn all the way around, catch.", Tier.INTERMEDIATE, ask = "1 full turn, caught with both hands"),
        weighted("weighted_pullup", "Weighted pull-up", Rarity.ICONIC, 5, 0.25, "Dead hang, chin over the bar, no kick.", Tier.INTERMEDIATE),
        weighted("weighted_dip", "Weighted dip", Rarity.ICONIC, 5, 0.4, "Upper arms level with the bars, then full lockout.", Tier.INTERMEDIATE),
        weighted("barbell_squat", "Barbell squat", Rarity.ICONIC, 5, 1.0, "The leg lift of street lifting contests.", Tier.INTERMEDIATE),

        // Elite: holds
        hold("one_arm_handstand", "One-arm handstand", Rarity.ELITE, 5, "All your balance over one hand.", Tier.ADVANCED, "freestanding_handstand"),
        hold("iron_cross", "Iron cross", Rarity.ELITE, 3, "Arms straight out to the sides on the rings.", Tier.ADVANCED, "ring_support_hold"),
        hold("ring_handstand", "Ring handstand", Rarity.ELITE, 5, "A handstand on rings, arms locked.", Tier.ADVANCED, "pbar_handstand"),
        hold("front_lever_touch", "Front lever touch", Rarity.ELITE, 2, "A front lever with the bar at the waist.", Tier.ADVANCED, "front_lever"),
        hold("one_arm_front_lever", "One-arm front lever", Rarity.ELITE, 2, "The front lever on one hand.", Tier.LEGEND, "front_lever"),
        hold("manna", "Manna", Rarity.ELITE, 3, "Beyond the V-sit: hips above the hands.", Tier.ADVANCED, "v_sit"),
        hold("one_arm_planche", "One-arm planche", Rarity.ELITE, 1, "A straddle planche on one hand.", Tier.LEGEND, "straddle_planche"),
        hold("victorian", "Victorian", Rarity.ELITE, 2, "Face up, body level, arms wide on the rings.", Tier.LEGEND, "front_lever", "iron_cross"),
        hold("inverted_cross", "Inverted cross", Rarity.ELITE, 2, "An iron cross upside down.", Tier.LEGEND, "iron_cross", "ring_handstand"),
        hold("reverse_planche", "Reverse planche", Rarity.ELITE, 2, "Level above the bar, facing the sky.", Tier.LEGEND, "manna"),

        // Elite: movements
        move("ninety_pushup", "90-degree push-up", Rarity.ELITE, 1, "Handstand to bent-arm planche and back.", Tier.ADVANCED, "freestanding_hspu"),
        move("planche_pushup", "Planche push-up", Rarity.ELITE, 1, "A push-up without feet.", Tier.LEGEND, "straddle_planche"),
        move("front_lever_pullup", "Front lever pull-up", Rarity.ELITE, 3, "Pull while the body stays level.", Tier.ADVANCED, "front_lever"),
        move("impossible_dip", "Impossible dip", Rarity.ELITE, 1, "From flat forearms to lockout without leaning.", Tier.ADVANCED),
        move("hefesto", "Hefesto", Rarity.ELITE, 1, "A muscle-up with the bar behind your back.", Tier.ADVANCED, "muscle_up"),
        move("muscle_up_360", "Muscle-up 360", Rarity.ELITE, 1, "Over the bar, a full turn, and catch.", Tier.ADVANCED, "muscle_up", "swing_360"),
        move("giant_swing", "Giant", Rarity.ELITE, 1, "All the way around the bar with straight arms. Learn it with a coach.", Tier.ADVANCED, "freestanding_handstand", ask = "1 full circle"),
        move("gienger", "Gienger", Rarity.ELITE, 1, "Release, half-turn backflip, catch. Mats and a coach, always.", Tier.LEGEND, "swing_360", ask = "1 release, caught with both hands"),
        weighted("weighted_muscle_up", "Weighted muscle-up", Rarity.ELITE, 1, 0.1, "Strict, both elbows together.", Tier.ADVANCED, "muscle_up"),
    )
}
