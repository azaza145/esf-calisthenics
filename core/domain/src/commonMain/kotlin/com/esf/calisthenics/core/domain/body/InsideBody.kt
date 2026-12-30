package com.esf.calisthenics.core.domain.body

import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlin.math.min

/**
 * Five views into the body, the widest first, so that every step goes deeper. [micrometres]: the width of what is seen, rounded.
 * [from] and [to]: when studies usually saw the first change, in weeks. The studies are in docs/INSIDE.md.
 * [weeks]: how far back the log is read. [well]: trained weeks in that time that count as a lot, a choice of ours.
 */
enum class InsideDepth(
    val place: String, val headline: String, val story: String, val helps: String, val studied: String,
    val micrometres: Double, val from: Int, val to: Int, val weeks: Int, val well: Int, internal val work: String,
) {
    TENDON(
        "Tendon", "Ropes that learn slowly",
        "A tendon ties muscle to bone. It is made of thousands of collagen threads, wound together like rope. Heavy, steady pulls tell it to become stiffer, so more of your strength reaches the bar.",
        "Holds and hard, slow reps, week after week. It changes more slowly than you get strong, so give it time.",
        "Most of these studies lasted 8 to 14 weeks and used heavy loads.",
        1000.0, 8, 14, 26, 20, "holds or hard reps",
    ),
    FIBRES(
        "Muscle fibres", "Fibres grow thicker",
        "Each of these long cylinders is one single muscle cell, about as wide as a hair. The stripes are tiny motors that pull together. After enough training, the cell builds more of them and grows thicker.",
        "Sets that feel hard near the end, for every part of the body, with food and sleep in between.",
        "Swelling after the first workouts can look like growth. Real growth was seen after about 10 to 18 workouts.",
        300.0, 4, 9, 26, 16, "strength work",
    ),
    HEART(
        "Heart", "A pump that fills more",
        "Your heart is a muscle too, and it never takes a day off. Red cells travel through its small vessels to feed it. With months of work that keeps you breathing hard, it can fill with more blood and send more with each beat.",
        "Work that keeps your breath up: circuits, short rests, jump rope, running. Steady months count more than one hard day.",
        "Seen in 12 people who trained for a marathon for a year. Bodyweight training was not tested there.",
        80.0, 12, 26, 26, 22, "conditioning",
    ),
    NERVE(
        "Nerve ending", "The signal gets stronger",
        "This is where a nerve touches a muscle fibre and tells it to pull. Early on, you get stronger mostly because your nerves call more fibres, sooner and faster. The muscle itself has hardly changed yet.",
        "Hard sets of few reps, clean technique, and enough rest to give full effort again.",
        "Seen in young men after 4 weeks with 3 workouts a week.",
        40.0, 2, 4, 12, 8, "hard sets of few reps",
    ),
    POWER(
        "Power plants", "More energy inside",
        "Deep in the cell, mitochondria turn food and oxygen into energy. The folds inside are where it happens. Training can add more of them, and more tiny blood vessels around the fibre, so you last longer.",
        "High reps, short rests and conditioning. More days a week helped more.",
        "Seen mostly with cycling and running. The first gains came fast, within 2 to 4 weeks.",
        2.0, 2, 6, 12, 9, "high reps or conditioning",
    ),
    ;

    /** "1 mm", "0.08 mm". */
    val size: String get() = when {
        micrometres >= 1000 -> "${(micrometres / 1000).toInt()} mm"
        else -> "0." + micrometres.toInt().toString().padStart(3, '0').trimEnd('0') + " mm"
    }
    val usually: String get() = "$from to $to weeks"
}

enum class InsideStage(val title: String) { START("Just starting"), UNDER_WAY("Usually under way"), WELL("Well trained for") }

