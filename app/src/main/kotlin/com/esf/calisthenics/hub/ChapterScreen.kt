package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.MangaArt
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.story.WeekChapter
import com.esf.calisthenics.core.domain.story.WeekChapters
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Local time minus UTC: a training at 7 in the morning is told at 7 in the morning. */
private val localOffset: (Long) -> Int = { java.util.TimeZone.getDefault().getOffset(it) }

/** A picture made away from the thread that draws. Null while it is being drawn. */
@Composable
private fun drawn(vararg keys: Any?, make: (TextMeasurer) -> ImageBitmap): ImageBitmap? {
    // No cache, because one is not made for several threads.
    val words = rememberTextMeasurer(0)
    return produceState<ImageBitmap?>(null, *keys) { value = null; value = withContext(Dispatchers.Default) { make(words) } }.value
}

/** The athlete's training weeks, each one a manga page. A tap on a panel opens it large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChapterPage(athlete: Athlete, growth: GrowthState, today: Long, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit) {
    val weeks = remember(athlete, growth, today) { WeekChapters.weeks(athlete, growth, today, localOffset) }
    var week by rememberSaveable { mutableStateOf<Long?>(null) }
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val at = weeks.indexOf(week).coerceAtLeast(0)
    val chapter = remember(weeks, at) { weeks.getOrNull(at)?.let { WeekChapters.of(athlete, growth, it, today, localOffset) } } ?: return Blank(onBack)
    val zoomed = open?.takeIf { it in chapter.panels.indices }
    BackHandler(enabled = zoomed != null) { open = null }
    if (zoomed != null) return OnePanel(athlete, chapter, zoomed, { open = it }) { open = null }

    val picture = drawn(athlete, chapter) { words -> AvatarEngine.forAthlete(athlete).let { MangaArt.render(chapter, it, AnimeEngine.look(it), words) } }
    Screen("Your chapter", "Chapter ${chapter.number} · ${chapter.dates}", onBack) {
        Text(if (chapter.running) "Your week, drawn from your own trainings. It is still being written." else "Your week, drawn from your own trainings.", color = EsfColors.TextMuted)
        Paper(
            picture, "Manga page, chapter ${chapter.number}: ${chapter.title}. ${chapter.panels.size} panels. The same story is written below.",
            Modifier.align(Alignment.CenterHorizontally).pointerInput(chapter) { detectTapGestures { p -> MangaArt.panelAt(chapter, p.x / size.width, p.y / size.height)?.let { open = it } } },
        )
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (at < weeks.lastIndex) OutlinedButton(onClick = { week = weeks[at + 1] }, Modifier.heightIn(min = 48.dp)) { Text("← Chapter ${chapter.number - 1}") }
            Button(onClick = { picture?.let(onShare) }, Modifier.heightIn(min = 48.dp), enabled = picture != null) { Text("Share this page", fontWeight = FontWeight.Bold) }
            if (at > 0) OutlinedButton(onClick = { week = weeks[at - 1] }, Modifier.heightIn(min = 48.dp)) { Text("Chapter ${chapter.number + 1} →") }
        }
        Text("Nothing leaves your phone until you share it. The page shows your trainings and a drawing of your athlete, never your name, photo, age or weight.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text(chapter.title, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
        chapter.panels.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Show this panel large") { open = i }.heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.widthIn(min = 28.dp), fontWeight = FontWeight.Black, color = if (p.importance == 3) EsfColors.Gold else EsfColors.TextMuted)
                Text(p.said, Modifier.weight(1f), color = EsfColors.OnBackground)
            }
        }
    }
}

@Composable
private fun Paper(picture: ImageBitmap?, says: String, modifier: Modifier = Modifier) = Box(
    modifier.padding(top = 12.dp).widthIn(max = 520.dp).fillMaxWidth().aspectRatio(MangaArt.WIDTH.toFloat() / MangaArt.HEIGHT).semantics { contentDescription = says },
    contentAlignment = Alignment.Center,
) { if (picture != null) Image(picture, null, Modifier.fillMaxSize()) else Text("Drawing your page…", color = EsfColors.TextMuted) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnePanel(athlete: Athlete, chapter: WeekChapter, index: Int, onOpen: (Int) -> Unit, onBack: () -> Unit) {
    val p = chapter.panels[index]
    val picture = drawn(athlete, chapter, index) { words -> AvatarEngine.forAthlete(athlete).let { MangaArt.panel(chapter, index, it, AnimeEngine.look(it), words) } }
    Screen(chapter.title, "Chapter ${chapter.number} · Panel ${index + 1} of ${chapter.panels.size}", onBack) {
        val tall = shareOfHeight(.5f, 200.dp, 620.dp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val room = maxWidth
            val aspect = picture?.let { it.width.toFloat() / it.height } ?: (maxWidth / tall)
            // A wide panel is drawn as high as a page allows, and slides sideways.
            val high = if (maxWidth / aspect > tall) tall else minOf(tall, maxWidth / aspect * 1.9f)
            Column {
                Box(Modifier.fillMaxWidth().height(high).horizontalScroll(rememberScrollState()).semantics { contentDescription = "Panel ${index + 1}: ${p.said}" }) {
                    picture?.let { Image(it, null, Modifier.height(high).width(high * aspect), contentScale = ContentScale.Fit) }
                }
                if (picture != null && high * aspect > room + 2.dp) Text("Slide it to see the rest.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Text(p.said, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground, modifier = Modifier.padding(top = 14.dp))
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (index > 0) OutlinedButton(onClick = { onOpen(index - 1) }, Modifier.heightIn(min = 48.dp)) { Text("Panel before") }
            if (index < chapter.panels.lastIndex) Button(onClick = { onOpen(index + 1) }, Modifier.heightIn(min = 48.dp)) { Text("Next panel", fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onBack, Modifier.heightIn(min = 48.dp)) { Text("Whole page") }
        }
    }
}

/** Nothing to tell yet: the page is still in pencil. */
@Composable
private fun Blank(onBack: () -> Unit) {
    val picture = drawn { MangaArt.blank(it) }
    Screen("Your chapter", "Not inked yet", onBack) {
        Text("Every training week becomes a manga page: the first training, the hardest set, the days of rest. Only with what really happened.", color = EsfColors.TextMuted)
        Paper(picture, "A manga page in pencil. Chapter 1 starts with your next training.", Modifier.align(Alignment.CenterHorizontally))
    }
}
