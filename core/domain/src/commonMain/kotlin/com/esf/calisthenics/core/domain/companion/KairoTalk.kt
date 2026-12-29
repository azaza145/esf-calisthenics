package com.esf.calisthenics.core.domain.companion

import com.esf.calisthenics.core.domain.body.Analysis
import com.esf.calisthenics.core.domain.body.BestMove
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.body.Ready
import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.RealRest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Mood
import kotlin.math.roundToInt

/** Everything he can look at before he says something. [day] is today's epoch day, [hour] the hour on the phone's clock. */
class KairoEyes(val a: Athlete, val g: GrowthState, val an: Analysis, val now: Long, val hour: Int) {
    val day: Long = now / DAY_MS
    val k get() = g.kairo
    val mood: Mood? = Kairo.mood(g.kairo, day)
    val honest = a.workouts.filter { !it.suspicious }.sortedByDescending { it.atMillis }
    val last = honest.firstOrNull()
    /** Days since the last workout. 0: today. */
    val away: Long? = last?.let { day - it.atMillis / DAY_MS }
    val week = honest.count { day - it.atMillis / DAY_MS < 7 }
    val together = Kairo.together(a, g.kairo)
    val name: String = a.name.trim().substringBefore(' ')
}

/** What the athlete can ask with one tap. */
enum class KairoTopic(val label: String, val words: String) {
    TODAY("What should I train today?", "today train workout program plan session aujourd entrainement seance"),
    GOAL("How far is my goal?", "goal far skill progress path objectif"),
    STUCK("Why am I not getting better?", "stuck plateau improve better progress progresse bloque stagnate same"),
    REST("Do I rest enough?", "rest recover recovery tired fatigue overtrain repos sore muscles courbatures sleep dormir sommeil"),
    WEEK("How was my week?", "week semaine month stats"),
    LOW("I don't feel like it", "motivation motivated lazy feel like bored boring quit stop give flemme envie tired mood mind discipline"),
    SHORT("I only have 10 minutes", "minutes time short busy quick fast temps rapide vite"),
    PAIN("Something hurts", "hurt hurts pain painful injury injured wrist elbow shoulder knee back ache douleur mal blessure blesse poignet coude epaule genou"),
    WARMUP("How do I warm up?", "warm warmup before start echauffement echauffer stretch stretching mobility etirement"),
    FORM("Is my form right?", "form technique correct right wrong clean camera forme posture"),
    COMPARE("Others are better than me", "others compare better level everyone friends autres niveau"),
    FOOD("What should I eat?", "eat eating food diet protein calories nutrition manger proteine regime creatine supplement"),
    WEIGHT("I want to lose weight", "weight fat lose slim belly kilos poids maigrir ventre"),
    FEEL("How do I feel the muscle?", "feel muscle mind connection sentir abs biceps chest legs triceps lats glutes"),
    WHO("Who are you?", "who you real human robot doctor doc name qui es vrai"),
    THANKS("Thank you", "thanks thank merci cool nice great good perfect super"),
}

/** Something he offers to open or start. The athlete decides. */
sealed interface KairoAct {
    val label: String
    data class Play(override val label: String, val circuit: Circuit) : KairoAct
    data class Open(override val label: String, val place: KairoPlace) : KairoAct
}

enum class KairoPlace { NEXT_MOVE, MUSCLES, SORE, DAYS, PAUSE, TRAIN, SKILLS, FREE_FLOW, LEVEL_TEST, LIBRARY }

/** An answer ready to tap. */
sealed interface KairoReply {
    val label: String
    data class About(val topic: KairoTopic, override val label: String = topic.label) : KairoReply
    data class Feel(val mood: Mood) : KairoReply { override val label get() = mood.label }
    data class Move(val exerciseId: String, override val label: String) : KairoReply
}

/** What he says. [show]: the move he does with it. [offer]: what he proposes. [replies]: what the athlete may answer. */
data class KairoLine(val id: String, val text: String, val replies: List<KairoReply> = emptyList(), val show: Exercise? = null, val offer: KairoAct? = null)

object KairoTalk {
    private val moods = Mood.entries.map { KairoReply.Feel(it) }
    private fun about(vararg t: KairoTopic) = t.map { KairoReply.About(it) }

