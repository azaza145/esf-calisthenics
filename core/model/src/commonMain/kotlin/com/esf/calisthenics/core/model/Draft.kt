package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/**
 * What the athlete has entered but not finished yet, kept on disk (draft.json): phones short of memory close the app
 * within seconds of leaving it, and nobody should have to register or do a test twice.
 */
@Serializable
data class Draft(
    val signup: SignupDraft? = null,
    val verification: VerificationDraft? = null,
    /** How workouts are counted (a CountBy name), as chosen last time. */
    val countBy: String? = null,
    val flow: FlowDraft? = null,
)

/** A Free Flow training that is not saved as a workout yet: every set is written down as it is counted. */
@Serializable
data class FlowDraft(val startedAt: Long, val savedAt: Long, val sets: List<FlowEntry> = emptyList())

/** One set: what it was (a FlowMove name), reps or seconds, and how long it took. */
@Serializable
data class FlowEntry(val move: String, val count: Int, val seconds: Int, val form: SetForm? = null)

/** Registration, from the first letter of the name until the category is shown and the athlete exists. */
@Serializable
data class SignupDraft(
    val name: String = "",
    val prefs: AvatarPrefs? = null,
    val body: BodyProfile? = null,
    /** The welcome pages are done: go on with the test. */
    val testing: Boolean = false,
    /** Same meaning as on the test screen: 0 = intro, 1..7 = tests. */
    val step: Int = 0,
    val values: Map<AssessmentTest, Int> = emptyMap(),
    /** The quick questions instead of the test, once opened. */
    val quick: QuickAnswers? = null,
)

/** The live tests already done, in order. The one under way when the app closed is done again. */
@Serializable
data class VerificationDraft(
    val savedAt: Long,
    val tests: List<VerifiedTest>,
    val restUntil: Long,
) {
    fun resumable(now: Long): Boolean =
        now - savedAt in 0..OpenSession.KEEP_MS && tests.size in 1 until AssessmentTest.entries.size &&
            tests.map { it.test } == AssessmentTest.entries.take(tests.size)
}

/** [mode] and [flags] are the names of SensorMode and ReviewFlag. */
@Serializable
data class VerifiedTest(val test: AssessmentTest, val value: Double, val mode: String, val flags: List<String> = emptyList())
