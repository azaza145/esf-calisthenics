package com.esf.calisthenics.core.domain.body

import com.esf.calisthenics.core.domain.companion.Kairo
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.skills.SkillPath
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseLibrary
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.MovementMastery
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.BodyGoal
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.MuscleFocus
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Muscles that are trained together. [sets]: a good week, for a beginner. */
enum class Team(val title: String, val sets: Int, vararg val muscles: String) {
    CHEST("Chest", 5, "pec_middle", "pec_lower", "pec_upper"),
    FRONT_SHOULDERS("Front shoulders", 5, "delt_front"),
    SIDE_SHOULDERS("Side shoulders", 3, "delt_side"),
    BACK_SHOULDERS("Back shoulders", 4, "delt_rear", "infraspinatus", "teres_minor"),
    LATS("Lats", 5, "lats", "teres_major"),
    UPPER_BACK("Upper back", 5, "trap_middle", "trap_lower", "rhomboids"),
    BICEPS("Elbow benders", 4, "biceps_long", "biceps_short", "brachialis"),
    TRICEPS("Triceps", 5, "triceps_long", "triceps_lateral", "triceps_medial"),
    GRIP("Grip", 3, "finger_flexors", "deep_finger_flexors", "brachioradialis"),
    ABS("Abs", 5, "abs", "external_oblique", "internal_oblique", "transversus"),
    LOWER_BACK("Lower back", 3, "longissimus", "iliocostalis", "multifidus"),
    HIP_FLEXORS("Hip flexors", 3, "psoas", "iliacus", "rectus_femoris"),
    GLUTES("Glutes", 5, "glute_max", "glute_med"),
    FRONT_THIGHS("Front thighs", 5, "vastus_lateralis", "vastus_medialis", "vastus_intermedius"),
    HAMSTRINGS("Hamstrings", 4, "biceps_femoris_long", "semitendinosus", "semimembranosus"),
    CALVES("Calves", 4, "calf_inner", "calf_outer", "soleus"),
    ;

    companion object {
        fun of(muscle: String): Team? = entries.firstOrNull { muscle in it.muscles }
    }
}

enum class Ready(val title: String) { FRESH("Fresh"), RECOVERING("Recovering"), TIRED("Tired") }

/** What the log says about one muscle. */
data class MuscleState(
    val id: String,
    /** Sets of the last 7 days, helpers counted as half. */
    val week: Double,
    /** Sets a week over the last 28 days, or over the days since the first workout when that is less. */
    val usual: Double,
    /** 0 to 100, an estimate from the sets and the hours since. */
    val ready: Int,
    /** Days since it last worked as more than a stabiliser. Null: never in the log. */
    val idleDays: Int?,
    /** Hours until it can work hard again. 0: now. */
    val wait: Int = 0,
) {
    val state: Ready get() = if (ready >= 75) Ready.FRESH else if (ready >= 40) Ready.RECOVERING else Ready.TIRED
}

data class TeamState(val team: Team, val week: Double, val target: Double, val ready: Int) {
    val share: Double get() = (week / target).coerceIn(0.0, 1.0)
}

/** Two sides that should grow together. [lead] is above 0 when [first] is ahead, in sets of the last 28 days. */
data class Duel(val first: String, val second: String, val a: Double, val b: Double, val advice: String) {
    val lead: Double get() = a - b
    /** Share of the first side, 0..1. Even without any work. */
    val share: Float get() = if (a + b < 0.5) 0.5f else (a / (a + b)).toFloat()
    val even: Boolean get() = a + b < 4 || share in 0.38f..0.62f
}

/** The marks a chess player knows, for one exercise of a workout. */
enum class Mark(val sign: String, val title: String) {
    BRILLIANT("!!", "Brilliant"), GREAT("!", "Great move"), GOOD("✓", "Good move"), BOOK("▤", "First time"), INACCURACY("?!", "Inaccuracy"), MISTAKE("?", "Mistake"),
}

data class MarkedMove(val log: ExerciseLog, val mark: Mark, val why: String)

data class GameReview(val workout: WorkoutRecord, val moves: List<MarkedMove>, /** How much of what was asked was done, 0..100. Null when nothing was asked. */ val accuracy: Int?)

/** One move worth playing next. [gain]: how many points the week's position wins with it. */
data class BestMove(val exercise: Exercise, val sets: Int, val amount: Int, val restSeconds: Int, val gain: Int, val main: List<String>, val why: String)

