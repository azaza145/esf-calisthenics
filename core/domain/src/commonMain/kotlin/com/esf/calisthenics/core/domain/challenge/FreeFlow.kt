package com.esf.calisthenics.core.domain.challenge

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI

/** The movements of Free Flow. [exercise] is the one of the catalog that goes in the training history. */
enum class FlowMove(val title: String, val exercise: String?, val hold: Boolean = false, /** False: only there to correct a name, the camera never says it. */ val guessed: Boolean = true) {
    PUSH_UP("Push-ups", "pushup"), PIKE_PUSH_UP("Pike push-ups", "pike_pushup"), HANDSTAND_PUSH_UP("Handstand push-ups", "wall_hspu"),
    DIP("Dips", "bar_dip"), BENCH_DIP("Bench dips", "bench_dip"),
    PULL_UP("Pull-ups", "pullup"), CHIN_UP("Chin-ups", "chinup", guessed = false), MUSCLE_UP("Muscle-ups", "bar_muscle_up"), ROW("Body rows", "australian_row"),
    KNEE_RAISE("Hanging knee raises", "hanging_knee_raise"), LEG_RAISE("Hanging leg raises", "hanging_leg_raise"),
    SQUAT("Squats", "air_squat"), PISTOL("Pistol squats", "pistol_squat"), LUNGE("Lunges", "lunge"),
    JUMPING_JACK("Jumping jacks", "jumping_jack"), BURPEE("Burpees", "burpee"),
    SIT_UP("Sit-ups", null), CRUNCH("Crunches", "crunch"), GLUTE_BRIDGE("Glute bridges", "glute_bridge"),
    PLANK("Plank", "plank", true), HANDSTAND("Handstand", "handstand", true), PLANCHE("Planche", "full_planche", true), ELBOW_LEVER("Elbow lever", "elbow_lever", true),
    HANG("Dead hang", "dead_hang", true), LEVER("Front lever", "front_lever", true), BACK_LEVER("Back lever", "back_lever", true, guessed = false), L_SIT("L-sit", "l_sit", true),
    ;
    /** Nothing in daily life looks like it: one rep is enough to start a set. */
    val sure: Boolean get() = this == PULL_UP || this == MUSCLE_UP || this == HANDSTAND_PUSH_UP
}

/** One picture: where the body is. y grows downward, x and y have the same unit. */
internal class FlowFrame(lm: List<Landmark>, val t: Long, /** The length of the body from shoulder to foot: the ruler for everything else. */ val unit: Double) {
    class P(val x: Double, val y: Double)

    private fun both(l: Landmark, r: Landmark): P {
        val a = l.visibility.coerceAtLeast(0.01); val b = r.visibility.coerceAtLeast(0.01)
        return P((l.x * a + r.x * b) / (a + b), (l.y * a + r.y * b) / (a + b))
    }
    /** Left and right. A limb behind the body borrows the place of the other one. */
    private fun pair(l: Landmark, r: Landmark): List<P> {
        val a = if (l.visibility < SEEN && r.visibility >= SEEN) r else l
        val b = if (r.visibility < SEEN && l.visibility >= SEEN) l else r
        return listOf(P(a.x, a.y), P(b.x, b.y))
    }

    val shoulder = both(lm[PoseIndex.L_SHOULDER], lm[PoseIndex.R_SHOULDER])
    val hip = both(lm[PoseIndex.L_HIP], lm[PoseIndex.R_HIP])
    val nose = P(lm[PoseIndex.NOSE].x, lm[PoseIndex.NOSE].y)
    val elbows = pair(lm[PoseIndex.L_ELBOW], lm[PoseIndex.R_ELBOW])
    val wrists = pair(lm[PoseIndex.L_WRIST], lm[PoseIndex.R_WRIST])
    val knees = pair(lm[PoseIndex.L_KNEE], lm[PoseIndex.R_KNEE])
    val ankles = pair(lm[PoseIndex.L_ANKLE], lm[PoseIndex.R_ANKLE])

