package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.skills.PathStep
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.ArcKind
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.TrainingArc
import kotlin.math.roundToInt

/** Something the athlete could train for. [best] comes from their own results; 0 only for a step they never did. */
data class ArcGoal(val kind: ArcKind, val ref: String, val title: String, val unit: MeasureUnit, val best: Int, /** For a skill: the steps still ahead. */ val steps: List<PathStep> = emptyList())

/** [sets]: rounds of the main move in this week's training. */
enum class ArcPhase(val title: String, val sets: Int) { START("Start", 4), BUILD("Build", 5), LIGHTER("Lighter", 3) }

/** One week. [from] and [to]: its first and last calendar day. [done]: days with a workout in it, up to today. */
data class ArcWeek(val number: Int, val phase: ArcPhase, val about: String, val from: Long, val to: Long, val planned: Int, val done: Int) {
    val full: Boolean get() = done >= planned
}

/** An arc on one day. [current]: index of the week under way, or the number of weeks once the day has come. [along]: 0 at the start, 1 on the day. */
data class ArcView(val arc: TrainingArc, val day: Long, val daysToGo: Int, val paused: Boolean, val weeks: List<ArcWeek>, val current: Int, val along: Float) {
    val dayIsHere: Boolean get() = !paused && daysToGo <= 0
    val week: ArcWeek? get() = weeks.getOrNull(current)
}

/**
 * The training arc: one goal, one day 4 to 8 weeks away, building weeks, one lighter week, then the day.
 *
 *  - The suggested target is modest by a fixed rule ([suggest]), and the athlete changes it as they like.
 *  - A pause for an injury or an illness moves the day by its length ([day]). The athlete can move it at any time, and a day
 *    that has gone by just stays open: nothing here is late or failed.
 *  - The lighter week has fewer sets and one training less. Proof that such weeks help is weak (docs/ANIME_STUDY.md), so the app
 *    only says that it leaves fresh legs and hands.
 *  - Any workout counts as a training. The one offered here is the skill's own path, or the main move of the test with two
 *    supporting ones, built like any self-made circuit: XP, never Elo.
 */
object TrainingArcs {
    val WEEKS = 4..8
    val PER_WEEK = 2..5
    const val XP = 150
    const val WHY_LENGTH = 140
    /** How far ahead the day can be moved. */
    const val MAX_AHEAD = 84L
    private const val HISTORY = 30

    /** What trains a test or a record: the main move, then supporting ones, each with variants from easy to hard. */
    private class Moves(val main: String, vararg val support: List<String>)

    private val push = listOf("incline_pushup", "pushup", "pseudo_planche_pushup")
    private val overhead = listOf("pushup", "pike_pushup", "wall_hspu")
    private val dips = listOf("bench_dip", "bar_dip")
    private val pull = listOf("australian_row", "pullup", "chest_to_bar")
    private val rows = listOf("australian_row", "ring_row")
    private val hang = listOf("lying_leg_raise", "hanging_leg_raise")
    private val hollow = listOf("dead_bug", "hollow_hold")
    private val legs = listOf("air_squat", "bulgarian_split_squat")

    private val tests: Map<AssessmentTest, Moves> = mapOf(
        AssessmentTest.PULL_UPS to Moves("pullup", rows, hang),
        AssessmentTest.DIPS to Moves("bar_dip", push, hollow),
        AssessmentTest.PUSH_UPS to Moves("pushup", dips, hollow),
        AssessmentTest.PISTOL_SQUATS to Moves("pistol_squat", legs, listOf("calf_raise", "single_leg_calf_raise")),
        AssessmentTest.L_SIT to Moves("l_sit", dips, hang),
        AssessmentTest.HOLLOW_HOLD to Moves("hollow_hold", listOf("plank"), hang),
        AssessmentTest.BURPEES_3MIN to Moves("burpee", legs, listOf("plank")),
    )

