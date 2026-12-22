package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class FileRepositoriesTest {
    @Test fun `athlete survives a restart`() = runTest {
        val dir = Files.createTempDirectory("esf").toFile()
        val repo = FileAthleteRepository(dir)
        assertNull(repo.current())
        val assessment = AssessmentEngine.evaluate(AssessmentTest.entries.associateWith { 10.0 }, 0)
        repo.save(Athlete("1", "Anwar", assessment = assessment, rating = 1234))
        val reopened = FileAthleteRepository(dir)
        assertEquals(1234, reopened.athlete.first()!!.rating)
        assertEquals(assessment, reopened.current()!!.assessment)
    }

    @Test fun `v1 athlete file without the new fields still loads`() = runTest {
        val dir = Files.createTempDirectory("esf").toFile()
        java.io.File(dir, "athlete.json").writeText(
            """{"id":"1","name":"Old","tier":"INTERMEDIATE","rating":1192,"peakRating":1195,"totalXp":236,""" +
                """"workouts":[{"id":"w","circuitName":"Intermediate Hybrid","tier":"INTERMEDIATE","mode":"HYBRID",""" +
                """"completion":1.0,"xpGained":236,"ratingBefore":1192,"ratingAfter":1195,"atMillis":1}]}""",
        )
        val a = FileAthleteRepository(dir).current()!!
        assertEquals(1192, a.rating)
        assertEquals(false, a.verified)
        assertEquals(1.0, a.workouts.single().effective, 1e-9)
        assertEquals(emptyList<Any>(), a.events)
    }

    @Test fun `rivals are seeded once`() = runTest {
        val dir = Files.createTempDirectory("esf").toFile()
        val first = FileRivalRepository(dir).current()
        assertEquals(40, first.size)
        assertEquals(first, FileRivalRepository(dir).rivals.first())
    }
}
