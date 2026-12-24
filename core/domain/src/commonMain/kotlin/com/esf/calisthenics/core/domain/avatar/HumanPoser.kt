package com.esf.calisthenics.core.domain.avatar

import kotlin.math.sqrt

/**
 * Poses and reshapes a skinned human skeleton (glTF joints, Unreal-style names such as `upperarm_l`) so that it
 * matches an [AvatarRig] pose and the athlete's body from their scores.
 *
 * Pure Kotlin on column-major 4×4 matrices (the layout Filament uses), so it is unit-tested on the JVM.
 *
 * - The whole body is turned so that the model's spine and shoulder line match the rig's.
 * - Arms, legs and neck are aimed bone by bone at the rig's joint directions (no fixed bone axes are assumed).
 * - Bones are then thickened or lengthened. Each child undoes its parent's scale on its own rotation and size, so
 *   a thick upper arm does not inflate the hand, while a longer collarbone still pushes the shoulder outward.
 *
 * Model `_l` (the character's left) maps to the rig's `_R` joints: the rig names joints by screen side when the
 * athlete faces the camera.
 */
class HumanPoser(
    val names: List<String>,
    /** Index of each joint's parent joint, or -1 for the top joint. Parents come before children. */
    val parents: IntArray,
    /** Rest local transforms (column-major 4×4). */
    val restLocal: List<FloatArray>,
    /** World transform of the top joint's parent node (the armature), in model space. */
    val armature: FloatArray = Mat4.identity(),
) {
    private val index = names.withIndex().associate { (i, n) -> n to i }
    fun indexOf(name: String) = index[name] ?: -1

    data class Result(
        val local: List<FloatArray>,
        /** Posed world transforms without bone scales: joint positions and orientations in model space. */
        val world: List<FloatArray>,
        /** Pose rotation applied to each joint (local delta). */
        val delta: List<FloatArray> = emptyList(),
    ) {
        fun position(i: Int) = V3(world[i][12], world[i][13], world[i][14])
    }

    /** Joint pairs aimed at the rig: model bone, its child (end of the bone), rig start and end joints. */
    private val aims = listOf(
        // The neck keeps its natural forward tilt (aiming it straight makes the face look up).
        Aim("upperarm_l", "lowerarm_l", Joint.SH_R, Joint.EL_R),
        Aim("lowerarm_l", "hand_l", Joint.EL_R, Joint.HA_R),
        Aim("upperarm_r", "lowerarm_r", Joint.SH_L, Joint.EL_L),
        Aim("lowerarm_r", "hand_r", Joint.EL_L, Joint.HA_L),
        Aim("thigh_l", "calf_l", Joint.HIP_R, Joint.KN_R),
        Aim("calf_l", "foot_l", Joint.KN_R, Joint.FT_R),
        Aim("thigh_r", "calf_r", Joint.HIP_L, Joint.KN_L),
        Aim("calf_r", "foot_r", Joint.KN_L, Joint.FT_L),
    )

    private data class Aim(val bone: String, val child: String, val from: Joint, val to: Joint)

    /** Rest local transform of joint [i], moved out when its parent bone is made longer. */
    internal fun restScaled(i: Int, scales: Map<String, Pair<Float, Float>>): FloatArray {
        val p = parents[i]
        val s = if (p < 0) null else scales[names[p]]
        if (s == null || (s.first == 1f && s.second == 1f)) return restLocal[i]
        val t = Mat4.transformPoint(boneScale(p, s), Mat4.translation(restLocal[i]))
        return restLocal[i].copyOf().also { it[12] = t.x; it[13] = t.y; it[14] = t.z }
    }

    /** Rest world transforms. */
    fun rest(): List<FloatArray> = solve(null, emptyMap()).world

    /**
     * @param pose rig skeleton to copy (null keeps the rest pose)
     * @param scales per joint: (thickness across the bone, length along it)
     */
    fun solve(pose: Skeleton?, scales: Map<String, Pair<Float, Float>>): Result {
        val n = names.size
        val world = ArrayList<FloatArray>(n)
        val rd = ArrayList<FloatArray>(n)
        val aimBy = aims.associateBy { it.bone }
        for (i in 0 until n) {
            val pw = if (parents[i] < 0) armature else world[parents[i]]
            val w0 = Mat4.mul(pw, restLocal[i])
            var delta = Mat4.identity()
            if (pose != null) {
                if (parents[i] < 0) {
                    delta = alignBody(w0, pose)
                } else {
                    val aim = aimBy[names[i]]
                    val c = aim?.let { indexOf(it.child) } ?: -1
                    if (aim != null && c >= 0) {
                        val p = Mat4.translation(w0)
                        val end = Mat4.transformPoint(w0, Mat4.translation(restLocal[c]))
                        val target = pose[aim.to] - pose[aim.from]
                        val q = Mat4.fromTo(AvatarRig.norm(end - p), AvatarRig.norm(target))
                        delta = localDelta(w0, q)
                    }
                }
            }
            rd += delta
            world += Mat4.mul(w0, delta)
        }
        return Result(locals(rd, scales), world, rd)
    }

    /** Local transforms with bone scales; children undo the parent's scale on their own rotation and size. */
    fun locals(rd: List<FloatArray>, scales: Map<String, Pair<Float, Float>>): List<FloatArray> {
        val scaleM = List(names.size) { i -> boneScale(i, scales[names[i]]) }
        return List(names.size) { i ->
            val l = Mat4.mul(Mat4.mul(restLocal[i], rd[i]), scaleM[i])
            val p = parents[i]
            if (p >= 0 && scaleM[p] !== IDENTITY) Mat4.mulLinearLeft(Mat4.inverse(scaleM[p]), l) else l
        }
    }

    /** New local transforms of joint [i] and its children when only scales change (e.g. breathing). */
    fun solveLocalFor(i: Int, r: Result, scales: Map<String, Pair<Float, Float>>): Map<Int, FloatArray> {
        val all = locals(r.delta, scales)
        return (listOf(i) + names.indices.filter { parents[it] == i }).associateWith { all[it] }
    }

    /** Rotation (as a local delta on the top joint) that turns the model's torso frame onto the rig's. */
    private fun alignBody(w0: FloatArray, pose: Skeleton): FloatArray {
        val rest = solve(null, emptyMap()).world
        fun p(name: String) = indexOf(name).let { V3(rest[it][12], rest[it][13], rest[it][14]) }
        val mUp = AvatarRig.norm(p("spine_03") - p("pelvis"))
        val mAcross = AvatarRig.norm(p("upperarm_l") - p("upperarm_r"))
        val f = AvatarRig.frame(pose)
        val q = Mat4.basisAlign(mUp, mAcross, f.up, f.across)
        return localDelta(w0, q)
    }

    /** Converts a world rotation [q] (3×3 in a 4×4) applied about the joint into a local delta for joint world [w0]. */
    private fun localDelta(w0: FloatArray, q: FloatArray): FloatArray {
        val m = Mat4.rotationPart(w0)
        return Mat4.mul(Mat4.transpose(m), Mat4.mul(q, m))
    }

    private fun boneScale(i: Int, s: Pair<Float, Float>?): FloatArray {
        if (s == null || (s.first == 1f && s.second == 1f)) return IDENTITY
        val child = (0 until names.size).firstOrNull { parents[it] == i } ?: return IDENTITY
        val t = Mat4.translation(restLocal[child])
        val a = AvatarRig.norm(t)
        // S = k_perp (I − a aᵀ) + k_along a aᵀ, in the bone's own frame.
        val (kp, ka) = s
        val m = Mat4.identity()
        val ax = floatArrayOf(a.x, a.y, a.z)
        for (c in 0..2) for (r in 0..2) {
            val aa = ax[r] * ax[c]
            m[c * 4 + r] = kp * ((if (r == c) 1f else 0f) - aa) + ka * aa
        }
        return m
    }

    companion object {
        private val IDENTITY = Mat4.identity()

        /**
         * Bone (thickness, length) scales for an athlete: push widens chest and collarbones, pull the back
         * (V-taper), arm and leg scores thicken the limbs, endurance leans everything out. [seed] adds a small
         * personal variation so no two athletes are identical.
         *
         * [morphed]: the realistic body gets its weight and age from morph targets. The anime body has none, so there
         * the bones carry the build too.
         */
        fun bodyScales(s: AvatarSpec, morphed: Boolean = false): Map<String, Pair<Float, Float>> {
            val limb = if (morphed) 1f else s.shape.limb
            val waist = if (morphed) 1f else s.shape.waist
            val chest = if (morphed) 1f else 1f + (s.shape.waist - 1f) * 0.4f
            fun n(v: Float) = ((v - 0.8f) / 0.5f).coerceIn(0f, 1f)
            val lean = 1f - 0.07f * s.lean
            val v = 1f + ((s.seed.mod(7) - 3) * 0.008f)
            val sh = n(s.shoulders); val ar = n(s.arms); val lg = n(s.legs)
            return mapOf(
                "clavicle_l" to (1f to (0.92f + 0.22f * sh) * v),
                "clavicle_r" to (1f to (0.92f + 0.22f * sh) * v),
                "spine_03" to ((0.94f + 0.12f * sh + 0.06f * s.vTaper) * v * chest to 1f),
                "spine_02" to ((0.96f + 0.06f * s.vTaper) * (chest + waist) / 2f to 1f),
                "spine_01" to ((1.04f - 0.1f * s.vTaper - 0.05f * s.abs) * lean * waist to 1f),
                "upperarm_l" to ((0.88f + 0.3f * ar) * lean * limb to 1f),
                "upperarm_r" to ((0.88f + 0.3f * ar) * lean * limb to 1f),
                "lowerarm_l" to ((0.92f + 0.2f * ar) * lean * limb to 1f),
                "lowerarm_r" to ((0.92f + 0.2f * ar) * lean * limb to 1f),
                "thigh_l" to ((0.9f + 0.26f * lg) * lean * limb to 1f),
                "thigh_r" to ((0.9f + 0.26f * lg) * lean * limb to 1f),
                "calf_l" to ((0.92f + 0.2f * lg) * lean * limb to 1f),
                "calf_r" to ((0.92f + 0.2f * lg) * lean * limb to 1f),
                "neck_01" to ((0.95f + 0.1f * sh) * chest to 1f),
            )
        }
    }
}

