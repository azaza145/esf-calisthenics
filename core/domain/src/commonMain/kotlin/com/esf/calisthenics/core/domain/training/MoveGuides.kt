package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.challenge.ChallengePictograms
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.PictoProp
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.skills.SkillPictograms.figure
import com.esf.calisthenics.core.domain.skills.SkillPictograms.floor
import com.esf.calisthenics.core.domain.skills.SkillPictograms.p
import com.esf.calisthenics.core.domain.skills.SkillPictograms.wall
import com.esf.calisthenics.core.model.AssessmentTest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a move looks and how to do it well. [frames] share one limb layout, so any two can be blended.
 * A single frame is a hold.
 */
data class MoveGuide(
    val frames: List<Pictogram>,
    val steps: List<String>,
    /** Milliseconds from each frame to the next (the last one leads back to the first). */
    val times: List<Int>,
    val view: String = "Seen from the side",
) {
    val loopMillis: Int get() = times.sum()

    /** The figure [millis] into the loop, easing in and out of every position. */
    fun at(millis: Long): Pictogram {
        if (frames.size == 1) return frames[0]
        var left = (millis % loopMillis).toInt()
        var i = 0
        while (left >= times[i]) { left -= times[i]; i++ }
        val t = left.toFloat() / times[i]
        return ChallengePictograms.lerp(frames[i], frames[(i + 1) % frames.size], t * t * (3 - 2 * t))
    }
}

/**
 * Animated guides for every move the circuits and gates use, plus close relatives that look the same.
 * Anything without a guide keeps its written cue: showing a wrong movement would be worse than none.
 */
object MoveGuides {
    // One body for all moves (units of the 100 × 100 picture).
    internal const val TORSO = 28f
    internal const val UPPER_ARM = 13f
    internal const val FOREARM = 12f
    internal const val THIGH = 17f
    internal const val SHIN = 17f
    private const val GROUND = 90f

    /** End of a limb. [bend] picks the side the elbow or knee points to. */
    internal class End(val at: PictoPoint, val bend: Int)

    internal fun e(x: Number, y: Number, bend: Int = 1) = End(p(x, y), bend)

