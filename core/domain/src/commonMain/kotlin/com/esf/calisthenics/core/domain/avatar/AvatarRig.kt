package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.Presentation
import kotlin.math.sqrt

/** A point in metres: x to the athlete's left/right, y up from the floor, z toward the camera. */
data class V3(val x: Float, val y: Float, val z: Float = 0f) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    fun length() = sqrt(x * x + y * y + z * z)
    fun lerp(o: V3, t: Float) = this + (o - this) * t
}

enum class Joint { HEAD, NECK, CHEST, PELVIS, SH_L, SH_R, EL_L, EL_R, HA_L, HA_R, HIP_L, HIP_R, KN_L, KN_R, FT_L, FT_R }

enum class BodyPart { HEAD, NECK, CHEST, ABDOMEN, UPPER_ARM, FOREARM, HAND, THIGH, SHIN, FOOT }

/** One capsule of the body: from [a] to [b], radius [ra] at a and [rb] at b (metres). */
data class Segment(val part: BodyPart, val a: V3, val b: V3, val ra: Float, val rb: Float) {
    val length: Float get() = (b - a).length()
}

/** Equipment drawn with the pose: a bar or pole (a capsule) or the floor. */
data class Prop(val a: V3, val b: V3, val radius: Float)

data class Skeleton(val joints: Map<Joint, V3>, val props: List<Prop>) {
    operator fun get(j: Joint): V3 = joints.getValue(j)
}

/**
 * The athlete's skeleton and body volumes, shared by the 3D renderer and the 2D fallback so both show the same
 * body. Proportions come from [AvatarSpec]: push widens the shoulders and chest, pull builds the lats (V-taper),
 * arms and legs thicken with their scores, endurance makes everything leaner.
 */
object AvatarRig {
    const val HEAD_RADIUS = 0.115f

    /** Half shoulder width in metres. */
    fun shoulderHalf(s: AvatarSpec): Float = 0.19f * s.shoulders * presentationScale(s)

    /** Half hip width in metres: narrower with a strong V-taper. */
    fun hipHalf(s: AvatarSpec): Float =
        (0.095f + 0.03f * (1f - s.vTaper)) * (if (s.prefs.presentation == Presentation.FEM) 1.18f else 1f)

    private fun presentationScale(s: AvatarSpec) = when (s.prefs.presentation) {
        Presentation.FEM -> 0.88f
        Presentation.MASC -> 1.05f
        Presentation.NEUTRAL -> 1f
    }

    /** Leaner limbs with endurance (up to −18%). */
    private fun leanFactor(s: AvatarSpec) = 1f - 0.18f * s.lean

    /**
     * Left/right are named so that the chest faces forward(cross(shoulderR − shoulderL, spine up)) the right way:
     * toward the camera when standing, up in a front lever, down in a planche.
     */
    fun skeleton(pose: AvatarPose, sw: Float, hw: Float): Skeleton {
        val k = rawSkeleton(pose, sw, hw)
        return if (pose == AvatarPose.HANDSTAND || pose == AvatarPose.HUMAN_FLAG || pose == AvatarPose.FRONT_LEVER) {
            val swap = mapOf(
                Joint.SH_L to Joint.SH_R, Joint.EL_L to Joint.EL_R, Joint.HA_L to Joint.HA_R,
                Joint.HIP_L to Joint.HIP_R, Joint.KN_L to Joint.KN_R, Joint.FT_L to Joint.FT_R,
            ).let { m -> m + m.entries.associate { (a, b) -> b to a } }
            k.copy(joints = k.joints.mapKeys { (j, _) -> swap[j] ?: j })
        } else k
    }

    /** Unit vectors of the torso: up the spine, across (left→right shoulder) and forward (chest normal). */
    data class Frame(val up: V3, val across: V3, val forward: V3)

    fun frame(k: Skeleton): Frame {
        val up = norm(k[Joint.NECK] - k[Joint.PELVIS])
        val rawAcross = k[Joint.SH_R] - k[Joint.SH_L]
        val across = norm(rawAcross - up * dot(rawAcross, up))
        return Frame(up, across, cross(across, up))
    }

