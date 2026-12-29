package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.PictoProp
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.skills.SkillPictograms.figure
import com.esf.calisthenics.core.domain.skills.SkillPictograms.floor
import com.esf.calisthenics.core.domain.skills.SkillPictograms.p
import com.esf.calisthenics.core.domain.training.MoveGuides.End
import com.esf.calisthenics.core.domain.training.MoveGuides.FOREARM
import com.esf.calisthenics.core.domain.training.MoveGuides.SHIN
import com.esf.calisthenics.core.domain.training.MoveGuides.THIGH
import com.esf.calisthenics.core.domain.training.MoveGuides.TORSO
import com.esf.calisthenics.core.domain.training.MoveGuides.UPPER_ARM
import com.esf.calisthenics.core.domain.training.MoveGuides.bench
import com.esf.calisthenics.core.domain.training.MoveGuides.limb
import com.esf.calisthenics.core.domain.training.MoveGuides.line
import com.esf.calisthenics.core.domain.training.MoveGuides.man
import com.esf.calisthenics.core.domain.training.MoveGuides.plank
import com.esf.calisthenics.core.domain.training.MoveGuides.rod
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Drawings of the moves in [MoreExercises], and of older moves that had none.
 *
 * Angles are in degrees, seen in the picture: 0 = right, 90 = up, 180 = left, 270 = down. The athlete faces right when
 * upright, so face down means the head is on the right, and face up means the head is on the left.
 */
internal object MoreMoveGuides {
    private const val ARM = UPPER_ARM + FOREARM
    private const val SIDE = "Seen from the side"
    private const val FRONT = "Seen from the front"
    private const val ABOVE = "Seen from above"
    /** Arms that open toward the viewer look shorter. */
    private const val SIDE_OPEN = "Seen from the side, arms opening"

    private fun PictoPoint.to(deg: Number, len: Number): PictoPoint {
        val a = deg.toDouble() * PI / 180
        return PictoPoint(x + len.toFloat() * cos(a).toFloat(), y - len.toFloat() * sin(a).toFloat())
    }

    private fun e(x: Number, y: Number, bend: Int = 1) = End(p(x, y), bend)

    /** Directions of a thigh and its shin. */
    private class Leg(val thigh: Number, val shin: Number = thigh)

    /**
     * An athlete carried by the hands at [hand]: the neck is [reach] away in direction [arm], the hips follow in
     * direction [trunk]. [free] is where the second hand is, when it doesn't hold on.
     */
    private fun pose(
        hand: PictoPoint, arm: Number, trunk: Number, leg: Leg, props: List<PictoProp>, reach: Number = ARM, elbow: Int = -1,
        leg2: Leg? = null, free: End? = null, head: PictoPoint? = null,
    ): Pictogram {
        val neck = hand.to(arm, reach)
        val hip = neck.to(trunk, TORSO)
        fun leg(l: Leg) = hip.to(l.thigh, THIGH).let { listOf(it, it.to(l.shin, SHIN)) }
        return figure(
            head ?: neck.to(trunk.toDouble() + 180, 11), neck, hip,
            listOfNotNull(limb(neck, End(hand, elbow), UPPER_ARM, FOREARM), free?.let { limb(neck, it, UPPER_ARM, FOREARM) }),
            listOfNotNull(leg(leg), leg2?.let(::leg)), props,
        )
    }

    /** Joints given one by one, for forearms on the floor and views from the front. */
    private fun body(neck: PictoPoint, hip: PictoPoint, arms: List<List<PictoPoint>>, legs: List<List<PictoPoint>>, props: List<PictoProp>, head: PictoPoint? = null): Pictogram {
        val k = 11f / hypot(neck.x - hip.x, neck.y - hip.y)
        return figure(head ?: p(neck.x + (neck.x - hip.x) * k, neck.y + (neck.y - hip.y) * k), neck, hip, arms, legs, props)
    }

    /** The point [ra] from [a] and [rb] from [b]; of the two, the upper one. */
    private fun meet(a: PictoPoint, ra: Float, b: PictoPoint, rb: Float): PictoPoint {
        val d = hypot(b.x - a.x, b.y - a.y)
        val k = (ra * ra - rb * rb + d * d) / (2 * d)
        val h = sqrt((ra * ra - k * k).coerceAtLeast(0f))
        val ux = (b.x - a.x) / d; val uy = (b.y - a.y) / d
        val one = p(a.x + ux * k - uy * h, a.y + uy * k + ux * h)
        val two = p(a.x + ux * k + uy * h, a.y + uy * k - ux * h)
        return if (one.y < two.y) one else two
    }

    // --- equipment ---
    private val ground = listOf(floor())
    private fun isFloor(q: PictoProp) = q.a.y == 92f && abs(q.b.x - q.a.x) > 80
    private fun bar(at: PictoPoint) = listOf(rod(at.x, at.y))
    private fun rails(at: PictoPoint, half: Number = 18) = listOf(line(at.x - half.toFloat(), at.y + 2, at.x + half.toFloat(), at.y + 2))
    private fun blocks(at: PictoPoint) = listOf(floor(), line(at.x - 6, at.y + 2, at.x + 6, at.y + 2, 3.4f))
    /** Rings seen from the side, or one ring of a pair seen from the front. */
    private fun ring(at: PictoPoint) = listOf(line(at.x, at.y - 60, at.x, at.y - 1, 1.2f), line(at.x - 3, at.y, at.x + 3, at.y, 4f))
    private fun rings(a: PictoPoint, b: PictoPoint) = ring(a) + ring(b)
    private fun pole(x: Number) = listOf(line(x, 4, x, 96, 3.2f))

    /** Moves and shrinks all positions of a move together so that they fill the picture without leaving it. */
    private fun fit(frames: List<Pictogram>): List<Pictogram> {
        val onFloor = frames.any { f -> f.props.any(::isFloor) }
        fun long(q: PictoProp) = q.a.x == q.b.x && q.width < 3.3f && abs(q.a.y - q.b.y) > 40
        val points = frames.flatMap { f ->
            listOf(p(f.head.x - 5, f.head.y - 5), p(f.head.x + 5, f.head.y + 5)) + f.limbs.flatMap { listOf(it.a, it.b) } +
                f.props.filterNot(::isFloor).flatMap { if (long(it)) listOf(it.b) else listOf(it.a, it.b) }
        }
        val x0 = points.minOf { it.x }; val x1 = points.maxOf { it.x }
        val y0 = points.minOf { it.y }; val y1 = if (onFloor) 92f else points.maxOf { it.y }
        val room = minOf(90f / (x1 - x0), (if (onFloor) 87f else 90f) / (y1 - y0))
        val k = if (room >= 1f) 1f else minOf(room, 0.88f)
        val dx = 50 - (x0 + x1) / 2 * k
        val dy = if (onFloor) 92 - 92 * k else 50 - (y0 + y1) / 2 * k
        fun s(q: PictoPoint) = p(q.x * k + dx, q.y * k + dy)
        return frames.map { f ->
            Pictogram(
                s(f.head), f.headRadius * k, f.limbs.map { PictoLimb(s(it.a), s(it.b), it.wa * k, it.wb * k) },
                f.props.map { q ->
                    when {
                        isFloor(q) -> q
                        // Straps, poles, ropes and walls run to the edge of the picture.
                        long(q) -> PictoProp(p(s(q.a).x, 3), s(q.b).let { p(it.x, minOf(it.y, 97f)) }, q.width)
                        else -> PictoProp(s(q.a), s(q.b), if (q.a == q.b) q.width * k else q.width)
                    }
                },
            )
        }
    }

    // --- building the list ---
    private val made = LinkedHashMap<String, MoveGuide>()

    /** For moves drawn from above or in a turn: the same positions as the 3D athlete needs them. */
    private val stage = HashMap<String, List<Pictogram>>()

    private fun hold(id: String, pic: Pictogram, vararg steps: String, view: String = SIDE) {
        made[id] = MoveGuide(fit(listOf(pic)), steps.toList(), listOf(1000), view)
    }

    private fun reps(id: String, down: Int, up: Int, start: Pictogram, end: Pictogram, vararg steps: String, view: String = SIDE) {
        made[id] = MoveGuide(fit(listOf(start, start, end, end)), steps.toList(), listOf(250, down, 250, up), view)
    }

    private fun loop(id: String, frames: List<Pictogram>, times: List<Int>, vararg steps: String, view: String = SIDE) {
        made[id] = MoveGuide(fit(frames), steps.toList(), times, view)
    }

    /** Up one way, down the same way. */
    private fun thereAndBack(id: String, frames: List<Pictogram>, up: Int, down: Int, vararg steps: String, view: String = SIDE) {
        val n = frames.size
        val all = frames + frames.reversed().drop(1).dropLast(1)
        made[id] = MoveGuide(fit(all), steps.toList(), List(all.size) { if (it < n - 1) up else down }, view)
    }

    private val down = Leg(270)
    private val level = Leg(0)
    private val behind = Leg(180)
    private val tuck = Leg(322, 196)
    private val openTuck = Leg(272, 182)

    init {
        parallelBars()
        parallettes()
        ringMoves()
        barHolds()
        barMoves()
        poleRopeBand()
        hands()
        floorAndLegs()
        olderMoves()
        weighted()
        stretches()
    }

    private fun parallelBars() {
        val h = p(50, 54)
        val r = rails(h, 24)
        fun support(leg: Leg = down, trunk: Number = 270) = pose(h, 90, trunk, leg, r)
        val low = man(p(57, 45), p(52, 72.5f), e(50, 54, -1), e(39, 95), r)
        hold("support_hold", support(), "Jump or step up until your arms are locked.", "Push the bars down so your shoulders move away from your ears.", "Body straight, eyes ahead. Step down before you shake too much.")
        reps("pbar_knee_raise", 800, 1200, support(), support(Leg(5, 270), 272),
            "Hold yourself up with locked arms.", "Bring your knees up to hip height without swinging.", "Lower slowly. Straighten your legs to make it harder.")
        hold("pbar_l_sit", support(level), "Lock your arms and push your shoulders down.", "Lift straight legs until they are level.", "Point your toes and keep breathing. Bend your knees to make it easier.")
        hold("dip_hold", low, "Lower into a dip until your elbows are at 90°.", "Stop there: chest slightly forward, elbows close.", "Hold without sinking. Stop if the front of your shoulder hurts.")
        val swingBack = pose(h, 74, 212, Leg(206, 200), r)
        val swingFront = pose(h, 100, 312, Leg(326, 330), r)
        loop("pbar_swing", listOf(swingFront, support(), swingBack, support()), listOf(480, 480, 480, 480),
            "Support on locked arms, shoulders pushed down.", "Swing your straight body from the shoulders, not from the hips.", "Start small. Swing higher only when your arms never bend.")
        loop("swing_dip", listOf(swingBack, pose(h, 50, 258, Leg(250), r, reach = 13), pose(h, 112, 318, Leg(335), r), support()), listOf(550, 500, 500, 450),
            "Swing on the bars with locked arms.", "Bend your elbows as your body comes down and through.", "Press out as your legs rise in front. Keep the swing smooth.")
        fun walk(a: Int, b: Int) = man(p(50, 30), p(50, 58), listOf(e(a, 54, -1), e(b, 54, -1)), listOf(e(49, 92), e(51, 92)), r)
        loop("bar_walk", listOf(walk(44, 56), walk(50, 50), walk(56, 44), walk(50, 50)), listOf(300, 300, 300, 300),
            "Hold yourself up, arms locked, shoulders low.", "Shift to one hand and move the other a small step forward.", "Go to the end, then come back. Legs stay quiet.")
        val stand = p(58, 54)
        hold("pbar_shoulder_stand", man(p(48, 50), p(48, 22), listOf(End(stand, 1)), listOf(e(48, -12)), rails(p(50, 54), 24), head = p(44, 61)),
            "From an L-sit, lean forward and lift your hips above your shoulders.", "Rest your upper arms on the bars with your elbows pushed wide.", "Straighten your body. To come down, roll forward or lower your hips.")
        val tall = listOf(floor(), line(30, 72, 70, 72))
        val t = p(50, 70)
        hold("pbar_handstand", pose(t, 90, 90, Leg(90), tall), "Learn it on low parallettes first.", "Swing or press up until hands, shoulders, hips and feet are in one line.", "Correct with your wrists. Know how to turn out and step down.")
        reps("pbar_hspu", 1600, 1200, pose(t, 90, 90, Leg(90), tall), pose(t, 70, 92, Leg(88), tall, reach = 9, elbow = 1),
            "Start in a steady handstand on the bars.", "Lower until your shoulders reach the bars, elbows close.", "Push to locked arms without arching. Use a spotter or a wall.")
        val row = listOf(floor(), line(44, 39, 90, 39))
        reps("pbar_row", 900, 1300, plank(p(8, 88), 62, e(65, 37, -1), row), plank(p(8, 88), 47, e(65, 37, -1), row),
            "Lie under the bars and hold one in each hand, heels on the floor.", "Pull your chest up between the bars, elbows close.", "Lower to straight arms with your hips up. Walk your feet back to make it easier.")
        reps("russian_dip", 1500, 1200, low, body(p(48, 53), p(47, 81), listOf(listOf(p(35.4f, 56), p(47.3f, 54.4f))), listOf(listOf(p(43, 97), p(30, 107))), r),
            "Lower to the bottom of a dip.", "Move your weight back until your forearms rest on the bars.", "Lean forward over your hands and press back up.")
        reps("impossible_dip", 1500, 1200, body(p(48, 53), p(47, 81), listOf(listOf(p(35.4f, 56), p(47.3f, 54.4f))), listOf(listOf(p(43, 97), p(30, 107))), r), support(),
            "Start with your forearms flat on the bars.", "Press down with your hands only. Don't lean forward or kick.", "Lock your arms on top. Build it with bands: it is hard on the elbows.")
    }