/** What comes after an exercise: the [goal] of one round that opens the [next] one. [ready]: the athlete already reached it. */
data class Follow(val goal: Int, val unit: MeasureUnit, val next: Exercise?, val ready: Boolean) {
    val words: String get() {
        val n = "$goal ${if (unit == MeasureUnit.SECONDS) "seconds" else if (goal == 1) "rep" else "reps"}"
        return when {
            next == null && ready -> "You have $n in one round. Make it harder: lower more slowly, or rest less."
            next == null -> "Then: $n in one round, and after that slower or with less rest."
            ready -> "You have $n in one round. Next step: ${next.name}."
            else -> "Then: $n in one round opens ${next.name}."
        }
    }
}

/** An exercise that hasn't moved for [sessions] workouts. */
data class Stuck(val exercise: Exercise, val best: Int, val sessions: Int, val advice: String)

data class Analysis(
    /** 0..100: how much of a good week every part of the body already had. */
    val position: Int,
    val muscles: Map<String, MuscleState>,
    val teams: List<TeamState>,
    val duels: List<Duel>,
    val moves: List<BestMove>,
    val reviews: List<GameReview>,
    val stuck: List<Stuck>,
    val path: SkillPath?,
    /** Workouts the analysis could read. */
    val games: Int,
    val headline: String,
    /** Muscles the athlete chose that are still too tired for the plan, soonest first. */
    val waiting: List<MuscleState> = emptyList(),
) {
    /** What needs work most: the weakest teams that are ready for it. */
    val weakest: List<TeamState> get() = teams.filter { it.share < 0.7 }.sortedBy { it.share }
}

/**
 * Reads the training log the way a chess engine reads a game: what was played, how good it was, how the position stands
 * and the best moves from here. Every number comes from the athlete's own log and a rule written down here. The muscles are
 * an estimate from the exercises (see [MuscleWork]), and the rules are ours unless docs/MUSCLES.md names a study.
 */
object NextMove {
    const val NAME = "Next Move"
    private const val HOUR = 3_600_000L
    /** Hard sets that empty a muscle completely, and the hours in which half of it comes back. */
    private const val EMPTY = 7.0
    private const val HALF_BACK_H = 24.0
    /** How far a muscle must be back, in percent, before it can do the main work again. */
    const val WORKS_FROM = 45

    private class Done(val id: String, val x: Exercise?, val at: Long, val sets: Double)

    /** A round far from the athlete's best, or a round of conditioning, does half the work of a hard one. */
    private fun sets(log: ExerciseLog, best: Int, x: Exercise?): Double {
        if (log.total <= 0) return 0.0
        val rounds = (log.total.toDouble() / log.bestRound.coerceAtLeast(1)).roundToInt().coerceIn(1, 20)
        val hard = log.loadKg > 0 || log.bestRound >= best * 0.5
        return rounds * (if (hard) 1.0 else 0.5) * (if (x?.domain == Domain.ENDURANCE) 0.5 else 1.0)
    }

    private fun library(a: Athlete, log: ExerciseLog): Exercise? = ExerciseCatalog.find(log.exerciseId, a)

    private fun load(id: String, x: Exercise?): Map<String, Double> = MuscleWork.of(id).ifEmpty { x?.let(MuscleWork::of).orEmpty() }

    private fun done(a: Athlete, now: Long): List<Done> {
        val best = HashMap<String, Int>()
        val out = ArrayList<Done>()
        for (w in a.workouts.filter { !it.suspicious && it.atMillis <= now }.sortedBy { it.atMillis }) for (log in w.items) {
            val top = maxOf(best[log.exerciseId] ?: 0, log.bestRound)
            best[log.exerciseId] = top
            val x = library(a, log)
            out += Done(log.exerciseId, x, w.atMillis, sets(log, top, x))
        }
        // A level test is one all-out set of each exercise.
        for (v in a.verifications) for (s in v.scores) if (s.raw > 0 && v.takenAtMillis <= now) {
            val id = testMove(s.test)
            out += Done(id, ExerciseCatalog.find(id), v.takenAtMillis, 1.0)
        }
        return out
    }

