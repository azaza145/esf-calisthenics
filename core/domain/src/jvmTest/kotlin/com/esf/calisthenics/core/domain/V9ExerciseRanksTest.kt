package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.ranks.ExerciseRanks
import com.esf.calisthenics.core.model.AssessmentTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V9ExerciseRanksTest {
    @Test fun targetsRiseStrictly() {
        AssessmentTest.entries.forEach { t ->
            val tg = ExerciseRanks.targets(t)
            assertEquals(5, tg.size)
            tg.zipWithNext().forEach { (a, b) -> assertTrue("${t.name} $tg", b > a) }
        }
    }

    @Test fun pullUpRanks() {
        val t = AssessmentTest.PULL_UPS
        assertEquals(listOf(3.0, 5.0, 12.0, 20.0, 30.0), ExerciseRanks.targets(t))
        assertEquals(0, ExerciseRanks.rankFor(t, null))
        assertEquals(0, ExerciseRanks.rankFor(t, 2.0))
        assertEquals(3, ExerciseRanks.rankFor(t, 12.0))
        assertEquals(5, ExerciseRanks.rankFor(t, 41.0))
        assertEquals("III", ExerciseRanks.roman(3))
    }
}
