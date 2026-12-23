package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EloAndXpTest {
    @Test fun `equal ratings expect a draw and move 20 points on a win`() {
        assertEquals(0.5, EloEngine.expectedScore(1500, 1500), 1e-9)
        assertEquals(1510, EloEngine.newRating(1500, 1500, 1.0, 20))
        assertEquals(1490, EloEngine.newRating(1500, 1500, 0.0, 20))
    }

    @Test fun `400 points gap expects about 91 percent`() {
        assertEquals(0.909, EloEngine.expectedScore(1600, 1200), 1e-3)
    }

    @Test fun `upset gains more than expected win`() {
        val underdog = EloEngine.newRating(1200, 1600, 1.0, 20) - 1200
        val favourite = EloEngine.newRating(1600, 1200, 1.0, 20) - 1600
        assertEquals(18, underdog)
        assertEquals(2, favourite)
    }

    @Test fun `k factor is provisional then settles`() {
        assertEquals(40, EloEngine.kFactor(1200, 5))
        assertEquals(20, EloEngine.kFactor(1200, 30))
        assertEquals(10, EloEngine.kFactor(2450, 100))
    }

    @Test fun `workout score maps completion to loss draw win`() {
        assertEquals(0.0, EloEngine.workoutScore(0.4), 1e-9)
        assertEquals(0.5, EloEngine.workoutScore(1.0), 1e-9)
        assertEquals(1.0, EloEngine.workoutScore(1.6), 1e-9)
    }

    @Test fun `a workout done in full never lowers the rating`() {
        // Strong athlete on an easier circuit: the draw alone would cost 11 points.
        assertEquals(1709, EloEngine.newRating(1720, 40, 1500, EloEngine.workoutScore(1.0)))
        assertEquals(1720, EloEngine.workoutRating(1720, 40, 1500, completion = 1.0, effective = 1.0))
        // Done in full but over the planned time.
        assertEquals(1500, EloEngine.workoutRating(1500, 40, 1500, completion = 1.0, effective = 0.8))
    }

    @Test fun `an unfinished workout can still lower the rating and a hard one still raises it`() {
        assertTrue(EloEngine.workoutRating(1720, 40, 1500, completion = 0.9, effective = 0.9) < 1720)
        assertEquals(1210, EloEngine.workoutRating(1200, 40, 1200, completion = 1.5, effective = 1.5))
        assertTrue(EloEngine.workoutRating(1200, 40, 1500, completion = 1.0, effective = 1.0) > 1200)
    }

    @Test fun `titles`() {
        assertEquals(EloTitle.ROOKIE, EloTitle.of(950))
        assertEquals(EloTitle.MASTER, EloTitle.of(1850))
        assertEquals(EloTitle.GRANDMASTER, EloTitle.of(2300))
    }

    @Test fun `xp for a full hybrid with streak`() {
        val circuit = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.HYBRID, null)
        assertEquals(180, circuit.baseXp)
        val xp = XpEngine.workoutXp(circuit, 1.0, streakDays = 4, isPersonalRecord = true)
        assertEquals(180, xp.performance)
        assertEquals(45, xp.completionBonus)
        assertEquals(45, xp.streakBonus) // 20% of 225
        assertEquals(320, xp.total)
    }

    @Test fun `level curve`() {
        assertEquals(1, XpEngine.progress(0).level)
        assertEquals(2, XpEngine.progress(100).level)
        assertEquals(2340, XpEngine.totalXpForLevel(10))
        assertEquals(10, XpEngine.progress(2340).level)
    }
}
