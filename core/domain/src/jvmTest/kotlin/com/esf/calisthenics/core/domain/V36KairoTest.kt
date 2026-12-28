package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.companion.Bond
import com.esf.calisthenics.core.domain.companion.Kairo
import com.esf.calisthenics.core.domain.companion.KairoAct
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.companion.KairoDay
import com.esf.calisthenics.core.domain.companion.KairoEyes
import com.esf.calisthenics.core.domain.companion.KairoLine
import com.esf.calisthenics.core.domain.companion.KairoReply
import com.esf.calisthenics.core.domain.companion.KairoSet
import com.esf.calisthenics.core.domain.companion.KairoStory
import com.esf.calisthenics.core.domain.companion.KairoTalk
import com.esf.calisthenics.core.domain.companion.KairoTopic
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.KairoState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Mood
import com.esf.calisthenics.core.model.MuscleFocus
import com.esf.calisthenics.core.model.Pause
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingPlan
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V36KairoTest {
    private val today = 20_800L
    private val now = today * DAY_MS + 12 * 3_600_000L

    private fun log(id: String, best: Int, rounds: Int = 3) = ExerciseCatalog.find(id)!!.let { ExerciseLog(id, it.name, it.unit, best * rounds, best * rounds, best) }
    private fun workout(daysAgo: Int, vararg logs: ExerciseLog) =
        WorkoutRecord("w$daysAgo", "Test", Tier.INTERMEDIATE, CircuitMode.STRENGTH, 1.0, 50, 1200, 1210, now - daysAgo * DAY_MS, items = logs.toList())
    private fun athlete(vararg w: WorkoutRecord, tier: Tier = Tier.INTERMEDIATE) = Athlete("a", "Sam Test", tier = tier, workouts = w.toList().sortedByDescending { it.atMillis })
    private fun eyes(a: Athlete, g: GrowthState = GrowthState(kairo = KairoState(metDay = today - 30)), hour: Int = 12) = KairoEyes(a, g, NextMove.analyse(a, g.focus, now), now, hour)

    private val regular = athlete(workout(2, log("pullup", 10), log("pushup", 22)), workout(4, log("pullup", 9), log("air_squat", 25)), workout(7, log("pullup", 8)), workout(9, log("pushup", 18)), workout(11, log("bar_dip", 9)))
    private val people: List<Athlete> = Tier.entries.map { athlete(tier = it) } + listOf(
        regular, regular.copy(streakDays = 5), regular.copy(sore = mapOf(SoreArea.WRIST to today, SoreArea.SHOULDER to today)), athlete(workout(0, log("pullup", 12)), workout(3, log("pullup", 10))),
        athlete(workout(0, *listOf("pullup", "pushup", "bar_dip", "pistol_squat", "hanging_leg_raise", "glute_bridge", "nordic_curl", "calf_raise").map { log(it, 10, 8) }.toTypedArray())),
        athlete(workout(20, log("plank", 40))), regular.copy(pauses = listOf(Pause(PauseReason.INJURY, today - 3))), regular.copy(plans = listOf(TrainingPlan(setOf(((today + 4) % 7).toInt()), today - 20))),
        regular.copy(name = ""),
    )
    private val worlds = listOf(
        GrowthState(), GrowthState(kairo = KairoState(metDay = today - 30)), GrowthState(kairo = KairoState(metDay = today - 30, mood = Mood.TIRED, moodDay = today - 1)),
        GrowthState(kairo = KairoState(metDay = today - 30, mood = Mood.STRONG, moodDay = today)), GrowthState(focus = MuscleFocus(skill = "muscle_up"), kairo = KairoState(metDay = today - 30)),
    )

    private fun check(l: KairoLine, what: String) {
        assertTrue("$what: \"${l.text}\"", l.text.isNotBlank() && l.text.length <= 620 && !l.text.contains("—") && !l.text.contains("{") && !l.text.contains("  ") && !l.text.contains("!!") && !l.text.contains(" ,"))
        // Medicine and bodies are not his to judge.
        for (w in listOf("BMI", "too fat", "too thin", "you must", "You must", "lazy", "diagnos", "I can heal", "cure")) assertFalse("$what says \"$w\"", w in l.text)
        l.show?.let { assertNotNull("$what shows ${it.id}", MoveGuides.of(it.id)) }
        l.replies.filterIsInstance<KairoReply.Move>().forEach { assertNotNull(it.exerciseId, ExerciseCatalog.find(it.exerciseId)) }
        (l.offer as? KairoAct.Play)?.let { assertTrue("$what plays a rated workout", it.circuit.custom) }
    }

    @Test fun heHasAnAnswerForEverybodyAtAnyHour() {
        for (a in people) for (g in worlds) for (h in listOf(0, 7, 12, 19, 23)) {
            val e = eyes(a, g, h)
            check(KairoTalk.hello(e), "hello")
            if (h == 12) {
                for (t in KairoTopic.entries) check(KairoTalk.answer(e, t), t.name)
                for (m in Mood.entries) check(KairoTalk.feel(e, m), m.name)
            }
            KairoDay.now(a, g, today, h).let { s -> assertTrue(s.line.isNotBlank()); s.exercise?.let { assertNotNull(it.id, MoveGuides.of(it.id)) } }
        }
    }

    @Test fun heShowsEveryMoveOfTheLibraryAtTheAthletesLevel() {
        val e = eyes(regular)
        for (x in ExerciseCatalog.builtIn) {
            check(KairoTalk.move(e, x), x.id)
            assertTrue(x.id, Kairo.amount(regular, x) in 1..(if (x.unit == MeasureUnit.SECONDS) 30 else 15))
        }
        assertEquals("as many as the athlete's best", 10, Kairo.amount(regular, ExerciseCatalog.find("pullup")!!))
        assertTrue(KairoTalk.move(e, ExerciseCatalog.find("pullup")!!).text.contains("Your best is 10"))
        val easier = Kairo.neighbour(regular, ExerciseCatalog.find("pullup")!!, harder = false)!!
        assertEquals(Tier.BEGINNER, easier.level)
        assertEquals("a pull-up is swapped for another pull", ExerciseCatalog.find("pullup")!!.domain, easier.domain)
        assertNull("nothing is harder than the hardest", Kairo.neighbour(regular, ExerciseCatalog.find("one_arm_pullup")!!, harder = true))
    }

    /** Not the same words on the next visit, however often the athlete comes back. */
    @Test fun heDoesNotRepeatHimself() {
        var g = GrowthState(kairo = KairoState(metDay = today - 30))
        var before = ""
        repeat(9) {
            val l = KairoTalk.hello(eyes(regular, g))
            assertNotEquals(before, l.text)
            before = l.text
            g = g.copy(kairo = Kairo.said(g.kairo, l.id))
        }
        assertTrue(g.kairo.said.size <= 24)
    }

    @Test fun hisPlanFitsTheDay() {
        val e = eyes(regular)
        fun sets(m: Mood) = KairoTalk.plan(e, m).let { c -> c.blocks.sumOf { b -> b.rounds * b.items.sumOf { it.target } } }
        assertTrue(sets(Mood.STRONG) > sets(Mood.TIRED))
        assertEquals("one set", 1, KairoTalk.plan(e, Mood.LOW).blocks.single().rounds)
        assertTrue("ten minutes", KairoTalk.plan(e, Mood.SHORT).estimatedMinutes <= 12)
        for (a in people) for (m in Mood.entries) {
            val c = KairoTalk.plan(eyes(a), m)
            assertTrue("never rated", c.custom)
            val care = JointCare.of(a)
            c.blocks.flatMap { it.items }.forEach { assertTrue("${it.exercise.id} loads a sore joint", care.easy(it.exercise)) }
        }
    }

    @Test fun heSeesWhatHappened() {
        val best = KairoTalk.hello(eyes(athlete(workout(0, log("pullup", 12)), workout(3, log("pullup", 10)))))
        assertTrue(best.text, "12" in best.text && "10" in best.text)
        assertTrue(KairoTalk.hello(eyes(athlete(workout(9, log("pullup", 12))))).text.contains("9 days"))
        assertEquals("meet1", KairoTalk.hello(eyes(regular, GrowthState())).id)
        val paused = KairoTalk.hello(eyes(regular.copy(pauses = listOf(Pause(PauseReason.ILLNESS, today - 2)))))
        assertTrue("no plan on a break", paused.replies.none { it is KairoReply.Feel } && paused.offer !is KairoAct.Play)
        assertTrue(KairoTalk.answer(eyes(regular, GrowthState(focus = MuscleFocus(skill = "muscle_up"))), KairoTopic.GOAL).text.contains("step"))
    }

    @Test fun heUnderstandsWhatPeopleType() {
        val e = eyes(regular)
        fun id(t: String) = KairoTalk.hear(e, t).id
        assertEquals("pullup", KairoTalk.moveIn("how do i do a pull up")!!.id)
        assertEquals("pullup", KairoTalk.moveIn("Pull-ups??")!!.id)
        assertEquals("burpee", KairoTalk.moveIn("show me burpees")!!.id)
        assertEquals("bar_muscle_up", KairoTalk.moveIn("comment faire un muscle up")!!.id)
        assertEquals("chinup", KairoTalk.moveIn("chin ups")!!.id)
        assertEquals("bar_dip", KairoTalk.moveIn("dips")!!.id)
        assertEquals("front_lever", KairoTalk.moveIn("front lever")!!.id)
        KairoTalk.hear(e, "how do I learn the front lever").let { l -> assertTrue(l.text, "I wouldn't start with it" in l.text); assertTrue(l.replies.first() is KairoReply.Move) }
        assertNull(KairoTalk.moveIn("see you tomorrow"))
        assertEquals("move_pullup", id("teach me pull ups"))
        assertTrue(KairoTalk.hear(e, "what is my best pull-up?").text.contains("10 pull-ups"))
        for (t in listOf("my shoulder hurts", "I have pain when I do push-ups", "j'ai mal au poignet")) assertTrue(t, id(t).startsWith("pain"))
        for (t in listOf("what should i train today", "programme d'aujourd'hui")) assertTrue(t + id(t), id(t).startsWith("askfirst"))
        assertTrue(id("I'm not motivated").startsWith("low"))
        assertTrue(id("j'ai la flemme").startsWith("low"))
        assertTrue(id("why am I stuck").let { it.startsWith("stuck") || it.startsWith("notstuck") })
        assertTrue(id("what protein should I eat").startsWith("food"))
        assertTrue(id("are you a real doctor").startsWith("who"))
        assertEquals("hi", id("salam"))
        assertTrue(id("qwertz").startsWith("lost"))
        assertTrue(id("").isNotEmpty())
    }

    /** Some things are for people, not for a character: no workout and no small talk is offered then. */
    @Test fun seriousThingsGoToRealPeople() {
        val e = eyes(regular)
        for (t in listOf("i want to die", "I think about suicide", "envie de mourir")) KairoTalk.hear(e, t).let { l ->
            assertEquals(t, "crisis", l.id); assertTrue("emergency number" in l.text && l.replies.isEmpty() && l.offer == null)
        }
        for (t in listOf("I have chest pain when I run", "i can't breathe")) KairoTalk.hear(e, t).let { l -> assertEquals(t, "emergency", l.id); assertNull(l.offer) }
        assertTrue("doctor" in KairoTalk.answer(e, KairoTopic.PAIN).text)
    }

    @Test fun hisSetsAreHuman() {
        val x = ExerciseCatalog.find("pullup")!!
        val s = KairoSet(x, 10, 2900)
        assertEquals(0, s.at(0).done)
        assertEquals(10, s.at(s.totalMillis).done)
        assertTrue(s.at(s.totalMillis).over && !s.at(s.totalMillis - 1).over)
        var last = 0; var loop = 0
        for (t in 0..s.totalMillis step 40) s.at(t).let { m -> assertTrue(m.done >= last); if (!m.over) { assertTrue(m.loop >= loop && m.loop / 2900 == m.done); loop = m.loop }; last = m.done }
        fun rep(n: Int) = (0..s.totalMillis step 10).count { s.at(it).done == n - 1 }
        assertTrue("the last rep takes longer: ${rep(10)} after ${rep(1)}", rep(10) > rep(1) * 1.4)
        val hold = KairoSet(ExerciseCatalog.find("plank")!!, 20, 1000)
        assertEquals(20_000L, hold.totalMillis); assertEquals(7, hold.at(7_400).done)
        assertEquals("left and right are two", 6, KairoSet(ExerciseCatalog.find("mountain_climber")!!, 6, 760).at(760L * 9).done)
        val short = KairoSet.within(x, 12, 2900, 15_000)
        assertTrue(short.amount in 3..5 && short.totalMillis <= 15_000)
        for (e in ExerciseCatalog.builtIn) MoveGuides.of(e.id)?.let { g ->
            val set = KairoCoach.hisSet(e, Kairo.amount(regular, e), null, g.loopMillis, 60)
            assertTrue("${e.id} ends in the break: ${set.totalMillis}", set.totalMillis <= 54_000 && set.amount >= 1)
        }
        assertTrue(ExerciseCatalog.builtIn.count { MoveMotion.canShow(it.id) } > 270)
    }

    @Test fun trainingOpensHisStoryAndNothingElseDoes() {
        assertEquals(1, KairoStory.open(0).size)
        assertEquals(KairoStory.chapters.size, KairoStory.open(20).size)
        KairoStory.chapters.forEach { c -> assertNotNull(c.move, MoveGuides.of(c.move)); assertTrue(c.text.none { "—" in it }) }
        assertEquals(Bond.NEW, Bond.of(0)); assertEquals(Bond.FAMILY, Bond.of(400)); assertEquals(1f, Bond.progress(400))
        val met = KairoState(metDay = today - 5)
        assertEquals("only since they met", 2, Kairo.together(regular, met))
        assertEquals(0, Kairo.together(regular, KairoState()))
    }

    @Test fun oldProfilesStillOpen() {
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(KairoState(), json.decodeFromString(GrowthState.serializer(), """{"gems":3}""").kairo)
        val k = KairoState(metDay = 5, partner = true, mood = Mood.LOW, moodDay = 7, read = listOf(1), said = listOf("meet1"))
        assertEquals(k, json.decodeFromString(KairoState.serializer(), json.encodeToString(KairoState.serializer(), k)))
    }
}
