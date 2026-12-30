package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.ArcArt
import com.esf.calisthenics.core.designsystem.ArcPlace
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.growth.ArcGoal
import com.esf.calisthenics.core.domain.growth.ArcView
import com.esf.calisthenics.core.domain.growth.ArcWeek
import com.esf.calisthenics.core.domain.growth.TrainingArcs
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.model.ArcKind
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.TrainingArc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY = 86_400_000L
private fun date(day: Long, form: String = "EEE d MMM"): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(form, Locale.ENGLISH))
private fun days(n: Int) = if (n == 1) "1 day" else "$n days"
private fun place(v: ArcView) = ArcPlace(v.weeks.size, v.current, v.along)

/** The line of a tile that opens the page. Null without an arc. */
fun arcLine(growth: GrowthState, athlete: Athlete, today: Long): String? = TrainingArcs.line(growth, athlete, today)

/** Your arc: choosing it, the weeks under way, the day itself and what came of it. [today] is an epoch day. */
@Composable
fun ArcPage(
    athlete: Athlete, growth: GrowthState, today: Long, onSave: (arc: TrainingArc?, past: List<TrainingArc>, xp: Int) -> Unit,
    onPlay: (Circuit) -> Unit, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit,
) {
    // Just closed: its result, before the next one is chosen. The XP is said once, here.
    var closedXp by rememberSaveable { mutableStateOf<Int?>(null) }
    val arc = growth.arc
    val closed = growth.pastArcs.firstOrNull()?.takeIf { closedXp != null }
    when {
        arc != null -> UnderWay(athlete, arc, today, { onSave(it, growth.pastArcs, 0) }, onPlay, onShare, onBack) { result ->
            val c = TrainingArcs.close(athlete, arc, result, today)
            closedXp = c.xp
            onSave(null, TrainingArcs.remember(growth.pastArcs, c.arc), c.xp)
        }
        closed != null -> Closing(athlete, closed, closedXp ?: 0, onShare, onBack) { closedXp = null }
        else -> Setup(athlete, growth, today, onBack) { onSave(it, growth.pastArcs, 0) }
    }
}