    private fun parallettes() {
        val h = p(50, 82)
        val b = blocks(h)
        fun up(reach: Number = ARM) = pose(h, 90, 90, Leg(90), b, reach)
        fun planche(leg: Leg, leg2: Leg? = null, trunk: Number = 180) = pose(h, 62, trunk, leg, b, leg2 = leg2)
        fun bent(leg: Leg, leg2: Leg? = null) = pose(h, 43, 180, leg, b, reach = 17.7f, leg2 = leg2)
        val lean = arrayOf("Lock your arms and lean your shoulders in front of your hands.")
        hold("tuck_planche", planche(tuck, trunk = 176), *lean, "Round your upper back and pull your knees to your chest.", "Lift your feet and hold with your hips at shoulder height.")
        hold("adv_tuck_planche", planche(openTuck), *lean, "Knees under your hips, back flat and level.", "Push the floor away the whole time.")
        hold("one_leg_planche", planche(behind, tuck), *lean, "Keep one knee in and stretch the other leg back.", "Hips stay level. Train both sides.")
        hold("half_lay_planche", planche(Leg(180, 92)), *lean, "Thighs in line with your body, heels toward the sky.", "Squeeze your glutes so your hips stay flat. Then straighten your knees.")
        hold("bent_arm_planche", bent(behind), "Start in the bottom of a pseudo-planche push-up.", "Lean until your feet float. Elbows stay off your body.", "Elbows at 90°, body level from shoulders to toes.")
        hold("one_arm_planche", pose(h, 58, 180, Leg(168), b, leg2 = Leg(192), free = e(44, 57)), "Start from a very steady straddle planche.", "Move your weight over one hand and turn your hips as little as possible.", "Let the other hand go. Only for athletes with years of planche work.")
        hold("straddle_l_sit", pose(h, 88, 262, Leg(14), b, leg2 = Leg(0)), "Hands between your legs, arms locked.", "Open your legs wide and lift them off the floor.", "Hips up, knees straight, shoulders pushed down.")
        thereAndBack("l_sit_to_tuck_planche", p(50, 76).let { high -> blocks(high).let { q -> listOf(pose(high, 92, 268, Leg(18), q), pose(high, 80, 225, Leg(48, 235), q), pose(high, 62, 176, tuck, q)) } }, 700, 800,
            "Hold an L-sit with locked arms.", "Bend your knees, lean forward and press your hips up behind you.", "Stop in a tuck planche, then return slowly to the L-sit.")
        reps("tuck_planche_pushup", 1200, 900, planche(tuck, trunk = 176), bent(tuck), "Start in a tuck planche.", "Bend your elbows and keep your hips level with your shoulders.", "Push back to locked arms without touching the floor.")
        reps("straddle_planche_pushup", 1300, 1000, planche(Leg(171), Leg(189)), bent(Leg(171), Leg(189)), "Start in a straddle planche, arms locked.", "Lower your whole body level, elbows close.", "Press up without lifting your hips first.")
        reps("planche_pushup", 1300, 1000, planche(behind), bent(behind), "Start in a full planche, legs together.", "Lower until your elbows are at 90°. Your body stays level.", "Press back to locked arms. No kick, no arch.")
        val half = pose(h, 66, 130, Leg(132), b)
        thereAndBack("planche_press", listOf(planche(behind), half, up()), 900, 1000, "Start in a planche with locked arms.", "Push the floor away and let your body rise in one piece.", "Finish in a handstand, then lower with the same control.")
        thereAndBack("ninety_pushup", listOf(up(), pose(h, 60, 130, Leg(130), b, reach = 21), bent(behind)), 900, 700, "Start in a steady handstand.", "Bend your elbows and lean forward as your body comes down level.", "Stop with elbows at 90°, body level, then push back up to the handstand.")
        reps("parallette_pushup", 1200, 800, plank(p(12, 88), 58, e(70, 82, -1), listOf(floor(), line(64, 84, 76, 84, 3.4f))), plank(p(12, 88), 82, e(70, 82, -1), listOf(floor(), line(64, 84, 76, 84, 3.4f))),
            "Hands on the parallettes, body straight.", "Lower until your chest is below your hands.", "Push to locked arms. Stop higher if your shoulders feel pinched.")
        reps("deficit_hspu", 1500, 1100, up(), pose(h, 80, 90, Leg(90), b, reach = 17, elbow = 1), "Kick up to a handstand on the parallettes, near a wall at first.", "Lower until your head is below your hands.", "Push to locked arms with your body tight.")
        thereAndBack("bent_arm_press", listOf(bent(tuck), pose(h, 58, 118, Leg(300, 200), b, reach = 20), pose(h, 72, 98, Leg(110), b, reach = 21), up()), 700, 700,
            "Lean forward with bent arms, knees tucked, feet off the floor.", "Raise your hips over your shoulders, then open your legs.", "Press to locked arms. Lower through the same path.")
        hold("tuck_l_sit", pose(h, 92, 268, Leg(55, 300), b), "Push down hard with locked arms.", "Lift your feet and keep your knees close to your chest.", "Shoulders low. Stretch one leg, then both, as you get stronger.")
        hold("manna", pose(p(42, 82), 100, 338, Leg(60, 62), blocks(p(42, 82))), "Start from a high V-sit with your hands behind your hips.", "Push your hips forward and up until they are above your hands.", "Legs over your head, arms locked. This needs years of shoulder mobility.")
    }

    private fun ringMoves() {
        val h = p(50, 53)
        val r = ring(h)
        hold("ring_l_sit", pose(h, 90, 268, level, r), "Support with locked arms, rings turned a little out.", "Lift straight legs until they are level.", "Keep the rings still and off your ribs.")
        val high = p(50, 40)
        hold("inverted_hang", pose(high, 270, 90, Leg(90), ring(high)), "Hang and lift your knees, then your hips, over your head.", "Straighten your body upside down, toes to the sky.", "Look ahead. Come down slowly the same way.")
        // Leaning under the rings, heels on the floor.
        val lean = p(62, 32)
        val leaning = listOf(floor()) + ring(lean)
        fun under(neckY: Number, bend: Int = -1) = plank(p(20, 88), neckY, End(lean, bend), leaning)
        reps("ring_face_pull", 900, 1200, under(55), under(41), "Hold the rings and lean back with a straight body.", "Pull the rings to your forehead with your elbows high and wide.", "Return slowly. Step forward to make it harder.")
        reps("ring_curl", 900, 1300, under(55), under(41, 1), "Lean back, palms up, arms straight.", "Bend only your elbows and bring your forehead to your hands.", "Elbows stay at shoulder height. Lower slowly.")
        val rowRing = p(65, 37)
        val rowProps = listOf(floor()) + ring(rowRing)
        reps("ring_row", 900, 1300, plank(p(8, 88), 62, End(rowRing, -1), rowProps), plank(p(8, 88), 47, End(rowRing, -1), rowProps), "Hang under the rings, heels on the floor, body straight.", "Pull the rings to your ribs and squeeze your shoulder blades.", "Lower to straight arms with your hips up.")
        val front = p(76, 54)
        val frontProps = listOf(floor()) + ring(front)
        reps("ring_triceps_extension", 1200, 1000, plank(p(22, 88), 38, End(front, -1), frontProps), plank(p(22, 88), 51, End(front, -1), frontProps), "Lean on the rings with straight arms, body in one line.", "Bend your elbows and bring your forehead to the rings.", "Straighten your arms again. Step back to make it harder.")
        fun kneeling(deg: Int, at: PictoPoint): Pictogram {
            val knee = p(25, 88)
            val hip = knee.to(deg, THIGH)
            return body(hip.to(deg, TORSO), hip, listOf(limb(hip.to(deg, TORSO), End(at, -1), UPPER_ARM, FOREARM)), listOf(listOf(knee, p(8, 89))), listOf(floor()) + ring(at))
        }
        reps("ring_rollout", 1400, 1100, kneeling(58, p(52, 75)), kneeling(24, p(91, 68)), "Kneel with straight arms on low rings.", "Lean forward and let your arms go out in front of your head.", "Ribs in, hips straight. Pull your arms back down to return.")
        val low = p(70, 80)
        val lowProps = listOf(floor()) + ring(low)
        fun ringPush(neckY: Number) = plank(p(12, 88), neckY, End(low, -1), lowProps)
        reps("ring_pushup", 1300, 900, ringPush(56), ringPush(73), "Rings close to the floor, body straight.", "Lower between the rings with your elbows close.", "Push up and turn the rings out on top. Keep them steady.")
        // From above: an arm that points at the floor looks shorter.
        fun above(x: Number, left: List<PictoPoint>, right: List<PictoPoint>) = figure(p(x, 21), p(x, 32), p(50, 60), listOf(left, right), listOf(listOf(p(45, 93)), listOf(p(55, 93))),
            listOf(left, right).map { a -> line(a.last().x - 3, a.last().y, a.last().x + 3, a.last().y, 4f) })
        reps("ring_fly", 1400, 1100, above(50, listOf(p(43, 31), p(42, 30)), listOf(p(57, 31), p(58, 30))), above(50, listOf(p(37, 30), p(25, 29)), listOf(p(63, 30), p(75, 29))),
            "Start on top of a ring push-up, palms facing each other.", "Open your arms wide with your elbows only slightly bent.", "Squeeze your chest to close them. Start on your knees.", view = ABOVE)
        val top = above(50, listOf(p(38, 31), p(36, 30)), listOf(p(62, 31), p(64, 30)))
        loop("ring_archer_pushup", listOf(top, above(48, listOf(p(36, 41), p(36, 30)), listOf(p(62, 30), p(74, 28))), top, above(52, listOf(p(38, 30), p(26, 28)), listOf(p(64, 41), p(64, 30)))), listOf(1100, 900, 1100, 900),
            "Start on top of a ring push-up.", "Lower on one bent arm while the other slides out straight.", "Pull the straight arm back in as you push up. Change sides.", view = ABOVE)
        stage["ring_fly"] = listOf(ringPush(56), ringPush(56), ringPush(73), ringPush(73))
        stage["bulgarian_pushup"] = stage.getValue("ring_fly")
        stage["ring_archer_pushup"] = listOf(ringPush(56), ringPush(73), ringPush(56), ringPush(73))
        // From the front.
        fun front(neckY: Number, l: End, rr: End, legs: Pair<End, End>? = null, props: List<PictoProp> = rings(l.at, rr.at), hang: Number = 34) = p(50, neckY).let { n ->
            val hip = p(50, n.y + TORSO)
            man(n, hip, listOf(l, rr), legs?.toList() ?: listOf(e(48, hip.y + hang.toFloat()), e(52, hip.y + hang.toFloat(), -1)), props)
        }
        reps("bulgarian_dip", 1300, 1000, front(30, e(40, 53, 1), e(60, 53, -1)), front(45, e(33, 53, 1), e(67, 53, -1)),
            "Support on the rings with locked arms.", "Lower with the rings turned in and your elbows opening to the sides.", "Squeeze the rings back to your body as you press. Go only as deep as is comfortable.", view = FRONT)
        val wideTop = above(50, listOf(p(38, 31), p(36, 30)), listOf(p(62, 31), p(64, 30)))
        reps("bulgarian_pushup", 1300, 1000, wideTop, above(50, listOf(p(34, 40), p(28, 30)), listOf(p(66, 40), p(72, 30))), "Rings low, hands shoulder width, body straight.", "Turn the rings in and open your elbows wide as you lower.", "Press and squeeze the rings together, turned out on top.", view = ABOVE)
        fun pulled(x: Number, y: Number, l: End, rr: End) = p(x, y).let { n -> man(n, p(50 + (n.x - 50) * 0.8f, n.y + 27.8f), listOf(l, rr), listOf(e(48, n.y + 61), e(52, n.y + 61, -1)), rings(l.at, rr.at)) }
        val hang = pulled(50, 34, e(42, 11, 1), e(58, 11, -1))
        loop("ring_archer_pullup", listOf(hang, pulled(47, 18, e(42, 11, 1), e(71, 14, -1)), hang, pulled(53, 18, e(29, 14, 1), e(58, 11, -1))), listOf(1100, 1400, 1100, 1400),
            "Hang from the rings, shoulders pulled down.", "Pull to one hand while the other arm opens out straight.", "Lower with control and change sides.", view = FRONT)
        val lever = p(50, 30)
        val leverProps = ring(lever)
        thereAndBack("back_lever_pullout", listOf(pose(lever, 292, 262, Leg(262), leverProps), pose(lever, 300, 180, behind, leverProps), pose(lever, 270, 90, Leg(90), leverProps)), 1000, 1100,
            "Start in a German hang with straight arms.", "Lift your body in one line through the back lever.", "Finish in an inverted hang. Lower just as slowly.")
        val skinHalf = pose(lever, 262, 40, Leg(150, 170), leverProps)
        thereAndBack("skin_the_cat", listOf(pose(lever, 270, 270, down, leverProps), pose(lever, 262, 345, Leg(80, 60), leverProps), skinHalf, pose(lever, 280, 150, Leg(215, 250), leverProps), pose(lever, 292, 262, Leg(262), leverProps)), 650, 700,
            "Hang and lift your knees to your chest.", "Roll your hips over your head and let your feet go down behind you.", "Stop at a comfortable stretch, then return the same way. Arms stay straight.")
        hold("german_hang", pose(lever, 292, 262, Leg(262), leverProps), "Go through a tuck until your feet point down behind you.", "Arms straight, shoulders relax slowly.", "Keep a foot on the floor at first. Stop if you feel a pinch.")
        hold("back_lever_tuck", pose(lever, 300, 178, Leg(318, 200), leverProps), "From an inverted hang, bend your knees to your chest.", "Lower your hips until your back is level.", "Face down, arms straight. Open the tuck when it feels easy.")
        val m = p(55, -8)
        val mr = ring(m)
        thereAndBack("ring_muscle_up", listOf(pose(m, 266, 268, Leg(262), mr), man(p(47, 0), p(48, 28), End(m, -1), e(50, 62), mr), man(p(50, -14), p(41, 12.5f), End(m, -1), e(48, 45), mr), man(p(57, -33), p(53, -5), End(m, -1), e(53, 29), mr)), 550, 700,
            "Hang with a false grip: wrists over the rings.", "Pull the rings to your chest and lean forward fast.", "Press out of the dip and turn the rings out on top.")
        made["ring_strict_muscle_up"] = made.getValue("ring_muscle_up").let { it.copy(times = it.times.map { t -> t * 2 }, steps = listOf("False grip, dead hang, body still.", "Pull slowly with the rings close and roll your elbows from under to over.", "Press out without a kick. Lower through the same path.")) }
        val stand = p(50, 60)
        hold("ring_shoulder_stand", man(p(47, 56), p(47, 28), listOf(End(stand, 1)), listOf(e(47, -6)), ring(stand), head = p(45, 67)), "From a tuck support, lean forward and lift your hips.", "Shoulders at ring height, elbows close to your body.", "Straighten your body. Practise with low rings and a mat.")
        hold("ring_handstand", pose(stand, 90, 90, Leg(90), ring(stand)), "Learn a steady ring shoulder stand first.", "Press to locked arms, rings turned out, arms away from the straps.", "Small wrist and shoulder corrections. Use low rings and a mat.")
        hold("ring_planche", pose(stand, 60, 180, behind, ring(stand)), "Support with the rings turned out.", "Lean forward with locked arms and bring your legs up behind you.", "Body level at ring height. Work through tuck and straddle first.")
        // Crosses, from the front.
        // (Half the width of the shoulders is added to the length of an arm.)
        val a = e(17.5f, 42, 1); val b = e(82.5f, 42, -1)
        hold("iron_cross", front(40, a, b), "Start in a support with straight arms.", "Open your arms until your hands are at shoulder height.", "Arms locked, shoulders down. Years of preparation: use bands first.", view = FRONT)
        hold("assisted_cross", front(40, a, b, e(44, 100) to e(56, 100, -1), rings(a.at, b.at) + line(36, 103, 64, 103)), "Put your feet on a box, or a band around your feet.", "Open straight arms to the sides at shoulder height.", "Take a little less help every few weeks. Elbows never bend.", view = FRONT)
        hold("l_cross", body(p(50, 40), p(50, 68), listOf(limb(p(50, 40), a, UPPER_ARM, FOREARM), limb(p(50, 40), b, UPPER_ARM, FOREARM)), listOf(listOf(p(46, 70), p(46, 74)), listOf(p(54, 70), p(54, 74))), rings(a.at, b.at)), "Hold a clean iron cross first.", "Lift straight legs in front of you until they are level.", "Shoulders down, arms locked, chest up.", view = FRONT)
        val wideA = e(15, 40, 1); val wideB = e(85, 40, -1)
        val atSide = front(15, e(42, 38, 1), e(58, 38, -1))
        reps("cross_pull", 1700, 1700, front(40, wideA, wideB), atSide, "Start in an iron cross.", "Press straight arms down and in, all the way to support.", "Lower back to the cross just as slowly.", view = FRONT)
        reps("butterfly", 1700, 1700, front(62, e(42, 38, 1), e(58, 38, -1)), front(40, wideA, wideB), "Start in a dead hang, arms straight.", "Open your arms and pull yourself up until you reach the cross.", "Elbows stay locked from start to end.", view = FRONT)
        hold("inverted_cross", man(p(50, 60), p(50, 32), listOf(e(17.5f, 55, 1), e(82.5f, 55, -1)), listOf(e(48, -2), e(52, -2, -1)), rings(p(17.5f, 55), p(82.5f, 55))), "Start in a ring handstand.", "Open straight arms to the sides while you lower.", "Stop with your arms level, body straight upside down.", view = FRONT)
        // Arms that point at the viewer.
        fun open(neck: PictoPoint, trunk: Number, hand: PictoPoint) = neck.to(trunk, TORSO).let { hip -> body(neck, hip, listOf(listOf(p((neck.x + hand.x) / 2, (neck.y + hand.y) / 2), hand)), listOf(listOf(hip.to(trunk, THIGH), hip.to(trunk, 34))), ring(hand)) }
        val c = p(50, 40)
        hold("victorian", open(p(38, 40), 0, c), "Start from a front lever on the rings.", "Pull straight arms down to your sides until your body is at ring height.", "Face up, body level, arms wide and locked.", view = SIDE_OPEN)
        reps("azarian", 2000, 1600, pose(c, 300, 180, behind, ring(c)), open(p(50, 41), 270, p(51, 40)), "Start in a back lever.", "Roll forward and up while your straight arms open to the sides.", "Stop in an iron cross. Elbows locked all the way.", view = SIDE_OPEN)
        reps("nakayama", 2000, 1600, pose(c, 250, 0, level, ring(c)), open(p(50, 41), 270, p(51, 40)), "Start in a front lever.", "Pull with straight arms that open to the sides as your body turns upright.", "Stop in an iron cross without swinging.", view = SIDE_OPEN)
        reps("pelican_curl", 1800, 1300, pose(h, 70, 262, Leg(255), r, reach = 10), pose(h, 335, 218, Leg(214), r), "Start on low rings with your hands at your chest, palms up.", "Lean forward and let your arms straighten out behind you.", "Curl yourself back up. Heavy on the biceps tendon: feet on the floor first.")
        val post = p(68, 42)
        val postProps = listOf(floor()) + ring(post)
        fun squat(neck: PictoPoint, hip: PictoPoint, other: PictoPoint) = man(neck, hip, listOf(End(post, -1)), listOf(e(50, 90), End(other, 1)), postProps)
        reps("ring_pistol", 1400, 1000, squat(p(50, 28), p(50, 56), p(64, 86)), squat(p(47, 51), p(33.5f, 75.5f), p(67, 80)), "Hold the rings in front of you and lift one leg.", "Sit back and down, heel on the floor.", "Use your arms as little as you can to stand up. Then change legs.")
    }