/** Column-major 4×4 matrix helpers (Filament / OpenGL layout). */
object Mat4 {
    fun identity() = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }

    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (c in 0..3) for (r in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + r] * b[c * 4 + k]
            o[c * 4 + r] = s
        }
        return o
    }

    /** Multiplies only the 3×3 linear part of [b] by [a]'s, keeping [b]'s translation. */
    fun mulLinearLeft(a: FloatArray, b: FloatArray): FloatArray {
        val o = mul(rotationPartRaw(a), b)
        o[12] = b[12]; o[13] = b[13]; o[14] = b[14]
        return o
    }

    fun translation(m: FloatArray) = V3(m[12], m[13], m[14])

    fun transformPoint(m: FloatArray, p: V3) = V3(
        m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12],
        m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13],
        m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14],
    )

    private fun rotationPartRaw(m: FloatArray) = identity().also { o -> for (c in 0..2) for (r in 0..2) o[c * 4 + r] = m[c * 4 + r] }

    /** Orthonormal rotation part of [m] (columns normalised and re-orthogonalised). */
    fun rotationPart(m: FloatArray): FloatArray {
        val x = AvatarRig.norm(V3(m[0], m[1], m[2]))
        val y0 = V3(m[4], m[5], m[6])
        val y = AvatarRig.norm(y0 - x * AvatarRig.dot(x, y0))
        val z = AvatarRig.cross(x, y)
        return fromColumns(x, y, z)
    }

    fun fromColumns(x: V3, y: V3, z: V3) = identity().also {
        it[0] = x.x; it[1] = x.y; it[2] = x.z
        it[4] = y.x; it[5] = y.y; it[6] = y.z
        it[8] = z.x; it[9] = z.y; it[10] = z.z
    }

    fun transpose(m: FloatArray) = FloatArray(16).also { o -> for (c in 0..3) for (r in 0..3) o[c * 4 + r] = m[r * 4 + c] }

    /** Smallest rotation taking unit vector [a] onto unit vector [b]. */
    fun fromTo(a: V3, b: V3): FloatArray {
        val v = AvatarRig.cross(a, b)
        val c = AvatarRig.dot(a, b)
        if (c < -0.9999f) {
            // 180°: rotate about any axis perpendicular to a.
            val axis = AvatarRig.norm(if (kotlin.math.abs(a.x) < 0.9f) AvatarRig.cross(a, V3(1f, 0f, 0f)) else AvatarRig.cross(a, V3(0f, 1f, 0f)))
            return axisAngle(axis, kotlin.math.PI.toFloat())
        }
        val k = 1f / (1f + c)
        val m = identity()
        // R = I + [v]x + [v]x² / (1 + c)
        m[0] = 1f - k * (v.y * v.y + v.z * v.z); m[4] = -v.z + k * v.x * v.y; m[8] = v.y + k * v.x * v.z
        m[1] = v.z + k * v.x * v.y; m[5] = 1f - k * (v.x * v.x + v.z * v.z); m[9] = -v.x + k * v.y * v.z
        m[2] = -v.y + k * v.x * v.z; m[6] = v.x + k * v.y * v.z; m[10] = 1f - k * (v.x * v.x + v.y * v.y)
        return m
    }

    fun axisAngle(axis: V3, angle: Float): FloatArray {
        val c = kotlin.math.cos(angle); val s = kotlin.math.sin(angle); val t = 1 - c
        val (x, y, z) = Triple(axis.x, axis.y, axis.z)
        return fromColumns(
            V3(t * x * x + c, t * x * y + s * z, t * x * z - s * y),
            V3(t * x * y - s * z, t * y * y + c, t * y * z + s * x),
            V3(t * x * z + s * y, t * y * z - s * x, t * z * z + c),
        )
    }

    /** Rotation taking the frame (up, across) onto (up2, across2). */
    fun basisAlign(up: V3, across: V3, up2: V3, across2: V3): FloatArray {
        fun basis(u: V3, a: V3): FloatArray {
            val x = AvatarRig.norm(a - u * AvatarRig.dot(a, u))
            return fromColumns(x, u, AvatarRig.cross(x, u))
        }
        return mul(basis(AvatarRig.norm(up2), across2), transpose(basis(AvatarRig.norm(up), across)))
    }

    /** General 4×4 inverse. */
    fun inverse(m: FloatArray): FloatArray {
        val inv = FloatArray(16)
        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]
        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]
        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]
        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]
        var det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (det == 0f) det = 1e-9f
        for (i in 0..15) inv[i] /= det
        return inv
    }

    /** From translation, quaternion (x, y, z, w) and scale, as glTF stores a node. */
    fun trs(t: FloatArray?, q: FloatArray?, s: FloatArray?): FloatArray {
        val (x, y, z, w) = q?.let { listOf(it[0], it[1], it[2], it[3]) } ?: listOf(0f, 0f, 0f, 1f)
        val m = fromColumns(
            V3(1 - 2 * (y * y + z * z), 2 * (x * y + z * w), 2 * (x * z - y * w)),
            V3(2 * (x * y - z * w), 1 - 2 * (x * x + z * z), 2 * (y * z + x * w)),
            V3(2 * (x * z + y * w), 2 * (y * z - x * w), 1 - 2 * (x * x + y * y)),
        )
        if (s != null) for (c in 0..2) for (r in 0..2) m[c * 4 + r] *= s[c]
        if (t != null) { m[12] = t[0]; m[13] = t[1]; m[14] = t[2] }
        return m
    }

    @Suppress("unused")
    private fun len(v: V3) = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
}
