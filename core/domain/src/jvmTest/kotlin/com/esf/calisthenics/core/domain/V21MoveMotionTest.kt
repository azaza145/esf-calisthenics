package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.avatar.MoveProp
import com.esf.calisthenics.core.domain.avatar.V3
import com.esf.calisthenics.core.domain.training.MoveGuides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The 3D athlete performing every exercise, on the skeletons of the models in the app (joint | parent | rest matrix). */
class V21MoveMotionTest {
    private fun skeleton(name: String): HumanPoser {
        val lines = javaClass.getResource("/skeletons/$name.txt")!!.readText().trim().lines().map { it.split("|") }
        fun matrix(l: List<String>) = l[2].split(",").map { it.toFloat() }.toFloatArray()
        val joints = lines.drop(1)
        return HumanPoser(joints.map { it[0] }, joints.map { it[1].toInt() }.toIntArray(), joints.map(::matrix), matrix(lines[0]))
    }

    private val bodies = listOf("real_male", "real_female", "athlete_male", "athlete_female")
    private val male = skeleton("real_male")

    private fun MoveMotion.joint(p: HumanPoser, name: String, millis: Int): V3 = at(millis).let { Mat4.translation(it.world[p.indexOf(name)]) + it.offset }
    private fun motion(id: String) = MoveMotion.of(id, male)!!

    @Test fun everyGuideIsPerformedOnEveryBody() {
        val fingers = Regex("(index|middle|ring|pinky|thumb|root).*")
        bodies.forEach { body ->
            val poser = skeleton(body)
            val watched = poser.names.indices.filterNot { poser.names[it].matches(fingers) }
            MoveGuides.ids.filter { MoveMotion.canShow(it) }.forEach { id ->
                val m = MoveMotion.of(id, poser)!!
                var before: List<V3>? = null; var speed: List<V3>? = null
                for (t in 0..m.loopMillis step 40) {
                    val f = m.at(t)
                    val p = watched.map { Mat4.translation(f.world[it]) + f.offset }
                    p.forEachIndexed { i, v ->
                        val who = "$body $id at $t ms: ${poser.names[watched[i]]} $v"
                        assertTrue(who, v.x.isFinite() && v.y.isFinite() && v.z.isFinite())
                        assertTrue("under the floor, $who", v.y > -0.13f)
                    }
                    val v = before?.let { b -> p.zip(b) { x, y -> x - y } }
                    if (v != null) speed?.let { s ->
                        v.zip(s).forEachIndexed { i, (x, y) -> assertTrue("$body $id jumps at $t ms: ${poser.names[watched[i]]}", (x - y).length() < 0.7f) }
                    }
                    before = p; speed = v
                }
            }
        }
    }

    @Test fun handsAndFeetThatCarryWeightStayInPlace() {
        mapOf(
            "pushup" to listOf("hand_l", "hand_r", "ball_l", "ball_r"), "air_squat" to listOf("foot_l", "foot_r"),
            "pullup" to listOf("hand_l", "hand_r"), "bar_dip" to listOf("hand_l", "hand_r"), "glute_bridge" to listOf("foot_l", "foot_r"),
        ).forEach { (id, joints) ->
            val m = motion(id)
            joints.forEach { j ->
                val at = (0 until m.loopMillis step 50).map { m.joint(male, j, it) }
                val spread = at.maxOf { a -> (a - at[0]).length() }
                assertTrue("$id: $j moves $spread m", spread < 0.04f)
            }
        }
    }