    private fun lever(h: PictoPoint, leg: Leg, leg2: Leg? = null, free: End? = null, trunk: Number = 0) = pose(h, 252, trunk, leg, bar(h), leg2 = leg2, free = free)
    private fun backLever(h: PictoPoint, leg: Leg, leg2: Leg? = null, free: End? = null) = pose(h, 300, 180, leg, bar(h), leg2 = leg2, free = free)

    private fun barHolds() {
        val h = p(50, 20)
        val hang = pose(h, 270, 270, down, bar(h))
        hold("active_hang", hang, "Hold the bar, thumbs around it, arms straight.", "Pull your shoulders down without bending your elbows.", "Keep the space between your shoulders and your ears.")
        hold("one_arm_hang", pose(h, 268, 272, down, bar(h), free = e(57, 67, 1)), "Hang on two hands, shoulders active.", "Let one hand go and keep that shoulder pulled down.", "Stay still without turning. Same time on each arm.")
        hold("towel_hang", pose(p(50, 32), 270, 270, down, bar(p(50, 18)) + line(50, 18, 50, 34, 4f)), "Put a towel over the bar and hold both ends.", "Squeeze hard and hang with straight arms.", "Shoulders slightly down. Step off before your grip opens.")
        hold("hanging_l_sit", pose(h, 268, 270, level, bar(h)), "Hang with active shoulders.", "Lift straight legs until they are level.", "Hold without swinging. Bend your knees to make it easier.")
        val pull = "Hang and pull straight arms down so your body rises."
        hold("tuck_front_lever", lever(h, Leg(128, 345)), pull, "Knees to your chest, back level with the floor.", "Push the bar toward your hips. Shoulder blades back and down.")
        hold("adv_tuck_front_lever", lever(h, Leg(92, 2)), pull, "Move your knees above your hips, back flat.", "Hips as high as your shoulders.")
        hold("one_leg_front_lever", lever(h, level, Leg(128, 345)), pull, "One leg straight, the other knee at your chest.", "Hips level. Train both sides.")
        hold("straddle_front_lever", lever(h, Leg(10), Leg(350)), pull, "Open straight legs wide and point your toes.", "Body level, hips high. Closer legs make it harder.")
        hold("one_arm_front_lever", lever(h, Leg(6), Leg(354), free = e(66, 41)), "Start from a very strong front lever.", "Turn slightly toward the working arm and let the other hand go.", "Body level, legs a little apart. Protect your elbow: short tries, long rests.")
        val waist = p(50, 40)
        fun touch() = pose(waist, 200, 0, level, bar(waist), reach = 19)
        hold("front_lever_touch", touch(), "Pull from a front lever until the bar meets your waist.", "Elbows bent behind you, body level.", "Hold without dropping your hips or chest.")
        reps("front_lever_pullup", 900, 1300, lever(waist, level), touch(), "Start in a front lever.", "Pull the bar to your waist while your body stays level.", "Lower to straight arms without losing the line.")
        thereAndBack("front_lever_raise", listOf(hang, pose(h, 261, 318, Leg(318), bar(h)), lever(h, level)), 650, 900, "Hang, body tight, no swing.", "Pull straight arms down and lift your body in one piece.", "Stop when you are level, then lower slowly.")
        reps("front_lever_row", 900, 1300, lever(waist, Leg(128, 345)), pose(waist, 200, 0, Leg(128, 345), bar(waist), reach = 17), "Hold a tuck front lever.", "Pull the bar to your hips, back level.", "Lower to straight arms and keep the tuck.")
        hold("straddle_back_lever", backLever(h, Leg(170), Leg(190)), "Go through a tuck until you face the floor.", "Open straight legs wide and squeeze your glutes.", "Arms straight, body level.")
        hold("one_arm_back_lever", backLever(h, Leg(176), Leg(184), free = e(42, 46, -1)), "Hold a very steady back lever first.", "Turn toward the working side and let the other hand go.", "Stay level. Stop at any pain in the elbow or biceps.")
        reps("back_lever_pullup", 1000, 1400, backLever(waist, behind), pose(waist, 340, 180, behind, bar(waist), reach = 18), "Start in a back lever.", "Bend your elbows and pull the bar to your lower back.", "Body stays level. Lower slowly.")
        val r = p(50, 62)
        hold("reverse_planche", pose(r, 118, 0, level, bar(r)), "Sit on the bar with your hands behind you.", "Lean back, arms locked, and lift your hips.", "Face up, body level above the bar. One of the hardest holds there is.")
    }

    /** Muscle-up positions on a bar at [m]. */
    private fun over(m: PictoPoint, legs: (Int) -> Leg = { Leg(listOf(258, 275, 275, 270)[it]) }, props: List<PictoProp> = bar(m), free: ((PictoPoint) -> End)? = null): List<Pictogram> {
        fun one(i: Int, arm: Number, reach: Number, trunk: Number): Pictogram = pose(m, arm, trunk, legs(i), props, reach, free = free?.invoke(m.to(arm, reach)))
        return listOf(one(0, 268, 25, 268), one(1, 222, 16, 280), one(2, 128, 9, 246), one(3, 86, 25, 258))
    }