    /** The 13 points of [PoseIndex.BODY], in that order. */
    val points: List<P> = listOf(nose) + pair(lm[PoseIndex.L_SHOULDER], lm[PoseIndex.R_SHOULDER]) + elbows + wrists + pair(lm[PoseIndex.L_HIP], lm[PoseIndex.R_HIP]) + knees + ankles

    val joints = Joints(lm, unit)
    val wristY = wrists.sumOf { it.y } / 2
    val floor = ankles.maxOf { it.y }

    /** How far the shoulders are above the hands, in body lengths. */
    val overHands = (wristY - shoulder.y) / unit
    /** The same for the higher hand alone: with one hand on the bar, the other one says nothing. */
    val overTopHand = (wrists.minOf { it.y } - shoulder.y) / unit
    /** How far the hips are above the lower foot. */
    val hipHeight = (floor - hip.y) / unit
    val shoulderHeight = (floor - shoulder.y) / unit
    /** 90 for an upright trunk, 0 for a level one, -90 upside down. */
    val trunk = atan2(hip.y - shoulder.y, abs(hip.x - shoulder.x)) * 180 / PI

    /** How far the hips hang under the straight line from shoulders to feet, in body lengths; less than 0: hips up. Null when seen from the front. */
    val sag: Double? = P(ankles.sumOf { it.x } / 2, ankles.sumOf { it.y } / 2).let { foot ->
        val wide = foot.x - shoulder.x
        if (abs(wide) < 0.4 * unit) null else (hip.y - shoulder.y - (hip.x - shoulder.x) / wide * (foot.y - shoulder.y)) / unit
    }

    fun straightLeg(i: Int) = angle(hip, knees[i], ankles[i]) > 150

    companion object {
        const val SEEN = 0.35
        fun angle(a: P, b: P, c: P) = PoseMath.angle(Landmark(a.x, a.y), Landmark(b.x, b.y), Landmark(c.x, c.y))
        fun length(lm: List<Landmark>): Double {
            fun d(a: Int, b: Int) = hypot(lm[a].x - lm[b].x, lm[a].y - lm[b].y)
            fun leg(s: PoseMath.Side) = d(s.shoulder, s.hip) + d(s.hip, s.knee) + d(s.knee, s.ankle)
            return maxOf(leg(PoseMath.Side.LEFT), leg(PoseMath.Side.RIGHT))
        }
    }
}

/** One movement there and back, and what it was. */
class FlowRep(
    val move: FlowMove, val startMs: Long, val endMs: Long, /** False: only half of the way. */ val counted: Boolean = true,
    /** How far the body went, in body lengths. 0: not measured. */ val depth: Double = 0.0,
    /** See FlowFrame.sag, in the middle of the rep. */ val sag: Double? = null,
    val joints: RepJoints? = null,
    val tempo: RepTempo? = null,
    /** Pull-ups and dips: how far the hips went to and fro under the hands, in body lengths, and how far the legs kicked, in degrees. */
    val swing: Double? = null, val kick: Double? = null,
    val trace: RepTrace? = null,
) {
    internal fun with(trace: RepTrace?) = FlowRep(move, startMs, endMs, counted, depth, sag, joints, tempo, swing, kick, trace)
}

/** Follows one signal of the body and says, at each turn back, what the body did in between. */
internal abstract class FlowSense(private val attempt: Double, private val signal: (FlowFrame) -> Double) {
    /** While at rest: the signal of the last moments. Its lowest point is the start of the next rep, so a glitch or a step is soon forgotten. */
    private val rest = ArrayDeque<Pair<Long, Double>>()
    private var out = false
    private var high = 0.0

    private fun turn(x: Double, t: Long): Turn? {
        val low = rest.minByOrNull { it.second }
        if (!out || low == null) {
            rest.addLast(t to x)
            while (rest.first().first < t - REST_MS) rest.removeFirst()
            if (low != null && x - low.second > attempt) { out = true; high = x }
            return null
        }
        high = maxOf(high, x)
        val range = high - low.second
        val late = t - low.first > LONGEST_MS
        if (!late && high - x <= 0.6 * range) return null
        out = false
        rest.clear(); rest.addLast(t to x)
        return if (late) null else Turn(low.first, t, range)
    }