    internal fun testMove(t: AssessmentTest): String = when (t) {
        AssessmentTest.PULL_UPS -> "pullup"
        AssessmentTest.DIPS -> "bar_dip"
        AssessmentTest.PUSH_UPS -> "pushup"
        AssessmentTest.PISTOL_SQUATS -> "pistol_squat"
        AssessmentTest.L_SIT -> "l_sit"
        AssessmentTest.HOLLOW_HOLD -> "hollow_hold"
        AssessmentTest.BURPEES_3MIN -> "burpee"
    }

    fun muscles(a: Athlete, now: Long): Map<String, MuscleState> = states(done(a, now), now)

    private fun states(done: List<Done>, now: Long): Map<String, MuscleState> {
        val first = done.minOfOrNull { it.at }
        val weeks = if (first == null) 1.0 else ((now - first) / (7.0 * DAY_MS)).coerceIn(1.0, 4.0)
        val week = HashMap<String, Double>(); val month = HashMap<String, Double>(); val tired = HashMap<String, Double>(); val last = HashMap<String, Long>()
        for (d in done) {
            val ago = now - d.at
            for ((m, share) in load(d.id, d.x)) {
                val s = d.sets * share
                if (ago < 7 * DAY_MS) week[m] = (week[m] ?: 0.0) + s
                if (ago < 28 * DAY_MS) month[m] = (month[m] ?: 0.0) + s
                if (ago < 10 * DAY_MS) tired[m] = (tired[m] ?: 0.0) + s * 0.5.pow(ago.toDouble() / HOUR / HALF_BACK_H)
                if (share >= MuscleWork.HELPER) last[m] = maxOf(last[m] ?: 0L, d.at)
            }
        }
        return Anatomy.all.filter { it.trains }.associate { m ->
            m.id to MuscleState(
                m.id, week[m.id] ?: 0.0, (month[m.id] ?: 0.0) / weeks,
                (100 * (1 - (tired[m.id] ?: 0.0) / EMPTY)).roundToInt().coerceIn(0, 100),
                last[m.id]?.let { ((now - it) / DAY_MS).toInt() },
                (HALF_BACK_H * ln((tired[m.id] ?: 0.0).coerceAtLeast(1e-6) / (EMPTY * (1 - WORKS_FROM / 100.0))) / ln(2.0)).let { ceil(it).toInt().coerceAtLeast(0) },
            )
        }
    }

    /** Sets a week worth reaching: a beginner grows from few, an advanced athlete needs more. */
    fun target(t: Team, tier: Tier): Double = t.sets * (1 + 0.4 * tier.ordinal)

    private fun teams(m: Map<String, MuscleState>, tier: Tier): List<TeamState> = Team.entries.map { t ->
        val s = t.muscles.mapNotNull { m[it] }
        TeamState(t, s.maxOf { it.week }, target(t, tier), s.minOf { it.ready })
    }

    private fun position(teams: List<TeamState>): Double = 100 * teams.sumOf { it.share * it.team.sets } / teams.sumOf { it.team.sets }

    private fun duels(m: Map<String, MuscleState>): List<Duel> {
        fun sum(vararg t: Team) = t.sumOf { x -> x.muscles.maxOf { m[it]?.usual ?: 0.0 } } / t.size * 4
        return listOf(
            Duel("Push", "Pull", sum(Team.CHEST, Team.TRICEPS), sum(Team.LATS, Team.UPPER_BACK), "Shoulders like pulling at least as much as pushing."),
            Duel("Front shoulders", "Back shoulders", sum(Team.FRONT_SHOULDERS), sum(Team.BACK_SHOULDERS), "Rows with wide elbows bring the back shoulders forward."),
            Duel("Front thighs", "Hamstrings", sum(Team.FRONT_THIGHS), sum(Team.HAMSTRINGS), "Squats alone leave the hamstrings behind. Add bridges and nordic curls."),
            Duel("Abs", "Lower back", sum(Team.ABS), sum(Team.LOWER_BACK), "Arch holds and bridges balance all the abs work."),
            Duel("Upper body", "Legs", sum(Team.CHEST, Team.LATS, Team.FRONT_SHOULDERS, Team.UPPER_BACK), sum(Team.FRONT_THIGHS, Team.GLUTES, Team.HAMSTRINGS, Team.CALVES), "Legs carry the jumps, the pistols and your health for life."),
        )
    }

