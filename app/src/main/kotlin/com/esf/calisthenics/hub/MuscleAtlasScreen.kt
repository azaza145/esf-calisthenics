package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.avatar3d.Muscle3D
import com.esf.calisthenics.core.avatar3d.MuscleCamera
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.closeKeyboard
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.BodyArea
import com.esf.calisthenics.core.domain.body.MuscleActions
import com.esf.calisthenics.core.domain.body.MuscleInfo
import com.esf.calisthenics.core.domain.body.MuscleSecrets
import com.esf.calisthenics.core.domain.body.MuscleState
import com.esf.calisthenics.core.domain.body.NextMove
import com.esf.calisthenics.core.domain.body.WakeStep
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.MuscleFocus
import kotlin.math.PI
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DEPTHS = listOf("Surface", "Middle", "Deep", "Bones")

/** Every muscle of the body in 3D and by name, with what it gives, how to feel it and the athlete's own numbers. */
@Composable
fun MuscleAtlasScreen(c: AppContainer, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onBack: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    val scope = rememberCoroutineScope()
    // The muscle another page asked for. Taken once, so that turning the phone keeps what was chosen since.
    var chosen by rememberSaveable { mutableStateOf(c.atlasMuscle.value) }
    LaunchedEffect(Unit) { c.atlasMuscle.value = null }
    MuscleAtlasContent(
        a, g.focus, analysisOf(c, a, g.focus)?.muscles.orEmpty(), unlocked(c, g, ProFeature.NEXT_MOVE), c.clock::nowMillis, chosen, { chosen = it },
        onFocus = { f -> scope.launch { c.growth.update { it.copy(focus = f) } } }, onPlay, onPro, onBack,
    )
}

@Composable
internal fun MuscleAtlasContent(
    a: Athlete, focus: MuscleFocus, muscles: Map<String, MuscleState>, open: Boolean, clock: () -> Long, chosen: String?, onChosen: (String?) -> Unit,
    onFocus: (MuscleFocus) -> Unit, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onBack: () -> Unit,
) {
    val camera = remember { MuscleCamera() }
    var depth by rememberSaveable { mutableIntStateOf(1) }
    var heat by rememberSaveable { mutableStateOf(Heat.NATURAL) }
    val m = chosen?.let { Anatomy.find(it) }
    LaunchedEffect(chosen) { if (m != null) camera.muscle(m.id) }
    BackHandler(m != null) { onChosen(null); camera.whole(camera.orbit.yaw) }
    val tints = remember(heat, muscles, chosen, focus) { MuscleColors.tints(heat, muscles, a.tier, chosen, focus.muscles) }

    val stage = @Composable { modifier: Modifier ->
        Box(modifier.background(MuscleColors.stage)) {
            // The buttons for the sides stand under the body, not on its feet.
            Muscle3D(
                camera, Modifier.fillMaxSize().padding(bottom = 46.dp), tints, depth, chosen,
                if (m == null) "Your muscles in 3D. The list below has them all by name." else "${m.name} on the 3D body", onMuscle = { if (it != null) onChosen(it) },
            )
            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) { Text("← Back", color = Color.White, fontWeight = FontWeight.Bold) }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp, bottom = 40.dp), horizontalAlignment = Alignment.End) {
                DEPTHS.forEachIndexed { i, name -> StageChip(name, depth == i + 1) { depth = i + 1 } }
            }
            Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Front" to 0f, "Side" to PI.toFloat() / 2, "Back" to PI.toFloat()).forEach { (name, yaw) -> StageChip(name, false) { camera.whole(yaw) } }
            }
        }
    }
    val panel = @Composable { modifier: Modifier ->
        Box(modifier) {
            if (m == null) MuscleList(a, muscles, focus, heat, { heat = it }, onChosen)
            else androidx.compose.runtime.key(m.id) {
                MuscleSheet(a, m, muscles[m.id], focus, open, clock, onFocus, onPlay, onPro) { onChosen(null); camera.whole(camera.orbit.yaw) }
            }
        }
    }
    val screen = LocalConfiguration.current
    if (screen.screenWidthDp > screen.screenHeightDp && screen.screenWidthDp >= 560) Row(Modifier.fillMaxSize()) {
        stage(Modifier.weight(1f).fillMaxHeight().statusBarsPadding())
        panel(Modifier.weight(1.1f).fillMaxHeight().statusBarsPadding())
    } else BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val high = maxHeight
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            stage(Modifier.fillMaxWidth().height((high * 0.5f).coerceIn(150.dp, 720.dp)))
            panel(Modifier.weight(1f).widthIn(max = com.esf.calisthenics.core.designsystem.PageWidth).fillMaxWidth())
        }
    }
}

