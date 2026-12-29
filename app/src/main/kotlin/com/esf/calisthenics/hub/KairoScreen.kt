package com.esf.calisthenics.hub

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.avatar3d.KairoStage
import com.esf.calisthenics.core.avatar3d.Portrait
import com.esf.calisthenics.core.avatar3d.kairoPicture
import com.esf.calisthenics.core.avatar3d.loft
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.PageWidth
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.closeKeyboard
import com.esf.calisthenics.core.domain.body.Analysis
import com.esf.calisthenics.core.domain.companion.Bond
import com.esf.calisthenics.core.domain.companion.Kairo
import com.esf.calisthenics.core.domain.companion.KairoAct
import com.esf.calisthenics.core.domain.companion.KairoDay
import com.esf.calisthenics.core.domain.companion.KairoEyes
import com.esf.calisthenics.core.domain.companion.KairoLine
import com.esf.calisthenics.core.domain.companion.KairoPlace
import com.esf.calisthenics.core.domain.companion.KairoReply
import com.esf.calisthenics.core.domain.companion.KairoScene
import com.esf.calisthenics.core.domain.companion.KairoSet
import com.esf.calisthenics.core.domain.companion.KairoStory
import com.esf.calisthenics.core.domain.companion.KairoTalk
import com.esf.calisthenics.core.domain.companion.KairoTopic
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.KairoState
import kotlinx.coroutines.launch