    private fun barMoves() {
        val h = p(50, 20)
        val hang = pose(h, 270, 270, down, bar(h))
        val chin = pose(h, 238, 272, Leg(258), bar(h), reach = 9)
        val m = p(50, 40)
        val b = bar(m)
        reps("scapula_pullup", 700, 900, hang, pose(p(50, 20), 270, 270, down, bar(h), reach = 22), "Hang with straight arms.", "Pull only your shoulders down. Your body rises a few centimetres.", "Lower slowly. Elbows never bend.")
        reps("band_pullup", 900, 1500, hang.withBand(h), chin.withBand(h), "Loop a band over the bar and put a foot or knee in it.", "Pull your chin over the bar.", "Lower to straight arms. Use a lighter band over time.")
        val drape = pose(m, 18, 200, Leg(222), b, reach = 20)
        val top = pose(m, 88, 266, Leg(264), b)
        loop("pull_over", listOf(pose(m, 270, 270, down, b), pose(m, 246, 350, Leg(28), b, reach = 13), pose(m, 262, 84, Leg(140), b, reach = 22), drape, top), listOf(650, 550, 600, 600, 1100),
            "Hang, then pull as if you wanted your hips at the bar.", "Lift your legs up and over the bar while you lean back.", "Let your hips roll around the bar and finish on top with straight arms.")
        val up = over(m)
        made["negative_muscle_up"] = MoveGuide(fit(up.reversed()), listOf("Start on top of the bar, arms locked.", "Lower to your chest, then roll back slowly under the bar.", "Finish in a full hang. Take at least 5 seconds."), listOf(1300, 1500, 1500, 500), SIDE)
        val back = pose(m, 298, 250, Leg(236), b)
        val front = pose(m, 246, 300, Leg(318), b)
        loop("kipping_muscle_up", listOf(back, front) + up.drop(1), listOf(500, 450, 350, 450, 1300), "Build a small swing with straight arms.", "When your feet are in front, pull hard and snap your hips to the bar.", "Lean over fast and press. Then learn it with less and less swing.")
        thereAndBack("strict_muscle_up", up, 900, 900, "Dead hang, false grip, legs still.", "Pull high and close, then turn your elbows over slowly.", "Press to straight arms. No kick, both elbows together.")
        thereAndBack("lsit_muscle_up", over(m, { Leg(listOf(0, 0, 350, 0)[it]) }), 750, 850, "Hang with your legs level in front.", "Pull over the bar without dropping your legs.", "Press out on top, still in the L shape.")
        thereAndBack("one_arm_muscle_up", over(m, free = { n -> e(n.x + 8, n.y + 22) }), 900, 900, "Needs several clean one-arm pull-ups first.", "Pull with one hand, false grip, chest close to the bar.", "Roll over the wrist and press out with the same arm.")
        val air = pose(p(54, 6), 95, 268, Leg(266), b, reach = 14)
        loop("muscle_up_360", listOf(up[0], up[1], up[2], top, air, pose(m, 262, 268, Leg(262), b)), listOf(450, 350, 350, 350, 450, 700), "Do an explosive muscle-up.", "Push off on top, hands to your chest, and turn all the way around.", "Find the bar early and catch it with both hands.")
        val sit = pose(m, 82, 268, Leg(275), b)
        thereAndBack("hefesto", listOf(pose(m, 300, 258, Leg(248), b), pose(m, 334, 240, Leg(236), b, reach = 15), pose(m, 40, 262, Leg(262), b, reach = 12), sit), 700, 800,
            "Hang with the bar behind you, palms underhand.", "Arch your body and curl the bar toward your armpits.", "Turn over the bar and press until you sit on it. Prepare wrists and biceps for months.")
        reps("korean_dip", 1400, 1100, sit, pose(m, 22, 262, Leg(255), b, reach = 13), "Sit on the bar, then hang on straight arms with the bar behind you.", "Lower your body in front of the bar, chest open.", "Press back up until your hips touch the bar. Go only as deep as your shoulders allow.")
        val th = p(50, 34)
        val towel = bar(p(50, 18)) + line(50, 18, 50, 36, 4f)
        reps("towel_pullup", 1000, 1500, pose(th, 270, 270, down, towel), pose(th, 235, 272, Leg(258), towel, reach = 9), "Hang two towels over the bar and hold one in each hand.", "Squeeze and pull until your chin is above your hands.", "Lower slowly. Your grip will tire first: stop before it opens.")
        // From the front.
        val wide = listOf(line(14, 12, 86, 12))
        fun pulled(x: Number, y: Number, l: End, r: End, props: List<PictoProp> = wide) = p(x, y).let { n -> man(n, p(50 + (n.x - 50) * 0.8f, n.y + 27.8f), listOf(l, r), listOf(e(48, n.y + 61), e(52, n.y + 61, -1)), props, head = p(n.x, n.y - 11)) }
        val l = e(33, 12, 1); val r = e(67, 12, -1)
        loop("around_the_world", listOf(pulled(50, 32, l, r), pulled(42, 18, l, r), pulled(58, 18, l, r)), listOf(1000, 1100, 1100), "Wide grip, full hang.", "Pull up toward one hand, then move across with your chin over the bar.", "Lower on the other side. Change direction every rep.", view = FRONT)
        val help = wide + line(66, 12, 66, 34, 2.2f)
        reps("assisted_one_arm_pullup", 1200, 1600, pulled(50, 35, e(44, 12, 1), e(66, 30, -1), help), pulled(47, 20, e(44, 12, 1), e(66, 30, -1), help), "One hand on the bar, the other on a towel or band.", "Pull with the top hand. The low hand helps as little as possible.", "Lower slowly, then change arms. Hold the towel lower to make it harder.", view = FRONT)
        fun one(x: Number, y: Number) = pulled(x, y, e(48, 12, -1), e(60, (y as Int) + 22, -1))
        reps("one_arm_pullup", 1400, 1800, one(51, 36), one(52, 19), "Hang on one arm with that shoulder pulled down.", "Drive your elbow to your hip and keep your body tight.", "Chin over the bar, then lower with control. Equal work on both arms.", view = FRONT)
        made["one_arm_chin_negative"] = made.getValue("one_arm_pullup").copy(times = listOf(250, 500, 400, 4500), steps = listOf("Pull up with both hands, palms toward you.", "Let one hand go on top and stay close to the bar.", "Lower for 5 seconds to a full hang. Change arms."))
        val along = listOf(line(24, 12, 86, 12))
        fun commando(y: Number) = man(p(50, y), p(50, (y as Int) + 28), listOf(e(46, 12, 1), e(56, 12, -1)), listOf(e(47, y + 60)), along, head = p(44, y - 10))
        reps("commando_pullup", 1000, 1400, commando(35), commando(20), "Stand under the bar and hold it with one hand in front of the other.", "Pull your shoulder to the bar, head to one side.", "Lower, then go to the other side on the next rep.")
        // Around the bar, head going back first.
        loop("back_hip_circle", (0..7).map { i -> (90 + i * 45).let { t -> pose(m, t - 6, t + 180, Leg(t + 180 + if (i in 1..4) 40 else 12), b, reach = 24) } }, listOf(500, 200, 200, 200, 200, 200, 200, 500),
            "Support on the bar, then swing your legs back.", "As your hips return to the bar, lean back and keep it at your hips.", "Circle all the way around and stop on top with straight arms.")
        val toes = pose(m, 246, 18, Leg(152), b)
        loop("bar_kip", listOf(back, front, toes, pose(m, 236, 312, Leg(300), b, reach = 20), top), listOf(500, 500, 400, 500, 1200), "Swing forward and stretch your body.", "Bring your toes to the bar at the end of the swing.", "Kick up and out, pull the bar down your thighs and finish in support.")
        loop("giant_swing", (0..7).map { i -> (90 + i * 45).let { t -> pose(m, t, t, Leg(t + if (i in 1..3) 8 else -6), b) } }, listOf(500, 300, 230, 200, 200, 230, 300, 500),
            "Only with a coach, straps or a pit at first.", "Fall from a handstand with straight arms and a long body.", "Push your hips through at the bottom and rise back to the handstand.")
        // Big swings, and letting go. In the air the hands are at the chest.
        fun air(x: Number, y: Number, trunk: Int, leg: Leg, hands: Int = 45) = p(x, y).let { n ->
            pose(n.to(trunk + hands, 17), trunk + hands + 180, trunk, leg, b, reach = 17)
        }
        fun tuck(trunk: Int) = Leg(trunk + 115, trunk - 50)
        val far = pose(m, 242, 250, Leg(244), b); val low = pose(m, 270, 271, Leg(264), b); val high = pose(m, 305, 318, Leg(330), b)
        loop("alley_oop", listOf(far, low, high, pose(m, 352, 290, Leg(20, 5), b, reach = 19), air(74, -4, 282, Leg(25, 15)), air(52, -10, 274, Leg(12, 5)), air(23, 12, 268, Leg(330, 240)), pose(m, 208, 264, Leg(285, 250), b)), listOf(450, 380, 300, 280, 260, 280, 260, 650),
            "Swing big. At the front, pull and lift your legs as if you sat down.", "Let go and throw yourself backward over the bar, sitting sideways.", "Catch the bar in front of you on the other side. Learn it low, over mats, with a spotter.")
        fun flipped(f: Pictogram) = Pictogram(
            p(100 - f.head.x, f.head.y), f.headRadius, f.limbs.map { it.copy(a = p(100 - it.a.x, it.a.y), b = p(100 - it.b.x, it.b.y)) },
            f.props.map { it.copy(a = p(100 - it.a.x, it.a.y), b = p(100 - it.b.x, it.b.y)) },
        )
        val turnedOver = air(97, 42, 200, tuck(200)); val caught = pose(m, 214, 258, Leg(300, 250), b)
        val before = listOf(far, low, high, pose(m, 322, 12, Leg(50, 30), b), air(92, 42, 98, tuck(98)), turnedOver)
        loop("gienger", before + listOf(turnedOver, flipped(caught)), listOf(450, 380, 280, 260, 260, 1, 300, 700),
            "Swing high in front, body stretched.", "Let go at the end of the swing, one hand a moment later than the other: flip backward and turn half around.", "Look for the bar and catch it with both hands. Only with mats and a coach.")
        // After the half turn the 3D athlete is posed from the other side of the bar.
        stage["gienger"] = before + listOf(flipped(turnedOver), caught)
        loop("shrimp_flip", listOf(high, low, pose(m, 262, 335, Leg(75, 255), b), air(45, 84, 8, Leg(168, 34), 80), air(47, 91, 85, Leg(195, 190), 5), air(45, 84, 150, Leg(215, 200), -55), air(38, 66, 215, Leg(290, 200), -20), pose(m, 232, 262, Leg(276, 250), b)), listOf(420, 280, 330, 260, 260, 260, 260, 650),
            "Swing, and on the way back bring your legs up between your arms.", "Let go as your legs pass and pull your body through under the bar.", "Finish the flip and catch the bar again in front of you. Only with mats and a coach.")
        val s = p(50, 10)
        val lifted = man(p(37, 25), p(30, 52), e(50, 10, -1), e(46, 62), bar(s))
        val floating = man(p(36, 23), p(32, 50.5f), e(45, 32, -1), e(43, 72), bar(s))
        val sb = pose(s, 244, 250, Leg(236), bar(s)); val sm = pose(s, 270, 272, Leg(264), bar(s)); val sf = pose(s, 294, 298, Leg(306), bar(s))
        fun turns(id: String, how: String) = loop(id, listOf(sf, sm, sb, lifted, floating, lifted, sm), listOf(420, 380, 280, 300, 300, 300, 420), "Needs a clean, high 360 first.", how, "Look for the bar early and catch with soft shoulders. Use a mat.")
        turns("swing_540", "Float, hands to your chest, and turn one and a half times.")
        turns("swing_720", "Go higher, stay thin and turn two full times.")
    }

    private fun Pictogram.withBand(h: PictoPoint): Pictogram = copy(props = props + PictoProp(h, limbs.last().b, 1.6f))

    private fun poleRopeBand() {
        fun flag(leg: List<Leg>, trunk: Number = 0): Pictogram {
            val neck = p(34, 44)
            val hip = neck.to(trunk, TORSO)
            return body(neck, hip, listOf(listOf(p(19, 30)), listOf(p(19, 58))), leg.map { listOf(hip.to(it.thigh, THIGH), hip.to(it.thigh, THIGH).to(it.shin, SHIN)) }, pole(17))
        }
        hold("human_flag_tuck", flag(listOf(Leg(328, 200))), "Wide grip on the pole, bottom arm locked.", "Push with the bottom arm, pull with the top one, knees to your chest.", "Hips level and facing forward. Train both sides.")
        hold("straddle_flag", flag(listOf(Leg(16), Leg(344))), "From a tuck flag, open straight legs wide.", "Bottom arm locked, top arm long.", "Body level. Bring your legs together over the weeks.")
        hold("vertical_flag", flag(listOf(Leg(84)), 84), "Hold the pole low with one hand and high with the other.", "Kick up until your body is almost upright beside the pole.", "Bottom arm locked. Lower slowly toward level as you get stronger.")
        val n = p(33, 50)
        fun onShoulder(top: Number, low: Number, post: Number) = body(n, n.to(0, TORSO), listOf(limb(n, e(post, top, 1), UPPER_ARM, FOREARM), limb(n, e(post, low, -1), UPPER_ARM, FOREARM)), listOf(listOf(n.to(0, 45), n.to(0, 62))), pole(post), head = p(20, 51))
        hold("shoulder_flag", onShoulder(34, 61, 28), "Put the pole on your shoulder, right beside your neck.", "One hand near that shoulder, the other above it. Pull the pole tight and lift your legs.", "Body straight and level. Bend your knees to make it easier.")
        stage["shoulder_flag"] = listOf(onShoulder(42, 55, 28))
        val rope = listOf(line(50, 2, 50, 96, 2.8f))
        fun climb(a: Number, b: Number, neckY: Number, leg: Leg, foot: Leg) = p(47, neckY).let { k -> body(k, k.to(270, TORSO), listOf(limb(k, e(50, a, -1), UPPER_ARM, FOREARM), limb(k, e(50, b, -1), UPPER_ARM, FOREARM)), listOf(leg, foot).map { val hip = k.to(270, TORSO); listOf(hip.to(it.thigh, THIGH), hip.to(it.thigh, THIGH).to(it.shin, SHIN)) }, rope) }
        val clamp = Leg(275, 268)
        thereAndBack("rope_climb", listOf(climb(20, 30, 44, down, clamp), climb(20, 30, 44, Leg(325, 262), Leg(330, 262)), climb(20, 30, 33, down, clamp), climb(20, 10, 33, down, clamp)), 700, 700,
            "Hold the rope high, squeeze it between your feet.", "Bring your knees up, lock your feet, then stand and reach.", "Come down hand under hand. Never slide.")
        thereAndBack("lsit_rope_climb", listOf(climb(20, 30, 44, level, Leg(2)), climb(20, 30, 33, level, Leg(2)), climb(20, 10, 33, level, Leg(2))), 750, 750,
            "Sit or hang with your legs level in front.", "Pull with your arms only, short reaches.", "Legs stay level all the way. Climb down with control.")
        val wb = p(44, 12)
        val stall = listOf(line(38, 4, 38, 96, 3.2f)) + (0..6).map { line(38, 14 + it * 13, 42, 14 + it * 13, 3f) }
        reps("wall_bar_leg_raise", 900, 1300, pose(wb, 270, 270, down, stall), pose(wb, 270, 270, Leg(12), stall), "Hang with your back flat on the wall bars.", "Raise straight legs to hip height or higher.", "Lower slowly. The bars stop you from swinging.")
        stage["wall_bar_leg_raise"] = listOf(down, down, Leg(12), Leg(12)).map { pose(wb, 270, 270, it, bar(wb)) }
        val h = p(50, 20)
        hold("band_front_lever", lever(h, level).let { f -> f.copy(props = f.props + line(h.x, h.y, f.limbs[1].b.x + 6, f.limbs[1].b.y, 1.6f)) }, "Loop a band over the bar and under your hips or feet.", "Pull straight arms down until your body is level.", "Use a lighter band when you can hold 15 seconds.")
        val d = p(50, 60)
        hold("band_planche", pose(d, 62, 180, behind, rails(d, 24)).let { f -> f.copy(props = f.props + line(f.limbs[1].b.x, f.limbs[1].b.y - 60, f.limbs[1].b.x, f.limbs[1].b.y + 4, 1.6f)) }, "Hang a long band from a high bar and lie in it with your hips.", "Lean forward with locked arms and lift your legs.", "Body level, back round. Change to a lighter band over time.")
        val m = p(50, 40)
        made["band_muscle_up"] = MoveGuide(fit(over(m).map { it.withBand(m) }), listOf("Loop a band over the bar and stand in it.", "Pull to your hips, then lean fast over the bar.", "Press to straight arms. Use the band to learn the turn, not to bounce."), listOf(600, 450, 700, 1600), SIDE)
    }

