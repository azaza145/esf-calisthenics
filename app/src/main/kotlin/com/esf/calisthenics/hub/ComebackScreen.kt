package com.esf.calisthenics.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.Notebook
import com.esf.calisthenics.core.designsystem.NotebookArt
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.story.Comeback
import com.esf.calisthenics.core.domain.story.Comebacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHORT_LIST = 12

private fun times(n: Int) = if (n == 1) "time you got back up" else "times you got back up"

/**
 * The notebook that counts comebacks (see [Comebacks]), [all] newest first. [seen]: how many marks there were at the last look;
 * the ones after it are drawn in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComebackPage(all: List<Comeback>, name: String, onShare: (ImageBitmap) -> Unit, onBack: () -> Unit, seen: Int = all.size) {
    val scope = rememberCoroutineScope()
    val text = rememberTextMeasurer(0)
    val last = NotebookArt.spreads(all.size) - 1
    var spread by rememberSaveable(last) { mutableIntStateOf(last) }
    var kind by rememberSaveable { mutableStateOf<Comeback.Kind?>(null) }
    var whole by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val newest = all.firstOrNull()
    // The first look decides, so that the strokes are not drawn again while the page is open.
    val before = remember { seen.coerceIn(0, all.size) }
    Screen("Your comebacks", "Only the times you got back up", onBack) {
        if (newest != null) FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LineText("${all.size}", fontSize = 72.sp, fontWeight = FontWeight.Black, color = EsfColors.Gold)
            Text(times(all.size), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground, modifier = Modifier.align(Alignment.Bottom).padding(bottom = 16.dp))
        } else Text(
            "The first mark comes the first time you get back up.",
            fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground, modifier = Modifier.padding(bottom = 12.dp),
        )
        Notebook(
            all.size, before, spread, newest?.let { Comebacks.date(it.day, false) },
            if (newest == null) "An open notebook with empty pages and a pencil, in evening light."
            else "An open notebook in evening light with ${if (all.size == 1) "1 pencil mark" else "${all.size} pencil marks in groups of five"}, one for each comeback. The newest is from ${newest.date}.",
            Modifier.widthIn(max = shareOfHeight(0.62f, 230.dp, 640.dp) / NotebookArt.HEIGHT).fillMaxWidth().align(Alignment.CenterHorizontally),
        )
        if (last > 0) FlowRow(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { spread-- }, enabled = spread > 0, modifier = Modifier.heightIn(min = 48.dp)) { Text("Earlier pages") }
            OutlinedButton(onClick = { spread++ }, enabled = spread < last, modifier = Modifier.heightIn(min = 48.dp)) { Text("Later pages") }
        }
        if (newest == null) {
            Text("Every mark is worked out from your own trainings. The falls are never written down.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 14.dp))
            Heading("What gives a mark")
            Comeback.Kind.entries.forEach { Rule(it) }
            return@Screen
        }
        Button(
            onClick = {
                busy = true
                scope.launch {
                    try { onShare(withContext(Dispatchers.Default) { ComebackCard.render(all, name, text) }) } finally { busy = false }
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 50.dp),
        ) { Text("Share my notebook", fontWeight = FontWeight.Bold) }
        Text("The picture shows your name, the number and the day of the newest mark, not the list below.", color = EsfColors.TextMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))

        Heading("Each one, newest first")
        val kinds = Comeback.Kind.entries.filter { k -> all.any { it.kind == k } }
        if (kinds.size > 1) FlowRow(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pick("All ${all.size}", kind == null) { kind = null; whole = false }
            kinds.forEach { k -> Pick("${k.label} ${all.count { it.kind == k }}", kind == k) { kind = k; whole = false } }
        }
        kind?.let { Text(it.rule, color = EsfColors.TextMuted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 6.dp)) }
        val shown = all.filter { kind == null || it.kind == kind }
        shown.take(if (whole) shown.size else SHORT_LIST).forEach { x ->
            EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(x.kind.label, color = EsfColors.OnBackground, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
                    Text(x.date, color = if (x === newest) EsfColors.Gold else EsfColors.TextMuted, fontSize = 13.sp, fontWeight = if (x === newest) FontWeight.Bold else null)
                }
                Text(x.line, color = EsfColors.OnBackground, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (!whole && shown.size > SHORT_LIST) OutlinedButton(onClick = { whole = true }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 50.dp)) { Text("Show all ${shown.size}") }
        Heading("What gives a mark")
        Comeback.Kind.entries.forEach { Rule(it) }
        Text("One mark at most for each kind and day. Worked out on this phone from your saved history.", color = EsfColors.TextMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Heading(s: String) = Text(s, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))

@Composable
private fun Pick(s: String, on: Boolean, onClick: () -> Unit) = FilterChip(
    on, onClick, { Text(s) }, Modifier.heightIn(min = 48.dp),
    colors = FilterChipDefaults.filterChipColors(labelColor = EsfColors.OnBackground, selectedContainerColor = EsfColors.Accent, selectedLabelColor = EsfColors.OnAccent),
)

@Composable
private fun Rule(k: Comeback.Kind) = Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Text(k.label, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground)
    Text(k.rule, color = EsfColors.TextMuted, fontSize = 14.sp, lineHeight = 20.sp)
}

/** The notebook as a picture for a feed (4:5), with the number above it on the dark wood. */
object ComebackCard {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    private const val MIDDLE = 0.745f
    private val ivory = Color(0xFFF6EEDD)
    private val gold = Color(0xFFF0BE62)
    private val night = Color(0xFF120B07)