    /** The first of [lines] that he didn't say lately. When he said them all, the one from longest ago. */
    private fun KairoEyes.fresh(id: String, vararg lines: String): Pair<String, String> {
        val all = lines.mapIndexed { i, t -> "$id${i + 1}" to t }
        val turn = ((day + hour / 6) % all.size).toInt()
        val order = all.drop(turn) + all.take(turn)
        return order.firstOrNull { it.first !in k.said } ?: order.maxBy { k.said.indexOf(it.first) }
    }

    private fun KairoEyes.line(id: String, vararg lines: String, replies: List<KairoReply> = emptyList(), show: Exercise? = null, offer: KairoAct? = null): KairoLine =
        fresh(id, *lines).let { (i, t) -> KairoLine(i, sentences(t.replace("{name}", name.ifEmpty { "friend" })), replies, show, offer) }

    /** A sentence can begin with the name of a move, which is written small inside of one. */
    private fun sentences(t: String): String = t.indices.joinToString("") { i -> if (i == 0 || i > 1 && t[i - 1] == ' ' && t[i - 2] in ".!?") t[i].uppercase() else t[i].toString() }

    /** What the camera saw in the last Free Flow training. One correction, and the move done right. */
    private fun KairoEyes.seen(): KairoLine? {
        val joints = Entitlements.has(g, ProFeature.BIOMECHANICS, now)
        val at = g.flow.firstOrNull()?.atMillis ?: return null
        val days = now / DAY_MS - at / DAY_MS
        if (days > SEEN_DAYS) return null
        val sets = g.flow.filter { it.atMillis == at }.mapNotNull { l -> FlowWorkout.move(l.move)?.let { m -> l.form?.takeIf { it.depth.size >= 4 }?.let { m to it } } }
        if (sets.isEmpty()) return null
        val whenever = if (days <= 0L) "today" else if (days == 1L) "yesterday" else "$days days ago"
        val fault = sets.firstNotNullOfOrNull { (m, f) -> FlowForm.first(m, f, joints)?.let { m to it } }
        val show = (fault?.first ?: sets.first().first).exercise?.let { ExerciseCatalog.find(it) }?.takeIf { MoveGuides.of(it.id) != null }
        val open = KairoAct.Open("Film the next set", KairoPlace.FREE_FLOW)
        return if (fault != null) line("seen", "The camera watched your ${fault.first.title.lowercase()} $whenever. ${fault.second.text} It sees points of a body, not what you feel, so check it in the next set.", show = show, offer = open)
        else line("seenok", "I went through what the camera saw $whenever: ${sets.size} set${if (sets.size == 1) "" else "s"}, and no rep that worried me. Now one more rep, or a slower one. Not both.", show = show, offer = open)
    }
    private const val SEEN_DAYS = 14L

    // --- when the athlete comes in ----------------------------------------------------------------------------------