    /** One workout with its marks. */
    fun review(a: Athlete, w: WorkoutRecord): GameReview {
        val before = a.workouts.filter { it.atMillis < w.atMillis && !it.suspicious }
        val rested = states(done(a.copy(workouts = before, verifications = a.verifications.filter { it.takenAtMillis < w.atMillis }), w.atMillis - 1), w.atMillis)
        val moves = w.items.map { log ->
            val old = before.flatMap { it.items }.filter { it.exerciseId == log.exerciseId }
            val best = old.maxOfOrNull { it.bestRound } ?: 0
            val kg = old.maxOfOrNull { it.loadKg } ?: 0.0
            val x = library(a, log)
            val worn = load(log.exerciseId, x).filterValues { it == MuscleWork.MAIN }.keys.mapNotNull { rested[it] }.filter { it.ready < 35 }.minByOrNull { it.ready }
            val share = if (log.target > 0) log.total.toDouble() / log.target else 1.0
            val unit = if (log.unit == MeasureUnit.SECONDS) " s" else ""
            val (mark, why) = when {
                log.total <= 0 -> Mark.MISTAKE to "Skipped. An easier version would have kept the work."
                old.isEmpty() -> Mark.BOOK to "Your first time: ${log.bestRound}$unit is now the number to beat."
                log.loadKg > kg && log.bestRound > 0 -> Mark.BRILLIANT to "The heaviest so far: ${GearFit.kg(log.loadKg)}."
                log.bestRound > best && log.loadKg >= kg -> Mark.BRILLIANT to "New best round: ${log.bestRound}$unit, before it was $best$unit."
                share < 0.75 -> Mark.MISTAKE to "${log.total} of ${log.target}$unit. " + (worn?.let { "Your ${name(it.id)} had not recovered." } ?: "Start lower or rest longer, and finish every round.")
                share < 1.0 -> Mark.INACCURACY to "${log.target - log.total}$unit short of the target."
                worn != null -> Mark.INACCURACY to "Done, but your ${name(worn.id)} had not recovered yet (about ${worn.ready}%)."
                log.total > old.maxByOrNull { it.total }!!.total -> Mark.GREAT to "The most you ever did in one workout: ${log.total}$unit."
                else -> Mark.GOOD to "All of the target done."
            }
            MarkedMove(log, mark, why)
        }
        val asked = w.items.filter { it.target > 0 && !w.custom }
        return GameReview(w, moves, if (asked.isEmpty()) null else (100 * asked.sumOf { (it.total.toDouble() / it.target).coerceAtMost(1.0) } / asked.size).roundToInt())
    }

    private fun name(muscle: String): String = Anatomy.of(muscle).name.lowercase()

    private fun stuck(a: Athlete): List<Stuck> = a.workouts.filter { !it.suspicious }.flatMap { w -> w.items.map { it.exerciseId } }.distinct().mapNotNull { id ->
        val x = ExerciseCatalog.find(id, a) ?: return@mapNotNull null
        val logs = a.workouts.sortedBy { it.atMillis }.flatMap { w -> w.items.filter { it.exerciseId == id } }
        if (logs.size < 4 || x.domain == Domain.ENDURANCE) return@mapNotNull null
        val best = logs.maxOf { it.bestRound }
        val since = logs.size - 1 - logs.indexOfFirst { it.bestRound == best && it.loadKg == logs.maxOf { l -> l.loadKg } }.let { if (it < 0) logs.indexOfFirst { l -> l.bestRound == best } else it }
        if (since < 3) return@mapNotNull null
        val harder = x.domain != Domain.CORE && best >= MovementMastery.goal(x)
        Stuck(
            x, best, since,
            when {
                harder -> "You have this one. Move to a harder version instead of more reps."
                x.unit == MeasureUnit.SECONDS -> "Do more short holds: 6 times half of your best, with full rest."
                else -> "Two weeks of more sets with fewer reps, then test again. Rest 3 minutes between them."
            },
        )
    }.sortedByDescending { it.sessions }

    /** Sets and rest for a goal. [share]: how much of the athlete's best round, [fresh]: how much of the usual goal for a move never done. */
    private class Dose(val sets: Int, val share: Double, val fresh: Double, val rest: Int)

    private fun dose(g: BodyGoal) = when (g) {
        BodyGoal.STRONGER -> Dose(4, 0.7, 0.6, 150)
        BodyGoal.BIGGER -> Dose(3, 0.85, 0.75, 90)
        BodyGoal.LONGER -> Dose(3, 0.65, 0.9, 45)
        BodyGoal.CONTROL -> Dose(3, 0.4, 0.35, 60)
    }