/** One depth for one athlete. [trained]: weeks of the last [of] with two training days or more, both with the work this depth answers to. */
data class InsideLayer(val depth: InsideDepth, val stage: InsideStage, val trained: Int, val of: Int, /** Their own numbers in a sentence. */ val yours: String) {
    val title: String get() = if (stage == InsideStage.WELL) "${stage.title} $trained weeks" else stage.title
    /** 0 to 1, how rich the picture is. */
    val richness: Float get() = when (stage) { InsideStage.START -> 0.12f * min(1f, trained / 2f); InsideStage.UNDER_WAY -> 0.55f; InsideStage.WELL -> 1f }
}

/**
 * What the saved workouts of the last half year usually change inside a body. It reads the training log and compares it
 * with the averages of people in studies. It never measures the athlete, and the page must say so.
 */
object InsideBody {
    const val ESTIMATE = "An estimate from your saved workouts and from averages of people in studies. Nothing inside your body is measured, and every body has its own pace."
    private const val DAY = 86_400_000L
    /** Few enough reps in the best round to call the set hard, and enough to call it long. */
    private const val FEW = 8
    private const val MANY = 15

    fun of(a: Athlete, nowMillis: Long): List<InsideLayer> {
        val today = nowMillis / DAY
        val real = a.workouts.filter { !it.suspicious && it.atMillis in 1..nowMillis }
        // Weeks are the last seven days, the seven before, and so on. A week that was mostly a pause isn't held against anyone.
        val first = real.maxOfOrNull { (today - it.atMillis / DAY) / 7 }?.toInt()
        return InsideDepth.entries.map { d ->
            val days = real.filter { fits(it, d, a) }.map { it.atMillis / DAY }.toSet()
            val weeks = (0..min(first ?: -1, d.weeks - 1)).mapNotNull { w ->
                val week = (today - w * 7 - 6)..(today - w * 7)
                val good = week.count { it in days } >= 2
                if (!good && week.count { Pauses.covers(a, it) } >= 4) null else good
            }
            val n = weeks.count { it }
            val stage = if (n >= d.well) InsideStage.WELL else if (n >= d.from) InsideStage.UNDER_WAY else InsideStage.START
            InsideLayer(d, stage, n, weeks.size, words(d, n, weeks.size))
        }
    }

    private fun words(d: InsideDepth, n: Int, of: Int): String = when {
        of == 0 -> "Your own weeks will be counted here after your next workouts."
        n == 0 -> "No week with 2 days of ${d.work} yet. The first one starts the count."
        of == 1 -> "Your first week had 2 days or more of ${d.work}. A good start."
        else -> "$n of the last $of weeks had 2 days or more of ${d.work}."
    }

    /** Old records have no exercises: the kind of circuit answers for them. */
    private fun fits(w: WorkoutRecord, d: InsideDepth, a: Athlete): Boolean {
        val breath = w.mode != CircuitMode.STRENGTH
        if (w.items.isEmpty()) return w.completion > 0 && when (d) {
            InsideDepth.FIBRES -> true
            InsideDepth.TENDON, InsideDepth.NERVE -> w.mode != CircuitMode.ENDURANCE
            InsideDepth.POWER, InsideDepth.HEART -> breath
        }
        return w.items.any { log -> log.total > 0 && !Mobility.has(log.exerciseId) && fits(log, d, a, breath) }
    }

    private fun fits(log: ExerciseLog, d: InsideDepth, a: Athlete, breath: Boolean): Boolean {
        val e = ExerciseCatalog.find(log.exerciseId, a)
        val conditioning = e?.domain == Domain.ENDURANCE
        val reps = log.unit == MeasureUnit.REPS
        // 0 on records without rounds: then nobody knows how long a set was.
        val few = reps && log.bestRound in 1..FEW
        return when (d) {
            InsideDepth.HEART -> conditioning || breath
            InsideDepth.POWER -> conditioning || breath || reps && log.bestRound >= MANY
            InsideDepth.FIBRES -> !conditioning
            InsideDepth.NERVE -> !conditioning && (few || log.loadKg > 0 || e?.skill == true)
            InsideDepth.TENDON -> !conditioning && (few || log.loadKg > 0 || !reps && e?.domain != Domain.CORE)
        }
    }
}