    /** While a hand or foot rests on the floor it stays there: it steps or jumps to another place, it never slides. */
    @Test fun nothingSlidesOverTheFloor() {
        // In the air, or, for the wheel, hands that are meant to roll.
        val inTheAir = Regex(".*(pull|chin|bar|hang|swing|lever|dip|ring|hip_circle|skin_the_cat|azarian|nakayama|ab_wheel).*")
        listOf("real_male", "athlete_female").forEach { body ->
            val poser = skeleton(body)
            MoveGuides.ids.filter { MoveMotion.canShow(it) && !it.matches(inTheAir) }.forEach { id ->
                val m = MoveMotion.of(id, poser)!!
                listOf("ball_l", "ball_r", "hand_l", "hand_r").forEach { joint ->
                    val way = (0..m.loopMillis step 40).map { m.joint(poser, joint, it) + V3(m.travelled(it), 0f) }
                    val low = way.minOf { it.y }
                    var since = -1
                    if (low < 0.12f) way.forEachIndexed { i, p ->
                        if (p.y > low + 0.015f) since = -1 else {
                            if (since < 0) since = i
                            val slid = (since..i).maxOf { kotlin.math.hypot(way[it].x - p.x, way[it].z - p.z) }
                            assertTrue("$body $id: $joint slides $slid m at ${i * 40} ms", slid < 0.2f)
                        }
                    }
                }
            }
        }
    }

    @Test fun aCartwheelTravelsAndComesBack() {
        val m = motion("cartwheel")
        val way = (0..m.loopMillis step 40).map { m.travelled(it) }
        assertTrue("travels ${way.max() - way.min()} m", way.max() - way.min() > 1.2f)
        assertEquals(way.first(), way.last(), 0.05f)
    }

    @Test fun theBodyReallyMoves() {
        fun travel(id: String, joint: String) = motion(id).let { m -> (0 until m.loopMillis step 50).map { m.joint(male, joint, it).y }.let { it.max() - it.min() } }
        assertTrue(travel("pushup", "spine_03") > 0.2f)
        assertTrue(travel("air_squat", "pelvis") > 0.3f)
        assertTrue(travel("pullup", "Head") > 0.3f)
    }

    @Test fun handsHoldTheBar() {
        listOf("pullup", "chinup", "front_lever", "toes_to_bar").forEach { id ->
            val m = motion(id)
            val bar = m.props.filterIsInstance<MoveProp.Tube>().first { kotlin.math.abs(it.a.y - it.b.y) < 0.01f }
            for (t in 0 until m.loopMillis step 200) listOf("middle_02_l", "middle_02_r").forEach { finger ->
                val p = m.joint(male, finger, t)
                val away = kotlin.math.hypot(p.x - bar.a.x, p.y - bar.a.y)
                assertTrue("$id at $t ms: $finger is $away m from the bar", away < 0.07f)
            }
        }
    }

    private fun MoveMotion.middle(p: HumanPoser, name: String, millis: Int) = (joint(p, name + "_l", millis) + joint(p, name + "_r", millis)) * 0.5f

    /** The usual share of each part of the body. */
    private fun MoveMotion.balance(p: HumanPoser, t: Int): V3 {
        fun m(n: String) = middle(p, n, t)
        val sh = m("upperarm"); val el = m("lowerarm"); val ha = m("hand"); val hi = m("thigh"); val kn = m("calf"); val an = m("foot")
        return joint(p, "Head", t) * 0.081f + (sh + hi) * 0.2485f + (sh + el) * 0.028f + (el + ha) * 0.016f + ha * 0.012f + (hi + kn) * 0.1f + (kn + an) * 0.0465f + an * 0.029f
    }

    /** Nobody floats: without a swing, the weight is right under the bar, or right above the hands. */
    @Test fun theWeightIsUnderTheBarOrOverTheHands() {
        val held = listOf(
            "pullup", "chinup", "wide_pullup", "ring_pullup", "chest_to_bar", "lsit_pullup", "dead_hang", "hanging_leg_raise", "toes_to_bar", "front_lever", "back_lever",
            "bar_dip", "ring_dip", "straight_bar_dip", "ring_support_hold", "l_sit", "v_sit", "handstand", "crow_pose", "straddle_planche", "full_planche", "maltese",
        )
        bodies.forEach { body ->
            val p = skeleton(body)
            held.forEach { id ->
                val m = MoveMotion.of(id, p)!!
                for (t in 0..m.loopMillis step 100) {
                    // The bar in front of the thighs keeps the hips a little behind it.
                    val room = if (id == "straight_bar_dip") 0.16f else 0.11f
                    val off = m.balance(p, t).x - m.middle(p, "middle_01", t).x
                    assertTrue("$body $id at $t ms: the weight is $off m from the hands", kotlin.math.abs(off) < room)
                }
            }
        }
    }