// Choosing

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Setup(athlete: Athlete, growth: GrowthState, today: Long, onBack: () -> Unit, onStart: (TrainingArc) -> Unit) {
    val goals = remember(athlete, today) { TrainingArcs.goals(athlete, today * DAY) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var weeks by rememberSaveable { mutableIntStateOf(6) }
    var target by rememberSaveable { mutableStateOf<Int?>(null) }
    var aim by rememberSaveable { mutableIntStateOf(0) }
    var perWeek by rememberSaveable { mutableIntStateOf(3) }
    var why by rememberSaveable { mutableStateOf("") }
    val goal = goals.firstOrNull { "${it.kind}:${it.ref}" == picked }
    val back: () -> Unit = { if (step > 1) step -= 1 else onBack() }
    BackHandler(enabled = step > 1) { step -= 1 }

    if (goal == null || step == 1) return Screen("One goal, one day", "Your arc · 1 of 3", back) {
        ArcArt(ArcPlace(6, 0, 0f), "A chain of six mountain summits at dawn, with a flag on the last one.", pictureSize(0.34f))
        Text("Pick one thing and a day 4 to 8 weeks away. The weeks build up, the last one is lighter, then the day comes.", color = EsfColors.TextMuted, modifier = Modifier.padding(vertical = 10.dp))
        val (skills, numbers) = goals.partition { it.kind == ArcKind.SKILL }
        val choose = { g: ArcGoal -> picked = "${g.kind}:${g.ref}"; target = null; aim = 0; step = 2 }
        SectionHeader("More than your best")
        if (numbers.isEmpty()) Text("Take a level test or log a workout, and your own numbers will be here to build on.", color = EsfColors.TextMuted)
        numbers.forEach { g -> HubTile(g.title, "Your best so far: ${TrainingArcs.amount(g.best, g.unit)}", EsfColors.Accent) { choose(g) } }
        if (skills.isNotEmpty()) {
            var all by rememberSaveable { mutableStateOf(false) }
            SectionHeader("A new skill")
            skills.take(if (all) skills.size else 5).forEach { g -> HubTile(g.title, "Next on your path: ${g.steps.first().exercise.name}, ${TrainingArcs.amount(g.steps.first().goal, g.unit)}", EsfColors.Cyan) { choose(g) } }
            if (!all && skills.size > 5) TextButton(onClick = { all = true }) { Text("Show all ${skills.size}", color = EsfColors.Cyan) }
        }
        Past(growth.pastArcs)
    }

    val aimed = goal.steps.getOrNull(aim)
    val wanted = target ?: TrainingArcs.suggest(goal.best, goal.unit, weeks)
    val arc = TrainingArcs.begin(goal, aimed, wanted, weeks, perWeek, why, today)
    if (step == 2) return Screen(goal.title, "Your arc · 2 of 3", back) {
        SectionHeader("How far away")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrainingArcs.WEEKS.forEach { n -> FilterChip(weeks == n, { weeks = n }, { Text("$n weeks", modifier = Modifier.padding(vertical = 8.dp)) }) }
        }
        Text("Your day would be ${date(arc.day)}. You can move it at any time.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))

        SectionHeader("What to reach")
        if (goal.steps.isEmpty()) {
            Text("Your best so far: ${TrainingArcs.amount(goal.best, goal.unit)}")
            NumberStepper(wanted, { target = it.coerceAtLeast(1) }, goal.unit.short, Modifier.padding(vertical = 8.dp))
            Text("We suggest 2.5% more for each week, and at least ${if (goal.unit.short == "s") "2 seconds" else "1 rep"}. It is a modest rule of ours, not a promise. Change it as you like.", color = EsfColors.TextMuted, fontSize = 13.sp)
        } else {
            Text("The next step on your path is enough for one arc. Aim further if you like.", color = EsfColors.TextMuted)
            goal.steps.forEachIndexed { i, s ->
                FilterChip(aim == i, { aim = i }, { Text("${s.exercise.name}, ${TrainingArcs.amount(s.goal, s.exercise.unit)}", modifier = Modifier.padding(vertical = 8.dp)) })
            }
        }

        SectionHeader("Trainings a week")
        val chosen = TrainingDays.days(athlete).size
        if (chosen > 0) Text("$chosen, from the training days you chose.")
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrainingArcs.PER_WEEK.forEach { n -> FilterChip(perWeek == n, { perWeek = n }, { Text("$n", modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) }) }
        }
        Text("Every workout you finish counts. The other days are for rest.", color = EsfColors.TextMuted, fontSize = 13.sp)
        Main("Next") { step = 3 }
    }

    val v = remember(athlete, arc, today) { TrainingArcs.view(athlete, arc, today) }
    Screen("Why this one?", "Your arc · 3 of 3", back) {
        OutlinedTextField(
            why, { why = it.take(TrainingArcs.WHY_LENGTH) }, Modifier.fillMaxWidth(), placeholder = { Text("In your own words, or leave it empty") }, maxLines = 4,
        )
        Text("For you alone. It stays on this phone and is never on a shared picture.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
        ArcArt(place(v), picture(v), pictureSize(0.36f))
        Numbers(arc)
        Text("${v.weeks.size} weeks, ${v.weeks.first().planned} trainings a week, a lighter last week. The day: ${date(v.day)}.", color = EsfColors.OnBackground)
        Main("Begin today") { onStart(arc) }
    }
}

// Under way

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnderWay(
    athlete: Athlete, arc: TrainingArc, today: Long, onChange: (TrainingArc?) -> Unit, onPlay: (Circuit) -> Unit, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit, onClose: (Int?) -> Unit,
) {
    val v = remember(athlete, arc, today) { TrainingArcs.view(athlete, arc, today) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    Screen(TrainingArcs.title(arc), TrainingArcs.towards(arc)?.let { "Your arc · on the way to $it" } ?: "Your arc", onBack) {
        ArcArt(place(v), picture(v), pictureSize(0.50f))
        LineText(
            when { v.paused -> "The day waits for you"; v.daysToGo == 0 -> "Today is the day"; v.daysToGo < 0 -> "Your day is open"; else -> "${days(v.daysToGo)} to go" },
            Modifier.padding(top = 12.dp), fontSize = 30.sp, color = EsfColors.OnBackground, fontWeight = FontWeight.Black,
        )
        Text(v.week?.let { "Week ${it.number} of ${v.weeks.size} · the day is ${date(v.day)}" } ?: "${v.weeks.size} weeks behind you", color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        val week = v.week
        when {
            v.paused -> EsfCard(Modifier.fillMaxWidth()) {
                Text("You are on a pause", fontWeight = FontWeight.Bold)
                Text("Get well first. The day moves with you, one day for every day of the pause, and the week you were in is still there when you come back.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
            }
            week == null -> TheDay(athlete, arc, today, onClose)
            else -> ThisWeek(athlete, v, week, today, onPlay)
        }
        SectionHeader("The goal")
        EsfCard(Modifier.fillMaxWidth()) {
            Numbers(arc)
            if (arc.why.isNotBlank()) Text("“${arc.why}”", color = EsfColors.OnBackground, lineHeight = 24.sp, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp))
        }
        SectionHeader("The weeks")
        v.weeks.forEachIndexed { i, w -> WeekRow(w, i == v.current, i < v.current) }
        DayRow(v)

        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Share(v.week?.let { "Week ${it.number} of ${v.weeks.size}" } ?: "The day", arc, place(v), "${v.weeks.sumOf { it.done }} days of training so far", onShare)
            OutlinedButton({ moving = !moving; leaving = false }, Modifier.heightIn(min = 48.dp)) { Text(if (moving) "Close" else "Move the day") }
            TextButton({ leaving = !leaving; moving = false }, Modifier.heightIn(min = 48.dp)) { Text("Let this arc go", color = EsfColors.TextMuted) }
        }
        if (moving) EsfCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("The day: ${date(v.day)}", fontWeight = FontWeight.Bold)
            Text("Life moves, so the day can too. The weeks fit themselves around it, and the last one stays lighter.", color = EsfColors.TextMuted, modifier = Modifier.padding(vertical = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-7 to "A week sooner", -1 to "A day sooner", 1 to "A day later", 7 to "A week later").forEach { (n, words) ->
                    val from = maxOf(v.day, today)
                    OutlinedButton({ onChange(TrainingArcs.move(arc, from + n, today)) }, Modifier.heightIn(min = 48.dp), enabled = from + n in today..today + TrainingArcs.MAX_AHEAD) { Text(words) }
                }
            }
        }
        if (leaving) EsfCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Goals change. This arc goes away, your workouts and results all stay.", color = EsfColors.OnBackground)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ leaving = false }, Modifier.heightIn(min = 48.dp)) { Text("Keep it") }
                OutlinedButton({ onChange(null) }, Modifier.heightIn(min = 48.dp)) { Text("Let it go") }
            }
        }
    }
}