    private fun hands() {
        val h = p(50, 90)
        fun up(props: List<PictoProp> = ground) = pose(h, 90, 90, Leg(90), props)
        /** Upper arm up from an elbow on the floor, forearm flat. */
        fun forearms(elbow: PictoPoint, upper: Number, trunk: Number, leg: Leg, head: PictoPoint? = null, props: List<PictoProp> = ground): Pictogram {
            val neck = elbow.to(upper, UPPER_ARM)
            val hip = neck.to(trunk, TORSO)
            return body(neck, hip, listOf(listOf(elbow, p(elbow.x + FOREARM, elbow.y))), listOf(listOf(hip.to(leg.thigh, THIGH), hip.to(leg.thigh, THIGH).to(leg.shin, SHIN))), props, head)
        }
        val el = p(48, 90)
        hold("forearm_stand", forearms(el, 88, 90, Leg(90), p(56, 82)), "Forearms on the floor, elbows under your shoulders.", "Walk your feet in and kick up gently.", "Push the floor away and squeeze your glutes. Use a wall at first.")
        hold("hollow_back", forearms(el, 74, 104, Leg(62, 48), p(60, 83)), "Start from a steady forearm stand.", "Push your chest through and let your hips go the other way.", "Legs reach back as a balance. Warm up your back and shoulders well.")
        hold("forearm_planche", forearms(p(54, 90), 52, 178, Leg(178)), "Forearms on the floor, elbows under your hips.", "Lean far forward with your shoulders in front of your elbows.", "Lift your feet, body level. Start with your knees tucked.")
        thereAndBack("tiger_bend", listOf(up(), pose(h, 118, 88, Leg(88), ground, reach = 19), body(p(38.5f, 77), p(38.5f, 49), listOf(listOf(p(38, 90), p(50, 90))), listOf(listOf(p(38.5f, 32), p(38.5f, 15))), ground, p(45.5f, 84))), 900, 900,
            "Start in a steady handstand.", "Lower your elbows to the floor behind your hands, slowly.", "Lean forward and push back up to locked arms. Use a wall at first.")
        hold("headstand", man(p(50, 76), p(50, 48), listOf(e(63, 90, 1)), listOf(e(50, 14)), ground, head = p(50, 85)), "Head and hands on the floor in a triangle.", "Walk your feet in and lift your hips, then your legs.", "Most of the weight is on your hands. Stop if your neck hurts.")
        val wall = listOf(floor(), line(9, 4, 9, 92, 3.2f))
        thereAndBack("wall_walk", listOf(pose(p(76, 90), 98, 200, Leg(200), wall), pose(p(66, 90), 92, 150, Leg(152), wall), pose(p(27, 90), 90, 100, Leg(102), wall)), 900, 900, "Start in a push-up with your feet at the wall.", "Walk your feet up and your hands toward the wall.", "Stop when your chest is close to it, then walk back down. Keep enough strength for the way down.")
        fun steps(a: Number, b: Number) = man(p(50, 66), p(51, 38), listOf(e(a, 90, 1), e(b, 90, 1)), listOf(e(54, 4, -1), e(47, 6, -1)), ground)
        loop("handstand_walk", listOf(steps(46, 55), steps(50, 50), steps(55, 46), steps(50, 50)), listOf(280, 280, 280, 280), "Hold a steady handstand first.", "Lean a little forward, then move one hand a short step.", "Legs together and quiet. Turn out to the side if you lose balance.")
        val w2 = listOf(floor(), line(64, 4, 64, 92, 3.2f))
        fun tap(a: End, b: End) = man(p(50, 66), p(53, 38.2f), listOf(a, b), listOf(e(60, 5, -1), e(59, 5, -1)), w2)
        val both = tap(e(48, 90, 1), e(52, 90, 1))
        loop("handstand_shoulder_tap", listOf(both, tap(e(42, 70, 1), e(52, 90, 1)), both, tap(e(48, 90, 1), e(42, 70, 1))), listOf(700, 700, 700, 700), "Handstand with your chest or feet at the wall.", "Move your weight to one hand and touch your shoulder with the other.", "Put it down softly and change. Hips stay still.")
        thereAndBack("press_handstand", listOf(pose(h, 86, 160, Leg(256), ground), pose(h, 72, 118, Leg(222), ground), pose(h, 80, 96, Leg(150), ground), up()), 800, 700,
            "Hands on the floor, legs straight or wide, shoulders over your hands.", "Lean forward until your feet float, arms locked.", "Stack your hips over your shoulders, then close your legs above you.")
        hold("japanese_handstand", man(p(50, 75), p(50, 47), listOf(e(25, 90, 1), e(75, 90, -1)), listOf(e(49, 13), e(51, 13, -1)), ground, head = p(50, 85)), "Start in a handstand near a wall.", "Move your hands out step by step, fingers outward.", "Arms locked, body straight, head just above the floor.", view = FRONT)
        fun elbowLever(leg: Leg, leg2: Leg?, free: End?): Pictogram {
            val neck = p(61, 71)
            val hip = neck.to(181, TORSO)
            return body(neck, hip, listOfNotNull(listOf(p(50, 78), p(51, 90)), free?.let { limb(neck, it, UPPER_ARM, FOREARM) }), listOfNotNull(leg, leg2).map { listOf(hip.to(it.thigh, THIGH), hip.to(it.thigh, 34)) }, ground)
        }
        hold("elbow_lever", elbowLever(Leg(179), null, null), "Hands on the floor, fingers to the side or back.", "Put your elbows into your belly beside the hip bones.", "Lean forward until your feet float and your body is level.")
        hold("one_arm_elbow_lever", elbowLever(Leg(170), Leg(188), e(85, 67)), "Start in an elbow lever with your legs wide.", "Move your weight onto one elbow, in front of the hip.", "Stretch the other arm forward. Body level.")
        hold("frog_stand", man(p(60, 64), p(38, 47), listOf(e(54, 90, -1)), listOf(e(37, 68, 1)), ground, head = p(70, 70)), "Squat, hands on the floor, knees outside your elbows.", "Lean forward and let your knees rest on your arms.", "Lift one foot, then the other. Look ahead of your hands.")
        hold("one_arm_handstand", man(p(51, 65), p(50, 37), listOf(e(50, 90, 1), e(71, 53, 1)), listOf(e(42, 5), e(60, 5, -1)), ground), "Hold a two-arm handstand for a minute first.", "Move your hips slowly over one hand, legs wide.", "Lighten the other hand until it leaves the floor. This takes years.", view = FRONT)
        hold("dragon_press", body(p(26, 86), p(26, 86).to(24, TORSO), listOf(listOf(p(39, 88), p(51, 89))), listOf(listOf(p(26, 86).to(24, 45), p(26, 86).to(24, 62))), ground, head = p(15, 85)), "Lie down, straight arms beside your hips, palms on the floor.", "Press your hands down and lift your body in one line.", "Only your upper back and arms touch the floor.")
        hold("floor_victorian", body(p(26, 78), p(54, 77), listOf(listOf(p(33, 89), p(45, 89))), listOf(listOf(p(71, 77), p(88, 77))), ground), "Lie face up, forearms on the floor close to your body.", "Press down and lift your back, hips and legs together.", "Body level, only your forearms touch the floor.")
        reps("scapula_pushup", 800, 800, plank(p(12, 88), 65, e(70, 90, -1), ground), plank(p(12, 88), 69, e(68, 92, -1), ground).let { f -> plank(p(12, 88), 69, e(71, 90, -1), f.props) }, "Push-up position, arms locked.", "Let your chest sink between your shoulder blades.", "Push the floor away and round your upper back. Elbows never bend.")
        reps("sphinx_pushup", 1200, 900, plank(p(12, 88), 66, e(78, 90, -1), ground), plank(p(12, 88), 79, e(79, 90, -1), ground), "Push-up position, hands a little in front of your shoulders.", "Bend your elbows straight back until your forearms touch the floor.", "Press up with your triceps. Do it on your knees to make it easier.")
        val foot = p(12, 90); val hand = p(70, 90)
        val hipHigh = p(30, 61.2f)
        fun hindu(neck: PictoPoint, hip: PictoPoint) = man(neck, hip, listOf(End(hand, -1)), listOf(End(foot, 1)), ground)
        val dive = plank(p(12, 90), 83, End(hand, -1), ground)
        loop("hindu_pushup", listOf(hindu(meet(hipHigh, TORSO, hand, ARM), hipHigh), dive, hindu(p(66, 65), p(45.6f, 84.2f)), dive), listOf(900, 700, 900, 700), "Start with your hips high, arms and legs straight.", "Bend your elbows and dive forward close to the floor.", "Push your chest up and look ahead, then go back the same way.")
    }

