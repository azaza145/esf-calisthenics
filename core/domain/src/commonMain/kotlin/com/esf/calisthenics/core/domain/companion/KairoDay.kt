package com.esf.calisthenics.core.domain.companion

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit

/** What Kairo is doing right now. [exercise] null: he stands around, and has time. */
data class KairoScene(val title: String, val line: String, val exercise: Exercise?)

/** The light in The Loft. */
enum class Light { DAWN, DAY, EVENING, NIGHT }

/**
 * His day. It goes on by the clock of the phone, whether anybody looks or not, and it is a little different every day.
 * Once a day he does what the athlete did last, or what they are working toward.
 */
object KairoDay {
    private class Part(val from: Int, val title: String, val lines: List<String>, vararg val moves: String)

    private val parts = listOf(
        Part(5, "Waking up", listOf("Slow start. My joints are older than my hair looks.", "First coffee, then this. Or the other way round.", "Morning is for the parts nobody trains."), "hindu_pushup", "bridge", "single_leg_reach", "scapula_pushup", "glute_bridge"),
        Part(8, "Balance hour", listOf("Balance comes first, while the head is fresh.", "I fell three times already. That is the training.", "Quiet hour. Only the floor talks."), "crow_pose", "headstand", "handstand", "wall_handstand", "elbow_lever", "forearm_stand"),
        Part(11, "At the bar", listOf("Pulling before lunch. Old habit.", "The bar is cold and honest.", "Chin over the bar, every time, or it doesn't count."), "pullup", "chinup", "australian_row", "wide_pullup", "scapula_pullup", "chest_to_bar"),
        Part(13, "Lunch", listOf("Lunch break. Even I stop.", "I'm eating. Ask me something.", "Rest is part of the plan, and so is this sandwich.")),
        Part(14, "Legs and jumps", listOf("Legs. Everybody's favourite day to be busy.", "Burpees are only fun when they are over.", "The neighbours below have moved out. Coincidence."), "burpee", "squat_jump", "jump_lunge", "air_squat", "pistol_squat", "broad_jump"),
        Part(17, "Pushing", listOf("Rush hour outside, push-ups inside.", "Elbows in. I still have to tell myself.", "One more set, then I'm all yours."), "pushup", "bar_dip", "pike_pushup", "diamond_pushup", "pseudo_planche_pushup", "ring_dip"),
        Part(19, "Skill hour", listOf("This is what the boring sets are for.", "Fresh head, few tries, long breaks. That is all skill work is.", "It took me two years. It is allowed to take you some time too."), "l_sit", "bar_muscle_up", "tuck_front_lever", "front_lever", "back_lever", "crow_pose", "human_flag"),
        Part(21, "Slowing down", listOf("Last quiet things of the day.", "The belly works, the head goes home.", "Lights down soon."), "hollow_hold", "dead_bug", "side_plank", "bridge", "reverse_plank"),
        Part(23, "Night", listOf("It's late. I'm only up because you are.", "No training now. Sleep is the strongest thing on the list.", "Can't sleep? Me neither. Let's keep it short.")),
    )

    fun light(hour: Int): Light = when (hour) { in 5..8 -> Light.DAWN; in 9..17 -> Light.DAY; in 18..21 -> Light.EVENING; else -> Light.NIGHT }

    fun now(a: Athlete, g: GrowthState, day: Long, hour: Int): KairoScene {
        val part = parts.lastOrNull { hour >= it.from } ?: parts.last()
        val turn = parts.indexOf(part)
        val line = part.lines[((day + turn) % part.lines.size).toInt()]
        if (part.moves.isEmpty()) return KairoScene(part.title, line, null)
        yours(a, g, day)?.takeIf { (day % (parts.size - 2)).toInt() == turn - if (turn > 3) 1 else 0 }?.let { return it }
        // He shows moves the athlete can do too, and in the skill hour what may come later.
        val top = a.tier.ordinal + if (part.from == 19) 1 else 0
        val able = part.moves.mapNotNull { ExerciseCatalog.find(it) }.filter { it.level.ordinal <= top && Kairo.canShow(it) }
        return KairoScene(part.title, line, able[((day * 7 + turn) % able.size).toInt()])
    }

    /** Something of the athlete's own: their last good set, or the next step to their skill. */
    private fun yours(a: Athlete, g: GrowthState, day: Long): KairoScene? {
        val step = g.focus.skill?.let { SkillPaths.of(a, it, day * DAY_MS) }?.current?.exercise
        if (step != null && day % 2 == 0L && Kairo.canShow(step)) return KairoScene("On your path", "I'm on ${step.name.lowercase()} today. Same step as you.", step)
        val last = a.workouts.filter { !it.suspicious }.maxByOrNull { it.atMillis } ?: return null
        val best = last.items.filter { it.bestRound > 0 }.mapNotNull { i -> ExerciseCatalog.find(i.exerciseId)?.let { it to i.bestRound } }
            .filter { Kairo.canShow(it.first) }.maxByOrNull { (x, n) -> n.toDouble() / Kairo.amount(a, x) } ?: return null
        val ago = day - last.atMillis / DAY_MS
        val x = best.first
        val whenever = when { ago <= 0L -> "today"; ago == 1L -> "yesterday"; ago < 7 -> "$ago days ago"; else -> "last time" }
        return KairoScene("Your set", "You did ${count(best.second, x)} $whenever. I'm trying to keep up.", x)
    }

    /** "12 pull-ups", "20 seconds of plank". */
    internal fun count(n: Int, x: Exercise): String =
        if (x.unit == MeasureUnit.SECONDS) "$n seconds of ${lower(x.name)}" else "$n ${if (n == 1) lower(x.name) else plural(lower(x.name))}"

    internal fun lower(name: String): String = if (name.length > 1 && name[1].let { it.isUpperCase() || it == '-' && name[0] in "LV" }) name else name.replaceFirstChar { it.lowercase() }

    /** "pull-ups" for something that is counted, "plank" for something that is held. */
    internal fun several(x: Exercise): String = if (x.unit == MeasureUnit.SECONDS) lower(x.name) else plural(lower(x.name))

    private fun plural(name: String): String {
        val (head, tail) = name.indexOf(" (").let { if (it < 0) name to "" else name.substring(0, it) to name.substring(it) }
        return when {
            head.endsWith("s") -> head
            head.endsWith("ch") || head.endsWith("sh") || head.endsWith("x") -> head + "es"
            else -> head + "s"
        } + tail
    }
}