    fun dot(a: V3, b: V3) = a.x * b.x + a.y * b.y + a.z * b.z
    fun cross(a: V3, b: V3) = V3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
    fun norm(a: V3) = a * (1f / a.length().coerceAtLeast(1e-6f))

    private fun rawSkeleton(pose: AvatarPose, sw: Float, hw: Float): Skeleton = when (pose) {
        AvatarPose.STANDING -> Skeleton(
            mapOf(
                Joint.HEAD to V3(0f, 1.68f), Joint.NECK to V3(0f, 1.53f),
                Joint.CHEST to V3(0f, 1.32f), Joint.PELVIS to V3(0f, 0.98f),
                Joint.SH_L to V3(-sw, 1.44f), Joint.SH_R to V3(sw, 1.44f),
                Joint.EL_L to V3(-sw - 0.06f, 1.16f, 0.02f), Joint.EL_R to V3(sw + 0.06f, 1.16f, 0.02f),
                Joint.HA_L to V3(-sw - 0.08f, 0.90f, 0.06f), Joint.HA_R to V3(sw + 0.08f, 0.90f, 0.06f),
                Joint.HIP_L to V3(-hw, 0.95f), Joint.HIP_R to V3(hw, 0.95f),
                Joint.KN_L to V3(-hw - 0.02f, 0.52f, 0.02f), Joint.KN_R to V3(hw + 0.02f, 0.52f, 0.02f),
                Joint.FT_L to V3(-hw - 0.04f, 0.07f), Joint.FT_R to V3(hw + 0.04f, 0.07f),
            ),
            emptyList(),
        )
        AvatarPose.MUSCLE_UP -> Skeleton( // top of the muscle-up: locked out above the bar
            mapOf(
                Joint.HEAD to V3(0f, 1.96f, 0.04f), Joint.NECK to V3(0f, 1.81f),
                Joint.CHEST to V3(0f, 1.60f, 0.02f), Joint.PELVIS to V3(0f, 1.27f, -0.02f),
                Joint.SH_L to V3(-sw, 1.72f), Joint.SH_R to V3(sw, 1.72f),
                Joint.EL_L to V3(-sw - 0.03f, 1.52f, 0.06f), Joint.EL_R to V3(sw + 0.03f, 1.52f, 0.06f),
                Joint.HA_L to V3(-sw - 0.04f, 1.32f, 0.10f), Joint.HA_R to V3(sw + 0.04f, 1.32f, 0.10f),
                Joint.HIP_L to V3(-hw, 1.24f), Joint.HIP_R to V3(hw, 1.24f),
                Joint.KN_L to V3(-hw + 0.01f, 0.82f, 0.04f), Joint.KN_R to V3(hw - 0.01f, 0.82f, 0.04f),
                Joint.FT_L to V3(-hw + 0.03f, 0.40f), Joint.FT_R to V3(hw - 0.03f, 0.40f),
            ),
            listOf(Prop(V3(-0.75f, 1.32f, 0.10f), V3(0.75f, 1.32f, 0.10f), 0.018f)),
        )
        AvatarPose.HANDSTAND -> Skeleton(
            mapOf(
                Joint.HEAD to V3(0f, 0.40f, 0.03f), Joint.NECK to V3(0f, 0.52f),
                Joint.CHEST to V3(0f, 0.72f), Joint.PELVIS to V3(0f, 1.06f),
                Joint.SH_L to V3(-sw, 0.62f), Joint.SH_R to V3(sw, 0.62f),
                Joint.EL_L to V3(-sw - 0.01f, 0.33f, 0.02f), Joint.EL_R to V3(sw + 0.01f, 0.33f, 0.02f),
                Joint.HA_L to V3(-sw - 0.02f, 0.04f, 0.04f), Joint.HA_R to V3(sw + 0.02f, 0.04f, 0.04f),
                Joint.HIP_L to V3(-hw, 1.09f), Joint.HIP_R to V3(hw, 1.09f),
                Joint.KN_L to V3(-hw + 0.02f, 1.52f), Joint.KN_R to V3(hw - 0.02f, 1.52f),
                Joint.FT_L to V3(-hw + 0.04f, 1.96f), Joint.FT_R to V3(hw - 0.04f, 1.96f),
            ),
            emptyList(),
        )
        AvatarPose.HUMAN_FLAG -> {
            val y = 1.15f
            Skeleton(
                mapOf(
                    Joint.HEAD to V3(-0.42f, y + sw + 0.10f, 0.08f), Joint.NECK to V3(-0.34f, y + 0.04f),
                    Joint.CHEST to V3(-0.13f, y), Joint.PELVIS to V3(0.24f, y),
                    Joint.SH_L to V3(-0.30f, y + sw), Joint.SH_R to V3(-0.30f, y - sw),
                    Joint.EL_L to V3(-0.44f, y + sw + 0.14f), Joint.EL_R to V3(-0.44f, y - sw - 0.10f),
                    Joint.HA_L to V3(-0.56f, y + sw + 0.30f), Joint.HA_R to V3(-0.56f, y - sw - 0.22f),
                    Joint.HIP_L to V3(0.28f, y + hw), Joint.HIP_R to V3(0.28f, y - hw),
                    Joint.KN_L to V3(0.70f, y + hw * 0.8f), Joint.KN_R to V3(0.70f, y - hw * 0.8f),
                    Joint.FT_L to V3(1.12f, y + hw * 0.6f), Joint.FT_R to V3(1.12f, y - hw * 0.6f),
                ),
                listOf(Prop(V3(-0.60f, 0f), V3(-0.60f, 2.2f), 0.035f)),
            )
        }
        AvatarPose.FRONT_LEVER -> {
            val y = 1.36f
            Skeleton(
                mapOf(
                    Joint.HEAD to V3(-0.66f, y + 0.02f), Joint.NECK to V3(-0.50f, y),
                    Joint.CHEST to V3(-0.16f, y), Joint.PELVIS to V3(0.24f, y),
                    Joint.SH_L to V3(-0.36f, y, -sw), Joint.SH_R to V3(-0.36f, y, sw),
                    Joint.EL_L to V3(-0.36f, y + 0.27f, -sw - 0.02f), Joint.EL_R to V3(-0.36f, y + 0.27f, sw + 0.02f),
                    Joint.HA_L to V3(-0.36f, y + 0.54f, -sw - 0.04f), Joint.HA_R to V3(-0.36f, y + 0.54f, sw + 0.04f),
                    Joint.HIP_L to V3(0.28f, y, -hw), Joint.HIP_R to V3(0.28f, y, hw),
                    Joint.KN_L to V3(0.71f, y, -hw * 0.8f), Joint.KN_R to V3(0.71f, y, hw * 0.8f),
                    Joint.FT_L to V3(1.13f, y + 0.01f, -hw * 0.6f), Joint.FT_R to V3(1.13f, y + 0.01f, hw * 0.6f),
                ),
                listOf(Prop(V3(-0.36f, y + 0.54f, -0.75f), V3(-0.36f, y + 0.54f, 0.75f), 0.018f)),
            )
        }
        AvatarPose.PLANCHE -> {
            val y = 0.52f
            Skeleton(
                mapOf(
                    Joint.HEAD to V3(-0.52f, y + 0.05f), Joint.NECK to V3(-0.36f, y + 0.02f),
                    Joint.CHEST to V3(-0.04f, y), Joint.PELVIS to V3(0.36f, y + 0.01f),
                    Joint.SH_L to V3(-0.22f, y, -sw), Joint.SH_R to V3(-0.22f, y, sw),
                    Joint.EL_L to V3(-0.13f, y - 0.25f, -sw - 0.02f), Joint.EL_R to V3(-0.13f, y - 0.25f, sw + 0.02f),
                    Joint.HA_L to V3(-0.05f, 0.03f, -sw - 0.04f), Joint.HA_R to V3(-0.05f, 0.03f, sw + 0.04f),
                    Joint.HIP_L to V3(0.40f, y + 0.01f, -hw), Joint.HIP_R to V3(0.40f, y + 0.01f, hw),
                    Joint.KN_L to V3(0.82f, y + 0.02f, -hw * 0.8f), Joint.KN_R to V3(0.82f, y + 0.02f, hw * 0.8f),
                    Joint.FT_L to V3(1.24f, y + 0.04f, -hw * 0.6f), Joint.FT_R to V3(1.24f, y + 0.04f, hw * 0.6f),
                ),
                emptyList(),
            )
        }
    }