    /** The exercises everybody knows. They come first when they do the job as well as a rarer one. */
    private val classics: Set<String> = ExerciseLibrary.all.map { it.id }.toSet() + setOf(
        "diamond_pushup", "decline_pushup", "pike_pushup", "wall_hspu", "one_arm_pushup", "wide_pullup", "scapula_pullup", "front_lever_row", "one_arm_pullup",
        "lunge", "reverse_lunge", "step_up", "cossack_squat", "glute_bridge", "single_leg_glute_bridge", "assisted_pistol", "nordic_curl", "calf_raise", "single_leg_calf_raise",
        "lying_leg_raise", "hanging_leg_raise", "side_plank", "superman_hold", "arch_hold", "freestanding_hspu",
    )

    /** What a park and a room have, for an athlete who hasn't said what they train with. */
    private val usualPlaces = setOf(Equipment.NONE, Equipment.BAR, Equipment.DIP_BARS, Equipment.BENCH, Equipment.WALL)

    /** The harder a move for its level, the better it fits "stronger". */
    private fun fitsGoal(x: Exercise, g: BodyGoal, tier: Tier): Double {
        val below = tier.ordinal - x.level.ordinal
        return when (g) {
            BodyGoal.STRONGER -> 1.0 - 0.25 * below
            BodyGoal.BIGGER -> 1.0 - 0.15 * abs(below)
            BodyGoal.LONGER, BodyGoal.CONTROL -> 0.75 + 0.12 * below.coerceAtMost(2)
        }
    }

    private fun candidates(a: Athlete, g: BodyGoal): List<Exercise> {
        val gear = GearFit.of(a); val care = JointCare.of(a); val quiet = BodyFit.lowImpact(a)
        return ExerciseCatalog.builtIn.filter { x ->
            x.level <= a.tier && x.domain != Domain.ENDURANCE && gear.can(x) && care.easy(x) && !(quiet && BodyFit.jumps(x.id)) &&
                // Five seconds down is for strength and control, not for many reps.
                !(g == BodyGoal.LONGER && "negative" in x.id) &&
                // A static skill or a weight has its own path. Here: moves anybody of the level can repeat.
                !x.skill && !x.weighted && (gear.gear != null || (x.alsoNeeds + x.equipment).all { it in usualPlaces }) && (SkillPaths.best(a, x.id) != null || practised.none { it in x.id })
        }
    }

    /** Moves that need their technique first: proposed only to those who have done them. */
    private val practised = listOf("muscle_up", "swing", "pullup_360", "bar_kip", "alley", "gienger", "flip", "circle", "cartwheel", "handstand_", "clap", "skin_the_cat", "rope_climb", "german")

