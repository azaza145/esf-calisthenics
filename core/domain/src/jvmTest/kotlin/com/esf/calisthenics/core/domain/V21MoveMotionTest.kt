package com.esf.calisthenics.core.domain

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
        val inTheAir = Regex(".*(pull|chin|bar|hang|swing|lever|dip|ring|hip_circle).*")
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
