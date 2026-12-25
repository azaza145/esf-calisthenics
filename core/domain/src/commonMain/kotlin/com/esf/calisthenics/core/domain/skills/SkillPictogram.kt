package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.domain.training.MoveGuides
/**
 * Side-view silhouettes of each skill, drawn in a 100×100 box (y grows downward).
 * The figure is a set of tapered limbs plus a head; props are the bar, pole, wall or floor.
 * Pure data, so the UI can draw it as a crisp vector at any size.
 */
data class PictoPoint(val x: Float, val y: Float)

/** A tapered capsule from [a] (width [wa]) to [b] (width [wb]). */
data class PictoLimb(val a: PictoPoint, val b: PictoPoint, val wa: Float, val wb: Float)

/** A straight piece of equipment (bar, pole, wall, floor) of thickness [width]. */
data class PictoProp(val a: PictoPoint, val b: PictoPoint, val width: Float)

data class Pictogram(
    val head: PictoPoint,
    val headRadius: Float,
    val limbs: List<PictoLimb>,
    val props: List<PictoProp>,
) {
    /** Every point the drawing uses, for bounds checks. */
    val points: List<PictoPoint>
        get() = listOf(head) + limbs.flatMap { listOf(it.a, it.b) } + props.flatMap { listOf(it.a, it.b) }
}

object SkillPictograms {
    internal fun p(x: Number, y: Number) = PictoPoint(x.toFloat(), y.toFloat())
    private fun mid(a: PictoPoint, b: PictoPoint) = PictoPoint((a.x + b.x) / 2, (a.y + b.y) / 2)

    internal fun floor(y: Number = 92) = PictoProp(p(6, y), p(94, y), 2.6f)
    internal fun bar(y: Number, x0: Number = 22, x1: Number = 78) = PictoProp(p(x0, y), p(x1, y), 2.6f)
    internal fun pole(x: Number) = PictoProp(p(x, 4), p(x, 96), 3.2f)
    internal fun wall(x: Number) = PictoProp(p(x, 4), p(x, 92), 3.2f)

    /**
     * One athlete. [arms] and [legs] list the joints after the shoulder / hip:
     * `listOf(hand)` is a straight limb, `listOf(elbow, hand)` a bent one.
     */
    internal fun figure(
        head: PictoPoint,
        shoulder: PictoPoint,
        hip: PictoPoint,
        arms: List<List<PictoPoint>>,
        legs: List<List<PictoPoint>>,
        props: List<PictoProp>,
    ): Pictogram {
        val limbs = mutableListOf<PictoLimb>()
        limbs += PictoLimb(shoulder, head, 8f, 7f) // neck
        limbs += PictoLimb(shoulder, hip, 18f, 14.5f) // torso
        arms.forEach { a ->
            val (elbow, hand) = if (a.size == 1) mid(shoulder, a[0]) to a[0] else a[0] to a[1]
            limbs += PictoLimb(shoulder, elbow, 9f, 7f)
            limbs += PictoLimb(elbow, hand, 7f, 5.2f)
        }
        legs.forEach { l ->
            val (knee, foot) = if (l.size == 1) mid(hip, l[0]) to l[0] else l[0] to l[1]
            limbs += PictoLimb(hip, knee, 12.5f, 8.8f)
            limbs += PictoLimb(knee, foot, 8.6f, 5.4f)
        }
        return Pictogram(head, 8.4f, limbs, props)
    }

