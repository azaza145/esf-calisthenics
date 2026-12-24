package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.BodyShape
import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.training.ExerciseLibrary
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V19BodyTest {
    private val year = 2026
    private val athlete = Athlete(
        "a", "Test", tier = Tier.INTERMEDIATE, verified = true,
        assessment = AssessmentEngine.evaluate(AssessmentTest.entries.associateWith { it.anchors[2] }, 0),
    )

    /** [age] counts from this year, because workouts use the real clock. */
    private fun with(age: Int? = null, cm: Int? = null, kg: Double? = null, tested: Double? = kg, low: Boolean? = null) =
        athlete.copy(body = BodyProfile(age?.let { currentYear() - it }, cm, kg, testedWeightKg = tested, lowImpact = low))

    private fun circuit(a: Athlete, mode: CircuitMode = CircuitMode.HYBRID) = GenerateCircuitUseCase()(a, a.tier, mode)
    private fun Circuit.ids() = blocks.flatMap { b -> b.items.map { it.exercise.id } }
    private fun Circuit.target(id: String) = blocks.flatMap { it.items }.first { it.exercise.id == id }.target

    @Test fun years_are_read_from_the_clock() {
        assertEquals(1970, yearOf(0))
        assertEquals(1969, yearOf(-1))
        assertEquals(2024, yearOf(1_709_164_800_000)) // 29 February 2024
        assertEquals(2026, yearOf(1_798_675_200_000)) // 31 December 2026
        assertEquals(2027, yearOf(1_798_761_600_000)) // 1 January 2027
    }

    @Test fun nothing_changes_without_body_data() {
        assertEquals(BodyShape.NEUTRAL, AvatarEngine.forAthlete(athlete).shape)
        assertEquals(BodyFit.NONE, BodyFit.of(athlete))
        CircuitMode.entries.forEach { m ->
            assertEquals(CircuitGenerator.generate(athlete.tier, m, athlete.assessment, athlete.tier), circuit(athlete, m))
        }
    }

    @Test fun weight_shapes_the_body_and_strength_decides_how() {
        fun shape(kg: Double, muscle: Float = 0.5f, age: Int = 25) = BodyShape.of(BodyProfile(year - age, 180, kg), muscle, year)
        assertEquals(0f, shape(74.0).heavy, 0f)
        assertEquals(0f, shape(74.0).light, 0f)
        assertTrue(shape(110.0).heavy > shape(90.0).heavy && shape(90.0).heavy > 0f)
        assertTrue(shape(55.0).light > 0f)
        assertTrue("strong athletes carry it as muscle", shape(100.0, 1f).heavy < shape(100.0, 0.1f).heavy)
        assertTrue(shape(100.0, 1f).soft < shape(100.0, 0.1f).soft)
        assertEquals("growing bodies change half as much", shape(100.0, age = 25).heavy / 2, shape(100.0, age = 15).heavy, 1e-4f)
        BodyProfile.WEIGHTS_KG.forEach { kg -> shape(kg.toDouble()).weights().forEach { assertTrue(it in 0f..1f) } }
    }

    @Test fun age_and_height_show() {
        fun shape(age: Int, cm: Int = 175) = BodyShape.of(BodyProfile(year - age, cm, null), 0.5f, year)
        assertEquals(0f, shape(20).old, 0f)
        assertTrue(shape(70).old > shape(45).old && shape(70).grey > shape(45).grey)
        assertEquals(1f, shape(30).height, 1e-4f)
        assertTrue(shape(30, 195).height > shape(30, 160).height)
        assertEquals(BodyShape.NEUTRAL, BodyShape.of(BodyProfile(1950, 190, 120.0, onAthlete = false), 0.5f, year))
    }

    @Test fun bodies_without_morphs_get_thicker_bones() {
        val base = AvatarEngine.forAthlete(athlete)
        val heavy = AvatarEngine.forAthlete(with(30, 170, 110.0))
        assertEquals(base.signature, heavy.signature)
        assertTrue(HumanPoser.bodyScales(heavy).getValue("spine_01").first > HumanPoser.bodyScales(base).getValue("spine_01").first)
        assertEquals(HumanPoser.bodyScales(base), HumanPoser.bodyScales(heavy, morphed = true))
        assertTrue(AvatarRig.torso(heavy).absHalf.x > AvatarRig.torso(base).absHalf.x)
        assertTrue(heavy.visibleAbs < base.visibleAbs)
    }

    @Test fun joint_friendly_circuits_never_jump() {
        Tier.entries.forEach { t ->
            CircuitMode.entries.forEach { m ->
                val a = with(low = true).copy(tier = t)
                val c = circuit(a, m)
                assertTrue("$t $m ${c.ids()}", c.ids().none(BodyFit::jumps))
                assertTrue("$t $m repeats ${c.ids()}", c.blocks.all { b -> b.items.map { it.exercise.id }.let { it.size == it.toSet().size } })
                val usual = circuit(athlete.copy(tier = t), m)
                assertEquals("$t $m", if (usual.ids().any(BodyFit::jumps)) usual.rating - CircuitGenerator.LOW_IMPACT_RATING else usual.rating, c.rating)
            }
            Focus.entries.filter { it != Focus.FREESTYLE }.forEach { f ->
                (0L..3L).forEach { week ->
                    val ids = FocusTraining.plan(with(low = true).copy(tier = t), f, week * 7 * 86_400_000L).workout.ids()
                    assertTrue("$t $f week $week $ids", ids.isNotEmpty() && ids.none(BodyFit::jumps))
                }
            }
        }
        assertEquals("Step-back burpees", DailyQuest.title(with(low = true), QuestMove.BURPEES))
        assertEquals("Burpees", DailyQuest.title(athlete, QuestMove.BURPEES))
    }

    @Test fun every_replacement_exists_and_does_not_jump() {
        ExerciseLibrary.all.forEach { x -> BodyFit.withoutJump(x)?.let { assertFalse(it.id, BodyFit.jumps(it.id)) } }
    }

    @Test fun the_app_suggests_and_the_athlete_decides() {
        assertTrue(BodyFit.lowImpact(with(62)))
        assertTrue(BodyFit.lowImpact(with(30, 170, 95.0)))
        assertFalse(BodyFit.lowImpact(with(30, 170, 70.0)))
        assertFalse("tested at a high level", BodyFit.lowImpact(with(62).copy(tier = Tier.ADVANCED)))
        assertFalse(BodyFit.lowImpact(with(62, low = false)))
        assertTrue(BodyFit.lowImpact(with(25, low = true)))
    }

    @Test fun weight_change_moves_the_targets_the_right_way() {
        val same = circuit(with(kg = 70.0), CircuitMode.ENDURANCE).target("pullup")
        assertTrue(circuit(with(kg = 77.0, tested = 70.0), CircuitMode.ENDURANCE).target("pullup") < same)
        assertTrue(circuit(with(kg = 66.0, tested = 70.0), CircuitMode.ENDURANCE).target("pullup") > same)
        assertEquals("a normal day's change", same, circuit(with(kg = 71.0, tested = 70.0), CircuitMode.ENDURANCE).target("pullup"))
        assertEquals(1.0, BodyFit.repsFactor(10.0, 1.0), 1e-9)
        // 10 reps at 70 kg = a maximum of 93.3 kg, which is 7.5 reps at 74.7 kg.
        assertEquals(0.75, BodyFit.repsFactor(10.0, 70.0 / 74.667), 0.01)
        assertEquals(0.6, BodyFit.repsFactor(5.0, 0.5), 0.0)
    }

    @Test fun older_athletes_rest_longer_and_train_balance() {
        val young = circuit(with(25), CircuitMode.STRENGTH); val fifty = circuit(with(52), CircuitMode.STRENGTH); val old = circuit(with(70), CircuitMode.STRENGTH)
        assertTrue(young.blocks[0].restSeconds < fifty.blocks[0].restSeconds && fifty.blocks[0].restSeconds < old.blocks[0].restSeconds)
        assertEquals("Balance", old.blocks.last().name)
        assertTrue(young.blocks.none { it.name == "Balance" })
        assertEquals(3, Gates.gate(with(70), Tier.INTERMEDIATE, 0).circuit.blocks.size)
        assertEquals(0, BodyFit.of(with(70)).restSeconds(0))
    }

    @Test fun targets_grow_more_slowly_for_the_youngest_and_oldest() {
        val key = CircuitGenerator.sessionKey(Tier.INTERMEDIATE, CircuitMode.ENDURANCE)
        fun after6(a: Athlete) = circuit(a.copy(sessionsByCircuit = mapOf(key to 6)), CircuitMode.ENDURANCE).target("pushup")
        assertTrue(after6(with(15)) < after6(with(30)))
        assertEquals(after6(with(15)), after6(with(70)))
    }

    @Test fun tips_use_the_athletes_numbers_and_units() {
        val a = with(30, 180, 75.0)
        assertEquals("About 48 kg per rep, hands about 50 cm apart", BodyFit.tip("pushup", a))
        assertEquals("Bar about 100 cm high", BodyFit.tip("australian_row", a))
        assertEquals("About 106 lb per rep, hands about 19 in apart", BodyFit.tip("pushup", a.copy(body = a.body!!.copy(imperial = true))))
        assertNull(BodyFit.tip("pushup", athlete))
        assertNull(BodyFit.tip("dead_bug", a))
    }

    @Test fun every_change_is_explained() {
        assertTrue(BodyFit.of(with(30, 175, 70.0)).notes.isEmpty())
        val n = BodyFit.of(with(70, 170, 95.0, tested = 85.0)).notes
        assertEquals(n.toString(), 5, n.size)
        assertTrue(BodyFit.of(with(70, 170, 95.0, tested = 85.0)).load(Domain.PULL) < 1.0)
    }
}