    fun skeleton(s: AvatarSpec): Skeleton = skeleton(s.pose, shoulderHalf(s), hipHalf(s))

    /** Limb capsules with radii from the body parameters. Torso volumes are in [torso]. */
    fun segments(s: AvatarSpec, k: Skeleton = skeleton(s)): List<Segment> {
        val lean = leanFactor(s)
        val arm = 0.052f * s.arms * lean * s.shape.limb
        val leg = 0.074f * s.legs * lean * s.shape.limb
        val out = mutableListOf(Segment(BodyPart.NECK, k[Joint.NECK], k[Joint.HEAD], 0.05f * s.shoulders, 0.045f))
        for ((sh, el, ha) in listOf(Triple(Joint.SH_L, Joint.EL_L, Joint.HA_L), Triple(Joint.SH_R, Joint.EL_R, Joint.HA_R))) {
            out += Segment(BodyPart.UPPER_ARM, k[sh], k[el], arm * 1.12f, arm * 0.88f)
            out += Segment(BodyPart.FOREARM, k[el], k[ha], arm * 0.9f, arm * 0.66f)
        }
        for ((hip, kn, ft) in listOf(Triple(Joint.HIP_L, Joint.KN_L, Joint.FT_L), Triple(Joint.HIP_R, Joint.KN_R, Joint.FT_R))) {
            out += Segment(BodyPart.THIGH, k[hip], k[kn], leg * 1.1f, leg * 0.78f)
            out += Segment(BodyPart.SHIN, k[kn], k[ft], leg * 0.78f, leg * 0.5f)
        }
        return out
    }

