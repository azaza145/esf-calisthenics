package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Joint
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.V3
import com.esf.calisthenics.core.model.Athlete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V5HumanPoserTest {
    /** A small T-pose skeleton with the model's joint names, Z-up armature like the Quaternius export. */
    private fun skeleton(): HumanPoser {
        val names = mutableListOf<String>(); val parents = mutableListOf<Int>(); val rest = mutableListOf<FloatArray>()
        fun j(n: String, p: String?, t: V3, rot: FloatArray? = null): Int {
            names += n; parents += (p?.let { names.indexOf(it) } ?: -1)
            rest += Mat4.trs(floatArrayOf(t.x, t.y, t.z), rot, null); return names.size - 1
        }
        // root rotated -90° about X (Z-up to Y-up), bones point along their local +Y
        j("root", null, V3(0f, 0f, 0f), floatArrayOf(-0.7071f, 0f, 0f, 0.7071f))
        j("pelvis", "root", V3(0f, 0f, 0.95f), floatArrayOf(0.7071f, 0f, 0f, 0.7071f))
        j("spine_03", "pelvis", V3(0f, 0.45f, 0f))
        j("neck_01", "spine_03", V3(0f, 0.1f, 0f)); j("Head", "neck_01", V3(0f, 0.1f, 0f))
        val zl = floatArrayOf(0f, 0f, -0.7071f, 0.7071f) // turn +Y toward +X (character's left)
        val zr = floatArrayOf(0f, 0f, 0.7071f, 0.7071f)
        j("upperarm_l", "spine_03", V3(0.18f, 0f, 0f), zl); j("lowerarm_l", "upperarm_l", V3(0f, 0.28f, 0f)); j("hand_l", "lowerarm_l", V3(0f, 0.25f, 0f))
        j("upperarm_r", "spine_03", V3(-0.18f, 0f, 0f), zr); j("lowerarm_r", "upperarm_r", V3(0f, 0.28f, 0f)); j("hand_r", "lowerarm_r", V3(0f, 0.25f, 0f))
        val down = floatArrayOf(1f, 0f, 0f, 0f)
        j("thigh_l", "pelvis", V3(0.1f, 0f, 0f), down); j("calf_l", "thigh_l", V3(0f, 0.43f, 0f)); j("foot_l", "calf_l", V3(0f, 0.43f, 0f))
        j("thigh_r", "pelvis", V3(-0.1f, 0f, 0f), down); j("calf_r", "thigh_r", V3(0f, 0.43f, 0f)); j("foot_r", "calf_r", V3(0f, 0.43f, 0f))
        return HumanPoser(names, parents.toIntArray(), rest)
    }

    private val spec = AvatarEngine.forAthlete(Athlete("p1", "P"))

    private fun dir(r: HumanPoser.Result, p: HumanPoser, a: String, b: String) =
        AvatarRig.norm(r.position(p.indexOf(b)) - r.position(p.indexOf(a)))

    @Test fun limbsFollowTheRigInEveryPose() {
        val p = skeleton()
        AvatarPose.entries.forEach { pose ->
            val rig = AvatarRig.skeleton(spec.copy(pose = pose))
            val r = p.solve(rig, emptyMap())
            listOf(
                Triple("upperarm_l", "lowerarm_l", Joint.SH_R to Joint.EL_R),
                Triple("lowerarm_r", "hand_r", Joint.EL_L to Joint.HA_L),
                Triple("thigh_l", "calf_l", Joint.HIP_R to Joint.KN_R),
                Triple("calf_r", "foot_r", Joint.KN_L to Joint.FT_L),
            ).forEach { (a, b, j) ->
                val want = AvatarRig.norm(rig[j.second] - rig[j.first])
                val got = dir(r, p, a, b)
                assertTrue("$pose $a: $got vs $want", AvatarRig.dot(got, want) > 0.995f)
            }
        }
    }

    @Test fun bodyTurnsToFaceTheCamera() {
        val p = skeleton()
        val r = p.solve(AvatarRig.skeleton(spec.copy(pose = AvatarPose.STANDING)), emptyMap())
        // character's left shoulder ends on screen right (+x), spine up
        assertTrue(r.position(p.indexOf("upperarm_l")).x > r.position(p.indexOf("upperarm_r")).x)
        assertTrue(dir(r, p, "pelvis", "spine_03").y > 0.95f)
    }

    @Test fun thickerBonesDoNotMoveTheSkeleton() {
        val p = skeleton()
        val rig = AvatarRig.skeleton(spec)
        val plain = p.solve(rig, emptyMap())
        val big = p.solve(rig, mapOf("upperarm_l" to (1.3f to 1f), "thigh_r" to (1.25f to 1f)))
        // world of a child = product of locals: hand stays where it was
        fun chainWorld(r: HumanPoser.Result, name: String): V3 {
            var i = p.indexOf(name); val chain = mutableListOf<Int>()
            while (i >= 0) { chain += i; i = p.parents[i] }
            var m = Mat4.identity(); chain.reversed().forEach { m = Mat4.mul(m, r.local[it]) }
            return Mat4.translation(m)
        }
        listOf("hand_l", "foot_r").forEach { n ->
            val a = chainWorld(plain, n); val b = chainWorld(big, n)
            assertEquals(0f, (a - b).length(), 1e-3f)
        }
    }

    @Test fun strongerAthletesGetBroaderBones() {
        val weak = HumanPoser.bodyScales(spec.copy(shoulders = 0.85f, arms = 0.85f))
        val strong = HumanPoser.bodyScales(spec.copy(shoulders = 1.25f, arms = 1.25f))
        assertTrue(strong.getValue("clavicle_l").second > weak.getValue("clavicle_l").second)
        assertTrue(strong.getValue("upperarm_l").first > weak.getValue("upperarm_l").first)
    }
}