@Composable
private fun ThisWeek(athlete: Athlete, v: ArcView, week: ArcWeek, today: Long, onPlay: (Circuit) -> Unit) = EsfCard(Modifier.fillMaxWidth()) {
    val training = remember(athlete, v, today) { TrainingArcs.training(athlete, v, today * DAY) }
    Text("This week: ${week.phase.title}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    Text(week.about, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Marks(week, true)
        Text(if (week.full) "Full: ${week.done} of ${week.planned}. Rest counts too." else "${week.done} of ${week.planned} trainings", modifier = Modifier.padding(start = 10.dp))
    }
    if (training == null) return@EsfCard
    Spacer(Modifier.height(12.dp))
    training.circuit.blocks.forEach { b ->
        b.items.forEach { Text("${b.rounds} x ${TrainingArcs.amount(it.target, it.exercise.unit)} · ${it.exercise.name}", color = EsfColors.OnBackground) }
    }
    training.note?.let { Text(it, color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    Main("Train for it · about ${training.circuit.estimatedMinutes} min") { onPlay(training.circuit) }
}

@Composable
private fun TheDay(athlete: Athlete, arc: TrainingArc, today: Long, onClose: (Int?) -> Unit) = EsfCard(Modifier.fillMaxWidth()) {
    val read = remember(athlete, arc, today) { TrainingArcs.read(athlete, arc, today) }
    val unit = TrainingArcs.unit(arc)
    var result by rememberSaveable(read) { mutableIntStateOf(read ?: arc.start) }
    Text("Warm up well, then one honest try.", fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp)
    if (arc.kind == ArcKind.TEST) Text(AssessmentTest.valueOf(arc.ref).instructions, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
    Text(
        if (read != null) "The app has seen ${TrainingArcs.amount(read, unit)} since your day came. Change it if you did more." else "Not today? The day stays open. When you have done it, put your number here.",
        color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp),
    )
    NumberStepper(result, { result = it }, unit.short, Modifier.padding(top = 10.dp))
    Main("This is my result") { onClose(result) }
    TextButton({ onClose(null) }, Modifier.heightIn(min = 48.dp)) { Text("Finish without a number", color = EsfColors.Cyan) }
    Text(
        if (TrainingArcs.earns(athlete, arc, today)) "${TrainingArcs.XP} XP for finishing, whatever the number is. It never changes your Elo." else "Arcs of four weeks or more, with training in them, also give ${TrainingArcs.XP} XP. Never Elo.",
        color = EsfColors.TextMuted, fontSize = 13.sp,
    )
}

// After it

@Composable
private fun Closing(athlete: Athlete, arc: TrainingArc, xp: Int, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    val v = remember(athlete, arc) { TrainingArcs.view(athlete, arc, arc.closedOn ?: arc.day) }
    val end = ArcPlace(v.weeks.size, v.weeks.size, 1f)
    Screen(TrainingArcs.title(arc), "The end of your arc", onBack) {
        ArcArt(end, "You on the last of ${v.weeks.size} summits, beside the flag, in the morning sun.", pictureSize(0.50f))
        Text(TrainingArcs.words(arc), fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 14.dp))
        EsfCard(Modifier.fillMaxWidth()) {
            Numbers(arc)
            if (xp > 0) Text("+$xp XP for the whole arc", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Share("The end of an arc", arc, end, if (arc.trainings == 1) "1 day of training" else "${arc.trainings} days of training", onShare)
        Main("Choose the next one", onNext)
        Text("No hurry. An easy week in between is a good idea.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Past(past: List<TrainingArc>) {
    if (past.isEmpty()) return
    SectionHeader("Arcs behind you")
    past.forEach { p ->
        val unit = TrainingArcs.unit(p)
        EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(TrainingArcs.title(p), fontWeight = FontWeight.Bold)
            Text("From ${TrainingArcs.amount(p.start, unit)}${p.result?.let { " to ${TrainingArcs.amount(it, unit)}" }.orEmpty()} · ${date(p.closedOn ?: p.day, "d MMM yyyy")}", color = EsfColors.TextMuted, fontSize = 13.sp)
        }
    }
}

// Pieces

@Composable
private fun pictureSize(share: Float) = Modifier.fillMaxWidth().height(shareOfHeight(share, 230.dp, 460.dp)).clip(RoundedCornerShape(22.dp))

private fun picture(v: ArcView): String = "A mountain way with ${v.weeks.size} summits, one for each week, and a flag on the last. " + when {
    v.dayIsHere -> "You stand at the top."
    v.current == 0 && v.along == 0f -> "You are at the beginning."
    else -> "You are on the way to summit ${minOf(v.current + 1, v.weeks.size)}."
}

@Composable
private fun Main(text: String, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp)) { Text(text, fontWeight = FontWeight.Bold) }

/** Start, goal and, on a closed arc, the result, side by side. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(arc: TrainingArc) = FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val unit = TrainingArcs.unit(arc)
    listOfNotNull(Triple("Start", arc.start, EsfColors.OnBackground), Triple("Goal", arc.target, EsfColors.Accent), arc.result?.let { Triple("The day", it, EsfColors.Win) }).forEach { (name, n, color) ->
        Column {
            Text(name.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EsfColors.TextMuted)
            LineText(TrainingArcs.amount(n, unit), fontSize = 26.sp, fontWeight = FontWeight.Black, color = color)
        }
    }
}

/** One mark for each training of the week, filled when it is done. The words beside it say the same. */
@Composable
private fun Marks(w: ArcWeek, now: Boolean) = Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    val color = if (now) EsfColors.Accent else EsfColors.OnBackground.copy(alpha = 0.75f)
    repeat(w.planned) { Box(Modifier.size(12.dp).clip(CircleShape).background(if (it < w.done) color else Color.Transparent).border(1.5.dp, color.copy(alpha = 0.7f), CircleShape)) }
}

@Composable
private fun WeekRow(w: ArcWeek, now: Boolean, behind: Boolean) = Row(
    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (now) EsfColors.SurfaceHigh else EsfColors.Surface).then(if (now) Modifier.border(1.5.dp, EsfColors.Accent, RoundedCornerShape(14.dp)) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    LineText("${w.number}", Modifier.width(26.dp), fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (now) EsfColors.Accent else EsfColors.TextMuted)
    Column(Modifier.weight(1f).padding(end = 8.dp)) {
        Text(w.phase.title, fontWeight = FontWeight.Bold)
        Text("${date(w.from, "d MMM")} to ${date(w.to, "d MMM")}", color = EsfColors.TextMuted, fontSize = 13.sp)
    }
    Column(horizontalAlignment = Alignment.End) {
        // A week behind them shows what was done, never what was not.
        Marks(if (behind) w.copy(planned = w.done) else w, now)
        Text(if (now) "${w.done} of ${w.planned}" else if (!behind) "${w.planned} planned" else if (w.done == 0) "a quiet week" else if (w.done == 1) "1 training" else "${w.done} trainings", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun DayRow(v: ArcView) = Row(
    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(EsfColors.Accent).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text("The day", Modifier.weight(1f), fontWeight = FontWeight.Black, color = EsfColors.OnAccent)
    Text(date(v.day), fontWeight = FontWeight.Bold, color = EsfColors.OnAccent)
}

/** The picture to share: the goal and the way, never the words of "why". */
@Composable
private fun Share(where: String, arc: TrainingArc, place: ArcPlace, trained: String, onShare: (ImageBitmap) -> Unit) {
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    OutlinedButton({
        busy = true
        scope.launch {
            val done = withContext(Dispatchers.Default) { ArcArt.render(measurer, place, TrainingArcs.title(arc), shareLines(where, arc, trained)) }
            busy = false
            onShare(done)
        }
    }, Modifier.heightIn(min = 48.dp), enabled = !busy) { Text("Share the picture") }
}

internal fun shareLines(where: String, arc: TrainingArc, trained: String): List<String> {
    val unit = TrainingArcs.unit(arc)
    val from = TrainingArcs.amount(arc.start, unit)
    return listOf(where, arc.result?.let { "From $from to ${TrainingArcs.amount(it, unit)}" } ?: "From $from towards ${TrainingArcs.amount(arc.target, unit)}", trained)
}
