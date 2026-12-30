package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.YearArt
import com.esf.calisthenics.core.designsystem.YearPicture
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.growth.YearHolds
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.HoldRun
import com.esf.calisthenics.core.model.HoldTry
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.YearHold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val lampLight = Color(0xFFFFC77A)
private val ivory = Color(0xFFF6F0E4)
/** Dark behind the words in the corner only, so that the moon and the summit stay bright. */
private fun DrawScope.shade(reach: Float) = scale(1f, 0.55f, Offset.Zero) {
    drawRect(Brush.radialGradient(0f to Color(0xD9060A16), 0.55f to Color(0xA6060A16), 1f to Color.Transparent, center = Offset(reach * 0.12f, 0f), radius = reach), size = Size(size.width, reach))
}
private fun drawing(id: String) = MoveGuides.of(id)?.frames?.firstOrNull()

/** The day on the picture: after the last lamp there is no higher number to reach. */
private fun shownDay(r: HoldRun, today: Long) = YearHolds.number(r, today).coerceAtMost(YearHolds.YEAR)

/**
 * Ten Seconds: one hold, ten seconds a day, 365 lamps up a mountain.
 * [now]: milliseconds of a clock that never jumps. [onSave] is called for every change, also while the clock runs, with the XP to add.
 */
@Composable
fun YearHoldPage(
    state: YearHold?, today: Long, sore: Set<SoreArea>, now: () -> Long,
    onSave: (YearHold, xp: Int) -> Unit, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit,
) {
    // The page is ahead of the file: what was just changed here counts until the file says the same.
    var mine by remember { mutableStateOf<YearHold?>(null) }
    val y = mine ?: state
    fun put(n: YearHold, xp: Int = 0) { mine = n; onSave(n, xp) }
    var countdown by remember { mutableIntStateOf(0) }
    var startedAt by remember { mutableStateOf<Long?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf<YearHolds.Saved?>(null) }

    if (y != null && (countdown > 0 || startedAt != null)) return Clock(
        y, today, now, countdown, startedAt,
        onCount = { countdown = it; if (it == 0) { startedAt = now(); put(YearHolds.begin(y, today)) } },
        onSeen = { put(YearHolds.seen(y, it)) },
        onStop = { countdown = 0; if (startedAt != null) put(YearHolds.stop(y, it)); startedAt = null },
    )
    val waiting = y?.waiting
    if (y != null && waiting != null) return Settle(y, waiting, { put(it) }, {
        saved = YearHolds.save(y).also { put(it.state, it.xp) }
    }, onBack)
    if (y == null || picking) return Pick(y, sore, { put(YearHolds.choose(y, it)); saved = null; picking = false }) { if (picking) picking = false else onBack() }
    Year(y, today, sore, saved, { saved = null; countdown = 3 }, { picking = true }, onShare, onBack)
}