    private fun floorAndLegs() {
        fun arch(neck: PictoPoint, hip: PictoPoint, head: PictoPoint) = man(neck, hip, listOf(e(24, 90, 1)), listOf(e(71, 90, -1)), ground, head)
        val bridge = arch(p(32, 66), p(59, 58), p(25, 75))
        hold("bridge", bridge, "Lie down, feet close to your hips, hands beside your ears.", "Push up until your arms are as straight as you can.", "Push your chest toward your hands. Come down slowly.")
        fun bent(neck: PictoPoint, hip: PictoPoint, head: PictoPoint) = man(neck, hip, listOf(e(24, 90, -1)), listOf(e(67, 90, 1)), ground, head)
        reps("bridge_pushup", 1300, 1000, bent(p(32, 66), p(58, 60), p(25, 75)), bent(p(30, 77), p(56.5f, 68), p(21, 84)), "Start in a bridge.", "Bend your elbows until your head almost touches the floor.", "Push back up, chest over your hands.")
        val n = p(28, 66)
        hold("reverse_plank", body(n, n.to(340, TORSO), listOf(listOf(p(27.5f, 79), p(27, 90))), listOf(listOf(n.to(340, 45), n.to(340, 62))), ground), "Sit with straight legs, hands under your shoulders.", "Lift your hips until your body is one line, face up.", "Arms locked, chest open, glutes tight.")
        fun seated(leg: Leg) = p(59, 65).let { neck -> val hip = p(40, 85); body(neck, hip, listOf(limb(neck, e(64, 88, -1), UPPER_ARM, FOREARM)), listOf(listOf(hip.to(leg.thigh, THIGH), hip.to(leg.thigh, 34))), ground) }
        reps("compression_lift", 700, 900, seated(Leg(357)), seated(Leg(16)), "Sit with straight legs, hands on the floor beside your knees.", "Lean forward and lift both legs without leaning back.", "Hold a moment and lower. It opens the way to the V-sit.")
        fun prone(hand: End) = man(p(60, 77), p(33, 85), listOf(hand), listOf(e(-1, 87)), ground)
        reps("prone_pull", 1000, 1000, prone(e(84, 72, -1)), prone(e(61, 85, -1)), "Lie face down, arms forward, chest a little up.", "Pull your elbows down to your ribs as if you did a pull-up.", "Squeeze your shoulder blades, then reach forward again.")
        val table = listOf(floor(), line(13, 35, 59, 35, 3.6f), line(16, 35, 16, 92, 3.4f))
        reps("table_row", 900, 1300, plank(p(8, 88), 61, e(57, 37, -1), table), plank(p(8, 88), 50, e(57, 37, -1), table), "Check that the table is heavy and can't tip.", "Lie under it, hold the edge and pull your chest up.", "Lower with a straight body. Bend your knees to make it easier.")
        val edge = p(57, 37)
        stage["table_row"] = listOf(61, 61, 50, 50).map { plank(p(8, 88), it, End(edge, -1), listOf(floor(), rod(edge.x, edge.y))) }
        hold("horse_stance", body(p(50, 45), p(50, 73), listOf(listOf(p(39, 53), p(47, 60)), listOf(p(61, 53), p(53, 60))), listOf(listOf(p(33.5f, 73), p(32, 90)), listOf(p(66.5f, 73), p(68, 90))), ground), "Feet very wide, toes slightly out.", "Sit down until your thighs are level.", "Back tall, knees over your feet. Breathe slowly.", view = FRONT)
        val seat = bench(16, 42, 74)
        fun one(neck: PictoPoint, hip: PictoPoint, other: PictoPoint) = man(neck, hip, listOf(e(neck.x + 23, neck.y + 6)), listOf(e(50, 90), End(other, 1)), seat)
        reps("box_pistol", 1400, 1000, one(p(50, 28), p(50, 56), p(64, 86)), one(p(44, 44.5f), p(33, 70), p(66, 74)), "Stand on one leg in front of a bench.", "Sit back slowly until you touch it. Don't drop.", "Stand up on the same leg. A lower bench makes it harder.")
        fun kneel(deg: Number): Pictogram { val knee = p(50, 88); val hip = knee.to(deg, THIGH); val neck = hip.to(deg, TORSO); return body(neck, hip, listOf(limb(neck, End(neck.to(300, 20), -1), UPPER_ARM, FOREARM)), listOf(listOf(knee, p(33, 89))), ground) }
        val kneeSteps = arrayOf("Kneel on a mat, body in one line from knees to head.", "Lean back slowly without bending at the hips.", "Return by pushing your shins into the floor. Go lower over the weeks.")
        reps("reverse_nordic", 1400, 1000, kneel(90), kneel(128), *kneeSteps)
        reps("natural_leg_extension", 1700, 1200, kneel(90), kneel(150), "Kneel on a mat, body in one line.", "Lean back until your shoulders are close to the floor.", "Pull yourself up with your thighs only. No bend at the hips.")
        reps("nordic_curl", 2000, 1300, kneel(90), kneel(38), "Kneel with your feet held down by a partner or a bar.", "Lean forward in one line, as slowly as you can.", "Catch yourself with your hands and push back up a little.")
        val lying = p(24, 86)
        fun walk(hip: PictoPoint, foot: End) = man(lying, hip, listOf(e(47, 88, 1)), listOf(foot), ground, head = p(13, 85))
        loop("hamstring_walkout", listOf(walk(p(50, 75), e(68, 89)), walk(p(51, 78), e(77, 89)), walk(p(51.5f, 81), e(84, 89)), walk(p(51, 78), e(77, 89))), listOf(600, 600, 600, 600), "Lift your hips into a bridge, heels on the floor.", "Walk your heels away in small steps, hips stay up.", "Walk them back in. Stop before your back arches.")
        val lean = listOf(floor(), line(30, 4, 30, 92, 3.2f))
        fun toes(up: Int) = man(p(36, 32), p(38, 59.9f), listOf(e(39, 57, -1)), listOf(e(56, 88)), lean + line(56, 90, 63, 90 - up, 3.4f))
        reps("tibialis_raise", 600, 900, toes(0), toes(6), "Lean your back on a wall, feet a step in front of you.", "Lift your toes as high as you can, heels down.", "Lower slowly. Good for shins and knees.")
        loop("broad_jump", listOf(man(p(30, 44), p(14, 67), e(12, 58, 1), e(22, 90), ground), man(p(52, 18), p(38, 42), e(75, 12, -1), e(12, 63), ground), man(p(66, 38), p(52, 62), e(88, 38, -1), e(78, 76), ground), man(p(84, 48), p(66, 69), e(107, 55, -1), e(78, 90), ground)), listOf(350, 350, 350, 1000),
            "Bend your knees and swing your arms back.", "Jump forward as far as you can, body long.", "Land softly on both feet and stay still.")
    }

    /** Stretches and mobility ([Mobility]). */
    private fun stretches() {
        val knee = p(38, 88)
        fun straight(hip: PictoPoint, deg: Number) = listOf(hip.to(deg, THIGH), hip.to(deg, 34))
        fun arm(neck: PictoPoint, end: End) = limb(neck, end, UPPER_ARM, FOREARM)
        fun leg(hip: PictoPoint, end: End) = limb(hip, end, THIGH, SHIN)

        run {
            val hip = p(46, 73.5f); val neck = hip.to(93, TORSO)
            hold("hip_flexor_stretch", body(neck, hip, listOf(arm(neck, e(58, 66, -1))), listOf(listOf(p(37.3f, 88), p(20.4f, 89.5f)), leg(hip, e(65, 90, 1))), ground),
                "Kneel on one knee, the other foot in front of you.", "Tighten the glute of the back leg and tuck your hips under.", "Move your hips forward a little without arching your back. Then change sides.")
        }
        run {
            val hip = p(35, 73); val neck = hip.to(86, TORSO)
            hold("couch_stretch", body(neck, hip, listOf(arm(neck, e(49, 66, -1))), listOf(listOf(p(27, 88), p(25, 71)), leg(hip, e(54, 90, 1))), listOf(floor(), line(21, 4, 21, 92, 3.2f))),
                "Kneel in front of a wall, one shin up against it, a mat under the knee.", "Put the other foot in front of you and lift your chest.", "Tighten your glute. Move away from the wall if your knee hurts. Then change sides.")
        }
        run {
            val hip = p(28, 85); val neck = hip.to(35, TORSO)
            hold("forward_fold", body(neck, hip, listOf(arm(neck, e(61, 84, -1))), listOf(straight(hip, 357)), ground),
                "Sit with your legs straight, toes up.", "Tip your hips forward first and keep your back long.", "Reach to your shins or feet and breathe out slowly. Bent knees are fine.")
        }
        run {
            val foot = p(12, 90); val hand = p(70, 90); val hip = p(30, 61.2f)
            hold("downward_dog", man(meet(hip, TORSO, hand, ARM), hip, listOf(End(hand, -1)), listOf(End(foot, 1)), ground),
                "From hands and knees, lift your hips high.", "Push the floor away until arms and back are one line.", "Let your heels sink. Bend your knees if your back gets round.")
        }
        run {
            val hip = p(42, 85.5f); val neck = hip.to(45, TORSO)
            hold("cobra_stretch", body(neck, hip, listOf(arm(neck, e(64, 90, -1))), listOf(straight(hip, 184)), ground, head = neck.to(78, 11)),
                "Lie face down, hands beside your chest.", "Push up until your belly opens, hips stay on the floor.", "Shoulders down, look ahead. Go lower if your lower back pinches.")
        }
        run {
            val hip = p(36, 83); val neck = hip.to(60, TORSO)
            hold("deep_squat_hold", man(neck, hip, listOf(e(63, 68, -1)), listOf(e(49, 90, 1)), ground),
                "Feet as wide as your shoulders, toes a little out.", "Sit as deep as you can with your heels down.", "Push your knees out with your elbows and lift your chest. Hold a pole if you fall back.")
        }
        run {
            val hip = p(22, 90).to(62, 34); val neck = hip.to(62, TORSO)
            hold("calf_stretch", man(neck, hip, listOf(e(75, 38, -1)), listOf(e(22, 90, 1), e(46, 90, 1)), listOf(floor(), line(78, 4, 78, 92, 3.2f))),
                "Hands on a wall, one foot far behind the other.", "Back leg straight, heel on the floor, toes forward.", "Lean in until the calf pulls. Bend the back knee for the deep calf. Then change sides.")
        }
        run {
            val hip = p(37, 79.5f); val neck = hip.to(350, TORSO)
            hold("child_pose", body(neck, hip, listOf(arm(neck, e(87, 89, -1))), listOf(listOf(p(52, 87.5f), p(36, 89.5f))), ground, head = p(75, 85)),
                "Kneel and sit back on your heels.", "Fold forward and reach as far as you can.", "Let your chest sink and breathe into your back.")
        }
        run {
            val hip = p(54, 85); val neck = hip.to(142, TORSO)
            hold("seated_shoulder_stretch", man(neck, hip, listOf(End(p(20, 89), 1)), listOf(e(80, 90, 1)), ground),
                "Sit with bent knees, hands on the floor behind you, fingers back.", "Straighten your arms and open your chest.", "Slide your hips forward until the front of your shoulders pulls. Never into pain.")
        }
        run {
            val hip = p(33, 56); val neck = hip.to(355, TORSO)
            hold("wall_shoulder_stretch", man(neck, hip, listOf(e(84, 50, -1)), listOf(e(36, 90, 1)), listOf(floor(), line(87, 4, 87, 92, 3.2f))),
                "Hands on a wall at hip height, then walk back.", "Hips over your feet, arms straight, head between them.", "Let your chest sink toward the floor. Bend your knees a little.")
        }
        run {
            val neck = p(24, 86); val hip = p(51, 86)
            hold("knee_hug", body(neck, hip, listOf(arm(neck, e(43, 71, -1))), listOf(listOf(hip.to(112, THIGH), hip.to(112, THIGH).to(20, SHIN))), ground),
                "Lie on your back.", "Pull both knees to your chest with your hands.", "Shoulders stay on the floor. Breathe out and pull a little closer.")
        }
        // On hands and knees: the hands stay, the hips move over the knees.
        fun fours(hand: PictoPoint, thigh: Number, trunk: Number): Pictogram {
            val hip = knee.to(thigh, THIGH); val neck = hip.to(trunk, TORSO)
            return body(neck, hip, listOf(arm(neck, End(hand, -1))), listOf(listOf(knee, p(21, 89.5f))), ground)
        }
        reps("wrist_rock", 1200, 1200, fours(p(66.5f, 90), 102, 10), fours(p(66.5f, 90), 68, 12),
            "Hands and knees on the floor, fingers forward.", "Move your shoulders slowly past your fingers, palms down.", "Go back and repeat. Turn your fingers out or back for another side of the wrist.")
        reps("rock_back", 1400, 1200, fours(p(75, 89.5f), 90, 10), fours(p(75, 89.5f), 132, 356),
            "Hands and knees on the floor, hands a little in front of your shoulders.", "Push your hips back toward your heels, back long.", "Stop before your lower back gets round, then come forward again.")
        run {
            val foot = p(12, 88); val hand = p(70, 90); val hip = p(30, 59.1f)
            reps("dog_to_plank", 1200, 1200, man(meet(hip, TORSO, hand, ARM), hip, listOf(End(hand, -1)), listOf(End(foot, 1)), ground), plank(foot, 65, End(hand, -1), ground),
                "Start in downward dog: hips high, arms and back in one line.", "Roll forward to a strong plank, shoulders over your hands.", "Push the floor away and lift your hips back up, heels toward the floor.")
        }
        run {
            val low = p(35, 81); val high = p(47, 56.5f)
            reps("squat_to_stand", 1500, 1500, man(low.to(32, TORSO), low, listOf(e(56, 88, -1)), listOf(e(48, 90, 1)), ground), man(high.to(302, TORSO), high, listOf(e(56, 88, -1)), listOf(e(48, 90, 1)), ground),
                "Bend down and hold your toes.", "Sit into a deep squat, chest up, heels down.", "Keep your toes in your hands and straighten your legs until they pull.")
        }
        run {
            val post = listOf(floor(), line(70, 4, 70, 92, 3.2f))
            fun swing(deg: Int) = man(p(49, 28), p(48, 56), listOf(e(69, 42, -1)), listOf(e(48, 90, 1), End(p(48, 56).to(deg, 33.5f), 1)), post)
            loop("leg_swing", listOf(swing(238), swing(268), swing(322), swing(268)), listOf(420, 420, 420, 420),
                "Stand tall and hold a wall or a pole.", "Swing one straight leg forward and back, loose from the hip.", "Your back stays quiet. Go higher little by little, then change legs.")
        }
        run {
            val up = p(48, 56); val back = p(38, 59)
            fun hands(neck: PictoPoint, trunk: Int) = arm(neck, End(neck.to(trunk + 200, 14), 1))
            fun at(hip: PictoPoint, trunk: Int) = hip.to(trunk, TORSO).let { neck -> body(neck, hip, listOf(hands(neck, trunk)), listOf(leg(hip, e(48, 90, 1))), ground) }
            reps("hip_hinge", 1300, 1000, at(up, 90), at(back, 12),
                "Stand with your feet under your hips, knees soft, arms crossed on your chest.", "Push your hips back as if to close a door, back flat.", "Stop when the back of your thighs pulls, then stand tall.")
        }
        run {
            val neck = p(50, 28); val hip = p(50, 56)
            fun at(deg: Int) = man(neck, hip, listOf(End(neck.to(deg, 24.8f), -1)), listOf(e(50, 90, 1)), ground)
            thereAndBack("arm_sweep", listOf(at(245), at(290), at(335), at(20), at(65), at(95)), 260, 260,
                "Stand tall, arms straight, thumbs forward.", "Swing both arms from behind you to overhead.", "Ribs down: your arms move, your lower back doesn't.")
        }
    }

