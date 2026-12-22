package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.AssessmentTest.*
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentEngineTest {
    private fun eval(vararg pairs: Pair<AssessmentTest, Number>) =
        AssessmentEngine.evaluate(pairs.associate { it.first to it.second.toDouble() }, 0L)

    @Test fun `scores interpolate between anchors`() {
        assertEquals(0.0, AssessmentEngine.scoreTest(PULL_UPS, 0.0), 1e-9)
        assertEquals(25.0, AssessmentEngine.scoreTest(PULL_UPS, 5.0), 1e-9)
        assertEquals(37.5, AssessmentEngine.scoreTest(PULL_UPS, 8.5), 1e-9)
        assertEquals(100.0, AssessmentEngine.scoreTest(PULL_UPS, 45.0), 1e-9)
    }

    @Test fun `rawForScore inverts scoreTest`() {
        for (t in AssessmentTest.entries) for (s in listOf(0.0, 10.0, 49.0, 77.0, 100.0)) {
            assertEquals(s, AssessmentEngine.scoreTest(t, AssessmentEngine.rawForScore(t, s)), 1e-6)
        }
    }

    @Test fun `typical athletes land in the expected tier`() {
        val beginner = eval(PULL_UPS to 2, DIPS to 5, PUSH_UPS to 12, PISTOL_SQUATS to 0, L_SIT to 3, HOLLOW_HOLD to 20, BURPEES_3MIN to 25)
        val intermediate = eval(PULL_UPS to 10, DIPS to 15, PUSH_UPS to 35, PISTOL_SQUATS to 4, L_SIT to 12, HOLLOW_HOLD to 45, BURPEES_3MIN to 45)
        val advanced = eval(PULL_UPS to 18, DIPS to 30, PUSH_UPS to 50, PISTOL_SQUATS to 10, L_SIT to 25, HOLLOW_HOLD to 80, BURPEES_3MIN to 62)
        val legend = eval(PULL_UPS to 30, DIPS to 50, PUSH_UPS to 80, PISTOL_SQUATS to 18, L_SIT to 55, HOLLOW_HOLD to 140, BURPEES_3MIN to 85)
        assertEquals(Tier.BEGINNER, beginner.tier)
        assertEquals(Tier.INTERMEDIATE, intermediate.tier)
        assertEquals(Tier.ADVANCED, advanced.tier)
        assertEquals(Tier.LEGEND, legend.tier)
        assertTrue(beginner.initialRating < intermediate.initialRating)
        assertTrue(legend.initialRating >= 1620)
    }

    @Test fun `balance floor stops a lopsided athlete from being Legend`() {
        // Monster upper body, no legs at all.
        val r = eval(PULL_UPS to 40, DIPS to 60, PUSH_UPS to 100, PISTOL_SQUATS to 0, L_SIT to 70, HOLLOW_HOLD to 160, BURPEES_3MIN to 95)
        assertEquals(Tier.LEGEND, r.compositeTier)
        assertTrue(r.tier < Tier.LEGEND)
        assertEquals(Domain.LEGS, r.weakDomains.first())
    }
}
