package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.SetForm
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a fault is, for the three lights beside the picture. */
enum class BodyPart(val title: String) { ARMS("Arms"), BACK("Back"), LEGS("Legs") }

/** What a rep can lose points for. [cue]: what to do about it, short enough for a glance between two reps. */
enum class Fault(val title: String, val cue: String) {
    SHORT("Shorter than your longest reps", "Go all the way, every rep."),
    BENT_ARMS("Arms stayed bent", "Straighten your arms before the next rep."),
    SHALLOW("Not deep enough", "Go a little deeper."),
    HIPS_LOW("Hips hung down", "Squeeze your belly and your glutes."),
    HIPS_HIGH("Hips too high", "Lower your hips into one straight line."),
    SWING("Body swung", "Stop the swing before you pull."),
    KICK("Legs helped", "Keep your legs still."),
    DROP("Dropped instead of lowered", "Lower yourself slowly."),
    UNEVEN("One side went further", "Move both sides together."),
    ;
    /** What to call it when the camera could not look for it. */
    val unseen: String get() = when (this) {
        BENT_ARMS -> "straight arms"; SHALLOW -> "the bend of the knee"; UNEVEN -> "left against right"; HIPS_LOW, HIPS_HIGH -> "the line of the hips"
        else -> title.lowercase()
    }
    fun part(m: FlowMove): BodyPart = when (this) {
        BENT_ARMS, UNEVEN -> if (m == FlowMove.SQUAT) BodyPart.BACK else BodyPart.ARMS
        SHALLOW, KICK -> BodyPart.LEGS
        HIPS_LOW, HIPS_HIGH, SWING -> BodyPart.BACK
        SHORT, DROP -> when (m) {
            in LEGS -> BodyPart.LEGS
            in CORE -> BodyPart.BACK
            else -> BodyPart.ARMS
        }
    }
    internal companion object {
        val LEGS = setOf(FlowMove.SQUAT, FlowMove.PISTOL, FlowMove.LUNGE, FlowMove.JUMPING_JACK, FlowMove.KNEE_RAISE, FlowMove.LEG_RAISE)
        val CORE = setOf(FlowMove.SIT_UP, FlowMove.CRUNCH, FlowMove.GLUTE_BRIDGE)
    }
}

/** The mark of one rep. [note] and [lost] are in tenths: 86 is 8.6 out of 10. [checks]: everything that was looked for, also what was fine. */
class RepMark(val note: Int, val checks: List<RepCheck>) {
    val lost: Map<Fault, Int> = checks.filter { it.cost > 0 }.associate { it.fault to it.cost }
    /** The faults worth a word, the dearest first. */
    val faults: List<Fault> = lost.entries.filter { it.value >= RepJudge.WORTH_A_WORD }.sortedByDescending { it.value }.map { it.key }
}

/**
 * Marks every rep out of 10, as ANWAR asked on 29 December 2026. A rep starts at 10 and only loses points for something that
 * was seen, so every mark can be explained. What the camera could not see from where it stands costs nothing and is named by
 * [unseen]: a mark is never more certain than that. A rep is marked once, when it is done, and keeps its mark.
 */
object RepJudge {
    const val WORTH_A_WORD = 5
    private const val LOWEST = 10
    /** Real people's push-ups differ by up to 11% inside one set (docs/FREE_FLOW.md): that much is worth half a point at most. */
    private const val NORMAL = 0.12
    private val LOWERED = setOf(FlowMove.PUSH_UP, FlowMove.DIP, FlowMove.BENCH_DIP, FlowMove.HANDSTAND_PUSH_UP, FlowMove.PIKE_PUSH_UP, FlowMove.PULL_UP, FlowMove.CHIN_UP, FlowMove.ROW, FlowMove.SQUAT, FlowMove.PISTOL, FlowMove.LUNGE)
    private val DEEP = setOf(FlowMove.SQUAT, FlowMove.PISTOL, FlowMove.LUNGE)

    /** From [free] on it costs something, at [worst] and beyond it costs [most] points. */
    private fun cost(x: Double, free: Double, worst: Double, most: Double): Double = ((x - free) / (worst - free)).coerceIn(0.0, 1.0) * most

    /** The way that rep [i] is compared with: the second longest before it once there are enough, for the longest one can be a glitch. */
    private fun longest(depth: List<Double>, i: Int): Double? = depth.take(i).sortedDescending().let { it.getOrNull(if (it.size >= 3) 1 else 0) }

    /** The same for every rep, in centimetres. Nulls without a height. */
    fun longest(depth: List<Double>, heightCm: Int?): List<Double?> = depth.indices.map { i -> heightCm?.let { h -> longest(depth, i)?.let { it * metres(h) * 100 } } }

