package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.domain.records.LadderLevel
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.skills.MasteryGrade
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillMastery
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.ClaimSkillUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.LogSkillAttemptUseCase
import com.esf.calisthenics.core.domain.usecase.RecordAttemptUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyLevelUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.EventStatus
import com.esf.calisthenics.core.model.PerformanceSource
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V3RecordsTest {
    private var now = 20_000 * 86_400_000L
    private val clock = Clock { now }

    // --- dataset ---------------------------------------------------------------------------

    @Test fun `dataset has the researched records with sources`() {
        assertEquals("2026-12-16", WorldRecords.DATASET_AS_OF)
        assertEquals(90.0, WorldRecords.byId("pullups_1min").value, 0.0)
        assertEquals(34_727.0, WorldRecords.byId("plank").value, 0.0)
        assertEquals(62.0, WorldRecords.byId("front_lever").value, 0.0)
        assertTrue(WorldRecords.byId("lsit").official)
        assertFalse(WorldRecords.byId("dips_consecutive").official)
        assertEquals(14, WorldRecords.all.count { it.official })
        assertEquals(10, WorldRecords.all.count { !it.official })
        assertEquals(WorldRecords.all.size, WorldRecords.all.map { it.id }.toSet().size)
        assertTrue(WorldRecords.all.all { it.sourceUrl.startsWith("https://") })
        assertEquals("🇯🇵", WorldRecords.byId("pullups_1min").flag) // JP
        assertTrue(WorldRecords.byId("pullups_1min").liveAttempt)
        assertFalse(WorldRecords.byId("pullups_1h").liveAttempt)
    }

    // --- ladder ----------------------------------------------------------------------------

    @Test fun `ladder levels by percent of world record`() {
        assertEquals(LadderLevel.ROOKIE, LadderLevel.of(9.99))
        assertEquals(LadderLevel.STREET, LadderLevel.of(10.0))
        assertEquals(LadderLevel.CITY, LadderLevel.of(25.0))
        assertEquals(LadderLevel.NATIONAL, LadderLevel.of(59.9))
        assertEquals(LadderLevel.CONTINENTAL, LadderLevel.of(60.0))
        assertEquals(LadderLevel.WORLD_CLASS, LadderLevel.of(99.9))
        assertEquals(LadderLevel.WORLD_RECORD, LadderLevel.of(100.0))
    }

    @Test fun `percent and reps to the next level`() {
        assertEquals(33.333, Ladder.percent(30.0, 90.0), 1e-3)
        // 30/90 pull-ups = City; National needs 40% of 90 = 36 → +6
        assertEquals(LadderLevel.NATIONAL to 6, Ladder.toNextLevel(30.0, 90.0))
        // 62 s front lever = WR: nothing above
        assertNull(Ladder.toNextLevel(62.0, 62.0))
    }

    @Test fun `record attempts build personal bests, progression and planet score`() = runTest {
        val repo = FakeAthletes()
        repo.save(Athlete("me", "Me"))
        val attempt = RecordAttemptUseCase(repo, clock)
        val first = attempt("pullups_1min", 20.0, 60, false)
        assertTrue(first.newBest); assertEquals(LadderLevel.STREET, first.levelAfter)
        now += 1000
        val worse = attempt("pullups_1min", 15.0, 60, false)
        assertFalse(worse.newBest); assertEquals(20.0, worse.previousBest)
        now += 1000
        val better = attempt("pullups_1min", 36.0, 60, false)
        assertEquals(LadderLevel.STREET, better.levelBefore); assertEquals(LadderLevel.NATIONAL, better.levelAfter)
        val pb = Ladder.personalBests(repo.current()!!).getValue("pullups_1min")
        assertEquals(36.0, pb.value, 0.0)
        assertEquals(listOf(20.0, 36.0), pb.progression.map { it.value })
        assertEquals(3, pb.attempts)
        // Long formats are self-reported
        attempt("pullups_1h", 128.0, 3600, false)
        val a = repo.current()!!
        assertTrue(a.performances.first { it.recordId == "pullups_1h" }.selfReported)
        // planet score = mean(36/90 = 40%, 128/1280 = 10%) = 25
        assertEquals(25.0, Ladder.planetScore(a)!!, 1e-9)
        assertEquals("pullups_1min", Ladder.rows(a, officialOnly = true).first().record.id)
        assertTrue(Ladder.rows(a, officialOnly = false).none { it.record.official })
    }

    @Test fun `verification and workouts feed the records they match`() = runTest {
        val repo = FakeAthletes()
        repo.save(Athlete("me", "Me", tier = Tier.INTERMEDIATE))
        val raws = AssessmentTest.entries.associateWith { 10.0 } + (AssessmentTest.PULL_UPS to 21.0) + (AssessmentTest.L_SIT to 30.0)
        VerifyLevelUseCase(repo, clock)(raws)
        var a = repo.current()!!
        val bests = Ladder.personalBests(a)
        assertEquals(21.0, bests.getValue("pullups_consecutive").value, 0.0)
        assertEquals(30.0, bests.getValue("lsit").value, 0.0)
        assertEquals(10.0, bests.getValue("dips_consecutive").value, 0.0)
        assertEquals(1, a.verifications.size)
        assertTrue(a.performances.all { it.source == PerformanceSource.VERIFICATION })

        val c = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.STRENGTH, a.assessment)
        val blocks = c.blocks.mapIndexed { i, b ->
            BlockResult(
                i, b.items.map { it.target * b.rounds }, b.items.map { it.target * b.rounds }, null,
                bestRounds = b.items.map { if (it.exercise.id == "pullup") 25 else it.target },
            )
        }
        now += 3_600_000
        CompleteWorkoutUseCase(repo, clock)(c, blocks, SessionScoring.estimatedSeconds(c))
        a = repo.current()!!
        assertTrue(a.workouts.first().items.isNotEmpty())
        assertEquals(25.0, Ladder.personalBests(a).getValue("pullups_consecutive").value, 0.0)
    }

    // --- skill mastery -----------------------------------------------------------------------

    @Test fun `mastery thresholds follow target multiples then the world record`() {
        val fl = SkillCatalog.byId("front_lever") // target 5 s, record 62 s
        assertEquals(
            listOf(MasteryGrade.UNLOCKED to 5, MasteryGrade.BRONZE to 10, MasteryGrade.SILVER to 20, MasteryGrade.GOLD to 30,
                MasteryGrade.WORLD_CLASS to 47, MasteryGrade.LEGENDARY to 62),
            SkillMastery.thresholds(fl),
        )
        assertEquals(MasteryGrade.NONE, SkillMastery.gradeFor(fl, false, 100))
        assertEquals(MasteryGrade.UNLOCKED, SkillMastery.gradeFor(fl, true, 9))
        assertEquals(MasteryGrade.SILVER, SkillMastery.gradeFor(fl, true, 29))
        assertEquals(MasteryGrade.WORLD_CLASS, SkillMastery.gradeFor(fl, true, 47))
        assertEquals(MasteryGrade.LEGENDARY, SkillMastery.gradeFor(fl, true, 62))
        // A skill with no record tops out at Gold
        assertEquals(4, SkillMastery.thresholds(SkillCatalog.byId("crow")).size)
        assertEquals(MasteryGrade.GOLD, SkillMastery.gradeFor(SkillCatalog.byId("crow"), true, 10_000))
        assertEquals(100 + 250 + 500, SkillMastery.xpBetween(MasteryGrade.UNLOCKED, MasteryGrade.GOLD))
    }

    @Test fun `skill attempts grade up once and pay XP once`() = runTest {
        val repo = FakeAthletes()
        repo.save(Athlete("me", "Me", tier = Tier.ADVANCED, unlockedSkills = listOf(SkillUnlock("front_lever", 5, null, 0))))
        val log = LogSkillAttemptUseCase(repo, clock)
        val up = log("front_lever", 21)
        assertEquals(MasteryGrade.UNLOCKED, up.gradeBefore)
        assertEquals(MasteryGrade.SILVER, up.gradeAfter)
        assertEquals(100 + 250, up.xp)
        assertEquals(0, log("front_lever", 22).xp) // same grade, no XP
        val a = repo.current()!!
        assertEquals(350L, a.totalXp)
        // the hold also counts on the front-lever world record ladder
        assertEquals(22.0, Ladder.personalBests(a).getValue("front_lever").value, 0.0)
    }

    @Test fun `claiming a skill with a big hold pays the grades it reached`() = runTest {
        val repo = FakeAthletes()
        repo.save(Athlete("me", "Me", tier = Tier.BEGINNER))
        val r = ClaimSkillUseCase(repo, clock)("crow", 30, null) // target 15 → Bronze
        assertTrue(r is com.esf.calisthenics.core.domain.skills.SkillEngine.ClaimResult.Success)
        assertEquals(200 + 100, (r as com.esf.calisthenics.core.domain.skills.SkillEngine.ClaimResult.Success).xp)
        assertEquals(MasteryGrade.BRONZE.ordinal, repo.current()!!.skillGrades["crow"])
    }

    // --- avatar --------------------------------------------------------------------------------

    @Test fun `avatar body follows domain scores`() {
        val weak = AvatarEngine.body(Domain.entries.associateWith { 0.0 })
        assertEquals(0.8f, weak.shoulders, 1e-6f); assertEquals(0f, weak.vTaper, 1e-6f); assertEquals(0.8f, weak.legs, 1e-6f)
        val strong = AvatarEngine.body(mapOf(Domain.PUSH to 100.0, Domain.PULL to 100.0, Domain.LEGS to 50.0, Domain.CORE to 80.0, Domain.ENDURANCE to 20.0))
        assertEquals(1.3f, strong.shoulders, 1e-6f)
        assertEquals(1f, strong.vTaper, 1e-6f)
        assertEquals(1.3f, strong.arms, 1e-6f)
        assertEquals(1.05f, strong.legs, 1e-6f)
        assertEquals(0.8f, strong.abs, 1e-6f)
        assertEquals(0.2f, strong.lean, 1e-6f)
    }

    @Test fun `avatar is unique per athlete and changes with skills and titles`() {
        val a = Athlete("athlete-a", "A", tier = Tier.ADVANCED)
        val b = Athlete("athlete-b", "B", tier = Tier.ADVANCED)
        assertNotEquals(AvatarEngine.forAthlete(a).prefs, AvatarEngine.forAthlete(b).prefs)
        assertEquals(AvatarEngine.forAthlete(a), AvatarEngine.forAthlete(a)) // deterministic
        val before = AvatarEngine.forAthlete(a)
        assertEquals(AvatarPose.STANDING, before.pose)
        val withSkill = a.copy(unlockedSkills = listOf(SkillUnlock("front_lever", 5, null, 0)), badges = listOf("Champion – Hold Wars week 51"))
        val after = AvatarEngine.forAthlete(withSkill)
        assertEquals(AvatarPose.FRONT_LEVER, after.pose)
        assertEquals(1, after.crowns)
        assertEquals(listOf("front_lever"), after.emblems)
        assertNotEquals(before.signature, after.signature)
        // A muscle-up at Gold outranks a front lever that is only Unlocked
        val gold = withSkill.copy(
            unlockedSkills = withSkill.unlockedSkills + SkillUnlock("muscle_up", 6, null, 0),
        )
        assertEquals(AvatarPose.MUSCLE_UP, AvatarEngine.forAthlete(gold).pose)
        assertEquals(0, AvatarEngine.forAthlete(a.copy(events = emptyList())).medals)
        assertTrue(EventStatus.RUNNER_UP.name.isNotEmpty())
    }
}
