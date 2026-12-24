package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.domain.training.MoveGuides
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/**
 * The skills the athlete holds on Home, taken from the movement itself: the same hands on the bar or the floor and the
 * same balance as in Train.
 */
class HeldPose private constructor(
    val result: HumanPoser.Result,
    /** The middle of the bar, or the point of the pole or the floor between the hands, in model space. */
    val hold: V3,
) {
    companion object {
        fun of(pose: AvatarPose, poser: HumanPoser, scales: Map<String, Pair<Float, Float>>): HeldPose? {
            val id = when (pose) {
                AvatarPose.MUSCLE_UP -> "bar_muscle_up"
                AvatarPose.HUMAN_FLAG -> "human_flag"
                AvatarPose.FRONT_LEVER -> "front_lever"
                AvatarPose.HANDSTAND -> "handstand"
                AvatarPose.PLANCHE -> "full_planche"
                AvatarPose.STANDING -> return null
            }
            val motion = MoveMotion.of(id, poser, scales) ?: return null
            // The muscle-up is held on top, where the drawing stays in place for a while.
            val top = MoveGuides.of(id)?.let { g -> (1 until g.frames.size).firstOrNull { g.frames[it] == g.frames[it - 1] }?.let { g.times.take(it - 1).sum() + g.times[it - 1] / 2 } } ?: 0
            val moment = motion.at(top)
            val tubes = motion.props.filterIsInstance<MoveProp.Tube>()
            fun at(n: String) = Mat4.translation(moment.world[poser.indexOf(n)])
            val hands = (at("hand_l") + at("hand_r")) * 0.5f
            val hold = when (pose) {
                AvatarPose.HUMAN_FLAG -> tubes.first().let { V3(it.a.x - moment.offset.x, hands.y, it.a.z - moment.offset.z) }
                AvatarPose.HANDSTAND, AvatarPose.PLANCHE -> V3(hands.x, -moment.offset.y, hands.z)
                else -> tubes.first { abs(it.a.y - it.b.y) < 0.01f }.let { (it.a + it.b) * 0.5f - moment.offset }
            }
            // Movements are seen from the side. On Home an upright body faces the viewer, also upside down, and a level one has its head on the left.
            val turn = Mat4.axisAngle(V3(0f, 1f), when (pose) {
                AvatarPose.MUSCLE_UP, AvatarPose.HANDSTAND -> (at("upperarm_l") - at("upperarm_r")).let { left ->
                    atan2(left.z, left.x) + if (pose == AvatarPose.HANDSTAND) PI.toFloat() else 0f
                }
                else -> if (at("Head").x > at("foot_l").x) PI.toFloat() else 0f
            })
            val world = moment.world.map { Mat4.mul(turn, it) }
            val delta = poser.names.indices.map { i ->
                val before = Mat4.mul(if (poser.parents[i] < 0) poser.armature else world[poser.parents[i]], poser.restScaled(i, scales))
                Mat4.mul(Mat4.transpose(Mat4.rotationPart(before)), Mat4.rotationPart(world[i]))
            }
            return HeldPose(HumanPoser.Result(poser.locals(delta, scales), world, delta), Mat4.transformPoint(turn, hold))
        }
    }
}
