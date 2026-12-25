package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Draft
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.SessionRun
import com.esf.calisthenics.core.model.SignupDraft
import com.esf.calisthenics.core.model.VerificationDraft
import com.esf.calisthenics.core.model.VerifiedTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun `a workout under way survives a restart`() = runTest {
        val dir = Files.createTempDirectory("esf").toFile()
        val assessment = AssessmentEngine.evaluate(AssessmentTest.entries.associateWith { 10.0 }, 0)
        val athlete = Athlete("1", "Anwar", assessment = assessment, rating = 1000)
        val circuit = GenerateCircuitUseCase()(athlete, athlete.tier, CircuitMode.STRENGTH)
        val run = SessionRun(startedAt = 1_000, blockStartedAt = mapOf(0 to 2_000L), logs = mapOf(0 to listOf(listOf(8, 12))), draft = listOf(9, 12), countBy = "CAMERA", restUntil = 90_000, measured = mapOf(1 to "Camera verified"), measuredLogs = mapOf(0 to mapOf(0 to mapOf(0 to "Pocket motion"))))
        val session = OpenSession(circuit, run, rpe = 7)
        FileSessionStore(dir).save(session)
        assertEquals(session, FileSessionStore(dir).load())
        FileSessionStore(dir).clear()
        assertNull(FileSessionStore(dir).load())
    }

    @Test fun `only a recent workout that was not saved yet goes on`() {
        val assessment = AssessmentEngine.evaluate(AssessmentTest.entries.associateWith { 10.0 }, 0)
        val athlete = Athlete("1", "Anwar", assessment = assessment, rating = 1000)
        val session = OpenSession(GenerateCircuitUseCase()(athlete, athlete.tier, CircuitMode.STRENGTH), SessionRun(startedAt = 10_000))
        assertTrue(session.resumable(now = 20_000, lastWorkoutAt = null))
        assertTrue(session.resumable(now = 20_000, lastWorkoutAt = 9_000))
        assertFalse("already saved", session.resumable(now = 20_000, lastWorkoutAt = 15_000))
        assertFalse("yesterday's", session.resumable(now = 10_000 + OpenSession.KEEP_MS + 1, lastWorkoutAt = null))
    }

    @Test fun `registration and verification under way survive a restart`() = runTest {
        val dir = Files.createTempDirectory("esf").toFile()
        assertEquals(Draft(), FileDraftStore(dir).current())
        val signup = SignupDraft("Kai", AvatarPrefs(skin = 3, anime = false), testing = true, step = 3, values = mapOf(AssessmentTest.PULL_UPS to 8))
        val verification = VerificationDraft(1_000, listOf(VerifiedTest(AssessmentTest.entries.first(), 8.0, "TAP", listOf("REST_SKIPPED"))), 90_000)
        FileDraftStore(dir).update { it.copy(signup = signup) }
        FileDraftStore(dir).update { it.copy(verification = verification) }
        assertEquals(Draft(signup, verification), FileDraftStore(dir).current())
        FileDraftStore(dir).update { Draft() }
        assertEquals(Draft(), FileDraftStore(dir).current())
        assertFalse(java.io.File(dir, "draft.json").exists())
    }

    @Test fun `only recent live tests in the right order go on`() {
        fun draft(vararg t: AssessmentTest) = VerificationDraft(10_000, t.map { VerifiedTest(it, 5.0, "TAP") }, 20_000)
        val all = AssessmentTest.entries
        assertTrue(draft(all[0], all[1]).resumable(20_000))
        assertFalse("nothing done", draft().resumable(20_000))
        assertFalse("wrong order", draft(all[1]).resumable(20_000))
        assertFalse("all done", draft(*all.toTypedArray()).resumable(20_000))
        assertFalse("yesterday's", draft(all[0]).resumable(10_000 + OpenSession.KEEP_MS + 1))
    }
}