    /** The first thing he says today, from what happened since. He asks how the athlete feels before he plans anything. */
    fun hello(e: KairoEyes): KairoLine = with(e) {
        val pause = Pauses.current(a)
        val ask = if (mood == null) moods else about(KairoTopic.TODAY, KairoTopic.GOAL, KairoTopic.WEEK)
        val step = an.path?.current
        when {
            k.metDay == 0L -> line("meet", "Hi {name}. I'm Kairo. Most people call me Doc. This is The Loft: one bar, some floor, and me. I read your training log, if that's all right, and I train at your level. How do you feel today?", replies = moods)
            pause != null -> line(
                "pause", "You're on a break, and it stays that way until you say so. Nothing is lost here. I'll keep the bar warm.",
                "Still healing? Good. The fastest way back is not to hurry.", "No training talk today. How is it going?",
                replies = about(KairoTopic.PAIN, KairoTopic.WHO), offer = KairoAct.Open("My break", KairoPlace.PAUSE),
            )
            last == null -> line(
                "none", "Your log is empty, and I like that. Everything you do from here is a first. How do you feel today?",
                "No workouts yet. Two minutes would be enough to change that. How do you feel?", "The first page is the hardest one to write on. Shall we?", replies = moods,
            )
            away == 0L -> todayDone()
            (away ?: 0) >= 5 -> line(
                "back", "There you are. $away days. I left everything where it was. How do you feel?", "$away days away, and you still came back in. That's the part that counts. How are you today?",
                "Good to see you, {name}. We start with something easy. How do you feel?", replies = moods,
            )
            k.mood == Mood.TIRED && k.moodDay == day - 1 -> line("wastired", "Yesterday you told me you were tired. Is it better today?", "You were tired yesterday. Did you sleep?", replies = moods)
            k.mood == Mood.LOW && k.moodDay == day - 1 -> line("waslow", "Yesterday wasn't your day. This one is new. How do you feel?", "You weren't in the mood yesterday, and here you are. How is it now?", replies = moods)
            step != null && step.best != null && step.goal - step.best in 1..2 -> line(
                "near", "You're ${step.goal - step.best} away from the next step to your ${skillName()}. I noticed. How do you feel today?",
                "${step.goal - step.best} more ${KairoDay.lower(step.exercise.name)} ${if (step.exercise.unit == MeasureUnit.SECONDS) "seconds" else if (step.goal - step.best == 1) "rep" else "reps"} and a door opens. No pressure. How are you?", replies = ask,
            )
            TrainingDays.days(a).isNotEmpty() && !TrainingDays.planned(a, day) -> line(
                "off", "Rest day on your plan. You're allowed to just visit.", "Nothing planned today. I like that you came anyway.", "Your plan says rest. Your plan is right.",
                replies = about(KairoTopic.REST, KairoTopic.WEEK, KairoTopic.WHO),
            )
            a.streakDays >= 3 -> line(
                "streak", "${a.streakDays} days in a row. Quietly impressive. How do you feel?", "Day ${a.streakDays + 1}, if you want it. How is the body?",
                "${a.streakDays} days. I put a line on the wall for each one. How are you today?", replies = ask,
            )
            hour < 11 -> line("morning", "Morning, {name}. The bar is still cold. How do you feel?", "Early one. I respect that. How are you today?", "Good morning. Tell me how you slept and I'll tell you what we do.", replies = ask)
            hour < 18 -> line("day", "Hey {name}. I was just between two sets. How do you feel today?", "You came at a good moment. How are you?", "Come in. What kind of day is it?", replies = ask)
            hour < 22 -> line("evening", "Evening, {name}. Leave the day at the door. How do you feel?", "Still something left in the tank?", "Long day? Tell me how you feel and we'll fit something to it.", replies = ask)
            else -> line("late", "It's late. If you train now, keep it soft. How do you feel?", "Night shift? Me too. How are you?", "I'd rather see you sleep. But since you're here: how do you feel?", replies = ask)
        }
    }

    private fun KairoEyes.skillName(): String = g.focus.skill?.let { SkillCatalog.find(it)?.name?.lowercase() } ?: "goal"

    private fun KairoEyes.todayDone(): KairoLine {
        val before = honest.drop(1).flatMap { it.items }
        val best = last!!.items.filter { x -> x.bestRound > 0 }.mapNotNull { x -> before.filter { it.exerciseId == x.exerciseId }.maxOfOrNull { it.bestRound }?.takeIf { it in 1 until x.bestRound }?.let { x to it } }.maxByOrNull { (x, old) -> x.bestRound.toDouble() / old }
        val next = about(KairoTopic.WEEK, KairoTopic.REST, KairoTopic.GOAL)
        if (best != null) {
            val (x, old) = best
            return line(
                "best", "${x.name}: ${x.bestRound}. It was $old before today. I saw that.",
                "$old was your number on ${KairoDay.lower(x.name)}. Now it's ${x.bestRound}. Write it down somewhere.", replies = next, show = ExerciseCatalog.find(x.exerciseId),
            )
        }
        return line(
            "done", "You already trained today. The rest of it is sleep and food, and I can't do those for you.", "Work's done, {name}. Sit down for a minute.",
            "Good session. Not every one has to be a record, and most of them aren't. Mine too.", replies = next,
        )
    }

    // --- how they feel, and a plan that fits it ----------------------------------------------------------------------

    /** Gentle moves for a day when everything is tired. */
    private val easyMoves = listOf("dead_bug" to 10, "glute_bridge" to 12, "single_leg_reach" to 6, "reverse_plank" to 20)

