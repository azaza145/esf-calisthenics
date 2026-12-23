package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseFilter
import com.esf.calisthenics.core.domain.training.ExerciseLibrary
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.LibraryUseCases
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Muscle
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V9LibraryTest {
    private val ex = { id: String -> ExerciseCatalog.find(id)!! }

    @Test fun catalogueIsLargeUniqueAndClassified() {
        val all = ExerciseCatalog.builtIn
        assertTrue(all.size >= 120)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { assertTrue("${it.id} has no muscles", it.muscles.isNotEmpty()) }
        Domain.entries.forEach { d -> assertTrue("few $d", all.count { it.domain == d } >= 10) }
        Tier.entries.forEach { t -> assertTrue("few $t", all.count { it.level == t } >= 10) }
    }

    @Test fun everyGeneratorMoveIsInTheCatalogue() {
        ExerciseLibrary.all.forEach { assertNotNull("missing ${it.id}", ExerciseCatalog.find(it.id)) }
    }

    @Test fun filtersCombine() {
        val bar = ExerciseCatalog.filter(ExerciseCatalog.builtIn, ExerciseFilter(domain = Domain.PULL, equipment = Equipment.BAR))
        assertTrue(bar.isNotEmpty() && bar.all { it.domain == Domain.PULL && it.equipment == Equipment.BAR })
        val q = ExerciseCatalog.filter(ExerciseCatalog.builtIn, ExerciseFilter(query = "planche"))
        assertTrue(q.any { it.id == "full_planche" })
        val skills = ExerciseCatalog.filter(ExerciseCatalog.builtIn, ExerciseFilter(skillsOnly = true, muscle = Muscle.BACK))
        assertTrue(skills.any { it.id == "front_lever" } && skills.all { it.skill })
    }

    @Test fun builderMakesAnUnratedCircuit() {
        val c = CircuitBuilder.build(
            "c1", "Pull day",
            listOf(
                BlockDraft("Main", BlockFormat.SETS, 4, 90, listOf(ex("pullup") to 8, ex("bar_dip") to 10)),
                BlockDraft("Empty", BlockFormat.CIRCUIT, 3, 30, emptyList()),
                BlockDraft("Finisher", BlockFormat.EMOM, 50, 99, listOf(ex("burpee") to 10)),
            ),
        )
        assertTrue(c.custom)
        assertEquals(2, c.blocks.size)
        assertEquals(CircuitBuilder.MAX_ROUNDS, c.blocks[1].rounds)
        assertEquals(0, c.blocks[1].restSeconds)
        assertEquals(CircuitMode.HYBRID, c.mode)
        assertEquals(Tier.INTERMEDIATE, c.tier)
        assertTrue(c.baseXp in 15..CircuitBuilder.MAX_XP)
        assertEquals(c.blocks.map { it.items.size }, CircuitBuilder.drafts(c).map { it.items.size })
    }

    @Test fun customCircuitGivesXpButNoElo() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "A", tier = Tier.INTERMEDIATE, rating = 1200, verified = true))
        val c = CircuitBuilder.build("c1", "Easy", listOf(BlockDraft("B", BlockFormat.SETS, 1, 0, listOf(ex("pushup") to 1))))
        val blocks = c.blocks.mapIndexed { i, b -> BlockResult(i, b.items.map { it.target * b.rounds }, b.items.map { it.target * b.rounds * 3 }, null, b.items.map { 3 }) }
        val out = CompleteWorkoutUseCase(athletes, Clock { 1_000_000L })(c, blocks, SessionScoring.estimatedSeconds(c))
        assertEquals(1200, out.ratingAfter)
        assertTrue(out.xp.total > 0)
        val a = athletes.current()!!
        assertEquals(0, a.ratedGames)
        assertTrue(a.workouts.first().custom)
        assertFalse(out.personalRecord)
        // Progress is still tracked per exercise.
        assertEquals(3, ExerciseProgress.stats(a, "pushup").best)
        assertEquals(listOf("pushup"), ExerciseProgress.trained(a).map { it.exerciseId })
    }

    @Test fun ownExercisesAndCircuitsAreSaved() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "A"))
        val lib = LibraryUseCases(athletes)
        val mine = Exercise("my_1", "  Tempo dip  ", Domain.PUSH, MeasureUnit.REPS, "3 s down", Equipment.DIP_BARS, Tier.INTERMEDIATE, listOf(Muscle.TRICEPS))
        lib.saveExercise(mine)
        var a = athletes.current()!!
        assertEquals("Tempo dip", a.customExercises.single().name)
        assertTrue(a.customExercises.single().custom)
        assertEquals("Tempo dip", ExerciseCatalog.find("my_1", a)?.name)
        assertEquals(ExerciseCatalog.builtIn.size + 1, ExerciseCatalog.all(a).size)
        val c = CircuitBuilder.build("c1", "Mine", listOf(BlockDraft(items = listOf(a.customExercises.single() to 8))))
        lib.saveCircuit(c); lib.saveCircuit(c.copy(name = "Renamed"))
        a = athletes.current()!!
        assertEquals(listOf("Renamed"), a.savedCircuits.map { it.name })
        lib.deleteCircuit("c1"); lib.deleteExercise("my_1")
        a = athletes.current()!!
        assertTrue(a.savedCircuits.isEmpty() && a.customExercises.isEmpty())
    }
}

class V9ProgressFromTestsTest {
    @Test fun assessmentCountsAsProgress() {
        val score = com.esf.calisthenics.core.model.TestScore(com.esf.calisthenics.core.model.AssessmentTest.PUSH_UPS, 36.0, 60.0)
        val result = com.esf.calisthenics.core.model.AssessmentResult(
            listOf(score), 60.0, 60.0, 60.0, Tier.ADVANCED, Tier.ADVANCED, emptyList(), emptyMap(), 1300, 0L,
        )
        val a = Athlete("1", "A", assessment = result)
        val s = ExerciseProgress.stats(a, "pushup")
        assertEquals(0, s.sessions)
        assertEquals(36, s.testBest)
        assertEquals(36, s.overallBest)
        assertEquals(null, ExerciseProgress.stats(a, "burpee").testBest)
    }
}
