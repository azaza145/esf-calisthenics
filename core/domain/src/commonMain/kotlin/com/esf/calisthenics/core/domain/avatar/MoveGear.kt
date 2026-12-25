package com.esf.calisthenics.core.domain.avatar

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Equipment that moves with the athlete. */
internal enum class Gear {
    /** A plate that hangs from a belt, in front of the thighs. */
    BELT,
    BACK_PLATE, HIP_PLATE, CHEST_PLATE,
    /** One weight held with both hands at the chest. */
    GOBLET,
    /** One weight in each hand, arms down. */
    DUMBBELLS,
    ANKLE_WEIGHTS,
    /** On the upper back, held with both hands. */
    BARBELL,
    /** Nothing in the hands, but they stay together in front of the chest. */
    CLASP,
    /** From the bar to one foot. */
    FOOT_BAND,
    /** From the bar, or from a bar high above, around the hips. */
    HIP_BAND, HIGH_BAND,
    /** Rings whose hands move apart, together, forward or back. */
    RINGS,
    WHEEL, JUMP_ROPE,
}

/** Where the parts of the body are at one moment, in the space of the movement. */
internal class GearBody(private val joint: (String) -> V3) {
    fun at(name: String) = joint(name)
    fun middle(name: String) = (joint("${name}_l") + joint("${name}_r")) * 0.5f

    val shoulders = middle("upperarm")
    val hips = middle("thigh")
    val up = AvatarRig.norm(shoulders - hips)
    val left = AvatarRig.norm(joint("upperarm_l") - joint("upperarm_r"))
    val forward = AvatarRig.norm(AvatarRig.cross(left, up))
    val hipsLeft = AvatarRig.norm(joint("thigh_l") - joint("thigh_r"))

    /** The way a rod runs through the closed hand [s], little finger to index finger, and the middle of that rod. */
    fun grip(s: String): Pair<V3, V3> {
        val hand = joint("hand_$s")
        val knuckle = joint("middle_01_$s")
        val d = AvatarRig.norm(knuckle - hand)
        val along = AvatarRig.norm(joint("index_01_$s") - joint("pinky_01_$s"))
        val palm = AvatarRig.norm(AvatarRig.cross(along * (if (s == "l") -1f else 1f), d))
        return hand + d * ((knuckle - hand).length() * 0.9f) + palm * 0.034f to along
    }
}

/** How a hand holds a weight: where the wrist is, where the fingers point and where the palm faces. */
internal class Carry(val wrist: V3, val fingers: V3, val palm: V3)

internal object MoveGear {
    private const val PLATE = 0.13f
    /** From the line between shoulders and hips to the skin of the back and of the chest, with a little room for heavier bodies. */
    private const val BACK = 0.12f
    private const val FRONT = 0.2f
    private const val ROPE_PARTS = 14
    const val RING = 0.11f

    /** The hands of an athlete who carries [gear], or null when the hands are free. [side]: 1 for the left hand, −1 for the right. */
    fun carry(gear: Gear?, b: GearBody, side: Float, arm: Float, palm: Float): Carry? {
        val out = b.left * side
        return when (gear) {
            Gear.GOBLET, Gear.CLASP -> {
                val d = AvatarRig.norm(b.up * (if (gear == Gear.GOBLET) 0.8f else 0.1f) + b.forward * 0.6f)
                val apart = if (gear == Gear.GOBLET) 0.075f else 0.03f
                Carry(goblet(b, gear) + out * apart - d * palm, d, out * -1f)
            }
            Gear.DUMBBELLS -> {
                val shoulder = b.at(if (side > 0) "upperarm_l" else "upperarm_r")
                val reach = arm * 0.985f
                Carry(shoulder + out * 0.1f - V3(0f, kotlin.math.sqrt(reach * reach - 0.01f)), V3(0f, -1f), out * -1f)
            }
            Gear.BARBELL -> {
                val d = AvatarRig.norm(b.up + b.forward * 0.25f)
                val pn = AvatarRig.norm(b.forward - d * AvatarRig.dot(b.forward, d))
                Carry(barbell(b) + out * 0.4f - d * (palm * 0.9f) - pn * 0.034f, d, pn)
            }
            else -> null
        }
    }

    private fun goblet(b: GearBody, gear: Gear?) =
        if (gear == Gear.GOBLET) b.shoulders + b.forward * 0.29f - b.up * 0.1f else b.shoulders + b.forward * 0.46f - b.up * 0.2f

    private fun barbell(b: GearBody) = b.shoulders + b.up * 0.045f - b.forward * (BACK + 0.015f)

    private fun disc(at: V3, axis: V3, radius: Float, thick: Float) = MoveProp.Tube(at - axis * (thick / 2), at + axis * (thick / 2), radius)