    /** A workout that fits how they feel. XP, never Elo, like everything they choose themselves. */
    fun plan(e: KairoEyes, mood: Mood): Circuit = with(e) {
        val easy = JointCare.of(a)
        val moves = an.moves.filter { easy.easy(it.exercise) }
        fun cut(m: BestMove, share: Double) = (m.amount * share).roundToInt().coerceAtLeast(if (m.exercise.unit == MeasureUnit.SECONDS) 5 else 1)
        fun block(m: BestMove, sets: Int, rest: Int, share: Double) = BlockDraft(m.exercise.name, BlockFormat.SETS, sets, rest, listOf(m.exercise to cut(m, share)))
        val blocks = if (moves.isEmpty()) emptyList() else when (mood) {
            Mood.STRONG -> moves.map { block(it, it.sets, it.restSeconds, 1.0) }
            Mood.OK -> moves.map { block(it, 3, it.restSeconds.coerceAtMost(120), 0.9) }
            Mood.TIRED -> moves.take(2).map { block(it, 2, it.restSeconds, 0.7) }
            Mood.SHORT -> listOf(BlockDraft("Ten minutes", BlockFormat.CIRCUIT, 3, 45, moves.take(2).map { it.exercise to cut(it, 0.8) }))
            Mood.LOW -> listOf(block(moves.first(), 1, 0, 0.7))
        }
        val soft = listOf(
            BlockDraft("Easy round", BlockFormat.CIRCUIT, if (mood == Mood.LOW) 1 else 2, 45, easyMoves.mapNotNull { (id, n) -> ExerciseCatalog.find(id)?.takeIf(easy::easy)?.let { it to n } }.take(if (mood == Mood.LOW) 1 else 4)),
        )
        CircuitBuilder.build("kairo", "With Kairo", blocks.ifEmpty { soft })
    }

    fun feel(e: KairoEyes, mood: Mood): KairoLine = with(e) {
        val c = plan(e, mood)
        val names = c.blocks.flatMap { b -> b.items.map { KairoDay.several(it.exercise) } }.distinct().let { n -> if (n.size < 2) n.first() else n.dropLast(1).joinToString() + " and " + n.last() }
        val first = c.blocks.first().items.first().exercise
        val tired = an.moves.isEmpty()
        val more = about(KairoTopic.GOAL, KairoTopic.PAIN, KairoTopic.WHO)
        val play = KairoAct.Play(if (mood == Mood.LOW) "One set, then we see" else "Train with Kairo", c)
        if (away == 0L && mood != Mood.STRONG) return line("again", "You trained already today. I'd leave it there. If you want to move, let's keep it light: $names.", replies = more, show = first, offer = play)
        if (tired) return line("alltired", "Most of your body is still busy with the last workouts, so I wouldn't push today. Something soft: $names. Or nothing at all, that's fine too.", replies = more, show = first, offer = play)
        when (mood) {
            Mood.STRONG -> line("strong", "Then let's use it. $names, about ${c.estimatedMinutes} minutes. ${an.moves.first().why} I'll do my sets in your breaks.", "Good. I've been waiting for one of these days. I'd go with $names. ${an.moves.first().why}", replies = more, show = first, offer = play)
            Mood.OK -> line("ok", "Normal days build everything. I'd do $names, about ${c.estimatedMinutes} minutes, and stop before it gets ugly.", "Fine by me. $names. Nothing heroic. Want it?", replies = more, show = first, offer = play)
            Mood.TIRED -> line("tired", "Then we do less and keep the habit: $names, two sets each, lighter than usual. Going home is a good answer too.", "Thanks for telling me. Half a workout: $names. If it feels bad after the first set, we stop.", replies = more, show = first, offer = play)
            Mood.SHORT -> line("short", "Ten minutes is plenty. $names, three rounds, short breaks.", "I've had good workouts between two buses. $names, three rounds, and you're out the door.", replies = more, show = first, offer = play)
            Mood.LOW -> line("low", "Here's a deal: one set of $names. After it you can leave and I won't say a word.", "Me neither, some days. One set of $names, I'll do it with you, and then we see.", "You don't have to feel like it. You also don't have to do much. One set of $names?", replies = more, show = first, offer = play)
        }
    }

    // --- questions ---------------------------------------------------------------------------------------------------

