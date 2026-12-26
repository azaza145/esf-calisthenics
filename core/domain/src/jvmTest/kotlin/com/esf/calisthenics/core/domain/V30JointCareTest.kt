package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.story.Gates
import com.esf.calisthenics.core.domain.story.QuestMove
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Focus
import com.esf.calisthenics.core.domain.training.FocusTraining
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.SoreArea.ELBOW
import com.esf.calisthenics.core.model.SoreArea.SHOULDER
import com.esf.calisthenics.core.model.SoreArea.WRIST
import com.esf.calisthenics.core.model.TestScore
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Training goes on around a sore wrist, elbow or shoulder. */
class V30JointCareTest {
    private val sores = listOf(setOf(WRIST), setOf(ELBOW), setOf(SHOULDER), setOf(WRIST, ELBOW), setOf(WRIST, SHOULDER), setOf(ELBOW, SHOULDER), setOf(WRIST, ELBOW, SHOULDER))
    private val gears = listOf(
        null, GearProfile(), GearProfile(setOf(Equipment.BAR)), GearProfile(setOf(Equipment.RINGS)), GearProfile(setOf(Equipment.PARALLETTES)),
        GearProfile(setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.RINGS, Equipment.WEIGHT), addWeight = true),
    )

    private fun athlete(sore: Set<SoreArea>, tier: Tier = Tier.INTERMEDIATE, gear: GearProfile? = null, noJumps: Boolean = false) = Athlete(
        "a", "Kai", tier = tier, gear = gear, rating = 1200, sore = sore.associateWith { 0L }, verified = true,
        body = if (noJumps) BodyProfile(lowImpact = true) else null,
        assessment = AssessmentResult(
            AssessmentTest.entries.map { TestScore(it, 20.0, 60.0) }, composite = 60.0, strengthScore = 60.0, enduranceScore = 60.0,
            tier = tier, compositeTier = tier, weakDomains = emptyList(), domainScores = emptyMap(), initialRating = 1200, takenAtMillis = 0,
        ),
    )

    private fun everyone(sore: Set<SoreArea>) = Tier.entries.flatMap { t -> gears.flatMap { g -> listOf(false, true).map { athlete(sore, t, g, it) } } }
    private fun moves(c: Circuit) = c.blocks.flatMap { it.items }
    private fun circuit(a: Athlete, m: CircuitMode) = GenerateCircuitUseCase()(a, a.tier, m)

    /** Every move spares the joints, can be done with the equipment, has no jump for those who avoid them, and comes once. */
    private fun check(label: String, a: Athlete, c: Circuit) {
        val care = JointCare.of(a)
        val ids = moves(c).map { it.exercise.id }
        moves(c).forEach { i ->
            assertTrue("$label ${i.exercise.id} in $ids", care.easy(i.exercise) && i.target > 0)
            assertTrue("$label ${i.exercise.id} needs equipment", GearFit.of(a).can(ExerciseCatalog.find(i.exercise.id)!!))
            // The freestyle ladder is made of jumps and turns, for everyone who chooses it.
            if (BodyFit.lowImpact(a) && SkillPaths.name(SkillPaths.FREESTYLE) != c.name && c.name != Focus.FREESTYLE.title) assertFalse("$label ${i.exercise.id} jumps", BodyFit.jumps(i.exercise.id))
        }
        c.blocks.forEach { b ->
            assertTrue("$label ${b.name} is empty", b.items.isNotEmpty())
            assertEquals("$label twice in ${b.name}: $ids", b.items.size, b.items.map { it.exercise.id }.toSet().size)
        }
    }

    @Test fun nothing_changes_for_an_athlete_without_a_sore_joint() {
        everyone(emptySet()).forEach { a ->
            CircuitMode.entries.forEach { m -> assertFalse(circuit(a, m).easy) }
            assertNull(JointCare.words(a))
        }
        val x = ExerciseCatalog.find("bench_dip")!!
        assertEquals(x, JointCare.NONE.swap(x, taken = setOf("bench_dip")))
    }

    @Test fun every_workout_spares_every_sore_joint() {
        sores.forEach { s -> everyone(s).forEach { a ->
            CircuitMode.entries.forEach { m -> check("$s ${a.tier} ${a.gear?.owned} $m", a, circuit(a, m)) }
            // Pull, push, legs, core and engine all had a place: nothing is dropped, only replaced.
            CircuitMode.entries.forEach { m -> assertEquals(moves(circuit(a.copy(sore = emptyMap()), m)).size, moves(circuit(a, m)).size) }
        } }
    }

    @Test fun special_training_spares_them_too_in_every_week() {
        sores.forEach { s -> everyone(s).forEach { a -> (0L..3L).forEach { week -> Focus.entries.forEach { f ->
            val c = FocusTraining.plan(a, f, week * 7 * DAY_MS).workout
            check("$s ${a.tier} ${a.gear?.owned} $f week $week", a, c)
            if (f == Focus.EXPLOSIVE) assertTrue("$s fast arms: ${moves(c).map { it.exercise.id }}", moves(c).none { it.exercise.domain == Domain.PUSH || it.exercise.domain == Domain.PULL })
        } } } }
    }

    @Test fun a_skill_path_keeps_its_steps_and_trains_around_the_joint() {
        sores.forEach { s -> listOf(Tier.BEGINNER, Tier.LEGEND).forEach { t -> listOf(null, GearProfile()).forEach { g -> (SkillCatalog.skills.map { it.id } + SkillPaths.FREESTYLE).forEach { skill ->
            val a = athlete(s, t, g)
            val p = SkillPaths.of(a, skill, 0)
            val before = SkillPaths.of(a.copy(sore = emptyMap()), skill, 0)
            check("$s $t ${g?.owned} $skill", a, p.workout)
            assertEquals(before.steps, p.steps)
            if (moves(before.workout).first().exercise.id == moves(p.workout).first().exercise.id) assertEquals(before.note, p.note) else assertNotNull(p.note)
        } } } }
        val planche = SkillPaths.of(athlete(setOf(WRIST), Tier.ADVANCED), "full_planche", 0)
        assertTrue(planche.note!!, planche.note!!.startsWith("Going easy on your wrist"))
        assertNull("legs don't need the wrist", SkillPaths.of(athlete(setOf(WRIST)), "pistol", 0).note)
    }

    @Test fun gates_keep_their_boss() {
        sores.forEach { s -> everyone(s).forEach { a -> (0L..3L).forEach { week ->
            check("$s ${a.tier} gate $week", a, Gates.gate(a, a.tier, week).circuit)
        } } }
    }

    @Test fun what_loads_a_joint() {
        fun loads(id: String) = SoreArea.entries.filterTo(mutableSetOf()) { !JointCare.gentle(it, ExerciseCatalog.find(id)!!) }
        assertEquals(setOf(ELBOW, SHOULDER), loads("pullup"))
        assertEquals("palms up on a straight bar", SoreArea.entries.toSet(), loads("chinup"))
        assertEquals(setOf(ELBOW, SHOULDER), loads("bar_dip"))
        assertEquals("the bent wrist and the far stretch of the shoulder", SoreArea.entries.toSet(), loads("bench_dip"))
        assertEquals(setOf(ELBOW), loads("ring_row"))
        assertEquals(setOf(ELBOW), loads("plank"))
        assertEquals(emptySet<SoreArea>(), loads("pistol_squat"))
        assertEquals("the weight is held", SoreArea.entries.toSet(), loads("weighted_pistol"))
        // Hard moves on the arms never slip through, whatever is added to the library.
        val hard = listOf("handstand", "planche", "muscle_up", "lever", "cross", "flag", "swing", "clap", "one_arm", "hspu", "burpee", "archer", "typewriter", "explosive")
        ExerciseCatalog.builtIn.filter { x -> x.domain != Domain.LEGS && hard.any { it in x.id } }.forEach { assertEquals(it.id, SoreArea.entries.toSet(), loads(it.id)) }
        ExerciseCatalog.builtIn.filter { it.weighted && it.domain != Domain.LEGS }.forEach { assertEquals(it.id, SoreArea.entries.toSet(), loads(it.id)) }
        JointCare.listed.forEach { assertNotNull(it, ExerciseCatalog.find(it)) }
        JointCare.withoutArms.forEach { assertEquals(it, emptySet<SoreArea>(), loads(it)) }
        assertEquals("a move of their own is unknown", 3, SoreArea.entries.count { !JointCare.gentle(it, ExerciseCatalog.find("crunch")!!.copy(id = "my_1", custom = true)) })
    }

    @Test fun the_replacement_is_close_and_never_harder() {
        fun swap(s: Set<SoreArea>, id: String, t: Tier = Tier.LEGEND) = JointCare(s).swap(ExerciseCatalog.find(id)!!, t)
        assertEquals("ring_row", swap(setOf(SHOULDER), "pullup").id)
        assertEquals("prone_pull", swap(setOf(ELBOW), "pullup").id)
        assertEquals("pushup", swap(setOf(SHOULDER), "bar_dip").id)
        assertEquals("bar_dip", swap(setOf(WRIST), "straight_bar_dip").id)
        assertEquals("a beginner's circuit has no full push-ups", "incline_pushup", swap(setOf(SHOULDER), "bench_dip", Tier.BEGINNER).id)
        assertEquals("Push-up, straight wrists", swap(setOf(WRIST), "pushup").name)
        assertEquals("Push-up", swap(setOf(ELBOW), "pushup").name)
        ExerciseCatalog.builtIn.forEach { x -> sores.forEach { s -> Tier.entries.forEach { t ->
            val y = JointCare(s).swap(x, t)
            assertTrue("${x.id} $s", y.unit == x.unit && JointCare(s).easy(y) && (y.id == x.id || y.level <= t))
        } } }
        // Fewer of a hard move becomes more of an easy one.
        val plain = moves(circuit(athlete(emptySet(), Tier.ADVANCED), CircuitMode.STRENGTH)).first { it.exercise.id == "chest_to_bar" }
        val row = moves(circuit(athlete(setOf(SHOULDER), Tier.ADVANCED), CircuitMode.STRENGTH)).first { it.exercise.id == "ring_row" }
        assertEquals(plain.target * 2, row.target)
    }

    @Test fun an_easier_workout_gives_xp_and_leaves_the_elo_alone() {
        fun train(a: Athlete): Pair<Circuit, Athlete> {
            val repo = FakeAthletes()
            return runBlocking {
                repo.save(a)
                val c = circuit(a, CircuitMode.STRENGTH)
                val blocks = c.blocks.mapIndexed { i, b -> BlockResult(i, b.items.map { it.target * b.rounds }, b.items.map { it.target * b.rounds / 4 }, SessionScoring.estimatedSeconds(b)) }
                CompleteWorkoutUseCase(repo, Clock { DAY_MS })(c, blocks, SessionScoring.estimatedSeconds(c))
                c to repo.current()!!
            }
        }
        val (easy, after) = train(athlete(setOf(SHOULDER)))
        assertTrue(easy.easy)
        assertEquals(1200, after.rating)
        assertEquals(0, after.ratedGames)
        assertEquals("the plan for healthy days stays as it was", emptyMap<String, Int>(), after.sessionsByCircuit.filterValues { it > 0 })
        assertTrue(after.totalXp > 0 && after.streakDays == 1)
        val (_, healthy) = train(athlete(emptySet()))
        assertTrue(healthy.rating != 1200)
    }

    @Test fun the_quest_asks_for_other_moves() {
        fun titles(vararg s: SoreArea) = QuestMove.entries.map { DailyQuest.title(athlete(s.toSet()), it) }
        assertEquals(listOf("Push-ups", "Squats", "Plank", "Burpees"), titles())
        assertEquals(listOf("Push-ups, straight wrists", "Squats", "Plank", "Reverse lunges"), titles(WRIST))
        assertEquals(listOf("Incline push-ups", "Squats", "Wall sit", "Reverse lunges"), titles(ELBOW))
        assertEquals(listOf("Incline push-ups", "Squats", "Plank", "Reverse lunges"), titles(SHOULDER))
        assertEquals("Incline push-ups, straight wrists", titles(WRIST, SHOULDER).first())
    }

    @Test fun profiles_saved_before_still_open() {
        assertTrue(Json.decodeFromString<Athlete>("""{"id":"a","name":"Test"}""").sore.isEmpty())
        val a = athlete(setOf(WRIST, SHOULDER))
        assertEquals(a, Json.decodeFromString<Athlete>(Json.encodeToString(a)))
    }

    @Test fun choosing_a_joint_keeps_its_first_day_and_is_easy_to_undo() {
        var a = Athlete("a", "Kai")
        a = JointCare.set(a, SHOULDER, true, 100)
        a = JointCare.set(a, WRIST, true, 110)
        a = JointCare.set(a, SHOULDER, true, 112)
        assertEquals(mapOf(SHOULDER to 100L, WRIST to 110L), a.sore)
        assertEquals("wrist and shoulder", JointCare.words(a))
        assertEquals("wrist, elbow and shoulder", JointCare.words(JointCare.set(a, ELBOW, true, 112)))
        assertEquals(emptySet<SoreArea>(), JointCare.long(a, 113))
        assertEquals(setOf(SHOULDER), JointCare.long(a, 114))
        a = JointCare.set(a, SHOULDER, false, 114)
        assertEquals("wrist", JointCare.words(a))
        assertEquals(emptyMap<SoreArea, Long>(), JointCare.set(a, WRIST, false, 114).sore)
    }
}