    /**
     * Chest and abdomen as ellipsoids along the spine: half-sizes (across, along the spine, front-to-back).
     * A strong pull score widens the upper back (lats) while the waist stays narrow.
     */
    data class Torso(val chestCenter: V3, val chestHalf: V3, val absCenter: V3, val absHalf: V3, val up: V3)

    fun torso(s: AvatarSpec, k: Skeleton = skeleton(s)): Torso {
        val sw = shoulderHalf(s)
        val hw = hipHalf(s)
        val neck = k[Joint.NECK]; val pelvis = k[Joint.PELVIS]
        val spine = neck - pelvis
        val len = spine.length()
        val lean = leanFactor(s)
        val chestDepth = (0.11f + 0.03f * s.shoulders) * lean
        val chestWidth = sw * (0.92f + 0.14f * s.vTaper)
        val waistWidth = maxOf(hw * 1.05f, chestWidth * (0.78f - 0.16f * s.vTaper))
        return Torso(
            chestCenter = pelvis.lerp(neck, 0.66f),
            chestHalf = V3(chestWidth * (1f + 0.12f * s.shape.heavy - 0.05f * s.shape.light), len * 0.34f, chestDepth),
            absCenter = pelvis.lerp(neck, 0.24f),
            absHalf = V3(waistWidth * s.shape.waist, len * 0.30f, chestDepth * (0.86f + 0.1f * (1f - s.abs)) * s.shape.waist),
            up = spine * (1f / len),
        )
    }

    /** True when the body is roughly vertical, so the floor shadow sits under the feet. */
    fun upright(pose: AvatarPose) = pose == AvatarPose.STANDING || pose == AvatarPose.MUSCLE_UP || pose == AvatarPose.HANDSTAND

    /** Outfit per style: torso covered or bare, sleeve colour, legwear. */
    fun bareTorso(style: AvatarStyle) = style == AvatarStyle.WARRIOR

    /** Axis-aligned bounds of everything drawn, for framing a camera or a 2D box. */
    fun bounds(k: Skeleton): Pair<V3, V3> {
        val pts = k.joints.values + k.props.flatMap { listOf(it.a, it.b) }
        val pad = HEAD_RADIUS * 1.6f
        return V3(pts.minOf { it.x } - pad, pts.minOf { it.y } - pad, pts.minOf { it.z } - pad) to
            V3(pts.maxOf { it.x } + pad, pts.maxOf { it.y } + pad, pts.maxOf { it.z } + pad)
    }
}