    private fun bestMoves(a: Athlete, f: MuscleFocus, teams: List<TeamState>, m: Map<String, MuscleState>): List<BestMove> {
        val d = dose(f.goal)
        val now = position(teams)
        // The muscles of the skill they train for: those that carry it, and its helpers.
        val skill = f.skill?.let { SkillPaths.goalMove(it) }?.let { MuscleWork.of(it) }.orEmpty()
        val carry = skill.filterValues { it == MuscleWork.MAIN }.keys
        val taken = HashSet<Team>()
        val served = HashSet<String>()
        val out = ArrayList<BestMove>()
        val all = candidates(a, f.goal)
        // Some muscles only ever help: for them the best an exercise can do is good enough.
        val top = f.muscles.associateWith { c -> all.maxOfOrNull { MuscleWork.of(it)[c] ?: 0.0 } ?: 0.0 }.filterValues { it >= MuscleWork.HELPER }
        // The week as it would stand after the moves already chosen.
        var week = m
        repeat(3) {
            val before = teams(week, a.tier)
            val pick = all.filter { x -> out.none { it.exercise.id == x.id } }.mapNotNull { x ->
                val load = MuscleWork.of(x)
                val main = load.filterValues { it == MuscleWork.MAIN }.keys
                if (main.isEmpty() || main.any { (week[it]?.ready ?: 100) < WORKS_FROM }) return@mapNotNull null
                val after = after(week, load, d.sets)
                val gain = position(teams(after, a.tier)) - position(before)
                // The muscles they chose come first, then those of their skill, then what the week still misses.
                val focus = top.count { (c, best) -> (load[c] ?: 0.0) >= best && c !in served } * 40.0 +
                    main.count { it in carry } * 3.0 + load.count { (it.key in carry && it.key !in main) || (it.key in skill && it.key !in carry && it.value >= MuscleWork.HELPER) } * 0.5
                val known = SkillPaths.best(a, x.id) != null
                val new = main.mapNotNull { Team.of(it) }.count { it !in taken }
                val classic = if (x.id in classics) 4 else 0
                // A set of a hold trains one position only.
                val still = if (x.unit == MeasureUnit.SECONDS && f.goal != BodyGoal.CONTROL && x.domain != Domain.CORE) 0.75 else 1.0
                val score = (gain * still + focus + new + classic) * fitsGoal(x, f.goal, a.tier) + if (known) 1.0 else 0.0
                Triple(x, score, gain)
            }.maxWithOrNull(compareBy({ it.second }, { it.first.level }, { -ExerciseCatalog.builtIn.indexOf(it.first) })) ?: return out
            val x = pick.first
            val load = MuscleWork.of(x)
            val main = load.filterValues { it == MuscleWork.MAIN }.keys
            week = after(week, load, d.sets)
            main.mapNotNullTo(taken) { Team.of(it) }
            val chosen = top.keys.filter { (load[it] ?: 0.0) >= top.getValue(it) && it !in served }
            served += chosen
            out += BestMove(x, d.sets, amount(a, x, d), d.rest, (position(teams(week, a.tier)) - position(before)).roundToInt(), (main + chosen).toList(), why(main, chosen.firstOrNull(), before, m, carry))
        }
        check(now >= 0)
        return out
    }

    /**
     * Up to three moves that all work [muscle], as different from each other as possible. Empty when nothing the athlete can
     * do now works it as more than a stabiliser.
     */
    fun forMuscle(a: Athlete, muscle: String, f: MuscleFocus, now: Long): List<BestMove> {
        val m = muscles(a, now)
        val d = dose(f.goal)
        val before = teams(m, a.tier)
        val able = candidates(a, f.goal).associateWith { MuscleWork.of(it) }.filterValues { (it[muscle] ?: 0.0) >= MuscleWork.HELPER }
        val out = ArrayList<BestMove>()
        repeat(3) {
            val x = able.keys.filter { x -> out.none { it.exercise.id == x.id } }.maxByOrNull { x ->
                val load = able.getValue(x)
                val same = out.maxOfOrNull { o -> MuscleWork.alike(load, MuscleWork.of(o.exercise)) } ?: 0.0
                load.getValue(muscle) * 2 + fitsGoal(x, f.goal, a.tier) - same * 1.5 + (if (x.id in classics) 0.4 else 0.0) + if (SkillPaths.best(a, x.id) != null) 0.3 else 0.0
            } ?: return out
            val load = able.getValue(x)
            val main = load.filterValues { it == MuscleWork.MAIN }.keys
            // The chosen muscle first: the workout names its blocks after it.
            val named = listOf(muscle) + (main - muscle)
            out += BestMove(
                x, d.sets, amount(a, x, d), d.rest, (position(teams(after(m, load, d.sets), a.tier)) - position(before)).roundToInt(), named,
                if (muscle in main) "Your ${name(muscle)} ${if (Anatomy.of(muscle).name.endsWith("s")) "do" else "does"} most of the work." else "Your ${name(muscle)} ${if (Anatomy.of(muscle).name.endsWith("s")) "help" else "helps"} here.",
            )
        }
        return out
    }

    /** How much of a good week a muscle had, 0..1. A muscle outside the teams needs little: 3 sets for a beginner. */
    fun share(s: MuscleState, tier: Tier): Double = (s.week / (Team.of(s.id)?.let { target(it, tier) } ?: (3 * (1 + 0.4 * tier.ordinal)))).coerceIn(0.0, 1.0)

    private fun after(week: Map<String, MuscleState>, load: Map<String, Double>, sets: Int): Map<String, MuscleState> = week.mapValues { (id, s) ->
        load[id]?.let { s.copy(week = s.week + it * sets, ready = (s.ready - 100 * it * sets / EMPTY).roundToInt().coerceAtLeast(0)) } ?: s
    }

