package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.domain.challenge.BodyPart
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.LiveTrace
import com.esf.calisthenics.core.domain.challenge.RepCheck
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.challenge.RepMark
import com.esf.calisthenics.core.domain.challenge.RepWhy
import java.util.Locale

private val CLEAN = Color(0xFF69F0AE)
private val FAULTY = Color(0xFFFF6E6E)
private val UNFRAMED = Color(0xFFFFB74D)

private val PARTS = listOf(
    BodyPart.ARMS to listOf(11 to 13, 13 to 15, 12 to 14, 14 to 16),
    BodyPart.BACK to listOf(11 to 12, 11 to 23, 12 to 24, 23 to 24),
    BodyPart.LEGS to listOf(23 to 25, 25 to 27, 24 to 26, 26 to 28),
)

/**
 * The body as the camera sees it, over its picture: every angle at its joint, and the way the shoulders came. A part that
 * lost points in the last rep is red. [pose] in parts of the picture.
 */
@Composable
fun MoveOverlay(pose: List<Landmark>?, framed: Boolean, view: LiveTrace.View? = null, faulty: Set<BodyPart> = emptySet()) {
    val measurer = rememberTextMeasurer(cacheSize = 48)
    val small = cappedSp(12f, 1.2f)
    Canvas(Modifier.fillMaxSize()) {
        fun at(x: Double, y: Double) = Offset((x * size.width).toFloat(), (y * size.height).toFloat())
        view?.trail?.let { t -> t.forEachIndexed { i, (x, y) -> drawCircle(Color.White.copy(alpha = 0.15f + 0.75f * i / t.size), 2.2.dp.toPx(), at(x, y)) } }
        val lm = pose ?: return@Canvas
        PARTS.forEach { (part, bones) ->
            val c = if (!framed) UNFRAMED else if (part in faulty) FAULTY else CLEAN
            bones.forEach { (a, b) -> if (lm[a].visibility > 0.3 && lm[b].visibility > 0.3) drawLine(c, at(lm[a].x, lm[a].y), at(lm[b].x, lm[b].y), 2.5.dp.toPx()) }
        }
        val middle = (lm[11].x + lm[12].x + lm[23].x + lm[24].x) / 4
        view?.angles?.forEach { a ->
            val p = at(lm[a.index].x, lm[a.index].y)
            drawCircle(Color.White, 3.dp.toPx(), p)
            val text = measurer.measure("${a.degrees}°", TextStyle(color = Color.White, fontSize = small, fontWeight = FontWeight.Bold))
            // Outside of the body, and never over the edge of the picture. From the side both arms lie on each other: right goes on the other side.
            val left = if (kotlin.math.abs(lm[11].x - lm[12].x) < 0.05) a.index % 2 == 1 else lm[a.index].x < middle
            val x = (if (left) p.x - text.size.width - 8.dp.toPx() else p.x + 8.dp.toPx()).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
            val y = (p.y - text.size.height / 2f).coerceIn(0f, (size.height - text.size.height).coerceAtLeast(0f))
            drawRoundRect(Color(0x99000000), Offset(x - 3.dp.toPx(), y), Size(text.size.width + 6.dp.toPx(), text.size.height.toFloat()), CornerRadius(4.dp.toPx()))
            drawText(text, topLeft = Offset(x, y))
        }
    }
}

/** What a mark looks like: green from 8, golden from 6, red under it. The number is always there too. */
@Composable
fun noteColor(note: Int): Color = if (note >= 80) EsfColors.Win else if (note >= 60) EsfColors.Gold else EsfColors.Loss
/** The same over the picture of the camera, which is dark by day too. */
fun noteOnPicture(note: Int): Color = if (note >= 80) CLEAN else if (note >= 60) Color(0xFFFFD166) else FAULTY

/** The last mark in a corner of the picture, with what cost the most. */
@Composable
fun NoteBadge(m: RepMark, modifier: Modifier = Modifier) = Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    LineText(RepJudge.words(m.note), fontSize = cappedSp(44f, 1.1f), color = noteOnPicture(m.note), fontWeight = FontWeight.Black, style = LocalTextStyle.current.copy(lineHeight = cappedSp(48f, 1.1f)))
    LineText("out of 10", fontSize = cappedSp(12f, 1.1f), color = Color.White)
    RepWhy.brief(m)?.let { LineText(it, fontSize = cappedSp(13f, 1.1f), color = Color.White, fontWeight = FontWeight.Bold) }
}