    fun feed(f: FlowFrame, past: List<FlowFrame>): FlowRep? {
        val turn = turn(signal(f), f.t) ?: return null
        val during = past.filter { it.t in turn.startMs..turn.endMs }
        if (during.size < 4 || turn.endMs - turn.startMs < 350) return null
        return judge(turn, during)?.let { (move, full) ->
            val hangs = move == FlowMove.PULL_UP || move == FlowMove.DIP
            FlowRep(
                move, turn.startMs, turn.endMs, full, turn.range, during.mapNotNull { it.sag }.sorted().let { it.getOrNull(it.size / 2) }, RepJoints(during),
                lowersFirst?.let { RepTempo.of(during.map { f -> f.t to signal(f) }, turn.range, it) },
                swing = if (hangs) during.travel { f -> (f.hip.x - f.wrists.sumOf { it.x } / 2) / f.unit } else null,
                kick = if (hangs) (0..1).mapNotNull { side -> during.mapNotNull { it.joints.angles[Joint.HIP.ordinal][side] }.takeIf { it.size > 0.8 * during.size }?.let { it.max() - it.min() } }.maxOrNull() else null,
                trace = RepTrace.of(during),
            )
        }
    }
    companion object { private const val REST_MS = 2_500L; private const val LONGEST_MS = 12_000L }
    /** The body goes down first, as in a push-up, or up first, as in a pull-up. Null: neither. */
    protected open val lowersFirst: Boolean? = false
    /** The movement and whether the range was full. Null: something else. */
    abstract fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>?

    protected fun List<FlowFrame>.travel(of: (FlowFrame) -> Double) = maxOf(of) - minOf(of)
    protected fun List<FlowFrame>.middle(of: (FlowFrame) -> Double) = map(of).sorted()[size / 2]
    private fun List<FlowFrame>.stays(foot: Int, limit: Double) = travel { it.ankles[foot].y } < limit * last().unit && travel { it.ankles[foot].x } < limit * last().unit
    protected fun List<FlowFrame>.feetStill(limit: Double) = stays(0, limit) && stays(1, limit)
    /** Lying down, one foot often hides the other: one that stays is enough. */
    protected fun List<FlowFrame>.aFootStays(limit: Double) = stays(0, limit) || stays(1, limit)
    /** The hands hold on to something: they stay while the shoulders move. One hand can be hidden or badly seen. */
    protected fun List<FlowFrame>.handsHold(range: Double) =
        (0..1).any { i -> travel { it.wrists[i].y } < 0.35 * range * last().unit } && travel { it.shoulder.y } > 0.6 * range * last().unit
    /** The whole body hangs or stands on the hands: the feet go along, so the hips keep their height over them. */
    protected fun List<FlowFrame>.feetFollow(range: Double) = travel { it.floor } > 0.4 * range * last().unit && travel { it.hipHeight } < 0.8 * range
}

/** Shoulders toward the hands and away, hands below: push-ups, dips, handstand push-ups. */
internal class PressSense : FlowSense(0.08, { -it.overHands }) {
    override val lowersFirst = true
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        if (!during.handsHold(turn.range) || during.minOf { it.overHands } < -0.12 || during.minOf { it.overTopHand } < -0.2) return null
        val trunk = during.middle { it.trunk }
        val height = during.middle { it.shoulderHeight }
        val hips = during.middle { it.hipHeight }
        val move = when {
            trunk < -45 && height < -0.3 -> FlowMove.HANDSTAND_PUSH_UP
            trunk < -15 && hips > 0.25 && during.feetStill(0.1) -> FlowMove.PIKE_PUSH_UP
            // Up to a bench or a table; the feet stay.
            trunk in -50.0..65.0 && height < 0.75 && hips < 0.42 && during.feetStill(0.1) -> FlowMove.PUSH_UP
            abs(trunk) < 50 && height < 0.5 && hips < 0.4 -> FlowMove.PUSH_UP
            trunk > 50 && height > 0.3 && during.feetFollow(turn.range) -> FlowMove.DIP
            // On a bench, the feet stay on the floor in front.
            trunk > 50 && during.maxOf { it.hipHeight } < 0.42 && during.feetStill(0.06) -> FlowMove.BENCH_DIP
            else -> return null
        }
        return move to (turn.range > if (move == FlowMove.PIKE_PUSH_UP) 0.08 else 0.13)
    }
}