    internal fun limb(from: PictoPoint, end: End, l1: Float, l2: Float): List<PictoPoint> {
        val dx = end.at.x - from.x
        val dy = end.at.y - from.y
        val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val a = ((l1 * l1 - l2 * l2 + d * d) / (2 * d)).coerceIn(0f, l1)
        val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f)) * end.bend
        val k = if (d >= l1 + l2) d * l1 / (l1 + l2) else a
        val side = if (d >= l1 + l2) 0f else h
        return listOf(p(from.x + dx / d * k + dy / d * side, from.y + dy / d * k - dx / d * side), end.at)
    }

    internal fun man(neck: PictoPoint, hip: PictoPoint, hands: List<End>, feet: List<End>, props: List<PictoProp>, head: PictoPoint? = null): Pictogram {
        val k = 11f / hypot(neck.x - hip.x, neck.y - hip.y)
        return figure(
            head ?: p(neck.x + (neck.x - hip.x) * k, neck.y + (neck.y - hip.y) * k), neck, hip,
            hands.map { limb(neck, it, UPPER_ARM, FOREARM) }, feet.map { limb(hip, it, THIGH, SHIN) }, props,
        )
    }

    internal fun man(neck: PictoPoint, hip: PictoPoint, hand: End, foot: End, props: List<PictoProp>, head: PictoPoint? = null) =
        man(neck, hip, listOf(hand), listOf(foot), props, head)

    /** Straight body from [foot] to a neck at height [neckY]. */
    internal fun plank(foot: PictoPoint, neckY: Number, hand: End, props: List<PictoProp>, otherFoot: End? = null): Pictogram {
        val len = TORSO + THIGH + SHIN
        val dy = neckY.toFloat() - foot.y
        val neck = p(foot.x + sqrt(len * len - dy * dy), neckY)
        val f = (THIGH + SHIN) / len
        val hip = p(foot.x + (neck.x - foot.x) * f, foot.y + (neck.y - foot.y) * f)
        return man(neck, hip, listOf(hand), listOfNotNull(End(foot, 1), otherFoot), props)
    }

    internal fun line(x0: Number, y0: Number, x1: Number, y1: Number, w: Float = 2.6f) = PictoProp(p(x0, y0), p(x1, y1), w)
    /** A bar seen from its end. */
    internal fun rod(x: Number, y: Number) = line(x, y, x, y, 11f)
    internal fun bench(x0: Number, x1: Number, y: Number) =
        listOf(floor(), line(x0, y, x1, y), line(x0.toFloat() + 3, y, x0.toFloat() + 3, 91), line(x1.toFloat() - 3, y, x1.toFloat() - 3, 91))

    /** Shrinks a tall scene toward the floor so that it fits the picture. */
    internal fun Pictogram.shrink(k: Float): Pictogram {
        fun s(q: PictoPoint) = p(50 + (q.x - 50) * k, 92 - (92 - q.y) * k)
        return Pictogram(
            s(head), headRadius * k,
            limbs.map { it.copy(a = s(it.a), b = s(it.b), wa = it.wa * k, wb = it.wb * k) },
            props.map { it.copy(a = s(it.a), b = s(it.b)) },
        )
    }

    internal fun reps(down: Int, up: Int, start: Pictogram, end: Pictogram, vararg steps: String, view: String = "Seen from the side") =
        MoveGuide(listOf(start, start, end, end), steps.toList(), listOf(250, down, 250, up), view)

    internal fun hold(pic: Pictogram, vararg steps: String) = MoveGuide(listOf(pic), steps.toList(), listOf(1000))

    private val ground = listOf(floor())

    // --- shared positions ---
    private fun stand(hand: End = e(53, 53, -1), props: List<PictoProp> = ground) = man(p(50, 28), p(50, 56), hand, e(50, 90), props)
    private fun crouch(props: List<PictoProp> = ground) = man(p(60, 64), p(36, 76), e(69, 88, -1), e(50, 90), props)
    private val crouchReady get() = man(p(56, 42), p(40, 66), e(48, 58, 1), e(46, 90), ground)
    private fun plankTop(props: List<PictoProp> = ground) = plank(p(12, 88), 65, e(70, 90, -1), props)
    private fun plankLow(props: List<PictoProp> = ground) = plank(p(12, 88), 83, e(70, 90, -1), props)
    private fun jump(props: List<PictoProp> = ground) = man(p(50, 19), p(50, 47), e(66, 3, -1), e(48, 80), props)

    private fun pushup(foot: PictoPoint, top: Number, low: Number, hand: End, props: List<PictoProp>, vararg steps: String) =
        reps(1200, 800, plank(foot, top, hand, props), plank(foot, low, hand, props), *steps)

    private val pushup = pushup(
        p(12, 88), 65, 83, e(70, 90, -1), ground,
        "Hands under your shoulders, body straight from head to heels.",
        "Lower until your chest is a fist above the floor, elbows about 45° from your body.",
        "Push the floor away until your arms are straight. Don't let your hips sag.",
    )

    private val pullup = reps(
        900, 1500,
        man(p(51, 37), p(51, 65), e(52, 12, -1), e(55, 98), listOf(rod(52, 12))),
        man(p(41, 11), p(52, 37), e(53, 12, -1), e(66, 68), listOf(rod(52, 12))),
        "Start from a full hang and pull your shoulders down first.",
        "Drive your elbows to your ribs until your chin is over the bar.",
        "Lower with control to straight arms. No swinging.",
    )

    private val dip = dip(listOf(line(34, 48, 68, 48)), "Lock your arms, shoulders down, chest up.")

    private fun dip(props: List<PictoProp>, first: String) = reps(
        1200, 900,
        man(p(51, 21), p(51, 49), e(50, 46, -1), e(53, 83), props),
        man(p(57, 37), p(52, 64), e(50, 46, -1), e(51, 98), props),
        first,
        "Lean forward a little and lower until your shoulders are just below your elbows.",
        "Press back to straight arms. Stop if the front of your shoulder hurts.",
    )

    private val burpeeSteps = arrayOf(
        "Squat, hands on the floor, and jump your feet back to a plank.",
        "Take your chest to the floor, then push up and jump your feet in.",
    )

    private fun burpee(props: List<PictoProp> = ground) =
        listOf(stand(props = props), crouch(props), plankTop(props), plankLow(props), plankTop(props), crouch(props))
    private val burpeeTimes = listOf(450, 350, 400, 400, 350)

    private val muscleBar = listOf(rod(55, -8))
    private val muscleHang = man(p(53, 17), p(54, 45), e(55, -8, -1), e(59, 78), muscleBar)
    /** Leaning back under the bar, then the bar at the ribs, then the chest thrown over it. */
    private val musclePull = man(p(43, -3), p(55, 22), e(55, -8, -1), e(70, 52), muscleBar)
    private val muscleHigh = man(p(43, -16), p(52.4, 10.4), e(55, -8, -1), e(64, 41), muscleBar)
    private val muscleOver = man(p(64, -18), p(47, 4.4), e(55, -8, -1), e(46, 37), muscleBar)
    private val muscleTop = man(p(56, -33), p(51, -5.4), e(55, -8, -1), e(52, 28), muscleBar)
    private val muscleUp = listOf(muscleHang, muscleHigh, muscleOver, muscleTop)

    private val byId: Map<String, MoveGuide> = buildMap {
        // --- push ---
        listOf("pushup", "wide_pushup", "diamond_pushup").forEach { put(it, pushup) }
        put("incline_pushup", pushup(
            p(22, 88), 38, 50, e(76, 54, -1), bench(70, 92, 56),
            "Hands on the edge of the bench, body straight.",
            "Bring your chest to the bench, elbows about 45° from your body.",
            "Push back to straight arms. A lower bench makes it harder.",
        ))
        put("decline_pushup", pushup(
            p(14, 64), 65, 83, e(75, 90, -1), bench(6, 24, 67),
            "Feet on the bench, hands under your shoulders.",
            "Lower your chest to the floor with your body in one line.",
            "Push up without lifting your hips.",
        ))
        put("pseudo_planche_pushup", pushup(
            p(10, 88), 66, 83, e(61, 90, -1), ground,
            "Turn your fingers out or back, hands beside your ribs.",
            "Lean your shoulders far in front of your hands and keep that lean.",
            "Lower and push with your back rounded at the top. Warm up your wrists first.",
        ))
        put("pike_pushup", reps(
            1200, 900,
            man(p(61.3f, 75.9f), p(38.2f, 60), e(82, 90, 1), e(22, 90), ground),
            man(p(66.8f, 80.6f), p(43.6f, 64.9f), e(82, 90, 1), e(22, 90), ground),
            "Hips high, legs and arms as straight as you can.",
            "Lower your head to the floor in front of your hands.",
            "Push back up and away, hips still high.",
        ))
        // From above, a straight arm looks shorter at the top because it slopes down to the hand.
        fun archer(x: Number, left: List<PictoPoint>, right: List<PictoPoint>) = figure(
            p(x, 21), p(x, 32), p(50, 60), listOf(left, right), listOf(listOf(p(45, 93)), listOf(p(55, 93))), emptyList(),
        )
        val archerTop = archer(50, listOf(p(30, 30)), listOf(p(70, 30)))
        val archerLeft = archer(44, listOf(p(33, 41), p(30, 30)), listOf(p(70, 30)))
        val archerRight = archer(56, listOf(p(30, 30)), listOf(p(67, 41), p(70, 30)))
        listOf("archer_pushup", "typewriter_pushup").forEach {
            put(it, MoveGuide(
                listOf(archerTop, archerLeft, archerTop, archerRight),
                listOf(
                    "Hands about twice as wide as your shoulders.",
                    "Lower toward one hand. That elbow bends, the other arm stays straight.",
                    "Push back to the middle, then change sides.",
                ),
                listOf(1100, 900, 1100, 900), "Seen from above",
            ))
        }
        listOf("wall_hspu", "freestanding_hspu").forEach { id ->
            val props = if (id == "wall_hspu") listOf(floor(), wall(62)) else ground
            put(id, reps(
                1400, 1000,
                man(p(50, 66), p(51, 38), e(48, 90, 1), e(57, 4, -1), props),
                man(p(50, 78), p(51, 50), e(45, 90, 1), e(57, 16, -1), props),
                "Hands a little wider than your shoulders, ribs in, legs tight.",
                "Lower your head slowly to a pad between and in front of your hands.",
                "Push to straight arms. Have a safe way to come down before you start.",
            ))
        }
        put("bench_dip", reps(
            1200, 900,
            man(p(38, 38), p(42, 65), e(34, 62, -1), e(69, 88), bench(14, 37, 64)),
            man(p(38, 49), p(42, 77), e(34, 62, -1), e(69, 88), bench(14, 37, 64)),
            "Hands on the edge of the bench, hips close to it.",
            "Bend your elbows straight back until your upper arms are level.",
            "Push up. Keep your shoulders away from your ears.",
        ))
        put("bar_dip", dip)
        put("ring_dip", dip(listOf(line(50, 2, 50, 44, 1.2f), line(47, 46, 53, 46, 4f)), "Rings close to your body, arms locked, chest up."))
        put("straight_bar_dip", reps(
            1300, 1000,
            man(p(63, 29), p(51, 54), e(55, 52, -1), e(50, 88), listOf(rod(55, 52))),
            man(p(66, 43), p(48, 64), e(55, 52, -1), e(42, 96), listOf(rod(55, 52))),
            "Bar at your hips, arms locked, legs slightly in front.",
            "Lean your chest over the bar as your elbows bend back.",
            "Press to a full lockout and bring your hips back to the bar.",
        ))
        // --- pull ---
        listOf("pullup", "chinup", "wide_pullup", "ring_pullup").forEach { put(it, pullup) }
        put("negative_pullup", MoveGuide(
            pullup.frames,
            listOf(
                "Jump or step up so your chin is over the bar.",
                "Lower yourself for a full 5 seconds, tight all the way.",
                "Reach straight arms, step down and start again.",
            ),
            listOf(250, 500, 300, 5000),
        ))
        put("chest_to_bar", reps(
            900, 1500,
            man(p(53, 41), p(53, 69), e(54, 16, -1), e(57, 99), listOf(rod(54, 16))),
            man(p(44, 11), p(56, 36), e(54, 16, -1), e(70, 67), listOf(rod(54, 16))),
            "Full hang, shoulders pulled down.",
            "Pull fast and lean back a little so the bar meets your chest.",
            "Lower slowly to straight arms.",
        ))
        put("lsit_pullup", reps(
            1000, 1500,
            man(p(44, 45), p(44, 73), e(48, 20, -1), e(78, 73), listOf(rod(48, 20))),
            man(p(37, 21), p(46, 47), e(49, 20, -1), e(80, 45), listOf(rod(48, 20))),
            "Hang and lift straight legs level with your hips.",
            "Pull your chin over the bar without dropping your legs.",
            "Lower slowly and keep the L shape.",
        ))
        fun archerPull(neck: PictoPoint, hip: PictoPoint) = man(
            neck, hip, listOf(e(30, 12, 1), e(70, 12, -1)), listOf(e(hip.x - 2, hip.y + 33), e(hip.x + 2, hip.y + 33, -1)),
            listOf(line(16, 12, 84, 12)), head = p(neck.x, neck.y - 11),
        )
        listOf("archer_pullup", "typewriter_pullup").forEach {
            put(it, reps(
                1100, 1500, archerPull(p(50, 36), p(50, 64)), archerPull(p(40, 14), p(42, 42)),
                "Wide grip, full hang.",
                "Pull toward one hand. The other arm stays straight and only helps.",
                "Lower to the middle and change sides on the next rep.",
                view = "Seen from the front",
            ))
        }
        put("explosive_pullup", reps(
            450, 1300,
            man(p(53, 39), p(53, 67), e(54, 14, -1), e(57, 99), listOf(rod(54, 14))).shrink(0.85f),
            man(p(41, 5), p(52, 31), e(54, 14, -1), e(64, 63), listOf(rod(54, 14))).shrink(0.85f),
            "Full hang, body tight, no big swing.",
            "Pull as fast as you can and bring the bar toward your hips.",
            "Catch the bar softly and lower with control.",
        ))
        put("australian_row", reps(
            900, 1300,
            plank(p(8, 88), 62, e(65, 37, -1), listOf(floor(), rod(65, 37))),
            plank(p(8, 88), 47, e(65, 37, -1), listOf(floor(), rod(65, 37))),
            "Hang under the bar, heels on the floor, body straight.",
            "Pull your chest to the bar and squeeze your shoulder blades together.",
            "Lower to straight arms. Don't let your hips drop.",
        ))
        put("bar_muscle_up", MoveGuide(
            listOf(muscleHang, musclePull, muscleHigh, muscleOver, muscleTop, muscleTop, muscleOver, musclePull).map { it.shrink(0.62f) },
            listOf(
                "Full hang. Start with a small swing and tight legs.",
                "Pull hard toward your hips, then lean fast over the bar.",
                "Press to straight arms on top. Learn it on a low bar first.",
            ),
            listOf(480, 220, 330, 650, 500, 800, 450, 700),
        ))
        // --- legs ---
        val reach = e(74, 32, 1)
        val squatLow = man(p(51, 51), p(33, 72), e(75, 54, 1), e(50, 90), ground)
        put("air_squat", reps(
            1200, 800, man(p(50, 28), p(50, 56), reach, e(50, 90), ground), squatLow,
            "Feet shoulder width, toes slightly out.",
            "Sit back and down until your hips are below your knees.",
            "Stand up through your whole foot, knees in line with your toes.",
        ))
        put("squat_jump", MoveGuide(
            listOf(stand(), squatLow, jump()),
            listOf(
                "Squat with your chest up and your arms ready.",
                "Jump as high as you can and stretch your whole body.",
                "Land softly on bent knees, straight into the next squat.",
            ),
            listOf(700, 350, 500),
        ))
        put("tuck_jump", MoveGuide(
            listOf(stand(), man(p(54, 40), p(42, 65), e(40, 60, -1), e(50, 90), ground), man(p(53, 17), p(47, 44), e(62, 38, -1), e(56, 59), ground)),
            listOf(
                "Dip a little and swing your arms.",
                "Jump and bring your knees up to your chest, not your chest down.",
                "Land softly on both feet and reset if you lose balance.",
            ),
            listOf(500, 350, 450),
        ))
        fun split(hipX: Number, hipY: Number) = p(hipX, hipY).let { h ->
            man(p(h.x + 4, h.y - 27.7f), h, listOf(e(h.x + 6, h.y - 3, -1)), listOf(e(60, 90), e(17, 64)), bench(5, 23, 67))
        }
        put("bulgarian_split_squat", reps(
            1300, 900, split(49, 58), split(44, 73),
            "Back foot on the bench, front foot a big step ahead.",
            "Lower straight down until your front thigh is level.",
            "Push through your front heel. Do all reps, then change legs.",
        ))
        fun lunge(hip: PictoPoint) = man(p(hip.x + 1, hip.y - 28), hip, listOf(e(hip.x + 3, hip.y - 3, -1)), listOf(e(62, 90), e(33, 88)), ground)
        listOf("lunge", "reverse_lunge").forEach {
            put(it, reps(
                1100, 800, lunge(p(48, 60)), lunge(p(47, 73)),
                "Take a long step, chest tall.",
                "Lower until your back knee almost touches the floor.",
                "Push through your front heel and change legs.",
            ))
        }
        ChallengePictograms.demo(AssessmentTest.PISTOL_SQUATS).let { d ->
            put("pistol_squat", reps(
                1400, 1000, d.start, d.end,
                "Stand on one leg, the other straight in front, arms forward.",
                "Sit down slowly with your heel on the floor.",
                "Stand up without your free foot touching. Hold a post if you need help.",
            ))
        }
        fun shrimp(neck: PictoPoint, hip: PictoPoint, rear: PictoPoint) = man(
            neck, hip, listOf(e(neck.x + 23, neck.y + 5)), listOf(e(50, 90), End(rear, 1)), ground,
        )
        put("shrimp_squat", reps(
            1400, 1000, shrimp(p(52, 28), p(50, 56), p(32, 72)), shrimp(p(57, 53), p(38, 74), p(21, 85)),
            "Stand on one leg with the other foot behind you.",
            "Lower until your back knee touches the floor softly.",
            "Lean forward a little and stand up on one leg.",
        ))
        run {
            put("glute_bridge", reps(
                900, 900,
                man(p(24, 86), p(52, 86), e(47, 88, 1), e(72, 89), ground, head = p(13, 85)),
                man(p(24, 86), p(50, 75), e(47, 88, 1), e(72, 89), ground, head = p(13, 85)),
                "Lie down, feet flat and close to your hips.",
                "Squeeze your glutes and lift until knees, hips and shoulders are in line.",
                "Hold one second and lower slowly.",
            ))
        }
        // --- core ---
        val lying = p(28, 86)
        val lyingHip = p(56, 86)
        val lyingHead = p(17, 85)
        fun bug(h1: End, h2: End, f1: End, f2: End) = man(lying, lyingHip, listOf(h1, h2), listOf(f1, f2), ground, lyingHead)
        val armUp = e(28, 62); val armBack = e(5, 79)
        val table = e(73, 69); val legOut = e(89, 81)
        put("dead_bug", MoveGuide(
            listOf(bug(armUp, armUp, table, table), bug(armBack, armUp, table, legOut), bug(armUp, armUp, table, table), bug(armUp, armBack, legOut, table)),
            listOf(
                "Lie on your back, arms up, knees over your hips.",
                "Stretch one arm and the opposite leg away, slowly.",
                "Come back and change sides. Your lower back stays on the floor.",
            ),
            listOf(1100, 900, 1100, 900),
        ))
        put("lying_leg_raise", reps(
            900, 1400,
            man(lying, lyingHip, e(52, 89), e(90, 86), ground, lyingHead), man(lying, lyingHip, e(52, 89), e(58, 52), ground, lyingHead),
            "Lie flat, legs straight, hands beside your hips.",
            "Raise your legs until they point up.",
            "Lower slowly and stop before your lower back lifts.",
        ))
        val highBar = listOf(rod(52, 10))
        val hang = man(p(51, 35), p(50, 63), e(52, 10, -1), e(50, 97), highBar)
        put("hanging_knee_raise", reps(
            800, 1200, hang, man(p(49, 35), p(51, 62), e(52, 10, -1), e(66, 75), highBar),
            "Hang with straight arms and tight shoulders.",
            "Bring your knees up to hip height or higher.",
            "Lower slowly so you never swing.",
        ))
        put("hanging_leg_raise", reps(
            900, 1300, hang, man(p(47, 34.5f), p(51, 62), e(52, 10, -1), e(85, 60), highBar),
            "Hang with straight arms and tight shoulders.",
            "Raise straight legs until they are level.",
            "Lower slowly so you never swing.",
        ))
        put("toes_to_bar", reps(
            900, 1300, hang, man(p(38, 31), p(64, 42), e(52, 10, -1), e(54, 11, -1), highBar),
            "Hang with straight arms and tight shoulders.",
            "Lift straight legs and lean back until your toes touch the bar.",
            "Lower with control and stop the swing before the next rep.",
        ))
        val flagBench = bench(6, 54, 84)
        fun flag(hip: PictoPoint, foot: PictoPoint) = man(p(30, 79), hip, e(10, 81, 1), End(foot, 1), flagBench, head = p(20, 77))
        put("dragon_flag", reps(
            1800, 1000, flag(p(43, 54), p(58, 24)), flag(p(57, 72), p(90, 64)),
            "Hold the bench behind your head, only your shoulders stay on it.",
            "Lower your body slowly in one straight line.",
            "Lift back up without bending at the hips. Bend your knees to make it easier.",
        ))
        put("plank", hold(
            plank(p(12, 88), 77, e(85, 90, -1), ground),
            "Elbows under your shoulders, body straight.",
            "Squeeze your glutes and pull your ribs down.",
            "Keep breathing. Stop when your hips start to sag.",
        ))
        put("hollow_hold", hold(
            ChallengePictograms.demo(AssessmentTest.HOLLOW_HOLD).end,
            "Lie down and press your lower back into the floor.",
            "Lift your shoulders and straight legs a little.",
            "Keep breathing. Raise your legs if your back lifts.",
        ))
        put("l_sit", hold(
            ChallengePictograms.demo(AssessmentTest.L_SIT).end,
            "Push down hard, arms locked, shoulders low.",
            "Lift straight legs level with the floor.",
            "Point your toes and keep breathing. Tuck your knees to make it easier.",
        ))
        put("v_sit", hold(
            man(p(38, 57), p(50, 82), e(42, 82, -1), e(71, 55), listOf(floor(), line(36, 84, 48, 84, 3.4f)), head = p(37, 46)),
            "Start from an L-sit with locked arms.",
            "Lean back slightly and lift your legs above hip height.",
            "Push your hips forward and keep breathing.",
        ))
        // --- skill positions, drawn like on the Skills page ---
        fun skill(id: String, skillId: String, vararg steps: String) = put(id, hold(SkillPictograms.forSkill(skillId)!!, *steps))
        skill("crow_pose", "crow",
            "Hands shoulder width, knees resting on the back of your arms.",
            "Look ahead of your hands and lean forward until your feet float.",
            "Press the floor away with your fingers to balance.")
        skill("wall_handstand", "wall_handstand",
            "Walk your feet up the wall with your chest facing it.",
            "Hands close to the wall, arms locked, push the floor away.",
            "Tight stomach and glutes. Walk down before you get tired.")
        skill("handstand", "freestanding_handstand",
            "Kick up gently, hands shoulder width, eyes between your hands.",
            "Stack wrists, shoulders, hips and feet in one line.",
            "Balance with your fingers. Step out to the side if you fall.")
        skill("human_flag", "human_flag",
            "Wide grip: the top hand pulls, the bottom arm pushes and stays locked.",
            "Lift your body sideways until it is level.",
            "Hips facing forward. Stop if your bottom shoulder hurts.")
        skill("back_lever", "back_lever",
            "From a tuck upside down, lower your body slowly behind you.",
            "Arms straight, body level, chest facing the floor.",
            "Build it slowly. Stop if you feel your elbows or biceps.")
        skill("front_lever", "front_lever",
            "Hang, arms straight, and pull your shoulders down.",
            "Lift your body level with your chest facing up.",
            "Push the bar toward your hips and keep your hips high.")
        skill("straddle_planche", "straddle_planche",
            "Arms locked, shoulders far in front of your hands.",
            "Round your upper back and lift your legs wide apart.",
            "Hips level with your shoulders. Warm up your wrists first.")
        skill("full_planche", "full_planche",
            "Arms locked, lean far forward, upper back round.",
            "Legs together, body level with the floor.",
            "Short clean holds. Stop if your elbows hurt.")
        skill("maltese", "maltese",
            "Start from a clean full planche.",
            "Hands far out to the sides, arms locked, chest just above the floor.",
            "Very heavy on elbows and shoulders. Use a band first.")
        // --- conditioning ---
        fun jack(hands: List<End>, feet: List<End>) = man(p(50, 28), p(50, 56), hands, feet, ground)
        put("jumping_jack", MoveGuide(
            listOf(jack(listOf(e(41, 51, 1), e(59, 51, -1)), listOf(e(48, 90), e(52, 90, -1))), jack(listOf(e(39, 6, 1), e(61, 6, -1)), listOf(e(33, 86), e(67, 86, -1)))),
            listOf("Stand tall, arms by your sides.", "Jump your feet wide and swing your arms overhead.", "Jump back in. Land softly on the front of your feet."),
            listOf(400, 400), "Seen from the front",
        ))
        fun run(f1: End, f2: End, h1: End, h2: End) = man(p(51, 28), p(50, 56), listOf(h1, h2), listOf(f1, f2), ground)
        val kneeUp = e(58, 75); val down = e(50, 90); val front = e(64, 36, -1); val back = e(43, 48, -1)
        put("high_knees", MoveGuide(
            listOf(run(kneeUp, down, back, front), run(down, kneeUp, front, back)),
            listOf("Run on the spot, chest tall.", "Lift each knee to hip height.", "Land lightly and drive your arms."),
            listOf(330, 330),
        ))
        fun climb(a: PictoPoint, b: PictoPoint) = man(p(70, 66), p(43.8f, 75.9f), listOf(e(70, 90, -1)), listOf(End(a, 1), End(b, 1)), ground)
        put("mountain_climber", MoveGuide(
            listOf(climb(p(12, 88), p(46, 88)), climb(p(46, 88), p(12, 88))),
            listOf("Start in a straight-arm plank.", "Drive one knee toward your chest.", "Switch legs quickly. Keep your hips low."),
            listOf(380, 380),
        ))
        put("march_in_place", MoveGuide(
            listOf(run(kneeUp, down, back, front), run(down, kneeUp, front, back)),
            listOf("Stand tall, stomach tight.", "Lift one knee to hip height, with the opposite arm.", "Put the foot down quietly and change. One foot is always on the floor."),
            listOf(550, 550),
        ))
        put("step_jack", MoveGuide(
            listOf(
                jack(listOf(e(41, 51, 1), e(59, 51, -1)), listOf(e(48, 90), e(52, 90, -1))),
                jack(listOf(e(39, 6, 1), e(61, 6, -1)), listOf(e(48, 90), e(67, 86, -1))),
                jack(listOf(e(41, 51, 1), e(59, 51, -1)), listOf(e(48, 90), e(52, 90, -1))),
                jack(listOf(e(39, 6, 1), e(61, 6, -1)), listOf(e(33, 86), e(52, 90, -1))),
            ),
            listOf("Stand tall, arms by your sides.", "Step one foot out and swing your arms overhead.", "Step back in and change sides. No jump."),
            listOf(500, 500, 500, 500), "Seen from the front",
        ))
        put("step_back_burpee", MoveGuide(
            burpee(), listOf(
                "Squat, hands on the floor, and step back to a plank, one foot at a time.",
                "Take your chest to the floor, then push up.",
                "Step your feet in and stand up tall, arms loose. No jump.",
            ), listOf(500, 500, 500, 600, 500, 500),
        ))
        put("burpee", MoveGuide(burpee() + jump(), listOf(*burpeeSteps, "Jump up tall, arms overhead. Land softly."), burpeeTimes + listOf(350, 450)))
        val bar = listOf(floor(), rod(53, 9))
        put("burpee_pullup", MoveGuide(
            burpee(bar) + listOf(man(p(52, 34), p(52, 62), e(53, 9, -1), e(48, 87), bar), man(p(41, 11), p(53, 36), e(53, 9, -1), e(68, 67), bar)),
            listOf(*burpeeSteps, "Jump to the bar and pull your chin over it."), burpeeTimes + listOf(450, 800, 700),
        ))
        val muscleScene = listOf(floor(), rod(55, -8))
        put("muscle_up_burpee", MoveGuide(
            (burpee(muscleScene) + muscleUp.map { it.copy(props = muscleScene) }).map { it.shrink(0.62f) },
            listOf(*burpeeSteps, "Jump to the bar, pull to your hips and press out on top."), burpeeTimes + listOf(500, 600, 450, 700, 900),
        ))
        run {
            // --- tendon holds ---
            put("pushup_hold", hold(
                plank(p(12, 88), 75, e(70, 90, -1), ground),
                "Start in a push-up, body in one line.", "Lower halfway, elbows about 45° from your body, and stop there.", "Push the floor hard without moving. Keep breathing.",
            ))
            put("planche_lean", hold(
                plank(p(10, 88), 67, e(59, 90, -1), ground),
                "Hands beside your ribs, fingers out or back, elbows locked.", "Lean until your shoulders are in front of your hands.", "Round your upper back and hold. Warm up your wrists first.",
            ))
            put("split_squat_hold", hold(
                man(p(45, 42), p(45, 70), listOf(e(47, 67, -1)), listOf(e(60, 90), e(24, 88)), ground),
                "One foot in front, one behind, both knees bent.", "Stop with your back knee just above the floor.", "Push both feet into the floor. Change legs every set.",
            ))
            put("calf_raise_hold", hold(
                man(p(50, 23), p(50, 51), listOf(e(70, 38, 1)), listOf(e(50, 85), e(43, 78)), listOf(floor(), wall(72), line(50, 85, 54, 90, 4f))),
                "Stand on one foot with a finger on the wall for balance.", "Rise as high as you can on your toes.", "Stay high without sinking. Change legs every set.",
            ))
            val deadHang = man(p(51, 35), p(50, 63), e(52, 10, -1), e(50, 97), listOf(rod(52, 10)))
            put("dead_hang", hold(
                deadHang, "Hold the bar with your thumbs around it.", "Pull your shoulders slightly down, arms straight.", "Breathe slowly and stay still.",
            ))
            put("flexed_arm_hang", hold(
                man(p(41, 14), p(51, 40), e(53, 12, -1), e(65, 71), listOf(rod(52, 12))),
                "Start with your chin over the bar.", "Keep your elbows by your ribs and your chest up.", "Fight to stay there, then lower slowly.",
            ))

            put("ring_support_hold", hold(
                man(p(50, 29), p(50, 57), e(50, 53, -1), e(48, 90), listOf(line(50, 2, 50, 51, 1.2f), line(47, 53, 53, 53, 4f))),
                "Rings close to your body, arms locked.", "Turn your palms a little forward and push your shoulders down.", "Keep the rings still. Step down before you shake too much.",
            ))

            // --- explosive ---
            put("clap_pushup", MoveGuide(
                listOf(plankLow(), plank(p(12, 88), 58, e(73, 74, -1), ground), plankTop()),
                listOf("Lower as in a normal push-up.", "Push so fast that your hands leave the floor, and clap.", "Land with soft elbows and go straight down again."),
                listOf(350, 350, 800),
            ))
            val box = listOf(floor(), line(62, 66, 92, 66), line(63.5f, 66, 63.5f, 91), line(90.5f, 66, 90.5f, 91))
            put("box_jump", MoveGuide(
                listOf(
                    man(p(40, 44), p(26, 68), e(28, 62, 1), e(32, 90), box),
                    man(p(60, 11), p(55, 38), e(78, 14, -1), e(62, 62), box),
                    man(p(80, 20), p(66, 44), e(92, 38, -1), e(72, 65), box),
                    man(p(77, 4), p(77, 32), e(79, 28, -1), e(77, 65), box),
                ).map { it.shrink(0.85f) },
                listOf("Bend your knees and swing your arms back.", "Jump and land with your whole foot on the box, soft and quiet.", "Stand up tall, then step down. Never jump down."),
                listOf(450, 400, 600, 900),
            ))

            // --- coordination ---
            put("single_leg_reach", reps(
                1300, 1200,
                man(p(50, 28), p(50, 56), listOf(e(53, 53, -1)), listOf(e(50, 90), e(44, 86)), ground),
                man(p(68, 50), p(42, 58), listOf(e(83, 69, -1)), listOf(e(48, 90), e(10, 50)), ground),
                "Stand on one leg, that knee slightly bent.",
                "Reach forward while your other leg goes back, hips level.",
                "Come back without touching the floor. Do all reps, then change legs.",
            ))
            fun crab(h: List<End>, f: List<End>) = man(p(32, 66), p(57, 77), h, f, ground, head = p(27, 55))
            val crabHands = listOf(e(26, 90, 1), e(30, 90, 1))
            val crabFeet = listOf(e(80, 90), e(78, 90))
            put("crab_toe_touch", MoveGuide(
                listOf(
                    crab(crabHands, crabFeet), crab(listOf(e(55, 53), crabHands[1]), listOf(crabFeet[0], e(66, 45, -1))),
                    crab(crabHands, crabFeet), crab(listOf(crabHands[0], e(55, 53)), listOf(e(66, 45, -1), crabFeet[1])),
                ),
                listOf("Hands and feet on the floor, belly up, hips lifted.", "Kick one leg up and reach for it with the opposite hand.", "Come back and change sides in a steady rhythm."),
                listOf(650, 550, 650, 550),
            ))
            // A star that rolls over its hands, one eighth of a turn at a time.
            put("cartwheel", MoveGuide(
                (0..7).map { i ->
                    fun at(deg: Number, r: Float): Pair<Double, Double> {
                        val a = (deg.toDouble() + i * 45) * PI / 180
                        return r * sin(a) to -r * cos(a)
                    }
                    val raw = listOf(at(0, 27f), at(0, 16f), at(180, 10f), at(-33, 45f), at(33, 45f), at(-155, 43f), at(155, 43f))
                    val low = raw.maxOf { it.second }
                    val q = raw.map { p((50 + it.first).toFloat(), (89 - low + it.second).toFloat()) }
                    figure(q[0], q[1], q[2], listOf(listOf(q[3]), listOf(q[4])), listOf(listOf(q[5]), listOf(q[6])), ground)
                },
                listOf("Arms up, step onto your front foot and look where your hands go.", "Hand, hand, then foot, foot, all on one line.", "Push the floor away and stand up. Learn it on both sides."),
                List(8) { if (it == 0) 500 else 230 }, "Seen from the front",
            ))
            fun turnJump(turn: String) = MoveGuide(
                listOf(crouchReady, man(p(50, 17), p(50, 45), e(56, 27, -1), e(50, 78), ground), crouchReady),
                listOf("Bend your knees, arms ready to pull in.", "Jump straight up, bring your arms to your chest and $turn.", "Land softly on both feet and stay still for a second. Practise both directions."),
                listOf(450, 450, 900),
            )
            put("jump_180", turnJump("turn half around"))
            put("jump_360", turnJump("turn all the way around, head first"))

            // --- freestyle ---
            val bar = listOf(rod(50, 10))
            fun arc(arms: Int, body: Int, legs: Int): Pictogram {
                fun go(from: PictoPoint, deg: Int, len: Float) = p(from.x + len * sin(deg * PI / 180).toFloat(), from.y + len * cos(deg * PI / 180).toFloat())
                val neck = go(p(50, 10), arms, 24.5f)
                val hip = go(neck, body, TORSO)
                return man(neck, hip, e(50, 10, -1), End(go(hip, legs, 33f), 1), bar)
            }
            val back = arc(-26, -20, -34)
            val bottom = arc(0, 2, -6)
            val front = arc(24, 28, 36)
            put("bar_swing", MoveGuide(
                listOf(back, bottom, front, bottom),
                listOf("Hold the bar tight, thumbs around it, shoulders active.", "Push your hips and feet forward at the bottom of the swing.", "Let your body swing back as one long line. Stop it before you let go."),
                listOf(420, 420, 420, 420),
            ))
            val lifted = man(p(64, 25), p(71, 52), e(50, 10, -1), e(88, 60), bar)
            put("swing_lift", MoveGuide(
                listOf(back, bottom, front, lifted, bottom),
                listOf("Build a clean, steady swing first.", "At the front, lift your knees and pull the bar toward you.", "Feel the moment when you weigh nothing. Keep holding the bar."),
                listOf(420, 380, 300, 450, 420),
            ))
            val floating = man(p(63, 23), p(67, 50), e(69, 33, -1), e(80, 66), bar)
            // A quarter and three quarters end on the floor behind the bar, legs together. Then the athlete jumps back up.
            run {
                val scene = listOf(floor(), rod(58, -8))
                fun arc(arms: Int, body: Int, legs: Int): Pictogram {
                    fun go(from: PictoPoint, deg: Int, len: Float) = p(from.x + len * sin(deg * PI / 180).toFloat(), from.y + len * cos(deg * PI / 180).toFloat())
                    val neck = go(p(58, -8), arms, 24.5f)
                    val hip = go(neck, body, TORSO)
                    return man(neck, hip, e(58, -8, -1), End(go(hip, legs, 33f), 1), scene)
                }
                val under = arc(0, 2, -6)
                fun landing(turn: String, end: String) = MoveGuide(
                    listOf(
                        arc(24, 28, 36), under, arc(-28, -22, -36),
                        man(p(42, 9), p(34, 36), e(58, -8, -1), e(49, 46), scene),
                        man(p(36, 18), p(31, 45.5f), e(45, 27, -1), e(40, 68), scene),
                        man(p(37, 47), p(24, 72), e(50, 58, -1), e(30, 90), scene),
                        man(p(31, 28), p(30, 56), e(35, 52, -1), e(30, 90), scene),
                        under,
                    ).map { it.shrink(0.8f) },
                    listOf("Swing. As you reach the back, bring your knees to your chest.", turn, end), listOf(420, 400, 260, 260, 340, 600, 700, 450),
                )
                put("swing_90", landing("Let go and turn a quarter, to the side that feels natural.", "Land behind the bar on both feet, legs together."))
                put("swing_270", landing("Start the turn just before you let go, then turn three quarters, hands at your chest.", "Land on both feet, legs together, close to the bar."))
            }
            // The full turns happen at the back of the swing, with the bar in front of the athlete.
            val drawn = man(p(37, 25), p(30, 52), e(50, 10, -1), e(46, 62), bar)
            val free = man(p(36, 23), p(32, 50.5f), e(45, 32, -1), e(43, 72), bar)
            fun swingTurn(turn: String, catch: String) = MoveGuide(
                listOf(front, bottom, back, drawn, free, drawn, bottom),
                listOf("Swing. As you reach the back, bring your knees to your chest.", turn, catch), listOf(420, 380, 280, 260, 260, 300, 420),
            )
            // Half a turn later the bar is in front of the athlete, who swings on from the back.
            val caught = man(p(37, 24), p(32, 51), e(50, 10, -1), e(24, 83), bar)
            put("swing_180", MoveGuide(
                listOf(back, bottom, front, lifted, floating, caught),
                listOf("Swing, then lift your knees until you float.", "Let go and turn half around from your hips, hands close to the bar.", "Catch the bar with both hands, facing the other way."),
                listOf(420, 380, 280, 260, 260, 420),
            ))
            put("swing_360", swingTurn("Start the turn just before you let go, then turn all the way around, hands at your chest.", "Find the bar with your eyes, catch with both hands and swing on."))
            put("pullup_360", MoveGuide(
                listOf(
                    man(p(51, 38), p(51, 66), e(52, 14, -1), e(55, 99), listOf(rod(52, 14))),
                    man(p(42, 20), p(52, 46), e(52, 14, -1), e(62, 79), listOf(rod(52, 14))),
                    man(p(39, 12), p(41, 40), e(45, 25, -1), e(42, 73), listOf(rod(52, 14))),
                    man(p(42, 20), p(52, 46), e(52, 14, -1), e(62, 79), listOf(rod(52, 14))),
                ).map { it.shrink(0.85f) },
                listOf("Start from a still hang and pull as fast as you can.", "At the top let go, hands to your chest, and turn all the way around.", "Catch the bar with both hands and lower slowly."),
                listOf(420, 260, 260, 700),
            ))
        }
    }

    fun of(exerciseId: String): MoveGuide? = byId[exerciseId] ?: MoreMoveGuides.byId[exerciseId]

    /** The positions the 3D athlete goes through: those of the drawing, unless it is drawn from an angle that hides the movement. */
    internal fun staged(exerciseId: String): MoveGuide? = MoreMoveGuides.staged[exerciseId] ?: of(exerciseId)

    val ids: Set<String> get() = byId.keys + MoreMoveGuides.byId.keys
}
