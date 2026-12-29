package com.esf.calisthenics.hub

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.challenge.MovementPrintArt
import com.esf.calisthenics.core.designsystem.challenge.PrintColors
import com.esf.calisthenics.core.designsystem.challenge.PrintShape
import com.esf.calisthenics.core.designsystem.challenge.drawMovementPrint
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.MovementPrint
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.FlowLog
import com.esf.calisthenics.core.model.SetForm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun reps(n: Int) = if (n == 1) "1 rep" else "$n reps"

/** The print of one set, how to read it, and a button to share it as a picture. */
@Composable
internal fun ColumnScope.PrintCard(a: Athlete, move: FlowMove, count: Int, form: SetForm, atMillis: Long) {
    val print = form.print ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var how by rememberSaveable { mutableStateOf(false) }
    val colors = remember(a) { PrintColors.of(a) }
    val note = RepJudge.average(form)
    EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        MovementPrintArt(
            print, colors, "Movement print of ${reps(count)}, ${move.title}. ${note?.let { "Average mark ${RepJudge.words(it)} out of 10. " }.orEmpty()}Four rings of joint angles around the body.",
            Modifier.widthIn(max = 460.dp).align(Alignment.CenterHorizontally),
        )
        Text("${move.title} · ${reps(count)}${note?.let { " · ${RepJudge.words(it)} out of 10" }.orEmpty()}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        MovementPrint.spread(print)?.let { Text(if (it <= 1) "Your reps were almost the same, all the way round." else "Your reps were about $it° apart from each other.") }
        Text(if (print.weakRep == null) "Tap it to play your best rep." else "Tap it to play rep ${print.bestRep}, your best, next to rep ${print.weakRep} in orange.", color = EsfColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        FlowRowOfButtons {
            OutlinedButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val picture = withContext(Dispatchers.Default) { PrintPicture.render(a, move, count, form, atMillis)?.let { ShareCard.save(context, it, "esf_print.png") } }
                    if (picture != null) ShareCard.share(context, picture, "image/png", "My movement print: ${reps(count)}, ${move.title}${note?.let { ", ${RepJudge.words(it)} out of 10" }.orEmpty()}. With ESF Calisthenics.")
                    busy = false
                }
            }) { Text("Share this print") }
            OutlinedButton(onClick = { how = !how }) { Text(if (how) "Close" else "How to read it") }
        }
        if (how) Text(
            "Each line is one rep. It starts at the top and goes once around. The further it is pushed outward, the more the joint was bent. The rings, from the inside: ${MovementPrint.RINGS.joinToString(", ") { it.lowercase() }}. " +
                "Each ring begins with your first rep on the inside. Even lines: every rep was the same. Where they crowd or cross, a rep was different. The thick line is your best rep. The colours are yours: they come from the style and the eyes of your athlete. " +
                "One camera reads the angles, so they can be off. No picture of you is kept.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowOfButtons(content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** Every print kept of one movement: the best one large, the others to compare. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.PrintGallery(a: Athlete, move: FlowMove, sets: List<FlowLog>) {
    if (sets.isEmpty()) return
    val best = sets.maxBy { RepJudge.average(it.form!!) ?: 0 }
    var picked by rememberSaveable(move.name) { mutableStateOf<Int?>(null) }
    val open = picked?.let(sets::getOrNull) ?: sets.first()
    SectionHeader("Your movement prints")
    PrintCard(a, move, open.count, open.form!!, open.atMillis)
    if (sets.size < 2) return
    val colors = remember(a) { PrintColors.of(a) }
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sets.forEachIndexed { i, s ->
            val note = RepJudge.average(s.form!!)
            Column(Modifier.width(92.dp)) {
                MovementPrintArt(s.form!!.print!!, colors, "Print of ${PassportCard.day(s.atMillis)}, ${reps(s.count)}${note?.let { ", ${RepJudge.words(it)} out of 10" }.orEmpty()}", small = true) { picked = i }
                Text(PassportCard.day(s.atMillis), style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                Text(listOfNotNull(note?.let(RepJudge::words), if (s === best) "best" else null).joinToString(" · "), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (s === open) EsfColors.Accent else EsfColors.OnBackground)
            }
        }
    }
}

/** The print as a picture for a feed (4:5). */
internal object PrintPicture {
    private const val WIDTH = 1080
    private const val HEIGHT = 1350
    private val ivory = Color(0xFFF1ECE0)
    private val muted = Color(0xFFAEB2C2)

    /** Null when the print can't be read. */
    fun render(a: Athlete, move: FlowMove, count: Int, form: SetForm, atMillis: Long): Bitmap? {
        val print = form.print ?: return null
        val shape = PrintShape.of(print) ?: return null
        val colors = PrintColors.of(a)
        val img = ImageBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(img)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            drawRect(Color(0xFF0C0E14))
            inset(60f, 120f, 60f, HEIGHT - 1080f) { drawMovementPrint(shape, colors) }
            drawLine(colors.first, Offset(60f, 1112f), Offset(180f, 1112f), 5f)
        }
        fun text(s: String, x: Float, y: Float, size: Float, color: Color, align: Paint.Align = Paint.Align.LEFT, bold: Boolean = true, room: Float = 960f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb(); textSize = size; textAlign = align; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL) }
            paint.measureText(s).let { if (it > room) paint.textSize = size * room / it }
            canvas.nativeCanvas.drawText(s, x, y, paint)
        }
        text("ESF CALISTHENICS", 60f, 84f, 30f, muted)
        text(MovementPrint.code(print), 1020f, 84f, 30f, muted, Paint.Align.RIGHT)
        text("$count ${move.title}", 60f, 1190f, 68f, ivory, room = 660f)
        RepJudge.average(form)?.let { text("${RepJudge.words(it)} / 10", 1020f, 1190f, 68f, colors.first, Paint.Align.RIGHT, room = 280f) }
        text(a.name.ifBlank { "Athlete" }, 60f, 1250f, 38f, ivory, room = 600f)
        text("Every line is one rep, every ring a joint. Read by one phone camera, ${PassportCard.day(atMillis)}.", 60f, 1298f, 26f, muted, bold = false)
        return img.asAndroidBitmap()
    }
}