/** Shoulders up to the hands, hands above: pull-ups, muscle-ups when they go on over the bar, body rows when the feet stay on the floor. */
internal class PullSense : FlowSense(0.12, { it.overTopHand }) {
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        if (during.minOf { it.overTopHand } > -0.15 || !during.handsHold(turn.range)) return null
        val top = during.maxOf { it.overTopHand }
        if (!during.feetFollow(turn.range)) {
            val row = during.maxOf { it.trunk } < 60 && during.maxOf { it.hipHeight } < 0.42 && during.feetStill(0.08) && top < 0.1
            return if (row) FlowMove.ROW to (top > -0.3) else null
        }
        return if (top > 0.12) FlowMove.MUSCLE_UP to true else FlowMove.PULL_UP to (top > -0.14)
    }
}

/** Hips down toward the feet and up again: squats and lunges. */
internal class LegsSense : FlowSense(0.12, { -it.hipHeight }) {
    override val lowersFirst = true
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        val tall = during.maxOf { it.hipHeight }
        val low = during.minBy { it.hipHeight }
        if (tall < 0.42 || during.middle { it.trunk } < 40 || low.shoulderHeight < 0.35) return null
        // Standing on something that stays: hanging or swinging, the feet come up instead of the hips going down.
        if (low.hip.y - during.minOf { it.hip.y } < 0.6 * turn.range * low.unit || during.maxOf { it.floor } - low.floor > 0.2 * low.unit) return null
        val spread = abs(low.ankles[0].x - low.ankles[1].x) / low.unit
        val lunge = abs(low.knees[0].y - low.knees[1].y) / low.unit > 0.06 || !during.feetStill(0.12) && spread > 0.3
        val free = if (low.ankles[0].y < low.ankles[1].y) 0 else 1
        val pistol = low.ankles[1 - free].y - low.ankles[free].y > 0.12 * low.unit && low.straightLeg(free)
        return (if (pistol) FlowMove.PISTOL else if (lunge) FlowMove.LUNGE else FlowMove.SQUAT) to (low.hipHeight < 0.75 * tall)
    }
}

/** Shoulders up from the floor while the hips stay: sit-ups and crunches. */
internal class SitUpSense : FlowSense(0.10, { (it.hip.y - it.shoulder.y) / it.unit }) {
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        if (during.maxOf { it.hipHeight } > 0.22 || during.travel { it.hip.y } > 0.12 * during.last().unit || !during.aFootStays(0.12)) return null
        // On the hands it is a push-up.
        if (during.handsHold(turn.range) && during.maxOf { it.overHands } > 0.12) return null
        if (during.minOf { it.trunk } > 40 || during.minOf { it.trunk } < -25) return null
        val top = during.maxOf { it.trunk }
        return if (top > 45) FlowMove.SIT_UP to true else FlowMove.CRUNCH to (top > 15)
    }
}

/** On the back, the hips up and down while the shoulders and the feet stay: glute bridges. */
internal class BridgeSense : FlowSense(0.10, { it.hipHeight }) {
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        val u = during.last().unit
        if (during.travel { it.shoulder.y } > 0.06 * u || during.maxOf { it.shoulderHeight } > 0.12 || during.minOf { it.hipHeight } > 0.12 || !during.aFootStays(0.06)) return null
        return FlowMove.GLUTE_BRIDGE to true
    }
}

