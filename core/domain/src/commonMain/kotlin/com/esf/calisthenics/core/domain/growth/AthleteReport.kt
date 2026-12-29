package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.JointRead
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import kotlin.math.roundToInt

/**
 * Everything the app really knows about an athlete's training, in one paper for a coach, a club or a sponsor.
 * It is made to be handed over, so age, height, weight, sore joints and pauses are not in it. It says what is measured and what is estimated.
 */
object AthleteReport {
    /** [share]: a bar from 0 to 1 beside the line, or null. */
    data class Line(val text: String, val share: Float? = null)
    data class Section(val title: String, val lines: List<Line>, /** Where these numbers come from. */ val source: String)

    private const val MONTH_MS = 30 * DAY_MS

    fun of(a: Athlete, g: GrowthState, now: Long): List<Section> = buildList {
        val passport = Passports.of(a, g)
        val month = a.workouts.filter { it.atMillis in now - MONTH_MS..now }
        add(Section("The athlete", listOfNotNull(
            Line("${a.name} · passport ${passport.number}"),
            Line("Level: ${a.tier.displayName}${if (a.verified) ", verified in a live test" else ", not verified yet"}"),
            Line("Elo ${a.rating}, ${EloTitle.of(a.rating).displayName}. Highest: ${a.peakRating}"),
            Line("Last 30 days: ${month.size} workout${if (month.size == 1) "" else "s"}. All time: ${a.workouts.size}"),
        ), "The athlete's own log on their phone. Rivals behind the Elo are simulated."))

        val test = a.verification ?: a.assessment
        if (test != null) add(Section("Level test", test.scores.map { Line("${it.test.title}: ${it.raw.toInt()} ${it.test.unit.short}", (it.score / 100).toFloat().coerceIn(0f, 1f)) },
            if (a.verification != null) "Done live in front of the app. The bar is the score out of 100." else if (test.estimated) "Estimated from a few questions, not tested." else "Entered by the athlete. The bar is the score out of 100."))

        val best = ExerciseProgress.trained(a).filter { it.best != null }.take(12)
        if (best.isNotEmpty()) add(Section("Best sets", best.mapNotNull { s ->
            val x = ExerciseCatalog.find(s.exerciseId) ?: return@mapNotNull null
            val unit = if (x.unit == MeasureUnit.SECONDS) "s" else "reps"
            Line("${x.name}: ${s.best} $unit" + s.heaviestKg?.let { " · heaviest ${GearFit.kg(it)}" }.orEmpty() + s.gain?.takeIf { it != 0 }?.let { " · ${if (it > 0) "+" else ""}$it since the first session" }.orEmpty() + " · ${s.sessions} session${if (s.sessions == 1) "" else "s"}")
        }, "Written down after each round, or counted by the phone."))

        val n = NextMove.analyse(a, g.focus, now)
        if (n.games > 0) {
            add(Section("This week, by part of the body", n.teams.map { Line("${it.team.title}: ${NextMove.half(it.week)} sets, a good week is ${it.target.roundToInt()}", it.share.toFloat()) },
                "Sets of the last 7 days. A muscle that helps counts half. The target is an estimate for this level."))
            add(Section("Balance", n.duels.map { d -> Line("${d.first} ${NextMove.half(d.a)} : ${NextMove.half(d.b)} ${d.second}" + if (d.even) ", even" else ". ${d.advice}") }, "Sets of each side in the same time."))
            if (n.stuck.isNotEmpty()) add(Section("Standing still", n.stuck.map { Line("${it.exercise.name}: ${it.best} for ${it.sessions} sessions. ${it.advice}") }, "The best set hasn't grown over these sessions."))
            if (n.moves.isNotEmpty()) add(Section("What to do next", n.moves.map { Line("${it.exercise.name}, ${it.sets} × ${it.amount}, rest ${it.restSeconds} s. ${it.why}") }, "Suggested by the app from the numbers above. A coach who sees the athlete knows more."))
        }

        val form = FlowHistory.moves(g).mapNotNull { m ->
            val day = FlowHistory.days(g, m).last()
            val f = day.sets.mapNotNull { it.form }.maxByOrNull { it.ms.size } ?: return@mapNotNull null
            val pace = FlowForm.pace(f)?.let { ", one rep every ${(it * 10).roundToInt() / 10.0} s" }.orEmpty()
            Line("${m.title}: best set ${day.best}$pace. " + RepJudge.average(f)?.let { "Average mark ${RepJudge.words(it)} out of 10. " }.orEmpty() + (f.joints?.let { j -> listOfNotNull(JointRead.angles(j)?.let { "$it." }) + JointRead.notes(m, j).map { it.text } }.orEmpty() + FlowForm.notes(m, f).map { it.text }).joinToString(" "))
        }
        if (form.isNotEmpty()) add(Section("Form in the last training", form, "Seen by one camera. Reps are compared with each other inside one set, not with a perfect one. Angles are rounded to ten degrees and can be 15 to 30 degrees off: good for following a set, not for a diagnosis."))

        val judged = g.matchResults.filter { it.proves }
        if (judged.isNotEmpty()) add(Section("Judged matches", judged.take(12).map { Line("${it.match}: #${it.rank} of ${it.of}, ${it.points} points, judge ${it.judge}") }, "Each result is signed by the judge's phone. The athlete can show the code."))
        if (passport.stamps.isNotEmpty()) add(Section("Passport stamps", passport.stamps.map { Line("${it.title}: ${it.detail}") }, "Earned in the app."))
    }

    const val FOOTER = "Made by the ESF Calisthenics app from the athlete's own phone. Not a medical document."
}
