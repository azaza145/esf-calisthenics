package com.esf.calisthenics.core.domain.challenge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What a phone in a front pocket can feel of a movement. */
enum class PocketMove(val start: String) {
    /** The body goes up, then back down: pull-ups. */
    PULL("Hang with straight arms and stay still"),
    /** The body goes down, then back up: dips. */
    DIP("Hold the top with straight arms and stay still"),
    /** The thigh swings from upright to level and back: squats, split squats, step-ups. */
    LEG("Stand tall and stay still"),
    /** From standing to the floor and back up. */
    BURPEE("Stand tall and stay still"),
    /** Anything else that comes back: counted by its rhythm ([RhythmCounter]), without a rule for the single rep. */
    RHYTHM("Take the start position and stay still"),
}

/** Something the athlete must hear and feel, because the screen is in the pocket. */
enum class PocketCue { READY, REP, NO_REP, DONE }

enum class PocketPhase { POCKETING, SETTLING, COUNTING, DONE }

/** One turn there and back, before the rules judge it. [range]: degrees or metres. */
internal class Turn(val startMs: Long, val endMs: Long, val range: Double, val fault: String? = null)

/** Finds the turning points of a signal that goes out by at least [attempt] and comes back by [back] of the way. It needs no fixed zero. */
internal class Turns(private val attempt: Double, private val back: Double = 0.6) {
    private var low = 0.0
    private var high = 0.0
    private var lowAt: Long? = null
    var out = false; private set

    fun feed(x: Double, t: Long): Turn? {
        val from = lowAt
        if (from == null || (!out && x <= low)) { low = x; lowAt = t; return null }
        if (!out) {
            if (x - low > attempt) { out = true; high = x }
            return null
        }
        high = maxOf(high, x)
        val range = high - low
        if (high - x <= back * range) return null
        out = false; low = x; lowAt = t
        return Turn(from, t, range)
    }
}

/** One way to feel a movement. Fed with gravity as the phone feels it ([g], smoothed) and the raw acceleration. */
internal interface PocketSense {
    /** In the middle of a movement: not a moment to take a new start position. */
    val busy: Boolean
    /** Knocked about, by the jump to the bar for one: what it feels now is not to be trusted before the body is at rest again. */
    val shaken: Boolean get() = false
    /** For the live graph: -1 to 1. */
    val level: Double
    fun feed(g: Vec, a: Vec, dt: Double, t: Long): Turn?
}

internal class Vec(val x: Double, val y: Double, val z: Double) {
    val size: Double get() = sqrt(this dot this)
    infix fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    fun toward(o: Vec, k: Double) = Vec(x + k * (o.x - x), y + k * (o.y - y), z + k * (o.z - z))
    fun angleTo(o: Vec) = atan2((this cross o).size, this dot o) * 180 / PI
}

/** How much of the way a value goes in [dt] seconds when it follows with the time constant [tau]: the same on a phone with 50 or 200 readings a second. */
private fun follow(dt: Double, tau: Double) = 1 - exp(-dt / tau)

/**
 * The thigh. In a pocket the phone turns with it, so what tells a squat is the direction of gravity: about 80 to 100° from
 * standing to the bottom, against 25° in a step. The angle is signed, around the axis the leg really turns about: seen without
 * a sign, a phone that started half way would feel two turns for each rep.
 */
internal class LegSense(private val start: Vec) : PocketSense {
    private val turns = Turns(ATTEMPT_DEG)
    private var axis: Vec? = null
    override val busy get() = turns.out
    override var level = 0.0; private set

    override fun feed(g: Vec, a: Vec, dt: Double, t: Long): Turn? {
        val side = start cross g
        val free = start.angleTo(g)
        if (axis == null && free > ATTEMPT_DEG) axis = side
        val deg = axis?.let { atan2((side dot it) / it.size, start dot g) * 180 / PI } ?: free
        level = (deg / 90).coerceIn(-1.0, 1.0)
        val turn = turns.feed(deg, t) ?: return null
        return if (turn.range < DEEP_DEG) Turn(turn.startMs, t, turn.range, "Short range: go deeper") else turn
    }