/** Hands from the hips to over the head while the feet jump apart: jumping jacks. */
internal class JackSense : FlowSense(0.25, { -it.overHands }) {
    override val lowersFirst = null
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        if (during.minOf { it.trunk } < 60 || during.maxOf { it.overHands } < 0.1 || during.minOf { it.overHands } > 0) return null
        val apart = during.travel { abs(it.ankles[0].x - it.ankles[1].x) / it.unit }
        return if (apart > 0.1) FlowMove.JUMPING_JACK to true else null
    }
}

/** Hanging, the knees or the feet go up: leg raises. */
internal class LegRaiseSense : FlowSense(0.15, { f -> f.knees.maxOf { f.hip.y - it.y } / f.unit }) {
    override fun judge(turn: Turn, during: List<FlowFrame>): Pair<FlowMove, Boolean>? {
        if (during.maxOf { it.overHands } > -0.15 || during.travel { it.shoulder.y } > 0.12 * during.last().unit) return null
        val top = during.maxBy { f -> f.knees.maxOf { f.hip.y - it.y } }
        val up = during.maxOf { f -> f.knees.minOf { f.hip.y - it.y } / f.unit }
        return (if (top.straightLeg(0) || top.straightLeg(1)) FlowMove.LEG_RAISE else FlowMove.KNEE_RAISE) to (up > -0.05)
    }
}

/** From standing to lying on the hands and back up: burpees. */
internal class BurpeeWatch {
    private var upAt: Long? = null
    private var lowAt: Long? = null
    /** Standing: how low the feet are and how high the shoulders. */
    private var ground = 0.0
    private var top = 0.0
    fun feed(f: FlowFrame): FlowRep? {
        val up = f.trunk > 60 && f.hipHeight > 0.42
        val low = abs(f.trunk) < 35 && f.shoulderHeight < 0.4 && f.hipHeight < 0.4 && f.overHands > -0.1 && abs(f.floor - ground) < 0.2 * f.unit && f.shoulder.y - top > 0.35 * f.unit
        val from = upAt
        if (low && from != null) lowAt = lowAt ?: f.t
        if (!up) return null
        ground = f.floor; top = f.shoulder.y
        val was = lowAt
        lowAt = null; upAt = f.t
        return if (was != null && from != null && f.t - from in 900L..12_000L) FlowRep(FlowMove.BURPEE, from, f.t) else null
    }
}

/** A position held without moving: which one, if any. */
internal object Holding {
    fun of(f: FlowFrame): FlowMove? {
        val straightLegs = f.straightLeg(0) || f.straightLeg(1)
        val straightArms = (0..1).any { FlowFrame.angle(f.shoulder, f.elbows[it], f.wrists[it]) > 145 }
        val feet = (0..1).sumOf { f.ankles[it].y } / 2
        val line = (0..1).maxOf { FlowFrame.angle(f.shoulder, f.hip, f.ankles[it]) }
        val offTheFloor = f.wristY - f.floor > 0.12 * f.unit
        val feetOverHips = (f.hip.y - feet) / f.unit
        return when {
            f.trunk < -55 && feetOverHips > 0.3 && f.overHands > 0.15 -> FlowMove.HANDSTAND
            abs(f.trunk) < 30 && line > 150 && straightLegs && straightArms && f.overHands < -0.22 -> FlowMove.LEVER
            f.trunk > 60 && f.overHands < -0.27 && straightArms && line > 130 -> FlowMove.HANG
            f.trunk > 55 && abs(feetOverHips) < 0.12 && straightLegs && straightArms && f.overHands > 0.2 && line in 65.0..125.0 -> FlowMove.L_SIT
            abs(f.trunk) < 25 && line > 150 && straightLegs && f.overHands > 0.08 && offTheFloor -> if (straightArms) FlowMove.PLANCHE else FlowMove.ELBOW_LEVER
            abs(f.trunk) < 35 && line > 150 && straightLegs && f.overHands > 0.08 && f.shoulderHeight < 0.45 -> FlowMove.PLANK
            else -> null
        }
    }
}

/** One set of Free Flow: a movement and its reps, or a position and its seconds. */
data class FlowSet(
    val move: FlowMove, val count: Int, val startMs: Long, val endMs: Long,
    /** The reps that count, in order. Empty for a hold. */ val reps: List<FlowRep> = emptyList(),
    /** Reps that went only half of the way. */ val halves: Int = 0,
)