    /** Only records that are tried in a minute or in one go: the others can't be trained for in a few weeks. */
    private val records: Map<String, Moves> = mapOf(
        "pullups_1min" to Moves("pullup", rows, hang), "pushups_1min" to Moves("pushup", dips, hollow), "burpees_1min" to Moves("burpee", legs, listOf("plank")),
        "plank" to Moves("plank", push, hang), "pullups_consecutive" to Moves("pullup", rows, hang), "dips_consecutive" to Moves("bar_dip", push, hollow),
        "lsit" to Moves("l_sit", dips, hang), "muscleups_consecutive" to Moves("bar_muscle_up", pull, dips), "oap_consecutive" to Moves("one_arm_pullup", pull, hang),
        "front_lever" to Moves("front_lever", pull, hang), "human_flag" to Moves("human_flag", overhead, hang), "dragon_flag" to Moves("dragon_flag_hold", rows, hollow),
        "planche_parallettes" to Moves("full_planche", push, hollow), "maltese_parallettes" to Moves("maltese", push, hollow),
    )

    private fun moves(arc: TrainingArc): Moves = if (arc.kind == ArcKind.TEST) tests.getValue(AssessmentTest.valueOf(arc.ref)) else records.getValue(arc.ref)

    // What to train for

    /** Every result of the athlete on one goal, as day to value. */
    private fun results(a: Athlete, kind: ArcKind, ref: String, move: String?, loadKg: Double): List<Pair<Long, Int>> = buildList {
        fun workouts(id: String) = a.workouts.forEach { w ->
            // A set above the weight counts, a set below it doesn't. Without a weight to lift, any does.
            w.items.filter { it.exerciseId == id && it.loadKg >= loadKg && it.bestRound > 0 }.forEach { add(w.atMillis / DAY_MS to it.bestRound) }
        }
        fun performances(id: String) = a.performances.filter { it.recordId == id && it.value >= 1 }.forEach { add(it.atMillis / DAY_MS to it.value.toInt()) }
        fun test(t: AssessmentTest) = (listOfNotNull(a.assessment, a.verification) + a.verifications).filter { !it.estimated }.forEach { r ->
            r.scores.filter { it.test == t && it.raw >= 1 }.forEach { add(r.takenAtMillis / DAY_MS to it.raw.toInt()) }
        }
        when (kind) {
            ArcKind.TEST -> {
                val t = AssessmentTest.valueOf(ref)
                test(t)
                WorldRecords.forTest(t)?.let(::performances)
                // A round of burpees is not three minutes of them.
                if (t != AssessmentTest.BURPEES_3MIN) workouts(tests.getValue(t).main)
            }
            ArcKind.RECORD -> performances(ref)
            ArcKind.SKILL -> {
                move?.let { m -> workouts(m); AssessmentTest.entries.filter { it != AssessmentTest.BURPEES_3MIN && tests.getValue(it).main == m }.forEach(::test) }
                if (move == null || move == SkillPaths.goalMove(ref)) a.unlockedSkills.filter { it.skillId == ref }.forEach { add(it.atMillis / DAY_MS to it.value) }
            }
        }
    }

    /** What the athlete can choose from: tests and records with a result of theirs, then the open skills, the nearest first. */
    fun goals(a: Athlete, nowMillis: Long): List<ArcGoal> {
        val measured = tests.keys.mapNotNull { t -> results(a, ArcKind.TEST, t.name, null, 0.0).maxOfOrNull { it.second }?.let { ArcGoal(ArcKind.TEST, t.name, t.title, t.unit, it) } }
        val same = measured.mapNotNull { WorldRecords.forTest(AssessmentTest.valueOf(it.ref)) }
        val others = records.keys.filter { it !in same }.mapNotNull { id ->
            results(a, ArcKind.RECORD, id, null, 0.0).maxOfOrNull { it.second }?.let { best -> WorldRecords.byId(id).let { ArcGoal(ArcKind.RECORD, id, it.title, it.unit, best) } }
        }
        val skills = SkillCatalog.skills.filter { SkillPaths.goalMove(it.id) != null && SkillEngine.status(it, a) == SkillStatus.Available }
            .map { it to SkillPaths.of(a, it.id, nowMillis) }.sortedByDescending { it.second.progress }
            .mapNotNull { (s, path) ->
                val ahead = path.steps.filter { !it.done }.ifEmpty { listOf(path.steps.last()) }
                ArcGoal(ArcKind.SKILL, s.id, s.name, ahead.first().exercise.unit, ahead.first().best ?: 0, ahead)
            }
        return measured + others + skills
    }

