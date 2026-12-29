package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.challenge.FlowIntro
import com.esf.calisthenics.core.designsystem.challenge.FlowLive
import com.esf.calisthenics.core.designsystem.challenge.FlowReview
import com.esf.calisthenics.core.designsystem.challenge.SensorSimulator
import com.esf.calisthenics.core.designsystem.challenge.SimColor
import com.esf.calisthenics.core.domain.challenge.FlowCounter
import com.esf.calisthenics.core.domain.challenge.FlowHistory
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowReplay
import com.esf.calisthenics.core.domain.challenge.FlowSet
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.LiveTrace
import com.esf.calisthenics.core.domain.challenge.PoseMath
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.companion.KairoCoach
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.usecase.WorkoutOutcome
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.feature.assessment.CameraAccess
import com.esf.calisthenics.feature.assessment.CameraPrivacyNote
import com.esf.calisthenics.feature.assessment.PoseFeed
import com.esf.calisthenics.feature.assessment.PoseModel
import com.esf.calisthenics.feature.training.KairoSays
import kotlinx.coroutines.launch

private enum class FlowStep { INTRO, LIVE, REVIEW }

/** Free Flow: train without a plan. The camera recognises the movement and counts it, set after set, until Finish. */
@Composable
fun FreeFlowScreen(c: AppContainer, onHistory: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(FlowStep.INTRO) }
    var simulated by rememberSaveable { mutableStateOf(false) }
    // Null until the draft is read from the phone's storage.
    var loaded by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<FlowDraft?>(null) }
    var saving by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<WorkoutOutcome?>(null) }
    var saved by remember { mutableStateOf<FlowDraft?>(null) }
    LaunchedEffect(Unit) {
        draft = FlowWorkout.resumable(c.drafts.current().flow, c.clock.nowMillis(), c.athleteRepo.current()?.workouts?.maxOfOrNull { it.atMillis })
        loaded = true
    }
    if (!loaded) return
    // Every rep goes to disk at once: a phone short of memory closes the app without a word.
    fun keep(d: FlowDraft?) { draft = d; scope.launch { c.drafts.update { it.copy(flow = d) } } }
    fun change(sets: List<FlowEntry>) = keep(draft?.copy(sets = sets))

    outcome?.let { o -> return Screen("Free Flow", "Saved", onBack) { Saved(o, saved, athleteOf(c), onHistory, onBack) } }
    BackHandler(enabled = step != FlowStep.INTRO) { step = if (step == FlowStep.LIVE && draft?.sets?.isNotEmpty() == true) FlowStep.REVIEW else FlowStep.INTRO }
    when (step) {
        FlowStep.INTRO -> Screen("Free Flow", "No plan, just move", onBack) {
            Text("The camera sees which exercise you do, counts it and marks every rep out of 10. You choose nothing.", modifier = Modifier.padding(bottom = 12.dp))
            FlowIntro(
                open = draft?.sets.orEmpty(), ready = remember { PoseModel.installed(context) },
                onStart = { simulated = false; step = FlowStep.LIVE }, onReview = { step = FlowStep.REVIEW }, onDrop = { keep(null) },
            )
            if (growthOf(c).flow.isNotEmpty()) TextButton(onClick = onHistory) { Text("Your history and form", color = EsfColors.Cyan) }
            if (SensorSimulator.available(context)) TextButton(onClick = { simulated = true; step = FlowStep.LIVE }) { Text("⚙ Simulated training (debug builds only)", color = SimColor) }
            CameraPrivacyNote(Modifier.padding(top = 12.dp))
        }
        FlowStep.LIVE -> Screen("Free Flow", "The camera counts", { step = if (draft?.sets.isNullOrEmpty()) FlowStep.INTRO else FlowStep.REVIEW }) {
            val live: @Composable () -> Unit = { Live(c, draft, simulated, ::keep) { step = FlowStep.REVIEW } }
            if (simulated) live() else CameraAccess(live)
        }
        FlowStep.REVIEW -> Screen("Your flow", "Free Flow", { step = FlowStep.INTRO }) {
            FlowReview(
                draft?.sets.orEmpty(), saving, ::change,
                onSave = {
                    val d = draft
                    val done = d?.let { FlowWorkout.finish(it) }
                    if (d != null && done != null && !saving) {
                        saving = true
                        scope.launch {
                            val o = c.completeWorkout(done.circuit, done.results, done.elapsedSeconds)
                            c.growth.update { FlowHistory.add(it, d) }
                            c.drafts.update { it.copy(flow = null) }
                            saved = d
                            outcome = o
                            // Whoever comes back here from the history finds the start, not an empty list.
                            step = FlowStep.INTRO
                        }
                    }
                },
                onMore = { step = FlowStep.LIVE }, onDrop = { keep(null); step = FlowStep.INTRO }, heightCm = athleteOf(c)?.body?.heightCm,
            )
        }
    }
}

