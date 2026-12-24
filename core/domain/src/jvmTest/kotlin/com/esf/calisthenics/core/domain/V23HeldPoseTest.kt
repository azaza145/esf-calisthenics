package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.HeldPose
import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.V3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** The athlete on Home holds the bar the way they do in Train. */
class V23HeldPoseTest {
    private fun skeleton(name: String): HumanPoser {
        val lines = javaClass.getResource("/skeletons/$name.txt")!!.readText().trim().lines().map { it.split("|") }
        fun matrix(l: List<String>) = l[2].split(",").map { it.toFloat() }.toFloatArray()
        val joints = lines.drop(1)
        return HumanPoser(joints.map { it[0] }, joints.map { it[1].toInt() }.toIntArray(), joints.map(::matrix), matrix(lines[0]))
    }

    private val bodies = listOf("real_male", "real_female", "athlete_male", "athlete_female")

    @Test fun handsCloseAroundTheBar() = bodies.forEach { body ->
        val p = skeleton(body)
        listOf(AvatarPose.MUSCLE_UP, AvatarPose.HUMAN_FLAG, AvatarPose.FRONT_LEVER).forEach { pose ->
            val held = HeldPose.of(pose, p, emptyMap())!!
            fun at(n: String): V3 = held.result.position(p.indexOf(n))
            listOf("l", "r").forEach { s ->
                val from = (at("middle_01_$s") + at("hand_$s")) * 0.5f - held.hold
                // The bar runs across, along the viewer's line of sight, or upright.
                val away = when (pose) {
                    AvatarPose.MUSCLE_UP -> hypot(from.y, from.z)
                    AvatarPose.HUMAN_FLAG -> hypot(from.x, from.z)
                    else -> hypot(from.x, from.y)
                }
                assertTrue("$body $pose: hand $s is $away m from the bar", away < 0.09f)
            }
        }
    }

    @Test fun theBodyIsTurnedLikeTheDrawnPose() = bodies.forEach { body ->
        val p = skeleton(body)
        fun held(pose: AvatarPose) = HeldPose.of(pose, p, emptyMap())!!.result
        fun HumanPoser.Result.at(n: String) = position(p.indexOf(n))
        held(AvatarPose.MUSCLE_UP).let { r ->
            assertTrue("$body looks at the viewer", r.at("ball_l").z > r.at("foot_l").z - 0.02f)
            assertTrue("$body: the left hand is on the right of the picture", r.at("hand_l").x > r.at("hand_r").x)
            assertTrue("$body is above the bar", r.at("upperarm_l").y > r.at("hand_l").y + 0.3f)
        }
        listOf(AvatarPose.HUMAN_FLAG, AvatarPose.FRONT_LEVER).forEach { pose ->
            val r = held(pose)
            assertTrue("$body $pose: head on the left, feet on the right", r.at("Head").x < r.at("foot_l").x - 0.8f)
        }
    }

    /** What the engine is given makes the same body as what the tests look at. */
    @Test fun theJointsAddUp() {
        val p = skeleton("real_male")
        val r = HeldPose.of(AvatarPose.MUSCLE_UP, p, emptyMap())!!.result
        val world = ArrayList<FloatArray>()
        p.names.indices.forEach { i -> world += Mat4.mul(if (p.parents[i] < 0) p.armature else world[p.parents[i]], r.local[i]) }
        p.names.indices.forEach { i -> assertEquals(p.names[i], 0f, (Mat4.translation(world[i]) - r.position(i)).length(), 0.01f) }
    }

    @Test fun otherPosesStayAsTheyAre() {
        val p = skeleton("real_male")
        listOf(AvatarPose.STANDING, AvatarPose.HANDSTAND, AvatarPose.PLANCHE).forEach { assertNull(HeldPose.of(it, p, emptyMap())) }
        assertNotNull(HeldPose.of(AvatarPose.FRONT_LEVER, p, emptyMap()))
    }
}
