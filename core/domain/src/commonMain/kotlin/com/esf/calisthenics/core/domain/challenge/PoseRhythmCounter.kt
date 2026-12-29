package com.esf.calisthenics.core.domain.challenge

/**
 * The camera on any movement that comes back, whatever it is called: a [RhythmCounter] fed with where every joint is, seen from the hips.
 * It counts, and it does not judge: how deep or how straight a rep was needs the rules of [PoseRepCounter], which exist for a few movements only.
 *
 * [perCycle]: legs or sides that take turns make one cycle out of two reps.
 */
class PoseRhythmCounter(private val perCycle: Int = 1) {
    private val rhythm = RhythmCounter(STEP_MS)
    private var last: FloatArray? = null
    private var readAt = 0L
    /** What the last reading found. */
    var found: Rhythm? = null; private set
    var lastPose: Long? = null; private set

    private val sure: Rhythm? get() = found?.takeIf { it.cycles >= LEAST_CYCLES && it.size >= LEAST_SIZE && it.likeness >= RhythmTrust.LEAST }
    val reps: Int get() = (sure?.cycles ?: 0) * perCycle
    val events: List<RepEvent> get() = sure?.events(perCycle).orEmpty()
    val trust: CountTrust get() = RhythmTrust.of(sure)

    /** One picture, in proportion ([PoseMath.inProportion]). */
    fun feed(lm: List<Landmark>, t: Long) {
        val hips = HIPS.filter { lm[it].visibility > SEEN }
        // The hips are what everything is measured from. Without them the picture says nothing.
        if (hips.isEmpty()) return
        val x = hips.sumOf { lm[it].x } / hips.size
        val y = hips.sumOf { lm[it].y } / hips.size
        val length = FlowFrame.length(lm)
        if (length > 0) lengths += length
        val before = last
        val now = FloatArray(2 * JOINTS.size + 2)
        JOINTS.forEachIndexed { k, j ->
            val seen = lm[j].visibility > SEEN
            // A joint out of sight stays where it was: to jump away and back would look like a rep.
            now[2 * k] = if (seen) (lm[j].x - x).toFloat() else before?.get(2 * k) ?: 0f
            now[2 * k + 1] = if (seen) (lm[j].y - y).toFloat() else before?.get(2 * k + 1) ?: 0f
        }
        now[2 * JOINTS.size] = x.toFloat(); now[2 * JOINTS.size + 1] = y.toFloat()
        last = now; lastPose = t
        rhythm.feed(now, t)
    }

    private val lengths = ArrayList<Double>()

    /** Work for another thread, now and then: null when it is too early for it. Give what it finds to [take]. */
    fun work(t: Long): (() -> Rhythm?)? {
        if (t - readAt < READ_MS) return null
        readAt = t
        return whole()
    }

    /** The same for the end of the set, at any time. */
    fun whole(): () -> Rhythm? {
        val solve = rhythm.reading()
        val body = lengths.takeIf { it.isNotEmpty() }?.sorted()?.let { it[(it.size * 0.8).toInt().coerceAtMost(it.size - 1)] } ?: 1.0
        return { solve()?.let { Rhythm(it.cycles, it.periodMs, it.likeness, it.size / body, it.peaksMs) } }
    }

    fun take(r: Rhythm?) { found = r }

    private companion object {
        val HIPS = listOf(PoseIndex.L_HIP, PoseIndex.R_HIP)
        val JOINTS = listOf(
            PoseIndex.L_SHOULDER, PoseIndex.R_SHOULDER, PoseIndex.L_ELBOW, PoseIndex.R_ELBOW, PoseIndex.L_WRIST, PoseIndex.R_WRIST,
            PoseIndex.L_HIP, PoseIndex.R_HIP, PoseIndex.L_KNEE, PoseIndex.R_KNEE, PoseIndex.L_ANKLE, PoseIndex.R_ANKLE,
        )
        const val STEP_MS = 40L
        const val READ_MS = 1_000L
        const val SEEN = 0.4
        const val LEAST_CYCLES = 2
        /** Body lengths. Standing about moves less, or never twice in the same way. */
        const val LEAST_SIZE = 0.05
    }
}

/** How far a number can be believed. Said with every count, because a wrong number that looks certain is worse than none. */
enum class CountTrust(val note: String?) {
    /** Every rep was felt or seen by itself and held against a rule. */
    JUDGED(null),
    /** Counted by its rhythm. On recordings of real people nine sets in ten were right within one rep. */
    CLOSE("counted by rhythm, give or take 1"),
    /** The reps were too unlike each other. */
    CHECK("not sure, please check the number"),
}

internal object RhythmTrust {
    /** Below this nothing is said at all. Real sets are above 0.6 for the camera; resting and walking stay under 0.5. */
    const val LEAST = 0.3
    private const val CLOSE = 0.5
    fun of(r: Rhythm?) = if (r != null && r.likeness >= CLOSE) CountTrust.CLOSE else CountTrust.CHECK
}

/** The reps of a rhythm, each at its own moment. The second rep of a cycle lies half way to the next one. */
internal fun Rhythm.events(perCycle: Int): List<RepEvent> = peaksMs.flatMap { at ->
    (0 until perCycle).map { RepEvent(at + it * periodMs / perCycle, BeatGrade.GOOD, true) }
}