@Composable
private fun Live(c: AppContainer, from: FlowDraft?, simulated: Boolean, keep: (FlowDraft) -> Unit, onFinish: () -> Unit) {
    KeepScreenOn()
    val counter = remember { FlowCounter() }
    val before = remember { from?.sets.orEmpty() }
    val startedAt = remember { from?.startedAt ?: c.clock.nowMillis() }
    var set by remember { mutableStateOf<FlowSet?>(null) }
    var maybe by remember { mutableStateOf<FlowMove?>(null) }
    var done by remember { mutableStateOf(before) }
    var hint by remember { mutableStateOf<String?>("Looking for you…") }
    var error by remember { mutableStateOf<String?>(null) }
    // Upright until the camera says otherwise.
    var shape by remember { mutableFloatStateOf(if (simulated) 1f else 3f / 4f) }

    // Kairo looks at every set that is over: one thing to do better, in his words.
    val g = growthOf(c)
    val coached = unlocked(c, g, ProFeature.COMPANION) && g.kairo.partner
    val advice = remember(done, coached) { if (coached && done.size > before.size) KairoCoach.watched(done.last(), done.size, unlocked(c, g, ProFeature.BIOMECHANICS)) else null }
    LaunchedEffect(advice) { if (advice != null && g.kairo.voice) c.voice.say(advice) }
    DisposableEffect(Unit) { onDispose { c.voice.stop() } }

    // The speed needs a height; without one the page only says up or down.
    val height = athleteOf(c)?.body?.heightCm
    val trace = remember(height) { LiveTrace(height?.let(RepJudge::metres)) }
    var view by remember { mutableStateOf<LiveTrace.View?>(null) }

    fun show() {
        val sets = before + counter.sets.map(FlowWorkout::entry)
        maybe = counter.maybe
        if (counter.set == set && sets == done) return
        set = counter.set
        done = sets
        keep(FlowDraft(startedAt, c.clock.nowMillis(), sets + listOfNotNull(counter.set?.let(FlowWorkout::entry))))
    }
    FlowLive(set, maybe, done, hint, shape, onNext = { counter.next(); show() }, onFinish = { counter.next(); show(); onFinish() }, view = view, heightCm = height) {
        val now = set
        val last = remember(now?.startMs, now?.count) { now?.let { RepJudge.marks(it).lastOrNull() } }
        PoseFeed(if (simulated) FlowReplay::frame else null, onPose = { lm, t, s ->
            shape = s
            view = trace.feed(lm, t, s.toDouble())
            hint = PoseMath.framing(lm).let { if (it.ok) null else it.message }
            if (lm != null) counter.feed(PoseMath.inProportion(lm, s.toDouble()), t)
            show()
        }, onError = { error = it }, view = view, faulty = remember(last) { last?.faults?.map { it.part(now!!.move) }?.toSet().orEmpty() })
    }
    advice?.let { KairoSays(it, Modifier.padding(top = 12.dp)) }
    error?.let { Text(it, color = EsfColors.Loss) }
}

@Composable
private fun ColumnScope.Saved(o: WorkoutOutcome, d: FlowDraft?, a: Athlete?, onHistory: () -> Unit, onBack: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth()) {
        Text("+${o.xp.total} XP", fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
        Text("Streak: ${o.streakDays} ${if (o.streakDays == 1) "day" else "days"}", fontWeight = FontWeight.Bold)
        if (o.levelAfter > o.levelBefore) Text("LEVEL UP! You are level ${o.levelAfter}", color = EsfColors.Accent, fontWeight = FontWeight.Black)
        Text("“${o.message.quote}”", modifier = Modifier.padding(top = 10.dp))
    }
    // The set with the best marks leaves its print here. The others are in the history.
    val best = remember(d) { d?.sets.orEmpty().filter { it.form?.print != null }.maxByOrNull { RepJudge.average(it.form!!) ?: 0 } }
    val move = best?.let { FlowWorkout.move(it.move) }
    if (a != null && best != null && move != null) {
        SectionHeader("Your movement print")
        Text("Your joints drew this. Every set leaves another one.", color = EsfColors.TextMuted)
        PrintCard(a, move, best.count, best.form!!, d!!.savedAt)
    }
    Button(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("Done", fontWeight = FontWeight.Bold) }
    OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("See your history and form") }
}