    /** Moves of the first library that had only a written cue. */
    private fun olderMoves() {
        fun knees(neckY: Number): Pictogram { val knee = p(30, 88); val len = TORSO + THIGH; val dy = 88 - neckY.toFloat(); val neck = p(30 + sqrt(len * len - dy * dy), neckY); val hip = p(30 + (neck.x - 30) * THIGH / len, 88 - dy * THIGH / len); return body(neck, hip, listOf(limb(neck, e(71, 90, -1), UPPER_ARM, FOREARM)), listOf(listOf(knee, p(15, 80))), ground) }
        reps("knee_pushup", 1200, 800, knees(65), knees(82), "Knees on the floor, body straight from knees to head.", "Lower your chest to the floor, elbows about 45°.", "Push up without bending at the hips.")
        val w = listOf(floor(), line(80, 4, 80, 92, 3.2f))
        reps("wall_pushup", 1100, 800, plank(p(36, 90), 32, e(78, 42, -1), w), plank(p(36, 90), 35, e(78, 42, -1), w), "Stand an arm's length from a wall, hands at chest height.", "Bend your elbows and bring your chest to the wall.", "Push back to straight arms. Step back to make it harder.")
        val step = bench(4, 26, 64)
        reps("elevated_pike_pushup", 1300, 1000, man(p(52, 68), p(46, 40.6f), listOf(e(61, 90, 1)), listOf(e(20, 62, -1)), step), man(p(55, 75), p(47, 48), listOf(e(61, 90, 1)), listOf(e(20, 62, -1)), step), "Feet on a box, hips above your shoulders.", "Lower your head to the floor in front of your hands.", "Push back up. A higher box makes it harder.")
        fun oneArm(neckY: Number) = plank(p(12, 88), neckY, e(68, 90, -1), ground).let { f -> val s = f.limbs[1]; body(s.a, s.b, listOf(listOf(f.limbs[2].b, f.limbs[3].b), limb(s.a, End(p(s.b.x + 6, s.b.y - 6), 1), UPPER_ARM, FOREARM)), listOf(listOf(f.limbs[4].b, f.limbs[5].b)), ground) }
        reps("one_arm_pushup", 1300, 1000, oneArm(66), oneArm(82), "Feet wide, one hand under your chest, the other behind your back.", "Lower slowly with your shoulders and hips square.", "Push up without twisting. Start with your hand on a bench.")
        val sit = listOf(floor(), line(34, 4, 34, 92, 3.2f))
        hold("wall_sit", man(p(41, 44), p(41, 72), listOf(e(56, 63, -1)), listOf(e(59, 90)), sit), "Lean your back flat on a wall.", "Slide down until your thighs are level.", "Knees above your feet. Breathe and stay.")
        fun toes(y: Number, props: List<PictoProp> = ground) = man(p(50, y), p(50, (y as Int) + 28), listOf(e(53, y + 25, -1)), listOf(e(50, y + 62)), props + line(50, y + 62, 55, 90, 4f))
        reps("calf_raise", 700, 1200, toes(28), toes(22), "Stand tall, feet hip width.", "Rise as high as you can on your toes.", "Pause, then lower slowly.")
        fun oneToe(y: Number) = man(p(50, y), p(50, (y as Int) + 28), listOf(e(71, y + 14, 1)), listOf(e(50, y + 62), e(42, y + 56)), listOf(floor(), line(74, 4, 74, 92, 3.2f), line(50, y + 62, 55, 90, 4f)))
        reps("single_leg_calf_raise", 800, 1300, oneToe(28), oneToe(22), "Stand on one foot, a finger on the wall.", "Rise as high as you can and pause.", "Lower slowly. Do all reps, then change legs.")
        val box = bench(56, 88, 74)
        loop("step_up", listOf(man(p(46, 28), p(42, 56), listOf(e(48, 53, -1)), listOf(e(64, 71), e(40, 90)), box), man(p(66, 11), p(64, 39), listOf(e(68, 36, -1)), listOf(e(64, 71), e(62, 71)), box)), listOf(1100, 1200), "One whole foot on the bench.", "Push through that heel and stand up tall.", "Step down slowly with the same leg working. Then change legs.")
        fun side(x: Number, l: List<PictoPoint>, r: List<PictoPoint>) = body(p(x, 45), p(x, 73), listOf(listOf(p((x as Int) - 9, 54), p(x - 1, 62)), listOf(p(x + 9, 54), p(x + 1, 62))), listOf(l, r), ground)
        val mid = body(p(50, 32), p(50, 60), listOf(listOf(p(41, 41), p(49, 49)), listOf(p(59, 41), p(51, 49))), listOf(listOf(p(40, 74), p(29, 88)), listOf(p(60, 74), p(71, 88))), ground)
        loop("cossack_squat", listOf(mid, side(36, listOf(p(24, 72), p(29, 88)), listOf(p(53, 80), p(70, 89))), mid, side(64, listOf(p(47, 80), p(30, 89)), listOf(p(76, 72), p(71, 88)))), listOf(1000, 900, 1000, 900), "Stand very wide, toes slightly out.", "Sit over one leg, heel down. The other leg stays straight.", "Come back to the middle and change sides.", view = FRONT)
        fun bridge(hip: PictoPoint, leg: Leg) = body(p(24, 86), hip, listOf(limb(p(24, 86), e(47, 88, 1), UPPER_ARM, FOREARM)), listOf(limb(hip, e(72, 89, 1), THIGH, SHIN), listOf(hip.to(leg.thigh, THIGH), hip.to(leg.thigh, 34))), ground, head = p(13, 85))
        reps("single_leg_glute_bridge", 900, 1000, bridge(p(52, 86), Leg(24)), bridge(p(50, 75), Leg(22)), "Lie down, one foot flat, the other leg straight.", "Push through your heel and lift your hips.", "Hips level on top. Do all reps, then change legs.")
        val assist = listOf(floor(), line(72, 4, 72, 92, 3.2f))
        fun held(neck: PictoPoint, hip: PictoPoint, other: PictoPoint) = man(neck, hip, listOf(e(70, 46, -1)), listOf(e(50, 90), End(other, 1)), assist)
        reps("assisted_pistol", 1400, 1000, held(p(50, 30), p(50, 57), p(60, 87)), held(p(49, 53), p(35, 77), p(68, 82)), "Hold a post and lift one leg in front.", "Sit down slowly with your heel on the floor.", "Stand up and pull with your arm as little as you can.")
        reps("sissy_squat", 1400, 1000, man(p(50, 25), p(50, 53), listOf(e(70, 38, 1)), listOf(e(50, 87)), listOf(floor(), line(73, 4, 73, 92, 3.2f), line(50, 87, 54, 90, 4f))), body(p(33.5f, 43.7f), p(48.3f, 67.5f), listOf(limb(p(33.5f, 43.7f), e(57, 46, 1), UPPER_ARM, FOREARM)), listOf(listOf(p(63, 76), p(50, 87))), listOf(floor(), line(73, 4, 73, 92, 3.2f), line(50, 87, 54, 90, 4f))), "Stand on your toes, one hand on a support.", "Push your knees forward and lean back, hips straight.", "Go only as low as your knees like, then stand up.")
        fun back(neck: PictoPoint, head: PictoPoint, h: End, f: End, hip: PictoPoint = p(56, 86)) = man(neck, hip, listOf(h), listOf(f), ground, head)
        reps("crunch", 700, 1000, man(p(28, 86), p(56, 86), listOf(e(19, 80, 1)), listOf(e(77, 89)), ground, p(17, 85)), man(p(30.5f, 74), p(56, 86), listOf(e(23, 66, 1)), listOf(e(77, 89)), ground, p(21, 67)), "Lie down, knees bent, hands beside your head.", "Lift your shoulder blades off the floor and breathe out.", "Lower slowly. Don't pull on your neck.")
        fun bike(a: Leg, b: Leg) = p(56, 86).let { hip -> body(p(31, 74), hip, listOf(limb(p(31, 74), e(23, 66, 1), UPPER_ARM, FOREARM)), listOf(a, b).map { listOf(hip.to(it.thigh, THIGH), hip.to(it.thigh, THIGH).to(it.shin, SHIN)) }, ground, p(21, 67)) }
        loop("bicycle_crunch", listOf(bike(Leg(115, 10), Leg(14)), bike(Leg(14), Leg(115, 10))), listOf(800, 800), "Lie down, shoulder blades up, hands beside your head.", "Bring one knee in and turn the opposite elbow to it.", "Change sides slowly. Your lower back stays down.")
        val v = p(46, 85)
        fun twist(h: End) = man(p(32, 61), v, listOf(h), listOf(e(76, 72, 1)), ground)
        loop("russian_twist", listOf(twist(e(52, 70, -1)), twist(e(46, 80, -1)), twist(e(52, 70, -1)), twist(e(42, 78, -1))), listOf(500, 500, 500, 500), "Sit back with your feet off the floor.", "Turn your chest and hands to one side.", "Turn to the other side. Hips stay still.")
        stage["russian_twist"] = List(4) { twist(e(52, 70, -1)) }
        hold("superman_hold", body(p(62, 81), p(35, 87), listOf(listOf(p(74, 76), p(85, 71))), listOf(listOf(p(18, 84), p(2, 79))), ground), "Lie face down, arms forward.", "Lift your arms, chest and legs together.", "Look at the floor and breathe. Hold it long.")
        hold("arch_hold", body(p(62, 80), p(35, 87), listOf(listOf(p(50, 76), p(39, 74))), listOf(listOf(p(18, 84), p(2, 79))), ground), "Lie face down, arms back beside your hips.", "Lift your chest and straight legs.", "Squeeze your glutes and keep your neck long.")
        val n = p(66, 66)
        hold("side_plank", body(n, p(40, 76), listOf(listOf(p(67, 79), p(69, 90)), listOf(p(67, 53), p(68, 41))), listOf(listOf(p(24.5f, 82.5f), p(8.5f, 88))), ground), "Lie on your side, one hand or elbow under your shoulder.", "Lift your hips until your body is one line.", "Top arm up. Hold, then change sides.")
        stage["side_plank"] = made.getValue("side_plank").frames
        fun rock(turn: Int): Pictogram { val hip = p(50, 86); val nk = hip.to(158 - turn, TORSO); return body(nk, hip, listOf(listOf(nk.to(152 - turn, UPPER_ARM), nk.to(150 - turn, ARM))), listOf(listOf(hip.to(18 - turn, THIGH), hip.to(18 - turn, 34))), ground, nk.to(140 - turn, 11)) }
        loop("hollow_rock", listOf(rock(-10), rock(12)), listOf(550, 550), "Hold a hollow body: lower back down, arms and legs long.", "Rock gently forward and back in one piece.", "The shape never changes. Bend your knees to make it easier.")
        fun vee(a: Number, l: Number, h: End): Pictogram { val hip = p(50, 86); return man(hip.to(a, TORSO), hip, listOf(h), listOf(End(hip.to(l, 33.9f), 1)), ground) }
        reps("v_up", 700, 1000, vee(179, 1, e(-3, 84)), vee(118, 56, e(60, 58)), "Lie flat, arms over your head.", "Fold up and touch your toes with straight legs.", "Lower arms and legs together, slowly.")
        val wide = listOf(line(16, 12, 84, 12))
        fun wiper(x: Number) = body(p(50, 34), p(50, 52), listOf(listOf(p(40, 22), p(37, 12)), listOf(p(60, 22), p(63, 12))), listOf(listOf(p(50 + (x.toFloat() - 50) / 2, 40), p(x, 28))), wide, head = p(50, 45))
        loop("windshield_wiper", listOf(wiper(50).copy(), wiper(80), wiper(50), wiper(20)), listOf(800, 800, 800, 800), "Hang and lift straight legs until your toes are at the bar.", "Turn your legs to one side like a wiper.", "Come back through the middle to the other side. Arms stay straight.", view = FRONT)
        fun roll(deg: Int, hx: Number): Pictogram { val knee = p(28, 88); val hip = knee.to(deg, THIGH); val nk = hip.to(if (deg > 50) 28 else deg - 4, TORSO); return body(nk, hip, listOf(limb(nk, e(hx, 86, -1), UPPER_ARM, FOREARM)), listOf(listOf(knee, p(11, 89))), listOf(floor(), line(hx, 87, hx, 87, 9f))) }
        reps("ab_wheel", 1500, 1200, roll(75, 58), roll(22, 90), "Kneel and hold the wheel under your shoulders.", "Roll forward with your ribs in and your back flat.", "Stop before your hips sag, then pull back.")
        val flat = bench(8, 56, 84)
        hold("dragon_flag_hold", man(p(30, 79), p(56, 69), listOf(e(10, 81, 1)), listOf(e(88, 57)), flat, head = p(20, 77)), "Hold the bench behind your head.", "Lift your body and lower it in one line.", "Stop low and hold. Only your shoulders touch the bench.")
        fun go(f1: End, f2: End, h1: End, h2: End) = man(p(52, 28), p(50, 56), listOf(h1, h2), listOf(f1, f2), ground)
        val heel = e(33, 65, 1); val stand = e(50, 90); val fw = e(66, 38, -1); val bw = e(42, 48, -1)
        loop("butt_kicks", listOf(go(heel, stand, bw, fw), go(stand, heel, fw, bw)), listOf(320, 320), "Run on the spot, chest tall.", "Bring each heel to your glutes.", "Land lightly on the front of your feet.")
        loop("sprint_in_place", listOf(go(e(62, 72), stand, bw, fw), go(stand, e(62, 72), fw, bw)), listOf(220, 220), "Lean a little forward on the front of your feet.", "Drive your knees and arms as fast as you can.", "Keep the rhythm to the last second.")
        fun rope(y: Int, up: Boolean) = man(p(50, y), p(50, y + 28), listOf(e(38, y + 20, 1), e(62, y + 20, -1)), listOf(e(47, y + 61.5f), e(53, y + 61.5f, -1)), ground + if (up) listOf(line(38, 91, 62, 91, 1.2f)) else listOf(line(38, 2, 62, 2, 1.2f)))
        loop("jump_rope", listOf(rope(28, false), rope(22, true)), listOf(230, 230), "Elbows close, hands at hip height.", "Turn the rope with your wrists.", "Small jumps, soft knees.", view = FRONT)
        fun box(a: End, b: End) = man(p(53, 30), p(49, 57), listOf(a, b), listOf(e(60, 90), e(38, 90, 1)), ground)
        loop("shadow_boxing", listOf(box(e(66, 26, -1), e(64, 28, -1)), box(e(78, 28, -1), e(64, 28, -1)), box(e(66, 26, -1), e(64, 28, -1)), box(e(66, 26, -1), e(78, 28, -1))), listOf(260, 200, 260, 200), "One foot in front, hands at your chin.", "Punch straight and bring the hand back fast.", "Move your feet all the time. Breathe out with every punch.")
        fun crawl(h1: Number, h2: Number, f1: Number, f2: Number) = man(p(66, 65.5f), p(38, 65), listOf(e(h1, 90, -1), e(h2, 90, -1)), listOf(e(f1, 88), e(f2, 88)), ground)
        loop("bear_crawl", listOf(crawl(62, 71, 26, 38), crawl(71, 62, 38, 26)), listOf(500, 500), "On hands and feet, knees just off the floor.", "Move the opposite hand and foot together.", "Back flat, small steps, hips low.")
        fun star(y: Int, l: End, r: End, f1: End, f2: End) = man(p(50, y), p(50, y + 28), listOf(l, r), listOf(f1, f2), ground)
        loop("star_jump", listOf(star(44, e(42, 66, 1), e(58, 66, -1), e(40, 90), e(60, 90, -1)), star(12, e(29, -2, 1), e(71, -2, -1), e(30, 67), e(70, 67, -1))), listOf(420, 520), "Bend your knees, arms in.", "Jump and open arms and legs like a star.", "Close them before you land. Land softly.", view = FRONT)
        fun jack(f1: End, f2: End) = figure(p(50, 21), p(50, 32), p(50, 60), listOf(listOf(p(39, 30)), listOf(p(61, 30))), listOf(listOf(f1.at), listOf(f2.at)), emptyList())
        loop("plank_jack", listOf(jack(e(47, 93), e(53, 93)), jack(e(33, 89), e(67, 89))), listOf(380, 380), "Push-up or forearm plank, body tight.", "Jump your feet wide.", "Jump them back in. Hips stay level.", view = ABOVE)
        stage["plank_jack"] = List(2) { plank(p(12, 88), 66, e(70, 90, -1), ground) }
        val tall = man(p(50, 28), p(50, 56), e(53, 53, -1), e(50, 90), ground)
        val crouch = man(p(60, 64), p(36, 76), e(69, 88, -1), e(50, 90), ground)
        val floorPlank = plank(p(12, 88), 66, e(70, 90, -1), ground)
        loop("sprawl", listOf(tall, crouch, floorPlank, crouch), listOf(420, 350, 400, 350), "Stand ready, knees soft.", "Hands down and throw your legs back, body in one line.", "Jump your feet in and stand up fast.")
        val jumpBox = listOf(floor(), line(94, 66, 122, 66), line(95.5f, 66, 95.5f, 91), line(120.5f, 66, 120.5f, 91))
        loop("burpee_box_jump", listOf(tall, crouch, floorPlank, crouch, man(p(72, 12), p(64, 39), e(92, 14, -1), e(64, 70), ground), man(p(90, 12), p(85, 39), e(110, 14, -1), e(94, 62), ground), man(p(108, 4), p(108, 32), e(110, 28, -1), e(108, 65), ground)).map { it.copy(props = jumpBox) }, listOf(420, 350, 450, 350, 300, 350, 900), "Do a burpee in front of a box.", "Jump up and land with both feet flat on the box.", "Stand tall, then step down.")
        loop("devil_press_bw", listOf(tall, crouch, floorPlank, crouch, man(p(76, 18), p(62, 42), e(99, 12, -1), e(36, 63), ground), man(p(88, 38), p(74, 62), e(110, 38, -1), e(98, 77), ground), man(p(104, 48), p(86, 69), e(127, 55, -1), e(98, 90), ground)), listOf(420, 350, 450, 350, 330, 330, 700), "Do a burpee.", "Jump forward instead of up.", "Land softly, turn or go on in a line.")
        val lunge = { hx: Int, hy: Int, f1: End, f2: End -> man(p(hx + 1, hy - 28), p(hx, hy), listOf(e(hx + 3, hy - 3, -1)), listOf(f1, f2), ground) }
        loop("jump_lunge", listOf(lunge(47, 73, e(62, 90), e(33, 88)), lunge(48, 46, e(54, 78), e(42, 78)), lunge(47, 73, e(33, 88), e(62, 90)), lunge(48, 46, e(42, 78), e(54, 78))), listOf(420, 380, 420, 380), "Start low in a lunge.", "Jump and change legs in the air.", "Land softly, knee just above the floor.")
        fun pistol(neck: PictoPoint, hip: PictoPoint, foot: PictoPoint, other: PictoPoint) = man(neck, hip, listOf(e(neck.x + 23, neck.y + 6)), listOf(End(foot, 1), End(other, 1)), ground)
        loop("jumping_pistol", listOf(pistol(p(50, 28), p(50, 56), p(50, 90), p(64, 86)), pistol(p(48, 51), p(36, 76), p(50, 90), p(69, 79)), pistol(p(50, 16), p(50, 44), p(50, 78), p(64, 74))), listOf(1100, 350, 450), "Stand on one leg, the other in front.", "Sit down under control.", "Jump up from the bottom and land softly on the same foot.")
        reps("dragon_pistol", 1500, 1100, pistol(p(50, 28), p(50, 56), p(50, 90), p(42, 88)), pistol(p(54, 54), p(38, 77), p(50, 90), p(66, 88)), "Stand on one leg, the other foot behind it.", "Sit down while your free leg passes behind and through to the side.", "Keep it off the floor and stand up. Then change legs.")
    }