    /** The mark of rep [i], next to the ones before it. Null for a movement whose way isn't measured. */
    fun mark(m: FlowMove, reps: List<FlowRep>, i: Int): RepMark? {
        val r = reps[i]
        if (m.hold || r.depth <= 0) return null
        val checks = ArrayList<RepCheck>()
        fun check(f: Fault, value: Double?, points: Double = 0.0) { checks += RepCheck(f, value?.roundToInt(), (points * 10).roundToInt()) }

        val long = longest(reps.map { it.depth }, i)
        val short = long?.let { 1 - r.depth / it }
        check(Fault.SHORT, short?.let { it * 100 }, short?.let { cost(it, 0.0, NORMAL, 0.4) + cost(it, NORMAL, 0.45, 4.0) } ?: 0.0)
        val angles = r.joints?.let { JointRead.rep(m, it) }
        // One camera is easily 15 degrees off, so only a clear bend costs anything.
        if (JointRead.locks(m)) check(Fault.BENT_ARMS, angles?.second, angles?.second?.let { cost(it, 155.0, 115.0, 2.5) } ?: 0.0)
        if (m in DEEP) check(Fault.SHALLOW, angles?.first, angles?.first?.let { cost(it, 110.0, 140.0, 2.0) } ?: 0.0)
        if (m == FlowMove.PUSH_UP) r.sag.let {
            if (it != null && it < 0) check(Fault.HIPS_HIGH, -it * 100, cost(-it, 0.08, 0.18, 2.0))
            else check(Fault.HIPS_LOW, it?.let { it * 100 }, it?.let { cost(it, 0.08, 0.18, 2.5) } ?: 0.0)
        }
        r.swing?.let { check(Fault.SWING, it * 100, cost(it, 0.2, 0.45, 2.0)) }
        r.kick?.let { check(Fault.KICK, it, cost(it, 40.0, 90.0, 2.0)) }
        if (m in LOWERED) check(Fault.DROP, r.tempo?.downMs, r.tempo?.let { cost(-it.downMs, -450.0, -250.0, 1.5) } ?: 0.0)
        if (JointRead.comparesSides(m)) r.joints?.let { JointRead.leaned(m, it) }.let { check(Fault.UNEVEN, it?.let { it * 100 }, it?.let { cost(abs(it), 0.04, 0.10, 1.5) } ?: 0.0) }

        return RepMark((100 - checks.sumOf { it.cost }).coerceAtLeast(LOWEST), checks)
    }

    /** One mark for each rep, or none at all. */
    fun marks(s: FlowSet): List<RepMark> = s.reps.indices.map { mark(s.move, s.reps, it) ?: return emptyList() }

    fun lost(marks: List<RepMark>): Map<Fault, Int> = marks.flatMap { it.lost.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }

    /** What was looked for in less than half of the reps, because of the view. */
    fun unseen(s: FlowSet): List<Fault> {
        if (s.reps.isEmpty()) return emptyList()
        fun mostly(seen: (FlowRep) -> Boolean) = s.reps.count(seen) * 2 >= s.reps.size
        return buildList {
            if (JointRead.locks(s.move) && !mostly { r -> r.joints?.let { JointRead.rep(s.move, it) }?.second != null }) add(Fault.BENT_ARMS)
            if (s.move in DEEP && !mostly { r -> r.joints?.let { JointRead.rep(s.move, it) }?.first != null }) add(Fault.SHALLOW)
            if (s.move == FlowMove.PUSH_UP && !mostly { it.sag != null }) add(Fault.HIPS_LOW)
            if (JointRead.comparesSides(s.move) && !mostly { r -> r.joints?.let { JointRead.leaned(s.move, it) } != null }) add(Fault.UNEVEN)
        }
    }

    /** The average of the set in tenths, or null when it was not marked. */
    fun average(f: SetForm): Int? = f.notes.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    fun average(marks: List<RepMark>): Int? = marks.takeIf { it.isNotEmpty() }?.map { it.note }?.average()?.roundToInt()

    /** "8.6", the same in every language of the phone. */
    fun words(note: Int): String = if (note >= 100) "10" else "${note / 10}.${note % 10}"

    /** What cost the most over the whole set, if it was worth half a point in all for every three reps. */
    fun worst(f: SetForm): Fault? = f.lost.entries.filter { it.value * 3 >= WORTH_A_WORD * f.notes.size }.maxByOrNull { it.value }?.let { e -> Fault.entries.firstOrNull { it.name == e.key } }

    /** What to say after a rep. */
    fun advice(k: RepMark): String = k.faults.firstOrNull()?.cue ?: if (k.note >= 95) "Clean. The same again." else "Good. A little further."

    /** How much slower the body was lifted at the end than at its fastest near the start, in percent. Null: too few reps, or not measured. */
    fun slower(f: SetForm): Int? {
        if (f.lift.size < 5) return null
        val end = f.lift.takeLast(2).average()
        val top = f.lift.take(3).max()
        return ((1 - end / top) * 100).roundToInt().takeIf { it >= 0 }
    }

    /** Metres in one body length (shoulder, hip, knee, ankle) of someone [heightCm] tall: 78%, from the usual tables of body segments. */
    fun metres(heightCm: Int): Double = heightCm / 100.0 * 0.78
}