    /** 2.5% more than [best] for each week, and at least 1 rep or 2 seconds. Our own rule, kept modest on purpose. */
    fun suggest(best: Int, unit: MeasureUnit, weeks: Int): Int = best + (best * 0.025 * weeks).roundToInt().coerceAtLeast(if (unit == MeasureUnit.SECONDS) 2 else 1)

    /** [step]: for a skill, the one of [ArcGoal.steps] to aim at. */
    fun begin(goal: ArcGoal, step: PathStep?, target: Int, weeks: Int, perWeek: Int, why: String, today: Long) = TrainingArc(
        goal.kind, goal.ref, start = if (step != null) step.best ?: 0 else goal.best, target = (step?.goal ?: target).coerceAtLeast(1), startDay = today, day = today + 7L * weeks.coerceIn(WEEKS),
        perWeek = perWeek.coerceIn(PER_WEEK), move = step?.exercise?.id, loadKg = step?.exercise?.loadKg ?: 0.0, why = why.trim().take(WHY_LENGTH),
    )

    // Words

    fun unit(arc: TrainingArc): MeasureUnit = when (arc.kind) {
        ArcKind.TEST -> AssessmentTest.valueOf(arc.ref).unit
        ArcKind.RECORD -> WorldRecords.byId(arc.ref).unit
        ArcKind.SKILL -> arc.move?.let(ExerciseCatalog::find)?.unit ?: SkillCatalog.byId(arc.ref).unit
    }

    /** What is counted on the day: "Max pull-ups", "Tuck front lever". */
    fun title(arc: TrainingArc): String = when (arc.kind) {
        ArcKind.TEST -> AssessmentTest.valueOf(arc.ref).title
        ArcKind.RECORD -> WorldRecords.byId(arc.ref).title
        ArcKind.SKILL -> (arc.move?.let(ExerciseCatalog::find)?.name ?: SkillCatalog.byId(arc.ref).name) + if (arc.loadKg > 0) ", ${GearFit.kg(arc.loadKg)}" else ""
    }

    /** The skill a step leads to, when the arc aims at a step on the way. */
    fun towards(arc: TrainingArc): String? = if (arc.kind == ArcKind.SKILL && arc.move != SkillPaths.goalMove(arc.ref)) SkillCatalog.byId(arc.ref).name else null

    /** With a space that never breaks a line. */
    fun amount(n: Int, unit: MeasureUnit): String = if (unit == MeasureUnit.SECONDS) "$n\u00A0s" else if (n == 1) "1\u00A0rep" else "$n\u00A0reps"

    // The days

    private fun paused(a: Athlete, day: Long, today: Long) = day < today && Pauses.covers(a, day)

    /** The day itself: as chosen, plus the days paused since then. */
    fun day(a: Athlete, arc: TrainingArc, today: Long): Long {
        var d = arc.setOn
        var left = arc.day - arc.setOn
        while (left > 0) { if (!paused(a, d, today)) left--; d++ }
        return d
    }

    fun move(arc: TrainingArc, to: Long, today: Long): TrainingArc = arc.copy(day = to.coerceIn(today, today + MAX_AHEAD), setOn = today)

