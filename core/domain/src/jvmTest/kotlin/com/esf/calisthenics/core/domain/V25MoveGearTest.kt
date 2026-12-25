package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.avatar.MoveProp
import com.esf.calisthenics.core.domain.avatar.V3
import com.esf.calisthenics.core.domain.training.MoveGuides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Weights, moving rings, bands, ropes and the wheel stay with the athlete through the whole movement. */
class V25MoveGearTest {
    private val bodies = listOf("real_male", "real_female", "athlete_male", "athlete_female")

    private fun skeleton(body: String): HumanPoser {
        val lines = checkNotNull(javaClass.getResource("/skeletons/$body.txt")).readText().trim().lines().map { it.split("|") }
        fun matrix(l: List<String>) = l[2].split(",").map { it.toFloat() }.toFloatArray()
        val joints = lines.drop(1)
        return HumanPoser(joints.map { it[0] }, joints.map { it[1].toInt() }.toIntArray(), joints.map(::matrix), matrix(lines[0]))
    }

    private fun MoveMotion.joint(p: HumanPoser, name: String, millis: Int) = at(millis).let { Mat4.translation(it.world[p.indexOf(name)]) + it.offset }
    private fun MoveMotion.tubes(millis: Int) = carried(millis).map { it as MoveProp.Tube }
    private fun away(p: V3, t: MoveProp.Tube): Float {
        val d = t.b - t.a
        val s = ((p - t.a).let { it.x * d.x + it.y * d.y + it.z * d.z } / (d.length() * d.length())).coerceIn(0f, 1f)
        return (p - (t.a + d * s)).length()
    }

    @Test fun onlyMovesThatLetGoOfTheBarAndTheShoulderFlagStayDrawings() {
        assertEquals(setOf("alley_oop", "gienger", "shrimp_flip", "shoulder_flag", "swing_90", "swing_270"), MoveGuides.ids.filterNot(MoveMotion::canShow).toSet())
    }

    /** The 3D view makes each piece once and then only moves it. */
    @Test fun theNumberOfPiecesNeverChanges() {
        bodies.forEach { body ->
            val p = skeleton(body)
            MoveGuides.ids.filter(MoveMotion::canShow).forEach { id ->
                val m = MoveMotion.of(id, p)!!
                val first = m.carried(0)
                for (t in 0..m.loopMillis step 100) {
                    val now = m.tubes(t)
                    assertEquals("$body $id at $t ms", first.size, now.size)
                    now.forEachIndexed { i, tube ->
                        val long = (tube.b - tube.a).length()
                        assertTrue("$body $id at $t ms: piece $i is $long m long", long > 0.003f && long < 6f)
                        assertEquals((first[i] as MoveProp.Tube).radius > 0.05f, tube.radius > 0.05f)
                    }
                }
            }
        }
    }

    @Test fun ringsStayInTheHands() {
        listOf("iron_cross", "inverted_cross", "l_cross", "cross_pull", "butterfly", "ring_archer_pullup", "bulgarian_dip", "ring_rollout", "ring_fly", "azarian", "nakayama").forEach { id ->
            bodies.forEach { body ->
                val p = skeleton(body)
                val m = MoveMotion.of(id, p)!!
                for (t in 0..m.loopMillis step 200) listOf("l", "r").forEachIndexed { k, s ->
                    val ring = m.tubes(t).let { it.subList(it.size / 2 * k, it.size / 2 * (k + 1)) }.filterNot { it.soft }
                    val far = listOf("middle_02", "middle_03").maxOf { j -> m.joint(p, "${j}_$s", t).let { at -> ring.minOf { away(at, it) } } }
                    assertTrue("$body $id at $t ms: hand $s is $far m from its ring", far < 0.07f)
                }
            }
        }
    }

    @Test fun armsStayStraightInTheCrosses() {
        bodies.forEach { body ->
            val p = skeleton(body)
            listOf("cross_pull", "butterfly").forEach { id ->
                val m = MoveMotion.of(id, p)!!
                for (t in 0..m.loopMillis step 200) listOf("l", "r").forEach { s ->
                    val a = m.joint(p, "upperarm_$s", t); val b = m.joint(p, "lowerarm_$s", t); val c = m.joint(p, "hand_$s", t)
                    val straight = (c - a).length() / ((b - a).length() + (c - b).length())
                    assertTrue("$body $id at $t ms: arm $s is $straight of its length", straight > 0.94f)
                }
            }
        }
    }

    /** Plates lie on the body or hang before it, they are not inside it. */
    @Test fun weightsAreOutsideTheBody() {
        bodies.forEach { body ->
            val p = skeleton(body)
            listOf("weighted_pullup", "weighted_dip", "weighted_muscle_up", "weighted_pushup", "weighted_plank", "weighted_row", "weighted_pistol", "weighted_lunge", "barbell_squat").forEach { id ->
                val m = MoveMotion.of(id, p)!!
                for (t in 0..m.loopMillis step 200) {
                    fun mid(n: String) = (m.joint(p, "${n}_l", t) + m.joint(p, "${n}_r", t)) * 0.5f
                    val trunk = MoveProp.Tube(mid("upperarm"), mid("thigh"), 0.1f)
                    m.tubes(t).filter { it.radius > 0.05f }.forEach { w ->
                        val gap = away((w.a + w.b) * 0.5f, trunk)
                        assertTrue("$body $id at $t ms: a weight is $gap m from the spine", gap > 0.12f)
                    }
                }
            }
        }
    }

    @Test fun theRopePassesUnderTheFeetInTheAir() {
        val p = skeleton("real_male")
        val m = MoveMotion.of("jump_rope", p)!!
        val under = (0 until m.loopMillis step 10).minByOrNull { t -> m.tubes(t).minOf { it.a.y } }!!
        val rope = m.tubes(under).minOf { it.a.y }
        val feet = listOf("ball_l", "ball_r").minOf { m.joint(p, it, under).y }
        assertTrue("rope at $rope m, feet at $feet m", rope > 0f && rope < feet)
    }

    @Test fun theBandReachesFromTheBarToTheFoot() {
        val p = skeleton("real_female")
        val m = MoveMotion.of("band_pullup", p)!!
        val bar = m.props.filterIsInstance<MoveProp.Tube>().first { abs(it.a.y - it.b.y) < 0.01f }
        for (t in 0..m.loopMillis step 200) m.tubes(t)[0].let { band ->
            assertTrue(away(band.a, bar) < 0.02f)
            assertTrue((band.b - m.joint(p, "ball_r", t)).length() < 0.2f)
        }
    }

    @Test fun chestTurnsToBothSidesInARussianTwist() {
        val p = skeleton("real_male")
        val m = MoveMotion.of("russian_twist", p)!!
        fun turned(t: Int) = (m.joint(p, "upperarm_l", t) - m.joint(p, "upperarm_r", t)).x
        assertTrue(turned(500) * turned(1500) < 0f && abs(turned(500)) > 0.15f)
    }
}