    private val byId: Map<String, Pictogram> = mapOf(
        // Knees on the triceps, hips high, head forward.
        "crow" to figure(
            head = p(70, 68), shoulder = p(58, 61), hip = p(37, 50),
            arms = listOf(listOf(p(55, 75), p(52, 90))),
            legs = listOf(listOf(p(54, 66), p(38, 70))),
            props = listOf(floor()),
        ),
        // Chest to the wall, straight line, feet touching.
        "wall_handstand" to figure(
            head = p(58, 77), shoulder = p(52, 67), hip = p(60, 37),
            arms = listOf(listOf(p(50, 90))),
            legs = listOf(listOf(p(67, 7))),
            props = listOf(floor(), wall(72)),
        ),
        // Upright torso, legs straight out at hip height.
        "lsit_20" to figure(
            head = p(46, 42), shoulder = p(45, 55), hip = p(48, 79),
            arms = listOf(listOf(p(44, 90))),
            legs = listOf(listOf(p(86, 77))),
            props = listOf(floor()),
        ),
        // Deep single-leg squat, free leg straight ahead, arms forward.
        "pistol" to figure(
            head = p(58, 37), shoulder = p(50, 48), hip = p(38, 72),
            arms = listOf(listOf(p(78, 54))),
            legs = listOf(listOf(p(56, 68), p(44, 90)), listOf(p(84, 76))),
            props = listOf(floor()),
        ),
        // Support position above the bar.
        "muscle_up" to figure(
            head = p(50, 27), shoulder = p(48, 39), hip = p(54, 66),
            arms = listOf(listOf(p(50, 58))),
            legs = listOf(listOf(p(55, 80), p(53, 94))),
            props = listOf(bar(59)),
        ),
        // Vertical, stacked over the hands.
        "freestanding_handstand" to figure(
            head = p(56, 77), shoulder = p(50, 67), hip = p(50, 37),
            arms = listOf(listOf(p(50, 90))),
            legs = listOf(listOf(p(50, 7))),
            props = listOf(floor()),
        ),
        // Body horizontal off a vertical pole: top arm pulls, bottom arm pushes.
        "human_flag" to figure(
            head = p(36, 32), shoulder = p(34, 44), hip = p(62, 44),
            arms = listOf(listOf(p(19, 30)), listOf(p(19, 58))),
            legs = listOf(listOf(p(94, 44))),
            props = listOf(pole(17)),
        ),
        // Hanging under the bar face down, arms behind.
        "back_lever" to figure(
            head = p(26, 50), shoulder = p(38, 50), hip = p(64, 50),
            arms = listOf(listOf(p(48, 30))),
            legs = listOf(listOf(p(94, 50))),
            props = listOf(bar(28)),
        ),
        // Hanging under the bar face up, straight arms in front.
        "front_lever" to figure(
            head = p(24, 47), shoulder = p(36, 52), hip = p(62, 52),
            arms = listOf(listOf(p(32, 30))),
            legs = listOf(listOf(p(94, 52))),
            props = listOf(bar(28, 12, 60)),
        ),
        // Floating over the hands, legs apart.
        "straddle_planche" to figure(
            head = p(22, 62), shoulder = p(34, 66), hip = p(60, 64),
            arms = listOf(listOf(p(42, 90))),
            legs = listOf(listOf(p(90, 52)), listOf(p(90, 74))),
            props = listOf(floor()),
        ),
        // Chin over the bar on one arm, the other relaxed.
        "one_arm_pullup" to figure(
            head = p(57, 23), shoulder = p(48, 33), hip = p(50, 62),
            arms = listOf(listOf(p(38, 22), p(48, 10)), listOf(p(54, 47), p(56, 59))),
            legs = listOf(listOf(p(51, 78), p(50, 94))),
            props = listOf(bar(10, 28, 72)),
        ),
        // Straight body parallel to the floor, legs together.
        "full_planche" to figure(
            head = p(22, 62), shoulder = p(34, 66), hip = p(60, 65),
            arms = listOf(listOf(p(42, 90))),
            legs = listOf(listOf(p(94, 63))),
            props = listOf(floor()),
        ),
        // Planche with the body almost at hand height.
        "maltese" to figure(
            head = p(20, 78), shoulder = p(32, 80), hip = p(58, 80),
            arms = listOf(listOf(p(40, 90))),
            legs = listOf(listOf(p(94, 79))),
            props = listOf(floor()),
        ),
    )

    /** Its own silhouette, or the clearest moment of the exercise with the same id. */
    fun forSkill(id: String): Pictogram? = byId[id] ?: MoveGuides.of(id)?.frames?.let { f -> if (f.size == 4 && f[0] == f[1]) f.last() else f[f.size / 2] }

    val ids: Set<String> get() = byId.keys
}