    fun view(a: Athlete, arc: TrainingArc, today: Long): ArcView {
        val end = day(a, arc, today)
        // Only days without a pause make up the weeks.
        val days = (arc.startDay until end).filter { !paused(a, it, today) }
        val count = (days.size / 7.0).roundToInt().coerceAtLeast(1)
        fun weekOf(i: Int) = minOf(i / 7, count - 1)
        val trained = a.workouts.filter { !it.suspicious }.mapTo(mutableSetOf()) { it.atMillis / DAY_MS }
        val parts = days.withIndex().groupBy({ weekOf(it.index) }, { it.value })
        val weeks = List(count) { i ->
            val own = parts[i] ?: listOf(arc.startDay)
            val phase = when (i) { count - 1 -> ArcPhase.LIGHTER; 0 -> ArcPhase.START; else -> ArcPhase.BUILD }
            val usual = a.plans.lastOrNull { it.sinceDay <= own.first() }?.days?.size?.takeIf { it > 0 } ?: arc.perWeek
            ArcWeek(i + 1, phase, about(i, count), own.first(), own.last(), if (phase == ArcPhase.LIGHTER && usual > 2) usual - 1 else usual, own.count { it in trained })
        }
        val gone = days.count { it < today }
        return ArcView(
            arc, end, (end - today).toInt(), Pauses.current(a) != null, weeks,
            current = if (today >= end) count else weekOf(gone), along = if (days.isEmpty()) 1f else (gone.toFloat() / days.size).coerceIn(0f, 1f),
        )
    }

    private fun about(i: Int, count: Int): String = when {
        i == count - 1 -> "Fewer sets on purpose. It gives you fresh legs and hands for the day."
        i == 0 -> "${ArcPhase.START.sets} sets of your main move. Find the rhythm and stop each set with some left."
        i == count - 2 -> "The last full week: ${ArcPhase.BUILD.sets} sets, every one as clean as the first."
        i == 1 -> "One more set: ${ArcPhase.BUILD.sets} of your main move, with the full rest between them."
        i == count / 2 -> "Halfway. Look back at your first week, then do the same work a little cleaner."
        i % 2 == 0 -> "The quiet middle. Turning up is the whole job this week."
        else -> "Same sets, slower on the way down. Add a rep only if it stays clean."
    }

    // Training for it

    /** [note]: why today's training is not the main move itself. */
    data class Training(val circuit: Circuit, val note: String?)

    /** A training for the week under way. Null during a pause and once the day has come. */
    fun training(a: Athlete, v: ArcView, nowMillis: Long): Training? {
        val phase = v.week?.phase?.takeIf { !v.paused } ?: return null
        val (circuit, note) = if (v.arc.kind == ArcKind.SKILL) SkillPaths.of(a, v.arc.ref, nowMillis).let { it.workout to it.note } else testTraining(a, v.arc)
        val sets = CircuitBuilder.drafts(circuit).mapIndexed { i, b -> b.copy(rounds = if (i == 0) phase.sets else if (phase == ArcPhase.LIGHTER) 2 else 3) }
        return Training(CircuitBuilder.build(circuit.id, circuit.name, sets), note)
    }

    private fun testTraining(a: Athlete, arc: TrainingArc): Pair<Circuit, String?> {
        val plan = moves(arc)
        val gear = GearFit.of(a)
        val care = JointCare.of(a)
        val asked = exercise(plan.main)
        val quiet = if (BodyFit.lowImpact(a)) BodyFit.withoutJump(asked) ?: asked else asked
        val possible = gear.swap(quiet, a.tier)
        val main = care.swap(possible, a.tier)
        val note = when {
            main.id != possible.id -> "Going easy on your ${JointCare.words(a)}: this training works around it."
            possible.id != quiet.id -> "${asked.name} needs: ${gear.missingName(asked)}. This training builds the same strength with what you have."
            else -> null
        }
        // Three minutes of burpees are trained one minute at a time.
        val share = if (arc.ref == AssessmentTest.BURPEES_3MIN.name) 3 else 1
        val best = if (main.id == asked.id) (arc.start / share).coerceAtLeast(1) else ExerciseProgress.stats(a, main.id).overallBest
        val goal = GearFit.amount((arc.target / share).coerceAtLeast(1), asked, main)
        val taken = mutableSetOf(main.id)
        val support = plan.support.map { variants ->
            val x = variants.map(::exercise)
            val usual = x.lastOrNull { gear.can(it) && it.level <= a.tier && it.id !in taken } ?: gear.swap(x.first(), a.tier, taken)
            care.swap(usual, a.tier, taken).also { taken += it.id }
        }.filter { it.id != main.id }.distinctBy { it.id }
        val circuit = CircuitBuilder.build(
            "arc-${arc.ref}", "Arc: ${title(arc)}",
            listOf(
                BlockDraft("Main move, fresh and clean", BlockFormat.SETS, 5, 120, listOf(main to SkillPaths.target(main, best, goal))),
                BlockDraft("Strength that supports it", BlockFormat.SETS, 3, 90, support.map { it to SkillPaths.target(it, ExerciseProgress.stats(a, it.id).overallBest, if (it.unit == MeasureUnit.SECONDS) 30 else 12) }),
            ),
        )
        return circuit to note
    }