internal fun hourNow(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

/** His set of [x], as long as the athlete could do it. */
internal fun setOf(a: Athlete, x: Exercise): KairoSet? = MoveGuides.of(x.id)?.let { KairoSet(x, Kairo.amount(a, x), it.loopMillis) }

/** On Home: what he is doing right now. */
@Composable
fun KairoCard(c: AppContainer, onOpen: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    KairoCardContent(remember(a, g) { KairoDay.now(a, g, c.clock.nowMillis() / DAY_MS, hourNow()) }, g.kairo.metDay > 0, onOpen)
}

@Composable
internal fun KairoCardContent(scene: KairoScene, met: Boolean, onOpen: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(onClickLabel = "Visit Kairo", onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val narrow = com.esf.calisthenics.core.designsystem.isNarrow()
            Portrait(Modifier.size(if (narrow) 40.dp else 58.dp))
            Spacer(Modifier.width(if (narrow) 10.dp else 14.dp))
            Column(Modifier.weight(1f)) {
                Text("DOC KAIRO · ${scene.title.uppercase()}", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                Text(if (met) scene.line else "Somebody lives in this app, and he trains at your level.", fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp)
            }
        }
    }
}

/** The Loft: Kairo trains here, talks with the athlete and plans with them. */
@Composable
fun KairoScreen(c: AppContainer, go: (KairoPlace) -> Unit, onPlay: (Circuit) -> Unit, onPro: () -> Unit, onBack: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    if (!unlocked(c, g, ProFeature.COMPANION)) return KairoLocked(onPro, onBack)
    val an = analysisOf(c, a, g.focus) ?: return
    val scope = rememberCoroutineScope()
    val line by c.kairoLine.collectAsState()
    fun save(change: (KairoState) -> KairoState) { scope.launch { c.growth.update { it.copy(kairo = change(it.kairo)) } } }
    fun say(l: KairoLine, change: (KairoState) -> KairoState = { it }) {
        c.kairoLine.value = l
        save { Kairo.said(change(it), l.id) }
        if (g.kairo.voice) c.voice.say(l.text)
    }
    DisposableEffect(Unit) { onDispose { c.voice.stop() } }
    fun eyes() = KairoEyes(a, g, an, c.clock.nowMillis(), hourNow())
    // What was said stays while the athlete looks at another page or turns the phone, and is new again after a while.
    LaunchedEffect(Unit) {
        val now = c.clock.nowMillis()
        if (c.kairoLine.value == null || now - c.kairoAt > TALK_MS) say(KairoTalk.hello(eyes())) { Kairo.meet(it, now / DAY_MS) }
        c.kairoAt = now
    }
    KairoContent(
        a, g, line, c.clock.nowMillis() / DAY_MS, hourNow(),
        onReply = { r ->
            val e = eyes()
            when (r) {
                is KairoReply.About -> say(KairoTalk.answer(e, r.topic))
                is KairoReply.Feel -> say(KairoTalk.feel(e, r.mood)) { it.copy(mood = r.mood, moodDay = e.day) }
                is KairoReply.Move -> com.esf.calisthenics.core.domain.training.ExerciseCatalog.find(r.exerciseId)?.let { say(KairoTalk.move(e, it)) }
            }
        },
        onAsk = { say(KairoTalk.hear(eyes(), it)) },
        onAct = { when (it) { is KairoAct.Play -> onPlay(it.circuit); is KairoAct.Open -> go(it.place) } },
        onState = ::save, onBack = onBack,
    )
}

private const val TALK_MS = 30 * 60_000L

/** Before Pro: who he is, and what he does. */
@Composable
internal fun KairoLocked(onPro: () -> Unit, onBack: () -> Unit) = Screen(Kairo.TITLE, "Lives in ${Kairo.PLACE}", onBack) {
    kairoPicture("pullup")?.let {
        Image(it, "Kairo at the bar", Modifier.fillMaxWidth().height(com.esf.calisthenics.core.designsystem.shareOfHeight(0.42f, 180.dp, 460.dp)).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    }
    Text("Somebody lives in this app. He has one bar, some floor and a notebook, and he has been waiting for a training partner.", modifier = Modifier.padding(top = 14.dp))
    ProTeaser(
        "Train with Kairo",
        listOf(
            "He shows every move at your level, rep by rep, with your numbers", "He takes turns with you: you work, he does his set in your break",
            "He asks how you feel and plans something that fits", "He answers questions from your own training log", "His story opens as you train together",
        ),
        onPro,
    )
    Text(Kairo.NOTE, color = EsfColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 16.dp))
}

@Composable
internal fun KairoContent(
    a: Athlete, g: GrowthState, line: KairoLine?, day: Long, hour: Int, onReply: (KairoReply) -> Unit, onAsk: (String) -> Unit,
    onAct: (KairoAct) -> Unit, onState: ((KairoState) -> KairoState) -> Unit, onBack: () -> Unit,
) {
    val light = KairoDay.light(hour)
    val scene = remember(a, g.focus, day, hour) { KairoDay.now(a, g, day, hour) }
    val shown = line?.show ?: scene.exercise
    val set = remember(a, shown?.id) { shown?.let { setOf(a, it) } }
    val scroll = rememberScrollState()
    LaunchedEffect(line) { scroll.animateScrollTo(0) }
    val stage = @Composable { m: Modifier ->
        Box(m.background(loft(light).wall)) {
            KairoStage(set, light, Modifier.fillMaxSize())
            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) { Text("← Back", color = Color.White, fontWeight = FontWeight.Bold) }
            Text(
                if (line?.show != null) line.show!!.name else scene.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).widthIn(max = 190.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
    val panel = @Composable { m: Modifier ->
        Column(m.verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 14.dp)) {
            Conversation(line, onReply, onAsk, onAct)
            Together(a, g.kairo, onState)
            Story(a, g.kairo, onState)
            Text(Kairo.NOTE, color = EsfColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 20.dp, bottom = 24.dp))
        }
    }
    val screen = LocalConfiguration.current
    if (screen.screenWidthDp > screen.screenHeightDp && screen.screenWidthDp >= 560) Row(Modifier.fillMaxSize()) {
        stage(Modifier.weight(1f).fillMaxHeight().statusBarsPadding())
        panel(Modifier.weight(1.1f).fillMaxHeight().statusBarsPadding())
    } else BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val high = maxHeight
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            stage(Modifier.fillMaxWidth().height((high * 0.42f).coerceIn(120.dp, 620.dp)))
            panel(Modifier.weight(1f).widthIn(max = PageWidth).fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Conversation(line: KairoLine?, onReply: (KairoReply) -> Unit, onAsk: (String) -> Unit, onAct: (KairoAct) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    val close = closeKeyboard()
    fun ask() { if (words.isNotBlank()) { onAsk(words); words = ""; close() } }
    if (line != null) {
        Text("KAIRO", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Spoken(line)
        line.offer?.let { offer ->
            Button(onClick = { onAct(offer) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text(offer.label, fontWeight = FontWeight.Bold) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            line.replies.forEach { r -> AssistChip(onClick = { onReply(r) }, label = { Text(r.label) }) }
        }
    }
    OutlinedTextField(
        words, { words = it.take(120) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Ask him about training") }, singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { ask() }),
        trailingIcon = { TextButton(onClick = ::ask, enabled = words.isNotBlank()) { Text("Ask", fontWeight = FontWeight.Bold) } },
    )
}

/** His words appear as fast as he says them. The space for all of them is there from the start, so nothing jumps. */
@Composable
private fun Spoken(line: KairoLine) {
    val still = LocalReducedMotion.current
    val upTo = remember(line) { Animatable(if (still) line.text.length.toFloat() else 0f) }
    LaunchedEffect(line) { upTo.animateTo(line.text.length.toFloat(), tween(line.text.length * 22, easing = LinearEasing)) }
    val n = upTo.value.toInt().coerceIn(0, line.text.length)
    Text(
        buildAnnotatedString { append(line.text.take(n)); withStyle(SpanStyle(color = Color.Transparent)) { append(line.text.drop(n)) } },
        fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** How long they train together, and whether he comes along. */
@Composable
private fun Together(a: Athlete, k: KairoState, onState: ((KairoState) -> KairoState) -> Unit) {
    val n = Kairo.together(a, k)
    val bond = Bond.of(n)
    SectionHeader(bond.title)
    Text(bond.detail, color = EsfColors.TextMuted, fontSize = 14.sp)
    ProgressBar(Bond.progress(n), Modifier.padding(top = 8.dp))
    Text(
        "$n workout${if (n == 1) "" else "s"} together" + (bond.next?.let { " · ${it.from - n} more until ${it.title.lowercase()}" } ?: ""),
        color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
    )
    Option("Trains with you", "In every workout he shows the moves and does his own set in your break. After a set the camera filmed, he tells you one thing to do better.", k.partner) { on -> onState { it.copy(partner = on) } }
    Option("Speaks out loud", "With the voice of your phone. Nothing is sent anywhere.", k.voice) { on -> onState { it.copy(voice = on) } }
}

@Composable
private fun Option(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(detail, color = EsfColors.TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(on, onChange, Modifier.padding(start = 12.dp).semantics { contentDescription = title })
    }
}

@Composable
private fun Story(a: Athlete, k: KairoState, onState: ((KairoState) -> KairoState) -> Unit) {
    val n = Kairo.together(a, k)
    var open by rememberSaveable { mutableIntStateOf(0) }
    SectionHeader("His story")
    KairoStory.open(n).forEach { ch ->
        val fresh = ch.number !in k.read
        EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable(onClickLabel = if (open == ch.number) "Close" else "Read") {
            open = if (open == ch.number) 0 else ch.number
            if (fresh) onState { it.copy(read = it.read + ch.number) }
        }) {
            Text("CHAPTER ${ch.number}" + if (fresh) " · NEW" else "", style = MaterialTheme.typography.labelSmall, color = if (fresh) EsfColors.Accent else EsfColors.TextMuted)
            Text(ch.title, fontWeight = FontWeight.Black, fontSize = 17.sp, lineHeight = 22.sp)
            if (open == ch.number) ch.text.forEach { Text(it, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
    KairoStory.next(n)?.let { Text("Chapter ${it.number} opens after ${it.from - n} more workout${if (it.from - n == 1) "" else "s"} together.", color = EsfColors.TextMuted, fontSize = 13.sp) }
}