    companion object {
        const val ATTEMPT_DEG = 30.0
        const val DEEP_DEG = 50.0
    }
}

/**
 * The whole body going up and down. The size of the acceleration does not depend on how the phone lies in the pocket: without
 * gravity it is the vertical acceleration, and integrated twice (forgetting the past in about a second, so that errors don't pile up)
 * it is the height. [down]: the movement starts at the top.
 */
internal class LiftSense(private val start: Vec, private val down: Boolean) : PocketSense {
    private val turns = Turns(ATTEMPT_M)
    private var rest = start.size
    private var acc = 0.0
    private var speed = 0.0
    private var height = 0.0
    private var peak = 0.0
    private var tilt = 0.0
    private val travels = mutableListOf<Double>()
    override val busy get() = turns.out
    override val shaken get() = peak > KIP
    override var level = 0.0; private set

    override fun feed(g: Vec, a: Vec, dt: Double, t: Long): Turn? {
        val size = a.size
        rest += follow(dt, 4.0) * (size.coerceIn(6.0, 14.0) - rest)
        acc += follow(dt, 0.06) * (size - rest - acc)
        speed = (speed + acc * dt) * exp(-dt / MEMORY_S)
        height = (height + speed * dt) * exp(-dt / MEMORY_S)
        peak = maxOf(peak, abs(acc)); tilt = maxOf(tilt, start.angleTo(g))
        level = (height / 0.3).coerceIn(-1.0, 1.0)
        val turn = turns.feed(if (down) -height else height, t) ?: return null
        val usual = travels.sorted().getOrNull(travels.size / 2) ?: 0.0
        val fault = when {
            peak > KIP -> "Kip or jump: too explosive"
            tilt > KICK_DEG -> "Swinging or kicking the legs"
            turn.range < maxOf(FULL_M, usual * 0.5) -> "Short range: half rep"
            else -> null
        }
        if (fault == null) travels += turn.range
        peak = 0.0; tilt = 0.0
        return Turn(turn.startMs, t, turn.range, fault)
    }

    private companion object {
        const val MEMORY_S = 1.3
        const val ATTEMPT_M = 0.07
        const val FULL_M = 0.12
        const val KIP = 7.0
        const val KICK_DEG = 35.0
    }
}

/**
 * Down to the floor and back on the feet. On the way the thigh also passes upright for an instant, when the legs are thrown back
 * and pulled in again, so the athlete is only up again after [UP_MS] upright.
 */
internal class BurpeeSense(private val start: Vec) : PocketSense {
    private var calm = start
    private var downAt: Long? = null
    private var lowSince: Long? = null
    private var upSince: Long? = null
    private var leftAt: Long? = null
    override val busy get() = downAt != null
    override var level = 0.0; private set

    override fun feed(g: Vec, a: Vec, dt: Double, t: Long): Turn? {
        calm = calm.toward(a, follow(dt, 0.2))
        val deg = start.angleTo(calm)
        level = (deg / 90).coerceIn(0.0, 1.0)
        if (deg < UP_DEG) { lowSince = null; if (upSince == null) upSince = t } else { upSince = null; if (leftAt == null) leftAt = t }
        if (deg > LOW_DEG && lowSince == null) lowSince = t
        if (deg <= LOW_DEG) lowSince = null
        if (downAt == null) lowSince?.let { if (t - it >= LOW_MS) downAt = leftAt }
        val up = upSince ?: return null
        if (t - up < UP_MS) return null
        val from = downAt
        downAt = null; leftAt = null
        return from?.let { Turn(it, t, 90.0) }
    }

    private companion object {
        const val UP_DEG = 35.0
        const val LOW_DEG = 55.0
        const val LOW_MS = 300L
        const val UP_MS = 250L
    }
}

