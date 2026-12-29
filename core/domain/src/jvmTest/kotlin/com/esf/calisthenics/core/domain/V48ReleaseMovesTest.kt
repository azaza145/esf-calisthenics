package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.avatar.MoveProp
import com.esf.calisthenics.core.domain.avatar.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Letting go of the bar: turns that end on the floor, flips that end back on the bar, and the pole on the shoulder. */
class V48ReleaseMovesTest {
    private fun skeleton(name: String): HumanPoser {
        val lines = javaClass.getResource("/skeletons/$name.txt")!!.readText().trim().lines().map { it.split("|") }
        fun matrix(l: List<String>) = l[2].split(",").map { it.toFloat() }.toFloatArray()
        val joints = lines.drop(1)
        return HumanPoser(joints.map { it[0] }, joints.map { it[1].toInt() }.toIntArray(), joints.map(::matrix), matrix(lines[0]))
    }

    private val bodies = listOf("real_male", "real_female", "athlete_male", "athlete_female").associateWith(::skeleton)

    private class Moment(val m: MoveMotion, val p: HumanPoser, millis: Int) {
        private val f = m.at(millis)
        fun at(n: String) = Mat4.translation(f.world[p.indexOf(n)]) + f.offset
        val bar by lazy { m.props.filterIsInstance<MoveProp.Tube>().first { kotlin.math.abs(it.a.y - it.b.y) < 0.01f }.a }
        fun holds() = listOf("l", "r").all { s -> at("middle_02_$s").let { hypot(it.x - bar.x, it.y - bar.y) } < 0.08f }
        /** Which way the chest looks, seen from above. */
        val facing get() = (at("upperarm_l") - at("upperarm_r")).let { V3(-it.z, 0f, it.x) * (1f / hypot(it.x, it.z)) }
    }

    private fun each(id: String, check: (String, MoveMotion, HumanPoser, List<Int>) -> Unit) = bodies.forEach { (name, p) ->
        check("$name $id", MoveMotion.of(id, p)!!, p, MoveMotion.of(id, p)!!.positions)
    }

    @Test fun aQuarterAndThreeQuartersEndOnBothFeet() {
        listOf("swing_90" to 1f, "swing_270" to -1f).forEach { (id, side) ->
            each(id) { who, m, p, at ->
                assertTrue(who, Moment(m, p, at[0]).holds() && Moment(m, p, at[3]).holds())
                assertTrue("$who looks along x at first", Moment(m, p, at[2]).facing.let { kotlin.math.abs(it.x) } > 0.95f)
                val land = Moment(m, p, at[6])
                assertTrue("$who lands", listOf("ball_l", "ball_r").all { land.at(it).y < 0.08f } && !land.holds())
                assertTrue("$who has turned ${land.facing}", kotlin.math.abs(land.facing.z) > 0.95f)
                assertTrue("$who lands behind the bar", land.at("pelvis").x < land.bar.x - 0.2f)
                // The two turns end looking opposite ways.
                assertEquals(who, side, MoveMotion.of("swing_90", p)!!.let { Moment(it, p, at[6]).facing.z * land.facing.z }.let { if (it > 0) 1f else -1f })
            }
        }
    }

    @Test fun flipsComeBackToTheBar() {
        mapOf("alley_oop" to (5 to 7), "shrimp_flip" to (6 to 7), "gienger" to (4 to 7)).forEach { (id, w) ->
            each(id) { who, m, p, at ->
                assertTrue("$who lets go", !Moment(m, p, at[w.first]).holds())
                val c = Moment(m, p, at[w.second])
                assertTrue("$who catches", c.holds())
                val bar = c.bar.x - c.at("pelvis").x
                assertTrue("$who has the bar in front", bar * c.facing.x > 0f == (Moment(m, p, at[0]).facing.x > 0f) || id == "gienger")
            }
        }
    }

    /** Between letting go and the catch, no part of the body goes through the bar. */
    @Test fun nobodyPassesThroughTheBar() {
        val bones = listOf("Head" to "neck_01", "neck_01" to "pelvis") + listOf("l", "r").flatMap { listOf("thigh_$it" to "calf_$it", "calf_$it" to "foot_$it", "foot_$it" to "ball_$it") }
        val wrong = mutableListOf<String>()
        listOf("swing_90", "swing_270", "swing_360", "swing_540", "swing_720", "alley_oop", "gienger", "shrimp_flip").forEach { id ->
            each(id) { who, m, p, _ ->
                val nearest = (0 until m.loopMillis step 10).flatMap { t ->
                    val o = Moment(m, p, t)
                    bones.map { (a, b) ->
                        val x = o.at(a); val y = o.at(b)
                        (0..8).minOf { k -> x.lerp(y, k / 8f).let { q -> if (kotlin.math.abs(q.z) > 0.9f) 9f else hypot(q.x - o.bar.x, q.y - o.bar.y) } } to "$a to $b at $t ms"
                    }
                }.minBy { it.first }
                if (nearest.first < 0.07f) wrong += "$who: $nearest"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun thePoleLiesBesideTheNeck() = each("shoulder_flag") { who, m, p, _ ->
        val o = Moment(m, p, 0)
        val pole = m.props.filterIsInstance<MoveProp.Tube>().first { it.b.y > 2f }.a
        val neck = o.at("neck_01")
        assertTrue("$who: pole ${hypot(neck.x - pole.x, neck.z - pole.z)} m from the neck", hypot(neck.x - pole.x, neck.z - pole.z) in 0.05f..0.16f)
        assertEquals("$who is level", neck.y, o.at("foot_l").y, 0.25f)
        assertTrue("$who: one hand above the other", kotlin.math.abs(o.at("hand_l").y - o.at("hand_r").y) > 0.25f)
        listOf("l", "r").forEach { s -> o.at("middle_01_$s").let { h -> assertTrue("$who: hand $s ${hypot(h.x - pole.x, h.z - pole.z)} m from the pole", hypot(h.x - pole.x, h.z - pole.z) < 0.09f) } }
    }
}