    /** The bar runs through the closed hand, all the way through the movement. */
    @Test fun handsStayClosedAroundWhatTheyHold() {
        listOf(
            "pullup", "chinup", "wide_pullup", "chest_to_bar", "lsit_pullup", "explosive_pullup", "bar_muscle_up", "straight_bar_dip", "bar_dip",
            "front_lever", "back_lever", "toes_to_bar", "bar_swing", "archer_pullup",
        ).forEach { id ->
            listOf("real_male", "real_female").forEach { body ->
                val p = skeleton(body)
                val m = MoveMotion.of(id, p)!!
                val bars = m.props.filterIsInstance<MoveProp.Tube>().filter { kotlin.math.abs(it.a.y - it.b.y) < 0.01f }
                for (t in 0..m.loopMillis step 100) listOf("l", "r").forEach { s ->
                    fun away(joint: String) = m.joint(p, "${joint}_$s", t).let { j ->
                        bars.minOf { b -> val d = (b.b - b.a) * (1f / (b.b - b.a).length()); val v = j - b.a; (v - d * (v.x * d.x + v.y * d.y + v.z * d.z)).length() }
                    }
                    val far = listOf("middle_01", "middle_02", "middle_03", "thumb_03").associateWith { away(it) }
                    assertTrue("$body $id at $t ms, hand $s: $far", far.values.all { it < 0.065f })
                }
            }
        }
    }

    @Test fun theChinGoesOverTheBarAndTheChestMeetsIt() {
        fun top(id: String, joint: String) = motion(id).let { m ->
            val bar = m.props.filterIsInstance<MoveProp.Tube>().first { kotlin.math.abs(it.a.y - it.b.y) < 0.01f }.a.y
            (0..m.loopMillis step 50).maxOf { m.joint(male, joint, it).y } - bar
        }
        listOf("pullup", "chinup", "wide_pullup", "lsit_pullup").forEach { assertTrue("$it: ${top(it, "Head")}", top(it, "Head") > 0f) }
        val chest = top("chest_to_bar", "upperarm_l")
        assertTrue("the shoulders end $chest m above the bar", chest > -0.01f)
    }

    /** The bar meets the chest, the belly or the thighs from outside. */
    @Test fun aBarDoesNotPassThroughTheBody() {
        bodies.forEach { body ->
            val p = skeleton(body)
            listOf("chest_to_bar", "straight_bar_dip", "bar_muscle_up", "pullup", "chinup").forEach { id ->
                val m = MoveMotion.of(id, p)!!
                val bar = m.props.filterIsInstance<MoveProp.Tube>().first { kotlin.math.abs(it.a.y - it.b.y) < 0.01f }.a
                for (t in 0..m.loopMillis step 50) listOf("upperarm" to "thigh", "thigh" to "calf").forEach { (from, to) ->
                    val a = m.middle(p, from, t); val b = m.middle(p, to, t)
                    val along = V3(b.x - a.x, b.y - a.y); val at = V3(bar.x - a.x, bar.y - a.y)
                    val s = AvatarRig.dot(at, along) / AvatarRig.dot(along, along)
                    if (s in 0f..0.9f) {
                        val away = (at - along * s).length()
                        assertTrue("$body $id at $t ms: the bar is $away m from the line $from to $to", away > 0.085f)
                    }
                }
            }
        }
    }

    @Test fun feetStandOnTheFloorNotInIt() {
        listOf("real_male", "athlete_female").forEach { body ->
            val p = skeleton(body)
            MoveGuides.ids.filter { MoveMotion.canShow(it) }.forEach { id ->
                val m = MoveMotion.of(id, p)!!
                listOf("ball_l", "ball_r").forEach { j ->
                    val low = (0..m.loopMillis step 80).minOf { m.joint(p, j, it).y }
                    assertTrue("$body $id: $j is $low m high", low > -0.03f)
                }
            }
        }
    }