    private fun exercise(id: String): Exercise = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }

    // The day

    /** The best result the app has seen on the day or after it. Null: nothing yet, the athlete says it. */
    fun read(a: Athlete, arc: TrainingArc, today: Long): Int? {
        val from = minOf(day(a, arc, today), today)
        return results(a, arc.kind, arc.ref, arc.move, arc.loadKg).filter { it.first >= from }.maxOfOrNull { it.second }
    }

    data class Closed(val arc: TrainingArc, val xp: Int)

    /** [XP] whatever the result. Only after four weeks, or moving the day to today would be the fastest XP in the app. */
    fun close(a: Athlete, arc: TrainingArc, result: Int?, today: Long): Closed {
        val v = view(a, arc, today)
        val trained = a.workouts.filter { !it.suspicious && it.atMillis / DAY_MS in arc.startDay..today }.distinctBy { it.atMillis / DAY_MS }.size
        val done = arc.copy(result = result, closedOn = today, day = minOf(v.day, today), setOn = minOf(v.day, today), trainings = trained)
        return Closed(done, if (earns(a, arc, today)) XP else 0)
    }

    fun earns(a: Athlete, arc: TrainingArc, today: Long): Boolean =
        today - arc.startDay >= 7L * WEEKS.first && a.workouts.any { !it.suspicious && it.atMillis / DAY_MS in arc.startDay..today }

    fun remember(past: List<TrainingArc>, closed: TrainingArc): List<TrainingArc> = (listOf(closed) + past).take(HISTORY)

    fun words(arc: TrainingArc): String {
        val unit = unit(arc)
        val work = when (arc.trainings) { 0 -> "You kept a day for yourself."; 1 -> "One training led here."; else -> "${arc.trainings} days of training led here." }
        val r = arc.result ?: return "You came all the way to the day. A number can wait. $work"
        return when {
            r >= arc.target -> "You set a day, and on it you did what you came for. $work"
            arc.start == 0 && r > 0 -> "This stood at zero when you began. Now it says ${amount(r, unit)}. $work"
            r > arc.start -> "${amount(r - arc.start, unit)} more than the day you began. That is yours now. $work"
            r == arc.start -> "The same number as the day you began, and you came back to say it. $work"
            else -> "One day is only one day. Your best of ${amount(arc.start, unit)} is still yours. $work"
        }
    }

    /** One line for a tile. Null without an arc. */
    fun line(g: GrowthState, a: Athlete, today: Long): String? {
        val v = view(a, g.arc ?: return null, today)
        return when {
            v.paused -> "Paused. The day waits for you."
            v.daysToGo == 0 -> "Today is the day"
            v.daysToGo < 0 -> "Your day is open, whenever you are ready"
            else -> "Week ${v.current + 1} of ${v.weeks.size} · ${if (v.daysToGo == 1) "1 day" else "${v.daysToGo} days"} to go"
        }
    }
}
