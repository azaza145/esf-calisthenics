package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlin.math.roundToInt

/** What a session is remembered for. Declared from the strongest claim to the most ordinary. */
enum class WorkoutMoment { RUSHED, GATE, NEW_BEST, COMEBACK, MILESTONE, REVENGE, STREAK, STRONG, SOLID, TOUGH }

/** [fact] is read from the log, [quote] is the line to take home. */
data class WorkoutMessage(val moment: WorkoutMoment, val fact: String, val quote: String)

/**
 * The words after a workout. The fact always comes from this athlete's own numbers, so two athletes (or two
 * sessions) rarely read the same thing, and the quotes of a moment take turns so none repeats back to back.
 * All lines are original. A hard day is never blamed on the athlete.
 */
object WorkoutWords {
    const val COMEBACK_DAYS = 5L
    private const val DAY_MS = 86_400_000L
    private val MILESTONES = setOf(1, 10, 25, 50, 100, 150, 200, 300, 500, 1000)

    /** [before] is the athlete as they were before [w] was added to their log. */
    fun after(before: Athlete, w: WorkoutRecord, streakDays: Int): WorkoutMessage {
        val honest = before.workouts.filterNot { it.suspicious }
        val number = before.workouts.size + 1
        val gapDays = before.workouts.maxOfOrNull { it.atMillis }?.let { w.atMillis / DAY_MS - it / DAY_MS } ?: 0L
        val best = newBest(honest, w)
        val lastSame = honest.filter { it.circuitName == w.circuitName }.maxByOrNull { it.atMillis }
        val pct = percent(w.completion)

        val (moment, fact) = when {
            w.suspicious -> WorkoutMoment.RUSHED to "This one ended much faster than planned."
            w.gateId != null && Gates.cleared(w) -> WorkoutMoment.GATE to "Gate cleared in ${minutes(w)}. Every target was hit."
            best != null -> WorkoutMoment.NEW_BEST to "${best.name}: ${best.old} was your best, now it is ${best.new} ${best.unit.short}."
            gapDays >= COMEBACK_DAYS -> WorkoutMoment.COMEBACK to "$gapDays days away, and today you came back."
            number in MILESTONES -> WorkoutMoment.MILESTONE to
                if (number == 1) "Your first workout is in the log." else "That was workout number $number."
            lastSame != null && lastSame.completion < 1.0 && percent(lastSame.completion) < pct -> WorkoutMoment.REVENGE to
                "Last time this workout stopped you at ${percent(lastSame.completion)}%. Today you reached $pct%."
            streakDays >= 3 -> WorkoutMoment.STREAK to "$streakDays training days in a row."
            w.completion >= 1.0 -> WorkoutMoment.STRONG to work(w, "Every target done")
            w.completion >= 0.75 -> WorkoutMoment.SOLID to work(w, "$pct% of the plan done")
            else -> WorkoutMoment.TOUGH to work(w, "$pct% of the plan on a hard day")
        }
        val lines = LINES.getValue(moment)
        return WorkoutMessage(moment, fact, lines[number % lines.size])
    }

    private class Best(val name: String, val unit: MeasureUnit, val old: Int, val new: Int)

    /** The biggest relative jump over an earlier best round. A first try at an exercise is not a new best. */
    private fun newBest(honest: List<WorkoutRecord>, w: WorkoutRecord): Best? = w.items.mapNotNull { x ->
        val old = honest.flatMap { it.items }.filter { it.exerciseId == x.exerciseId }.maxOfOrNull { it.bestRound } ?: 0
        if (old > 0 && x.bestRound > old) Best(x.name, x.unit, old, x.bestRound) else null
    }.maxByOrNull { it.new.toDouble() / it.old }

    private fun percent(completion: Double) = (completion * 100).roundToInt()

    private fun minutes(w: WorkoutRecord): String =
        (w.elapsedSeconds / 60.0).roundToInt().coerceAtLeast(1).let { "$it minute${if (it == 1) "" else "s"}" }

    private fun work(w: WorkoutRecord, lead: String): String {
        val reps = w.items.filter { it.unit == MeasureUnit.REPS }.sumOf { it.total }
        return if (reps > 0 && w.elapsedSeconds > 0) "$lead: $reps reps in ${minutes(w)}." else "$lead."
    }

    internal val LINES: Map<WorkoutMoment, List<String>> = mapOf(
        WorkoutMoment.RUSHED to listOf(
            "Slow reps are the ones that count. Take your time next round.",
            "Nobody is chasing you. Own every rep.",
            "Speed can wait. Control comes first.",
        ),
        WorkoutMoment.GATE to listOf(
            "The door did not open for you. You opened it.",
            "The boss had five rounds. You had one more reason.",
            "Remember this feeling when the next gate looks too big.",
        ),
        WorkoutMoment.NEW_BEST to listOf(
            "Yesterday's limit is today's warm-up.",
            "You did not beat a number. You beat who you were.",
            "Nobody gave you that number. You built it.",
            "Your old best was a wall. Now it is a step.",
        ),
        WorkoutMoment.COMEBACK to listOf(
            "Starting again takes more strength than never stopping.",
            "The bar waited. So did the stronger you.",
            "A break is a page. You just turned it.",
        ),
        WorkoutMoment.MILESTONE to listOf(
            "Strength is a long story, and you keep writing it.",
            "Small days, stacked high. Look how far up you are.",
            "Talent starts. You continue.",
        ),
        WorkoutMoment.REVENGE to listOf(
            "It beat you once. It will not forget you now.",
            "You came back with an answer.",
            "Losing taught you. Today you passed the test.",
        ),
        WorkoutMoment.STREAK to listOf(
            "Discipline is quiet. Your log says it out loud.",
            "You no longer ask if you will train. That is the change.",
            "Keep the habit, and give your body its rest day too.",
        ),
        WorkoutMoment.STRONG to listOf(
            "You said you would, and you did.",
            "No excuses in this log. Only work.",
            "Clean work today. Your next target is already nervous.",
            "This is what a promise to yourself looks like.",
        ),
        WorkoutMoment.SOLID to listOf(
            "Not perfect, and still forward.",
            "The missing reps know your name. Go get them next time.",
            "Good athletes finish. Great ones come back for the rest.",
        ),
        WorkoutMoment.TOUGH to listOf(
            "You showed up on a hard day. That rep counts double.",
            "Heavy days build the light ones. Rest, eat, return.",
            "The body said no and you still started. Recover well.",
        ),
    )
}
