package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.MeasureUnit

/**
 * The rules every test follows, wherever it is done (self-report, verification, workouts' test sets,
 * record attempts, duels, events). One table, so the app always says the same thing about what counts.
 */
enum class ChallengeType(val title: String) {
    DYNAMIC("Dynamic reps"),
    STRICT_PULL_DIP("Strict pull / dip"),
    ISOMETRIC("Isometric hold"),
    UNILATERAL("Single-side balance"),
    CONDITIONING("Conditioning"),
}

/** How the reps or the hold are measured. Every mode but [TAP] is measured by the phone itself. */
enum class SensorMode(val title: String, val howTo: String, val trusted: Boolean) {
    TAP("Tap to count", "Tap the big button once per clean rep.", false),
    TOUCH_TO_SCORE(
        "Touch-to-Score",
        "Phone flat on the floor under your face. A rep counts when your face reaches it on the beat. Hover is enough, no need to touch.",
        true,
    ),
    POCKET("Pocket motion", "Phone snug in a front pocket. It buzzes when it is ready, then beeps on every rep.", true),
    HOLD_TILT("Hold sensor", "Phone flat against your thigh or torso. The clock only runs while you hold the calibrated angle.", true),
    CAMERA("Camera verified", "Phone on the floor 2–3 m away, whole body in the frame. On-device pose tracking counts reps.", true),
}

/** Seconds down / pause at the bottom / up. 2-1-1 by default. */
data class Tempo(val down: Double = 2.0, val pause: Double = 1.0, val up: Double = 1.0) {
    val period: Double get() = down + pause + up
    val label: String get() = "${fmt(down)}-${fmt(pause)}-${fmt(up)}"
    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()
}

data class ChallengeRule(
    val type: ChallengeType,
    /** The three rules shown before every test. */
    val startPosition: String,
    val targetPoint: String,
    val noCount: String,
    val warmUp: String,
    /** Reps (or holds, for isometrics) done before the test to warm up and calibrate the sensor. */
    val warmUpCount: Int,
    /** Reps per test before stepping up to the harder variation (seconds for holds). Null: no cap. */
    val cap: Int?,
    /** Yes/no form questions after the set. Any "No" logs the attempt at the lower progression. */
    val checklist: List<String>,
    val tempo: Tempo?,
    val modes: List<SensorMode>,
    val restSeconds: Int,
    /** Two reps closer than this are a double tap, not two reps. */
    val minRepSeconds: Double,
    val perSide: Boolean = false,
    /** What the phone feels in a pocket, where [SensorMode.POCKET] is offered. */
    val pocket: PocketMove = PocketMove.PULL,
) {
    val rules: List<Pair<String, String>>
        get() = listOf("Start" to startPosition, "Counts when" to targetPoint, "No rep" to noCount)
    /** Where the phone goes for [SensorMode.POCKET]: with one leg at a time, the other pocket feels nothing. */
    val pocketPlace: String get() = if (perSide && pocket == PocketMove.LEG) "Phone snug in the front pocket of the leg that works." else "Phone snug in a front pocket."
    /** The phone-measured mode offered first (camera needs the pose model, so it is never the default). */
    val defaultMode: SensorMode get() = modes.first { it != SensorMode.CAMERA }
}

object ChallengeRules {
    /** Form breaks in a row that end a test. */
    const val FORM_BREAK_LIMIT = 2
    const val SAFETY =
        "Burning muscles and shaking near the end are normal. Sharp, pinching or shooting pain, or a joint clicking, is not: press Pain / stop, and test the easier variation next time."
    const val SCREEN_PROTECTOR = "Hover mode is the default: you don't need to touch the screen. If you do tap it, use a screen protector and wipe it after."

    private val REST_SAME_PATTERN = 120
    private val REST_NEW_PATTERN = 180

    /** The base rule for each type, from the design spec. Tests below only change the wording. */
    fun base(type: ChallengeType): ChallengeRule = when (type) {
        ChallengeType.DYNAMIC -> ChallengeRule(
            type, "Arms locked, body in one straight line", "Full lockout at the top and a 1 s pause at the bottom target",
            "Bouncing off the bottom, bending at the hips, or cutting the range to keep up with the beat",
            "3 slow reps at 2-1-1 tempo", 3, 15,
            listOf("Did you reach the full bottom target every rep?", "Did your body stay in one straight line?", "Did you lock out at the top every rep?"),
            // No pocket: a push-up turns the hips by 10 to 20° only, too little to count on.
            Tempo(), listOf(SensorMode.TOUCH_TO_SCORE, SensorMode.CAMERA, SensorMode.TAP), REST_SAME_PATTERN, 0.8,
        )
        ChallengeType.STRICT_PULL_DIP -> ChallengeRule(
            type, "Dead hang: elbows straight, shoulders active", "Chin clearly over the bar, then back to straight arms",
            "Kipping, swinging, leg kicks, or not straightening the elbows at the bottom",
            "15–20 s dead hang or top support, then 2 half-range primer reps", 2, 12,
            listOf("Did every rep start from straight arms?", "Did you finish every rep fully (chin over / full lockout)?", "Did you avoid swinging and kicking?"),
            null, listOf(SensorMode.POCKET, SensorMode.CAMERA, SensorMode.TAP), REST_NEW_PATTERN, 1.0,
        )
        ChallengeType.ISOMETRIC -> ChallengeRule(
            type, "Get into the exact position before starting", "The clock runs only while you hold the calibrated position",
            "Sagging hips, holding your breath to force seconds, or shifting your hands or feet",
            "2 practice holds of 5 s to lock in the angle", 2, 60,
            listOf("Did you hold the exact position the whole time?", "Did you keep breathing?"),
            null, listOf(SensorMode.HOLD_TILT, SensorMode.CAMERA, SensorMode.TAP), REST_NEW_PATTERN, 0.0,
        )
        ChallengeType.UNILATERAL -> ChallengeRule(
            type, "Stand on one leg (or one arm), hips square", "Controlled lowering to full depth and back up without help",
            "Collapsing into the bottom, pushing off the free limb, or only testing your stronger side",
            "2 slow assisted reps per side (doorframe, ring or bench)", 2, 8,
            listOf("Was every rep controlled, without collapsing at the bottom?", "Did your free limb stay off the floor?", "Did you test both sides?"),
            null, listOf(SensorMode.POCKET, SensorMode.CAMERA, SensorMode.TAP), REST_NEW_PATTERN, 1.2, perSide = true, pocket = PocketMove.LEG,
        )
        ChallengeType.CONDITIONING -> ChallengeRule(
            type, "Standing tall", "Chest touches the floor, then a jump with hands overhead",
            "Chest not reaching the floor, or no jump at the top",
            "5 easy reps", 5, null,
            listOf("Did your chest touch the floor every rep?", "Did you jump with hands overhead every rep?"),
            null, listOf(SensorMode.POCKET, SensorMode.CAMERA, SensorMode.TAP), REST_NEW_PATTERN, 1.5, pocket = PocketMove.BURPEE,
        )
    }