/** All muscles by name, part by part, with a search. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleList(a: Athlete, muscles: Map<String, MuscleState>, focus: MuscleFocus, heat: Heat, onHeat: (Heat) -> Unit, onChosen: (String) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    val close = closeKeyboard()
    val found = remember(words) { Anatomy.search(words) }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp)) {
        item {
            Text("Touch a muscle, or find it by name.", fontWeight = FontWeight.Bold)
            Text("Turn the body with one finger. Zoom with two.", color = EsfColors.TextMuted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Heat.entries.forEach { FilterChip(heat == it, { onHeat(it) }, label = { Text(it.title) }) }
            }
            HeatLegend(heat, Modifier.padding(bottom = 6.dp))
            OutlinedTextField(words, { words = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Search a muscle") }, singleLine = true)
        }
        if (found.isEmpty()) item { Text("No muscle with this name.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 12.dp)) }
        items(BodyArea.entries.filter { area -> found.any { it.area == area } }, key = { it.name }) { area ->
            val here = found.filter { it.area == area }
            Text("${area.title.uppercase()} · ${here.size}", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                here.forEach { m ->
                    AssistChip(
                        onClick = { close(); onChosen(m.id) },
                        label = { Text((if (m.id in focus.muscles) "★ " else "") + m.name) },
                        leadingIcon = MuscleColors.dot(heat, muscles[m.id], a.tier)?.let { color -> { Box(Modifier.size(10.dp).clip(CircleShape).background(color)) } },
                    )
                }
            }
        }
        item {
            Text(
                "3D body: BodyParts3D, © The Database Center for Life Science, licensed under CC Attribution 4.0 International. Cut and coloured for this app.",
                color = EsfColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 24.dp),
            )
        }
    }
}

/** One muscle: what it does and gives, the athlete's numbers, how to feel it, stretch it and train it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleSheet(
    a: Athlete, m: MuscleInfo, s: MuscleState?, focus: MuscleFocus, open: Boolean, clock: () -> Long,
    onFocus: (MuscleFocus) -> Unit, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onClose: () -> Unit,
) {
    var waking by rememberSaveable { mutableStateOf(false) }
    val steps = remember(m.id) { MuscleSecrets.wake(m.id, a) }
    if (waking) return WakeDrill(m, steps, clock) { waking = false }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.name, fontWeight = FontWeight.Black, fontSize = 23.sp, lineHeight = 27.sp)
                Text("${m.latin} · ${m.area.title}", color = EsfColors.TextMuted, fontSize = 13.sp, fontStyle = FontStyle.Italic)
            }
            TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "Back to all muscles" }) { Text("✕", fontSize = 18.sp) }
        }
        Text(m.job, modifier = Modifier.padding(top = 6.dp))
        if (!open) {
            ProTeaser(
                "More about this muscle",
                listOfNotNull(
                    "What a strong one gives you and what a weak one costs", "How to feel it work, and a guided drill to wake it up",
                    "Who works with it and against it, how to stretch it, a fact and its limits", if (m.trains) "Your own numbers and a workout just for it" else null,
                ),
                onPro,
            )
            return@Column
        }
        if (m.trains) {
            Numbers(a, s)
            val mine = m.id in focus.muscles
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                FilterChip(
                    mine, { onFocus(focus.copy(muscles = if (mine) focus.muscles - m.id else focus.muscles + m.id)) }, enabled = mine || focus.muscles.size < MOST_CHOSEN,
                    label = { Text(if (mine) "★ Brought forward" else "☆ Bring it forward") },
                )
            }
            if (!mine && focus.muscles.size >= MOST_CHOSEN) Text("You already bring $MOST_CHOSEN muscles forward. Take one away on the Next Move page first.", color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        Fact("💪 When it is strong", m.strong)
        Fact("⚠ When it is weak or tight", m.weak)
        Fact("🧠 Feel it", m.feel)
        OutlinedButton(onClick = { waking = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
            Text("Wake it up · ${(steps.sumOf { it.seconds } + 30) / 60} min")
        }
        val roles = remember(m.id) { MuscleActions.of(m.id) }
        if (roles.isNotEmpty()) {
            Text("🤝 Who works with it, who against it", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            roles.forEach { r ->
                Text(r.action, fontWeight = FontWeight.SemiBold, color = EsfColors.Cyan, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                if (r.helpers.isNotEmpty()) Text("With: ${MuscleActions.names(r.helpers)}", fontSize = 14.sp)
                if (r.against.isNotEmpty()) Text("Against: ${MuscleActions.names(r.against)}", color = EsfColors.TextMuted, fontSize = 14.sp)
                else if (r.opposite.isNotEmpty()) Text("Against: the same muscles of the other side", color = EsfColors.TextMuted, fontSize = 14.sp)
            }
        }
        Fact("🤸 Stretch it", m.stretch)
        remember(m.id) { Mobility.stretchFor(m.id) }?.let { x ->
            var seen by rememberSaveable(m.id) { mutableStateOf(false) }
            OutlinedButton(onClick = { seen = !seen }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text(if (seen) "Hide it" else "See it: ${x.name}") }
            if (seen) {
                MoveDemo(remember(a) { AvatarEngine.forAthlete(a) }, x, Modifier.fillMaxWidth().height(shareOfHeight(0.27f, 130.dp, 340.dp)).padding(top = 8.dp))
                MoveGuides.of(x.id)?.steps?.forEachIndexed { n, s -> Text("${n + 1}  $s", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        Fact("🔎 Good to know", m.fact)
        Fact("🚧 Its limits", m.limit)
        if (m.trains) {
            val moves = remember(m.id, focus.goal, a) { NextMove.forMuscle(a, m.id, focus, clock()) }
            if (moves.isNotEmpty()) {
                Text("BEST MOVES FOR YOU", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                val look = remember(a) { AvatarEngine.forAthlete(a) }
                var shown by rememberSaveable { mutableStateOf<String?>(null) }
                moves.forEach { x ->
                    val on = shown == x.exercise.id
                    EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable(onClickLabel = if (on) "Hide how it is done" else "See how it is done") { shown = if (on) null else x.exercise.id }) {
                        Text(x.exercise.name, fontWeight = FontWeight.Bold)
                        Text("${x.sets} × ${x.amount} ${x.exercise.unit.short} · rest ${x.restSeconds} s", color = EsfColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(x.why, color = EsfColors.TextMuted, fontSize = 13.sp)
                        if (on && MoveGuides.of(x.exercise.id) != null) MoveDemo(look, x.exercise, Modifier.fillMaxWidth().height(shareOfHeight(0.27f, 130.dp, 340.dp)).padding(top = 8.dp))
                    }
                }
                Button(onClick = { onPlay(NextMove.line(moves)) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 52.dp)) { Text("Train it", fontWeight = FontWeight.Bold) }
                if ((s?.wait ?: 0) > 0) Text("Still tired from your last workouts. Better ${inHours(s!!.wait)}.", color = EsfColors.Gold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            } else Text("No exercise of your level and equipment works it more than as a stabiliser. The drill above does.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 16.dp))
        }
        Text("Knowledge for training, no medical advice. With pain, see a doctor.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 20.dp, bottom = 24.dp))
    }
}

/** The athlete's own numbers for a muscle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(a: Athlete, s: MuscleState?) {
    if (s == null) return
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${NextMove.half(s.week)} set${if (NextMove.half(s.week) == "1") "" else "s"} in 7 days", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(MuscleColors.of(s.state)))
                Text("${s.state.title} · about ${s.ready}%", fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
        ProgressBar(NextMove.share(s, a.tier).toFloat(), Modifier.padding(top = 6.dp), height = 8.dp)
        Text(
            when (s.idleDays) { null -> "It never worked in your log so far."; 0 -> "Last worked today."; 1 -> "Last worked yesterday."; else -> "Last worked ${s.idleDays} days ago." } + if (s.wait > 0) " Ready for hard work ${inHours(s.wait)}." else "",
            color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun Fact(title: String, text: String) {
    Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    Text(text, modifier = Modifier.padding(top = 2.dp))
}

/** Waking a muscle up, step by step, with a clock. A short buzz says that the next step begins. */
@Composable
private fun WakeDrill(m: MuscleInfo, steps: List<WakeStep>, clock: () -> Long, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var endsAt by rememberSaveable { mutableLongStateOf(clock() + 1000L * steps.first().seconds) }
    var now by remember { mutableLongStateOf(clock()) }
    val buzz = LocalHapticFeedback.current
    fun go(to: Int) { step = to; now = clock(); endsAt = now + 1000L * (steps.getOrNull(to)?.seconds ?: 0) }
    KeepScreenOn()
    LaunchedEffect(step) {
        while (step < steps.size) {
            now = clock()
            if (now >= endsAt) { buzz.performHapticFeedback(HapticFeedbackType.LongPress); go(step + 1); break }
            delay(200)
        }
    }
    BackHandler { onDone() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val s = steps.getOrNull(step)
        Text("WAKE UP: ${m.name.uppercase()}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        if (s == null) {
            Text("It is awake", fontWeight = FontWeight.Black, fontSize = 24.sp, lineHeight = 29.sp, modifier = Modifier.padding(top = 10.dp))
            Text("Keep this feeling in the warm-up and in your light sets. On hard reps, think only of the movement.", modifier = Modifier.padding(top = 6.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 52.dp)) { Text("Done", fontWeight = FontWeight.Bold) }
            return@Column
        }
        val left = ((endsAt - now + 999) / 1000).coerceIn(0L, s.seconds.toLong())
        Text("${step + 1} of ${steps.size} · ${s.title}", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 6.dp))
        LineText("$left", fontSize = cappedSp(56f), fontWeight = FontWeight.Black, color = EsfColors.Accent)
        ProgressBar(1f - left / s.seconds.toFloat())
        Text(s.text, fontSize = 17.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Stop") }
            Button(onClick = { go(step + 1) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Next") }
        }
    }
}