@Composable
private fun Year(y: YearHold, today: Long, sore: Set<SoreArea>, saved: YearHolds.Saved?, onStart: () -> Unit, onPick: () -> Unit, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit) {
    val r = YearHolds.run(y)
    val done = YearHolds.done(r)
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Screen("Ten Seconds", "One hold, a year of days", onBack) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val room = maxWidth
            if (room >= 560.dp) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Picture(r, today, saved?.finished == true, Modifier.width(minOf(shareOfHeight(0.66f, 250.dp, 460.dp) * 0.8f, room * 0.5f)))
                Column(Modifier.weight(1f)) { Today(y, r, today, sore, saved, onStart, onPick) }
            } else Column {
                Picture(r, today, saved?.finished == true, Modifier.widthIn(max = 460.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
                Today(y, r, today, sore, saved, onStart, onPick)
            }
        }
        if (r.days.isNotEmpty()) {
            SectionHeader("In your own numbers")
            EsfCard(Modifier.fillMaxWidth()) {
                Fact(if (done == 1) "Day done" else "Days done", "$done")
                Fact("Seconds held", YearHolds.whole(YearHolds.allTenths(r)))
                Fact("Longest try", "${YearHolds.words(YearHolds.best(r))} s")
                val bests = remember(r) { YearHolds.bests(r) }
                if (bests.size > 1 && bests.last() > bests.first()) BestLine(bests)
            }
            SectionHeader("Marks on the path")
            YearHolds.marks(r).asReversed().forEach { m -> MarkCard(m) }
            YearHolds.next(r)?.let { Text("Next mark: day $it. There is no last date for it.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp)) }
            Button({
                busy = true
                scope.launch {
                    val scene = YearArt.scene(done, YearHolds.held(r, today) >= YearHolds.GOAL, drawing(r.exercise))
                    onShare(withContext(Dispatchers.Default) { YearCard.render(measurer, scene.image, r, today) })
                    busy = false
                }
            }, Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 50.dp), enabled = !busy) { Text("Share this picture", fontWeight = FontWeight.Bold) }
        }
        OutlinedButton(onPick, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Choose another hold") }
        Text("You time this yourself, so it gives a little XP for each finished day and never changes your Elo.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun Picture(r: HoldRun, today: Long, fresh: Boolean, modifier: Modifier) {
    val done = YearHolds.done(r)
    val lit = YearHolds.held(r, today) >= YearHolds.GOAL
    Box(modifier.clip(RoundedCornerShape(22.dp))) {
        YearPicture(
            done, lit, drawing(r.exercise),
            "A mountain ${if (done > 300) "at sunrise" else if (done > 150) "before dawn" else "at night"} with a path to its summit. ${done.coerceAtMost(365)} of 365 lamps are lit, one for each day done. In front, an athlete holds: ${YearHolds.name(r.exercise)}.",
            Modifier.fillMaxWidth().shape(), fresh,
        )
        Column(Modifier.fillMaxWidth().drawBehind { shade(maxOf(size.width * 0.85f, 290.dp.toPx())) }.padding(start = 16.dp, top = 12.dp, end = 72.dp, bottom = 26.dp)) {
            LineText("Day ${shownDay(r, today)}", fontSize = 32.sp, color = ivory, fontWeight = FontWeight.Black)
            LineText("of ${YearHolds.YEAR} · ${YearHolds.name(r.exercise)}", color = ivory, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Today(y: YearHold, r: HoldRun, today: Long, sore: Set<SoreArea>, saved: YearHolds.Saved?, onStart: () -> Unit, onPick: () -> Unit) {
    val c = YearHolds.choice(y.current)
    val held = YearHolds.held(r, today)
    val left = YearHolds.GOAL - held
    val loaded = c?.let { YearHolds.loads(it, sore) }.orEmpty()
    EsfCard(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(if (left <= 0) "Today's lamp is lit" else if (held > 0) "${YearHolds.words(left)} s left today" else "Today: 10 seconds", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black)
        ProgressBar(held / YearHolds.GOAL.toFloat(), Modifier.fillMaxWidth().padding(vertical = 8.dp))
        val tries = r.days.firstOrNull { it.day == today }?.tries.orEmpty()
        Text(
            when {
                tries.isEmpty() -> "In one go or in pieces: 3 + 4 + 3 counts just the same."
                tries.size == 1 -> "One try today: ${YearHolds.words(held)} s."
                tries.size > 6 -> "${tries.size} tries today, ${YearHolds.words(held)} s in all."
                else -> "${tries.joinToString(" + ") { YearHolds.words(it) }} = ${YearHolds.words(held)} s"
            }, color = EsfColors.TextMuted,
        )
        if (saved != null && saved.finished) Text(
            listOfNotNull(saved.mark?.line ?: "Day ${YearHolds.done(r)} is done.", if (saved.xp > 0) "+${saved.xp} XP" else null).joinToString(" "),
            color = EsfColors.Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp),
        )
        if (loaded.isNotEmpty()) {
            Text("This hold loads your ${words(loaded)}, which you marked as sore. Your days wait here for you. Choose a gentler hold for now, or simply rest.", modifier = Modifier.padding(top = 10.dp))
            Button(onPick, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 50.dp)) { Text("Choose a gentler hold", fontWeight = FontWeight.Bold) }
        } else {
            Button(onStart, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 54.dp)) { Text(if (held == 0) "Start the clock" else "One more try", fontWeight = FontWeight.Bold) }
            if (c != null) {
                Text(YearHolds.cue(c, sore) + ".", modifier = Modifier.padding(top = 10.dp))
                Text("Easier, and it counts too: ${c.easier.replaceFirstChar { it.lowercase() }}.", color = EsfColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                if (c.slow) Text(YearHolds.SLOW, color = EsfColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (left > 0 && r.days.isNotEmpty()) Text("A day off takes nothing away. The path goes on where you left it.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun words(areas: Set<SoreArea>) = areas.sorted().map { it.word }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString() + " and " + it.last() }
private fun Modifier.shape() = aspectRatio(YearArt.WIDTH / YearArt.HEIGHT.toFloat())

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), color = EsfColors.TextMuted)
    Text(value, fontSize = 19.sp, fontWeight = FontWeight.Black)
}

/** The longest try so far, day after day. */
@Composable
private fun BestLine(bests: List<Int>) {
    val ink = EsfColors.Accent
    val from = YearHolds.words(bests.first()); val to = YearHolds.words(bests.last())
    Canvas(Modifier.fillMaxWidth().padding(top = 10.dp).height(64.dp).semantics { contentDescription = "Your longest try, from $from seconds on your first day to $to seconds now." }) {
        fun at(i: Int) = Offset(size.width * i / (bests.size - 1), size.height * (1 - 0.92f * bests[i] / bests.last()))
        val line = Path().apply { moveTo(0f, at(0).y); for (i in 1 until bests.size) { lineTo(at(i).x, at(i - 1).y); lineTo(at(i).x, at(i).y) } }
        val under = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(under, Brush.verticalGradient(listOf(ink.copy(alpha = 0.28f), ink.copy(alpha = 0.02f))))
        drawPath(line, ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text("First day $from s", Modifier.weight(1f), color = EsfColors.TextMuted, fontSize = 12.sp)
        Text("Now $to s", color = EsfColors.TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun MarkCard(m: YearHolds.Mark) = EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text("Day ${m.day}", color = EsfColors.Gold, fontWeight = FontWeight.Black)
    Text(m.line, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun Pick(y: YearHold?, sore: Set<SoreArea>, onPick: (String) -> Unit, onBack: () -> Unit) {
    BackHandler(enabled = y != null, onBack = onBack)
    Screen("Choose your hold", "Ten Seconds", onBack) {
        if (y == null) {
            YearPicture(0, false, drawing("plank"), "A mountain at night. A path with 365 dark lamps leads to its summit.", Modifier.widthIn(max = shareOfHeight(0.5f, 170.dp, 325.dp) * 0.8f).fillMaxWidth().align(Alignment.CenterHorizontally).clip(RoundedCornerShape(22.dp)).shape())
            Text("One hold, ten seconds a day. Every day you do lights one of 365 lamps on the way up, and the night slowly turns into morning. Miss a day, or a month, and every lamp stays lit.", modifier = Modifier.padding(top = 12.dp))
        } else Text("Every hold has its own path. The lamps you lit with one stay lit, and you can come back to it whenever you like.", color = EsfColors.TextMuted)
        val offered = YearHolds.offered(sore)
        val not = YearHolds.choices - offered.toSet()
        if (not.isNotEmpty()) Text(
            "Not offered for now, because of your sore ${words(sore)}: ${not.joinToString { it.exercise.name.lowercase() }}. They come back when you say it feels fine again.",
            color = EsfColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp),
        )
        YearHolds.Step.entries.forEach { s ->
            val here = offered.filter { it.step == s }
            if (here.isNotEmpty()) SectionHeader(s.title)
            here.forEach { c ->
                val done = y?.let { YearHolds.done(YearHolds.run(it, c.id)) } ?: 0
                HubTile(c.exercise.name, listOfNotNull(if (done > 0) "$done ${if (done == 1) "day" else "days"} done" else null, YearHolds.cue(c, sore)).joinToString(" · "), if (c.id == y?.current) EsfColors.Gold else EsfColors.Accent) { onPick(c.id) }
            }
            if (here.any { it.slow }) Text("On straight arms: ${here.filter { it.slow }.joinToString { it.exercise.name.lowercase() }}. ${YearHolds.SLOW}", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Counts down, then up. It only looks at [now], so a slow phone shows fewer pictures but never another time. */
@Composable
private fun Clock(y: YearHold, today: Long, now: () -> Long, countdown: Int, startedAt: Long?, onCount: (Int) -> Unit, onSeen: (Int) -> Unit, onStop: (Int) -> Unit) {
    KeepScreenOn()
    val buzz = LocalHapticFeedback.current
    val before = YearHolds.held(YearHolds.run(y), today)
    var tenths by remember { mutableIntStateOf(0) }
    fun read() = startedAt?.let { ((now() - it) / 100).toInt().coerceIn(0, YearHolds.LONGEST) } ?: 0
    LaunchedEffect(countdown) { if (countdown > 0) { delay(1000); if (countdown == 1) buzz.performHapticFeedback(HapticFeedbackType.LongPress); onCount(countdown - 1) } }
    LaunchedEffect(startedAt) {
        var kept = 0
        while (startedAt != null) {
            val old = tenths
            tenths = read()
            if (before + old < YearHolds.GOAL && before + tenths >= YearHolds.GOAL) buzz.performHapticFeedback(HapticFeedbackType.LongPress)
            // Android may close the app in the middle: every five seconds the time so far is written down.
            if (tenths / 50 > kept) { kept = tenths / 50; onSeen(tenths) }
            if (tenths >= YearHolds.LONGEST) return@LaunchedEffect onStop(tenths)
            delay(50)
        }
    }
    BackHandler { onStop(read()) }
    ClockFace(YearHolds.name(y.current), countdown, tenths, before) { onStop(read()) }
}

@Composable
internal fun ClockFace(name: String, countdown: Int, tenths: Int, before: Int, onTap: () -> Unit) {
    val all = before + tenths
    Column(
        Modifier.fillMaxSize().background(EsfColors.Background)
            .clickable(onClickLabel = if (countdown > 0) "Cancel" else "Stop the clock", role = Role.Button, onClick = onTap)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name, color = EsfColors.TextMuted, fontSize = 18.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        Text(if (countdown > 0) "Get into position" else "Hold and breathe", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        LineText(if (countdown > 0) "$countdown" else "${tenths / 10}.${tenths % 10}", fontSize = (shareOfHeight(0.26f, 88.dp, 170.dp).value).sp, color = if (countdown > 0) EsfColors.TextMuted else EsfColors.OnBackground, fontWeight = FontWeight.Black)
        // Ten lamps for the ten seconds of today.
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(10) { i -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (all >= (i + 1) * 10) EsfColors.Gold else EsfColors.OnBackground.copy(alpha = 0.16f))) }
        }
        Text(if (all >= YearHolds.GOAL) "Today's ten seconds are done. Stop when you like." else if (before > 0) "${YearHolds.words(before)} s already done today" else "Ten lamps, ten seconds", color = EsfColors.TextMuted, textAlign = TextAlign.Center)
        Text(if (countdown > 0) "Tap anywhere to cancel" else "Tap anywhere to stop", fontWeight = FontWeight.Bold, color = EsfColors.Accent, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 26.dp))
    }
}

/** The time can be put right before it is written down. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Settle(y: YearHold, t: HoldTry, onChange: (YearHold) -> Unit, onSave: () -> Unit, onBack: () -> Unit) = Screen("How long was it?", YearHolds.name(y.current), onBack) {
    Text(
        if (t.stopped) "You time this yourself, so make it true: take off the time you needed to reach the phone."
        else "The app was closed while the clock was running. The last time it saw is here. Set what you really held.",
        color = EsfColors.TextMuted,
    )
    LineText("${YearHolds.words(t.tenths)} s", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp), fontSize = 72.sp, fontWeight = FontWeight.Black)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-10 to "− 1 s", -5 to "− 0.5 s", 5 to "+ 0.5 s", 10 to "+ 1 s").forEach { (by, label) ->
            OutlinedButton({ onChange(YearHolds.correct(y, by)) }, Modifier.heightIn(min = 48.dp)) { Text(label) }
        }
    }
    Button(onSave, Modifier.fillMaxWidth().padding(top = 18.dp).heightIn(min = 54.dp), enabled = t.tenths > 0) { Text("Save this try", fontWeight = FontWeight.Bold) }
    TextButton({ onChange(YearHolds.drop(y)) }, Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) { Text("Don't count this one", color = EsfColors.TextMuted) }
}

/** The mountain as a picture for a feed (4:5). */
internal object YearCard {
    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun render(measurer: TextMeasurer, picture: ImageBitmap, r: HoldRun, today: Long): ImageBitmap {
        val img = ImageBitmap(WIDTH, HEIGHT)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            drawImage(picture, dstSize = IntSize(WIDTH, HEIGHT), filterQuality = FilterQuality.High)
            shade(900f)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6060A16)), startY = 1180f), Offset(0f, 1180f), Size(size.width, 170f))
            fun text(s: String, x: Float, y: Float, px: Float, color: Color, weight: FontWeight, room: Float) {
                var style = TextStyle(color = color, fontSize = px.sp, fontWeight = weight)
                val wide = measurer.measure(s, style, maxLines = 1, softWrap = false, density = this, layoutDirection = layoutDirection).size.width
                if (wide > room) style = style.copy(fontSize = (px * room / wide).sp)
                drawText(measurer.measure(s, style, maxLines = 1, softWrap = false, density = this, layoutDirection = layoutDirection), topLeft = Offset(x, y))
            }
            text("ESF CALISTHENICS", 60f, 52f, 28f, ivory, FontWeight.Bold, 600f)
            text("Day ${shownDay(r, today)} of ${YearHolds.YEAR}", 60f, 92f, 88f, ivory, FontWeight.Black, 760f)
            text(YearHolds.name(r.exercise), 60f, 204f, 42f, lampLight, FontWeight.Bold, 700f)
            text("${YearHolds.whole(YearHolds.allTenths(r))} seconds held", 60f, 1232f, 44f, ivory, FontWeight.Black, 960f)
            text("Ten seconds a day. Longest try ${YearHolds.words(YearHolds.best(r))} s. Self-timed.", 60f, 1290f, 27f, ivory, FontWeight.Medium, 960f)
        }
        return img
    }
}