    /**
     * The pieces of [gear] around the body [b]. Every moment of a movement gives the same number of pieces.
     *
     * [bar]: the middle of the bar a band hangs from. [hooks]: where the straps of the left and right ring hang.
     * [phase]: how far the movement is in its loop, 0 to 1, counted from the moment the rope is under the feet.
     */
    fun pieces(gear: Gear, b: GearBody, bar: V3, hooks: List<V3>, phase: Float): List<MoveProp> = when (gear) {
        Gear.BELT -> {
            val belt = b.hips + b.forward * 0.13f - b.up * 0.02f
            val plate = V3(belt.x, belt.y - 0.42f, belt.z) + level(b.forward) * 0.035f
            listOf(MoveProp.Tube(belt, plate, 0.008f), disc(plate, level(b.forward), PLATE, 0.04f))
        }
        Gear.BACK_PLATE -> listOf(disc(b.shoulders.lerp(b.hips, 0.3f) - b.forward * (BACK + 0.02f), b.forward, PLATE, 0.04f))
        Gear.HIP_PLATE -> listOf(disc(b.shoulders.lerp(b.hips, 0.88f) - b.forward * (BACK + 0.02f), b.forward, PLATE, 0.04f))
        Gear.CHEST_PLATE -> listOf(disc(b.shoulders.lerp(b.hips, 0.4f) + b.forward * (FRONT + 0.02f), b.forward, PLATE, 0.04f))
        Gear.GOBLET -> goblet(b, gear).let { c ->
            listOf(MoveProp.Tube(c - b.up * 0.1f, c + b.up * 0.1f, 0.03f), disc(c - b.up * 0.13f, b.up, 0.075f, 0.09f), disc(c + b.up * 0.13f, b.up, 0.075f, 0.09f))
        }
        Gear.DUMBBELLS -> listOf("l", "r").flatMap { s ->
            val (c, along) = b.grip(s)
            listOf(MoveProp.Tube(c - along * 0.13f, c + along * 0.13f, 0.015f), disc(c - along * 0.12f, along, 0.055f, 0.08f), disc(c + along * 0.12f, along, 0.055f, 0.08f))
        }
        Gear.ANKLE_WEIGHTS -> listOf("l", "r").map { s ->
            val foot = b.at("foot_$s")
            val shin = AvatarRig.norm(b.at("calf_$s") - foot)
            MoveProp.Tube(foot + shin * 0.04f, foot + shin * 0.14f, 0.068f, soft = true)
        }
        Gear.BARBELL -> barbell(b).let { c ->
            listOf(MoveProp.Tube(c - b.left * 0.95f, c + b.left * 0.95f, 0.014f), disc(c - b.left * 0.72f, b.left, 0.22f, 0.05f), disc(c + b.left * 0.72f, b.left, 0.22f, 0.05f))
        }
        Gear.CLASP -> emptyList()
        Gear.FOOT_BAND -> {
            val sole = b.at("foot_r").lerp(b.at("ball_r"), 0.6f) - AvatarRig.norm(b.at("calf_r") - b.at("foot_r")) * 0.03f
            val z = V3(0f, 0f, sole.z)
            val wide = b.hipsLeft * 0.06f
            listOf(MoveProp.Tube(bar + z - wide * 0.3f, sole - wide, 0.009f, soft = true), MoveProp.Tube(bar + z + wide * 0.3f, sole + wide, 0.009f, soft = true), MoveProp.Tube(sole - wide, sole + wide, 0.012f, soft = true))
        }
        Gear.HIP_BAND, Gear.HIGH_BAND -> {
            // Under the hips, whichever side of the body looks down.
            val down = b.forward * (if (b.forward.y > 0f) -(BACK + 0.01f) else 0.14f)
            val l = b.hips + b.hipsLeft * 0.2f; val r = b.hips - b.hipsLeft * 0.2f
            listOf(
                MoveProp.Tube(bar + V3(0f, 0f, l.z * 0.6f), l, 0.012f, soft = true), MoveProp.Tube(bar + V3(0f, 0f, r.z * 0.6f), r, 0.012f, soft = true),
                MoveProp.Tube(l, l + down * 0.8f - b.hipsLeft * 0.06f, 0.012f, soft = true), MoveProp.Tube(r, r + down * 0.8f + b.hipsLeft * 0.06f, 0.012f, soft = true),
                MoveProp.Tube(l + down * 0.8f - b.hipsLeft * 0.06f, r + down * 0.8f + b.hipsLeft * 0.06f, 0.012f, soft = true),
            )
        }
        Gear.RINGS -> listOf("l", "r").flatMapIndexed { k, s ->
            val (c, along) = b.grip(s)
            ring(c, level(along), hooks[k])
        }
        Gear.WHEEL -> {
            val l = b.grip("l").first; val r = b.grip("r").first
            val c = (l + r) * 0.5f
            val axis = AvatarRig.norm(l - r)
            listOf(MoveProp.Tube(l + axis * 0.05f, r - axis * 0.05f, 0.014f), disc(c, axis, c.y.coerceAtLeast(0.05f), 0.05f))
        }
        Gear.JUMP_ROPE -> {
            val l = b.grip("l").first; val r = b.grip("r").first
            val angle = phase * 2 * PI.toFloat()
            // It passes just under the feet, and at the same distance over the head.
            val out = V3(0f, -cos(angle), sin(angle)) * ((l.y + r.y) / 2 - 0.02f)
            fun on(k: Int): V3 { val u = k.toFloat() / ROPE_PARTS; return l.lerp(r, u) + out * sin(PI.toFloat() * u).coerceAtLeast(0f).pow(0.5f) }
            List(ROPE_PARTS) { MoveProp.Tube(on(it), on(it + 1), 0.006f, soft = true) }
        }
    }

    /** A ring whose lowest part goes through [grip], along [along], on a strap from [hook]. */
    fun ring(grip: V3, along: V3, hook: V3): List<MoveProp> {
        val c = grip + V3(0f, RING)
        fun on(k: Int) = (k * PI.toFloat() / 6).let { c + V3(0f, -RING * cos(it)) + along * (RING * sin(it)) }
        return List(12) { MoveProp.Tube(on(it), on(it + 1), 0.014f) } + MoveProp.Tube(c + V3(0f, RING), hook, 0.008f, soft = true)
    }

    private fun level(v: V3) = V3(v.x, 0f, v.z).let { if (it.length() < 0.05f) V3(1f, 0f) else AvatarRig.norm(it) }
}