/**
 * Free Flow: nothing is chosen. The movement is recognised by what stays in place and what moves, and counted at the same time.
 * One rep alone proves nothing (sitting down looks like a squat), so a set starts with the second one and then has both.
 * A set ends with [next], or by itself when another movement comes twice in a row.
 */
class FlowCounter {
    private val presses = PressSense(); private val pulls = PullSense(); private val legs = LegsSense()
    private val sitUps = SitUpSense(); private val jacks = JackSense(); private val raises = LegRaiseSense()
    private val bridges = BridgeSense(); private val burpees = BurpeeWatch()
    private val past = ArrayDeque<FlowFrame>()
    private var unit = 0.0
    private var lastT: Long? = null

    /** Reps seen but not yet part of a set. */
    private val loose = LinkedHashMap<FlowMove, FlowRep>()
    private var burpeeAt = -1L
    private var holdSince: Long? = null
    private var holdMove: FlowMove? = null
    private var lostSince: Long? = null

    /** The set under way. */
    var set: FlowSet? = null; private set
    var sets = listOf<FlowSet>(); private set
    /** Seen once: a guess to show before it counts. */
    val maybe: FlowMove? get() = loose.keys.lastOrNull()?.takeIf { it != set?.move }
    /** Everything that was seen, for tests. */
    internal val seen = mutableListOf<FlowRep>()

    /** [lm]: smoothed landmarks in real proportions, see [PoseMath.inProportion]. */
    fun feed(lm: List<Landmark>, t: Long) {
        // Walking up to the phone to tap it, the feet are out of the picture: nothing to count.
        if (BODY.any { (a, b) -> maxOf(lm[a].visibility, lm[b].visibility) < FlowFrame.SEEN }) return
        val dt = lastT?.let { (t - it) / 1000.0 } ?: 0.0
        if (dt > GAP_S) { past.clear() }
        lastT = t
        unit = maxOf(unit * (1 - dt / RULER_S).coerceAtLeast(0.0), FlowFrame.length(lm))
        if (unit < 1e-6) return
        val f = FlowFrame(lm, t, unit)
        past.addLast(f)
        while (past.first().t < t - PAST_MS) past.removeFirst()
        val reps = listOfNotNull(burpees.feed(f), pulls.feed(f, past), presses.feed(f, past), legs.feed(f, past), jacks.feed(f, past), sitUps.feed(f, past), raises.feed(f, past), bridges.feed(f, past))
        reps.forEach { seen += it; rep(it) }
        wind(t)
        hold(f)
        loose.values.removeAll { t - it.endMs > LONE_MS }
    }

    private fun rep(r: FlowRep) {
        // A burpee is made of a squat and a push-up: they are not reps of their own.
        if (r.move == FlowMove.BURPEE) { loose.values.removeAll { it.move != FlowMove.BURPEE && it.endMs > r.startMs }; burpeeAt = r.endMs } else if (r.startMs < burpeeAt) return
        val now = set
        if (!r.counted) {
            if (now != null && now.move == r.move && r.endMs - now.endMs < REST_MS) set = now.copy(halves = now.halves + 1)
            return
        }
        if (now != null && now.move == r.move && r.endMs - now.endMs < REST_MS) {
            set = now.copy(count = now.count + 1, endMs = r.endMs, reps = now.reps.dropLast(1) + whole(now.reps.last(), r.startMs) + r)
            loose.clear()
            return
        }
        val before = loose.remove(r.move)?.takeIf { r.startMs - it.endMs < PAIR_MS }
        loose[r.move] = r
        if (before == null && !r.move.sure) return
        close()
        set = FlowSet(r.move, if (before == null) 1 else 2, (before ?: r).startMs, r.endMs, listOfNotNull(before?.let { whole(it, r.startMs) }, r))
        loose.clear()
    }

