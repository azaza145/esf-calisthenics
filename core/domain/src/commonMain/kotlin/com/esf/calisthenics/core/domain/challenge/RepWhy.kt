package com.esf.calisthenics.core.domain.challenge

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One thing that was looked for in a rep. [value]: what the camera measured, in the unit of the fault (percent, degrees or
 * milliseconds), or null when it could not see it. [cost]: what it took off the mark, in tenths.
 */
data class RepCheck(val fault: Fault, val value: Int?, val cost: Int) {
    val seen: Boolean get() = value != null
}

/** Why a rep got its mark, in words: what was measured, what that costs, and how the points add up. */
object RepWhy {
    /** What is looked at, whatever came out. */
    fun title(f: Fault): String = when (f) {
        Fault.SHORT -> "How far you went"
        Fault.BENT_ARMS -> "Straight arms"
        Fault.SHALLOW -> "Depth"
        Fault.HIPS_LOW, Fault.HIPS_HIGH -> "Line of the hips"
        Fault.SWING -> "Swing"
        Fault.KICK -> "Still legs"
        Fault.DROP -> "Way down"
        Fault.UNEVEN -> "Left and right"
    }

    /** Degrees in steps of five, never on the good side of [limit] when they cost something. */
    private fun degrees(c: RepCheck, limit: Int, worse: Int): Int {
        val near = (c.value!! / 5.0).roundToInt() * 5
        return if (c.cost > 0 && (near - limit) * worse <= 0) limit + 5 * worse else near
    }

    /** What the camera saw. [longCm]: how far the longest rep went, when the height is known. */
    fun measured(c: RepCheck, longCm: Double? = null): String {
        val v = c.value ?: return if (c.fault == Fault.SHORT) "The first rep has nothing to be compared with." else "Not seen from where the phone stood, so it cost nothing."
        return when (c.fault) {
            Fault.SHORT -> if (v <= 0) "As far as your longest rep before it, or further." else "$v% shorter than your longest rep before it" +
                (longCm?.let { (it * v / 100).roundToInt() }?.takeIf { it >= 5 }?.let { ", about $it cm" }.orEmpty()) + "."
            Fault.BENT_ARMS -> "At their straightest, your arms were at about ${degrees(c, 155, -1)}°."
            Fault.SHALLOW -> "At the lowest point your knee was at about ${degrees(c, 110, 1)}°."
            Fault.HIPS_LOW -> if (v == 0) "Your hips were on the line from shoulders to feet." else "Your hips were $v% of your body length under the line from shoulders to feet."
            Fault.HIPS_HIGH -> if (v == 0) "Your hips were on the line from shoulders to feet." else "Your hips were $v% of your body length over the line from shoulders to feet."
            Fault.SWING -> "Your hips went to and fro by $v% of your body length."
            Fault.KICK -> "Your legs moved by about ${degrees(c, 40, 1)}°."
            Fault.DROP -> "You took ${seconds(v)} s to come down."
            Fault.UNEVEN -> if (v == 0) "Both shoulders went as far." else "Your ${if (v > 0) "left" else "right"} shoulder went ${abs(v)}% of your body length further."
        }
    }

    /** What is allowed, and what it can cost at most. The numbers of [RepJudge.mark]. */
    fun rule(f: Fault): String = when (f) {
        Fault.SHORT -> "Up to 12% shorter is normal and costs 0.4 at most. Then it costs more, up to 4.4 at 45%. From your fourth rep on, the second longest counts, in case the longest was a mistake of the camera."
        Fault.BENT_ARMS -> "Free from 155° on. The most, 2.5, at 115° or less."
        Fault.SHALLOW -> "Free down to 110° or deeper. The most, 2.0, at 140° or more."
        Fault.HIPS_LOW -> "Free up to 8%. The most, 2.5, at 18%."
        Fault.HIPS_HIGH -> "Free up to 8%. The most, 2.0, at 18%."
        Fault.SWING -> "Free up to 20%. The most, 2.0, at 45%."
        Fault.KICK -> "Free up to 40°. The most, 2.0, at 90°."
        Fault.DROP -> "Free from 0.45 s on. The most, 1.5, at 0.25 s or less."
        Fault.UNEVEN -> "Free up to 4%. The most, 1.5, at 10%."
    }

    private fun seconds(ms: Int): String = (ms / 10.0).roundToInt().let { "${it / 100}.${(it % 100).toString().padStart(2, '0')}" }

    /** Points taken off: "−1.4". */
    fun minus(tenths: Int): String = "−${tenths / 10}.${tenths % 10}"

    /** The dearest first, then what was fine, then what nobody could see. */
    fun sorted(checks: List<RepCheck>): List<RepCheck> = checks.sortedBy { if (it.cost > 0) -it.cost else if (it.seen) 1 else 2 }

    /** "10 − 1.4 − 0.9 = 7.7" */
    fun sum(note: Int, checks: List<RepCheck>): String {
        val costs = checks.map { it.cost }.filter { it > 0 }.sortedDescending()
        if (costs.isEmpty()) return "Nothing was taken off: 10 out of 10."
        return costs.joinToString("", "10", " = ${RepJudge.words(note)}") { " ${minus(it).replace("−", "− ")}" } + if (costs.sum() > 100 - note) ", the lowest mark there is" else ""
    }

    /** For the corner of the picture, so short that it hides nothing: "−1.4 hips". Null when nothing is worth a word. */
    fun brief(m: RepMark): String? = m.faults.firstOrNull()?.let {
        minus(m.lost.getValue(it)) + when (it) {
            Fault.SHORT -> " short"
            Fault.BENT_ARMS -> " arms"
            Fault.SHALLOW -> " depth"
            Fault.HIPS_LOW, Fault.HIPS_HIGH -> " hips"
            Fault.SWING -> " swing"
            Fault.KICK -> " legs"
            Fault.DROP -> " drop"
            Fault.UNEVEN -> " sides"
        }
    }

    private val LETTERS = mapOf(
        Fault.SHORT to 'S', Fault.BENT_ARMS to 'A', Fault.SHALLOW to 'D', Fault.HIPS_LOW to 'L', Fault.HIPS_HIGH to 'H',
        Fault.SWING to 'W', Fault.KICK to 'K', Fault.DROP to 'F', Fault.UNEVEN to 'U',
    )

    /** "S18:9 A:0 L3:0": the letter of the fault, what was measured, what it cost. */
    fun write(checks: List<RepCheck>): String = checks.joinToString(" ") { "${LETTERS.getValue(it.fault)}${it.value ?: ""}:${it.cost}" }

    /** Leaves out what it can't read, for instance from a newer version. */
    fun read(text: String): List<RepCheck> = text.split(" ").mapNotNull { part ->
        val f = LETTERS.entries.firstOrNull { it.value == part.firstOrNull() }?.key ?: return@mapNotNull null
        val (value, cost) = part.drop(1).split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
        RepCheck(f, value.toIntOrNull(), cost.toIntOrNull() ?: return@mapNotNull null)
    }
}
