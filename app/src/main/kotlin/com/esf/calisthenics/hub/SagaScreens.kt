package com.esf.calisthenics.hub

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.body.InsideBody
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.YearHolds
import com.esf.calisthenics.core.domain.story.Comebacks
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.GrowthState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The athlete's own saga: these pages with what is saved on the phone. The pages themselves take plain values. */

/** Null until the file is read: an empty state would show the first page of somebody new for a moment. */
@Composable
private fun savedGrowth(c: AppContainer): GrowthState? = remember(c) { c.growth.growth }.collectAsState(null).value

/** Saves in the order asked, and also when the page is left at once. */
private fun CoroutineScope.keep(block: suspend () -> Unit) = launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { block() } }

private suspend fun AppContainer.gain(xp: Int) {
    if (xp > 0) athleteRepo.current()?.let { athleteRepo.save(it.copy(totalXp = it.totalXp + xp)) }
}

private fun CoroutineScope.sharePicture(context: Context, picture: ImageBitmap, name: String, words: String) = launch {
    val uri = withContext(Dispatchers.Default) { ShareCard.save(context, picture.asAndroidBitmap(), name) }
    ShareCard.share(context, uri, "image/png", "$words With ESF Calisthenics.")
}

@Composable
fun ArcScreen(c: AppContainer, onPlay: (Circuit) -> Unit, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = savedGrowth(c) ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ArcPage(
        athlete, g, c.clock.nowMillis() / DAY_MS,
        onSave = { arc, past, xp -> scope.keep { c.growth.update { it.copy(arc = arc, pastArcs = past) }; c.gain(xp) } },
        onPlay = onPlay, onShare = { scope.sharePicture(context, it, "esf_arc.png", "My training arc.") }, onBack = onBack,
    )
}

@Composable
fun YearHoldScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = savedGrowth(c) ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    YearHoldPage(
        g.yearHold, c.clock.nowMillis() / DAY_MS, athlete.sore.keys, SystemClock::elapsedRealtime,
        onSave = { y, xp -> scope.keep { c.growth.update { it.copy(yearHold = y) }; c.gain(xp) } },
        onShare = { scope.sharePicture(context, it, "esf_ten_seconds.png", "One hold, ten seconds a day, for a year.") }, onBack = onBack,
    )
}

@Composable
fun ChapterScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = savedGrowth(c) ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    ChapterPage(athlete, g, c.clock.nowMillis() / DAY_MS, onShare = { scope.sharePicture(context, it, "esf_chapter.png", "My training week as a manga page.") }, onBack = onBack)
}

@Composable
fun ComebackScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = savedGrowth(c) ?: return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // As it was when the page was opened: the new marks are drawn once, then count as seen.
    val seen = remember { g.comebacksSeen }
    val all = remember(athlete, g.copy(comebacksSeen = 0)) { Comebacks.of(athlete, g) }
    LaunchedEffect(all.size) { if (g.comebacksSeen != all.size) c.growth.update { it.copy(comebacksSeen = all.size) } }
    ComebackPage(all, athlete.name, onShare = { scope.sharePicture(context, it, "esf_comebacks.png", "I got back up ${all.size} time${if (all.size == 1) "" else "s"}.") }, onBack = onBack, seen = seen)
}

@Composable
fun InsideScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val layers = remember(athlete) { InsideBody.of(athlete, c.clock.nowMillis()) }
    InsidePage(layers, onBack = onBack)
}

/** What the hold of the year says today. */
private fun tenLine(g: GrowthState, today: Long): String {
    val y = g.yearHold ?: return "One hold, ten seconds a day, for a year"
    val run = YearHolds.run(y)
    val held = YearHolds.held(run, today)
    val left = if (held >= YearHolds.GOAL) "done for today" else "${YearHolds.words(YearHolds.GOAL - held)} s to go today"
    return "${YearHolds.name(run.exercise)} · day ${YearHolds.number(run, today)} of 365 · $left"
}

/** The Hub's section about the athlete's own road. */
@Composable
internal fun SagaTiles(a: Athlete, g: GrowthState, now: Long, go: (String) -> Unit) {
    val today = now / DAY_MS
    val marks = remember(a, g) { Comebacks.of(a, g).size }
    SectionHeader("Your saga")
    HubTile("Your arc", arcLine(g, a, today) ?: "One goal, one day, a few weeks to get there", EsfColors.Accent) { go(HubRoutes.ARC) }
    HubTile("Ten Seconds", tenLine(g, today), EsfColors.Gold) { go(HubRoutes.TEN) }
    HubTile("Your chapter", "Your training week, told as a manga page", EsfColors.Sakura) { go(HubRoutes.CHAPTER) }
    HubTile("Comebacks", if (marks == 0) "A notebook that counts the times you got back up" else "You got back up $marks time${if (marks == 1) "" else "s"}", EsfColors.Win) { go(HubRoutes.COMEBACKS) }
    HubTile("Inside you", "From the skin to the cell: what training changes", EsfColors.Loss) { go(HubRoutes.INSIDE) }
    HubTile("The Yard", "A park with bars, in today's season and light", EsfColors.Cyan) { go(HubRoutes.YARD) }
}

/** Home: the arc and today's ten seconds, one line each. */
@Composable
fun SagaHomeCard(c: AppContainer, go: (String) -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = savedGrowth(c) ?: return
    val today = c.clock.nowMillis() / DAY_MS
    Spacer(Modifier.height(12.dp))
    EsfCard(Modifier.fillMaxWidth()) {
        SagaLine("Your arc", arcLine(g, athlete, today) ?: "Pick one goal and a day to get there") { go(HubRoutes.ARC) }
        SagaLine("Ten Seconds", tenLine(g, today)) { go(HubRoutes.TEN) }
    }
}

@Composable
private fun SagaLine(title: String, line: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Black)
            Text(line, color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        Text("›", fontSize = 22.sp, lineHeight = 26.sp, color = EsfColors.Accent, modifier = Modifier.padding(start = 10.dp))
    }
}