/**
 * Pocket mode, from the tap on Start to the end of the set. The screen is out of sight, so nothing may depend on it:
 *  1. POCKETING: [pocketMs] to put the phone away, or less when the proximity sensor says it is in the pocket ([pocketed]).
 *     Whatever the phone feels now is the hand, not the set.
 *  2. SETTLING: the set starts after [STILL_MS] of standing (or hanging) still. That posture is the reference. For someone who
 *     starts at once, the first rep is held back until there is a second: one movement can still be the walk to the bar.
 *  3. COUNTING: until the first good rep, every new moment of stillness is a new start, for those who still had to walk to the bar.
 *     After it, [ChallengeRules.FORM_BREAK_LIMIT] bad reps in a row, [idleEndMs] without a rep, the [cap] or the clock end the set.
 *     Before it nothing ends the set: no signal is not a result.
 */
class PocketCounter(
    private val move: PocketMove,
    private val minRepMs: Long,
    private val cap: Int? = null,
    private val idleEndMs: Long? = null,
    private val clockMs: Long? = null,
    private val pocketMs: Long = POCKET_MS,
    /** For [PocketMove.RHYTHM]: legs or sides that take turns make one cycle out of two reps. */
    private val perCycle: Int = 1,
) {
    var phase = PocketPhase.POCKETING; private set
    val events = mutableListOf<RepEvent>()
    val reps: Int get() = events.count { it.counted }
    /** What the set is judged on. After the last good rep comes the drop from the bar or the walk back to the phone: no failed reps. */
    val setEvents: List<RepEvent> get() = if (reps == 0) events.toList() else events.dropLastWhile { !it.counted }
    /** Ended by bad reps in a row. */
    var formStopped = false; private set
    var capReached = false; private set
    /** When counting began: the clock of a timed test runs from here. */
    var countingSince: Long? = null; private set
    /** The movement as the phone feels it, -1 to 1, for the live graph. */
    val level: Double get() = sense?.level ?: g?.let { ((lastReadingSize - it.size) / 4).coerceIn(-1.0, 1.0) } ?: 0.0
    /** The time of the last reading. An old one means that the sensor has gone silent. */
    var lastReading: Long? = null; private set

    private val rhythm = if (move == PocketMove.RHYTHM) RhythmCounter() else null
    private var found: Rhythm? = null
    private var readAt = 0L
    /** How far the count can be believed. */
    val trust: CountTrust get() = if (rhythm == null) CountTrust.JUDGED else RhythmTrust.of(found)

    private var startedAt: Long? = null
    private var settledAt: Long? = null
    private var lastReadingSize = 0.0
    private var g: Vec? = null
    private var mean = Vec(0.0, 0.0, 0.0)
    private var spread = 1.0
    private var stillSince: Long? = null
    /** The stillness the present start position was taken from. */
    private var heldSince: Long? = null
    private var busySince: Long? = null
    private var breaks = 0
    private var sense: PocketSense? = null
    /** For a phone that does not turn with the thigh (held in the hand, in a jacket): the height counts instead, once it has felt two reps and the leg none. */
    private var spare: LiftSense? = null
    private var legMoved = false
    /** Reps felt but not given yet, by [sense] before the start and by [spare]. */
    private val early = mutableListOf<Turn>()
    private val spareTurns = mutableListOf<Turn>()
    private var jerk = 0.0
    private var jerkMs = 0.0
    private var lastSize = 0.0
    private val smooth = mutableListOf<Int>()

    val averageSmoothness: Int? get() = smooth.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

    /** The proximity sensor feels cloth: no need to wait any longer. */
    fun pocketed() { if (phase == PocketPhase.POCKETING && startedAt != null) settle(lastReading ?: 0L) }

    /** Seconds left to put the phone away. */
    fun pocketSecondsLeft(t: Long): Int = (((startedAt ?: t) + pocketMs - t + 999) / 1000).toInt().coerceAtLeast(0)

    private fun settle(t: Long) { phase = PocketPhase.SETTLING; stillSince = null; begin() }

    /** One reading of the accelerometer, in m/s², at [t] ms. */
    fun feed(ax: Double, ay: Double, az: Double, t: Long): PocketCue? {
        if (phase == PocketPhase.DONE) return null
        val a = Vec(ax, ay, az)
        val last = lastReading
        if (last == null) { startedAt = t; g = a; mean = a; lastSize = a.size }
        lastReading = t; lastReadingSize = a.size
        val passed = if (last == null) 20L else t - last
        if (passed <= 0) return null
        // After a pause of the sensor the past is worth nothing, but one late reading must not become a jump.
        val dt = passed.coerceAtMost(100) / 1000.0
        val now = (g ?: a).toward(a, follow(dt, 0.12)).also { g = it }
        mean = mean.toward(a, follow(dt, 0.35))
        // A knock counts for no more than this, or the phone would seem to shake for seconds after it.
        val off = (a - mean).size.coerceAtMost(1.5)
        spread += follow(dt, 0.35) * (off * off - spread)
        if (sqrt(spread) > STILL) stillSince = null else if (stillSince == null) stillSince = t
        val still = stillSince?.let { t - it } ?: 0
        if (rhythm != null) return listen(rhythm, a, still, t)
        if (sense?.busy != true) busySince = null else if (busySince == null) busySince = t
        // Gone from the start position and not back: that was the phone finding its place in the pocket, or the athlete getting up. Start from here.
        if (reps == 0 && move != PocketMove.BURPEE && busySince?.let { t - it > LOST_MS } == true) begin()
        return when (phase) {
            PocketPhase.POCKETING -> { if (t - (startedAt ?: t) >= pocketMs) settle(t); null }
            PocketPhase.SETTLING -> if (still >= STILL_MS) {
                begin(); phase = PocketPhase.COUNTING; countingSince = t
                PocketCue.READY
            } else feel(now, a, dt, t)?.takeIf { it.fault == null }?.let { turn ->
                pair(early, turn)?.let { first ->
                    phase = PocketPhase.COUNTING; countingSince = first.startMs
                    judge(first); judge(turn)
                }
            }
            else -> {
                // Once for each stop: the body is felt to move a moment after it does, and the start of the rep must not be wiped.
                if (reps == 0 && still >= STILL_MS && stillSince != heldSince && sense?.let { !it.busy || it.shaken } != false) begin()
                feel(now, a, dt, t)?.let(::judge) ?: tick(t)
            }
        }
    }

    /** [PocketMove.RHYTHM]: nothing is judged on the way. Every [READ_MS] the whole set is counted again, so the number can still change. */
    private fun listen(rhythm: RhythmCounter, a: Vec, still: Long, t: Long): PocketCue? {
        when (phase) {
            PocketPhase.POCKETING -> { if (t - (startedAt ?: t) >= pocketMs) settle(t); return null }
            PocketPhase.SETTLING -> {
                rhythm.feed(a.x, a.y, a.z, t)
                // Some never stand still. Their reps count all the same.
                if (settledAt == null) settledAt = t
                if (still < STILL_MS && t - (settledAt ?: t) < IMPATIENT_MS) return null
                phase = PocketPhase.COUNTING; countingSince = t; readAt = t
                return PocketCue.READY
            }
            else -> rhythm.feed(a.x, a.y, a.z, t)
        }
        if (t - readAt < READ_MS) return tick(t)
        readAt = t
        val before = reps
        read(rhythm)
        capReached = cap != null && reps >= cap
        return if (capReached) done() else tick(t) ?: if (reps > before) PocketCue.REP else null
    }

    private fun read(rhythm: RhythmCounter) {
        found = rhythm.read()?.takeIf { it.cycles >= LEAST_CYCLES && it.size >= LEAST_SIZE && it.likeness >= RhythmTrust.LEAST }
        events.clear()
        found?.let { events += it.events(perCycle) }
    }

    /** The time has moved on: ends the set when the clock or the pause is over. */
    fun tick(t: Long): PocketCue? {
        if (phase != PocketPhase.COUNTING) return null
        val since = countingSince ?: return null
        val lastRep = events.lastOrNull()?.atMs
        val over = if (clockMs != null) t - since >= clockMs else idleEndMs != null && reps > 0 && lastRep != null && t - lastRep >= idleEndMs
        return if (over) done() else null
    }

    /** The athlete ends the set. */
    fun stop() {
        if (phase == PocketPhase.DONE) return
        rhythm?.let(::read)
        done()
    }

    private fun done(): PocketCue { phase = PocketPhase.DONE; return PocketCue.DONE }

    private fun begin() {
        busySince = null; heldSince = stillSince
        sense = when (move) {
            PocketMove.LEG -> LegSense(mean)
            PocketMove.BURPEE -> BurpeeSense(mean)
            PocketMove.PULL, PocketMove.DIP -> LiftSense(mean, move == PocketMove.DIP)
            PocketMove.RHYTHM -> null
        }
        spare = if (move == PocketMove.LEG && !legMoved) LiftSense(mean, down = true) else null
        early.clear(); spareTurns.clear()
    }

    private fun feel(now: Vec, a: Vec, dt: Double, t: Long): Turn? {
        val size = a.size
        jerk += abs(size - lastSize); jerkMs += dt * 1000; lastSize = size
        val leg = sense ?: return null
        val turn = leg.feed(now, a, dt, t)
        if (move == PocketMove.LEG && leg.busy) { legMoved = true; spare = null }
        if (abs(leg.level) > STEP) spareTurns.clear() // the phone does turn with the leg: that is walking
        val other = spare?.feed(now, a, dt, t)?.takeIf { it.fault == null } ?: return turn
        // The first of the two was held back until there was a second.
        val first = pair(spareTurns, other) ?: return turn
        sense = spare; spare = null
        if (phase == PocketPhase.COUNTING) judge(first) else { early.clear(); early += first }
        return other
    }

    /** Keeps [turn] and gives back the one before it, when the two follow each other like reps do. */
    private fun pair(held: MutableList<Turn>, turn: Turn): Turn? {
        val before = held.lastOrNull()?.takeIf { turn.startMs - it.endMs < PAIR_MS }
        held.clear(); held += turn
        return before
    }

    private fun judge(turn: Turn): PocketCue {
        val t = turn.endMs
        val fault = turn.fault ?: if (t - turn.startMs < minRepMs) "Too fast: half rep" else null
        val rough = if (jerkMs > 0) jerk / (jerkMs / 1000) else 0.0
        jerk = 0.0; jerkMs = 0.0
        events += RepEvent(t, if (fault == null) BeatGrade.GOOD else BeatGrade.MISS, fault == null, fault)
        if (fault == null) { breaks = 0; smooth += (100 - rough).roundToInt().coerceIn(0, 100) } else if (reps > 0) breaks++
        capReached = cap != null && reps >= cap
        formStopped = breaks >= ChallengeRules.FORM_BREAK_LIMIT
        return if (capReached || formStopped) done() else if (fault == null) PocketCue.REP else PocketCue.NO_REP
    }

    companion object {
        const val POCKET_MS = 5_000L
        const val STILL_MS = 700L
        /** Half way through a first rep for so long: it was not a rep. */
        private const val LOST_MS = 4_000L
        /** A step, on the leg's scale of -1 to 1. */
        private const val STEP = 0.2
        /** The longest rest between two reps that prove each other. */
        private const val PAIR_MS = 4_000L
        /** How often a rhythm is looked for. */
        private const val READ_MS = 2_000L
        private const val IMPATIENT_MS = 3_000L
        private const val LEAST_CYCLES = 2
        /** m/s². Under this a phone at rest feels a rhythm in nothing. */
        private const val LEAST_SIZE = 0.3
        /** m/s², the most a body at rest shakes a phone. */
        private const val STILL = 0.6
    }
}