/**
 * The mark of every rep in the order they were done. Tapped, one opens why it is what it is: everything that was looked at,
 * what was measured, the rule, and the points. [why]: see RepWhy; empty for a set that kept no reasons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteGrid(notes: List<Int>, why: List<List<RepCheck>>, longCm: List<Double?>, modifier: Modifier = Modifier, /** The rep that is open at first. */ open: Int? = null) {
    var picked by rememberSaveable(open) { mutableStateOf(open) }
    Column(modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            notes.forEachIndexed { i, n ->
                val c = noteColor(n); val on = picked == i
                val known = i in why.indices
                Box(
                    Modifier.widthIn(min = 44.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).background(c.copy(alpha = 0.22f))
                        .then(if (on) Modifier.border(2.dp, c, RoundedCornerShape(8.dp)) else Modifier)
                        .clickable(enabled = known, onClickLabel = "See why") { picked = if (on) null else i }
                        .semantics { contentDescription = "Rep ${i + 1}: ${RepJudge.words(n)} out of 10"; selected = on }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(RepJudge.words(n), color = EsfColors.OnBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { }) }
            }
        }
        if (why.isEmpty()) return@Column
        val i = picked?.takeIf { it in why.indices && it in notes.indices }
        if (i == null) Label("Tap a mark to see why.") else WhyCard(i, notes[i], why[i], longCm.getOrNull(i))
    }
}

/** One rep explained, nothing left out. */
@Composable
private fun WhyCard(rep: Int, note: Int, checks: List<RepCheck>, longCm: Double?) = Column(
    Modifier.fillMaxWidth().padding(top = 8.dp).background(EsfColors.Background.copy(alpha = 0.55f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Column {
        Text("Why rep ${rep + 1} got ${RepJudge.words(note)}", color = EsfColors.OnBackground, fontWeight = FontWeight.Bold)
        Text(RepWhy.sum(note, checks), color = noteColor(note), fontWeight = FontWeight.Bold)
    }
    RepWhy.sorted(checks).forEach { c ->
        val (sign, color) = if (c.cost > 0) RepWhy.minus(c.cost) to (if (c.cost >= RepJudge.WORTH_A_WORD) EsfColors.Loss else EsfColors.Gold) else if (c.seen) "✓" to EsfColors.Win else "–" to EsfColors.TextMuted
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sign, color = color, fontWeight = FontWeight.Black)
                Text(RepWhy.title(c.fault), color = EsfColors.OnBackground, fontWeight = FontWeight.Bold)
            }
            Text(RepWhy.measured(c, longCm), color = EsfColors.OnBackground, style = MaterialTheme.typography.bodyMedium)
            if (c.cost >= RepJudge.WORTH_A_WORD) Text("Next time: ${c.fault.cue}", color = EsfColors.Accent, style = MaterialTheme.typography.bodyMedium)
            Label(RepWhy.rule(c.fault))
        }
    }
    Label("Every rep starts at 10. Measured by one camera, so lengths and angles are about right, not exact.")
}

/** Under the picture while the set goes on: the average, the speed, the three lights, one thing to do, and every mark so far. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JudgePanel(move: FlowMove, marks: List<RepMark>, view: LiveTrace.View?, /** How far the longest rep went before each one, when the height is known. */ longCm: List<Double?>, modifier: Modifier = Modifier) {
    val last = marks.lastOrNull() ?: return
    Column(modifier.fillMaxWidth().background(EsfColors.Surface, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                LineText(RepJudge.average(marks)?.let(RepJudge::words).orEmpty(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground)
                Label("Average of ${marks.size}")
            }
            view?.let { v ->
                Column(Modifier.clearAndSetSemantics { }) {
                    LineText(v.speed?.let { "%.1f m/s".format(Locale.ENGLISH, it) } ?: v.phase.title, fontSize = 26.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground)
                    Label(if (v.speed == null) "Speed" else "About · ${v.phase.title}")
                    Box(Modifier.padding(top = 3.dp).size(width = 92.dp, height = 5.dp).clip(CircleShape).background(EsfColors.TextMuted.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(v.pace.toFloat()).background(EsfColors.Cyan))
                    }
                }
            }
            val bad = last.faults.map { it.part(move) }.toSet()
            Column { BodyPart.entries.forEach { p -> PartLight(p, p in bad) } }
        }
        Text(RepJudge.advice(last), fontWeight = FontWeight.Bold)
        NoteGrid(marks.map { it.note }, marks.map { it.checks }, longCm)
    }
}

@Composable
private fun PartLight(p: BodyPart, bad: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(8.dp).background(if (bad) EsfColors.Loss else EsfColors.Win, CircleShape))
    Text(p.title, style = MaterialTheme.typography.bodySmall)
    Text(if (bad) "to fix" else "clean", style = MaterialTheme.typography.bodySmall, color = if (bad) EsfColors.Loss else EsfColors.Win, fontWeight = FontWeight.Bold)
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
