package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.PictoProp
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.skills.SkillPictograms.bar
import com.esf.calisthenics.core.domain.skills.SkillPictograms.figure
import com.esf.calisthenics.core.domain.skills.SkillPictograms.floor
import com.esf.calisthenics.core.domain.skills.SkillPictograms.p
import com.esf.calisthenics.core.model.AssessmentTest

/** Start and end position of each test, for the looping demo before it. Both share one limb layout. */
object ChallengePictograms {
    data class Demo(val start: Pictogram, val end: Pictogram)

    val demos: Map<AssessmentTest, Demo> = mapOf(
        AssessmentTest.PUSH_UPS to Demo(
            figure(p(24, 60), p(35, 65), p(62, 74), listOf(listOf(p(37, 78), p(38, 90))), listOf(listOf(p(92, 87))), listOf(floor())),
            figure(p(22, 80), p(34, 83), p(62, 85), listOf(listOf(p(47, 78), p(38, 90))), listOf(listOf(p(92, 88))), listOf(floor())),
        ),
        AssessmentTest.PULL_UPS to Demo(
            figure(p(56, 26), p(48, 32), p(50, 60), listOf(listOf(p(48, 21), p(48, 10))), listOf(listOf(p(51, 76), p(50, 92))), listOf(bar(10, 28, 72))),
            figure(p(56, 5), p(48, 16), p(50, 44), listOf(listOf(p(36, 20), p(48, 10))), listOf(listOf(p(51, 60), p(50, 76))), listOf(bar(10, 28, 72))),
        ),
        AssessmentTest.DIPS to Demo(
            figure(p(54, 18), p(50, 30), p(50, 58), listOf(listOf(p(50, 41), p(50, 52))), listOf(listOf(p(44, 72), p(52, 82))), listOf(bar(52, 30, 70))),
            figure(p(60, 36), p(54, 46), p(50, 72), listOf(listOf(p(38, 42), p(50, 52))), listOf(listOf(p(44, 86), p(52, 94))), listOf(bar(52, 30, 70))),
        ),
        AssessmentTest.PISTOL_SQUATS to Demo(
            figure(p(50, 10), p(50, 22), p(50, 50), listOf(listOf(p(72, 34))), listOf(listOf(p(50, 70), p(50, 90)), listOf(p(62, 62), p(70, 72))), listOf(floor())),
            figure(p(58, 37), p(50, 48), p(38, 72), listOf(listOf(p(78, 54))), listOf(listOf(p(56, 68), p(44, 90)), listOf(p(60, 78), p(84, 76))), listOf(floor())),
        ),
        AssessmentTest.L_SIT to Demo(
            figure(p(46, 42), p(45, 55), p(48, 82), listOf(listOf(p(44, 90))), listOf(listOf(p(66, 86), p(86, 90))), listOf(floor())),
            figure(p(46, 42), p(45, 55), p(48, 79), listOf(listOf(p(44, 90))), listOf(listOf(p(67, 78), p(86, 77))), listOf(floor())),
        ),
        AssessmentTest.HOLLOW_HOLD to Demo(
            figure(p(16, 85), p(27, 86), p(52, 86), listOf(listOf(p(4, 86))), listOf(listOf(p(72, 87), p(92, 87))), listOf(floor())),
            figure(p(18, 77), p(28, 80), p(52, 87), listOf(listOf(p(6, 70))), listOf(listOf(p(72, 82), p(90, 77))), listOf(floor())),
        ),
        AssessmentTest.BURPEES_3MIN to Demo(
            figure(p(50, 14), p(50, 26), p(50, 54), listOf(listOf(p(54, 4))), listOf(listOf(p(50, 72), p(50, 90))), listOf(floor())),
            figure(p(22, 82), p(32, 84), p(58, 86), listOf(listOf(p(38, 90))), listOf(listOf(p(76, 87), p(92, 88))), listOf(floor())),
        ),
    )

    fun demo(test: AssessmentTest): Demo = demos.getValue(test)

    /** In-between pose: limbs and head moved [t] (0..1) of the way from [a] to [b]. */
    fun lerp(a: Pictogram, b: Pictogram, t: Float): Pictogram {
        fun pt(x: PictoPoint, y: PictoPoint) = PictoPoint(x.x + (y.x - x.x) * t, x.y + (y.y - x.y) * t)
        return Pictogram(
            pt(a.head, b.head), a.headRadius,
            a.limbs.zip(b.limbs) { l, m -> PictoLimb(pt(l.a, m.a), pt(l.b, m.b), l.wa, l.wb) },
            a.props.zip(b.props) { l, m -> PictoProp(pt(l.a, m.a), pt(l.b, m.b), l.width) },
        )
    }

    /** Silhouette shown for a skill or other movement: the skill's own when it has one. */
    fun forSkill(id: String): Pictogram? = SkillPictograms.forSkill(id)
}