    fun answer(e: KairoEyes, t: KairoTopic): KairoLine = with(e) {
        when (t) {
            KairoTopic.TODAY -> if (mood == null && away != 0L) line("askfirst", "Depends on you. How do you feel?", "First tell me how you are.", replies = moods) else feel(e, mood ?: Mood.OK)
            KairoTopic.SHORT -> feel(e, Mood.SHORT)
            KairoTopic.LOW -> feel(e, Mood.LOW)
            KairoTopic.GOAL -> goal()
            KairoTopic.STUCK -> stuck()
            KairoTopic.REST -> rest()
            KairoTopic.WEEK -> week()
            KairoTopic.PAIN -> line(
                "pain", "Then we stop the move that hurts. No set is worth it. Tell me which joint, and every workout will go around it. If the pain is sharp, if something is swollen or numb, or if it stays longer than two weeks, please see a doctor or a physiotherapist. I read logs, I can't look at a shoulder.",
                replies = about(KairoTopic.REST, KairoTopic.TODAY), offer = KairoAct.Open("Go easy on a joint", KairoPlace.SORE),
            )
            KairoTopic.WARMUP -> {
                val x = ExerciseCatalog.find(if (JointCare.of(a).easy(ExerciseCatalog.find("scapula_pushup")!!)) "scapula_pushup" else "glute_bridge")
                line("warmup", "Five minutes. Get warm first: march on the spot or jumping jacks for two minutes. Then circles with shoulders, elbows, wrists and hips. Then the first move of your workout, but easier and slower, twice. Long stretches are better after training than before it.", replies = about(KairoTopic.TODAY, KairoTopic.FORM), show = x)
            }
            KairoTopic.FORM -> seen() ?: line(
                "form", "Film one set from the side, or let the camera do it in Free Flow: it counts, and it tells you when your reps get shorter. My own rule is simple. The last rep should look like the first one. When it doesn't, the set is over.",
                replies = listOf(KairoReply.Move("pushup", "Show me a push-up"), KairoReply.Move("air_squat", "Show me a squat")), offer = KairoAct.Open("Open Free Flow", KairoPlace.FREE_FLOW),
            )
            KairoTopic.COMPARE -> {
                val gain = ExerciseProgress.trained(a).mapNotNull { s -> s.gain?.takeIf { it > 0 }?.let { s to it } }.maxByOrNull { it.second.toDouble() / (it.first.points.first().bestRound.coerceAtLeast(1)) }
                val own = gain?.let { (s, g) -> ExerciseCatalog.find(s.exerciseId, a)?.let { "You against you: ${KairoDay.several(it)} went from ${s.points.first().bestRound} to ${s.points.first().bestRound + g}." } }
                line("compare", "Somebody always is. You see their best day and you know all of your bad ones. ${own ?: "Your log starts now, and it's the only one I read."}", replies = about(KairoTopic.GOAL, KairoTopic.WEEK))
            }
            KairoTopic.FOOD -> line(
                "food", "I leave food to people who studied it. What I'm sure of: eat enough on the days you train, drink water, and don't train hard on an empty day. For a real plan, for supplements or if you have an illness, ask a dietitian or a doctor.",
                replies = about(KairoTopic.REST, KairoTopic.TODAY),
            )
            KairoTopic.WEIGHT -> line(
                "weight", "I don't judge bodies, I count sets. Regular training you can keep up for a year does more than a hard month. For food and weight, a doctor or a dietitian is the right person, above all if you're under 18. Shall we look at your week instead?",
                replies = about(KairoTopic.WEEK, KairoTopic.TODAY),
            )
            KairoTopic.FEEL -> line(
                "feel", "Touch the muscle, tense it without moving, then do a few slow, light reps and think only of that muscle. It works best when the load is light. In the 3D body every muscle has its own drill.",
                replies = about(KairoTopic.TODAY, KairoTopic.FORM), offer = KairoAct.Open("Open the 3D body", KairoPlace.MUSCLES),
            )
            KairoTopic.WHO -> line(
                "who", "Kairo. Doc, if you like. I live here, I train, and I read your log. I'm a character in this app, not a person and not a doctor. What I know about you is on this phone and stays there. My story is a bit further down, if you want it.",
                replies = about(KairoTopic.TODAY, KairoTopic.WEEK),
            )
            KairoTopic.THANKS -> line("thanks", "Any time, {name}.", "That's what I'm here for.", "Thank yourself. You did the reps.", replies = about(KairoTopic.TODAY, KairoTopic.GOAL))
        }
    }

    private fun KairoEyes.goal(): KairoLine {
        val path = an.path ?: return line(
            "nogoal", "You haven't told me what you want yet. Pick one skill in Next Move, just one, and I'll keep an eye on the way there.",
            replies = about(KairoTopic.TODAY, KairoTopic.WEEK), offer = KairoAct.Open("Choose my skill", KairoPlace.NEXT_MOVE),
        )
        val skill = skillName()
        val step = path.current ?: return line(
            "goalready", "Every step to the $skill is done. All that's missing is trying it, fresh, first thing in the workout, a few times and no more.",
            replies = about(KairoTopic.WARMUP), show = path.steps.last().exercise.takeIf(Kairo::canShow), offer = KairoAct.Play("Train for it", path.workout),
        )
        val at = path.steps.indexOf(step) + 1
        val need = KairoDay.count(step.goal, step.exercise)
        val have = step.best?.let { "Your best is $it." } ?: "It isn't in your log yet."
        return line(
            "goal", "The $skill: you're on step $at of ${path.steps.size}. It opens with $need in one go. $have Two or three times a week, fresh, long breaks.",
            replies = about(KairoTopic.STUCK, KairoTopic.TODAY), show = step.exercise.takeIf(Kairo::canShow), offer = KairoAct.Play("Train this step", path.workout),
        )
    }

    private fun KairoEyes.stuck(): KairoLine {
        val s = an.stuck.firstOrNull()
        if (s != null) return line(
            "stuck", "One thing stands still: ${KairoDay.several(s.exercise)}, ${s.best} for ${s.sessions} workouts. ${s.advice}", replies = about(KairoTopic.REST, KairoTopic.TODAY),
            show = s.exercise.takeIf(Kairo::canShow), offer = KairoAct.Open("See my last workouts", KairoPlace.NEXT_MOVE),
        )
        if (honest.size < 5) return line("tooearly", "It's too early to say. I have ${if (honest.isEmpty()) "no workouts" else if (honest.size == 1) "one workout" else "${honest.size} workouts"} of yours to read. After five or so, a pattern shows. Until then: same moves, one rep more when it's easy.", replies = about(KairoTopic.TODAY, KairoTopic.REST))
        val up = ExerciseProgress.trained(a).firstOrNull { (it.gain ?: 0) > 0 }
        val x = up?.let { ExerciseCatalog.find(it.exerciseId, a) }
        return line(
            "notstuck", "I don't see it. Nothing has stood still for long${if (x != null) ", and your ${KairoDay.several(x)} went up by ${up.gain}" else ""}. It's slow from the inside. It always is.",
            replies = about(KairoTopic.WEEK, KairoTopic.COMPARE), show = x?.takeIf(Kairo::canShow),
        )
    }

    private fun KairoEyes.rest(): KairoLine {
        val tired = an.muscles.values.filter { it.state == Ready.TIRED }
        val wait = tired.maxOfOrNull { it.wait } ?: 0
        val text = when {
            honest.isEmpty() -> "You've rested plenty. Zero workouts so far, so I think you're ready."
            tired.size >= 25 -> "No, and it's easy to fix. Large parts of you are still tired. My guess is about $wait hours until they can work hard again. Sleep, walk, eat."
            tired.isNotEmpty() -> "Mostly. A few muscles are still tired, about $wait more hours by my estimate. The others are free. That's why I'd change what you train, not whether."
            week >= 6 -> "$week workouts in 7 days, and nothing looks worn out. Still, take one day off. Strength arrives on the quiet days."
            else -> "Yes. Everything I can see is fresh."
        }
        // Between the sets: only what the phone really measured, in the last workout that has it.
        val sets = honest.firstOrNull { it.restSeconds != null && day - it.atMillis / DAY_MS <= SEEN_DAYS }?.let { w ->
            val real = w.restSeconds!!; val plan = w.restPlanned ?: return@let null
            val said = "Between your sets it was ${RealRest.clock(real)}, and the plan said ${RealRest.clock(plan)}."
            when {
                real < 0.7 * plan -> " $said Take all of it. The next set pays you back."
                real > 1.5 * plan -> " $said That's fine for strength. For endurance, come back sooner."
                else -> " $said Just right."
            }
        }.orEmpty()
        return line("rest", "$text$sets It's an estimate from your log. How you feel beats it.", replies = about(KairoTopic.TODAY, KairoTopic.PAIN), offer = KairoAct.Open("Choose my training days", KairoPlace.DAYS))
    }

    private fun KairoEyes.week(): KairoLine {
        if (honest.isEmpty()) return line("weeknone", "Empty so far. The first workout makes this answer a lot longer.", replies = moods)
        val top = an.teams.maxBy { it.share }; val low = an.teams.minBy { it.share }
        val count = when (week) { 0 -> "No workouts in the last 7 days"; 1 -> "One workout in the last 7 days"; else -> "$week workouts in the last 7 days" }
        return line(
            "week", if (week == 0) "$count. It happens. One easy session and the week looks different." else "$count. Your ${top.team.title.lowercase()} got the most, your ${low.team.title.lowercase()} the least. Out of a full week for every muscle, you're at ${an.position} %.",
            replies = about(KairoTopic.TODAY, KairoTopic.REST), offer = KairoAct.Open("Open Next Move", KairoPlace.NEXT_MOVE),
        )
    }

    /** He explains [x] and does it, at the athlete's level. */
    fun move(e: KairoEyes, x: Exercise): KairoLine = with(e) {
        val stats = ExerciseProgress.stats(a, x.id)
        val best = stats.overallBest
        val steps = MoveGuides.of(x.id)?.steps?.take(3)?.joinToString(" ") ?: x.cue
        val n = Kairo.amount(a, x)
        val mine = if (best != null) "Your best is $best, so I'll do $n." else "I'll do $n, take your time to watch."
        val sore = !JointCare.of(a).easy(x)
        val careful = if (sore) " Careful, this one loads your ${JointCare.words(a)}." else ""
        val easier = Kairo.neighbour(a, x, harder = false)?.let { KairoReply.Move(it.id, "Too hard for me") }
        val harder = Kairo.neighbour(a, x, harder = true)?.let { KairoReply.Move(it.id, "Too easy for me") }
        val show = x.takeIf(Kairo::canShow)
        // A move from a level above theirs that they never did: he shows it, and the way that leads there.
        if (best == null && x.level > a.tier) {
            val path = SkillCatalog.skills.firstOrNull { SkillPaths.goalMove(it.id) == x.id }?.let { SkillPaths.of(a, it.id, now) }
            val step = path?.current?.takeIf { it.exercise.id != x.id }
            val way = when {
                step != null -> "I wouldn't start with it. Your way there begins with ${KairoDay.count(step.goal, step.exercise)}."
                easier != null -> "I wouldn't start with it. ${ExerciseCatalog.find(easier.exerciseId)!!.name} works the same muscles and fits you now."
                else -> "Give it time, it's for later."
            }
            return KairoLine(
                "later_${x.id}", "${x.name} is a move for ${x.level.displayName} athletes. $way Watch what it looks like.$careful",
                listOfNotNull(step?.let { KairoReply.Move(it.exercise.id, "Show me that step") }, easier.takeIf { step == null }?.copy(label = "Show me the easier one")) + about(KairoTopic.GOAL, KairoTopic.TODAY),
                show, path?.takeIf { step != null && !sore }?.let { KairoAct.Play("Train the way there", it.workout) },
            )
        }
        val rounds = CircuitBuilder.build("kairo-${x.id}", "With Kairo: ${x.name}", listOf(BlockDraft(x.name, BlockFormat.SETS, 3, 75, listOf(x to n))))
        KairoLine("move_${x.id}", "${x.name}. $steps $mine$careful", listOfNotNull(easier, harder) + about(KairoTopic.TODAY), show, if (sore) null else KairoAct.Play("My turn, 3 sets", rounds))
    }

    /** "How many pull-ups can I do?" */
    private fun KairoEyes.record(x: Exercise): KairoLine {
        val s = ExerciseProgress.stats(a, x.id)
        val best = s.overallBest ?: return move(this, x).let { if (x.level > a.tier) it else it.copy(text = "${x.name} isn't in your log yet. Want to change that? I'll go first.") }
        val more = if (s.sessions > 1) " in ${s.sessions} workouts" + (s.gain?.takeIf { it > 0 }?.let { ", and it grew by $it since the first" } ?: "") else ""
        return move(this, x).copy(text = "Your best is ${KairoDay.count(best, x)}$more. Watch, then beat it.")
    }

    // --- typed questions -----------------------------------------------------------------------------------------------

    // First: the names below are made with it.
    private val ACCENTS = mapOf('é' to 'e', 'è' to 'e', 'ê' to 'e', 'à' to 'a', 'â' to 'a', 'ç' to 'c', 'î' to 'i', 'ï' to 'i', 'ô' to 'o', 'û' to 'u', 'ù' to 'u')

    /** What people type for a move whose name in the library is longer. */
    private val nicknames = mapOf(
        "dip" to "bar_dip", "dips" to "bar_dip", "squat" to "air_squat", "squats" to "air_squat", "traction" to "pullup", "tractions" to "pullup", "pompe" to "pushup", "pompes" to "pushup",
        "gainage" to "plank", "handstand" to "handstand", "planche" to "tuck_planche", "flag" to "human_flag_tuck", "jump" to "squat_jump", "jumps" to "squat_jump", "lsit" to "l_sit", "abdos" to "crunch",
        "muscleup" to "bar_muscle_up", "muscleups" to "bar_muscle_up", "frontlever" to "tuck_front_lever", "backlever" to "back_lever_tuck", "pistol" to "assisted_pistol", "pistols" to "assisted_pistol",
    )
    private val names: List<Pair<String, Exercise>> = ExerciseCatalog.builtIn.map { squeeze(it.name.substringBefore(" (")) to it }.sortedByDescending { it.first.length }
    private fun squeeze(t: String) = plain(t).replace(" ", "")
    private fun plain(t: String) = t.lowercase().map { c -> ACCENTS[c] ?: c }.joinToString("").map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    private val crisis = listOf("kill myself", "killing myself", "want to die", "suicid", "end my life", "hurt myself", "harm myself", "self harm", "me tuer", "envie de mourir", "en finir")
    private val emergency = listOf("chest pain", "chest hurts", "cant breathe", "can t breathe", "cannot breathe", "faint", "passed out", "heart attack", "mal a la poitrine", "douleur poitrine")

    internal fun moveIn(text: String): Exercise? {
        val words = plain(text).split(' ')
        val all = words.joinToString("")
        names.firstOrNull { (n, _) -> n.length >= 5 && n in all }?.let { return it.second }
        // Pairs too: "muscle up", "front lever".
        val pairs = words.zipWithNext { x, y -> x + y }
        return (pairs + words).firstNotNullOfOrNull { nicknames[it] }?.let { ExerciseCatalog.find(it) }
    }

    /** He reads what the athlete typed: first the serious things, then a move, then the topic with the most words in common. */
    fun hear(e: KairoEyes, text: String): KairoLine {
        val t = plain(text)
        if (t.isEmpty()) return hello(e)
        if (crisis.any { it in t }) return KairoLine(
            "crisis", "I'm really glad you said that. I'm only a character in an app, so I can't give you what you need now, and you deserve a real person. Please call someone you trust, or the emergency number where you are, and tell them what you told me. You don't have to carry this alone.",
        )
        if (emergency.any { it in t }) return KairoLine("emergency", "Stop training and sit down. If this is happening now, call the emergency number where you are, or ask someone near you to do it. This is for a doctor, not for me.")
        val words = t.split(' ').toSet()
        val move = moveIn(text)
        val topic = KairoTopic.entries.map { q -> q to q.words.split(' ').count { it in words } }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
        return when {
            topic == KairoTopic.PAIN && words.any { it in PAIN_WORDS } -> answer(e, KairoTopic.PAIN)
            move != null && words.any { it in setOf("many", "best", "record", "combien", "max") } -> e.record(move)
            move != null -> move(e, move)
            topic != null -> answer(e, topic)
            words.any { it in setOf("hi", "hello", "hey", "salut", "salam", "bonjour", "yo", "coucou") } -> KairoLine("hi", "Hey. What's on your mind?", about(KairoTopic.TODAY, KairoTopic.GOAL, KairoTopic.LOW))
            else -> with(e) {
                line(
                    "lost", "That one went over my head. I know training, and that's about it. Try the name of a move, or one of these.",
                    "I didn't get that. Ask me about a move, your week or your goal.", replies = about(KairoTopic.TODAY, KairoTopic.STUCK, KairoTopic.WEEK),
                )
            }
        }
    }

    private val PAIN_WORDS = setOf("hurt", "hurts", "pain", "painful", "injury", "injured", "ache", "douleur", "mal", "blessure", "blesse")
}
