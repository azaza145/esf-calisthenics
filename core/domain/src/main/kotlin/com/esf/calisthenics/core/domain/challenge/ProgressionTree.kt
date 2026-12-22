package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.MeasureUnit

/** The six foundational movement patterns. */
enum class MovementPattern(val title: String) {
    HORIZONTAL_PUSH("Horizontal push"),
    VERTICAL_PUSH("Vertical push"),
    HORIZONTAL_PULL("Horizontal pull"),
    VERTICAL_PULL("Vertical pull"),
    SQUAT("Squat"),
    CORE("Core"),
}

/**
 * One variation in a pattern. [factor] converts its reps (or seconds) into the baseline test's unit:
 * below the baseline a rep is worth less than one baseline rep, above it more.
 */
data class Progression(val name: String, val factor: Double)

/**
 * A branching progression tree for one pattern.
 *
 * How a test runs: start at the baseline (the assessment test's own movement).
 *  - Reach the cap with clean reps → step up and test the next, harder variation straight away.
 *  - 0 clean reps → step down and test the easier regression.
 *  - Anything in between ends the test.
 * The result is converted back to the baseline unit ("equivalent reps") so the existing
 * AssessmentEngine anchors, tiers and Elo stay exactly as they were.
 *
 * Equivalent of [reps] at level i:
 *  - below or at the baseline: reps × factor;
 *  - above the baseline: (equivalent at the cap of level i−1) + reps × factor.
 */
data class PatternTree(
    val pattern: MovementPattern,
    val levels: List<Progression>,
    val baseline: Int,
    val cap: Int,
    val unit: MeasureUnit,
    val test: AssessmentTest?,
) {
    fun equivalent(level: Int, reps: Double): Double {
        require(level in levels.indices)
        return if (level <= baseline) reps * levels[level].factor
        else equivalent(level - 1, cap.toDouble()) + reps * levels[level].factor
    }

    /** Running a test through the tree, one set at a time. */
    fun start(): TreeRun = TreeRun(this, baseline, emptyList())
}

sealed interface TreeStep {
    /** Test this level next. [up] is true when stepping up after reaching the cap. */
    data class Next(val run: TreeRun, val up: Boolean) : TreeStep

    /** The test is over: [equivalent] is in the baseline test's unit. */
    data class Done(val equivalent: Double, val level: Int, val sets: List<Pair<Int, Double>>) : TreeStep
}

data class TreeRun(val tree: PatternTree, val level: Int, val sets: List<Pair<Int, Double>>) {
    val progression: Progression get() = tree.levels[level]
    val tested: Set<Int> get() = sets.map { it.first }.toSet()

    /** Record a set of [reps] clean reps (or seconds) at the current level. */
    fun record(reps: Double): TreeStep {
        val all = sets + (level to reps)
        val atCap = reps >= tree.cap
        return when {
            atCap && level < tree.levels.lastIndex && (level + 1) !in tested ->
                TreeStep.Next(TreeRun(tree, level + 1, all), up = true)
            reps <= 0.0 && level > 0 && (level - 1) !in tested ->
                TreeStep.Next(TreeRun(tree, level - 1, all), up = false)
            else -> {
                // Best equivalent over every set: a 0 after stepping up keeps the cap reached below.
                val best = all.maxOf { (l, r) -> tree.equivalent(l, r) }
                val bestLevel = all.maxBy { (l, r) -> tree.equivalent(l, r) }.first
                TreeStep.Done(best, bestLevel, all)
            }
        }
    }

    /** The post-set form checklist said "No": log [reps] at the lower progression. */
    fun downgraded(reps: Double): Double =
        if (level > 0) tree.equivalent(level - 1, reps) else tree.equivalent(0, reps) * 0.5
}

object ProgressionTree {
    private fun pr(name: String, factor: Double) = Progression(name, factor)

    val trees: Map<MovementPattern, PatternTree> = listOf(
        PatternTree(
            MovementPattern.HORIZONTAL_PUSH,
            listOf(pr("Wall push-up", 0.15), pr("Incline push-up", 0.35), pr("Knee push-up", 0.55), pr("Push-up", 1.0),
                pr("Diamond push-up", 1.6), pr("Archer push-up (per side)", 2.4), pr("Pseudo-planche push-up", 3.2)),
            baseline = 3, cap = 15, unit = MeasureUnit.REPS, test = AssessmentTest.PUSH_UPS,
        ),
        PatternTree(
            MovementPattern.VERTICAL_PUSH,
            listOf(pr("Bench dip", 0.35), pr("Negative dip", 0.55), pr("Parallel-bar dip", 1.0), pr("Straight-bar dip", 1.4), pr("Ring dip", 1.8)),
            baseline = 2, cap = 12, unit = MeasureUnit.REPS, test = AssessmentTest.DIPS,
        ),
        PatternTree(
            MovementPattern.HORIZONTAL_PULL,
            listOf(pr("Incline row", 0.4), pr("Australian row", 1.0), pr("Archer row (per side)", 1.6), pr("One-arm row (per side)", 2.4), pr("Front-lever row", 3.2)),
            baseline = 1, cap = 15, unit = MeasureUnit.REPS, test = null,
        ),
        PatternTree(
            MovementPattern.VERTICAL_PULL,
            listOf(pr("Scapula pull-up", 0.15), pr("Negative pull-up", 0.35), pr("Pull-up", 1.0), pr("Chest-to-bar pull-up", 1.5),
                pr("Archer pull-up (per side)", 2.2), pr("One-arm negative (per side)", 3.0)),
            baseline = 2, cap = 12, unit = MeasureUnit.REPS, test = AssessmentTest.PULL_UPS,
        ),
        PatternTree(
            MovementPattern.SQUAT,
            listOf(pr("Split squat", 0.12), pr("Assisted pistol", 0.3), pr("Box pistol", 0.6), pr("Pistol squat", 1.0), pr("Shrimp squat", 1.5), pr("Dragon pistol", 2.0)),
            baseline = 3, cap = 8, unit = MeasureUnit.REPS, test = AssessmentTest.PISTOL_SQUATS,
        ),
        PatternTree(
            MovementPattern.CORE,
            listOf(pr("Foot-supported L-sit", 0.25), pr("Tuck L-sit", 0.5), pr("One-leg L-sit", 0.75), pr("L-sit", 1.0), pr("Straddle V-sit", 1.6)),
            baseline = 3, cap = 60, unit = MeasureUnit.SECONDS, test = AssessmentTest.L_SIT,
        ),
    ).associateBy { it.pattern }

    fun patternFor(test: AssessmentTest): MovementPattern? = when (test) {
        AssessmentTest.PUSH_UPS -> MovementPattern.HORIZONTAL_PUSH
        AssessmentTest.DIPS -> MovementPattern.VERTICAL_PUSH
        AssessmentTest.PULL_UPS -> MovementPattern.VERTICAL_PULL
        AssessmentTest.PISTOL_SQUATS -> MovementPattern.SQUAT
        AssessmentTest.L_SIT -> MovementPattern.CORE
        AssessmentTest.HOLLOW_HOLD, AssessmentTest.BURPEES_3MIN -> null
    }

    /** The tree a test is run through, or null for the two flat tests (hollow hold, burpees). */
    fun forTest(test: AssessmentTest): PatternTree? = patternFor(test)?.let { trees[it] }
}