    fun typeFor(test: AssessmentTest): ChallengeType = when (test) {
        AssessmentTest.PULL_UPS, AssessmentTest.DIPS -> ChallengeType.STRICT_PULL_DIP
        AssessmentTest.PUSH_UPS -> ChallengeType.DYNAMIC
        AssessmentTest.PISTOL_SQUATS -> ChallengeType.UNILATERAL
        AssessmentTest.L_SIT, AssessmentTest.HOLLOW_HOLD -> ChallengeType.ISOMETRIC
        AssessmentTest.BURPEES_3MIN -> ChallengeType.CONDITIONING
    }

    /** The rule for one of the 7 assessment tests. */
    fun forTest(test: AssessmentTest): ChallengeRule {
        val b = base(typeFor(test))
        return when (test) {
            AssessmentTest.PUSH_UPS -> b.copy(targetPoint = "Chest (or face) reaches the phone on the floor, 1 s pause, full lockout at the top")
            AssessmentTest.DIPS -> b.copy(
                pocket = PocketMove.DIP,
                startPosition = "Top support on the bars, arms locked",
                targetPoint = "Shoulders just below the elbows, then full lockout at the top",
                noCount = "Half reps, kicking, or not locking out at the top",
                warmUp = "15–20 s top support hold, then 2 half-range primer reps",
                checklist = listOf("Did your shoulders go below your elbows every rep?", "Did you lock out at the top every rep?", "Did you avoid kicking?"),
            )
            AssessmentTest.L_SIT -> b.copy(startPosition = "Hands by your hips, arms locked, legs straight", targetPoint = "Legs straight and parallel to the floor; the clock stops when heels drop")
            // Hollow is an endurance hold: measured to failure, so no cap.
            AssessmentTest.HOLLOW_HOLD -> b.copy(
                startPosition = "On your back, lower back pressed into the floor", targetPoint = "Arms overhead, legs straight and low, lower back down",
                noCount = "Lower back lifting off the floor, or bending the knees", cap = null,
            )
            AssessmentTest.PISTOL_SQUATS -> b.copy(targetPoint = "Hip below the knee on one leg, heel down, back up with no support")
            AssessmentTest.BURPEES_3MIN -> b.copy(targetPoint = "Chest to the floor, then a jump with hands overhead. Max reps in 3:00")
            AssessmentTest.PULL_UPS -> b
        }
    }

    /** A rule for any other movement (skills, records, duels), from its unit and name. */
    fun forMovement(name: String, unit: MeasureUnit): ChallengeRule {
        val n = name.lowercase()
        val type = when {
            unit == MeasureUnit.SECONDS -> ChallengeType.ISOMETRIC
            listOf("pull", "chin", "dip", "muscle").any { it in n } -> ChallengeType.STRICT_PULL_DIP
            listOf("pistol", "one-arm", "one arm", "archer", "single").any { it in n } -> ChallengeType.UNILATERAL
            "burpee" in n -> ChallengeType.CONDITIONING
            else -> ChallengeType.DYNAMIC
        }
        // A dip starts and ends on straight arms on top, not at the bottom.
        val b = if (type == ChallengeType.STRICT_PULL_DIP && "dip" in n) forTest(AssessmentTest.DIPS) else base(type)
        return if ("muscle" in n) b.copy(
            targetPoint = "Pull over the bar into a dip, then press to straight arms on top",
            noCount = "Kipping, one elbow going over first, or not locking out on top",
            checklist = listOf("Did every rep start from straight arms?", "Did both elbows go over the bar together?", "Did you lock out on top every rep?"),
        ) else b
    }

    /** Rest before the next test: longer when the next test works a different pattern. */
    fun restBefore(next: AssessmentTest, previous: AssessmentTest?): Int =
        if (previous != null && ProgressionTree.patternFor(previous) == ProgressionTree.patternFor(next)) REST_SAME_PATTERN else REST_NEW_PATTERN
}
