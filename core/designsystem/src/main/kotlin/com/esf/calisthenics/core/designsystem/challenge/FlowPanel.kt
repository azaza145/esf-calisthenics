package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.CompactStepper
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowSet
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.domain.challenge.LiveTrace
import com.esf.calisthenics.core.domain.challenge.PocketCue
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.model.FlowEntry

private val HOW = listOf(
    "Phone on the floor or against a wall, 2–3 m away. The side of your body faces it.",
    "Your whole body stays in the picture, feet too.",
    "Move. It beeps on every rep, and the first two reps of a set count together.",
    "Another exercise? Tap Next, or just start it: a new set begins by itself.",
)

/** Before Free Flow starts. [open]: sets from a training that was not saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowIntro(open: List<FlowEntry>, ready: Boolean, onStart: () -> Unit, onReview: () -> Unit, onDrop: () -> Unit) {
    if (open.isNotEmpty()) EsfCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text("You have ${sets(open)} not saved yet", fontWeight = FontWeight.Bold)
        Text(open.joinToString(" · ") { FlowWorkout.label(it) }, color = EsfColors.TextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onReview) { Text("See and save") }
            TextButton(onClick = onDrop) { Text("Throw away", color = EsfColors.Loss) }
        }
    }
    EsfCard(Modifier.fillMaxWidth()) {
        HOW.forEachIndexed { i, step ->
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${i + 1}", fontWeight = FontWeight.Black, color = EsfColors.Accent)
                Text(step)
            }
        }
    }
    Button(onClick = onStart, enabled = ready, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp)) {
        Text(if (open.isEmpty()) "Start Free Flow" else "Go on", fontWeight = FontWeight.Bold)
    }
    if (!ready) Text("The camera counter is missing in this version of the app.", color = EsfColors.Loss)
    SectionHeader("What it recognises")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowMove.entries.filter { it.guessed }.forEach { m ->
            Text(
                m.title, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(EsfColors.Surface).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
    Text(
        "It can be wrong, above all with moves that look alike from the side. You can correct every name and number before you save.",
        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 10.dp),
    )
}

private fun sets(l: List<FlowEntry>) = if (l.size == 1) "1 set" else "${l.size} sets"

/**
 * Free Flow under way: [camera] fills the picture, with what is counted written so large that it can be read from 3 m.
 * [set] is the set under way, [maybe] a movement seen only once, [done] the sets before.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowLive(set: FlowSet?, maybe: FlowMove?, done: List<FlowEntry>, hint: String?, shape: Float, onNext: () -> Unit, onFinish: () -> Unit, /** What is drawn over the picture. */ view: LiveTrace.View? = null, camera: @Composable BoxScope.() -> Unit) {
    val marks = remember(set?.startMs, set?.count) { set?.let(RepJudge::marks).orEmpty() }
    val sound = rememberCountSound()
    var heard by remember { mutableStateOf<FlowSet?>(null) }
    LaunchedEffect(set?.startMs, set?.count) {
        val was = heard
        heard = set
        when {
            set == null -> Unit
            was?.startMs != set.startMs -> sound(PocketCue.READY)
            !set.move.hold || set.count % 10 == 0 -> sound(PocketCue.REP)
        }
    }
    val picture: @Composable () -> Unit = {
        Box(Modifier.heightIn(max = shareOfHeight(0.62f, 200.dp, 900.dp)).aspectRatio(shape).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
            camera()
            hint?.let {
                Text(
                    it, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = cappedSp(15f, 1.2f), lineHeight = cappedSp(19f, 1.2f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            // In the corner, so that it doesn't hide the body.
            marks.lastOrNull()?.let { m ->
                Column(Modifier.align(Alignment.TopEnd).padding(top = if (hint == null) 10.dp else 44.dp, end = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LineText(RepJudge.words(m.note), fontSize = cappedSp(44f, 1.1f), color = noteOnPicture(m.note), fontWeight = FontWeight.Black, style = LocalTextStyle.current.copy(lineHeight = cappedSp(48f, 1.1f)))
                    LineText("out of 10", fontSize = cappedSp(12f, 1.1f), color = Color.White)
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val centred = LocalTextStyle.current.copy(textAlign = TextAlign.Center)
                if (set == null) LineText(maybe?.let { "${it.title}?" } ?: "Move, I'm watching", fontSize = cappedSp(26f, 1.2f), color = Color.White, fontWeight = FontWeight.Black, style = centred)
                else {
                    LineText(set.move.title, fontSize = cappedSp(30f, 1.2f), color = Color.White, fontWeight = FontWeight.Black, style = centred)
                    LineText(if (set.move.hold) formatClock(set.count.toLong()) else "${set.count}", fontSize = cappedSp(84f, 1.1f), color = EsfColors.Accent, fontWeight = FontWeight.Black, style = centred.copy(lineHeight = cappedSp(88f, 1.1f)))
                }
            }
        }
    }
    val finish: @Composable (Modifier) -> Unit = { m -> OutlinedButton(onClick = onFinish, modifier = m.heightIn(min = 60.dp)) { LineText("Finish", fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
    val next: @Composable (Modifier) -> Unit = { m -> Button(onClick = onNext, enabled = set != null, modifier = m.heightIn(min = 60.dp)) { LineText("Next", fontSize = 20.sp, fontWeight = FontWeight.Black) } }
    val screen = LocalConfiguration.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // On a phone on its side the buttons would be under the edge of the screen.
        if (screen.screenHeightDp < 480 && screen.screenWidthDp > screen.screenHeightDp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { picture() }
            Column(Modifier.widthIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { next(Modifier.fillMaxWidth()); finish(Modifier.fillMaxWidth()) }
        } else {
            picture()
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { finish(Modifier.weight(1f)); next(Modifier.weight(1f)) }
        }
        if (done.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            done.forEach {
                Text("✓ ${FlowWorkout.label(it)}", fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(50)).background(EsfColors.Surface).padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        set?.let { JudgePanel(it.move, marks, view, Modifier.padding(top = 12.dp)) }
    }
}

/** The sets of a finished Free Flow: names and numbers can be put right, then it is saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowReview(sets: List<FlowEntry>, saving: Boolean, onChange: (List<FlowEntry>) -> Unit, onSave: () -> Unit, onMore: () -> Unit, onDrop: () -> Unit) {
    var naming by remember { mutableStateOf<Int?>(null) }
    if (sets.isEmpty()) {
        Text("Nothing was counted.", fontWeight = FontWeight.Bold)
        Text("The camera needs your whole body from the side, 2–3 m away, and at least two reps in a row.", color = EsfColors.TextMuted)
        Button(onClick = onMore, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) { Text("Try again") }
        return
    }
    Text("A name is wrong? Tap it. Then save.", color = EsfColors.TextMuted)
    Spacer(Modifier.height(8.dp))
    sets.forEachIndexed { i, e ->
        val move = FlowWorkout.move(e.move) ?: return@forEachIndexed
        fun put(x: FlowEntry) = onChange(sets.mapIndexed { k, old -> if (k == i) x else old })
        EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center) {
                TextButton(onClick = { naming = if (naming == i) null else i }) { Text("${i + 1}. ${move.title}\u00A0▾", fontWeight = FontWeight.Bold, color = EsfColors.OnBackground) }
                CompactStepper(e.count, { put(e.copy(count = it)) }, if (move.hold) "s" else "reps", step = if (move.hold) 5 else 1)
            }
            e.form?.let { f -> RepJudge.average(f)?.let { Text("Average mark ${RepJudge.words(it)} out of 10", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted) } }
            if (naming == i) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // A hold stays a hold: its number is seconds, not reps.
                FlowMove.entries.filter { it.hold == move.hold }.forEach { m ->
                    FilterChip(m == move, { naming = null; put(FlowWorkout.rename(e, m)) }, label = { Text(m.title) })
                }
                TextButton(onClick = { naming = null; onChange(sets.filterIndexed { k, _ -> k != i }) }) { Text("Remove this set", color = EsfColors.Loss) }
            }
        }
    }
    Button(onClick = onSave, enabled = !saving && sets.any { it.count > 0 }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp)) { Text("Save workout", fontWeight = FontWeight.Bold) }
    Text(
        "You earn XP and keep your streak. Your Elo doesn't change, because there was no target to hit.",
        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(vertical = 6.dp),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onMore) { Text("Keep training") }
        TextButton(onClick = onDrop) { Text("Throw away", color = EsfColors.Loss) }
    }
}