    /** Slow: not on the main thread. [text] must not be used by anything else at the same time. */
    fun render(all: List<Comeback>, name: String, text: TextMeasurer): ImageBitmap {
        val img = ImageBitmap(WIDTH, HEIGHT)
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()
        val scene = NotebookArt.scene(h / w, MIDDLE)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(w, h)) {
            drawImage(scene, dstSize = IntSize(WIDTH, HEIGHT), filterQuality = FilterQuality.High)
            drawRect(Brush.verticalGradient(0f to night.copy(alpha = 0.92f), 0.68f to night.copy(alpha = 0.72f), 1f to Color.Transparent, endY = 500f), size = Size(w, 500f))
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to night.copy(alpha = 0.80f), 1f to night.copy(alpha = 0.94f), startY = 1210f, endY = h), Offset(0f, 1210f), Size(w, h - 1210f))
            with(NotebookArt) { writing(all.size, spreads(all.size) - 1, all.firstOrNull()?.let { Comebacks.date(it.day, false) }, text, MIDDLE) }
            fun line(s: String, x: Float, base: Float, size: Float, color: Color, end: Boolean = false, weight: FontWeight = FontWeight.Bold, room: Float = w - 128f, wide: Float = 0f): Float {
                fun measure(k: Float) = text.measure(s, TextStyle(color = color, fontSize = (size * k).sp, fontWeight = weight, letterSpacing = (size * k * wide).sp), softWrap = false, maxLines = 1, density = Density(1f))
                val m = measure(1f).let { if (it.size.width > room) measure(room / it.size.width) else it }
                drawText(m, topLeft = Offset(if (end) x - m.size.width else x, base - m.firstBaseline))
                return m.size.width.toFloat()
            }
            line("ESF CALISTHENICS", 64f, 92f, 28f, gold, wide = 0.12f)
            val wide = line("${all.size}", 60f, 292f, 220f, gold, weight = FontWeight.Black, room = 560f)
            line(if (all.size == 1) "comeback" else "comebacks", 60f + wide + 30f, 292f, 78f, ivory, weight = FontWeight.Black, room = w - 154f - wide)
            line(name.ifBlank { "Athlete" }, 64f, 1306f, 40f, ivory, room = 420f)
            line(if (NotebookArt.spreads(all.size) > 1) "The newest pages of my notebook" else "One mark for each time back up", w - 64f, 1306f, 28f, ivory.copy(alpha = 0.86f), end = true, weight = FontWeight.Normal, room = 500f)
        }
        return img
    }
}