    @Test fun aFlagHasStraightArms() {
        val m = motion("human_flag")
        listOf("l", "r").forEach { s ->
            val a = m.joint(male, "upperarm_$s", 0); val b = m.joint(male, "lowerarm_$s", 0); val c = m.joint(male, "hand_$s", 0)
            assertTrue((c - a).length() > ((b - a).length() + (c - b).length()) * 0.97f)
        }
    }

    /** How far a joint is from straight, in degrees. */
    private fun MoveMotion.bend(p: HumanPoser, t: Int, from: String, at: String, to: String): Float {
        val a = middle(p, at, t) - middle(p, from, t); val b = middle(p, to, t) - middle(p, at, t)
        return (kotlin.math.acos((AvatarRig.dot(a, b) / (a.length() * b.length())).coerceIn(-1f, 1f)) * 180 / Math.PI).toFloat()
    }

    @Test fun aPushUpIsOneStraightLine() {
        bodies.map(::skeleton).forEach { p ->
            listOf("archer_pushup", "pushup", "wide_pushup", "diamond_pushup", "incline_pushup", "decline_pushup", "pseudo_planche_pushup", "planche_lean", "plank").forEach { id ->
                val m = MoveMotion.of(id, p)!!
                for (t in 0 until m.loopMillis step 100) {
                    val hips = m.bend(p, t, "upperarm", "thigh", "foot"); val knees = m.bend(p, t, "thigh", "calf", "foot")
                    assertTrue("$id: the hips sag or stick out at $t ms: $hips", hips < 8f)
                    assertTrue("$id: the knees bend at $t ms: $knees", knees < if (id == "archer_pushup") 24f else 13f)
                }
            }
            listOf("full_planche", "front_lever", "back_lever", "handstand").forEach { id ->
                val hips = MoveMotion.of(id, p)!!.bend(p, 0, "upperarm", "thigh", "foot")
                assertTrue("$id is not one line: $hips", hips < 8f)
            }
            val pike = MoveMotion.of("pike_pushup", p)!!
            for (t in 0 until pike.loopMillis step 100) {
                val knees = pike.bend(p, t, "thigh", "calf", "foot")
                assertTrue("pike_pushup: the knees bend at $t ms: $knees", knees < 32f)
            }
        }
    }

    @Test fun aDragonFlagHoldsItsBench() {
        val m = motion("dragon_flag")
        val bench = m.props.filterIsInstance<MoveProp.Slab>().single()
        for (t in 0 until m.loopMillis step 100) for (s in listOf("l", "r")) {
            val h = m.joint(male, "hand_$s", t)
            val onEdge = abs(abs(h.z) - bench.size.z / 2) < 0.06f && abs(h.y - bench.center.y) < 0.12f && abs(h.x - bench.center.x) < bench.size.x / 2
            assertTrue("hand_$s is not on the edge at $t ms: $h", onEdge)
        }
    }

    @Test fun aLoopEndsWhereItStarts() {
        MoveGuides.ids.filter { MoveMotion.canShow(it) }.forEach { id ->
            val m = motion(id)
            assertTrue(id, (m.joint(male, "Head", m.loopMillis - 1) - m.joint(male, "Head", 0)).length() < 0.05f)
        }
    }

    @Test fun theCameraKnowsTheWholeMovement() {
        val m = motion("bar_muscle_up")
        val (lo, hi) = m.space
        for (t in 0 until m.loopMillis step 100) {
            val head = m.joint(male, "Head", t)
            assertTrue(head.x > lo.x && head.x < hi.x && head.y < hi.y)
        }
        assertEquals("looks past the wall, not through it", true, motion("wall_handstand").lookFrom < 0)
        assertTrue(motion("pushup").positions.all { it < motion("pushup").loopMillis })
    }

    @Test fun whatCannotBeShownTruthfullyStaysADrawing() {
        assertNull(MoveMotion.of("swing_270", male))
        assertNull(MoveMotion.of("no_such_exercise", male))
        assertNotNull(MoveGuides.of("swing_270"))
    }
}