    /** The same movements with a plate on a belt, a vest or a bar on the shoulders. */
    private fun weighted() {
        /** Two more limbs, so that the weight moves with the body: the chain, then the plate. */
        fun Pictogram.belt(): Pictogram { val hip = limbs[1].b; val a = p(hip.x + 0.5f, hip.y + 1); val c = p(hip.x + 1, hip.y + 17); return copy(limbs = limbs + PictoLimb(a, c, 1.6f, 1.6f) + PictoLimb(p(c.x, c.y), p(c.x, c.y + 0.5f), 15f, 15f)) }
        /** On the back or the hips: [along] from the neck to the hips, [out] away from the body. */
        fun Pictogram.plate(along: Float, out: Float, size: Float = 13f): Pictogram {
            val t = limbs[1]; val dx = (t.b.x - t.a.x) / hypot(t.b.x - t.a.x, t.b.y - t.a.y); val dy = (t.b.y - t.a.y) / hypot(t.b.x - t.a.x, t.b.y - t.a.y)
            val c = p(t.a.x + (t.b.x - t.a.x) * along + dy * out, t.a.y + (t.b.y - t.a.y) * along - dx * out)
            val half = size / 2
            return copy(limbs = limbs + PictoLimb(p(c.x - dx * half, c.y - dy * half), c, 5f, 5f) + PictoLimb(c, p(c.x + dx * half, c.y + dy * half), 5f, 5f))
        }
        fun Pictogram.disc(at: PictoPoint, size: Float) = copy(limbs = limbs + PictoLimb(p(at.x, at.y - 0.3f), at, size, size) + PictoLimb(at, p(at.x, at.y + 0.3f), size, size))
        fun from(id: String, base: String, change: (Pictogram) -> Pictogram, vararg steps: String) {
            val g = made[base] ?: checkNotNull(MoveGuides.of(base))
            made[id] = MoveGuide(fit(g.frames.map(change)), steps.toList(), g.times, g.view)
        }
        val h = p(50, 20)
        val hang = pose(h, 270, 270, down, bar(h)); val chin = pose(h, 238, 272, Leg(258), bar(h), reach = 9)
        val load = "Start light: 2.5 to 5 kg, after 10 clean pull-ups."
        reps("weighted_pullup", 900, 1600, hang.belt(), chin.belt(), load, "Dead hang, then pull until your chin is clearly over the bar.", "Lower with control and stop the swing before the next rep.")
        reps("weighted_chinup", 900, 1600, hang.belt(), chin.belt(), load, "Palms toward you. Pull your chest up to the bar.", "Lower to straight arms every time.")
        hold("weighted_hang", hang.belt(), "Hang the weight from a belt and step up to the bar.", "Hang with straight arms and shoulders pulled down.", "Step down onto a box. Don't jump with the weight.")
        val d = p(50, 54); val r = rails(d, 24)
        fun support(props: List<PictoProp>) = pose(d, 90, 270, down, props).belt()
        fun low(props: List<PictoProp>) = man(p(57, 45), p(52, 72.5f), e(50, 54, -1), e(39, 95), props).belt()
        val dip = arrayOf("Start light: 2.5 to 5 kg, after 12 clean dips.", "Lower until your upper arms are level with the bars.", "Press to locked arms. The weight must not swing.")
        reps("weighted_dip", 1300, 900, support(r), low(r), *dip)
        reps("weighted_ring_dip", 1400, 1000, support(ring(d)), low(ring(d)), "First own 8 slow ring dips without weight.", "Lower with your elbows close and the rings still.", "Press up and turn the rings out on top.")
        val m = p(50, 40)
        made["weighted_muscle_up"] = MoveGuide(fit(over(m).map { it.plate(0.35f, -9f) }), listOf("Wear a vest. First own 5 strict muscle-ups.", "Pull fast and high, both elbows over together.", "Lock out on top. Add weight in very small steps."), listOf(700, 500, 800, 1700), SIDE)
        from("weighted_row", "pbar_row", { it.plate(0.4f, -9f) }, "Wear a vest, or have a partner put a plate on your chest.", "Body straight, pull your chest to the bar.", "Lower to straight arms. Hips stay up.")
        from("weighted_pushup", "pushup", { it.plate(0.35f, -9f) }, "Wear a vest, or have a partner put a plate high on your back.", "Lower with your body in one line.", "Push up. Stop when your hips start to sag.")
        from("weighted_plank", "plank", { it.plate(0.8f, -9f) }, "Take the plank position, then add the plate on your lower back.", "Glutes and stomach tight, hips level.", "Take the weight off before you get up.")
        val up = man(p(50, 28), p(50, 56), e(62, 34, 1), e(50, 90), ground); val deep = man(p(51, 47), p(34, 69.3f), e(63, 53, 1), e(50, 90), ground)
        fun Pictogram.barbell() = limbs[1].a.let { disc(p(it.x - 6, it.y - 1), 17f) }
        reps("barbell_squat", 1500, 1000, up.barbell(), deep.barbell(), "Bar on your upper back, feet shoulder width. Use safety pins.", "Breathe in, sit down until your hips are below your knees.", "Stand up through your whole foot, back straight.")
        fun held(id: String, base: String, vararg steps: String) = from(id, base, { f -> f.limbs[1].let { t -> f.disc(p(t.a.x + (t.b.x - t.a.x) * 0.3f + 13, t.a.y + (t.b.y - t.a.y) * 0.3f + 2), 11f) } }, *steps)
        held("weighted_pistol", "pistol_squat", "Hold the weight close to your chest.", "Sit down slowly on one leg, heel down.", "Stand up without your free foot touching. Then change legs.")
        held("weighted_split_squat", "bulgarian_split_squat", "Hold the weight at your chest or one in each hand.", "Lower straight down until your front thigh is level.", "Push through the front heel. Do all reps, then change legs.")
        held("weighted_lunge", "lunge", "Hold the weight at your chest or wear a vest.", "Long step, back knee almost to the floor.", "Push up through the front heel and change legs.")
        held("weighted_calf_raise", "calf_raise", "Hold the weight or wear a vest.", "Rise high on your toes and pause.", "Lower slowly, all the way down.")
        val feet = { f: Pictogram -> f.disc(f.limbs.last().b, 9f) }
        reps("weighted_leg_raise", 1000, 1500, feet(hang), feet(pose(h, 268, 270, level, bar(h))), "Light ankle weights, or a small ball between your feet.", "Raise straight legs until they are level.", "Lower slowly. No swing.")
    }

    val byId: Map<String, MoveGuide> = made

    val staged: Map<String, MoveGuide> = stage.mapValues { (id, frames) -> made.getValue(id).copy(frames = fit(frames), view = if (id == "side_plank") FRONT else SIDE) }
}
