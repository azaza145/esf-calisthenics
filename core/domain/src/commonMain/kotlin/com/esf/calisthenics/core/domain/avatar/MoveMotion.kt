package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.PictoProp
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.training.MoveGuide
import com.esf.calisthenics.core.domain.training.MoveGuides
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Equipment of a move in 3D, in metres. */
sealed interface MoveProp {
    /** A round bar, post or plate. [soft]: a strap, rope, towel or band. */
    data class Tube(val a: V3, val b: V3, val radius: Float, val soft: Boolean = false) : MoveProp
    /** A bench, box or wall. */
    data class Slab(val center: V3, val size: V3) : MoveProp
}

/**
 * Turns the drawn guide of an exercise ([MoveGuides]) into the movement of a real human skeleton.
 *
 * The drawing says where the trunk leans, how the limbs bend and what holds the body up. The skeleton keeps its own
 * proportions: hands and feet that carry weight stay exactly where they are (the elbows and knees are solved for that),
 * palms lie on the floor or close around the bar, and the trunk is placed from whatever supports it.
 *
 * Everything is in the model's own metres, floor at y = 0. A side view looks along −z: x is the picture's x.
 */
class MoveMotion private constructor(
    private val poser: HumanPoser,
    private val guide: MoveGuide,
    private val how: How,
    private val scales: Map<String, Pair<Float, Float>>,
) {
    /** One moment: local joint transforms, and how far the whole model is moved. */
    class Frame(val local: List<FloatArray>, val offset: V3, val world: List<FloatArray>)

    private enum class View { SIDE, FRONT, ARCHER_PUSHUP }

    /** What the drawing can't say. */
    private data class How(
        /** Distance between the hands, compared with the shoulders. */
        val hands: Float = 1.15f,
        val feet: Float = 1f,
        /** The chest faces the other way than when someone facing right is simply tipped over. */
        val flip: Boolean = false,
        /** Fingers turned outward, in degrees. */
        val out: Float = 0f,
        val palmsToFace: Boolean = false,
        /** How far the elbows open to the sides, 0 (along the body) to 1. */
        val flare: Float = 0.45f,
        /** Whole body turned around the vertical while in the air, in degrees. */
        val turn: Int = 0,
        /** Frames between which the turn happens. */
        val turnFrom: Float = 0f,
        val turnTo: Float = 0f,
        /** The drawn bar is a line, but the hands close around a bar that runs away from the viewer. */
        val barAcross: Boolean = false,
        val pole: Boolean = false,
        val solid: Boolean = false,
        val fists: Boolean = false,
        val rings: Boolean = false,
        /** Legs drawn one above the other are really apart to the sides. */
        val straddle: Boolean = false,
        /** The body rolls over the floor: it travels, then comes back the same way. */
        val rolls: Boolean = false,
        /** How much farther the bench stands than drawn, for real arms. */
        val bench: Float = 0f,
        /** How far the weight stays under or over the hands that carry it. 0: the body swings. */
        val balance: Float = 1f,
        /** Hips tucked under and upper back rounded, in radians, whatever the arms do. Negative: the back is arched. */
        val hollow: Float = 0f,
        /** The hands hold the edges of a narrow bench. */
        val grasp: Boolean = false,
        /** What moves with the athlete. */
        val gear: Gear? = null,
        /** Distance between the hands in each drawn position, for the left and the right hand, when it changes. */
        val wide: List<Pair<Float, Float>> = emptyList(),
        /** Distance between the feet in each drawn position, when it changes. */
        val feetWide: List<Float> = emptyList(),
        /** How far the chest is turned to the left in each drawn position, in degrees. */
        val twist: List<Float> = emptyList(),
        /** How far the front of the feet is lifted in each drawn position, in degrees. */
        val toes: List<Float> = emptyList(),
        /** Legs that point at the viewer. */
        val legsForward: Boolean = false,
        /** The hands close around a towel or rope that hangs down. */
        val rope: Boolean = false,
        /** Arms that stay straight while they open and close. */
        val locked: Boolean = false,
        /** What stands around the athlete and isn't in the drawing. */
        val around: Around? = null,
        /** How far the free body has turned about its own middle in each drawn position, in degrees: around the vertical, or [screw]: around its spine. */
        val spin: List<Float> = emptyList(),
        val screw: Boolean = false,
        /** From this drawn position on, the athlete faces the other way: it is drawn as seen from the other side of the bar. The loop runs twice, once on each side. */
        val swapFrom: Int = -1,
        /** The pole lies behind the neck, on the shoulder, and both arms are bent. */
        val poleAtNeck: Boolean = false,
    )

    private enum class Around { TABLE, BOX, WALL_BARS, WALL_BEHIND }

    private class Limb(val mid: PictoPoint, val end: PictoPoint)
    private class Figure(val neck: PictoPoint, val hip: PictoPoint, val arms: List<Limb>, val legs: List<Limb>)

    private enum class Hold { NONE, FLOOR, BAR, RAIL, POLE, ROPE }

    private val names = poser.names
    private val rest = poser.rest()
    private fun ix(n: String) = poser.indexOf(n)
    private fun at(w: List<FloatArray>, n: String) = Mat4.translation(w[ix(n)])
    private val children = ix("ball_l").let { names.indices.groupBy { i -> poser.parents[i] } }

    private val upperArm = (at(rest, "lowerarm_l") - at(rest, "upperarm_l")).length()
    private val foreArm = (at(rest, "hand_l") - at(rest, "lowerarm_l")).length()
    private val thigh = (at(rest, "calf_l") - at(rest, "thigh_l")).length()
    private val shin = (at(rest, "foot_l") - at(rest, "calf_l")).length()
    private val footLength = (at(rest, "ball_l") - at(rest, "foot_l")).length()
    private val ankleHeight = at(rest, "foot_l").y
    private val palm = (at(rest, "middle_01_l") - at(rest, "hand_l")).length()
    private val shoulderHalf = abs(at(rest, "upperarm_l").x - at(rest, "upperarm_r").x) / 2
    private val hipHalf = abs(at(rest, "thigh_l").x - at(rest, "thigh_r").x) / 2
    private val trunk = ((at(rest, "upperarm_l") + at(rest, "upperarm_r")) * 0.5f - (at(rest, "thigh_l") + at(rest, "thigh_r")) * 0.5f).length()

    /** Archer push-up: height of the shoulders over straight, wide arms, and length of the body from there to the ankles. */
    private val archerTop = 0.035f + (upperArm + foreArm).let { sqrt(it * it * 0.94f - shoulderHalf * shoulderHalf * 1.2f) }
    private val archerBody = trunk + thigh + shin
    private val ground: Float = guide.frames.firstNotNullOfOrNull { f -> f.props.firstOrNull(::isFloor)?.let { it.a.y - 1f } } ?: 91f
    private val figures = guide.frames.map(::read)
    private val view = when {
        guide.view.contains("above") -> View.ARCHER_PUSHUP
        guide.view.contains("front") || how.pole -> View.FRONT
        else -> View.SIDE
    }
    /** Metres per unit of the drawing. Some tall scenes are drawn smaller. */
    private val unit: Float = run {
        val drawn = figures.map { hypot(it.neck.x - it.hip.x, it.neck.y - it.hip.y) }.average().toFloat()
        val shrunk = if (drawn < 25f) drawn / 28f else 1f
        (trunk + thigh + shin) / 62f / shrunk
    }

    private val holds: List<List<Hold>> = guide.frames.mapIndexed { i, pic -> figures[i].arms.map { holdOf(it.end, pic) } }
    private val stands: List<List<Boolean>> = guide.frames.mapIndexed { i, pic -> figures[i].legs.map { standsOn(it.end, pic) } }

    /** Where each hand and foot is drawn in each position. One that stays down keeps its place, however shakily it is drawn. */
    private val handsAt: List<List<Float>> = settled(holds.map { l -> l.map { it == Hold.FLOOR } }) { i, k -> figures[i].arms[k].end }
    private val feetAt: List<List<Float>> = settled(stands) { i, k -> figures[i].legs[k].end }

    private fun settled(down: List<List<Boolean>>, drawn: (Int, Int) -> PictoPoint): List<List<Float>> {
        val n = down.size
        val out = List(n) { i -> MutableList(down[i].size) { k -> drawn(i, k).x } }
        if (how.rolls) return out
        down[0].indices.forEach { k ->
            fun same(i: Int, j: Int) = down[i][k] && down[j][k] && abs(drawn(i, k).y - drawn(j, k).y) < 4f && abs(drawn(i, k).x - drawn(j, k).x) * unit < STEP
            // Start where the limb arrives, so that a stay that runs over the end of the loop is one stay.
            val start = (0 until n).firstOrNull { !same((it + n - 1) % n, it) } ?: 0
            var stay = mutableListOf(start)
            fun settle() { val x = stay.map { drawn(it, k).x }.average().toFloat(); stay.forEach { out[it][k] = x } }
            for (step in 1 until n) {
                val i = (start + step) % n
                if (same(stay.last(), i) && same(stay.first(), i)) stay += i else { settle(); stay = mutableListOf(i) }
            }
            settle()
        }
        return out
    }

    /** How far the body has rolled at each drawn position, so that the hand or foot on the floor stays there. */
    private val travel: List<Float> = if (!how.rolls) emptyList() else {
        val n = guide.frames.size
        val steps = (0 until n).map { i ->
            val j = (i + 1) % n
            val stay = figures[i].arms.indices.filter { holds[i][it] == Hold.FLOOR && holds[j][it] == Hold.FLOOR }.map { figures[i].arms[it].end.x - figures[j].arms[it].end.x } +
                figures[i].legs.indices.filter { stands[i][it] && stands[j][it] }.map { figures[i].legs[it].end.x - figures[j].legs[it].end.x }
            if (stay.isEmpty()) null else stay.average().toFloat() * unit
        }
        val usual = steps.filterNotNull().average().toFloat()
        val sums = steps.runningFold(0f) { a, d -> a + (d ?: usual) }
        sums.map { it - sums.last() / 2 }
    }

    private var solvedHips = V3(0f, 0f)
    private val hipPlaces = arrayOfNulls<V3>(guide.frames.size)
    /**
     * A body drawn as one line from the shoulders to the feet stays one line on real arms: how much the trunk turns for
     * that in each drawn position, in radians.
     */
    private val trims = FloatArray(guide.frames.size)
    private val straightLeg = guide.frames.indices.map { if (view == View.SIDE) straightLeg(it) else null }
    /** The feet carry the body on straight legs, in line with it or with the hips high; the arms bend as much as is left. */
    private val onFeet = guide.frames.indices.map { straightLeg[it] != null && figures[it].legs[0].end == figures[it].legs[1].end || isPiked(it) }
    /** Hips high, legs straight: how much the trunk and straight arms turn so that both hands and feet reach the floor, in radians. */
    private val pikes = FloatArray(guide.frames.size)
    /** In the position last solved: how far the hips are held higher by the legs than by the arms. */
    private var gap = 0f
    private var across = 1f
    /** In the position last solved: how far the arms hold the shoulders above the ankles, and how long the body is between them. */
    private var rise = 0f
    private var oneLine = 1f

    /** Bars and rings are lifted as needed so that a hanging body with real legs clears the floor. */
    private var lift = 0f
    /** Holds breathe a little; moves loop over the guide, twice when each repetition turns the other way. */
    val loopMillis: Int = if (guide.frames.size == 1) 4000 else guide.loopMillis * (if (how.turn % 360 != 0 || how.rolls || how.swapFrom >= 0) 2 else 1)

    init {
        val low = (0 until guide.frames.size).minOf { i ->
            fun airborne(i: Int) = holds[i].any { it != Hold.NONE && it != Hold.FLOOR } && stands[i].none { it }
            fun lowest(f: Frame) = listOf("ball_l", "ball_r", "foot_l", "foot_r", "calf_l", "calf_r").minOf { n -> at(f.world, n).y + f.offset.y }
            // A swing is lowest halfway between two drawings.
            val next = (i + 1) % guide.frames.size
            if (!airborne(i)) 1f else minOf(lowest(solve(i, i, 0f, 0f)), if (airborne(next)) lowest(solve(i, next, 0.5f, 0f)) else 1f)
        }
        val clear = if (how.around == Around.BOX) 0.35f else 0.12f
        if (low < clear) lift = clear - low
        hipPlaces.fill(null)
    }

    /**
     * Where the drawing's straight arms and legs don't fit between its hands and feet, the feet move, not the body.
     * (On a bench, the hands move.)
     */
    private var feetShift = 0f
    private var handShift = how.bench
    private var misfit: Float? = null

    init {
        if (view == View.SIDE) {
            val piked = guide.frames.indices.filter { i -> isPiked(i) && figures[i].arms.all { hypot(it.end.x - figures[i].neck.x, it.end.y - figures[i].neck.y) > DRAWN_ARM * 0.95f } }
            repeat(8) { piked.forEach { i -> solve(i, i, 0f, 0f); pikes[i] += (gap / across).coerceIn(-0.1f, 0.1f) } }
            val inLine = guide.frames.indices.filter { straightLeg[it] != null }
            // The arms, bent as drawn, give the height of the shoulders; the straight body leans from there to the feet.
            repeat(if (inLine.isEmpty()) 1 else 5) {
                inLine.forEach { i ->
                    solve(i, i, 0f, 0f)
                    trims[i] = asin((rise / oneLine).coerceIn(-1f, 1f)) - atan2(figures[i].hip.y - figures[i].neck.y, figures[i].neck.x - figures[i].hip.x)
                }
                val found = guide.frames.indices.mapNotNull { misfit = null; solve(it, it, 0f, 0f); misfit }
                if (found.isNotEmpty()) {
                    val d = found.average().toFloat()
                    if (guide.frames.indices.any { i -> figures[i].legs.any { surface(it.end, guide.frames[i]) > 0f } }) handShift -= d else feetShift += d
                }
            }
        }
    }

    /** Hands and feet on the floor, legs straight, hips above the shoulders and out of line. */
    private fun isPiked(i: Int): Boolean {
        val f = figures[i]
        return view == View.SIDE && straightLeg[i] == null && stands[i].all { it } && holds[i].all { it == Hold.FLOOR } && f.hip.y < f.neck.y &&
            f.legs.all { hypot(it.end.x - f.hip.x, it.end.y - f.hip.y) > 32f }
    }

    /** With hands and feet on the floor or a bench: the leg that is drawn in one line with the body, if there is one. */
    private fun straightLeg(i: Int): Int? {
        val f = figures[i]
        if (!stands[i].all { it } || !holds[i].all { it == Hold.FLOOR }) return null
        val trunk = atan2(f.hip.y - f.neck.y, f.neck.x - f.hip.x)
        return f.legs.indices.firstOrNull { abs(trunk - atan2(f.legs[it].end.y - f.hip.y, f.hip.x - f.legs[it].end.x)) < 0.06f }
    }

    /** What stands still. */
    val props: List<MoveProp> = equipment()

    private fun body(f: Frame) = GearBody { at(f.world, it) + f.offset }

    /** Bands hang from the bar, or from one high above the athlete. */
    private val bandFrom: V3 by lazy {
        if (how.gear == Gear.HIGH_BAND) body(solve(0, 0, 0f, 0f)).hips.let { V3(it.x, it.y + 1.5f) }
        else guide.frames[0].props.first(::isRod).a.let { V3(x(it.x), y(it.y) + lift) }
    }

    /** Straps hang above the middle of the way of their ring. */
    private val hooks: List<V3> by lazy {
        val all = guide.frames.indices.map { i -> body(solve(i, i, 0f, 0f)).let { b -> listOf("l", "r").map { s -> b.grip(s).first } } }
        (0..1).map { k -> V3(all.map { it[k].x }.average().toFloat(), maxOf(all.maxOf { maxOf(it[0].y, it[1].y) } + 1.3f, 2.6f), all.map { it[k].z }.average().toFloat()) }
    }

    /** What moves with the athlete, for the moment [f] at [millis]. The number of pieces never changes. */
    fun carried(millis: Int, f: Frame = at(millis)): List<MoveProp> {
        val gear = how.gear ?: return emptyList()
        val rope = if (gear == Gear.JUMP_ROPE) ((millis - guide.times[0]).mod(loopMillis)).toFloat() / loopMillis else 0f
        return MoveGear.pieces(gear, body(f), if (gear == Gear.FOOT_BAND || gear == Gear.HIP_BAND || gear == Gear.HIGH_BAND) bandFrom else V3(0f, 0f), if (gear == Gear.RINGS) hooks else emptyList(), rope)
    }

    /** Jumps, and hands that let go and catch again: the change of support is spread over a tenth of a second. */
    private val leaps = guide.frames.indices.any { i ->
        val j = (i + 1) % guide.frames.size
        holds[i] != holds[j] || stands[i] != stands[j]
    }

    /** The body [millis] into the loop. */
    fun at(millis: Int): Frame {
        if (!leaps) return exactly(millis)
        val around = SOFTEN.map { exactly(millis + it) }
        val local = names.indices.map { k -> average(around.map { it.local[k] }) }
        val world = ArrayList<FloatArray>(names.size)
        names.indices.forEach { k -> world += Mat4.mul(if (poser.parents[k] < 0) poser.armature else world[poser.parents[k]], local[k]) }
        return Frame(local, around.fold(V3(0f, 0f)) { a, f -> a + f.offset } * (1f / around.size), world)
    }

    private fun average(m: List<FloatArray>): FloatArray {
        val sum = FloatArray(16) { i -> m.sumOf { it[i].toDouble() }.toFloat() / m.size }
        // The mean of close rotations, squared up again. The bone keeps its size.
        fun column(a: FloatArray, c: Int) = V3(a[c * 4], a[c * 4 + 1], a[c * 4 + 2])
        val x = AvatarRig.norm(column(sum, 0))
        val y = AvatarRig.norm(column(sum, 1).let { it - x * AvatarRig.dot(it, x) })
        listOf(x, y, AvatarRig.cross(x, y)).forEachIndexed { c, v ->
            val size = column(m[0], c).length()
            sum[c * 4] = v.x * size; sum[c * 4 + 1] = v.y * size; sum[c * 4 + 2] = v.z * size
        }
        return sum
    }

    val travels: Boolean get() = how.rolls

    /**
     * How far along x the athlete has travelled over the floor, in metres. The athlete is posed as if they stayed in
     * place, so that they stay in view: the marks on the floor ([props]) pass under them instead.
     */
    fun travelled(millis: Int): Float = if (!how.rolls) 0f else SOFTEN.map { ms ->
        val (i, s) = positionAt((millis + ms).mod(loopMillis))
        travel[i] + (travel[i + 1] - travel[i]) * s * s * (3 - 2 * s)
    }.average().toFloat()

    /** The drawn position before moment [m] of the loop, and how much of the way to the next one is done. */
    private fun positionAt(m: Int): Pair<Int, Float> {
        // Rolling back is the same way in reverse: a cartwheel to the other side.
        var left = if (how.rolls && m >= guide.loopMillis) loopMillis - m else m % guide.loopMillis
        var i = 0
        while (i < guide.times.lastIndex && left >= guide.times[i]) { left -= guide.times[i]; i++ }
        return i to left.toFloat() / guide.times[i]
    }

    private fun exactly(millis: Int): Frame {
        val m = millis.mod(loopMillis)
        if (guide.frames.size == 1) return solve(0, 0, 0f, 0f)
        val round = m / guide.loopMillis
        val (i, s) = positionAt(m)
        val t = s * s * (3 - 2 * s)
        var turned = 0f
        var flying: Float? = null
        if (how.turn != 0) {
            val p = ((i + s - how.turnFrom) / (how.turnTo - how.turnFrom)).coerceIn(0f, 1f)
            val e = p * p * (3 - 2 * p)
            turned = how.turn * (if (round == 1) 1 - e else e)
            if (p > 0f && p < 1f && holds.flatten().any { it == Hold.BAR }) {
                fun side(degrees: Int, frame: Float) = x(barX()) + (bodyAt(frame.toInt()) - x(barX())) * cos(degrees * PI.toFloat() / 180f)
                val from = side(if (round == 1) how.turn else 0, how.turnFrom); val to = side(if (round == 1) 0 else how.turn, how.turnTo)
                // Turning all the way around next to the bar takes room: the body flies a little away from it, then back.
                val bar = x(barX())
                val room = if ((from - bar) * (to - bar) > 0f) (sin(PI.toFloat() * p) * 2f).coerceAtMost(1f) * TURNING_ROOM else 0f
                flying = from + (to - from) * p + (if (from < bar) -room else room)
            }
        }
        if (how.swapFrom >= 0) turned = 180f * ((if (i >= how.swapFrom) 1 else 0) + round)
        return solve(i, (i + 1) % guide.frames.size, t, turned, flying)
    }

    // --- reading the drawing ---

    private fun read(pic: Pictogram): Figure {
        val body = pic.limbs[1]
        fun limbs(from: PictoPoint) = pic.limbs.drop(2).chunked(2).filter { it[0].a == from }.map { Limb(it[0].b, it[1].b) }
            .let { if (it.size == 1) listOf(it[0], it[0]) else it }
        // Seen from the front, an almost straight leg doesn't bend to the side.
        fun straight(from: PictoPoint, l: Limb): Limb {
            val whole = hypot(l.end.x - from.x, l.end.y - from.y)
            val parts = hypot(l.mid.x - from.x, l.mid.y - from.y) + hypot(l.end.x - l.mid.x, l.end.y - l.mid.y)
            return if (guide.view.contains("front") && whole > parts * 0.9f) Limb(mix(from, l.end, 0.5f), l.end) else l
        }
        return Figure(body.a, body.b, limbs(body.a), limbs(body.b).map { straight(body.b, it) })
    }

    /** In a handstand seen from the front, the left of the picture is the athlete's left side. */
    private val upsideDown = figures[0].let { it.neck.y > it.hip.y + 10 }
    /** In a front view: which drawn limb is on the left of the picture, the athlete's right side. */
    private val armOnLeft = figures[0].arms.let { if ((it[0].end.x <= it[1].end.x) != upsideDown) 0 else 1 }
    private val legOnLeft = figures[0].legs.let { if ((it[0].end.x <= it[1].end.x) != upsideDown) 0 else 1 }

    private fun mix(a: PictoPoint, b: PictoPoint, t: Float) = PictoPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    /** Between two drawings every bone turns, instead of its ends sliding along a line. */
    private fun mix(a: Figure, b: Figure, t: Float): Figure {
        if (t == 0f) return a
        val side = view == View.SIDE
        val facing = if (how.flip) -1f else 1f
        fun angle(p: PictoPoint, q: PictoPoint) = atan2(p.y - q.y, q.x - p.x) * facing
        fun wrap(x: Float, low: Float): Float { var r = x; while (r < low) r += TURN; while (r >= low + TURN) r -= TURN; return r }
        fun go(p: PictoPoint, angle: Float, len: Float) = PictoPoint(p.x + cos(angle * facing) * len, p.y - sin(angle * facing) * len)
        fun len(p: PictoPoint, q: PictoPoint) = hypot(p.x - q.x, p.y - q.y)
        /** [low]: the smallest turn, forward from the bone before, that the joint allows. */
        fun turned(x: Float, y: Float, low: Float) = if (side) wrap(x, low).let { it + (wrap(y, low) - it) * t } else x + wrap(y - x, -TURN / 2) * t
        val downA = angle(a.neck, a.hip); val downB = angle(b.neck, b.hip)
        val down = downA + wrap(downB - downA, -TURN / 2) * t
        val neck = mix(a.neck, b.neck, t)
        val hip = go(neck, down, len(a.neck, a.hip) + (len(b.neck, b.hip) - len(a.neck, a.hip)) * t)
        fun limb(from: PictoPoint, fa: PictoPoint, fb: PictoPoint, x: Limb, y: Limb, low: Float, bend: Float): Limb {
            val ua = angle(fa, x.mid) - downA; val ub = angle(fb, y.mid) - downB
            val u = turned(ua, ub, low)
            val l = turned(angle(x.mid, x.end) - angle(fa, x.mid), angle(y.mid, y.end) - angle(fb, y.mid), bend)
            val mid = go(from, down + u, len(fa, x.mid) + (len(fb, y.mid) - len(fa, x.mid)) * t)
            return Limb(mid, go(mid, down + u + l, len(x.mid, x.end) + (len(y.mid, y.end) - len(x.mid, x.end)) * t))
        }
        return Figure(
            neck, hip,
            a.arms.zip(b.arms) { x, y -> limb(neck, a.neck, b.neck, x, y, if (how.hollow < 0f) -1.2f else -2f, -2.2f) },
            a.legs.zip(b.legs) { x, y -> limb(hip, a.hip, b.hip, x, y, -1.8f, -4.5f) },
        )
    }

    private fun hasFloor(pic: Pictogram) = pic.props.any(::isFloor)
    /** Tall scenes are drawn smaller, floor included. */
    private fun isFloor(p: PictoProp) = p.a.y > 80 && abs(p.a.y - p.b.y) < 1 && abs(p.a.x - p.b.x) > 50
    private fun isRod(p: PictoProp) = p.a == p.b
    private fun isLevel(p: PictoProp) = !isRod(p) && !isFloor(p) && abs(p.a.y - p.b.y) < 1
    private fun isUpright(p: PictoProp) = abs(p.a.x - p.b.x) < 1 && !isRod(p)
    /** A line on two legs. */
    private fun isSeat(p: PictoProp, pic: Pictogram) = isLevel(p) && pic.props.any { isUpright(it) && it.b.y > ground - 2 && it.a.y == p.a.y && it.a.x in p.a.x..p.b.x }

    private fun holdOf(h: PictoPoint, pic: Pictogram): Hold {
        fun near(p: PictoProp) = isRod(p) && hypot(p.a.x - h.x, p.a.y - h.y) < 4.5f
        if (how.pole) return Hold.POLE
        if (how.rope && ropeAt(h, pic) != null) return Hold.ROPE
        if (pic.props.any(::near)) return Hold.BAR
        pic.props.firstOrNull { isLevel(it) && abs(it.a.y - h.y) < 4.5f && h.x in it.a.x - 2..it.b.x + 2 }?.let {
            return if (isSeat(it, pic)) Hold.FLOOR else if (view == View.FRONT || how.barAcross) Hold.BAR else Hold.RAIL
        }
        return if (hasFloor(pic) && h.y >= ground - 3.5f || view == View.ARCHER_PUSHUP) Hold.FLOOR else Hold.NONE
    }

    /** The towel or rope held at [h]. */
    private fun ropeAt(h: PictoPoint, pic: Pictogram) = pic.props.filter { isUpright(it) && abs(it.a.x - h.x) < 5f && h.y in it.a.y + 4..it.b.y + 4 }.minByOrNull { abs(it.a.x - h.x) }

    private fun standsOn(f: PictoPoint, pic: Pictogram): Boolean =
        view == View.ARCHER_PUSHUP || hasFloor(pic) && (f.y >= ground - 3.5f && f.y < ground || pic.props.any { isSeat(it, pic) && it.a.y - f.y in 0.5f..5f && f.x in it.a.x - 1..it.b.x + 1 })

    /** Height of the surface under a hand or foot drawn at [p]. */
    private fun surface(p: PictoPoint, pic: Pictogram): Float =
        pic.props.firstOrNull { isSeat(it, pic) && abs(it.a.y - p.y) < 5.5f && p.x in it.a.x - 2..it.b.x + 2 }?.let { y(it.a.y) + 0.03f } ?: 0f

    private fun seat(p: PictoPoint, pic: Pictogram): Float =
        pic.props.firstOrNull { isSeat(it, pic) && p.x in it.a.x - 2..it.b.x + 2 }?.let { y(it.a.y) + 0.03f } ?: 0f

    private fun x(px: Float) = (px - 50) * unit
    private fun y(py: Float) = (ground - py) * unit
    private fun flat(from: PictoPoint, to: PictoPoint) = V3(to.x - from.x, from.y - to.y)

    // --- solving one moment ---

    private val bodyPlaces = arrayOfNulls<Float>(guide.frames.size)
    /** How far along x the middle of the trunk is in drawn position [i]. */
    private fun bodyAt(i: Int): Float = bodyPlaces[i] ?: solve(i, i, 0f, 0f).let { f ->
        listOf("upperarm_l", "upperarm_r", "thigh_l", "thigh_r").map { at(f.world, it).x }.average().toFloat() + f.offset.x
    }.also { bodyPlaces[i] = it }

    /** Where the hips are in drawn position [i], once its hands and feet are in place. */
    private fun hipsAt(i: Int): V3 = hipPlaces[i] ?: run { solve(i, i, 0f, 0f); solvedHips }.also { hipPlaces[i] = it }

    private fun solve(i: Int, j: Int, t: Float, turned: Float, flying: Float? = null): Frame {
        val f = mix(figures[i], figures[j], t)
        val picA = guide.frames[i]; val picB = guide.frames[j]
        val dot = AvatarRig::dot; val cross = AvatarRig::cross; val norm = AvatarRig::norm

        // Trunk directions.
        var up = norm(flat(f.hip, f.neck))
        val trim = trims[i] + (trims[j] - trims[i]) * t
        fun tilted(v: V3, by: Float) = if (by == 0f) v else V3(v.x * cos(by) - v.y * sin(by), v.x * sin(by) + v.y * cos(by), v.z)
        fun trimmed(v: V3) = tilted(v, trim)
        val pike = pikes[i] + (pikes[j] - pikes[i]) * t
        up = tilted(trimmed(up), pike)
        val left: V3
        var sideShift = 0f
        when (view) {
            View.SIDE -> left = V3(0f, 0f, if (how.flip) 1f else -1f)
            View.FRONT -> {
                // Close to the bar the body leans back, so that the head passes behind it.
                if (!how.pole && holds[i].all { it == Hold.BAR } && holds[j].all { it == Hold.BAR }) {
                    val below = (f.neck.y - (f.arms[0].end.y + f.arms[1].end.y) / 2) * unit
                    val near = ((0.5f - below) / 0.3f).coerceIn(0f, 1f)
                    up = norm(up - V3(0f, 0f, 0.35f * near))
                }
                left = norm(cross(up, V3(0f, 0f, 1f)))
            }
            View.ARCHER_PUSHUP -> {
                sideShift = (f.neck.x - 50f) / 6f
                val drop = abs(sideShift)
                // From straight arms down to a chest a fist above the floor, over one hand.
                val height = archerTop + (0.23f - archerTop) * drop.coerceAtMost(1f)
                val rise = (height - ARCHER_ANKLE) / archerBody
                val side = sideShift * 0.13f
                up = V3(sqrt(1f - rise * rise - side * side), rise, side)
                left = norm(cross(up, cross(V3(0f, 0f, -1f), up)))
            }
        }
        // Feet that jump back or forward while the hands stay down: the hips rise so that the knees pass above the floor.
        val hops = view == View.SIDE && t > 0f && holds[i].all { it == Hold.FLOOR } && holds[j].all { it == Hold.FLOOR } &&
            stands[i].all { it } && stands[j].all { it } && figures[i].legs.indices.any { k -> abs(figures[i].legs[k].end.x - figures[j].legs[k].end.x) * unit > 0.3f }
        val hopping = if (hops) sin(PI.toFloat() * t) else 0f
        if (hops) up = norm(up - V3(0f, 0.35f * hopping))
        val forward = cross(left, up)

        val n = names.size
        val delta = MutableList(n) { Mat4.identity() }
        val world = MutableList(n) { Mat4.identity() }
        fun place(k: Int, d: FloatArray? = null) {
            val pw = if (poser.parents[k] < 0) poser.armature else world[poser.parents[k]]
            val w0 = Mat4.mul(pw, poser.restScaled(k, scales))
            if (d != null) delta[k] = Mat4.mul(Mat4.transpose(Mat4.rotationPart(w0)), Mat4.mul(d, Mat4.rotationPart(w0)))
            world[k] = Mat4.mul(w0, delta[k])
        }
        /** Gives joint [k] the world rotation change [d] and carries everything below it along. */
        fun turn(k: Int, d: FloatArray?) {
            place(k, d)
            fun down(p: Int) { children[p]?.forEach { c -> world[c] = Mat4.mul(Mat4.mul(world[p], poser.restScaled(c, scales)), delta[c]); down(c) } }
            down(k)
        }
        fun pos(k: Int) = Mat4.translation(world[k])

        val mUp = norm(at(rest, "spine_03") - at(rest, "pelvis"))
        val mLeft = norm(at(rest, "upperarm_l") - at(rest, "upperarm_r"))
        turn(poser.parents.indexOfFirst { it < 0 }, Mat4.basisAlign(mUp, mLeft, up, left))

        // Straight arms push the floor away: the upper back rounds and the hips tuck under. A hanging body is a little hollow too.
        val hollow = if (view != View.SIDE) 0f else {
            val long = ((f.arms.minOf { hypot(it.end.x - f.neck.x, it.end.y - f.neck.y) } / DRAWN_ARM - 0.85f) / 0.13f).coerceIn(0f, 1f)
            fun all(h: List<Hold>, vararg which: Hold) = if (h.all { it in which }) 1f else 0f
            val carried = all(holds[i], Hold.FLOOR, Hold.BAR, Hold.RAIL) * (1 - t) + all(holds[j], Hold.FLOOR, Hold.BAR, Hold.RAIL) * t
            val over = f.arms.all { it.end.y > f.neck.y }
            val prone = ((-forward.y - 0.5f) / 0.3f).coerceIn(0f, 1f)
            val hangs = if (over) 0f else ((up.y - 0.7f) / 0.2f).coerceIn(0f, 1f)
            if (how.hollow < 0f) how.hollow else maxOf(how.hollow, carried * long * maxOf(if (over) 0.42f * prone else 0f, 0.2f * hangs))
        }
        val straight = if (view == View.ARCHER_PUSHUP) 1f else (if (straightLeg[i] != null) 1 - t else 0f) + (if (straightLeg[j] != null) t else 0f)
        if (hollow != 0f || straight > 0f) {
            fun line() = norm((pos(ix("upperarm_l")) + pos(ix("upperarm_r")) - pos(ix("thigh_l")) - pos(ix("thigh_r"))) * 0.5f)
            val line = norm(line().lerp(up, maxOf(straight, abs(hollow) / 0.15f).coerceIn(0f, 1f)))
            turn(ix("pelvis"), Mat4.axisAngle(left, -hollow * 0.6f))
            listOf("spine_01" to 0.3f, "spine_02" to 0.4f, "spine_03" to 0.5f).forEach { (k, part) -> turn(ix(k), Mat4.axisAngle(left, hollow * part)) }
            // The shoulder blades slide forward around the ribs.
            listOf("l" to 1f, "r" to -1f).forEach { (k, sign) -> turn(ix("clavicle_$k"), Mat4.axisAngle(up, -sign * hollow * 0.7f)) }
            // From hips to shoulders the body keeps its line, and the head stays in line with it.
            val root = poser.parents.indexOfFirst { it < 0 }
            turn(root, Mat4.mul(Mat4.fromTo(line(), line), currentTurn(delta[root], root, world)))
            turn(ix("neck_01"), Mat4.axisAngle(left, -hollow * 0.6f))
        }

        val twist = if (how.twist.isEmpty()) 0f else (how.twist[i] + (how.twist[j] - how.twist[i]) * t) * PI.toFloat() / 180f
        if (twist != 0f) listOf("spine_01", "spine_02", "spine_03").forEach { turn(ix(it), Mat4.axisAngle(up, twist / 3)) }

        // Face forward: the head makes up for part of the trunk's lean.
        val lean = atan2(-dot(forward, V3(0f, 1f)), sqrt(1 - dot(forward, V3(0f, 1f)).let { it * it }.coerceAtMost(1f)))
        val nod = when {
            view == View.FRONT -> 0f
            up.y > 0.25f -> lean * 0.6f
            forward.y < -0.6f -> 0.35f
            forward.y > 0.6f && up.y > -0.5f -> -0.2f
            else -> 0f
        }.coerceIn(-0.7f, 0.7f)
        if (nod != 0f) {
            // Turning about "left" by a positive angle takes the face down, so looking up is negative.
            turn(ix("neck_01"), Mat4.axisAngle(left, -nod * 0.45f - hollow * 0.6f))
            turn(ix("Head"), Mat4.axisAngle(left, -nod * 0.55f))
        }

        class Side(val s: String, val sign: Float, val arm: Limb, val leg: Limb, val holdA: Hold, val holdB: Hold, val standA: Boolean, val standB: Boolean, val armIndex: Int, val legIndex: Int)
        // In a front view the first limb is drawn on the left of the picture: the athlete's right side.
        val sided = view == View.FRONT && !how.pole
        val sides = listOf("l", "r").map { s ->
            val a = if (sided) (if (s == "r") armOnLeft else 1 - armOnLeft) else if (s == "l") 0 else 1
            val l = if (sided) (if (s == "r") legOnLeft else 1 - legOnLeft) else if (s == "l") 0 else 1
            Side(s, if (s == "l") 1f else -1f, f.arms[a], f.legs[l], holds[i][a], holds[j][a], stands[i][l], stands[j][l], a, l)
        }
        fun weight(a: Boolean, b: Boolean) = (if (a) 1 - t else 0f) + (if (b) t else 0f)

        // Raised arms lift the shoulder blades.
        sides.forEach { sd ->
            val d = norm(flat(f.neck, sd.arm.end))
            val high = (dot(d, up) - 0.2f).coerceIn(0f, 0.8f) / 0.8f
            if (high > 0f && view != View.ARCHER_PUSHUP) turn(ix("clavicle_${sd.s}"), Mat4.axisAngle(forward, sd.sign * high * 0.42f))
        }

        // Limb directions as drawn, opened a little to the sides.
        fun sd(p: PictoPoint) = f.legs.any { it.mid == p }
        fun dir(from: PictoPoint, to: PictoPoint, sign: Float, open: Float): V3 {
            if (view == View.ARCHER_PUSHUP) return if (from == f.hip || sd(from)) norm(up * -1f) else norm(V3(0.1f, -1f) + left * (sign * 0.8f))
            val d = norm(flat(from, to))
            return if (view == View.FRONT) d else norm(d + left * (sign * open))
        }
        class Reach(val sd: Side, val start: Int, val mid: V3, val end: V3)
        val arms = sides.map { sd ->
            val s = ix("upperarm_${sd.s}")
            val a = pos(s) + tilted(dir(f.neck, sd.arm.mid, sd.sign, 0.12f), pike) * upperArm
            Reach(sd, s, a, a + tilted(dir(sd.arm.mid, sd.arm.end, sd.sign, 0.02f), pike) * foreArm)
        }
        val legs = sides.map { sd ->
            val s = ix("thigh_${sd.s}")
            if (how.legsForward) {
                val out = norm(V3(0f, 0.03f, 1f) + left * (sd.sign * 0.04f))
                val knee = pos(s) + out * thigh
                return@map Reach(sd, s, knee, knee + out * shin)
            }
            if (how.straddle) {
                val out = norm(norm(flat(f.hip, mix(f.legs[0].end, f.legs[1].end, 0.5f))) + left * (sd.sign * 0.75f))
                val knee = pos(s) + out * thigh
                return@map Reach(sd, s, knee, knee + out * shin)
            }
            val a = pos(s) + trimmed(dir(f.hip, sd.leg.mid, sd.sign, 0.05f * how.feet)) * thigh
            Reach(sd, s, a, a + trimmed(dir(sd.leg.mid, sd.leg.end, sd.sign, 0.03f * how.feet)) * shin)
        }

        // Where the supporting hands and feet belong.
        fun spread(sd: Side, half: Float) = if (view == View.FRONT) V3(0f, 0f, 0f) else V3(0f, 0f, (if (view == View.SIDE) left.z else -1f) * sd.sign * half)
        fun shinDir(r: Reach) = norm(r.end - r.mid)
        /** Direction from the ankle to the ball of a standing foot: flat, on the toes, or on the heel. */
        val heading = if (view == View.FRONT) V3(0f, 0f, 1f) else norm(V3(if (view == View.ARCHER_PUSHUP) 1f else if (how.flip) -1f else 1f, 0f))
        fun footOn(sd: V3): V3 {
            val slope = -0.42f
            val flatFoot = norm(heading + V3(0f, slope))
            val tilt = acos((-sd.y).coerceIn(-1f, 1f))
            // A foot square to its shin: toes on the floor behind the body, on the heel in front of it.
            val square = norm(cross(left, sd * -1f))
            val w = ((tilt - 0.85f) / 0.35f).coerceIn(0f, 1f)
            return norm(flatFoot * (1 - w) + square * w)
        }
        val toesUp = if (how.toes.isEmpty()) 0f else (how.toes[i] + (how.toes[j] - how.toes[i]) * t) * PI.toFloat() / 180f
        fun standingFoot(r: Reach): V3 {
            val sd = shinDir(r)
            if (toesUp > 0f) return norm(footOn(sd) + V3(0f, 0.42f * minOf(1f, toesUp * 4) + sin(toesUp)))
            // The back foot on a bench lies on its instep.
            if (!how.solid && up.y > 0.6f && r.sd.standA && dot(sd, heading) < -0.3f && surface(r.sd.leg.end, picA) > 0f) return norm(heading * -1f + V3(0f, -0.25f))
            return footOn(sd)
        }
        fun footTarget(r: Reach, pic: Pictogram, at: Int): V3 {
            val p = PictoPoint(feetAt[at][r.sd.legIndex], figures[at].legs[r.sd.legIndex].end.y)
            val foot = standingFoot(r)
            val h = maxOf(ankleHeight * 0.95f, -foot.y * footLength + 0.025f)
            if (view == View.ARCHER_PUSHUP) return V3(x(70f) - 0.015f - sqrt(archerBody * archerBody - (archerTop - ARCHER_ANKLE).let { it * it }), h, -r.sd.sign * hipHalf * 1.6f)
            // The ball of the foot is what stays in place: when the heel rises, the ankle moves around it.
            val ball = if (view != View.SIDE || surface(p, pic) > 0f) 0f else {
                val k = r.sd.legIndex
                val same = figures.indices.filter { stands[it][k] && feetAt[it][k] == feetAt[at][k] }
                same.map { footOn(norm(flat(figures[it].legs[k].mid, figures[it].legs[k].end))).x }.average().toFloat() - foot.x
            }
            return V3(x(p.x) + feetShift + ball * footLength, surface(p, pic) + h) + spread(r.sd, hipHalf * 1.15f * (how.feetWide.getOrNull(at) ?: how.feet))
        }
        fun hold(sd: Side) = if (sd.holdA == Hold.NONE || (t >= 0.5f && sd.holdB != Hold.NONE)) sd.holdB else sd.holdA

        /**
         * A hand closed around a bar can only roll around it. Hanging, the fingers point up over the bar; as the elbow
         * comes up, the hand follows about two thirds of the way and the wrist bends for the rest, until the palm lies on
         * top. [away]: level, square to the bar, where a palm faces when hanging. [side] −1: palms toward the face.
         */
        fun grip(arm: V3, away: V3, side: Float): Pair<V3, V3> {
            var over = atan2(dot(arm, away), arm.y)
            if (over < -PI.toFloat() / 2) over += TURN
            val a = over * ROLL
            val along = cross(away, V3(0f, 1f))
            // Wide or narrow hands lie a little askew on the bar.
            val d = norm(away * sin(a) + V3(0f, cos(a)) + along * (dot(arm, along) * 0.25f))
            val pn = (away * cos(a) - V3(0f, sin(a))) * side
            return d to norm(pn - d * dot(pn, d))
        }
        /** From the wrist to the middle of what the hand holds: in the finger crease when hanging, under the heel of the hand when leaning on it. */
        fun toBar(d: V3, pn: V3): V3 {
            val on = ((0.2f - d.y) / 0.6f).coerceIn(0f, 1f)
            return d * (palm * (0.92f - 0.14f * on)) + pn * (0.032f + 0.006f * on)
        }

        /** Fingers' direction and the way the palm faces for a hand that carries weight. */
        fun handFrame(r: Reach, h: Hold): Pair<V3, V3> {
            val arm = norm(r.end - r.mid)
            val outward = left * r.sd.sign
            return when (h) {
                Hold.FLOOR -> if (how.grasp) V3(0f, -1f) to outward * -1f else {
                    val a = how.out * PI.toFloat() / 180f
                    val lat = V3(0f, 0f, if (view == View.SIDE) left.z * r.sd.sign else -r.sd.sign)
                    norm(heading * cos(a) + lat * sin(a) + V3(0f, -0.04f)) to V3(0f, -1f)
                }
                // Rings turn with the arm: palms forward when hanging, palms down when the arms open.
                Hold.BAR -> if (view == View.FRONT && how.gear == Gear.RINGS) {
                    val open = ((abs(arm.x) - 0.15f) / 0.5f).coerceIn(0f, 1f)
                    val w = if (arm.y < 0f && abs(arm.x) < 0.65f) 1f else open
                    grip(arm, norm(V3(if (outward.x < 0f) -w else w, 0f, 1.001f - w)), 1f)
                } else {
                    val away = if (view == View.FRONT) V3(0f, 0f, 1f) else V3(if (how.flip && !how.barAcross) -1f else 1f, 0f)
                    grip(arm, away, if (how.palmsToFace) -1f else 1f)
                }
                Hold.RAIL -> grip(arm, V3(0f, 0f, outward.z), 1f)
                Hold.POLE -> norm(V3(-1f, 0f, 0.35f)) to norm(V3(-0.35f, 0f, -1f))
                // Thumb up, the rope runs from between thumb and finger down past the little finger.
                Hold.ROPE -> norm(heading * 0.75f + V3(0f, 0.65f)) to outward * -1f
                Hold.NONE -> arm to forward
            }
        }
        fun handTarget(r: Reach, pic: Pictogram, at: Int, h: Hold): V3 {
            val fig = figures[at]
            val p = fig.arms[r.sd.armIndex].end
            val (d, pn) = handFrame(r, h)
            val half = shoulderHalf * (how.wide.getOrNull(at)?.let { if (r.sd.sign > 0) it.first else it.second } ?: how.hands)
            return when (h) {
                Hold.FLOOR -> if (view == View.ARCHER_PUSHUP) V3(x(70f), 0.035f, -r.sd.sign * shoulderHalf * 2.1f)
                else if (how.grasp) V3(x(p.x), surface(p, pic) + 0.04f) + spread(r.sd, NARROW_BENCH / 2 + 0.03f)
                else V3(x(handsAt[at][r.sd.armIndex]) + handShift, surface(p, pic) + 0.035f) + spread(r.sd, half) - heading * (palm * 0.45f)
                // The palm closes around the bar: the wrist sits a palm's length before it.
                Hold.BAR -> {
                    val rod = pic.props.firstOrNull { isRod(it) && hypot(it.a.x - p.x, it.a.y - p.y) < 4.5f }?.a
                        ?: pic.props.filter { isLevel(it) && !isFloor(it) }.minBy { abs((it.a.x + it.b.x) / 2 - p.x) }.let { PictoPoint(p.x, it.a.y) }
                    // The drawn hand is the wrist of an arm that reaches out: the ring is a hand farther.
                    val far = if (view == View.FRONT && how.gear == Gear.RINGS) norm(r.end - r.mid).x.let { V3(it * (1.3f * (abs(it) - 0.5f)).coerceIn(0f, 1f) * palm * 1.3f, 0f) } else V3(0f, 0f)
                    V3(x(rod.x), y(rod.y) + lift) + spread(r.sd, half) + far - toBar(d, pn)
                }
                Hold.RAIL -> {
                    val rail = pic.props.first { isLevel(it) && !isFloor(it) }.a.y
                    V3(x(p.x), y(rail) + lift) + spread(r.sd, half) - toBar(d, pn)
                }
                Hold.ROPE -> V3(x(ropeAt(p, pic)!!.a.x), y(p.y) + lift) + spread(r.sd, half) - toBar(d, pn)
                Hold.POLE -> V3(x(pic.props[0].a.x), y(fig.neck.y) + (fig.neck.y - p.y) * unit * 1.7f + lift) - d * (palm * 0.9f) - norm(pn) * 0.045f
                Hold.NONE -> r.end
            }
        }

        // Place the trunk from everything that carries it.
        var sum = V3(0f, 0f); var total = 0f
        fun support(target: V3, now: V3, w: Float) { if (w > 0f) { sum += (target - now) * w; total += w } }
        val standing = legs.map { weight(it.sd.standA, it.sd.standB) }
        val holding = arms.map {
            // From the floor to a bar, the hands let go on the way.
            if (it.sd.holdA != it.sd.holdB && it.sd.holdA != Hold.NONE && it.sd.holdB != Hold.NONE) abs(1 - 2 * t)
            else weight(it.sd.holdA != Hold.NONE, it.sd.holdB != Hold.NONE)
        }
        /** A hand or foot that goes from one place on the floor to another is lifted on the way: it steps, it doesn't slide. */
        fun step(a: V3, b: V3) = if (how.rolls) 0f else (0.35f * hypot(a.x - b.x, a.z - b.z)).coerceAtMost(0.2f) * sin(PI.toFloat() * t)
        fun footAim(r: Reach): V3 {
            val a = if (r.sd.standA) footTarget(r, picA, i) else null
            val b = if (r.sd.standB) footTarget(r, picB, j) else null
            if (a == null || b == null) return a ?: b ?: r.end
            // Jumping on or off a box goes over its edge.
            val hop = if (abs(a.y - b.y) > 0.25f) V3(0f, 0.22f * sin(PI.toFloat() * t))
            else V3(0f, step(a, b))
            return a.lerp(b, t) + hop
        }
        fun handAim(r: Reach): V3 {
            val a = if (r.sd.holdA != Hold.NONE) handTarget(r, picA, i, r.sd.holdA) else null
            val b = if (r.sd.holdB != Hold.NONE) handTarget(r, picB, j, r.sd.holdB) else null
            if (a != null && b != null && r.sd.holdA != r.sd.holdB) return if (t < 0.5f) a else b
            if (a != null && b != null && how.locked) {
                // Straight arms open around the shoulders: the hands go along a circle, not along a line.
                val long = upperArm + foreArm; val shoulder = pos(r.start).x
                fun angle(h: V3) = asin(((h.x - shoulder) / long).coerceIn(-1f, 1f))
                val way = sin(angle(a) + (angle(b) - angle(a)) * t) - (sin(angle(a)) + (sin(angle(b)) - sin(angle(a))) * t)
                return a.lerp(b, t) + V3(way * long, 0f)
            }
            return if (a != null && b != null) a.lerp(b, t) + V3(0f, if (r.sd.holdA == Hold.FLOOR) step(a, b) else 0f) else a ?: b ?: r.end
        }
        // Limbs drawn straight decide; bent ones take up the difference.
        fun lead(r: Reach, len: Float) = 1f + 7f * (((r.end - pos(r.start)).length() / len - 0.95f) / 0.05f).coerceIn(0f, 1f)
        /** A hand or foot that is leaving its support soon stops carrying the body. */
        fun share(w: Float, lead: Float) = w * w * w * w * (1 + (lead - 1) * w * w)
        if (i == j && standing.all { it == 1f } && holding.all { it == 1f } && arms.all { hold(it.sd) == Hold.FLOOR } &&
            legs.all { lead(it, thigh + shin) > 5f } && arms.all { lead(it, upperArm + foreArm) > 5f }
        ) misfit = (legs[0].end.x - footAim(legs[0]).x) - (arms[0].end.x - handAim(arms[0]).x)
        legs.forEachIndexed { k, r -> support(footAim(r), r.end, share(standing[k], lead(r, thigh + shin))) }
        if (view != View.ARCHER_PUSHUP && !(onFeet[i] && onFeet[j])) arms.forEachIndexed { k, r -> support(handAim(r), r.end, share(holding[k], lead(r, upperArm + foreArm))) }
        val shoulders = (pos(arms[0].start) + pos(arms[1].start)) * 0.5f
        val hips = (pos(legs[0].start) + pos(legs[1].start)) * 0.5f
        val total0 = total
        val onBack = view == View.SIDE && forward.y > 0.35f && f.neck.y > 74
        if (onBack) {
            // Lying down: the shoulders stay on the floor, whatever the arms and legs do.
            sum = V3(x(f.neck.x), maxOf(y(f.neck.y), seat(f.neck, picA) + 0.1f)) - shoulders; total = 1f
        } else if (total0 < 1f) {
            // In the air (or on the way there): the lower foot goes where it is drawn.
            val base = if (hasFloor(picA) || hasFloor(picB)) 0f else lift
            val lows = legs.map { exp((it.sd.leg.end.y - maxOf(f.legs[0].end.y, f.legs[1].end.y)) / 2.5f) }
            legs.forEachIndexed { k, r ->
                val p = r.sd.leg.end
                val aim = V3(x(p.x), y(p.y) + ankleHeight * 0.95f - unit + base)
                val now = if (view == View.FRONT) V3(hips.x + (p.x - f.hip.x) * unit, r.end.y) else r.end
                support(aim, V3(now.x, now.y, aim.z), (1f - total0) * lows[k] / lows.sum())
            }
        }
        var move = sum * (1f / total)
        if (view != View.ARCHER_PUSHUP && !how.pole) move = V3(move.x, move.y, if (view == View.SIDE) -hips.z else 0f)
        // While hands or feet arrive or leave, the hips glide between the two solved positions.
        val steady = i == j || t == 0f || (standing + holding).all { it == 0f || it == 1f }
        if (!steady && !onBack) move = hipsAt(i).lerp(hipsAt(j), t) - hips
        // Straight limbs can't stretch: shift the trunk until every support is within reach.
        repeat(6) {
            var fix = V3(0f, 0f); var c = 0f
            fun pull(r: Reach, aim: V3, len: Float, w: Float) {
                if (w < 0.01f) return
                val d = aim - (pos(r.start) + move)
                val over = d.length() - len * 0.998f
                val hard = w * w * w * w * w * w
                if (over > 0f) { fix += norm(d) * (over * hard); c += hard }
            }
            if (!onBack) {
                legs.forEachIndexed { k, r -> pull(r, footAim(r), thigh + shin, standing[k]) }
                arms.forEachIndexed { k, r -> pull(r, handAim(r), upperArm + foreArm, holding[k]) }
            }
            move += fix * (0.9f / maxOf(c, 1f))
        }

        // A body carried by its hands alone, without a swing, hangs with its weight right below them or balances right above.
        if (view != View.ARCHER_PUSHUP && !how.pole && how.balance > 0f && !onBack) {
            val alone = holding.min() * (1 - standing.max()) * how.balance
            if (alone > 0.01f && legs.all { surface(it.sd.leg.end, picA) == 0f }) {
                val grips = arms.map { r -> handFrame(r, hold(r.sd)).let { (d, pn) -> handAim(r) + if (hold(r.sd) == Hold.FLOOR) d * (palm * 0.6f) else toBar(d, pn) } }
                val held = (grips[0] + grips[1]) * 0.5f
                val shoulder = shoulders + move
                val far = hypot(held.x - shoulder.x, held.y - shoulder.y)
                val off = held - move - balance(::pos, arms.map { Triple(pos(it.start), it.mid, it.end) }, legs.map { Triple(pos(it.start), it.mid, it.end) })
                if (view == View.FRONT) { if (hold(arms[0].sd) == Hold.BAR) move += V3(0f, 0f, off.z * alone) } else {
                    val dx = off.x * alone
                    val across = held.x - shoulder.x - dx
                    // Straight arms keep their length: the body goes around the bar, not along a level line.
                    val straight = ((far / (upperArm + foreArm) - 0.8f) / 0.12f).coerceIn(0f, 1f)
                    val rise = if (far > abs(across)) sqrt(far * far - across * across) else 0f
                    move += V3(dx, (if (held.y > shoulder.y) held.y - rise - shoulder.y else held.y + rise - shoulder.y) * straight)
                }
            }
        }

        // A bar at the chest, belly or thighs touches the body, it doesn't pass through it: the body stays behind it (or before it).
        if (view == View.SIDE && holding.min() > 0f && arms.all { hold(it.sd) == Hold.BAR }) {
            val bar = arms.map { r -> handFrame(r, Hold.BAR).let { (d, pn) -> handAim(r) + toBar(d, pn) } }.let { (it[0] + it[1]) * 0.5f }
            val knees = (legs[0].mid + legs[1].mid) * 0.5f
            repeat(4) {
                fun near(a: V3, b: V3, atA: Float, atB: Float) {
                    val along = V3(b.x - a.x, b.y - a.y); val len = along.length()
                    val p = V3(bar.x - a.x - move.x, bar.y - a.y - move.y)
                    val s = dot(p, along) / (len * len)
                    // Beside the body only, not over the shoulders.
                    val beside = ((s + 0.15f) / 0.15f).coerceIn(0f, 1f) * ((1.05f - s) / 0.15f).coerceIn(0f, 1f)
                    val front = norm(cross(left, norm(along) * -1f))
                    val depth = atA + (atB - atA) * s.coerceIn(0f, 1f)
                    val gone = dot(p, front)
                    val miss = when { gone in -0.06f..depth -> gone - depth; gone > -depth && gone < -0.06f -> gone + depth; else -> 0f }
                    move += front * (miss * beside * holding.min())
                }
                near(shoulders, hips, CHEST, BELLY)
                near(hips, knees, BELLY, THIGH)
                arms.forEach { r ->
                    val d = handAim(r) - (pos(r.start) + move)
                    val over = d.length() - (upperArm + foreArm) * 0.998f
                    if (over > 0f) norm(d).let { move += V3(it.x, it.y) * (over * 0.5f * holding.min()) }
                }
            }
        }

        // On a pole both arms are straight: the lower one pushes, the upper one pulls.
        if (how.poleAtNeck) move += V3(x(guide.frames[0].props[0].a.x) + 0.02f - (shoulders + move).x, 0f, 0.09f - (shoulders + move).z)
        else if (how.pole) {
            val reach = (upperArm + foreArm) * 0.995f
            move += V3(arms.map { r ->
                val d = handAim(r) - (pos(r.start) + move)
                d.x + sqrt((reach * reach - d.y * d.y - d.z * d.z).coerceAtLeast(0f))
            }.average().toFloat(), 0f)
        }

        // Locked arms: the shoulders are as far above or below the hands as straight arms put them.
        if (how.locked) repeat(4) { move += V3(0f, arms.map { r ->
            val start = pos(r.start) + move
            // Where the wrist is depends on how a straight arm comes to the ring.
            val aim = handAim(r); val h = hold(r.sd)
            val real = handFrame(Reach(r.sd, r.start, start.lerp(aim, 0.5f), aim), h).let { (d, pn) -> toBar(d, pn) }
            val d = aim + handFrame(r, h).let { (d, pn) -> toBar(d, pn) } - real - start
            val reach = (upperArm + foreArm) * 0.995f
            val high = sqrt((reach * reach - d.x * d.x - d.z * d.z).coerceAtLeast(0f))
            d.y - (if (r.end.y > pos(r.start).y) high else -high)
        }.average().toFloat()) }

        // Nothing swings through the floor.
        if (hasFloor(picA)) {
            val under = legs.mapIndexed { k, r -> (ankleHeight * 0.9f - (r.end.y + move.y)) * (1 - standing[k]) } +
                arms.mapIndexed { k, r -> (0.06f - (r.end.y + move.y)) * (1 - holding[k]) }
            move += V3(0f, maxOf(0f, under.max()))
        }

        if (i == j) {
            solvedHips = hips + move
            // At the bottom the chest stays a fist above the floor, and so does a head that hangs lower.
            val clear = 0.21f + 0.4f * maxOf(0f, -up.y)
            // Hands wide apart bring the shoulders lower.
            fun height(r: Reach): Float {
                val drawn = r.end - pos(r.start); val real = handAim(r) - pos(r.start) - move
                // Arms drawn straight are locked.
                val rest = if (lead(r, upperArm + foreArm) > 5f) (upperArm + foreArm).let { it * it * 0.997f } - real.x * real.x else drawn.y * drawn.y + drawn.z * drawn.z
                return sqrt((rest - real.z * real.z).coerceAtLeast(0f))
            }
            rise = arms.map { handAim(it).y + maxOf(clear, height(it)) }.average().toFloat() - footAim(legs.firstOrNull { it.sd.legIndex == straightLeg[i] } ?: legs[0]).y
            gap = (footAim(legs[0]).y - legs[0].end.y) - (handAim(arms[0]).y - arms[0].end.y)
            across = (hips.x - arms[0].end.x).let { if (abs(it) < 0.2f) 0.2f else it }
            oneLine = (shoulders - hips).length() + thigh + shin
        }

        // Bend the limbs to their targets.
        fun bend(start: V3, target: V3, l1: Float, l2: Float, pole: V3): Pair<V3, V3> {
            val d = target - start
            val len = d.length().coerceIn(abs(l1 - l2) + 0.02f, (l1 + l2) * 0.9995f)
            val dir = norm(d)
            val a = (l1 * l1 - l2 * l2 + len * len) / (2 * len)
            val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f))
            val side = norm(pole - dir * dot(pole, dir))
            return start + dir * a + side * h to start + dir * len
        }
        fun aim(bone: String, child: String, to: V3) {
            val k = ix(bone)
            turn(k, Mat4.fromTo(norm(pos(ix(child)) - pos(k)), norm(to)))
        }

        /**
         * Folds a forearm or shin onto [to] about the elbow's or knee's own axis. The shortest turn would not do: a limb
         * folded almost flat could go around either way and flip from one moment to the next.
         */
        fun fold(bone: String, child: String, upper: V3, to: V3) {
            val k = ix(bone)
            val now = norm(pos(ix(child)) - pos(k)); val u = norm(upper); val l = norm(to)
            val axis = cross(u, l)
            val sine = axis.length()
            val line = Mat4.fromTo(now, u)
            turn(k, if (sine < 1e-3f) line else Mat4.mul(Mat4.axisAngle(norm(axis), atan2(sine, dot(u, l))), line))
        }

        /** Turns the hand so that the fingers point along [d] and the palm faces [pn], [w] of the way. */
        fun turnHand(s: String, elbow: V3, hand: V3, d: V3, pn: V3, w: Float) {
            fun frameOf(): Pair<V3, V3> {
                val o = pos(ix("hand_$s"))
                val dn = norm(pos(ix("middle_01_$s")) - o)
                val across = norm(pos(ix("index_01_$s")) - pos(ix("pinky_01_$s")))
                return dn to across
            }
            val palmN = norm(pn - d * dot(pn, d))
            // Index finger side of the hand, for a palm facing palmN: thumb side = fingers × palm on the left hand.
            val across = cross(d, palmN) * (if (s == "l") -1f else 1f)
            val (d0, a0) = frameOf()
            val full = Mat4.basisAlign(d0, a0, d, across)
            // Half of the twist belongs to the forearm, as in a real arm.
            val axis = norm(hand - elbow)
            val twist = twistAbout(full, axis) * 0.5f * w
            turn(ix("lowerarm_$s"), Mat4.mul(Mat4.axisAngle(axis, twist), Mat4.identity()).let { extra -> Mat4.mul(extra, currentTurn(delta[ix("lowerarm_$s")], ix("lowerarm_$s"), world)) })
            val (d1, a1) = frameOf()
            turn(ix("hand_$s"), partial(Mat4.basisAlign(d1, a1, d, across), w))
        }

        /** How clearly the drawing shows which way an elbow or knee points. */
        fun sure(drawn: V3) = (drawn.length() / 0.09f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        legs.forEachIndexed { k, r ->
            val s = r.sd.s
            val start = pos(r.start) + move
            // A free foot is lifted enough for its pointed toes to clear the floor.
            val toes = if (hasFloor(picA)) (0.02f + footLength * 0.85f * maxOf(0f, -shinDir(r).y) - (r.end + move).y).coerceIn(0f, 0.12f) else 0f
            val from = figures[i].legs[r.sd.legIndex].end; val to = figures[j].legs[r.sd.legIndex].end
            // Stepping out on the toes, or back in: over the floor, not along it.
            val steps = if (r.sd.standA != r.sd.standB && minOf(from.y, to.y) > ground - 8 && hasFloor(picA)) step(V3(x(from.x), 0f), V3(x(to.x), 0f)) else 0f
            val end = (r.end + move + V3(0f, toes * (1 - standing[k]))).lerp(footAim(r), standing[k]) + V3(0f, steps)
            val drawn = r.mid - (pos(r.start) + r.end) * 0.5f
            // Knees bend one way only, whatever the drawing says.
            val front = norm(cross(left, norm(end - start) * -1f))
            val back = dot(drawn, front)
            val pole = (if (view == View.SIDE && back < 0f) drawn - front * (2 * back) else drawn) +
                norm(front + left * (r.sd.sign * 0.2f)) * (0.1f * (1 - sure(drawn)) + 0.01f)
            var (knee, foot) = bend(start, end, thigh, shin, pole)
            fun ballOf(knee: V3, foot: V3): Pair<V3, V3> {
                val now = norm(pos(ix("ball_$s")) - pos(ix("foot_$s")))
                val point = if (hasFloor(picA)) 0.55f else 0.7f
                val free = norm(now * (1 - point) + norm(foot - knee) * point)
                val stand = standingFoot(Reach(r.sd, r.start, knee, foot))
                return stand to norm(free * (1 - standing[k]) + stand * standing[k])
            }
            // The real shin leans a little differently from the drawn one: the ankle rises until the ball of the foot is on the floor, not in it.
            if (hasFloor(picA)) repeat(3) {
                val sunk = 0.02f - (foot.y + ballOf(knee, foot).second.y * footLength)
                if (sunk > 0f) bend(start, foot + V3(0f, sunk), thigh, shin, pole).let { knee = it.first; foot = it.second }
            }
            // The thigh keeps its knee's axis across the body. In a deep crouch it folds right up against the trunk,
            // where the shortest turn could go around either way.
            val hip = ix("thigh_$s")
            val was = norm(pos(ix("calf_$s")) - pos(hip)); val will = norm(knee - start)
            fun square(d: V3) = norm(left - d * dot(left, d))
            turn(hip, Mat4.basisAlign(was, square(was), will, square(will)))
            fold("calf_$s", "foot_$s", knee - start, foot - knee)
            val (stand, way) = ballOf(knee, foot)
            aim("foot_$s", "ball_$s", way)
            // On the ball of the foot, the toes stay flat on the floor.
            if (standing[k] > 0.5f && stand.y < -0.6f) {
                val toe = ix("ball_$s")
                val lie = Mat4.fromTo(stand, norm(heading + V3(0f, -0.05f)))
                turn(toe, lie)
            }
        }

        val holdsWeight = if (how.gear == null) null else GearBody { pos(ix(it)) + move }
        arms.forEachIndexed { k, r ->
            val s = r.sd.s
            val start = pos(r.start) + move
            val carry = holdsWeight?.let { MoveGear.carry(how.gear, it, r.sd.sign, upperArm + foreArm, palm) }
            if (carry != null) {
                val down = norm(up * -1f + left * (r.sd.sign * 0.35f) + forward * (if (how.gear == Gear.DUMBBELLS) -0.3f else -0.1f))
                val (elbow, hand) = bend(start, carry.wrist, upperArm, foreArm, down)
                aim("upperarm_$s", "lowerarm_$s", elbow - start)
                fold("lowerarm_$s", "hand_$s", elbow - start, hand - elbow)
                turnHand(s, elbow, hand, carry.fingers, carry.palm, 1f)
                curl(s, if (how.gear == Gear.CLASP) RELAXED else 1f, ::turn, ::pos)
                return@forEachIndexed
            }
            // A hand leaves the floor, or lands on it, from above.
            val lands = (r.sd.holdA == Hold.FLOOR) != (r.sd.holdB == Hold.FLOOR)
            val straight = (r.end + move).lerp(handAim(r), holding[k]) + V3(0f, if (lands) 0.05f * sin(PI.toFloat() * t) else 0f)
            // Between the bar and the chest the hand passes in front of the shoulder, not through it.
            val near = (0.36f - (straight - start).length()).coerceAtLeast(0f)
            val end = straight + forward * (near * 4 * holding[k] * (1 - holding[k]))
            val drawn = r.mid - (pos(r.start) + r.end) * 0.5f
            val h = hold(r.sd)
            val open = left * (r.sd.sign * how.flare * (if (h == Hold.RAIL) 0.35f else 1f))
            val bent = drawn.length()
            // A nearly straight drawn arm says little about the elbow: it then points back, away from the chest.
            val sure = sure(drawn)
            val base = norm(drawn * (sure / maxOf(bent, 1e-3f)) + norm(forward * -1f + up * -0.3f) * (1 - sure))
            val pole = if (view == View.FRONT) norm(drawn + forward * -0.03f + left * (r.sd.sign * 0.02f)) else base + open
            var (elbow, hand) = bend(start, end, upperArm, foreArm, pole)
            // The wrist depends on how the forearm comes to the bar, and the forearm on where the wrist is.
            if ((h == Hold.BAR || h == Hold.RAIL || h == Hold.ROPE) && holding[k] > 0.01f) {
                val drawnGrip = handFrame(r, h).let { (d, pn) -> toBar(d, pn) }
                repeat(6) {
                    val real = handFrame(Reach(r.sd, r.start, elbow, hand), h).let { (d, pn) -> toBar(d, pn) }
                    val next = bend(start, end + (drawnGrip - real) * holding[k], upperArm, foreArm, pole)
                    elbow = next.first; hand = next.second
                }
            }
            aim("upperarm_$s", "lowerarm_$s", elbow - start)
            fold("lowerarm_$s", "hand_$s", elbow - start, hand - elbow)
            if (holding[k] > 0.01f) {
                val (d, pn) = handFrame(Reach(r.sd, r.start, elbow, hand), h)
                turnHand(s, elbow, hand, d, pn, holding[k])
            }
            val free = if (how.fists) 0.9f else RELAXED
            val closed = when (h) { Hold.NONE -> free; Hold.FLOOR -> if (how.grasp) 0.8f else 0.04f; Hold.ROPE -> 1f; else -> 1f }
            curl(s, free + (closed - free) * holding[k], ::turn, ::pos)
        }

        if (how.spin.isNotEmpty()) {
            val from = how.spin[i]
            // Coming back to the first position is the shortest way.
            val to = how.spin[j].let { if (j == 0) from + (it - from + 540f).mod(360f) - 180f else it }
            val now = (from + (to - from) * t) * PI.toFloat() / 180f
            if (now != 0f) {
                fun middle() = (pos(ix("upperarm_l")) + pos(ix("upperarm_r")) + pos(ix("thigh_l")) + pos(ix("thigh_r"))) * 0.25f + move
                val before = middle()
                val root = poser.parents.indexOfFirst { it < 0 }
                turn(root, Mat4.mul(Mat4.axisAngle(if (how.screw) up else V3(0f, 1f), now), currentTurn(delta[root], root, world)))
                move += before - middle()
            }
        }

        // Turning in the air happens around the vertical through the bar, or through the feet that took off.
        if (turned != 0f || flying != null) {
            val q = Mat4.axisAngle(V3(0f, 1f), turned * PI.toFloat() / 180f)
            val onBar = holds.flatten().any { it == Hold.BAR }
            val pivot = if (onBar) V3(x(barX()), 0f) else V3(x(feetAt[0].average().toFloat()) + footLength * 0.5f, 0f)
            val root = poser.parents.indexOfFirst { it < 0 }
            val o = pos(root) + move
            val was = currentTurn(delta[root], root, world)
            turn(root, Mat4.mul(q, was))
            move = Mat4.transformPoint(q, o - pivot) + pivot - pos(root)
            if (onBar && flying != null) {
                // Without the bar the body turns about itself, on its way from where it let go to where it catches.
                val body = ((pos(ix("upperarm_l")) + pos(ix("upperarm_r")) + pos(ix("thigh_l")) + pos(ix("thigh_r"))) * 0.25f).x + move.x
                val z = ((pos(ix("upperarm_l")) + pos(ix("upperarm_r")) + pos(ix("thigh_l")) + pos(ix("thigh_r"))) * 0.25f).z + move.z
                move += V3(flying - body, 0f, -z)
            }
        }
        return Frame(poser.locals(delta, scales), move, world)
    }

    /** The body's centre of mass, from the usual share of each part (Winter, Biomechanics of Human Movement). */
    private fun balance(pos: (Int) -> V3, arms: List<Triple<V3, V3, V3>>, legs: List<Triple<V3, V3, V3>>): V3 {
        val shoulders = (arms[0].first + arms[1].first) * 0.5f
        val hips = (legs[0].first + legs[1].first) * 0.5f
        var sum = pos(ix("Head")) * 0.081f + (shoulders + hips) * (0.5f * 0.497f)
        arms.forEach { (a, b, c) -> sum += (a + b) * (0.5f * 0.028f) + (b + c) * (0.5f * 0.016f) + c * 0.006f }
        legs.forEach { (a, b, c) -> sum += (a + b) * (0.5f * 0.1f) + (b + c) * (0.5f * 0.0465f) + c * 0.0145f }
        return sum
    }

    private fun barX() = guide.frames[0].props.first(::isRod).a.x

    /** The world rotation that joint [k]'s own delta stands for. */
    private fun currentTurn(d: FloatArray, k: Int, world: List<FloatArray>): FloatArray {
        val after = Mat4.rotationPart(world[k])
        val before = Mat4.mul(after, Mat4.transpose(d))
        return Mat4.mul(after, Mat4.transpose(before))
    }

    private fun twistAbout(q: FloatArray, axis: V3): Float {
        val side = AvatarRig.norm(if (abs(axis.y) < 0.9f) AvatarRig.cross(axis, V3(0f, 1f)) else AvatarRig.cross(axis, V3(1f, 0f)))
        val r = Mat4.transformPoint(q, side)
        val p = AvatarRig.norm(r - axis * AvatarRig.dot(r, axis))
        return atan2(AvatarRig.dot(AvatarRig.cross(side, p), axis), AvatarRig.dot(side, p))
    }

    /** The rotation [q], done only [w] of the way. */
    private fun partial(q: FloatArray, w: Float): FloatArray {
        if (w > 0.999f) return q
        val c = ((q[0] + q[5] + q[10] - 1) / 2).coerceIn(-1f, 1f)
        val a = acos(c)
        if (a < 1e-3f) return q
        val axis = AvatarRig.norm(V3(q[6] - q[9], q[8] - q[2], q[1] - q[4]))
        return Mat4.axisAngle(axis, a * w)
    }

    private fun curl(s: String, amount: Float, turn: (Int, FloatArray?) -> Unit, pos: (Int) -> V3) {
        val hand = pos(ix("hand_$s"))
        val fingers = AvatarRig.norm(pos(ix("middle_01_$s")) - hand)
        val across = AvatarRig.norm(pos(ix("index_01_$s")) - pos(ix("pinky_01_$s")))
        // Bending the fingers toward the palm is a turn about the knuckle line.
        val axis = across * (if (s == "l") -1f else 1f)
        fun mix(relaxed: Float, closed: Float) = (if (amount < RELAXED) relaxed * amount / RELAXED else relaxed + (closed - relaxed) * (amount - RELAXED) / (1 - RELAXED)) * PI.toFloat() / 180f
        FINGERS.forEach { (name, bends) ->
            for (j in 0..2) {
                val k = ix("${name}_0${j + 1}_$s")
                if (k < 0) continue
                turn(k, Mat4.axisAngle(axis, mix(bends[j], bends[j + 3])))
            }
        }
        // The thumb goes around the other side of the bar, until its tip lies against the fingers.
        val inward = AvatarRig.cross(axis, fingers)
        val closed = ((amount - RELAXED) / (1 - RELAXED)).coerceIn(0f, 1f)
        val hinge = AvatarRig.norm(fingers * (if (s == "l") 1f else -1f) + axis * 0.8f)
        val ways = listOf(
            fingers * 0.75f + inward * 0.55f + across * 0.35f,
            fingers * 0.35f + inward * 0.95f - across * 0.25f,
            fingers * 0.95f + inward * 0.45f - across * 0.45f,
        ).map { AvatarRig.norm(it) }
        for (j in 0..2) {
            val k = ix("thumb_0${j + 1}_$s")
            if (k < 0) continue
            turn(k, Mat4.axisAngle(hinge, THUMB[j] * minOf(amount / RELAXED, 1f) * PI.toFloat() / 180f))
            if (closed == 0f) continue
            // The last joint has no joint after it: it points the way the one before it does.
            val from = if (j < 2) pos(ix("thumb_0${j + 2}_$s")) - pos(k) else pos(k) - pos(ix("thumb_02_$s"))
            val now = AvatarRig.norm(from)
            turn(k, Mat4.fromTo(now, AvatarRig.norm(now * (1 - closed) + ways[j] * closed)))
        }
    }

    // --- equipment ---

    private fun equipment(): List<MoveProp> {
        val pic = guide.frames[0]
        val out = mutableListOf<MoveProp>()
        // Wide enough for the posts to stand clear of the body.
        val half = 0.9f
        if (how.rolls) {
            // A line on the floor to roll along, with a mark every half metre.
            out += MoveProp.Slab(V3(0f, 0.002f), V3(9f, 0.004f, 0.05f))
            for (k in -9..9) out += MoveProp.Slab(V3(k * 0.5f, 0.002f), V3(0.03f, 0.004f, 0.3f))
        }
        fun bar(at: V3, alongX: Boolean) {
            val d = if (alongX) V3(half, 0f) else V3(0f, 0f, half)
            out += MoveProp.Tube(at - d, at + d, 0.017f)
            listOf(at - d, at + d).forEach { out += MoveProp.Tube(V3(it.x, 0f, it.z), it, 0.024f) }
        }
        val hand = figures[0].arms[0].end
        val straps = if (how.gear == Gear.HIGH_BAND) emptyList() else pic.props.filter { isUpright(it) && it.a.y < 10 && it.width < 2f }
        around(out)
        pic.props.forEach { p ->
            when {
                isFloor(p) -> Unit
                // They move with the hands: see [carried].
                how.gear == Gear.RINGS || how.gear == Gear.WHEEL || how.gear == Gear.JUMP_ROPE -> Unit
                // The wall bars, the table and the wall behind the back are built by [around].
                how.around != null -> Unit
                how.rope && isUpright(p) -> {
                    val top = y(p.a.y) + lift; val end = maxOf(y(p.b.y) + lift, 0.03f)
                    val z = if (view == View.FRONT) 0f else shoulderHalf * how.hands
                    for (side in if (z < 0.05f) listOf(0f) else listOf(-z, z)) out += MoveProp.Tube(V3(x(p.a.x), top, side), V3(x(p.a.x), end, side), 0.018f, soft = true)
                }
                (how.gear == Gear.FOOT_BAND || how.gear == Gear.HIP_BAND || how.gear == Gear.HIGH_BAND) && p.width < 2.5f && !isRod(p) -> Unit
                // The sole of a foot on its toes.
                hasFloor(pic) && hypot(p.a.x - p.b.x, p.a.y - p.b.y) < 9f && !isRod(p) && maxOf(p.a.y, p.b.y) >= ground - 1f -> Unit
                how.pole -> out += MoveProp.Tube(V3(x(p.a.x), 0f), V3(x(p.a.x), 2.6f), 0.03f)
                isRod(p) && how.rings -> for (side in listOf(-1f, 1f)) ring(V3(x(p.a.x), y(p.a.y) + lift, side * shoulderHalf * how.hands), out, facing = true)
                isRod(p) -> if (p.width > 8f * 0.5f) bar(V3(x(p.a.x), y(p.a.y) + lift), alongX = false)
                straps.isNotEmpty() && isLevel(p) && view == View.FRONT -> ring(V3(x((p.a.x + p.b.x) / 2), y(p.a.y) + lift), out, facing = true)
                straps.isNotEmpty() && isLevel(p) -> for (side in listOf(-1f, 1f)) ring(V3(x(hand.x), y(p.a.y) + lift, side * shoulderHalf * how.hands), out, facing = false)
                p in straps -> Unit
                isSeat(p, pic) -> {
                    val top = y(p.a.y) + 0.03f
                    val c = (x(p.a.x) + x(p.b.x)) / 2 + how.bench; val w = x(p.b.x) - x(p.a.x)
                    if (how.solid) out += MoveProp.Slab(V3(c, top / 2), V3(w, top, 0.6f))
                    else {
                        val wide = if (how.grasp) NARROW_BENCH else 0.72f
                        out += MoveProp.Slab(V3(c, top - 0.035f), V3(w, 0.07f, wide))
                        for (ex in listOf(c - w / 2 + 0.05f, c + w / 2 - 0.05f)) for (z in listOf(0.06f - wide / 2, wide / 2 - 0.06f)) out += MoveProp.Tube(V3(ex, 0f, z), V3(ex, top - 0.06f, z), 0.018f)
                    }
                }
                isLevel(p) && how.barAcross -> if (out.isEmpty()) bar(V3(x(hand.x), y(p.a.y) + lift), alongX = false)
                isLevel(p) && view == View.FRONT -> bar(V3(0f, y(p.a.y) + lift), alongX = true)
                isLevel(p) -> for (side in listOf(-1f, 1f)) {
                    val z = side * shoulderHalf * how.hands
                    val a = V3(x(p.a.x) - 0.12f, y(p.a.y) + lift, z); val b = V3(x(p.b.x) + 0.12f, y(p.a.y) + lift, z)
                    out += MoveProp.Tube(a, b, 0.02f)
                    listOf(a + V3(0.05f, 0f), b - V3(0.05f, 0f)).forEach { out += MoveProp.Tube(V3(it.x, 0f, z), it, 0.02f) }
                }
                isUpright(p) && p.a.y < 10 -> out += MoveProp.Slab(V3(reach() + 0.05f, 1.15f), V3(0.08f, 2.3f, 1.5f))
                isUpright(p) || isLevel(p) -> Unit
                else -> out += MoveProp.Slab(V3(x((p.a.x + p.b.x) / 2), 0.02f), V3(0.2f, 0.04f, 0.3f))
            }
        }
        return out
    }

    private fun around(out: MutableList<MoveProp>) {
        fun solved() = guide.frames.indices.map { body(solve(it, it, 0f, 0f)) }
        when (how.around) {
            null -> Unit
            Around.TABLE -> {
                // The hands hold its edge, the legs are under it.
                val edge = guide.frames[0].props.first(::isRod).a
                val top = y(edge.y) + lift
                val right = x(edge.x) + 0.02f; val long = 1.5f
                out += MoveProp.Slab(V3(right - long / 2, top + 0.002f), V3(long, 0.035f, 0.9f))
                for (ex in listOf(right - 0.08f, right - long + 0.08f)) for (z in listOf(-0.4f, 0.4f)) out += MoveProp.Tube(V3(ex, 0f, z), V3(ex, top, z), 0.025f)
            }
            Around.BOX -> {
                val feet = solved()[0].let { b -> listOf("ball_l", "ball_r", "foot_l", "foot_r").map(b::at) }
                val top = feet.minOf { it.y } - 0.02f
                out += MoveProp.Slab(V3(feet.map { it.x }.average().toFloat(), top / 2, feet.map { it.z }.average().toFloat()), V3(0.6f, top, 0.45f))
            }
            Around.WALL_BARS -> {
                val rod = guide.frames[0].props.first(::isRod).a
                val top = V3(x(rod.x), y(rod.y) + lift)
                val wall = top.x - 0.2f
                val half = 0.45f
                out += MoveProp.Tube(top - V3(0f, 0f, half), top + V3(0f, 0f, half), 0.017f)
                for (z in listOf(-half, half)) {
                    out += MoveProp.Tube(V3(wall, 0f, z), V3(wall, top.y + 0.1f, z), 0.03f)
                    out += MoveProp.Tube(V3(wall, top.y, z), V3(top.x, top.y, z), 0.02f)
                }
                var h = top.y - 0.2f
                while (h > 0.1f) { out += MoveProp.Tube(V3(wall, h, -half), V3(wall, h, half), 0.017f); h -= 0.2f }
            }
            Around.WALL_BEHIND -> {
                val near = solved().minOf { b ->
                    minOf(listOf("ball_l", "ball_r", "foot_l", "foot_r").minOf { b.at(it).x } - 0.05f, listOf(b.shoulders, b.hips).minOf { it.x - 0.115f * maxOf(0f, b.up.y) })
                }
                out += MoveProp.Slab(V3(near - 0.04f, 1.15f), V3(0.08f, 2.3f, 1.5f))
            }
        }
    }

    /** The wall stands where the hands or feet touch it. */
    private fun reach(): Float = guide.frames.indices.maxOf { i ->
        val f = solve(i, i, 0f, 0f)
        listOf("index_03_l", "index_03_r", "foot_l", "foot_r", "ball_l", "ball_r").maxOf { at(f.world, it).x + f.offset.x }
    }

    /** [facing]: the ring hangs square to the way the athlete looks, as in a pull-up; otherwise along it, as in a dip. */
    private fun ring(grip: V3, out: MutableList<MoveProp>, facing: Boolean) {
        val r = 0.11f
        val c = grip + V3(0f, r)
        fun on(k: Int) = (k * 2 * PI.toFloat() / RING_PARTS).let { c + (if (facing) V3(0f, -r * cos(it), r * sin(it)) else V3(r * sin(it), -r * cos(it))) }
        for (k in 0 until RING_PARTS) out += MoveProp.Tube(on(k), on(k + 1), 0.014f)
        out += MoveProp.Tube(c + V3(0f, r), V3(c.x, maxOf(c.y + 1.1f, 2.6f), c.z), 0.008f)
    }

    // --- showing it ---

    /** The space the body passes through, from corner to corner. */
    val space: Pair<V3, V3> by lazy {
        val points = (0 until SAMPLES).flatMap { s ->
            val f = at(loopMillis * s / SAMPLES)
            val gear = carried(loopMillis * s / SAMPLES, f).filterIsInstance<MoveProp.Tube>().filter { !it.soft || how.gear == Gear.JUMP_ROPE }.flatMap { listOf(it.a, it.b) }
            names.indices.filter { poser.parents[it] >= 0 }.map { at(f.world, names[it]) + f.offset } + gear
        }
        fun side(pick: (V3) -> Float) = points.minOf(pick) - SKIN to points.maxOf(pick) + SKIN
        val x = side { it.x }; val y = side { it.y }; val z = side { it.z }
        V3(x.first, maxOf(0f, y.first), z.first) to V3(x.second, y.second, z.second)
    }

    /** The best place to watch from, as an angle in radians around the athlete. Zero looks straight at the drawing. */
    val lookFrom: Float = when {
        // Something stands behind the movement on the right: look from the left.
        props.any { it is MoveProp.Slab && it.size.y > 2f } -> if (how.around == Around.WALL_BEHIND) 0.5f else -0.5f
        // Hands or feet that move apart are seen better from the front.
        how.feetWide.isNotEmpty() || how.wide.isNotEmpty() -> 1f
        view == View.FRONT -> 0.25f
        view == View.ARCHER_PUSHUP -> 1.2f
        // Under a bar, more from the front, so that the near post doesn't hide the body. A long, level body needs the side.
        holds.any { Hold.BAR in it } -> if (space.second.x - space.first.x > 1.5f) 0.6f else 0.85f
        else -> 0.5f
    }

    /** The moments of the drawn positions, to show one after the other when nothing should move. */
    val positions: List<Int> = guide.times.runningFold(0) { a, b -> a + b }.dropLast(1).ifEmpty { listOf(0) }

    companion object {
        private const val TURN = 2 * PI.toFloat()
        private const val SAMPLES = 24
        /** From the joints to the skin, the top of the head included. */
        private const val SKIN = 0.14f

        /** Height of the ankles of someone on their toes, in metres. */
        private const val ARCHER_ANKLE = 0.12f
        private const val RELAXED = 0.3f
        /** How much of the forearm's way around the bar the hand follows. */
        private const val ROLL = 0.64f
        /** A hand or foot that moves less than this from one drawing to the next has not moved, in metres. */
        private const val STEP = 0.2f
        /** A straight arm in the drawings. */
        private const val DRAWN_ARM = 25f
        /** From the middle of the body to its front, at the chest, belly and thighs, with the bar's own thickness, in metres. */
        const val CHEST = 0.15f
        const val BELLY = 0.13f
        const val THIGH = 0.11f
        /** Extra distance from the bar during a full turn, in metres. */
        private const val TURNING_ROOM = 0.2f
        /** Straight pieces of a gymnastics ring: enough to look round, few enough to stay light. */
        private const val RING_PARTS = 20
        /** A bench that a hand can hold by its edge, in metres. */
        private const val NARROW_BENCH = 0.34f
        private val SOFTEN = listOf(-50, -25, 0, 25, 50)

        /**
         * Finger bends in degrees, knuckle to tip: relaxed, then closed around a bar.
         * Values from the "Rail" clip of Handcraft by Kevin Ngo (MIT), see docs/ASSETS.md.
         */
        private val FINGERS = mapOf(
            "index" to floatArrayOf(12f, 19f, 9f, 29f, 86f, 51f),
            "middle" to floatArrayOf(17f, 24f, 12f, 45f, 85f, 52f),
            "ring" to floatArrayOf(21f, 28f, 13f, 37f, 83f, 50f),
            "pinky" to floatArrayOf(25f, 31f, 14f, 10f, 75f, 52f),
        )
        private val THUMB = floatArrayOf(19f, 18f, 13f)

        private val details: Map<String, How> = buildMap {
            put("pushup", How(hands = 1.2f))
            put("incline_pushup", How(hands = 1.2f, bench = 0.17f))
            put("wide_pushup", How(hands = 1.8f, flare = 0.9f))
            put("diamond_pushup", How(hands = 0.32f, flare = 0.25f))
            put("pseudo_planche_pushup", How(hands = 1.1f, out = 60f, flare = 0.15f))
            put("planche_lean", How(hands = 1.1f, out = 60f))
            listOf("dead_bug", "lying_leg_raise", "glute_bridge", "hollow_hold").forEach { put(it, How(hands = 1.35f)) }
            put("plank", How(hands = 1f, flare = 0.05f, hollow = 0.3f))
            put("dragon_flag", How(grasp = true, hollow = 0.15f))
            put("handstand", How(hollow = 0.2f))
            put("australian_row", How(flip = true, hands = 1.2f))
            put("back_lever", How(flip = true, barAcross = true, hands = 1.1f, hollow = 0.2f))
            put("front_lever", How(barAcross = true, hands = 1.1f, hollow = 0.2f))
            put("wall_handstand", How(flip = true, hands = 1.15f, balance = 0f, hollow = 0.15f))
            put("straddle_planche", How(flip = true, out = 45f, straddle = true))
            put("full_planche", How(flip = true, out = 45f))
            put("maltese", How(flip = true, hands = 2.6f, out = 70f))
            put("human_flag", How(pole = true))
            put("chinup", How(hands = 0.95f, palmsToFace = true, flare = 0.15f))
            put("flexed_arm_hang", How(hands = 0.95f, palmsToFace = true, flare = 0.15f))
            put("ring_pullup", How(rings = true, hands = 1.1f))
            put("wide_pullup", How(hands = 1.75f, flare = 0.9f))
            listOf("bar_dip", "ring_dip", "ring_support_hold").forEach { put(it, How(hands = 1.2f, flare = 0.3f)) }
            put("cartwheel", How(rolls = true))
            put("box_jump", How(solid = true))
            put("v_sit", How(hands = 1.25f))
            put("bench_dip", How(hands = 1.2f, flare = 0.1f))
            put("jump_180", How(turn = 180, turnFrom = 0.45f, turnTo = 1.55f))
            put("jump_360", How(turn = 360, turnFrom = 0.45f, turnTo = 1.55f))
            put("pullup_360", How(turn = 360, turnFrom = 1f, turnTo = 3f, balance = 0f))
            listOf("bar_swing", "swing_lift", "explosive_pullup", "bar_muscle_up", "muscle_up_burpee", "wall_hspu").forEach { put(it, How(balance = 0f)) }
            put("swing_180", How(turn = 180, turnFrom = 3f, turnTo = 5f, balance = 0f))
            put("swing_360", How(turn = 360, turnFrom = 3f, turnTo = 5f, balance = 0f))
            put("swing_90", How(balance = 0f, spin = listOf(0f, 0f, 0f, 0f, 45f, 90f, 90f, 0f)))
            put("swing_270", How(balance = 0f, spin = listOf(0f, 0f, 0f, 0f, 140f, 270f, 270f, 360f)))
            listOf("high_knees", "march_in_place").forEach { put(it, How(fists = true)) }
            listOf("air_squat", "squat_jump").forEach { put(it, How(feet = 1.7f)) }
            // Parallel bars and parallettes.
            listOf("support_hold", "pbar_l_sit", "pbar_knee_raise", "dip_hold", "pbar_swing", "swing_dip", "bar_walk", "pbar_handstand", "pbar_hspu", "impossible_dip").forEach { put(it, How(hands = 1.2f, flare = 0.3f)) }
            put("pbar_shoulder_stand", How(hands = 1.3f, flare = 1f))
            put("pbar_row", How(flip = true, hands = 1.3f))
            listOf("straddle_planche_pushup", "one_arm_planche").forEach { put(it, How(straddle = true)) }
            put("straddle_l_sit", How(hands = 0.5f, straddle = true))
            // Rings.
            listOf("ring_l_sit", "ring_muscle_up", "ring_strict_muscle_up", "ring_handstand", "ring_shoulder_stand", "ring_planche", "inverted_hang", "back_lever_pullout", "skin_the_cat", "german_hang", "back_lever_tuck", "ring_pistol", "ring_pushup", "ring_triceps_extension", "ring_rollout", "pelican_curl").forEach { put(it, How(hands = 1.2f, flare = 0.3f)) }
            listOf("ring_row", "ring_face_pull").forEach { put(it, How(flip = true, hands = 1.2f)) }
            put("ring_curl", How(flip = true, hands = 1.1f, palmsToFace = true))
            // Bars.
            put("korean_dip", How(hands = 1.3f))
            put("hefesto", How(hands = 1.3f, palmsToFace = true))
            put("reverse_planche", How(hands = 1.3f, palmsToFace = true))
            listOf("straddle_front_lever", "straddle_back_lever").forEach { put(it, How(hands = 1.1f, straddle = true)) }
            put("wall_bar_leg_raise", How(hands = 1.1f))
            put("swing_540", How(turn = 540, turnFrom = 3f, turnTo = 5f, balance = 0f))
            put("swing_720", How(turn = 720, turnFrom = 2.6f, turnTo = 5.6f, balance = 0f))
            put("alley_oop", How(balance = 0f, spin = listOf(0f, 0f, 0f, 0f, 45f, 90f, 90f, 0f)))
            put("shrimp_flip", How(balance = 0f))
            put("gienger", How(balance = 0f, spin = listOf(0f, 0f, 0f, 0f, 70f, 180f, 0f, 0f), screw = true, swapFrom = 6))
            put("shoulder_flag", How(pole = true, poleAtNeck = true))
            put("muscle_up_360", How(turn = 360, turnFrom = 3.2f, turnTo = 4.9f, balance = 0f))
            listOf("human_flag_tuck", "straddle_flag", "vertical_flag").forEach { put(it, How(pole = true)) }
            // Floor.
            listOf("headstand", "frog_stand").forEach { put(it, How(hands = 1.2f, flare = 0.2f)) }
            put("table_row", How(flip = true, hands = 1.2f))
            put("scapula_pushup", How(hands = 1.2f))
            put("burpee_box_jump", How(solid = true))
            // Momentum, a turn over the bar or a lean carries these: the weight isn't kept in line with the hands.
            listOf(
                "back_hip_circle", "back_lever_pullout", "bar_kip", "giant_swing", "hefesto", "kipping_muscle_up", "korean_dip", "lsit_muscle_up", "negative_muscle_up", "pelican_curl",
                "pull_over", "ring_muscle_up", "ring_strict_muscle_up", "strict_muscle_up", "russian_dip", "skin_the_cat", "pbar_swing", "swing_dip", "deficit_hspu", "forearm_stand", "hollow_back", "tiger_bend",
            ).forEach { put(it, (get(it) ?: How()).copy(balance = 0f)) }
            gear()
        }

        /** Moves whose equipment moves with the athlete, or that need more than their drawing says. */
        private fun MutableMap<String, How>.gear() {
            fun like(id: String, base: String, gear: Gear) = put(id, (get(base) ?: How()).copy(gear = gear))
            listOf("weighted_pullup" to "pullup", "weighted_chinup" to "chinup", "weighted_hang" to "dead_hang", "weighted_dip" to "bar_dip", "weighted_ring_dip" to "ring_dip").forEach { (id, base) -> like(id, base, Gear.BELT) }
            like("weighted_muscle_up", "strict_muscle_up", Gear.BACK_PLATE)
            like("weighted_row", "pbar_row", Gear.CHEST_PLATE)
            like("weighted_pushup", "pushup", Gear.BACK_PLATE)
            like("weighted_plank", "plank", Gear.HIP_PLATE)
            like("weighted_pistol", "pistol_squat", Gear.GOBLET)
            listOf("weighted_split_squat" to "bulgarian_split_squat", "weighted_lunge" to "lunge", "weighted_calf_raise" to "calf_raise").forEach { (id, base) -> like(id, base, Gear.DUMBBELLS) }
            like("weighted_leg_raise", "hanging_leg_raise", Gear.ANKLE_WEIGHTS)
            put("barbell_squat", How(feet = 1.6f, gear = Gear.BARBELL))
            // Bands.
            put("band_pullup", How(gear = Gear.FOOT_BAND))
            put("band_muscle_up", How(gear = Gear.FOOT_BAND, balance = 0f))
            like("band_front_lever", "front_lever", Gear.HIP_BAND)
            put("band_planche", How(hands = 1.2f, flare = 0.3f, gear = Gear.HIGH_BAND))
            // Rings that move.
            put("ring_rollout", How(hands = 1.2f, flare = 0.3f, gear = Gear.RINGS))
            listOf("iron_cross", "inverted_cross", "ring_archer_pullup", "cross_pull", "butterfly", "bulgarian_dip").forEach { put(it, (get(it) ?: How()).copy(gear = Gear.RINGS)) }
            listOf("cross_pull", "butterfly").forEach { put(it, getValue(it).copy(locked = true)) }
            put("assisted_cross", How(gear = Gear.RINGS, around = Around.BOX))
            put("l_cross", How(gear = Gear.RINGS, legsForward = true))
            put("azarian", How(flip = true, gear = Gear.RINGS, wide = listOf(1.2f, 1.2f, WIDE, WIDE).map { it to it }))
            put("nakayama", How(gear = Gear.RINGS, wide = listOf(1.2f, 1.2f, WIDE, WIDE).map { it to it }))
            put("ring_fly", How(flare = 0.3f, gear = Gear.RINGS, wide = listOf(1f, 1f, 2.7f, 2.7f).map { it to it }))
            put("bulgarian_pushup", How(flare = 1f, gear = Gear.RINGS, wide = listOf(1.2f, 1.2f, 2f, 2f).map { it to it }))
            put("ring_archer_pushup", How(flare = 0.6f, gear = Gear.RINGS, wide = listOf(1.2f to 1.2f, 1.2f to 3f, 1.2f to 1.2f, 3f to 1.2f)))
            // Ropes and towels.
            listOf("towel_hang", "towel_pullup").forEach { put(it, How(hands = 1f, rope = true)) }
            put("assisted_one_arm_pullup", How(rope = true))
            listOf("rope_climb", "lsit_rope_climb").forEach { put(it, How(hands = 0f, rope = true)) }
            put("jump_rope", How(gear = Gear.JUMP_ROPE, fists = true))
            // Floor, walls and furniture.
            put("ab_wheel", How(hands = 0.5f, gear = Gear.WHEEL))
            put("table_row", How(flip = true, hands = 1.2f, around = Around.TABLE))
            put("wall_bar_leg_raise", How(hands = 1.1f, around = Around.WALL_BARS))
            listOf("wall_walk", "wall_sit").forEach { put(it, How(around = Around.WALL_BEHIND)) }
            put("tibialis_raise", How(around = Around.WALL_BEHIND, toes = listOf(0f, 0f, 28f, 28f)))
            listOf("bridge", "bridge_pushup").forEach { put(it, How(hollow = -0.7f)) }
            put("commando_pullup", How(hands = 0.1f))
            put("plank_jack", How(feetWide = listOf(1f, 4.2f)))
            put("russian_twist", How(gear = Gear.CLASP, twist = listOf(0f, 50f, 0f, -50f)))
        }

        /** Arms opened to the sides, as a distance between the hands compared with the shoulders. */
        private const val WIDE = 4.2f

        /** Whether the 3D athlete can perform this exercise. */
        fun canShow(exerciseId: String): Boolean = MoveGuides.of(exerciseId) != null

        /** Null when [canShow] is false. */
        fun of(exerciseId: String, poser: HumanPoser, scales: Map<String, Pair<Float, Float>> = emptyMap()): MoveMotion? {
            if (!canShow(exerciseId)) return null
            val guide = MoveGuides.staged(exerciseId) ?: return null
            return MoveMotion(poser, guide, details[exerciseId] ?: How(), scales)
        }
    }
}