    /** A rep is counted while the body still goes back. Its trace is closed with the rest of the way. */
    private fun whole(r: FlowRep, until: Long): FlowRep {
        if (r.trace == null || r.trace.whole) return r
        val way = past.filter { it.t in r.startMs..until.coerceAtMost(r.endMs + TAIL_MS) }
        val first = way.firstOrNull() ?: return r
        val off = way.map { f -> f.points.indices.sumOf { hypot(f.points[it].x - first.points[it].x, f.points[it].y - first.points[it].y) } }
        // The rests before and after the rep are not part of it: from where the body leaves its place to where it is back,
        // not to where the next rep is already under way.
        val still = 0.05 * off.max()
        val from = off.indexOfFirst { it > still }.coerceAtLeast(1) - 1
        val home = way.indices.filter { way[it].t >= r.endMs }
        val near = home.minOfOrNull { off[it] } ?: return r
        val to = home.first { off[it] <= near + still }
        return r.with(RepTrace.of(way.subList(from, to + 1), whole = true) ?: r.trace)
    }
    /** The last rep of a set has no next one that closes it. */
    private fun wind(t: Long) {
        val now = set ?: return
        val last = now.reps.lastOrNull() ?: return
        if (last.trace?.whole == false && t - last.endMs > TAIL_MS + 500) set = now.copy(reps = now.reps.dropLast(1) + whole(last, t))
    }

    private fun hold(f: FlowFrame) {
        val now = set
        val still = past.filter { it.t > f.t - STILL_MS }.let { w ->
            w.size > 3 && w.maxOf { it.shoulder.y } - w.minOf { it.shoulder.y } < 0.06 * f.unit && w.maxOf { it.hip.y } - w.minOf { it.hip.y } < 0.06 * f.unit &&
                (0..1).all { i -> w.maxOf { it.knees[i].y } - w.minOf { it.knees[i].y } < 0.1 * f.unit }
        }
        val what = if (still) Holding.of(f) else null
        if (what != holdMove) {
            // A wobble of a moment doesn't end a hold.
            if (holdMove != null && what == null && f.t - (lostSince ?: f.t.also { lostSince = it }) < WOBBLE_MS) return
            holdMove = what; holdSince = f.t - STILL_MS; lostSince = null
            return
        }
        lostSince = null
        val since = holdSince
        if (what == null || since == null || f.t - since < HOLD_MS) return
        // Resting on straight arms between two push-ups, or hanging between two pull-ups, is part of the set.
        if (now != null && !now.move.hold && f.t - now.endMs < PAUSE_MS) return
        if (now?.move == what && now.endMs >= since - REST_MS) {
            set = now.copy(count = ((f.t - now.startMs) / 1000).toInt(), endMs = f.t)
        } else {
            close()
            set = FlowSet(what, ((f.t - since) / 1000).toInt(), since, f.t)
        }
    }

    private fun close() {
        set?.let { s -> sets = sets + if (s.reps.isEmpty()) s else s.copy(reps = s.reps.dropLast(1) + whole(s.reps.last(), Long.MAX_VALUE)) }
        set = null
    }

    /** The athlete goes on to the next movement: what was counted is kept, whatever comes now is a new set. */
    fun next() { close(); loose.clear(); holdMove = null; holdSince = null }

    companion object {
        private val BODY = listOf(
            PoseIndex.L_SHOULDER to PoseIndex.R_SHOULDER, PoseIndex.L_HIP to PoseIndex.R_HIP,
            PoseIndex.L_KNEE to PoseIndex.R_KNEE, PoseIndex.L_ANKLE to PoseIndex.R_ANKLE,
        )
        private const val PAST_MS = 13_000L
        private const val TAIL_MS = 2_000L
        private const val GAP_S = 1.5
        private const val RULER_S = 90.0
        /** The longest pause between the first two reps of a set, and how long one rep alone is remembered. */
        private const val PAIR_MS = 5_000L
        private const val LONE_MS = 17_000L
        private const val REST_MS = 9_000L
        private const val STILL_MS = 800L
        private const val WOBBLE_MS = 500L
        private const val HOLD_MS = 3_000L
        private const val PAUSE_MS = 6_000L
    }
}
