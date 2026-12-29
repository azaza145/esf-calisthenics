package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.LiveTestPanel
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.challenge.SimulatorPanel
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.feature.assessment.CameraPrivacyNote
import com.esf.calisthenics.feature.assessment.CameraVerifiedPanel
import com.esf.calisthenics.feature.assessment.PoseModel
import com.esf.calisthenics.feature.assessment.poseExerciseFor
import kotlinx.coroutines.launch

/**
 * The organizer's phone is the judge of an event: it stands on the floor, the athletes come one after the other, it counts
 * every one of them with the same rules, and the ranking grows on the same page. Nobody else needs the app.
 */
@Composable
internal fun JudgeScreen(c: AppContainer, e: OwnEvent, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    // The athlete in front of the phone, and what was counted until the organizer has decided.
    var now by rememberSaveable { mutableStateOf<String?>(null) }
    var value by rememberSaveable { mutableStateOf<Int?>(null) }
    var measured by rememberSaveable { mutableStateOf(false) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    // Who was called before the end of the event still counts.
    var calledAt by rememberSaveable { mutableLongStateOf(0L) }
    fun change(f: (OwnEvent) -> OwnEvent) { scope.launch { c.growth.update { g -> g.ownEvents.firstOrNull { it.id == e.id }?.let { OwnEvents.save(g, f(it)) } ?: g } } }
    fun call(name: String?) { now = name; value = null; attempt++; calledAt = c.clock.nowMillis() }
    KeepScreenOn()
    val athlete = now
    val result = value
    BackHandler(enabled = athlete != null) { call(null) }
    when {
        athlete == null -> Screen(e.name, "Judge · ${e.test.title}", onBack) {
            if (OwnEvents.isOpen(e, c.clock.nowMillis())) Athletes(e, onAdd = { text -> change { OwnEvents.enqueue(it, text) } }, onRemove = { n -> change { OwnEvents.dequeue(it, n) } }, onCall = ::call)
            else Text("This event is over.", color = EsfColors.TextMuted)
            Scores(e)
        }
        result == null -> Screen("Now", e.test.title, { call(null) }) {
            Turn(athlete)
            key(attempt) { Count(c, e, athlete, attempt, { yes -> change { OwnEvents.camera(it, athlete, yes) } }) { v, byCamera -> value = v; measured = byCamera } }
            val others = e.queue.filterNot { it.equals(athlete, ignoreCase = true) }
            if (others.size < e.queue.size && others.isNotEmpty()) TextButton(onClick = { change { OwnEvents.later(it, athlete) }; call(others.first()) }) {
                Text("Not here yet? Call ${others.first()} first", color = EsfColors.TextMuted)
            }
        }
        else -> Screen("Result", e.test.title, { call(null) }) {
            Turn(athlete)
            // Decided for the athlete after them in the list, before this one leaves it.
            val after = e.queue.filterNot { it.equals(athlete, ignoreCase = true) }
            Decision(
                e, athlete, result, measured, after.firstOrNull(),
                onCount = { next -> val at = calledAt; change { OwnEvents.judge(it, athlete, result, measured, at) }; call(next) },
                onAgain = { call(athlete) },
                onNoResult = { change { OwnEvents.dequeue(it, athlete) }; call(null) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Athletes(e: OwnEvent, onAdd: (String) -> Unit, onRemove: (String) -> Unit, onCall: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Text("Put the phone on the floor, 2–3 m from the athlete, and leave it there. It counts for everyone with the same rules.", color = EsfColors.TextMuted)
    e.queue.firstOrNull()?.let { first ->
        Button(onClick = { onCall(first) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 60.dp)) { LineText("Call $first", fontSize = 18.sp, fontWeight = FontWeight.Black) }
    }
    SectionHeader("Waiting (${e.queue.size})")
    OutlinedTextField(name, { name = it.take(2_000) }, label = { Text("Names of the athletes") }, modifier = Modifier.fillMaxWidth())
    Text("One name, or a whole list with commas or one per line.", color = EsfColors.TextMuted, fontSize = 12.sp)
    OutlinedButton(onClick = { onAdd(name); name = "" }, enabled = name.isNotBlank(), modifier = Modifier.padding(vertical = 6.dp)) { Text("Add") }
    e.queue.forEach { n ->
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center) {
            Text(n, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
            Row {
                TextButton(onClick = { onCall(n) }) { Text("Call", color = EsfColors.Accent) }
                TextButton(onClick = { onRemove(n) }) { Text("Remove", color = EsfColors.Loss) }
            }
        }
    }
}

/** Whose turn it is, to be read from a few metres. */
@Composable
private fun Turn(athlete: String) = LineText(athlete, fontSize = 34.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)

/** The ranking so far, large enough to show to the people around. */
@Composable
private fun ColumnScope.Scores(e: OwnEvent) {
    SectionHeader("Ranking")
    val ranking = OwnEvents.ranking(e)
    if (ranking.isEmpty()) Text("Nobody yet.", color = EsfColors.TextMuted)
    ranking.forEach { r ->
        RankingLine("${OwnEvents.rank(e, r.who) ?: 0}", r.name, "${r.value} ${e.test.unit.short}${how(r)}", big = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Count(c: AppContainer, e: OwnEvent, athlete: String, attempt: Int, onAnswer: (Boolean) -> Unit, onDone: (Int, Boolean) -> Unit) {
    val context = LocalContext.current
    // The camera rules have no burpee: there the organizer taps.
    val cameraFits = e.test != AssessmentTest.BURPEES_3MIN && remember { PoseModel.installed(context) }
    var camera by rememberSaveable { mutableStateOf(cameraFits) }
    val allowed = OwnEvents.mayFilm(e, athlete)
    if (cameraFits && camera && !allowed) return AskForTheCamera(athlete, onYes = { onAnswer(true) }, onNo = { onAnswer(false); camera = false })
    if (cameraFits) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(camera, { camera = true }, label = { Text("Camera") })
        FilterChip(!camera, { camera = false }, label = { Text("I tap to count") })
    }
    if (camera && cameraFits) {
        CameraVerifiedPanel("judge-${e.id}-$athlete-$attempt", poseExerciseFor(e.test), null, null, { onDone(it.value.toInt(), !it.simulated) }, { camera = false })
        TextButton(onClick = { onAnswer(false); camera = false }) { Text("$athlete doesn't want the camera any more", color = EsfColors.TextMuted) }
        SimulatorPanel(SensorMode.CAMERA, Modifier.padding(top = 12.dp))
    } else LiveTestPanel(test = e.test, now = c.clock::nowMillis, onConfirm = { onDone(it.toInt(), false) })
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text(e.test.instructions, color = EsfColors.TextMuted) }
}

/** The phone isn't the athlete's own, so Android's question went to somebody else. This one is for them. */
@Composable
internal fun ColumnScope.AskForTheCamera(athlete: String, onYes: () -> Unit, onNo: () -> Unit, no: String = "No, count by tapping", note: String = "You can change it at any time, and both ways count the same in the ranking.") {
    EsfCard(Modifier.fillMaxWidth()) {
        Text("$athlete, may the camera count you?", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp)
        CameraPrivacyNote(Modifier.padding(top = 8.dp))
        Text("Your name and result go in the ranking, which the organizer can send to others. Under 18, a parent or guardian answers.", modifier = Modifier.padding(top = 8.dp))
    }
    Button(onClick = onYes, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 60.dp)) { Text("Yes, use the camera", fontWeight = FontWeight.Black) }
    OutlinedButton(onClick = onNo, modifier = Modifier.fillMaxWidth()) { Text(no) }
    Text("Show this to the athlete. $note", color = EsfColors.TextMuted, fontSize = 13.sp)
}

@Composable
private fun ColumnScope.Decision(e: OwnEvent, athlete: String, value: Int, measured: Boolean, next: String?, onCount: (String?) -> Unit, onAgain: () -> Unit, onNoResult: () -> Unit) {
    val best = e.results.firstOrNull { it.who == OwnEvents.guest(e, athlete) }?.value
    EsfCard(Modifier.fillMaxWidth()) {
        LineText("$value ${e.test.unit.short}", fontSize = 54.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent)
        Text(if (measured) "Counted by the camera" else "Counted by tapping", color = EsfColors.TextMuted)
        best?.let { Text(if (value > it) "Better than before: $it" else "Best so far: $it. The best try counts.", fontWeight = FontWeight.Bold) }
    }
    if (value > 0) {
        Button(onClick = { onCount(next) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 60.dp)) {
            LineText(if (next == null) "It counts" else "It counts · call $next", fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
        if (next != null) OutlinedButton(onClick = { onCount(null) }, modifier = Modifier.fillMaxWidth()) { Text("It counts, then show the ranking") }
    }
    OutlinedButton(onClick = onAgain, modifier = Modifier.fillMaxWidth()) { Text("Do it again") }
    TextButton(onClick = onNoResult) { Text("No result", color = EsfColors.Loss) }
}