    private fun amount(a: Athlete, x: Exercise, d: Dose): Int {
        val best = SkillPaths.best(a, x.id)
        val reps = if (best != null) best * d.share else MovementMastery.goal(x) * d.fresh
        return if (x.unit == MeasureUnit.SECONDS) ((reps / 5).roundToInt() * 5).coerceIn(5, 90) else reps.roundToInt().coerceIn(1, if ("negative" in x.id) 5 else 40)
    }

    private fun why(main: Collection<String>, focus: String?, teams: List<TeamState>, m: Map<String, MuscleState>, wanted: Set<String>): String {
        val low = teams.filter { t -> t.team.muscles.any { it in main } }.minByOrNull { it.share }
        val idle = main.mapNotNull { m[it] }.filter { (it.idleDays ?: 99) >= 6 }.maxByOrNull { it.idleDays ?: 99 }
        return when {
            focus != null -> "You chose your ${name(focus)}, and ${if (Anatomy.of(focus).name.endsWith("s")) "they are" else "it is"} ready."
            idle != null -> if (idle.idleDays == null) "Your ${name(idle.id)} never worked in your log so far." else "Your ${name(idle.id)} rested for ${idle.idleDays} days."
            low != null && low.share < 0.6 -> "${low.team.title}: ${half(low.week)} of ${half(low.target)} sets this week."
            main.any { it in wanted } -> "It builds the skill you chose."
            else -> "Everything it needs is fresh."
        }
    }

    /** 3, 3.5, 4: nobody counts quarters of a set. */
    fun half(x: Double): String = ((x * 2).roundToInt() / 2.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }

    fun analyse(a: Athlete, f: MuscleFocus, now: Long): Analysis {
        val m = muscles(a, now)
        val teams = teams(m, a.tier)
        val duels = duels(m)
        val played = a.workouts.filter { !it.suspicious && it.items.isNotEmpty() }.sortedByDescending { it.atMillis }
        val moves = bestMoves(a, f, teams, m)
        val path = f.skill?.let { SkillPaths.of(a, it, now) }
        val behind = duels.filterNot { it.even }.maxByOrNull { abs(it.share - 0.5f) }
        val headline = when {
            played.isEmpty() -> "Finish one workout and the analysis starts."
            m.values.count { it.state == Ready.TIRED } >= 25 -> "Most of your body is still recovering. A light day wins more than a hard one."
            behind != null -> (if (behind.lead > 0) behind.first to behind.second else behind.second to behind.first).let { (ahead, back) -> "$ahead ${if (ahead.endsWith("s")) "are" else "is"} ahead. The next win is on the other side: ${back.lowercase()}." }
            else -> teams.filter { it.share < 0.5 }.maxByOrNull { it.ready }?.let { "Your position is even. ${it.team.title} still ${if (it.team.title.endsWith("s")) "have" else "has"} room this week." } ?: "A strong week everywhere. Keep it steady."
        }
        return Analysis(position(teams).roundToInt(), m, teams, duels, moves, played.take(5).map { review(a, it) }, stuck(a), path, played.size, headline, f.muscles.mapNotNull { m[it] }.filter { it.wait > 0 }.sortedBy { it.wait })
    }

    /**
     * The step after [x]: the next exercise of its ladder in the circuits, else the most similar one a level higher. Only what the athlete
     * can do with their equipment and their joints.
     */
    fun follow(a: Athlete, x: Exercise): Follow {
        val goal = MovementMastery.goal(x)
        val ladder = ExerciseLibrary.progressions.values.firstNotNullOfOrNull { l -> l.indexOfFirst { it.id == x.id }.takeIf { it >= 0 }?.let { l.getOrNull(it + 1) } }
            ?.let { ExerciseCatalog.find(it.id) }?.takeIf { GearFit.of(a).can(it) && JointCare.of(a).easy(it) && !(BodyFit.lowImpact(a) && BodyFit.jumps(it.id)) }
        return Follow(goal, x.unit, ladder ?: Kairo.neighbour(a, x, harder = true), (SkillPaths.best(a, x.id) ?: 0) >= goal)
    }

    /** The best moves as a workout. Like every workout an athlete chooses, it gives XP and never Elo. */
    fun line(moves: List<BestMove>): Circuit = CircuitBuilder.build(
        "next-move", NAME,
        moves.map { BlockDraft(Anatomy.of(it.main.first()).name, BlockFormat.SETS, it.sets, it.restSeconds, listOf(it.exercise to it.amount)) },
    )
}
